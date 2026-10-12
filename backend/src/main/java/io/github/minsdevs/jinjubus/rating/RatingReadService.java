package io.github.minsdevs.jinjubus.rating;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.stereotype.Service;

import io.github.minsdevs.jinjubus.common.Ids;
import io.github.minsdevs.jinjubus.rating.RatingReadRepository.ScoredAt;
import io.github.minsdevs.jinjubus.rating.RatingSummary.DisplayState;

/**
 * 차량(노선 기준) 평가 요약·상세 계산. 정책: 최근 30일, 5건부터 공개, 점수 = Σ(별점×w)/Σw,
 * w = 2^(-경과일/반감기), 소수 첫째 자리 반올림. 평가 저장·공개 자격 판정은 MIN-53에서 한다.
 */
@Service
public class RatingReadService {

	public static final int MINIMUM_COUNT = 5;

	public static final int WINDOW_DAYS = 30;

	private static final double MILLIS_PER_DAY = Duration.ofDays(1).toMillis();

	private final RatingReadRepository repository;

	private final RatingProperties properties;

	private final Clock clock;

	RatingReadService(RatingReadRepository repository, RatingProperties properties, Clock clock) {
		this.repository = repository;
		this.properties = properties;
		this.clock = clock;
	}

	public RatingSummary summary(long vehicleId, long routeId) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		return summarize(vehicleId, routeId, repository.publicRatings(routeId, vehicleId, windowStart(now), now), now);
	}

	RatingDetail detail(long vehicleId, long routeId) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		RatingSummary summary = summarize(vehicleId, routeId,
				repository.publicRatings(routeId, vehicleId, windowStart(now), now), now);
		// 5건 미만이면 사유 건수도 비운다.
		List<RatingDetail.ReasonCount> reasons = summary.displayState() == DisplayState.PUBLISHED
				? repository.reasonCounts(routeId, vehicleId, windowStart(now), now) : List.of();
		return new RatingDetail(summary, reasons);
	}

	private RatingSummary summarize(long vehicleId, long routeId, List<ScoredAt> ratings, OffsetDateTime now) {
		int count = ratings.size();
		DisplayState state = count == 0 ? DisplayState.NO_RATINGS
				: count < MINIMUM_COUNT ? DisplayState.INSUFFICIENT : DisplayState.PUBLISHED;
		BigDecimal score = state == DisplayState.PUBLISHED ? weightedScore(ratings, now, properties.halfLifeDays())
				: null;
		return new RatingSummary(Ids.format(vehicleId), Ids.format(routeId), state, count, score, MINIMUM_COUNT,
				WINDOW_DAYS);
	}

	/** 점수 = Σ(별점×w)/Σw, w = 2^(-경과일/반감기), 소수 첫째 자리 반올림(HALF_UP). 경과일은 밀리초까지 반영한다. */
	static BigDecimal weightedScore(List<ScoredAt> ratings, OffsetDateTime now, double halfLifeDays) {
		double weighted = 0;
		double weights = 0;
		for (ScoredAt rating : ratings) {
			double ageDays = Math.max(0, Duration.between(rating.createdAt(), now).toMillis() / MILLIS_PER_DAY);
			double w = Math.pow(2, -ageDays / halfLifeDays);
			weighted += rating.score() * w;
			weights += w;
		}
		return BigDecimal.valueOf(weighted / weights).setScale(1, RoundingMode.HALF_UP);
	}

	private static OffsetDateTime windowStart(OffsetDateTime now) {
		return now.minusDays(WINDOW_DAYS);
	}
}
