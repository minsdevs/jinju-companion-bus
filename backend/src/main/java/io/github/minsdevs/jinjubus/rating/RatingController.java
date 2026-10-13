package io.github.minsdevs.jinjubus.rating;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.minsdevs.jinjubus.auth.InstallationTokenFilter;
import io.github.minsdevs.jinjubus.common.ApiException;
import io.github.minsdevs.jinjubus.rating.RatingWriteRepository.StoredRating;

/** 평가 사유 목록과 평가 제출(MIN-53). 응답에 기타 글은 없다(hasOtherText만). */
@RestController
class RatingController {

	private final RatingWriteService ratings;

	private final Clock clock;

	RatingController(RatingWriteService ratings, Clock clock) {
		this.ratings = ratings;
		this.clock = clock;
	}

	@GetMapping("/api/v1/rating-reasons")
	ReasonList reasons() {
		return new ReasonList(ratings.reasons().stream().map(r -> new Reason(r.code(), r.label(), r.allowsText())).toList());
	}

	@PostMapping("/api/v1/rides/{rideId}/rating")
	ResponseEntity<Rating> submit(@RequestAttribute(InstallationTokenFilter.INSTALLATION_ID_ATTRIBUTE) String installationId,
			@PathVariable String rideId, @RequestBody(required = false) RatingRequest request) {
		UUID ride;
		try {
			ride = UUID.fromString(rideId);
		}
		catch (IllegalArgumentException ex) {
			throw ApiException.notFound();
		}
		if (request == null) {
			throw ApiException.validation("body", "요청 본문이 필요합니다.");
		}
		RatingWriteService.Submitted submitted = ratings.submit(UUID.fromString(installationId), ride, request.score(),
				request.reasonCodes(), request.otherText());
		return ResponseEntity.status(submitted.created() ? HttpStatus.CREATED : HttpStatus.OK)
			.body(view(submitted.rating()));
	}

	private Rating view(StoredRating stored) {
		return new Rating(stored.rideId(), stored.score(), stored.reasonCodes(), stored.otherText() != null,
				stored.publicEligible(), stored.excludedReason(),
				stored.createdAt().atZoneSameInstant(clock.getZone()).toOffsetDateTime());
	}

	record RatingRequest(BigDecimal score, List<String> reasonCodes, String otherText) {
	}

	record ReasonList(List<Reason> items) {
	}

	record Reason(String code, String label, boolean allowsText) {
	}

	record Rating(UUID rideId, int score, List<String> reasonCodes, boolean hasOtherText, boolean publicEligible,
			String excludedReason, OffsetDateTime createdAt) {
	}
}
