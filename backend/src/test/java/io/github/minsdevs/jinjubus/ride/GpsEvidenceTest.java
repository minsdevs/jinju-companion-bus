package io.github.minsdevs.jinjubus.ride;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** GPS 보조 근거 판정. 기준값이 정해지지 않았으면(MIN-48 전) 위치를 받아도 판정하지 않는다. */
class GpsEvidenceTest {

	private static final GpsProperties UNSET = new GpsProperties(null, null);

	private static final GpsProperties SET = new GpsProperties(50, 30);

	@Test
	void unsetThresholdsAreInconclusiveButKeepDistance() {
		GpsEvidence evidence = GpsEvidence.evaluate(35.1536, 128.0985, 15, 35.1535, 128.0985, UNSET);

		assertThat(evidence.evidence()).isEqualTo("INCONCLUSIVE");
		assertThat(evidence.distanceM()).isBetween(10, 12);
		assertThat(evidence.accuracyM()).isEqualTo(15);
	}

	@Test
	void stopWithoutCoordinatesIsInconclusiveWithoutDistance() {
		GpsEvidence evidence = GpsEvidence.evaluate(35.1536, 128.0985, 15, null, null, SET);

		assertThat(evidence.evidence()).isEqualTo("INCONCLUSIVE");
		assertThat(evidence.distanceM()).isNull();
	}

	@Test
	void boundaryDistanceSupportsAndBeyondContradicts() {
		// 위도 0.00045° ≈ 50m
		assertThat(GpsEvidence.evaluate(35.15395, 128.0985, 30, 35.1535, 128.0985, SET).evidence())
			.isEqualTo("SUPPORTS");
		assertThat(GpsEvidence.evaluate(35.1540, 128.0985, 30, 35.1535, 128.0985, SET).evidence())
			.isEqualTo("CONTRADICTS");
		assertThat(GpsEvidence.evaluate(35.1535, 128.0985, 31, 35.1535, 128.0985, SET).evidence())
			.isEqualTo("INCONCLUSIVE");
	}

	@Test
	void missingLocationIsUnavailable() {
		assertThat(GpsEvidence.unavailable().evidence()).isEqualTo("UNAVAILABLE");
	}
}
