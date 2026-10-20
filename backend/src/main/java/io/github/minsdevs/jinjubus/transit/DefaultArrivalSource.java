package io.github.minsdevs.jinjubus.transit;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * 현재 도착 원천.
 * <ul>
 * <li>LIVE: 진주시 정류소 도착 원천(JinjuArrivalClient, MIN-57). 같은 정류장 요청은 LiveArrivalCache로 묶는다.
 * 인증키가 없거나 원천이 실패하면 ArrivalSourceException(504·429)이다.</li>
 * <li>DEMO: jinjubus.demo.arrivals-resource의 고정 fixture. 설정이 없거나 fixture에 없는 정류장은 0건이며
 * 관측 시각도 null(UNKNOWN)이다.</li>
 * </ul>
 */
@Component
class DefaultArrivalSource implements ArrivalSource {

	private final Clock clock;

	private final Map<String, DemoStop> demoStops;

	private final JinjuArrivalClient jinju;

	private final LiveArrivalCache live;

	DefaultArrivalSource(Clock clock, DemoProperties demo, DataProperties data, JinjuArrivalClient jinju,
			ResourceLoader resources, JsonMapper json) {
		this.clock = clock;
		this.demoStops = loadDemo(demo.arrivalsResource(), resources, json);
		this.jinju = jinju;
		this.live = new LiveArrivalCache(clock, data.arrivalCacheTtl());
	}

	@Override
	public ArrivalSnapshot fetch(SourceMode mode, String sourceStopId) {
		if (mode == SourceMode.LIVE) {
			return live.get(sourceStopId, jinju::fetch);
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
