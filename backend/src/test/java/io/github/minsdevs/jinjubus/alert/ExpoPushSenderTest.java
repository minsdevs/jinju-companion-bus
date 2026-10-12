package io.github.minsdevs.jinjubus.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import io.github.minsdevs.jinjubus.alert.PushSender.SendResult;

/**
 * Expo 응답 해석. 실제 Expo 서버가 아니라 Expo 문서 형식의 고정 응답으로 시험한다(실제 발송은 MIN-59).
 */
class ExpoPushSenderTest {

	private static final String URL = "https://exp.host/--/api/v2/push/send";

	private static final String TOKEN = "ExponentPushToken[expo-sender-test]";

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

	private ExpoPushSender sender(String accessToken) {
		return new ExpoPushSender(builder, new PushProperties(true, URL, accessToken, 3, false, Duration.ofSeconds(30)));
	}

	private static PushSender.PushMessage message() {
		return RideAlertService.message(UUID.fromString("0b9f7a52-41c3-4d7e-9a8b-2c1d3e4f5a6b"), 2, 2);
	}

	@Test
	void acceptedTicketIsOk() {
		server.expect(requestTo(URL))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header("Authorization", "Bearer secret-access"))
			.andExpect(jsonPath("$[0].to").value(TOKEN))
			.andExpect(jsonPath("$[0].data.type").value("RIDE_STOP_ALERT"))
			.andExpect(jsonPath("$[0].data.threshold").value(2))
			.andRespond(withSuccess("{\"data\":[{\"status\":\"ok\",\"id\":\"XXXX-ticket\"}]}", MediaType.APPLICATION_JSON));

		SendResult result = sender("secret-access").send(TOKEN, message());

		assertThat(result.accepted()).isTrue();
		assertThat(result.ticketId()).isEqualTo("XXXX-ticket");
		server.verify();
	}

	@Test
	void deviceNotRegisteredIsPermanent() {
		server.expect(requestTo(URL)).andRespond(withSuccess("""
				{"data":[{"status":"error","message":"not a registered push notification recipient",
				 "details":{"error":"DeviceNotRegistered"}}]}
				""", MediaType.APPLICATION_JSON));

		SendResult result = sender(null).send(TOKEN, message());

		assertThat(result.accepted()).isFalse();
		assertThat(result.deviceGone()).isTrue();
		assertThat(result.retryable()).isFalse();
	}

	@Test
	void rateExceededTicketIsRetryable() {
		server.expect(requestTo(URL)).andRespond(withSuccess(
				"{\"data\":[{\"status\":\"error\",\"details\":{\"error\":\"MessageRateExceeded\"}}]}",
				MediaType.APPLICATION_JSON));

		SendResult result = sender(null).send(TOKEN, message());

		assertThat(result.errorCode()).isEqualTo("MessageRateExceeded");
		assertThat(result.retryable()).isTrue();
	}

	@Test
	void serverErrorsAndTooManyRequestsAreRetryable() {
		server.expect(requestTo(URL)).andRespond(withServerError());
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));
		ExpoPushSender sender = sender(null);

		SendResult serverError = sender.send(TOKEN, message());
		SendResult tooMany = sender.send(TOKEN, message());
		SendResult badRequest = sender.send(TOKEN, message());

		assertThat(serverError.errorCode()).isEqualTo("HTTP_500");
		assertThat(serverError.retryable()).isTrue();
		assertThat(tooMany.retryable()).isTrue();
		assertThat(badRequest.errorCode()).isEqualTo("HTTP_400");
		assertThat(badRequest.retryable()).isFalse();
	}

	@Test
	void missingAccessTokenSendsNoAuthorizationHeader() {
		server.expect(requestTo(URL))
			.andExpect(request -> assertThat(request.getHeaders().containsHeader("Authorization")).isFalse())
			.andRespond(withSuccess("{\"data\":[{\"status\":\"ok\",\"id\":\"t\"}]}", MediaType.APPLICATION_JSON));

		assertThat(sender("").send(TOKEN, message()).accepted()).isTrue();
	}

	@Test
	void disabledSenderNeverCallsExpo() {
		PushSender disabled = new PushConfig()
			.pushSender(new PushProperties(false, URL, null, 3, false, Duration.ofSeconds(30)));

		SendResult result = disabled.send(TOKEN, message());

		assertThat(result.accepted()).isFalse();
		assertThat(result.errorCode()).isEqualTo("PUSH_DISABLED");
		assertThat(result.retryable()).isFalse();
	}
}
