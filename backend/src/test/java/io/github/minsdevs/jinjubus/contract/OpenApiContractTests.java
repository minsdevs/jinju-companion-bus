package io.github.minsdevs.jinjubus.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

/**
 * contracts/openapi.yaml 자체 검사: 참조가 끊기지 않았는지, 모든 예시가 스키마와 맞는지,
 * 그리고 잘못된 값은 실제로 거부되는지(검사가 형식적으로만 통과하지 않는지).
 */
class OpenApiContractTests {

	private static final Set<String> METHODS = Set.of("get", "post", "put", "patch", "delete");

	private static OpenApiDocument doc;

	@BeforeAll
	static void load() throws Exception {
		doc = OpenApiDocument.load();
	}

	@Test
	void everyRefResolves() {
		List<String> broken = new ArrayList<>();
		collectRefs(doc.root, broken);
		assertThat(broken).as("끊긴 $ref").isEmpty();
	}

	@Test
	void everyOperationHasUniqueIdAndAuthErrors() {
		Set<String> ids = new HashSet<>();
		for (Operation op : operations()) {
			String id = op.node().path("operationId").asString();
			assertThat(id).as("%s operationId", op).isNotBlank();
			assertThat(ids.add(id)).as("중복 operationId %s", id).isTrue();

			boolean isPublic = op.node().has("security") && op.node().get("security").isEmpty();
			if (!isPublic) {
				assertThat(op.node().at("/responses/401").isMissingNode()).as("%s 401 응답", op).isFalse();
			}
			assertThat(op.path()).startsWith("/api/v1/");
		}
		assertThat(ids).contains("registerInstallation");
	}

	@Test
	void everyExampleMatchesItsSchema() {
		List<String> failures = new ArrayList<>();
		int checked = 0;
		for (Operation op : operations()) {
			String opPointer = "/paths/" + OpenApiDocument.escape(op.path()) + "/" + op.method();
			JsonNode body = op.node().path("requestBody");
			if (!body.isMissingNode()) {
				checked += checkContent(op + " request", opPointer + "/requestBody", body, failures);
			}
			for (Map.Entry<String, JsonNode> response : op.node().path("responses").properties()) {
				String pointer = opPointer + "/responses/" + response.getKey();
				JsonNode node = response.getValue();
				if (node.has("$ref")) {
					pointer = node.get("$ref").asString().substring(1);
					node = doc.deref(node);
				}
				checked += checkContent(op + " " + response.getKey(), pointer, node, failures);
			}
		}
		for (Map.Entry<String, JsonNode> schema : doc.root.at("/components/schemas").properties()) {
			for (JsonNode example : schema.getValue().path("examples")) {
				checked++;
				doc.validateComponent(schema.getKey(), example)
					.forEach(e -> failures.add(schema.getKey() + " schema example: " + e));
			}
		}
		assertThat(failures).as("스키마와 맞지 않는 예시").isEmpty();
		assertThat(checked).as("검사한 예시 수").isGreaterThan(40);
	}

	@Test
	void invalidValuesAreRejected() {
		assertThat(doc.validateComponent("Ride", "{}")).isNotEmpty();
		assertThat(doc.validateComponent("RatingRequest", "{\"score\":0,\"reasonCodes\":[]}")).isNotEmpty();
		assertThat(doc.validateComponent("RatingRequest", "{\"score\":3,\"reasonCodes\":[\"bad code\"]}")).isNotEmpty();
		assertThat(doc.validateComponent("RatingRequest",
				"{\"score\":2,\"reasonCodes\":[\"OTHER\"],\"otherText\":\"" + "가".repeat(101) + "\"}"))
			.isNotEmpty();
		assertThat(doc.validateComponent("CreateRideRequest", "{\"boardingRouteStopId\":\"1\"}")).isNotEmpty();
		assertThat(doc.validateComponent("DataMeta", """
				{"sourceMode":"REAL","freshnessState":"FRESH","observedAt":null,
				 "fetchedAt":"2026-10-07T09:00:00+09:00","notices":[]}
				""")).isNotEmpty();
		assertThat(doc.validateComponent("InstallationCreated", """
				{"installationId":"not-a-uuid","token":"short","createdAt":"yesterday"}
				""")).hasSizeGreaterThanOrEqualTo(3);
		assertThat(doc.validateComponent("RatingSummary", """
				{"vehicleId":"88","routeId":"12","displayState":"INSUFFICIENT","publicCount":3,
				 "score":0,"minimumCount":5,"windowDays":30}
				""")).as("0점 금지").isNotEmpty();
	}

