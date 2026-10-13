package io.github.minsdevs.jinjubus.rating;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.minsdevs.jinjubus.rating.RatingReadRepository.ScoredAt;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 가중 점수 계산을 손으로 계산한 고정 사례(src/test/resources/rating/weighted-score-cases.json)와 대조한다.
 * 같은 파일을 Data MIN-60의 입력으로 넘긴다.
 */
class RatingPolicyCasesTest {

	private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-10-16T09:00:00+09:00");

	@Test
	void weightedScoreMatchesHandCalculatedCases() throws Exception {
		JsonNode fixture;
		try (InputStream in = getClass().getResourceAsStream("/rating/weighted-score-cases.json")) {
			fixture = JsonMapper.builder().build().readTree(in);
		}
		assertThat(fixture.get("policyVersion").asString()).isEqualTo(RatingProperties.DEFAULT_POLICY_VERSION);
		double halfLife = fixture.get("halfLifeDays").asDouble();
		assertThat(halfLife).isEqualTo(7);
		assertThat(fixture.get("cases")).hasSizeGreaterThanOrEqualTo(5);

		for (JsonNode c : fixture.get("cases")) {
			List<ScoredAt> ratings = new ArrayList<>();
			for (JsonNode r : c.get("ratings")) {
				long millis = Math.round(r.get("ageDays").asDouble() * Duration.ofDays(1).toMillis());
				ratings.add(new ScoredAt(r.get("score").asInt(), NOW.minus(Duration.ofMillis(millis))));
			}
			BigDecimal score = RatingReadService.weightedScore(ratings, NOW, halfLife);
			assertThat(score).as(c.get("name").asString()).isEqualByComparingTo(c.get("expectedScore").asString());
		}
	}
}
