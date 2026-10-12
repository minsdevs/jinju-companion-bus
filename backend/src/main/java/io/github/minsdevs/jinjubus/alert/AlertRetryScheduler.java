package io.github.minsdevs.jinjubus.alert;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** jinjubus.push.retry-enabled=true일 때만 실패한 하차 알림을 주기적으로 다시 보낸다. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnBooleanProperty("jinjubus.push.retry-enabled")
class AlertRetryScheduler {

	private final RideAlertService alerts;

	AlertRetryScheduler(RideAlertService alerts) {
		this.alerts = alerts;
	}

	@Scheduled(fixedDelayString = "${jinjubus.push.retry-delay:PT30S}")
	void retry() {
		alerts.retryFailed();
	}
}
