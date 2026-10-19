"""MIN-48 synthetic cases and audit of historical public bus samples.

No current user GPS is collected. All saved location scenarios are synthetic.
"""
from copy import deepcopy
from collections import Counter
import json
import hashlib
from pathlib import Path

from gps_crosscheck import LIMIT_KEYS, UNVERIFIED_POLICY, check_retry_envelope, evaluate, nfc_evaluate

HERE = Path(__file__).resolve().parent


def synthetic_cases():
    # These values demonstrate branches only; none are recommended production settings.
    policy = dict(state="SYNTHETIC_TEST_ONLY", maxDistanceM=50, maxAccuracyM=30, maxAgeSeconds=10,
                  maxSkewSeconds=2, maxGapSeconds=5, minimumConsecutiveSamples=3,
                  minimumMovementM=10, maxHeadingDifferenceDegrees=30)
    frames = []
    for index in range(3):
        at = f"2026-10-13T00:00:0{index*2}+00:00"
        device = {"lat": 35.1535+index*.0002, "lng": 128.0985, "accuracyM": 5, "measuredAt": at, "mocked": False}
        bus = {"vehicleId": "DEMO-V1", "routeKey": "DEMO-R1", "direction": "1", "directionMappingVerified": True,
               "lat": device["lat"]+.00005, "lng": device["lng"], "accuracyM": 5, "observedAt": at, "sequence": index+1}
        frames.append({"device": device, "candidates": [bus]})
    base = {"caseId": "single-moving", "kind": "SYNTHETIC_TEST_ONLY", "sourceMode": "DEMO",
            "consented": True, "permission": "granted_precise", "network": "online", "evaluatedAt": "2026-10-13T00:00:06+00:00",
            "identity": {"rideId": "DEMO-RIDE-1", "vehicleId": "DEMO-V1", "routeKey": "DEMO-R1", "direction": "1"},
            "independentVerification": "UNCERTAIN", "frames": frames}
    cases = []

    def add(name, mutate=None, configured=True):
        case = deepcopy(base)
        case["caseId"] = name
        if mutate: mutate(case)
        cases.append({"input": case, "policy": deepcopy(policy if configured else UNVERIFIED_POLICY)})

    add("single-moving")
    add("independently-confirmed-demo-only", lambda c: c.update(independentVerification="CONFIRMED"))
    add("operating-limits-unset", configured=False)
    add("test-limits-on-live-rejected", lambda c: c.update(sourceMode="LIVE"))
    add("permission-denied", lambda c: c.update(permission="denied"))
    add("consent-absent", lambda c: c.update(consented=False))
    add("approximate-location", lambda c: c.update(permission="granted_approximate"))
    add("offline-device-estimate", lambda c: c.update(network="offline"))
    add("network-timeout", lambda c: c.update(network="timeout"))
    add("no-current-fix", lambda c: c.update(frames=[]))
    add("one-fix-insufficient", lambda c: c.update(frames=c["frames"][:1]))
    add("side-by-side-buses", lambda c: [f["candidates"].append(dict(f["candidates"][0], vehicleId="DEMO-V2", lat=f["device"]["lat"]+.0001)) for f in c["frames"]])
    add("stationary-at-stop", lambda c: [f.update(device=deepcopy(c["frames"][0]["device"]), candidates=[deepcopy(c["frames"][0]["candidates"][0])]) for f in c["frames"]])
    # Keep distinct timestamps in the stationary case: no-motion is distinct from cached duplicate time.
    stationary = cases[-1]["input"]
    for index, frame in enumerate(stationary["frames"]):
        at = f"2026-10-13T00:00:0{index*2}+00:00"
        frame["device"]["measuredAt"] = frame["candidates"][0]["observedAt"] = at
    add("poor-device-accuracy", lambda c: [f["device"].update(accuracyM=100) for f in c["frames"]])
    add("bus-time-unverified", lambda c: [f["candidates"][0].update(observedAt=None) for f in c["frames"]])
    add("bus-accuracy-absent", lambda c: [f["candidates"][0].update(accuracyM=None) for f in c["frames"]])
    add("direction-mapping-unverified", lambda c: [f["candidates"][0].update(directionMappingVerified=False) for f in c["frames"]])
    add("opposite-route-direction", lambda c: [f["candidates"][0].update(direction="2") for f in c["frames"]])
    add("reverse-or-turnaround", lambda c: [f["candidates"][0].update(sequence=3-i) for i, f in enumerate(c["frames"])])
    add("stale-samples", lambda c: c.update(evaluatedAt="2026-10-13T00:01:00+00:00"))
    add("candidate-disappears", lambda c: c["frames"][-1].update(candidates=[]))
    add("bad-coordinate", lambda c: c["frames"][0]["device"].update(lat=91))
    add("negative-accuracy", lambda c: c["frames"][0]["device"].update(accuracyM=-1))
    add("mocked-fix", lambda c: c["frames"][0]["device"].update(mocked=True))
    add("far-moving-candidate", lambda c: [f["candidates"][0].update(lng=128.1085) for f in c["frames"]])
    return {"kind": "SYNTHETIC_TEST_ONLY", "operatingRecommendations": dict.fromkeys(LIMIT_KEYS), "cases": cases}


