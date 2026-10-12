package io.github.minsdevs.jinjubus.alert;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.databind.JsonNode;

/**
 * Expo 푸시 발송(https://docs.expo.dev/push-notifications/sending-notifications/). 한 번에 한 기기에 보낸다.
 * 429·5xx·통신 오류는 일시적 실패, DeviceNotRegistered는 토큰 무효, 그 밖의 오류는 재시도하지 않는다.
 */
class ExpoPushSender implements PushSender {

	private final RestClient client;

	ExpoPushSender(RestClient.Builder builder, PushProperties properties) {
		RestClient.Builder configured = builder.baseUrl(properties.expoUrl())
			.defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
		if (properties.expoAccessToken() != null && !properties.expoAccessToken().isBlank()) {
			configured.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.expoAccessToken());
		}
		this.client = configured.build();
	}

	@Override
	public SendResult send(String expoPushToken, PushMessage message) {
		JsonNode response;
		try {
			response = client.post()
				.contentType(MediaType.APPLICATION_JSON)
				.body(List.of(Map.of("to", expoPushToken, "title", message.title(), "body", message.body(), "data",
						message.data(), "sound", "default", "priority", "high")))
				.retrieve()
				.body(JsonNode.class);
		}
		catch (RestClientResponseException ex) {
			int status = ex.getStatusCode().value();
			return SendResult.failed("HTTP_" + status, status == 429 || status >= 500);
		}
		catch (ResourceAccessException ex) {
			return SendResult.failed("NETWORK", true);
		}
		JsonNode ticket = response == null ? null : response.path("data").path(0);
		if (ticket == null || ticket.isMissingNode()) {
			return SendResult.failed("INVALID_RESPONSE", true);
		}
		if ("ok".equals(ticket.path("status").asString(""))) {
			return SendResult.ok(ticket.path("id").asString(null));
		}
		String error = ticket.path("details").path("error").asString("UNKNOWN");
		if ("DeviceNotRegistered".equals(error)) {
			return SendResult.deviceNotRegistered();
		}
		return SendResult.failed(error, "MessageRateExceeded".equals(error));
	}
}
