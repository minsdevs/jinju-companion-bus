package io.github.minsdevs.jinjubus.rating;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.minsdevs.jinjubus.common.ApiException;
import io.github.minsdevs.jinjubus.rating.RatingWriteRepository.RatingReasonRow;
import io.github.minsdevs.jinjubus.rating.RatingWriteRepository.RideForRating;
import io.github.minsdevs.jinjubus.rating.RatingWriteRepository.StoredRating;
import io.github.minsdevs.jinjubus.ride.RideViews;

/**
 * 평가 저장(MIN-53).
 * <ul>
 * <li>자기 설치의 COMPLETED Ride만, Ride당 1회. 다른 설치·없는 Ride는 404, 완료 전·취소·만료는 409.</li>
 * <li>점수 1~5 정수. 1~4점은 사유 1개 이상(여러 개 가능), 5점은 사유 없음. 사유는 사용 중인 코드만, 중복 금지.</li>
 * <li>기타 글은 OTHER를 골랐을 때만, 앞뒤 공백을 뺀 1~100자, 제어문자 금지. 공백만 보내면 글 없음으로 본다.
 * 비공개 저장이며 응답·공개 화면·로그에 내보내지 않는다(hasOtherText만).</li>
 * <li>같은 내용 재전송(재시도·동시 요청)은 처음 저장본을 200으로, 다른 내용은 409. 평가는 rideId로 묶여 새 Ride·평가를 만들지 않는다.</li>
 * <li>공개 자격: DEMO → DEMO_DATA, 차량 CONFIRMED 아님 → VEHICLE_NOT_CONFIRMED. 저장은 하되 공개 집계에서 빠진다.</li>
 * </ul>
 */
@Service
class RatingWriteService {

	static final String OTHER = "OTHER";

	private static final int MAX_OTHER_TEXT = 100;

	private final RatingWriteRepository ratings;

	private final Clock clock;

	RatingWriteService(RatingWriteRepository ratings, Clock clock) {
		this.ratings = ratings;
		this.clock = clock;
	}

	List<RatingReasonRow> reasons() {
		return ratings.activeReasons();
	}

	@Transactional
	Submitted submit(UUID installationId, UUID rideId, BigDecimal scoreValue, List<String> reasonCodes,
			String otherTextValue) {
		RideForRating ride = ratings.findRide(installationId, rideId).orElseThrow(ApiException::notFound);
		Request request = validate(scoreValue, reasonCodes, otherTextValue);
		if (!"COMPLETED".equals(ride.status())) {
			throw ApiException.conflict("하차를 마친 탑승만 평가할 수 있습니다.");
		}
		boolean eligible = RideViews.publicEligible(ride.sourceMode(), ride.verificationResult(), ride.vehicleId());
		String excluded = eligible ? null : "DEMO".equals(ride.sourceMode()) ? "DEMO_DATA" : "VEHICLE_NOT_CONFIRMED";

		Optional<Long> inserted = ratings.insert(rideId, request.score(), request.otherText(), eligible, excluded,
				OffsetDateTime.now(clock));
		if (inserted.isPresent()) {
			ratings.insertReasons(inserted.get(), request.reasonCodes());
			return new Submitted(ratings.findByRide(rideId).orElseThrow(), true);
		}
		StoredRating existing = ratings.findByRide(rideId).orElseThrow();
		if (!sameContent(existing, request)) {
			throw ApiException.conflict("이미 다른 내용으로 평가했습니다.");
		}
		return new Submitted(existing, false);
	}

	private Request validate(BigDecimal scoreValue, List<String> reasonCodes, String otherTextValue) {
		if (scoreValue == null) {
			throw ApiException.validation("score", "필수 값입니다.");
		}
		int score;
		try {
			score = scoreValue.intValueExact();
		}
		catch (ArithmeticException ex) {
			throw ApiException.validation("score", "1~5 정수여야 합니다.");
		}
		if (score < 1 || score > 5) {
			throw ApiException.validation("score", "1~5 정수여야 합니다.");
		}
		if (reasonCodes == null) {
			throw ApiException.validation("reasonCodes", "필수 값입니다. 사유가 없으면 빈 배열을 보내 주세요.");
		}
		if (reasonCodes.stream().anyMatch(Objects::isNull) || new HashSet<>(reasonCodes).size() != reasonCodes.size()) {
			throw ApiException.validation("reasonCodes", "같은 사유를 두 번 보낼 수 없습니다.");
		}
		Map<String, RatingReasonRow> active = ratings.activeReasons()
			.stream()
			.collect(Collectors.toMap(RatingReasonRow::code, Function.identity()));
		if (!active.keySet().containsAll(reasonCodes)) {
			throw ApiException.validation("reasonCodes", "사용할 수 없는 사유가 있습니다.");
		}
		if (score == 5 && !reasonCodes.isEmpty()) {
			throw ApiException.validation("reasonCodes", "5점은 사유 없이 보내 주세요.");
		}
		if (score < 5 && reasonCodes.isEmpty()) {
			throw ApiException.validation("reasonCodes", "1~4점은 사유를 1개 이상 골라야 합니다.");
		}
		String otherText = otherTextValue == null ? null : otherTextValue.strip();
		if (otherText != null && otherText.isEmpty()) {
			otherText = null;
		}
		if (otherText != null) {
			boolean textAllowed = reasonCodes.stream().anyMatch(code -> active.get(code).allowsText());
			if (!textAllowed) {
				throw ApiException.validation("otherText", "기타를 고른 경우에만 글을 쓸 수 있습니다.");
			}
			if (otherText.codePointCount(0, otherText.length()) > MAX_OTHER_TEXT) {
				throw ApiException.validation("otherText", "100자 이하로 써 주세요.");
			}
			if (otherText.codePoints().anyMatch(Character::isISOControl)) {
				throw ApiException.validation("otherText", "줄바꿈·제어문자는 쓸 수 없습니다.");
			}
		}
		return new Request(score, List.copyOf(reasonCodes), otherText);
	}

	private static boolean sameContent(StoredRating existing, Request request) {
		Set<String> stored = new HashSet<>(existing.reasonCodes());
		return existing.score() == request.score() && stored.equals(new HashSet<>(request.reasonCodes()))
				&& Objects.equals(existing.otherText(), request.otherText());
	}

	private record Request(int score, List<String> reasonCodes, String otherText) {
	}

	record Submitted(StoredRating rating, boolean created) {
	}
}
