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
 * <li>계통({@code JINJU:route:120:0})의 노선번호로 TAGO 노선 후보를 찾고, TAGO 정류소의 {@code nodeno}(5자리)가
 * 우리 정류장 ID와 같은 코드임을 이용해 <b>정류장 ID 시퀀스가 완전히 같은 routeid</b>를 고른다(캐시 1시간).
 * 실측: 정류장 1,985/1,985 동일, 349개 노선·방향 중 251개가 유일 대응·74개가 동일 시퀀스 다중 후보.</li>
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

	private final Map<String, Cache<List<JsonNode>>> busCache = new ConcurrentHashMap<>();

	private static final long BUS_CACHE_MILLIS = 5_000;

	private final java.util.Set<String> refreshing = java.util.concurrent.ConcurrentHashMap.newKeySet();

	private final java.util.concurrent.ExecutorService refresher = java.util.concurrent.Executors
		.newSingleThreadExecutor(runnable -> {
			Thread thread = new Thread(runnable, "tago-refresh");
			thread.setDaemon(true);
			return thread;
		});

	TagoVehiclePositionSource(JinjuSourceProperties properties, TransitRepository transit, JsonMapper json,
			Clock clock) {
		this.properties = properties;
		this.transit = transit;
		this.json = json;
		this.clock = clock;
		this.http = HttpClient.newBuilder().connectTimeout(properties.requestTimeout()).build();
	}

	/** 노선 후보들의 버스 위치를 미리 받아 둔다(결과는 버린다). */
	void warm(String sourceRouteId) {
		Matcher matcher = sourceRouteId == null ? null : ROUTE.matcher(sourceRouteId);
		if (matcher == null || !matcher.matches()) {
			return;
		}
		String routeNo = matcher.group(1);
		refresher.submit(() -> routeIds(routeNo).parallelStream().forEach(this::buses));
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
		List<TransitRepository.RouteStopSource> ourStops = transit.routeStopSources(route.id(), direction);
		if (ourStops.isEmpty()) {
			return Optional.empty();
		}
		// 정류장 코드(nodeno)는 우리 정류장 ID와 같은 값이다. 그래서 노선 시퀀스가 조금 달라도(경로 변형)
		// 버스가 지난 정류장의 코드만 맞추면 우리 순서를 알 수 있다.
		Map<Long, TransitRepository.RouteStopSource> byCode = new HashMap<>();
		for (TransitRepository.RouteStopSource stop : ourStops) {
			Long code = nodeno(stop.sourceStopId());
			if (code != null) {
				byCode.put(code, stop);
			}
		}
		// 노선 후보들의 버스 위치를 병렬로 받아 차량을 찾는다(정류소 목록은 필요 없다:
		// 버스 위치의 nodeid 끝 5자리가 정류장 코드와 같다).
		List<JsonNode> candidates = routeIds(routeNo).parallelStream()
			.flatMap(routeId -> buses(routeId).stream())
			.toList();
		for (JsonNode bus : candidates) {
			if (!plateMatches(text(bus, "vehicleno"), vehicleNo)) {
				continue;
			}
			Long code = nodenoOf(tail(text(bus, "nodeid"), 5));
			TransitRepository.RouteStopSource stop = code == null ? null : byCode.get(code);
			if (stop != null) {
				return Optional.of(new VehiclePositionSource.VehiclePosition(sourceRouteId, direction,
						stop.sourceStopId(), stop.sequence()));
			}
		}
		return Optional.empty();
	}

	/** 문자열의 마지막 n자리. 짧으면 null. */
	private static String tail(String value, int n) {
		return value == null || value.length() < n ? null : value.substring(value.length() - n);
	}

	/** TAGO nodeno("01003") → 1003. */
	static Long nodenoOf(String nodeno) {
		if (nodeno == null || nodeno.isBlank()) {
			return null;
		}
		try {
			return Long.parseLong(nodeno.trim());
		}
		catch (NumberFormatException ex) {
			return null;
		}
	}

	/** 계통 노선번호의 TAGO 노선 후보 routeid들. */
	private List<String> routeIds(String routeNo) {
		return routeList().stream().filter(node -> routeNo.equals(text(node, "routeno")))
			.map(node -> text(node, "routeid")).filter(id -> id != null).toList();
	}

	/** JINJU:stop:35005 → 35005. 숫자가 아니면 null. */
	static Long nodeno(String sourceStopId) {
		if (sourceStopId == null) {
			return null;
		}
		String tail = sourceStopId.substring(sourceStopId.lastIndexOf(':') + 1);
		try {
			return Long.parseLong(tail);
		}
		catch (NumberFormatException ex) {
			return null;
		}
	}

	/** TAGO 노선 경유 정류소의 nodeno 시퀀스. */
	private List<Long> nodeCodes(String routeId) {
		return nodes(routeId).stream().map(node -> {
			String nodeno = text(node, "nodeno");
			if (nodeno == null) {
				return null;
			}
			try {
				return Long.parseLong(nodeno);
			}
			catch (NumberFormatException ex) {
				return null;
			}
		}).toList();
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

	/**
	 * 버스 위치는 캐시를 즉시 돌려주고, 오래됐으면 뒤에서 한 번만 새로 받는다(stale-while-revalidate).
	 * TAGO가 1~3초 걸려도 화면 갱신은 기다리지 않는다. 첫 조회만 동기로 받는다.
	 */
	private List<JsonNode> buses(String routeId) {
		Cache<List<JsonNode>> hit = busCache.get(routeId);
		if (hit != null) {
			if (System.currentTimeMillis() - hit.at() >= BUS_CACHE_MILLIS && refreshing.add(routeId)) {
				refresher.submit(() -> {
					try {
						List<JsonNode> fresh = fetchBuses(routeId);
						if (!fresh.isEmpty()) {
							busCache.put(routeId, new Cache<>(fresh, System.currentTimeMillis()));
						}
					}
					finally {
						refreshing.remove(routeId);
					}
				});
			}
			return hit.value();
		}
		List<JsonNode> value = fetchBuses(routeId);
		if (!value.isEmpty()) {
			busCache.put(routeId, new Cache<>(value, System.currentTimeMillis()));
		}
		return value;
	}

	private List<JsonNode> fetchBuses(String routeId) {
		return get(BASE + "/BusLcInfoInqireService/getRouteAcctoBusLcList?serviceKey=" + key() + "&cityCode="
				+ CITY_CODE + "&routeId=" + enc(routeId) + "&_type=json");
	}

	/** 서버 기동 직후 노선 목록·정류소 목록을 미리 받아 첫 새로고침이 느리지 않게 한다. */
	@org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
	void warmUp() {
		if (properties.serviceKey() == null || properties.serviceKey().isBlank()) {
			return;
		}
		Thread thread = new Thread(() -> {
			long started = System.currentTimeMillis();
			List<JsonNode> list = routeList();
			log.info("TAGO warm-up: routes={} in {}ms", list.size(), System.currentTimeMillis() - started);
		}, "tago-warmup");
		thread.setDaemon(true);
		thread.start();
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
		Matcher digits = Pattern.compile("(?<!\\d)(\\d{3,4})$").matcher(plate);
		return digits.find() && digits.group(1).equals(vehicleNo);
	}

	record Cache<T>(T value, long at) {
	}
}
