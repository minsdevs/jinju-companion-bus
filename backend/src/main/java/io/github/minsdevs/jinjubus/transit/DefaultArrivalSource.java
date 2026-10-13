package io.github.minsdevs.jinjubus.transit;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * 현재 도착 원천.
 * <ul>
 * <li>LIVE: 실시간 adapter는 MIN-52 이후 연결한다. 그 전에는 원천을 쓸 수 없음(504 UPSTREAM_TIMEOUT)으로 응답한다.</li>
 * <li>DEMO: jinjubus.demo.arrivals-resource의 고정 fixture. 설정이 없거나 fixture에 없는 정류장은 0건이며
 * 관측 시각도 null(UNKNOWN)이다.</li>
 * </ul>
 */
@Component
class DefaultArrivalSource implements ArrivalSource {

	private static final Logger log = LoggerFactory.getLogger(DefaultArrivalSource.class);

	private final Clock clock;

	private final Map<String, DemoStop> demoStops;

	DefaultArrivalSource(Clock clock, DemoProperties demo, ResourceLoader resources, JsonMapper json) {
		this.clock = clock;
		this.demoStops = loadDemo(demo.arrivalsResource(), resources, json);
	}

	@Override
	public ArrivalSnapshot fetch(SourceMode mode, String sourceStopId) {
		if (mode == SourceMode.LIVE) {
			log.warn("LIVE arrival source is not connected yet (MIN-52)");
			throw new ArrivalSourceException(ArrivalSourceException.Kind.UNAVAILABLE, "LIVE adapter not connected");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		DemoStop stop = demoStops.get(sourceStopId);
		if (stop == null) {
			return new ArrivalSnapshot(null, now, List.of());
		}
		OffsetDateTime observedAt = stop.observedSecondsAgo() == null ? null : now.minusSeconds(stop.observedSecondsAgo());
		return new ArrivalSnapshot(observedAt, now, stop.arrivals() == null ? List.of() : stop.arrivals());
	}

	private static Map<String, DemoStop> loadDemo(String location, ResourceLoader resources, JsonMapper json) {
		if (location == null || location.isBlank()) {
			return Map.of();
		}
		try (InputStream in = resources.getResource(location).getInputStream()) {
			DemoFixture fixture = json.readValue(in, DemoFixture.class);
			return fixture.stops() == null ? Map.of() : Map.copyOf(fixture.stops());
		}
		catch (IOException ex) {
			throw new IllegalStateException("DEMO 도착 fixture를 읽지 못했습니다: " + location, ex);
		}
	}

	/** DEMO fixture 형식: {"stops": {"원천 정류장 ID": {"observedSecondsAgo": 5, "arrivals": [SourceArrival...]}}} */
	record DemoFixture(Map<String, DemoStop> stops) {
	}

	record DemoStop(Long observedSecondsAgo, List<SourceArrival> arrivals) {
	}
}