def nfc_cases():
    base = {"caseId": "test-mapping", "sourceMode": "DEMO", "enabled": True, "readingAvailable": True,
            "installationPermission": "AUTHORIZED_TEST_ONLY", "network": "online", "mappingActive": True,
            "tagId": "00000000-0000-4000-8000-000000000048", "mappingTagId": "00000000-0000-4000-8000-000000000048",
            "vehicleId": "DEMO-V1", "mappedVehicleId": "DEMO-V1"}
    cases = [base]
    for name, change in (("disabled", {"enabled": False}), ("unsupported", {"readingAvailable": False}),
                         ("no-installation-permit", {"installationPermission": None}), ("offline", {"network": "offline"}),
                         ("revoked-or-unknown", {"mappingActive": False}),
                         ("wrong-vehicle", {"mappedVehicleId": "DEMO-V2"}),
                         ("same-tag-replayed", {}), ("live-unsupported", {"sourceMode": "LIVE"})):
        cases.append(dict(base, caseId=name, **change))
    return cases


def historical_source_audit():
    paths = sorted((HERE / "fixtures/min43-20261008-jinju-evening").glob("*-jinju-location.json"))
    rows = [row for path in paths for row in json.loads(path.read_text(encoding="utf-8"))["response"]["busLoc"]["bus"]]
    return {"source": "MIN-43 2026-10-08 evening Jinju 120/0 public location snapshots",
            "inputFiles": [p.relative_to(HERE.parent).as_posix() for p in paths],
            "sha256Utf8Lf": {p.name: hashlib.sha256(p.read_text(encoding="utf-8").encode()).hexdigest() for p in paths},
            "responses": len(paths), "busRows": len(rows),
            "sourceFieldNames": sorted({key for row in rows for key in row}),
            "rowsWithCoordinates": sum(r.get("lgtd") is not None and r.get("lttd") is not None for r in rows),
            "rowsWithAccuracyField": sum(r.get("accuracyM") is not None for r in rows),
            "verifiedObservationTimeRows": 0, "consentedCurrentUserGpsSamples": 0, "independentVehicleTruthCases": 0,
            "note": "Historical public API fields only. altrDtm meaning/timezone unverified; fetchedAt is not observedAt. No user GPS comparison performed."}


def report():
    cases = synthetic_cases()
    results = [evaluate(c["input"], c["policy"]) for c in cases["cases"]]
    rating = {"rideId": "DEMO-RIDE-1", "vehicleId": "DEMO-V1", "body": {"score": 5, "reasonCodes": []}}
    changed_identity = dict(rating, vehicleId="DEMO-V2")
    changed_body = dict(rating, body={"score": 1, "reasonCodes": ["DEMO_REASON"]})
    field_reports = [json.loads((HERE.parent / "docs/data" / name).read_text(encoding="utf-8"))
                     for name in ("MIN-56-results.json", "MIN-56-reverse-results.json")]
    decision = json.loads((HERE.parent / "docs/data/MIN-48-decision.json").read_text(encoding="utf-8"))
    return {"issue": "MIN-48", "execution": "Codex AI offline PoC, no OS location access or API calls",
            "fieldMeasurementState": "USER_TRANSCRIBED_TWO_SESSIONS_2026-10-15_16", "operatingPolicy": UNVERIFIED_POLICY,
            "currentFieldObservation": {"issue": "MIN-56", "asOf": "2026-10-16 Asia/Seoul",
                "evidenceOrigins": [f["evidenceOrigin"] for f in field_reports],
                "reportedSessions": sum(f["observationSessions"] for f in field_reports),
                "reportedGpsSamples": sum(f["distinctSamples"] for f in field_reports),
                "reportedOnboardSamples": sum(f["onboardSamples"] for f in field_reports),
                "originalScreenshotsInspected": sum(f.get("originalGpsScreenshotsInspected", 0) for f in field_reports),
                "reportedDevice": "Galaxy S26 Ultra / Android16", "publicEligible": False,
                "sourceObservedAtVerified": False, "sourceAccuracyVerified": False,
                "references": ["docs/data/MIN-56-results.json", "docs/data/MIN-56-reverse-results.json"]},
            "historicalSourceAudit": historical_source_audit(), "syntheticResults": results,
            "additionalConcurrentFieldObservation": decision.get('concurrentFieldObservation'),
            "userReportedIndoorQualityObservation": decision["deviceStatusObservation"].get("indoorQualityDegradationObservation"),
            "syntheticDecisionCounts": dict(Counter(r["decision"] for r in results)),
            "nfcSyntheticResults": [nfc_evaluate(c) for c in nfc_cases()],
            "ratingRetryChecks": {"sameEnvelope": check_retry_envelope(rating, deepcopy(rating)),
                                  "gpsAttemptsVehicleChange": check_retry_envelope(rating, changed_identity),
                                  "bodyChanged": check_retry_envelope(rating, changed_body)},
            "limitations": ["All GPS comparison locations in this report are synthetic, raw coordinates omitted from results",
                            "This report's GPS comparisons remain synthetic; the separate MIN-56 partial field transcript does not establish independent vehicle truth or operating limits",
                            "No numeric production threshold or GPS/NFC vehicle identity certification",
                            "Current BoardRideRequest lacks measurement time; Backend GPS compares boarding stop, not moving bus",
                            "No Backend/Mobile/real-device integration executed; existing Ride/rating identity never modified"]}


if __name__ == "__main__":
    target = HERE.parent / "docs/data/MIN-48-results.json"
    result = report()
    target.write_text(json.dumps(result, ensure_ascii=False, indent=2, allow_nan=False)+"\n", encoding="utf-8")
    (HERE / "fixtures/min48-synthetic.json").write_text(json.dumps(synthetic_cases(), ensure_ascii=False, indent=2)+"\n", encoding="utf-8")
    print(json.dumps({"saved": "MIN-48 synthetic report; field evidence remains separate",
                      "reportedGpsSamples": result["currentFieldObservation"]["reportedGpsSamples"],
                      "originalScreenshotsInspected": result["currentFieldObservation"]["originalScreenshotsInspected"]}))
