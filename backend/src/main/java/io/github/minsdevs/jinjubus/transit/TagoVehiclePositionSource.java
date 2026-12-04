package io.github.minsdevs.jinjubus.transit;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * LIVE 차량 위치를 국토교통부 TAGO 버스위치정보(15098533)에서 읽는다. 진주시 getBusLoc보다 갱신이 잦다(실측).
 * <ul>
 * <li>계통({@code JINJU:route:120:0})의 노선번호로 TAGO 노선 후보를 찾고, 우리 노선·방향의 정류장 이름과 가장 많이
 * 겹치는 후보를 고른다(캐시 1시간).</li>
 * <li>차량은 전체 번호판({@code vehicleno})의 끝자리 숫자로 Ride의 vhno와 맞춘다(전체 번호판·유일성은 미확인).</li>
 * <li>TAGO는 관측 시각을 주지 않으므로 조회 시각을 관측 시각으로 쓴다(신선도 판정 한계).</li>
 * <li>정류장 순번({@code nodeord})을 우리 시퀀스로 옮겨 진행 계산에 쓴다. 매칭이 안 되면 null.</li>
 * </ul>
 */
@Component
class TagoVehiclePositionSource {

	private static final Logger log = LoggerFactory.getLogger(TagoVehiclePositionSource.class);

	private static final String BASE = "https://apis.data.go.kr/1613000";

	private static final String CITY_CODE = "38030";

	private static final Pattern ROUTE = Pattern.compile("^JINJU:route:(\\d{1,10}[^:]*):(\\d{1,10}[^:]*)$");

	private static final long CACHE_MILLIS = 60 * 60 * 1000;

	private final JinjuSourceProperties properties;

	private final TransitRepository transit;

	private final JsonMapper json;

	private final HttpClient http;

	private final Clock clock;

	private final Map<String, Cache<List<JsonNode>>> routeList = new ConcurrentHashMap<>();

	private final Map<String, Cache<List<JsonNode>>> nodes = new ConcurrentHashMap<>();

	TagoVehiclePositionSource(JinjuSourceProperties properties, TransitRepository transit, JsonMapper json,
			Clock clock) {
		this.properties = properties;
		this.transit = transit;
		this.json = json;
		this.clock = clock;
		this.http = HttpClient.newBuilder().connectTimeout(properties.requestTimeout()).build();
	}

