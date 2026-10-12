package io.github.minsdevs.jinjubus;

import org.springframework.boot.SpringApplication;

/**
 * DB 설정 없이 로컬에서 서버를 띄운다: ./gradlew bootTestRun (Docker 필요, 종료하면 DB도 사라짐).
 * demo 프로필로 시연용 DEMO 노선·정류장·도착 fixture를 함께 넣는다(application-demo.properties).
 */
public class TestJinjuBusApplication {

	public static void main(String[] args) {
		SpringApplication.from(JinjuBusApplication::main).with(TestcontainersConfiguration.class)
			.withAdditionalProfiles("demo")
			.run(args);
	}
}
