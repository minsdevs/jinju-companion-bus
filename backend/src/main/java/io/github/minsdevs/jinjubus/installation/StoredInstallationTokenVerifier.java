package io.github.minsdevs.jinjubus.installation;

import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.minsdevs.jinjubus.auth.InstallationTokenVerifier;

/**
 * DB에 저장된 토큰 해시와 비교한다. 회수된(revoked) 설치는 거부한다.
 */
@Component
class StoredInstallationTokenVerifier implements InstallationTokenVerifier {

	private final InstallationRepository installations;

	StoredInstallationTokenVerifier(InstallationRepository installations) {
		this.installations = installations;
	}

	@Override
	public Optional<String> verify(String token) {
		return installations.findActiveIdByTokenHash(InstallationTokens.hash(token)).map(Object::toString);
	}
}
