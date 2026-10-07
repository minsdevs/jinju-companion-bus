package io.github.minsdevs.jinjubus.installation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;
import io.github.minsdevs.jinjubus.auth.InstallationTokenFilter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class InstallationApiTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void registerWithoutTokenReturnsTokenOnce() throws Exception {
		mvc.perform(post("/api/v1/installations"))
			.andExpect(status().isCreated())
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
			.andExpect(jsonPath("$.installationId").isString())
			.andExpect(jsonPath("$.token").value(org.hamcrest.Matchers.matchesPattern("^[A-Za-z0-9_-]{43}$")))
			.andExpect(jsonPath("$.createdAt").isString());
	}

	@Test
	void tokenIsStoredOnlyAsHash() throws Exception {
		Registered registered = register();

		byte[] stored = jdbc.sql("SELECT token_hash FROM jinjubus.installation WHERE id = :id")
			.param("id", registered.installationId())
			.query(byte[].class)
			.single();
		assertThat(stored).hasSize(32).isEqualTo(InstallationTokens.hash(registered.token()));
	}

	@Test
	void issuedTokenAuthenticatesAsItsOwnInstallationOnly() throws Exception {
		Registered a = register();
		Registered b = register();
		assertThat(a.installationId()).isNotEqualTo(b.installationId());

		assertThat(authenticatedInstallation(a.token())).isEqualTo(a.installationId().toString());
		assertThat(authenticatedInstallation(b.token())).isEqualTo(b.installationId().toString());
	}

	@Test
	void revokedTokenIsRejected() throws Exception {
		Registered registered = register();
		jdbc.sql("UPDATE jinjubus.installation SET revoked_at = now() WHERE id = :id")
			.param("id", registered.installationId())
			.update();

		mvc.perform(get("/api/v1/rides/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + registered.token()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	void onlyPostRegistrationIsPublic() throws Exception {
		mvc.perform(get("/api/v1/installations")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/v1/installations/me/push-token")).andExpect(status().isUnauthorized());
	}

	@Test
	void tokenNeverAppearsInLogs(CapturedOutput output) throws Exception {
		Registered registered = register();
		authenticatedInstallation(registered.token());
		jdbc.sql("UPDATE jinjubus.installation SET revoked_at = now() WHERE id = :id")
			.param("id", registered.installationId())
			.update();
		mvc.perform(get("/api/v1/rides/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + registered.token()));

		assertThat(output.getAll()).contains("Rejected API request: reason=unknown")
			.doesNotContain(registered.token());
	}

	private Registered register() throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/installations")).andExpect(status().isCreated()).andReturn();
		JsonNode body = json.readTree(result.getResponse().getContentAsString());
		return new Registered(UUID.fromString(body.get("installationId").asString()), body.get("token").asString());
	}

	/** 토큰으로 인증된 설치 ID. 아직 ride API가 없어 응답은 404지만 필터는 통과한다. */
	private Object authenticatedInstallation(String token) throws Exception {
		MvcResult result = mvc
			.perform(get("/api/v1/rides/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andReturn();
		assertThat(result.getResponse().getStatus()).isNotEqualTo(401);
		return result.getRequest().getAttribute(InstallationTokenFilter.INSTALLATION_ID_ATTRIBUTE);
	}

	private record Registered(UUID installationId, String token) {
	}
}
