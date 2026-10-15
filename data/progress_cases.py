"""MIN-52 deterministic saved-source replays and labelled synthetic failure cases."""
from collections import Counter
from copy import deepcopy
import hashlib
import json
from pathlib import Path

from progress_poc import POLICY_FIELDS, evaluate, jinju_snapshot
from static_normalization import load_default_seed, normalize_seed, source_key

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
NOW = "2026-10-15T14:00:10+00:00"
# Branch-coverage numbers only. They are not server defaults or recommendations.
TEST_POLICY = {"kind": "SYNTHETIC_TEST_ONLY", "maxSourceAgeSeconds": 30,
               "maxReceiptAgeSeconds": 30, "maxStepDistanceM": 1000, "maxSequenceStep": 2}


def synthetic_base():
    raw = json.loads((HERE / "fixtures/min44-synthetic.json").read_text(encoding="utf-8"))
    seed = normalize_seed(raw["routeCatalog"], [raw["stopEnvelope"]])
    context = {"provider": "JINJU", "sourceMode": "DEMO", "routeSourceId": source_key("route", "SYNTHETIC", "00"),
        "direction": "1", "rideId": "DEMO-RIDE-52", "selectedVehicleNo": "DEMO-BUS-A",
        "boardSequence": 1, "destinationSequence": 3}
    row = {"provider": "JINJU", "sourceMode": "DEMO", "routeSourceId": context["routeSourceId"],
        "vehicleNo": "DEMO-BUS-A", "stopSourceId": source_key("stop", "0002"), "sequence": 2,
        "directionCode": "1", "directionLabel": "Synthetic direction 1",
        "observedAt": "2026-10-15T14:00:05+00:00", "point": [35.1001, 128.1001]}
    snapshot = {"provider": "JINJU", "sourceMode": "DEMO", "fetchedAt": "2026-10-15T14:00:06+00:00", "rows": [row]}
    previous = {k: context[k] for k in ("provider", "sourceMode", "routeSourceId", "direction", "rideId", "selectedVehicleNo")}
    previous.update(sequence=1, observedAt="2026-10-15T14:00:00+00:00", fetchedAt="2026-10-15T14:00:01+00:00", point=[35.1, 128.1])
    return {"seed": seed, "context": context, "snapshot": snapshot, "previous": previous, "now": NOW, "policy": deepcopy(TEST_POLICY)}


