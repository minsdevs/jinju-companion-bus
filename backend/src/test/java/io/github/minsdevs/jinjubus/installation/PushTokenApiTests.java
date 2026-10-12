package io.github.minsdevs.jinjubus.installation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;
import io.github.minsdevs.jinjubus.contract.OpenApiDocument;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MIN-47 푸시 토큰 등록·변경·삭제. 실제 DB(push_device)에 저장된 값을 확인하고, 오류 응답은 계약과 대조한다.
 * 토큰 값은 시험용 문자열이며 실제 Expo 토큰이 아니다. 각 테스트는 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
@Transactional
class PushTokenApiTests {

	private static final String PATH = "/api/v1/installations/me/push-token";

	private static final String IOS_TOKEN = "ExponentPushToken[test-ios-0000000000]";

	private static final String ANDROID_TOKEN = "ExponentPushToken[test-android-11111111]";

	private static OpenApiDocument contract;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	private final JsonMapper json = JsonMapper.builder().build();

	private Installation a;

	private Installation b;

	@BeforeAll
	static void loadContract() throws Exception {
		contract = OpenApiDocument.load();
	}

	@BeforeEach
	void register() throws Exception {
		a = installation();
		b = installation();
	}

	@Test
	void firstPutRegistersToken() throws Exception {
		assertThat(status(putToken(a, body(IOS_TOKEN, "IOS")))).isEqualTo(204);

		assertThat(stored(a)).containsEntry("platform", "IOS").containsEntry("expo_push_token", IOS_TOKEN);
		assertThat(stored(a).get("invalidated_at")).isNull();
	}

	@Test
	void putWithNewValueReplacesAndSameValueIsIdempotent() throws Exception {
		putToken(a, body(IOS_TOKEN, "IOS"));

		assertThat(status(putToken(a, body(ANDROID_TOKEN, "ANDROID")))).isEqualTo(204);
		assertThat(status(putToken(a, body(ANDROID_TOKEN, "ANDROID")))).isEqualTo(204);

		assertThat(rows(a)).isEqualTo(1);
		assertThat(stored(a)).containsEntry("platform", "ANDROID").containsEntry("expo_push_token", ANDROID_TOKEN);
	}

	@Test
	void putAgainClearsServerInvalidation() throws Exception {
		putToken(a, body(IOS_TOKEN, "IOS"));
		jdbc.sql("UPDATE jinjubus.push_device SET invalidated_at = now() WHERE installation_id = :id")
			.param("id", a.id()).update();

		putToken(a, body(IOS_TOKEN, "IOS"));

		assertThat(stored(a).get("invalidated_at")).isNull();
	}

	@Test
	void deleteRemovesTokenAndIsIdempotent() throws Exception {
		putToken(a, body(IOS_TOKEN, "IOS"));

		assertThat(status(perform(delete(PATH), a))).isEqualTo(204);
		assertThat(rows(a)).isZero();
		assertThat(status(perform(delete(PATH), a))).as("없는 토큰 삭제도 204").isEqualTo(204);
	}

	@Test
	void installationsOnlyChangeTheirOwnToken() throws Exception {
		putToken(a, body(IOS_TOKEN, "IOS"));
		putToken(b, body(ANDROID_TOKEN, "ANDROID"));

		perform(delete(PATH), b);

		assertThat(stored(a)).containsEntry("expo_push_token", IOS_TOKEN);
		assertThat(rows(b)).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"expoPushToken\":\"\",\"platform\":\"IOS\"}",
			"{\"expoPushToken\":\" ExponentPushToken[x]\",\"platform\":\"IOS\"}",
			"{\"expoPushToken\":\"ExponentPushToken[x]\\n\",\"platform\":\"IOS\"}",
			"{\"expoPushToken\":\"ExponentPushToken[x]\"}",
			"{\"expoPushToken\":\"ExponentPushToken[x]\",\"platform\":\"WEB\"}",
			"{\"expoPushToken\":\"ExponentPushToken[x]\",\"platform\":\"ios\"}",
			"not json", "" })
	void invalidBodyIsValidationErrorAndNothingIsStored(String requestBody) throws Exception {
		MvcResult result = putToken(a, requestBody);

		assertValidationError(result);
		assertThat(rows(a)).isZero();
	}

	@Test
	void tooLongTokenIsRejected() throws Exception {
		assertValidationError(putToken(a, body("x".repeat(256), "IOS")));
		assertThat(status(putToken(a, body("x".repeat(255), "IOS")))).isEqualTo(204);
	}

	@Test
	void pushTokenApisRequireInstallationToken() throws Exception {
		for (MockHttpServletRequestBuilder request : List.of(
				put(PATH).contentType(MediaType.APPLICATION_JSON).content(body(IOS_TOKEN, "IOS")), delete(PATH))) {
			MvcResult result = mvc.perform(request).andReturn();
			assertThat(result.getResponse().getStatus()).isEqualTo(401);
			assertThat(contract.validateComponent("ApiError", result.getResponse().getContentAsString())).isEmpty();
		}
	}

	@Test
	void pushTokenNeverAppearsInResponsesOrLogs(CapturedOutput output) throws Exception {
		String secret = "ExponentPushToken[log-check-secret-1234]";
		MvcResult ok = putToken(a, body(secret, "IOS"));
		MvcResult bad = putToken(a, body(secret, "WEB"));

		assertThat(ok.getResponse().getContentAsString()).isEmpty();
		assertThat(bad.getResponse().getContentAsString()).doesNotContain(secret);
		assertThat(output.getAll()).doesNotContain(secret);
	}

	private void assertValidationError(MvcResult result) throws Exception {
		String raw = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(raw).isEqualTo(400);
		assertThat(contract.validateComponent("ApiError", raw)).isEmpty();
		JsonNode error = json.readTree(raw);
		assertThat(error.get("code").asString()).isEqualTo("VALIDATION_ERROR");
		assertThat(error.get("fieldErrors")).hasSize(1);
	}

	private MvcResult putToken(Installation installation, String requestBody) throws Exception {
		return perform(put(PATH).contentType(MediaType.APPLICATION_JSON).content(requestBody), installation);
	}

	private MvcResult perform(MockHttpServletRequestBuilder request, Installation installation) throws Exception {
		return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + installation.token())).andReturn();
	}

	private static int status(MvcResult result) {
		return result.getResponse().getStatus();
	}

	private static String body(String token, String platform) {
		return "{\"expoPushToken\":\"" + token + "\",\"platform\":\"" + platform + "\"}";
	}

	private Map<String, Object> stored(Installation installation) {
		return jdbc.sql("SELECT platform, expo_push_token, invalidated_at FROM jinjubus.push_device WHERE installation_id = :id")
			.param("id", installation.id())
			.query()
			.singleRow();
	}

	private int rows(Installation installation) {
		return jdbc.sql("SELECT count(*) FROM jinjubus.push_device WHERE installation_id = :id")
			.param("id", installation.id())
			.query(Integer.class)
			.single();
	}

	private Installation installation() throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/installations")).andReturn();
		JsonNode body = json.readTree(result.getResponse().getContentAsString());
		return new Installation(UUID.fromString(body.get("installationId").asString()), body.get("token").asString());
	}

	private record Installation(UUID id, String token) {
	}
}
