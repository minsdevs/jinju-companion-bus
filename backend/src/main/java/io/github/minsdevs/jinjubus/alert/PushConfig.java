package io.github.minsdevs.jinjubus.alert;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
class PushConfig {

	/** jinjubus.push.expo-enabled=true일 때만 실제로 Expo에 보낸다. 꺼져 있으면 보내지 않고 PUSH_DISABLED로 기록한다. */
	@Bean
	PushSender pushSender(PushProperties properties) {
		if (properties.expoEnabled()) {
			return new ExpoPushSender(RestClient.builder(), properties);
		}
		return (token, message) -> PushSender.SendResult.failed("PUSH_DISABLED", false);
	}
}