def synthetic_cases():
    cases = []
    def add(name, change=None, status="HOLD", reason=None, remaining=None):
        packet = synthetic_base()
        if change:
            change(packet)
        cases.append({"id": name, "evidenceOrigin": "SYNTHETIC_TEST_ONLY", "input": packet,
            "expected": {"status": status, "reason": reason, "remainingStopsDiagnostic": remaining}})
    def row(p): return p["snapshot"]["rows"][0]
    add("forward-one-stop", status="DEMO_PROGRESS_OK", remaining=1)
    add("at-destination", lambda p: row(p).update(sequence=3, stopSourceId=source_key("stop", "0001")), "DEMO_PROGRESS_OK", remaining=0)
    add("stationary-new-observation", lambda p: row(p).update(sequence=1, stopSourceId=source_key("stop", "0001"), point=[35.1, 128.1]), "DEMO_PROGRESS_OK", remaining=2)
    add("repeated-stop-without-occurrence", lambda p: row(p).update(sequence=None, stopSourceId=source_key("stop", "0001")), reason="SOURCE_OCCURRENCE_MISSING_OR_AMBIGUOUS")
    add("wrong-direction", lambda p: row(p).update(directionCode="2"), reason="DIRECTION_CHANGED_OR_WRONG_DIRECTION")
    add("turnaround-direction-switch", lambda p: row(p).update(directionCode="2", sequence=1), reason="DIRECTION_CHANGED_OR_WRONG_DIRECTION")
    add("reverse-sequence", lambda p: (p["previous"].update(sequence=3), row(p).update(sequence=2)), reason="REVERSE_PROGRESS_OR_TURNAROUND_NO_WRAP", remaining=1)
    add("spatial-jump", lambda p: row(p).update(point=[37.1, 128.1]), reason="SPATIAL_JUMP", remaining=1)
    add("sequence-jump", lambda p: (p["policy"].update(maxSequenceStep=1), row(p).update(sequence=3, stopSourceId=source_key("stop", "0001"))), reason="SEQUENCE_JUMP", remaining=0)
    add("selected-vehicle-disappears", lambda p: row(p).update(vehicleNo="DEMO-BUS-B"), reason="SELECTED_VEHICLE_MISSING_NO_REPLACEMENT")
    add("empty-location-response", lambda p: p["snapshot"].update(rows=[]), reason="SELECTED_VEHICLE_MISSING_NO_REPLACEMENT")
    add("duplicate-source-id", lambda p: p["snapshot"]["rows"].append(deepcopy(row(p))), reason="MULTIPLE_CANDIDATES_OR_DUPLICATE_ID")
    add("parallel-unselected-candidates", lambda p: (p.update(previous=None), p["context"].update(selectedVehicleNo=None), p["snapshot"]["rows"].append({**row(p), "vehicleNo": "DEMO-BUS-B"})), reason="MULTIPLE_CANDIDATES_OR_DUPLICATE_ID")
    add("one-unselected-candidate", lambda p: (p.update(previous=None), p["context"].update(selectedVehicleNo=None)), reason="USER_SELECTION_MISSING", remaining=1)
    add("selected-with-nearby-other-bus", lambda p: p["snapshot"]["rows"].append({**row(p), "vehicleNo": "DEMO-BUS-B"}), "DEMO_PROGRESS_OK", remaining=1)
    add("source-stale", lambda p: row(p).update(observedAt="2026-10-15T13:59:00+00:00"), reason="SOURCE_STALE", remaining=1)
    add("receipt-stale", lambda p: p.update(now="2026-10-15T14:01:10+00:00"), reason="RECEIPT_STALE", remaining=1)
    add("observation-time-unknown", lambda p: row(p).update(observedAt=None), reason="SOURCE_OBSERVED_AT_UNKNOWN", remaining=1)
    add("direction-mapping-unknown", lambda p: row(p).update(directionCode=None), reason="SOURCE_DIRECTION_MAPPING_UNVERIFIED", remaining=1)
    add("duplicate-observation-time", lambda p: row(p).update(observedAt=p["previous"]["observedAt"]), reason="SOURCE_TIME_DUPLICATE_OR_REVERSED", remaining=1)
    add("reversed-receipt-time", lambda p: p["snapshot"].update(fetchedAt="2026-10-15T13:59:59+00:00"), reason="RECEIPT_DUPLICATE_OR_REVERSED", remaining=1)
    add("future-source-time", lambda p: row(p).update(observedAt="2026-10-15T14:00:20+00:00"), reason="SOURCE_OBSERVATION_IN_FUTURE", remaining=1)
    add("coordinates-missing", lambda p: row(p).update(point=None), reason="BUS_COORDINATES_UNKNOWN", remaining=1)
    add("unknown-stop-id", lambda p: row(p).update(stopSourceId=source_key("stop", "MISSING")), reason="SOURCE_OCCURRENCE_MISSING_OR_AMBIGUOUS")
    add("past-destination", lambda p: p["context"].update(destinationSequence=2), "DEMO_PROGRESS_OK", remaining=0)
    # Modify the past-destination input separately to retain a genuinely valid target.
    cases[-1]["input"]["snapshot"]["rows"][0].update(sequence=3, stopSourceId=source_key("stop", "0001"))
    cases[-1]["expected"].update(status="HOLD", reason="DESTINATION_PASSED_NO_AUTOMATIC_COMPLETION", remainingStopsDiagnostic=None)
    add("before-boarding", lambda p: (p["context"].update(boardSequence=2), row(p).update(sequence=1, stopSourceId=source_key("stop", "0001"))), reason="BEFORE_BOARDING_OCCURRENCE")
    add("cross-provider-row", lambda p: row(p).update(provider="TAGO"), reason="FOREIGN_ROUTE_PROVIDER_OR_MODE_ROWS_EXCLUDED")
    add("cross-mode-row", lambda p: row(p).update(sourceMode="LIVE"), reason="FOREIGN_ROUTE_PROVIDER_OR_MODE_ROWS_EXCLUDED")
    add("other-route-row", lambda p: row(p).update(routeSourceId=source_key("route", "OTHER", "00")), reason="FOREIGN_ROUTE_PROVIDER_OR_MODE_ROWS_EXCLUDED")
    add("boolean-sequence", lambda p: row(p).update(sequence=True), "REJECT_INPUT", "INVALID_INPUT_OR_POLICY")
    add("invalid-coordinates", lambda p: row(p).update(point=[91, 128]), "REJECT_INPUT", "INVALID_INPUT_OR_POLICY")
    add("naive-time", lambda p: row(p).update(observedAt="2026-10-15T14:00:05"), "REJECT_INPUT", "INVALID_INPUT_OR_POLICY")
    add("destination-not-later", lambda p: p["context"].update(destinationSequence=1), "REJECT_INPUT", "INVALID_INPUT_OR_POLICY")
    add("previous-vehicle-mismatch", lambda p: p["previous"].update(selectedVehicleNo="DEMO-BUS-B"), "REJECT_INPUT", "INVALID_INPUT_OR_POLICY")
    add("upstream-timeout", lambda p: p["snapshot"].update(availability="UPSTREAM_TIMEOUT", rows=[]), reason="SOURCE_UNAVAILABLE")
    add("network-unavailable", lambda p: p["snapshot"].update(availability="NETWORK_UNAVAILABLE", rows=[]), reason="SOURCE_UNAVAILABLE")
    add("future-receipt", lambda p: p["snapshot"].update(fetchedAt="2026-10-15T14:00:20+00:00"), reason="RECEIPT_TIME_IN_FUTURE", remaining=1)
    return cases


