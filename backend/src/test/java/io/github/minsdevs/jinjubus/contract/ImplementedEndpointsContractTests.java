package io.github.minsdevs.jinjubus.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;

/**
 * 지금 서버에 구현된 응답이 contracts/openapi.yaml과 같은지 확인한다.
 * 새 API를 구현하면 여기에 실제 응답 검사를 추가한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ImplementedEndpointsContractTests {

	private static OpenApiDocument doc;

	@Autowired
	private MockMvc mvc;

	@BeforeAll
	static void load() throws Exception {
		doc = OpenApiDocument.load();
	}

	@Test
	void registerInstallationMatchesContract() throws Exception {
		MvcResult result = mvc.perform(post("/api/v1/installations")).andReturn();

		assertThat(result.getResponse().getStatus()).isEqualTo(201);
		assertThat(doc.validateComponent("InstallationCreated", result.getResponse().getContentAsString())).isEmpty();
	}

	@Test
	void unauthorizedErrorsMatchContract() throws Exception {
		for (String authorization : new String[] { null, "Bearer short", "Bearer " + "A".repeat(43) }) {
			var request = get("/api/v1/rides/active");
			if (authorization != null) {
				request.header(HttpHeaders.AUTHORIZATION, authorization);
			}
			MvcResult result = mvc.perform(request).andReturn();

			assertThat(result.getResponse().getStatus()).isEqualTo(401);
			assertThat(doc.validateComponent("ApiError", result.getResponse().getContentAsString())).isEmpty();
		}
	}
}
