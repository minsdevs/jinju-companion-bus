package io.github.minsdevs.jinjubus.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSnapshot;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException;
import tools.jackson.databind.json.JsonMapper;

/** 현재 기본 원천: LIVE는 adapter 연결 전(MIN-52)이라 실패, DEMO는 bootTestRun용 fixture를 그대로 돌려준다. */
class DefaultArrivalSourceTest {

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-12T00:00:00Z"), ZoneId.of("Asia/Seoul"));

	private DefaultArrivalSource source(String location) {
		return new DefaultArrivalSource(clock, new DemoProperties(location), new DefaultResourceLoader(),
				JsonMapper.builder().build());
	}

	@Test
	void liveIsNotConnectedYet() {
		assertThatThrownBy(() -> source("classpath:demo/arrivals.json").fetch(SourceMode.LIVE, "DEMO-S1"))
			.isInstanceOfSatisfying(ArrivalSourceException.class,
					ex -> assertThat(ex.kind()).isEqualTo(ArrivalSourceException.Kind.UNAVAILABLE));
	}

	@Test
	void demoFixtureKeepsUnconfirmedValuesNull() {
		ArrivalSource demo = source("classpath:demo/arrivals.json");

		ArrivalSnapshot s1 = demo.fetch(SourceMode.DEMO, "DEMO-S1");
		assertThat(s1.observedAt()).hasToString("2026-10-12T08:59:55+09:00");
		assertThat(s1.fetchedAt()).hasToString("2026-10-12T09:00+09:00");
		assertThat(s1.arrivals()).hasSize(3);
		assertThat(s1.arrivals().get(0).vehicleMatch()).isEqualTo(VehicleMatch.CONFIRMED);

		ArrivalSnapshot s2 = demo.fetch(SourceMode.DEMO, "DEMO-S2");
		assertThat(s2.observedAt()).isNull();
		assertThat(s2.arrivals().get(0).etaSeconds()).isNull();
	}

	@Test
	void demoStopWithoutFixtureHasNoArrivalsAndNoObservationTime() {
		ArrivalSnapshot snapshot = source(null).fetch(SourceMode.DEMO, "ANY");

		assertThat(snapshot.arrivals()).isEmpty();
		assertThat(snapshot.observedAt()).isNull();
	}

	@Test
	void missingFixtureFailsAtStartup() {
		assertThatThrownBy(() -> source("classpath:demo/missing.json")).isInstanceOf(IllegalStateException.class);
	}
}
