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
 * <li>LIVE: 진주 위치 원천(getBusLoc)에서 Ride 차량번호(vhno)와 같은 버스의 마지막 통과 정류소를 쓴다. 방향 코드는
 * 주지 않으므로(계통이 한 방향) 방향은 null로 두고 Ride 쪽에서 유일 occurrence로 판단한다. 차량 신원은 여전히
 * 추정이며 G1 관련 정책은 백엔드 담당 확인이 필요하다.</li>
 * <li>DEMO: jinjubus.demo.vehicles-resource의 고정 fixture. 설정이 없으면 null, fixture에 없는 차량은 position null.</li>
 * </ul>
 */
@Component
class DefaultVehiclePositionSource implements VehiclePositionSource {

	private final Clock clock;

	private final Map<String, DemoVehicle> demoVehicles;

	private final JinjuBusLocationClient liveLocations;

	private final TagoVehiclePositionSource tago;

	private final String livePositionMode;

	DefaultVehiclePositionSource(Clock clock, DemoProperties demo, ResourceLoader resources, JsonMapper json,
			JinjuBusLocationClient liveLocations, TagoVehiclePositionSource tago,
			@org.springframework.beans.factory.annotation.Value("${jinjubus.source.position:jinju}") String livePositionMode) {
		this.clock = clock;
		this.demoVehicles = loadDemo(demo.vehiclesResource(), resources, json);
		this.liveLocations = liveLocations;
		this.tago = tago;
		this.livePositionMode = livePositionMode;
	}

	@Override
	public void warm(SourceMode mode, String sourceRouteId, String direction) {
		if (mode == SourceMode.LIVE && "tago".equalsIgnoreCase(livePositionMode)) {
			tago.warm(sourceRouteId);
		}
	}

	@Override
	public PositionSnapshot locate(SourceMode mode, String sourceRouteId, String direction, String vehicleNo) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		if (mode == SourceMode.LIVE) {
			if ("tago".equalsIgnoreCase(livePositionMode)) {
				// TAGO는 관측 시각을 주지 않으므로 조회 시각을 관측 시각으로 쓴다.
				// TAGO에 없는 노선(5003·1004·7000 등 실측)은 진주 위치 원천으로 넘어간다.
				var snapshot = tago.locate(sourceRouteId, direction, vehicleNo)
					.map(position -> new PositionSnapshot(now, now, position));
				if (snapshot.isPresent()) {
					return snapshot.get();
				}
			}
			return liveLocations.locate(sourceRouteId, vehicleNo)
				.map(bus -> new PositionSnapshot(bus.observedAt(), now,
						new VehiclePosition(bus.sourceRouteId(), null, bus.sourceStopId(), null)))
				.orElse(null);
		}
		if (demoVehicles == null) {
			return null;
		}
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
