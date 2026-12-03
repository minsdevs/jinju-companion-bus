package io.github.minsdevs.jinjubus.transit;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSnapshot;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException.Kind;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.SourceArrival;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 진주시 정류소 도착 원천(getBstaArrival, MIN-37·39·43·63). 원천 값을 해석해 늘리지 않고 SourceArrival로 옮긴다.
 * <ul>
 * <li>정류소: DB source_stop_id {@code JINJU:stop:<bstaSrvcId>}(MIN-44 seed). 다른 형식은 원천을 쓸 수 없음.</li>
 * <li>노선: routeNo·suptNo → {@code JINJU:route:<routeNo>:<suptNo>}. DB에 없는 노선은 ArrivalService가 뺀다.</li>
 * <li>방향(drctNm)은 정적 방향 코드와의 대응이 미확인이라 null. timestamp(응답일시, KST)는 관측 시각으로 옮기되
 * 응답 시각일 뿐 원천 관측 시각이 아니므로 freshness 판단은 stale-after 설정에 맡긴다.</li>
 * <li>resdlTime은 남은 초로 옮긴다(2026-12-03 실측: 60초 간격 215→116→72, 남은 정류소 5→3→2와 일치).
 * resdlBstaCnt(잔여 정류소 수)는 원형 그대로 remainingStops.</li>
 * <li>차량 연결은 G1 FAIL_FOR_LIVE라 모두 UNCERTAIN. 차량번호(vhno)가 같아도 CONFIRMED로 올리지 않는다.</li>
 * <li>HTTP 200 + resultCode 100 "[101] 요청하신 데이터가 존재하지 않습니다." = 명시적 데이터 없음 → 0건(도착 0분이나
 * 다른 차량으로 채우지 않음). 그 밖의 resultCode·HTTP 오류·해석 실패 = UNAVAILABLE, 시간 초과 = TIMEOUT,
 * HTTP 429 = RATE_LIMITED.</li>
 * </ul>
 * 인증키는 요청 주소에만 넣고 로그·예외 메시지에 주소·키를 남기지 않는다.
 */
@Component
class JinjuArrivalClient {

	static final String STOP_PREFIX = "JINJU:stop:";

	static final String ROUTE_PREFIX = "JINJU:route:";

	private static final Logger log = LoggerFactory.getLogger(JinjuArrivalClient.class);

	private static final Pattern NUMERIC = Pattern.compile("\\d{1,10}");

	private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

	private static final ZoneOffset KST = ZoneOffset.ofHours(9);

	/** 원천이 보내는 응답 크기 상한(Data 수집 도구와 같은 2MB). 넘으면 해석하지 않는다. */
	private static final int MAX_BODY_CHARS = 2_000_000;

	private final JinjuSourceProperties properties;

	private final JsonMapper json;

	private final Clock clock;

	private final HttpClient http;

	JinjuArrivalClient(JinjuSourceProperties properties, JsonMapper json, Clock clock) {
		this.properties = properties;
		this.json = json;
		this.clock = clock;
		this.http = HttpClient.newBuilder()
			.connectTimeout(properties.requestTimeout())
			.followRedirects(HttpClient.Redirect.NEVER)
			.build();
	}

	ArrivalSnapshot fetch(String sourceStopId) {
		String bstaSrvcId = bstaSrvcId(sourceStopId);
		String key = properties.serviceKey();
		if (key == null || key.isBlank()) {
			log.warn("Jinju arrival source unavailable: reason=MISSING_SERVICE_KEY");
			throw new ArrivalSourceException(Kind.UNAVAILABLE, "Jinju service key is not configured");
		}
		URI uri = URI.create(properties.baseUrl() + "/getBstaArrival?bstaSrvcId=" + bstaSrvcId + "&serviceKey="
				+ URLEncoder.encode(key, StandardCharsets.UTF_8));
		HttpRequest request = HttpRequest.newBuilder(uri).timeout(properties.requestTimeout()).GET().build();
		HttpResponse<String> response;
		try {
			response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		}
		catch (HttpTimeoutException ex) {
			log.warn("Jinju arrival source failed: stop={} reason=TIMEOUT", bstaSrvcId);
			throw new ArrivalSourceException(Kind.TIMEOUT, "Jinju arrival source timed out");
		}
		catch (IOException ex) {
			log.warn("Jinju arrival source failed: stop={} reason=NETWORK", bstaSrvcId);
			throw new ArrivalSourceException(Kind.UNAVAILABLE, "Jinju arrival source network error");
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new ArrivalSourceException(Kind.UNAVAILABLE, "Jinju arrival request interrupted");
		}
		OffsetDateTime fetchedAt = OffsetDateTime.now(clock);
		return parse(bstaSrvcId, response.statusCode(), response.body(),
				response.headers().firstValue("Retry-After").orElse(null), fetchedAt);
	}

