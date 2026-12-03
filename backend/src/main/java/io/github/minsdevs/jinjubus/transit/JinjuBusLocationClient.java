package io.github.minsdevs.jinjubus.transit;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 진주시 버스 위치 원천(getBusLoc). LIVE Ride 진행 정보를 위한 후보 근거다.
 * <ul>
 * <li>계통({@code JINJU:route:<routeNo>:<suptNo>}) 단위로 조회하고, 응답의 {@code vhno}가 Ride 차량번호와 같은 버스만 쓴다.</li>
 * <li>지난 정류소 {@code pasgBstaSrvcId}는 DB 정류소 ID와 같은 공간이라 {@code JINJU:stop:<id>}로 옮긴다. 순번은 주지 않는다.</li>
 * <li>방향 코드는 주지 않는다({@code drctNm} 이름만). 계통이 한 방향과 대응하므로 방향 코드는 null로 두고 Ride 쪽에서 판단한다.</li>
 * <li>{@code altrDtm}(yyyyMMddHHmmss, KST)을 관측 시각으로 쓴다. 형식이 다르면 null(신선도 판단 불가).</li>
 * <li>원천 실패·미설정은 빈 값으로 돌려준다. 진행 정보만 비고 Ride 상태는 바꾸지 않는다.</li>
 * </ul>
 */
@Component
class JinjuBusLocationClient {

	static final String STOP_PREFIX = "JINJU:stop:";

	private static final Logger log = LoggerFactory.getLogger(JinjuBusLocationClient.class);

	private static final Pattern ROUTE = Pattern.compile("^JINJU:route:(\\d{1,10}[^:]*):(\\d{1,10}[^:]*)$");

	private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

	private static final ZoneOffset KST = ZoneOffset.ofHours(9);

	private final JinjuSourceProperties properties;

	private final JsonMapper json;

	private final HttpClient http;

	JinjuBusLocationClient(JinjuSourceProperties properties, JsonMapper json) {
		this.properties = properties;
		this.json = json;
		this.http = HttpClient.newBuilder()
			.connectTimeout(properties.requestTimeout())
			.followRedirects(HttpClient.Redirect.NEVER)
			.build();
	}

	/** 해당 계통에서 차량번호가 같은 버스의 마지막 통과 정류소. 없거나 실패하면 empty. */
	Optional<BusLocation> locate(String sourceRouteId, String vehicleNo) {
		String key = properties.serviceKey();
		Matcher matcher = sourceRouteId == null ? null : ROUTE.matcher(sourceRouteId);
		if (key == null || key.isBlank() || vehicleNo == null || matcher == null || !matcher.matches()) {
			return Optional.empty();
		}
		URI uri = URI.create(properties.baseUrl() + "/getBusLoc?routeNo="
				+ URLEncoder.encode(matcher.group(1), StandardCharsets.UTF_8) + "&suptNo="
				+ URLEncoder.encode(matcher.group(2), StandardCharsets.UTF_8) + "&serviceKey="
				+ URLEncoder.encode(key, StandardCharsets.UTF_8));
		try {
			HttpRequest request = HttpRequest.newBuilder(uri).timeout(properties.requestTimeout()).GET().build();
			HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			if (response.statusCode() != 200) {
				log.warn("Jinju bus location failed: route={} reason=HTTP_{}", sourceRouteId, response.statusCode());
				return Optional.empty();
			}
			return parse(sourceRouteId, vehicleNo, response.body());
		}
		catch (HttpTimeoutException ex) {
			log.warn("Jinju bus location failed: route={} reason=TIMEOUT", sourceRouteId);
		}
		catch (IOException ex) {
			log.warn("Jinju bus location failed: route={} reason=NETWORK", sourceRouteId);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
		return Optional.empty();
	}

	Optional<BusLocation> parse(String sourceRouteId, String vehicleNo, String body) {
		if (body == null || body.isBlank()) {
			return Optional.empty();
		}
		try {
			JsonNode root = json.readTree(body);
			JsonNode section = root.path("busLoc");
			JsonNode buses = section.path("bus");
			for (JsonNode bus : buses.isArray() ? buses : json.createArrayNode()) {
				if (!vehicleNo.equals(text(bus, "vhno"))) {
					continue;
				}
				String stopId = text(bus, "pasgBstaSrvcId");
				if (stopId == null) {
					continue;
				}
				return Optional.of(new BusLocation(sourceRouteId, vehicleNo, STOP_PREFIX + stopId,
						parseTimestamp(text(bus, "altrDtm"))));
			}
		}
		catch (JacksonException ex) {
			log.warn("Jinju bus location response not recognized: route={}", sourceRouteId);
		}
		return Optional.empty();
	}

	private static String text(JsonNode node, String field) {
		JsonNode value = node.get(field);
		if (value == null || value.isNull()) {
			return null;
		}
		String text = value.asString("").trim();
		return text.isEmpty() ? null : text;
	}

	private static OffsetDateTime parseTimestamp(String value) {
		if (value == null || !value.matches("\\d{14}")) {
			return null;
		}
		try {
			return LocalDateTime.parse(value, TIMESTAMP).atOffset(KST);
		}
		catch (DateTimeParseException ex) {
			return null;
		}
	}

	/** 위치 원천 한 행. sourceStopId는 DB 정류소 source id와 같은 형식이다. */
	record BusLocation(String sourceRouteId, String vehicleNo, String sourceStopId, OffsetDateTime observedAt) {
	}
}
