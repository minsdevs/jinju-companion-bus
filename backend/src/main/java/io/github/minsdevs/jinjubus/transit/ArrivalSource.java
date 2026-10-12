package io.github.minsdevs.jinjubus.transit;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 정류장 하나의 도착 예정 정보를 원천에서 가져온다. 원천 값은 원천 ID 그대로 돌려주고,
 * 서버 ID 연결·방향/탑승 위치 검증·평가 요약은 ArrivalService가 DB 기준으로 한다.
 */
public interface ArrivalSource {

	/**
	 * @throws ArrivalSourceException 원천 지연·실패·호출 제한
	 */
	ArrivalSnapshot fetch(SourceMode mode, String sourceStopId);

	/**
	 * @param observedAt 원천이 알려준 관측 시각. 없으면 null(수신 시각으로 채우지 않음)
	 * @param fetchedAt 서버가 원천에서 받은 시각
	 */
	record ArrivalSnapshot(OffsetDateTime observedAt, OffsetDateTime fetchedAt, List<SourceArrival> arrivals) {
	}

	/**
	 * 원천의 도착 후보 하나. 확인되지 않은 값은 null이다.
	 *
	 * @param direction 원천 방향 값(정규화 전). DB route_stop에 같은 값이 있어야 검증된 방향으로 본다
	 * @param stopSequence 같은 노선·방향에서 이 정류장을 두 번 지날 때 어느 순서인지(원천이 알려줄 때만)
	 * @param etaSeconds 단위가 초로 확인된 값만. 단위 미확인이면 null
	 */
	record SourceArrival(String sourceRouteId, String direction, Integer stopSequence, Integer etaSeconds,
			Integer remainingStops, String vehicleNo, VehicleMatch vehicleMatch) {
	}

	class ArrivalSourceException extends RuntimeException {

		public enum Kind {
			TIMEOUT, UNAVAILABLE, RATE_LIMITED
		}

		private final Kind kind;

		private final long retryAfterSeconds;

		public ArrivalSourceException(Kind kind, String message) {
			this(kind, message, 0);
		}

		public ArrivalSourceException(Kind kind, String message, long retryAfterSeconds) {
			super(message);
			this.kind = kind;
			this.retryAfterSeconds = retryAfterSeconds;
		}

		public Kind kind() {
			return kind;
		}

		public long retryAfterSeconds() {
			return retryAfterSeconds;
		}
	}
}
