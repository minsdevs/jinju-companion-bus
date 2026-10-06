package io.github.minsdevs.jinjubus.auth;

import java.util.Optional;

import org.springframework.stereotype.Component;

/**
 * 토큰 저장소가 아직 없으므로 모든 토큰을 거부한다.
 * MIN-40/MIN-49에서 DB에 저장된 토큰 해시와 비교하는 구현으로 교체한다.
 */
@Component
class RejectAllInstallationTokenVerifier implements InstallationTokenVerifier {

	@Override
	public Optional<String> verify(String token) {
		return Optional.empty();
	}
}
