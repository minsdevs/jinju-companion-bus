package io.github.minsdevs.jinjubus.transit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param arrivalsResource DEMO 도착 fixture 위치(예: classpath:demo/arrivals.json). 비어 있으면 DEMO 도착은 0건.
 * @param vehiclesResource DEMO 차량 위치 fixture 위치(예: classpath:demo/vehicles.json, MIN-57). 비어 있으면 DEMO Ride의
 * 진행 정보(progress)는 null이다.
 */
@ConfigurationProperties("jinjubus.demo")
public record DemoProperties(String arrivalsResource, String vehiclesResource) {
}
