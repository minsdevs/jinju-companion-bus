package io.github.minsdevs.jinjubus.ride;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * jinjubus.progress.poll-enabled=true일 때만 진행 중 Ride의 진행을 주기적으로 확인해 하차 알림을 판단한다(MIN-57).
 * 운영 polling 간격은 미정(MIN-43)이라 기본값이 없고, 켤 때 jinjubus.progress.poll-delay를 함께 넣어야 한다.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnBooleanProperty("jinjubus.progress.poll-enabled")
class ProgressPollScheduler {

	private final RideProgressService progress;

	ProgressPollScheduler(RideProgressService progress) {
		this.progress = progress;
	}

	@Scheduled(fixedDelayString = "${jinjubus.progress.poll-delay}")
	void poll() {
		progress.poll();
	}
}