	Optional<VehiclePositionSource.VehiclePosition> locate(String sourceRouteId, String direction, String vehicleNo) {
		Matcher matcher = sourceRouteId == null ? null : ROUTE.matcher(sourceRouteId);
		if (matcher == null || !matcher.matches() || vehicleNo == null) {
			return Optional.empty();
		}
		String routeNo = matcher.group(1);
		TransitRepository.RouteRow route = transit.findRoutesBySourceIds(SourceMode.LIVE, List.of(sourceRouteId)).stream().findFirst()
			.orElse(null);
		if (route == null) {
			return Optional.empty();
		}
		List<TransitRepository.RouteStopRow> ourStops = transit.routeStops(route.id(), direction);
		if (ourStops.isEmpty()) {
			return Optional.empty();
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		List<String> ourNames = ourStops.stream().map(TransitRepository.RouteStopRow::stopName).toList();
		JsonNode best = bestRoute(routeNo, ourNames);
		if (best == null) {
			return Optional.empty();
		}
		String routeId = text(best, "routeid");
		List<JsonNode> nodeList = nodes(routeId);
		List<JsonNode> buses = buses(routeId);
		JsonNode bus = buses.stream()
			.filter(b -> plateMatches(text(b, "vehicleno"), vehicleNo))
			.findFirst().orElse(null);
		if (bus == null) {
			return Optional.empty();
		}
		int nodeord = bus.path("nodeord").asInt(0);
		List<String> tagoNames = nodeList.stream().map(node -> text(node, "nodenm")).toList();
		List<int[]> aligned = align(tagoNames, ourNames);
		if (aligned.isEmpty()) {
			return Optional.empty();
		}
		// 버스가 지난 노선 순번(nodeord) 이하에서 가장 가까운 정렬 지점 = 우리 정류장
		int[] matched = null;
		for (int[] pair : aligned) {
			if (pair[0] + 1 <= nodeord) {
				matched = pair;
			}
			else {
				break;
			}
		}
		if (matched == null) {
			return Optional.empty();
		}
		TransitRepository.RouteStopRow stop = ourStops.get(matched[1]);
		return Optional.of(new VehiclePositionSource.VehiclePosition(sourceRouteId, direction,
				transit.stopSourceId(stop.stopId()), stop.sequence()));
	}

	/** 우리 정류장 이름과 가장 많이 겹치는 TAGO 노선 후보. */
	private JsonNode bestRoute(String routeNo, List<String> ourNames) {
		List<JsonNode> candidates = routeList().stream()
			.filter(node -> routeNo.equals(text(node, "routeno")))
			.toList();
		JsonNode best = null;
		long bestScore = -1;
		for (JsonNode candidate : candidates) {
			String id = text(candidate, "routeid");
			List<JsonNode> list = nodes(id);
			if (list.isEmpty()) {
				continue;
			}
			var tagoNames = list.stream().map(node -> text(node, "nodenm")).toList();
			long score = align(tagoNames, ourNames).size();
			if (score > bestScore) {
				bestScore = score;
				best = candidate;
			}
		}
		return bestScore > 0 ? best : null;
	}

	private List<JsonNode> routeList() {
		return cached(routeList, "all", () -> get(BASE
				+ "/BusRouteInfoInqireService/getRouteNoList?serviceKey=" + key() + "&cityCode=" + CITY_CODE
				+ "&_type=json&numOfRows=300"));
	}

	private List<JsonNode> nodes(String routeId) {
		return cached(nodes, "nodes:" + routeId, () -> get(BASE
				+ "/BusRouteInfoInqireService/getRouteAcctoThrghSttnList?serviceKey=" + key() + "&cityCode=" + CITY_CODE
				+ "&routeId=" + enc(routeId) + "&_type=json&numOfRows=300"));
	}

	private List<JsonNode> buses(String routeId) {
		return get(BASE + "/BusLcInfoInqireService/getRouteAcctoBusLcList?serviceKey=" + key() + "&cityCode="
				+ CITY_CODE + "&routeId=" + enc(routeId) + "&_type=json");
	}

	private List<JsonNode> cached(Map<String, Cache<List<JsonNode>>> cache, String key,
			java.util.function.Supplier<List<JsonNode>> loader) {
		Cache<List<JsonNode>> hit = cache.get(key);
		if (hit != null && System.currentTimeMillis() - hit.at() < CACHE_MILLIS) {
			return hit.value();
		}
		List<JsonNode> value = loader.get();
		if (!value.isEmpty()) {
			cache.put(key, new Cache<>(value, System.currentTimeMillis()));
		}
		return value;
	}

	private List<JsonNode> get(String url) {
		String serviceKey = properties.serviceKey();
		if (serviceKey == null || serviceKey.isBlank()) {
			return List.of();
		}
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(properties.requestTimeout()).GET()
				.build();
			HttpResponse<String> response = http.send(request,
					HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			if (response.statusCode() != 200) {
				log.warn("TAGO request failed: status={}", response.statusCode());
				return List.of();
			}
			JsonNode root = json.readTree(response.body());
			JsonNode items = root.path("response").path("body").path("items").path("item");
			List<JsonNode> list = new ArrayList<>();
			if (items.isArray()) {
				items.forEach(list::add);
			}
			else if (!items.isMissingNode() && !items.isNull()) {
				list.add(items);
			}
			return list;
		}
		catch (IOException | InterruptedException ex) {
			if (ex instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			log.warn("TAGO request failed: {}", ex.getClass().getSimpleName());
			return List.of();
		}
	}

	private String key() {
		String serviceKey = properties.serviceKey();
		return serviceKey == null ? "" : enc(serviceKey);
	}

	private static String enc(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	private static String text(JsonNode node, String field) {
		JsonNode value = node == null ? null : node.get(field);
		if (value == null || value.isNull()) {
			return null;
		}
		String text = value.asString("").trim();
		return text.isEmpty() ? null : text;
	}

	/** 전체 번호판에서 끝 4자리 숫자를 뽑아 vhno와 비교한다(예: 경남71자5428 ↔ 5428). */
	static boolean plateMatches(String plate, String vehicleNo) {
		if (plate == null || vehicleNo == null) {
			return false;
		}
		Matcher digits = Pattern.compile("(\\d{3,4})$").matcher(plate);
		return digits.find() && digits.group(1).equals(vehicleNo);
	}

	/** 두 이름 목록의 최장 공통 부분 수열(순서 보존) 쌍. 같은 이름이 반복돼도 순서대로 맞춘다. */
	static List<int[]> align(List<String> a, List<String> b) {
		int n = a.size();
		int m = b.size();
		int[][] dp = new int[n + 1][m + 1];
		for (int i = n - 1; i >= 0; i--) {
			for (int j = m - 1; j >= 0; j--) {
				dp[i][j] = a.get(i) != null && a.get(i).equals(b.get(j)) ? dp[i + 1][j + 1] + 1
						: Math.max(dp[i + 1][j], dp[i][j + 1]);
			}
		}
		List<int[]> pairs = new ArrayList<>();
		int i = 0;
		int j = 0;
		while (i < n && j < m) {
			if (a.get(i) != null && a.get(i).equals(b.get(j))) {
				pairs.add(new int[] { i, j });
				i++;
				j++;
			}
			else if (dp[i + 1][j] >= dp[i][j + 1]) {
				i++;
			}
			else {
				j++;
			}
		}
		return pairs;
	}

	record Cache<T>(T value, long at) {
	}
}
