package io.github.minsdevs.jinjubus.installation;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class InstallationRepository {

	private final JdbcClient jdbc;

	InstallationRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	Installation create(byte[] tokenHash) {
		return jdbc.sql("""
				INSERT INTO jinjubus.installation (token_hash) VALUES (:tokenHash)
				RETURNING id, created_at
				""")
			.param("tokenHash", tokenHash)
			.query((rs, rowNum) -> new Installation(rs.getObject("id", UUID.class),
					rs.getObject("created_at", OffsetDateTime.class)))
			.single();
	}

	Optional<UUID> findActiveIdByTokenHash(byte[] tokenHash) {
		return jdbc.sql("SELECT id FROM jinjubus.installation WHERE token_hash = :tokenHash AND revoked_at IS NULL")
			.param("tokenHash", tokenHash)
			.query(UUID.class)
			.optional();
	}

	record Installation(UUID id, OffsetDateTime createdAt) {
	}
}
