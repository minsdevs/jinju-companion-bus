package io.github.minsdevs.jinjubus.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.minsdevs.jinjubus.TestcontainersConfiguration;

/**
 * 빈 DB에서 서버 시작 시 V1·V2가 순서대로 적용되고, 다시 실행해도 바뀌는 것이 없는지 확인한다.
 * 데이터를 넣지 않는다(재실행 콜백이 테이블 잠금을 기다리지 않도록 트랜잭션도 쓰지 않는다).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MigrationRunTests {

	@Autowired
	private Flyway flyway;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void migrationsAreAppliedToEmptyDatabase() {
		// 스키마 생성 기록을 빼고 버전 migration만 본다.
		var applied = Arrays.stream(flyway.info().applied()).filter(m -> m.getVersion() != null).toList();
		assertThat(applied).extracting(m -> m.getVersion().getVersion()).containsExactly("1", "2", "3", "4");
		assertThat(applied).allSatisfy(m -> assertThat(m.getState()).isEqualTo(MigrationState.SUCCESS));
		assertThat(flyway.info().pending()).isEmpty();

		List<String> tables = jdbc.sql("""
				SELECT tablename FROM pg_tables
				WHERE schemaname = 'jinjubus' AND tablename <> 'flyway_schema_history'
				""").query(String.class).list();
		assertThat(tables).containsExactlyInAnyOrderElementsOf(SchemaMigrationTests.TABLES);
		Integer inPublic = jdbc.sql("SELECT count(*) FROM pg_tables WHERE schemaname = 'public'")
			.query(Integer.class)
			.single();
		assertThat(inPublic).isZero();
	}

	@Test
	void rerunIsNoOpAndCallbackIsRepeatable() {
		assertThat(flyway.migrate().migrationsExecuted).isZero();
		assertThat(flyway.migrate().migrationsExecuted).isZero();
	}
}
