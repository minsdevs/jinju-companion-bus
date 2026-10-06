package io.github.minsdevs.jinjubus;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class JinjuBusApplicationTests {

	private static final String WELL_FORMED_TOKEN = "A".repeat(43);

	@Autowired
	private MockMvc mvc;

	@Test
	void healthIsPublic() throws Exception {
		mvc.perform(get("/health"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("UP"))
			.andExpect(jsonPath("$.components").doesNotExist());
	}

	@ParameterizedTest
	@ValueSource(strings = { "/api", "/api/", "/api/v1/rides/1" })
	void apiWithoutTokenIsRejected(String path) throws Exception {
		mvc.perform(get(path))
			.andExpect(status().isUnauthorized())
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
			.andExpect(jsonPath("$.message").value("인증 토큰이 필요합니다."));
	}

	@Test
	void nonApiPathIsNotGuarded() throws Exception {
		mvc.perform(get("/apix")).andExpect(status().isNotFound());
	}

	@ParameterizedTest
	@ValueSource(strings = { " ", "Basic dXNlcjpwYXNz", "Bearer", "Bearer short",
			// 43자지만 허용되지 않는 문자 포함 / 44자
			"Bearer AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA!", "Bearer AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" })
	void apiWithBlankOrMalformedTokenIsRejected(String authorization) throws Exception {
		mvc.perform(get("/api/v1/rides/1").header(HttpHeaders.AUTHORIZATION, authorization))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	void wellFormedButUnknownTokenIsRejected() throws Exception {
		// 토큰 저장소가 생기기 전(MIN-40)까지는 형식이 맞아도 모두 거부한다.
		mvc.perform(get("/api/v1/rides/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + WELL_FORMED_TOKEN))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.message").value("유효하지 않은 인증 토큰입니다."));
	}
}
