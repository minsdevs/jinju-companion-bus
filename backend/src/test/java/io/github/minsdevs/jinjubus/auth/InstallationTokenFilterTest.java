package io.github.minsdevs.jinjubus.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

class InstallationTokenFilterTest {

	private static final String KNOWN_TOKEN = "k".repeat(43);

	private final InstallationTokenFilter filter = new InstallationTokenFilter(
			token -> KNOWN_TOKEN.equals(token) ? Optional.of("installation-1") : Optional.empty(),
			JsonMapper.builder().build());

	@Test
	void knownTokenPassesAndExposesInstallationId() throws Exception {
		MockHttpServletRequest request = apiRequest("/api/v1/rides/1");
		request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + KNOWN_TOKEN);
		MockHttpServletResponse response = new MockHttpServletResponse();
		MockFilterChain chain = new MockFilterChain();

		filter.doFilter(request, response, chain);

		assertThat(chain.getRequest()).isNotNull();
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(request.getAttribute(InstallationTokenFilter.INSTALLATION_ID_ATTRIBUTE))
			.isEqualTo("installation-1");
	}

	@Test
	void bearerSchemeIsCaseInsensitive() throws Exception {
		MockHttpServletRequest request = apiRequest("/api/v1/rides/1");
		request.addHeader(HttpHeaders.AUTHORIZATION, "bearer " + KNOWN_TOKEN);
		MockFilterChain chain = new MockFilterChain();

		filter.doFilter(request, new MockHttpServletResponse(), chain);

		assertThat(chain.getRequest()).isNotNull();
	}

	@Test
	void unknownTokenStopsTheChain() throws Exception {
		MockHttpServletRequest request = apiRequest("/api/v1/rides/1");
		request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + "x".repeat(43));
		MockHttpServletResponse response = new MockHttpServletResponse();
		MockFilterChain chain = new MockFilterChain();

		filter.doFilter(request, response, chain);

		assertThat(chain.getRequest()).isNull();
		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(response.getContentAsString()).contains("\"code\":\"UNAUTHORIZED\"");
	}

	private static MockHttpServletRequest apiRequest(String path) {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
		return request;
	}
}
