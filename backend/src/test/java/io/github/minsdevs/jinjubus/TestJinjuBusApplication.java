package io.github.minsdevs.jinjubus;

import org.springframework.boot.SpringApplication;

/**
 * DB 설정 없이 로컬에서 서버를 띄운다: ./gradlew bootTestRun (Docker 필요, 종료하면 DB도 사라짐).
 */
public class TestJinjuBusApplication {

	public static void main(String[] args) {
		SpringApplication.from(JinjuBusApplication::main).with(TestcontainersConfiguration.class).run(args);
	}
}
