package io.github.minsdevs.jinjubus.transit;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Map;

import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * 현재 차량 위치 원천.
 * <ul>
 * <li>LIVE: 쓰지 않는다(null). 진주 위치 원천(getBusLoc)은 방향(drctNm↔drct) 대응·관측 시각(altrDtm)·차량 신원이
 * 미확인이고 G1이 FAIL_FOR_LIVE라(MIN-43·52·63) 남은 정류장·하차 알림에 쓸 수 없다. LIVE Ride는 차량도 확정되지 않는다.</li>
 * <li>DEMO: jinjubus.demo.vehicles-resource의 고정 fixture. 설정이 없으면 null, fixture에 없는 차량은 position null.</li>
 * </ul>
 */
@Component
class DefaultVehiclePositionSource implements VehiclePositionSource {

	private final Clock clock;

	private final Map<String, DemoVehicle> demoVehicles;

	DefaultVehiclePositionSource(Clock clock, DemoProperties demo, ResourceLoader resources, JsonMapper json) {
		this.clock = clock;
		this.demoVehicles = loadDemo(demo.vehiclesResource(), resources, json);
	}

	@Override
	public PositionSnapshot locate(SourceMode mode, String sourceRouteId, String vehicleNo) {
		if (mode == SourceMode.LIVE || demoVehicles == null) {
			return null;
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		DemoVehicle vehicle = vehicleNo == null ? null : demoVehicles.get(vehicleNo);
		if (vehicle == null) {
			return new PositionSnapshot(null, now, null);
		}
		OffsetDateTime observedAt = vehicle.observedSecondsAgo() == null ? null
				: now.minusSeconds(vehicle.observedSecondsAgo());
		return new PositionSnapshot(observedAt, now, new VehiclePosition(vehicle.sourceRouteId(), vehicle.direction(),
				vehicle.sourceStopId(), vehicle.stopSequence()));
	}

	private static Map<String, DemoVehicle> loadDemo(String location, ResourceLoader resources, JsonMapper json) {
		if (location == null || location.isBlank()) {
			return null;
		}
		try (InputStream in = resources.getResource(location).getInputStream()) {
			DemoFixture fixture = json.readValue(in, DemoFixture.class);
			return fixture.vehicles() == null ? Map.of() : Map.copyOf(fixture.vehicles());
		}
		catch (IOException ex) {
			throw new IllegalStateException("DEMO 차량 위치 fixture를 읽지 못했습니다: " + location, ex);
		}
	}

	/**
	 * DEMO fixture 형식: {"vehicles": {"차량번호": {"sourceRouteId": "...", "direction": "0", "sourceStopId": "...",
	 * "stopSequence": null, "observedSecondsAgo": 5}}}
	 */
	record DemoFixture(Map<String, DemoVehicle> vehicles) {
	}

	record DemoVehicle(String sourceRouteId, String direction, String sourceStopId, Integer stopSequence,
			Long observedSecondsAgo) {
	}
}
