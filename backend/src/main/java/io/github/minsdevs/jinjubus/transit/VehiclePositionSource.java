package io.github.minsdevs.jinjubus.transit;

import java.time.OffsetDateTime;

/**
 * 탑승 중인 차량의 현재(직전 통과) 정류장을 원천에서 가져온다(MIN-57). 원천 ID 그대로 돌려주고, occurrence·남은 정류장
 * 계산은 RideProgressService가 DB 기준으로 한다.
 */
public interface VehiclePositionSource {

	/**
	 * @return 이 데이터 종류에 쓸 수 있는 위치 원천이 없으면 null. 있으면 스냅숏(차량이 원천에 없으면 position null)
	 * @throws ArrivalSource.ArrivalSourceException 원천 지연·실패
	 */
	PositionSnapshot locate(SourceMode mode, String sourceRouteId, String direction, String vehicleNo);

	/**
	 * @param observedAt 원천이 알려준 관측 시각. 없으면 null(수신 시각으로 채우지 않음)
	 * @param position 원천에서 찾지 못하면 null
	 */
	/** 위치 원천을 미리 받아 둔다(탑승 직후 첫 조회가 느리지 않게). 기본은 아무것도 하지 않는다. */
	default void warm(SourceMode mode, String sourceRouteId, String direction) {
	}

	record PositionSnapshot(OffsetDateTime observedAt, OffsetDateTime fetchedAt, VehiclePosition position) {
	}

	/**
	 * @param sourceRouteId 차량이 실제로 운행 중이라고 원천이 알려준 노선
	 * @param direction 원천 방향 값. 확인되지 않으면 null
	 * @param sourceStopId 직전 통과 정류장의 원천 ID
	 * @param stopSequence 같은 정류장을 두 번 지날 때 어느 순서인지(원천이 알려줄 때만)
	 */
	record VehiclePosition(String sourceRouteId, String direction, String sourceStopId, Integer stopSequence) {
	}
}
