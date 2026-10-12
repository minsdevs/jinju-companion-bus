package io.github.minsdevs.jinjubus.contract;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.dialect.Dialects;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * contracts/openapi.yaml을 읽어 JSON Schema(2020-12)로 값을 검사한다. OpenAPI 3.1 스키마는 2020-12와 호환된다.
 * 다른 패키지의 API 테스트도 실제 응답을 계약과 대조할 때 쓴다.
 */
public final class OpenApiDocument {

	static final Path PATH = Path.of("..", "contracts", "openapi.yaml");

	private static final String BASE = "https://jinjubus.test/openapi.json";

	private static final JsonMapper JSON = JsonMapper.builder().build();

	final JsonNode root;

	private final SchemaRegistry registry;

	private OpenApiDocument(JsonNode root) {
		this.root = root;
		String json = JSON.writeValueAsString(root);
		this.registry = SchemaRegistry.withDialect(Dialects.getDraft202012(),
				builder -> builder.schemas(Map.of(BASE, json)));
	}

	public static OpenApiDocument load() throws IOException {
		return new OpenApiDocument(YAMLMapper.builder().build().readTree(Files.readString(PATH)));
	}

	/** "#/a/b" 형식의 문서 내부 참조를 따라간다. 없으면 missing node. */
	JsonNode resolve(String ref) {
		return root.at(ref.substring(1));
	}

	/** $ref면 따라가고 아니면 그대로. (응답·예시 같은 OpenAPI 객체용) */
	JsonNode deref(JsonNode node) {
		JsonNode current = node;
		while (current.has("$ref")) {
			current = resolve(current.get("$ref").asString());
		}
		return current;
	}

	/** 문서 안 JSON pointer 위치의 스키마로 값을 검사해 오류 목록을 돌려준다. */
	public List<Error> validate(String schemaPointer, JsonNode value) {
		Schema schema = registry.getSchema(SchemaLocation.of(BASE + "#" + schemaPointer));
		return schema.validate(JSON.writeValueAsString(value), InputFormat.JSON,
				context -> context.executionConfig(config -> config.formatAssertionsEnabled(true)));
	}

	List<Error> validateComponent(String schemaName, JsonNode value) {
		return validate("/components/schemas/" + schemaName, value);
	}

	public List<Error> validateComponent(String schemaName, String json) {
		return validateComponent(schemaName, JSON.readTree(json));
	}

	static String escape(String token) {
		return token.replace("~", "~0").replace("/", "~1");
	}
}