	@Test
	void unresolvedArrivalPreservesMissingDirectionAndBoardingOccurrence() {
		assertThat(doc.validateComponent("Arrival", """
				{"routeId":"12","routeNo":"100","direction":null,"boardingRouteStopId":null,
				 "etaSeconds":null,"remainingStops":null,"vehicle":null,
				 "vehicleMatch":"UNCERTAIN","ratingSummary":null}
				""")).isEmpty();
		assertThat(doc.validateComponent("CreateRideRequest", """
				{"boardingRouteStopId":null,"destinationRouteStopId":"5502","candidateVehicleId":null}
				""")).as("미확인 탑승 위치로 Ride를 만들 수 없음").isNotEmpty();
	}

	@Test
	void missingObservationTimeCannotClaimFreshness() {
		for (String state : List.of("FRESH", "STALE")) {
			assertThat(doc.validateComponent("DataMeta", """
					{"sourceMode":"LIVE","freshnessState":"%s","observedAt":null,
					 "fetchedAt":"2026-10-07T09:00:00+09:00","notices":[]}
					""".formatted(state))).as(state).isNotEmpty();
		}
		assertThat(doc.validateComponent("DataMeta", """
				{"sourceMode":"LIVE","freshnessState":"UNKNOWN","observedAt":null,
				 "fetchedAt":"2026-10-07T09:00:00+09:00","notices":[]}
				""")).isEmpty();
	}

	@Test
	void unconfirmedArrivalCannotExposeVehicleRatings() {
		assertThat(doc.validateComponent("Arrival", """
				{"routeId":"12","routeNo":"100","direction":{"code":"0","label":null},
				 "boardingRouteStopId":"5501","etaSeconds":null,"remainingStops":null,"vehicle":null,
				 "vehicleMatch":"UNCERTAIN","ratingSummary":{"vehicleId":"88","routeId":"12",
				 "displayState":"PUBLISHED","publicCount":7,"score":4.3,"minimumCount":5,"windowDays":30}}
				""")).isNotEmpty();
	}

	private int checkContent(String label, String pointer, JsonNode container, List<String> failures) {
		int checked = 0;
		for (Map.Entry<String, JsonNode> media : container.path("content").properties()) {
			String mediaPointer = pointer + "/content/" + OpenApiDocument.escape(media.getKey());
			JsonNode schema = media.getValue().path("schema");
			for (Map.Entry<String, JsonNode> example : media.getValue().path("examples").properties()) {
				JsonNode value = doc.deref(example.getValue()).path("value");
				assertThat(value.isMissingNode()).as("%s 예시 %s 값", label, example.getKey()).isFalse();
				if (!schema.isMissingNode()) {
					checked++;
					doc.validate(mediaPointer + "/schema", value)
						.forEach(e -> failures.add(label + " [" + example.getKey() + "]: " + e));
				}
			}
		}
		return checked;
	}

	private static List<Operation> operations() {
		List<Operation> ops = new ArrayList<>();
		for (Map.Entry<String, JsonNode> path : doc.root.path("paths").properties()) {
			for (Map.Entry<String, JsonNode> method : path.getValue().properties()) {
				if (METHODS.contains(method.getKey())) {
					ops.add(new Operation(path.getKey(), method.getKey(), method.getValue()));
				}
			}
		}
		assertThat(ops).isNotEmpty();
		return ops;
	}

	private static void collectRefs(JsonNode node, List<String> broken) {
		if (node.isObject()) {
			JsonNode ref = node.get("$ref");
			if (ref != null && ref.isString()) {
				String target = ref.asString();
				if (!target.startsWith("#/") || doc.resolve(target).isMissingNode()) {
					broken.add(target);
				}
			}
		}
		for (JsonNode child : node) {
			collectRefs(child, broken);
		}
	}


	private record Operation(String path, String method, JsonNode node) {
		@Override
		public String toString() {
			return method.toUpperCase() + " " + path;
		}
	}
}
