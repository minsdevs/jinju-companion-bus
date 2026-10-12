package io.github.minsdevs.jinjubus.installation;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 설치당 푸시 토큰 하나(push_device). 다시 등록하면 무효 표시(invalidated_at)도 지운다. */
@Repository
class PushDeviceRepository {

	private final JdbcClient jdbc;

	PushDeviceRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	void upsert(UUID installationId, PushTokenController.Platform platform, String expoPushToken) {
		jdbc.sql("""
				INSERT INTO jinjubus.push_device (installation_id, platform, expo_push_token)
				VALUES (:installation, :platform, :token)
				ON CONFLICT (installation_id) DO UPDATE
				SET platform = EXCLUDED.platform, expo_push_token = EXCLUDED.expo_push_token,
					updated_at = now(), invalidated_at = NULL
				""")
			.param("installation", installationId)
			.param("platform", platform.name())
			.param("token", expoPushToken)
			.update();
	}

	void delete(UUID installationId) {
		jdbc.sql("DELETE FROM jinjubus.push_device WHERE installation_id = :installation")
			.param("installation", installationId)
			.update();
	}
}