	/** HTTP 상태·본문을 도착 스냅숏으로 바꾼다. 저장된 원본 재생 테스트도 같은 경로를 쓴다. */
	ArrivalSnapshot parse(String bstaSrvcId, int status, String body, String retryAfter, OffsetDateTime fetchedAt) {
		if (status == 429) {
			log.warn("Jinju arrival source failed: stop={} reason=HTTP_429", bstaSrvcId);
			throw new ArrivalSourceException(Kind.RATE_LIMITED, "Jinju arrival source rate limited",
					retryAfterSeconds(retryAfter));
		}
		if (status != 200) {
			log.warn("Jinju arrival source failed: stop={} reason=HTTP_{}", bstaSrvcId, status);
			throw new ArrivalSourceException(Kind.UNAVAILABLE, "Jinju arrival source HTTP " + status);
		}
		JsonNode root = readJson(bstaSrvcId, body);
		String resultCode = root.path("resultCode").asString("");
		String resultMsg = root.path("resultMsg").asString("");
		if ("100".equals(resultCode) && resultMsg.startsWith("[101]")) {
			log.info("Jinju arrival source returned no data: stop={}", bstaSrvcId);
			return new ArrivalSnapshot(null, fetchedAt, List.of());
		}
		if (!"200".equals(resultCode)) {
			log.warn("Jinju arrival source failed: stop={} reason=RESULT_{}", bstaSrvcId, safeCode(resultCode));
			throw new ArrivalSourceException(Kind.UNAVAILABLE, "Jinju arrival source result " + safeCode(resultCode));
		}
		List<SourceArrival> arrivals = new ArrayList<>();
		JsonNode items = root.path("bstaArrival");
		if (items.isObject()) {
			arrivals.add(arrival(items));
		}
		else if (items.isArray()) {
			for (JsonNode item : items) {
				arrivals.add(arrival(item));
			}
		}
		else if (!items.isMissingNode() && !items.isNull()) {
			throw unrecognized(bstaSrvcId);
		}
		return new ArrivalSnapshot(observedAt(root), fetchedAt, List.copyOf(arrivals));
	}

	private static SourceArrival arrival(JsonNode item) {
		String routeNo = text(item, "routeNo");
		String suptNo = text(item, "suptNo");
		String routeId = routeNo == null || suptNo == null ? null : ROUTE_PREFIX + routeNo + ":" + suptNo;
		// vhno(4자리 차량번호)가 있으면 그 차량으로 확정한다(사용자 결정). 번호가 없으면 미확인.
		String vehicleNo = text(item, "vhno");
		return new SourceArrival(routeId, null, null, count(item, "resdlTime"), count(item, "resdlBstaCnt"),
				vehicleNo, vehicleNo == null ? VehicleMatch.UNCERTAIN : VehicleMatch.CONFIRMED);
	}

	/** 원천 timestamp(yyyyMMddHHmmss, KST)를 관측 시각 후보로 옮긴다. 형식이 다르면 null(UNKNOWN). */
	private static OffsetDateTime observedAt(JsonNode root) {
		String value = text(root, "timestamp");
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

	private JsonNode readJson(String bstaSrvcId, String body) {
		if (body == null || body.isBlank() || body.length() > MAX_BODY_CHARS) {
			throw unrecognized(bstaSrvcId);
		}
		try {
			JsonNode root = json.readTree(body);
			if (root == null || !root.isObject()) {
				throw unrecognized(bstaSrvcId);
			}
			return root;
		}
		catch (JacksonException ex) {
			throw unrecognized(bstaSrvcId);
		}
	}

	private static ArrivalSourceException unrecognized(String bstaSrvcId) {
		log.warn("Jinju arrival source failed: stop={} reason=UNRECOGNIZED_RESPONSE", bstaSrvcId);
		return new ArrivalSourceException(Kind.UNAVAILABLE, "Jinju arrival source response not recognized");
	}

	private static String bstaSrvcId(String sourceStopId) {
		String id = sourceStopId == null || !sourceStopId.startsWith(STOP_PREFIX) ? null
				: sourceStopId.substring(STOP_PREFIX.length());
		if (id == null || !NUMERIC.matcher(id).matches()) {
			throw new ArrivalSourceException(Kind.UNAVAILABLE, "not a Jinju stop id");
		}
		return id;
	}

	private static String text(JsonNode item, String field) {
		JsonNode value = item.path(field);
		if (!value.isString() && !value.isNumber()) {
			return null;
		}
		String text = value.asString().strip();
		return text.isEmpty() ? null : text;
	}

	/** 음수·숫자 아님은 모름(null)으로 둔다. */
	private static Integer count(JsonNode item, String field) {
		JsonNode value = item.path(field);
		if (value.isIntegralNumber() && value.canConvertToInt() && value.asInt() >= 0) {
			return value.asInt();
		}
		if (value.isString() && NUMERIC.matcher(value.asString().strip()).matches()) {
			return Integer.valueOf(value.asString().strip());
		}
		return null;
	}

	private static long retryAfterSeconds(String header) {
		if (header == null || !NUMERIC.matcher(header.strip()).matches()) {
			return 0;
		}
		return Long.parseLong(header.strip());
	}

	/** 원천 결과 코드는 로그·예외에 짧은 영숫자만 남긴다. */
	private static String safeCode(String code) {
		String safe = code.replaceAll("[^A-Za-z0-9_]", "");
		return safe.length() > 16 ? safe.substring(0, 16) : safe;
	}
}
