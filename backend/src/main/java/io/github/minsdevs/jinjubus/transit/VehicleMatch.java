package io.github.minsdevs.jinjubus.transit;

/** 도착 후보와 실제 차량의 연결 결과. 원천 ID 후보 일치만으로 CONFIRMED로 올리지 않는다(MIN-39/MIN-52). */
public enum VehicleMatch {
	CONFIRMED, UNCERTAIN, UNMATCHED
}
