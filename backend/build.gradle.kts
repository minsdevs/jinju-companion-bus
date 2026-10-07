plugins {
	java
	id("org.springframework.boot") version "4.1.1"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "io.github.minsdevs"
version = "0.0.1-SNAPSHOT"
description = "Jinju Companion Bus backend"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.boot:spring-boot-starter-jdbc")
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.flywaydb:flyway-database-postgresql")
	runtimeOnly("org.postgresql:postgresql")
	testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	// 테스트·bootTestRun은 Docker로 빈 PostgreSQL을 띄운다.
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	// contracts/openapi.yaml의 예시가 스키마와 맞는지 확인한다(계약 테스트).
	testImplementation("com.networknt:json-schema-validator:3.0.8")
	testImplementation("tools.jackson.dataformat:jackson-dataformat-yaml")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
	useJUnitPlatform()
	// 계약 파일이 바뀌면 테스트를 다시 실행한다.
	inputs.file("../contracts/openapi.yaml")
}
