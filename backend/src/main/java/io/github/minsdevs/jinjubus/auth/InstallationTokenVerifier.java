package io.github.minsdevs.jinjubus.auth;

import java.util.Optional;

/**
 * 설치 토큰을 확인해 해당 설치 ID를 돌려준다. 확인할 수 없으면 비어 있다.
 */
public interface InstallationTokenVerifier {

	Optional<String> verify(String token);
}
