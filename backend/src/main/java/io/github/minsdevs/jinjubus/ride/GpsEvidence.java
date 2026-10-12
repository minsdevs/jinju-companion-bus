package io.github.minsdevs.jinjubus.ride;

/**
 * 탑승 확인 때의 GPS 보조 근거. 좌표는 저장하지 않고 판정·거리·정확도(정수 m)만 남긴다.
 * GPS는 차량 확인 방법이 아니므로 SUPPORTS여도 차량 확인 결과를 올리지 않는다.
 */
record GpsEvidence(String evidence, Integer distanceM, Integer accuracyM) {

	private static final double EARTH_RADIUS_M = 6_371_008.8;

	static GpsEvidence unavailable() {
		return new GpsEvidence("UNAVAILABLE", null, null);
	}

	static GpsEvidence evaluate(double lat, double lng, double accuracyM, Double stopLat, Double stopLng,
			GpsProperties properties) {
		int accuracy = (int) Math.round(accuracyM);
		if (stopLat == null || stopLng == null) {
			return new GpsEvidence("INCONCLUSIVE", null, accuracy);
		}
		int distance = (int) Math.round(distanceM(lat, lng, stopLat, stopLng));
		Integer maxDistance = properties.evidenceMaxDistanceM();
		Integer maxAccuracy = properties.maxAccuracyM();
		if (maxDistance == null || maxAccuracy == null || accuracy > maxAccuracy) {
			return new GpsEvidence("INCONCLUSIVE", distance, accuracy);
		}
		return new GpsEvidence(distance <= maxDistance ? "SUPPORTS" : "CONTRADICTS", distance, accuracy);
	}

	private static double distanceM(double lat1, double lng1, double lat2, double lng2) {
		double dLat = Math.toRadians(lat2 - lat1);
		double dLng = Math.toRadians(lng2 - lng1);
		double a = Math.pow(Math.sin(dLat / 2), 2)
				+ Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLng / 2), 2);
		return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(a));
	}
}
