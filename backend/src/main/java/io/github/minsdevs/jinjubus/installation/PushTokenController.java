package io.github.minsdevs.jinjubus.installation;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.minsdevs.jinjubus.auth.InstallationTokenFilter;
import io.github.minsdevs.jinjubus.common.ApiException;

/**
 * 서버 하차 알림용 Expo 푸시 토큰 등록·변경·삭제(MIN-47). 설치당 하나만 유지한다.
 * 푸시 토큰 값은 응답·로그에 남기지 않는다.
 */
@RestController
class PushTokenController {

	static final String PATH = "/api/v1/installations/me/push-token";

	private static final int MAX_TOKEN_LENGTH = 255;

	private final PushDeviceRepository devices;

	PushTokenController(PushDeviceRepository devices) {
		this.devices = devices;
	}

	@PutMapping(PATH)
	ResponseEntity<Void> register(@RequestAttribute(InstallationTokenFilter.INSTALLATION_ID_ATTRIBUTE) String installationId,
			@RequestBody(required = false) PushTokenRequest request) {
		if (request == null) {
			throw ApiException.validation("body", "요청 본문이 필요합니다.");
		}
		String token = request.expoPushToken();
		if (token == null || token.isEmpty() || token.length() > MAX_TOKEN_LENGTH || !token.equals(token.strip())
				|| token.chars().anyMatch(Character::isISOControl)) {
			throw ApiException.validation("expoPushToken", "1~255자, 앞뒤 공백·제어문자 없이 보내야 합니다.");
		}
		Platform platform = Platform.parse(request.platform());
		if (platform == null) {
			throw ApiException.validation("platform", "IOS 또는 ANDROID여야 합니다.");
		}
		devices.upsert(UUID.fromString(installationId), platform, token);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping(PATH)
	ResponseEntity<Void> delete(@RequestAttribute(InstallationTokenFilter.INSTALLATION_ID_ATTRIBUTE) String installationId) {
		devices.delete(UUID.fromString(installationId));
		return ResponseEntity.noContent().build();
	}

	record PushTokenRequest(String expoPushToken, String platform) {
	}

	enum Platform {
		IOS, ANDROID;

		static Platform parse(String value) {
			for (Platform platform : values()) {
				if (platform.name().equals(value)) {
					return platform;
				}
			}
			return null;
		}
	}
}