def build():
    cases = synthetic_cases()
    fixture = {"kind": "SYNTHETIC_TEST_ONLY_NOT_API_RESPONSE", "issue": "MIN-52",
        "sharedSeed": cases[0]["input"]["seed"],
        "cases": [{**c, "input": {k: v for k, v in c["input"].items() if k != "seed"}} for c in cases]}
    synthetic_results = [{"id": c["id"], "expected": c["expected"], "actual": evaluate(**c["input"])} for c in cases]
    seed = load_default_seed()
    real = []
    # Explicit source-record choices, not first/nearest candidate selection or Ride truth.
    sources = [("min39-jinju-location-110-0.json", "5844", "2", 15, 0),
               ("min39-jinju-120-bracket-before.json", "5443", "2", 46, 18),
               ("min39-jinju-120-bracket-after.json", "5443", "2", 46, 18),
               ("min39-jinju-120-bracket-before.json", "5849", "1", 45, 32)]
    hashes = {p["file"]: p["sha256Utf8Lf"] for p in seed["provenance"]}
    for name, vehicle, direction, destination, expected_delta in sources:
        path = HERE / "fixtures" / name
        envelope = json.loads(path.read_text(encoding="utf-8"))
        snap = jinju_snapshot(envelope)
        route = source_key("route", envelope["parameters"]["routeNo"], envelope["parameters"]["suptNo"])
        context = {"provider": "JINJU", "sourceMode": "LIVE", "routeSourceId": route,
            "direction": direction, "rideId": "SOURCE-REPLAY-NOT-A-RIDE", "selectedVehicleNo": vehicle,
            "boardSequence": 1, "destinationSequence": destination}
        real.append({"file": str(path.relative_to(ROOT).as_posix()), "replayClock": envelope["fetchedAt"],
            "context": context, "expectedStaticOrdinalDelta": expected_delta,
            "contextBasis": "Explicit public source ID and static occurrence arithmetic, not user selection or independent vehicle truth",
            "actual": evaluate(seed, context, snap, envelope["fetchedAt"])})
        hashes[path.relative_to(ROOT).as_posix()] = hashlib.sha256(path.read_text(encoding="utf-8").encode()).hexdigest()
    report = {"issue": "MIN-52", "scope": "OFFLINE_CALCULATION_AND_FAILURE_REPLAY_ONLY", "startMain": "2cf4cb7",
        "sourceFilesSha256Utf8Lf": hashes, "sourceReplays": real, "syntheticCases": synthetic_results,
        "counts": {"savedSourceReplays": len(real), "syntheticCases": len(synthetic_results),
                   "syntheticStatuses": dict(Counter(r["actual"]["status"] for r in synthetic_results))},
        "operatingPolicy": {"status": "UNVERIFIED", "values": dict.fromkeys(POLICY_FIELDS)},
        "g1Decision": "FAIL_FOR_LIVE", "liveRideConfirmationAllowed": False,
        "limitations": ["No new API requests, device/GPS/NFC tests or field rides",
            "Saved October 7 public responses are source replays, not current observations",
            "No verified LIVE drctNm-to-drct mapping or source observedAt; fetchedAt is receipt time",
            "Synthetic numbers and scenarios are not measured accuracy, operating limits or identity proof",
            "MIN-48 and MIN-56 field acceptance remains incomplete; no 130 product support added",
            "No automatic vehicle/Ride substitution, completion, evaluation eligibility or alert dispatch"]}
    return fixture, report


def main():
    fixture, report = build()
    for path, value in ((HERE / "fixtures/min52-synthetic.json", fixture), (ROOT / "docs/data/MIN-52-results.json", report)):
        path.write_text(json.dumps(value, ensure_ascii=False, indent=2, allow_nan=False) + "\n", encoding="utf-8")
    print(json.dumps(report["counts"], ensure_ascii=False))


if __name__ == "__main__":
    main()
