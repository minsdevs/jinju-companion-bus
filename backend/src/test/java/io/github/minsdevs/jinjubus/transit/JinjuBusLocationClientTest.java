package io.github.minsdevs.jinjubus.transit;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/**
 * LIVE 위치 원천(getBusLoc) 파싱. Data가 저장한 실제 응답을 재생하고 공공 API는 호출하지 않는다.
 */
class JinjuBusLocationClientTest {

	private static final Path FIXTURE = Path.of("..", "data", "fixtures",
			"min48-20261017-164736-concurrent-other-routes-v3", "001-location-120-0.json");

	private final JsonMapper json = JsonMapper.builder().build();

	private JinjuBusLocationClient client() {
		return new JinjuBusLocationClient(new JinjuSourceProperties("http://127.0.0.1:1", "test", java.time.Duration.ofSeconds(5)), json);
	}

	private String recordedResponse() throws Exception {
		return json.writeValueAsString(json.readTree(FIXTURE.toFile()).get("response"));
	}

	@Test
	void recordedVehicleBecomesLastPassedStop() throws Exception {
		var located = client().parse("JINJU:route:120:0", "5442", recordedResponse());

		assertThat(located).isPresent();
		assertThat(located.get().sourceStopId()).isEqualTo("JINJU:stop:2118");
		assertThat(located.get().sourceRouteId()).isEqualTo("JINJU:route:120:0");
		assertThat(located.get().observedAt()).isEqualTo(OffsetDateTime.parse("2026-10-17T17:05:00+09:00"));
	}

	@Test
	void unknownVehicleOrBadBodyIsEmpty() throws Exception {
		assertThat(client().parse("JINJU:route:120:0", "9999", recordedResponse())).isEmpty();
		assertThat(client().parse("JINJU:route:120:0", "5442", "{\"resultCode\":\"100\"}")).isEmpty();
		assertThat(client().parse("JINJU:route:120:0", "5442", "")).isEmpty();
	}
}
