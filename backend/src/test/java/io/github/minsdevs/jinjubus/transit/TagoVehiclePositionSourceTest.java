package io.github.minsdevs.jinjubus.transit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** TAGO 매핑 보조 함수. 정류장 코드와 번호판 매칭 규칙을 고정한다. */
class TagoVehiclePositionSourceTest {

	@Test
	void stopCodeComesFromTheSourceStopId() {
		assertThat(TagoVehiclePositionSource.nodeno("JINJU:stop:35005")).isEqualTo(35005L);
		assertThat(TagoVehiclePositionSource.nodeno("JINJU:stop:1003")).isEqualTo(1003L);
		assertThat(TagoVehiclePositionSource.nodeno("JINJU:stop:abc")).isNull();
		assertThat(TagoVehiclePositionSource.nodeno(null)).isNull();
	}

	@Test
	void plateMatchesByTrailingDigits() {
		assertThat(TagoVehiclePositionSource.plateMatches("경남71자5428", "5428")).isTrue();
		assertThat(TagoVehiclePositionSource.plateMatches("경남71자5428", "5429")).isFalse();
		assertThat(TagoVehiclePositionSource.plateMatches("경남71자15428", "5428")).isFalse();
		assertThat(TagoVehiclePositionSource.plateMatches(null, "5428")).isFalse();
	}
}
