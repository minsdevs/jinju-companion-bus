package io.github.minsdevs.jinjubus.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSnapshot;
import io.github.minsdevs.jinjubus.transit.ArrivalSource.ArrivalSourceException;
import tools.jackson.databind.json.JsonMapper;

/** 기본 원천: LIVE는 진주 원천(인증키 필요, 원본 재생은 JinjuArrivalClientTest), DEMO는 bootTestRun용 fixture. */
class DefaultArrivalSourceTest {

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-12T00:00:00Z"), ZoneId.of("Asia/Seoul"));

	private DefaultArrivalSource source(String location) {
		JsonMapper json = JsonMapper.builder().build();
		JinjuArrivalClient jinju = new JinjuArrivalClient(
				new JinjuSourceProperties("http://127.0.0.1:9", null, Duration.ofSeconds(1)), json, clock);
		return new DefaultArrivalSource(clock, new DemoProperties(location, null),
				new DataProperties(SourceMode.DEMO, null, null), jinju, new DefaultResourceLoader(), json);
	}

	@Test
	void liveWithoutServiceKeyOrJinjuStopIsUnavailable() {
		ArrivalSource source = source("classpath:demo/arrivals.json");

		assertThatThrownBy(() -> source.fetch(SourceMode.LIVE, "JINJU:stop:35005"))
			.isInstanceOfSatisfying(ArrivalSourceException.class,
					ex -> assertThat(ex.kind()).isEqualTo(ArrivalSourceException.Kind.UNAVAILABLE));
		assertThatThrownBy(() -> source.fetch(SourceMode.LIVE, "DEMO-S1"))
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
