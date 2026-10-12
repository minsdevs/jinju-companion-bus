package io.github.minsdevs.jinjubus.transit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param arrivalsResource DEMO 도착 fixture 위치(예: classpath:demo/arrivals.json). 비어 있으면 DEMO 도착은 0건.
 */
@ConfigurationProperties("jinjubus.demo")
public record DemoProperties(String arrivalsResource) {
}
