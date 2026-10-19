"""MIN-48 bounded, ephemeral GPS evidence PoC; never authenticates a vehicle.

Numeric examples are accepted ONLY for explicitly synthetic DEMO cases.
No network, OS location access, file writes, or route/vehicle reassignment.
"""
from datetime import datetime
import math

LIMIT_KEYS = ("maxDistanceM", "maxAccuracyM", "maxAgeSeconds", "maxSkewSeconds", "maxGapSeconds",
              "minimumConsecutiveSamples", "minimumMovementM", "maxHeadingDifferenceDegrees")
UNVERIFIED_POLICY = {"state": "UNVERIFIED", **dict.fromkeys(LIMIT_KEYS)}
RADIUS_M = 6_371_008.8


def number(value, low, high):
    try:
        valid = type(value) in (int, float) and math.isfinite(value) and low <= value <= high
    except OverflowError:
        valid = False
    if not valid:
        raise ValueError("INVALID_NUMBER")
    return value


def coordinates(sample):
    return number(sample["lat"], -90, 90), number(sample["lng"], -180, 180)


def stamp(value):
    result = datetime.fromisoformat(value)
    if result.tzinfo is None:
        raise ValueError("TIMEZONE_REQUIRED")
    return result


def distance_m(a, b):
    lat1, lng1 = coordinates(a)
    lat2, lng2 = coordinates(b)
    dlat, dlng = math.radians(lat2-lat1), math.radians(lng2-lng1)
    h = math.sin(dlat/2)**2 + math.cos(math.radians(lat1))*math.cos(math.radians(lat2))*math.sin(dlng/2)**2
    return 2*RADIUS_M*math.asin(math.sqrt(min(1, max(0, h))))


def bearing(a, b):
    lat1, lng1 = coordinates(a)
    lat2, lng2 = coordinates(b)
    lat1, lat2, dlng = math.radians(lat1), math.radians(lat2), math.radians(lng2-lng1)
    return math.degrees(math.atan2(math.sin(dlng)*math.cos(lat2),
        math.cos(lat1)*math.sin(lat2)-math.sin(lat1)*math.cos(lat2)*math.cos(dlng))) % 360


def evaluate(case, policy=None):
    """Return minimal derived evidence, never raw device coordinates or a new ID."""
    policy = UNVERIFIED_POLICY if policy is None else policy
    for key in ("caseId", "sourceMode"):
        if not isinstance(case[key], str) or not 1 <= len(case[key]) <= 128:
            raise ValueError("INVALID_METADATA")
    if policy["state"] not in ("UNVERIFIED", "SYNTHETIC_TEST_ONLY"):
        raise ValueError("INVALID_POLICY_STATE")
    # Never echo arbitrary nested input/coordinates through metadata or identity.
    identity = {key: case["identity"].get(key) for key in ("rideId", "vehicleId", "routeKey", "direction")}
    if any(value is not None and (not isinstance(value, str) or not 1 <= len(value) <= 128)
           for value in identity.values()):
        raise ValueError("INVALID_IDENTITY")
    baseline = case.get("independentVerification", "UNCERTAIN")
    if baseline not in ("CONFIRMED", "UNCERTAIN", "UNMATCHED"):
        raise ValueError("INVALID_BASELINE")
    out = {"caseId": case["caseId"], "sourceMode": case["sourceMode"], "identity": identity,
           "evidenceOrigin": "SYNTHETIC_TEST_ONLY" if case.get("kind") == "SYNTHETIC_TEST_ONLY" else "EPHEMERAL_INPUT_UNVERIFIED",
           "decision": "HOLD", "verification": {"method": "USER_CONFIRM", "result": baseline, "gpsEvidence": "INCONCLUSIVE"},
           "publicEligible": False, "reasonCodes": [], "diagnostics": {},
           "rawDeviceCoordinatesRetained": False, "policyState": policy["state"]}

    def finish(reason, evidence="INCONCLUSIVE", decision="HOLD"):
        out["reasonCodes"].append(reason)
        out["verification"]["gpsEvidence"] = evidence
        out["decision"] = decision
        if (decision in ("HOLD", "REJECT_INPUT") or evidence == "CONTRADICTS") and baseline == "CONFIRMED":
            out["verification"]["result"] = "UNCERTAIN"
        if case["sourceMode"] == "LIVE":
            # Current G1 failure applies even if a caller claims an independent match.
            out["verification"]["result"] = "UNMATCHED" if baseline == "UNMATCHED" else "UNCERTAIN"
            out["reasonCodes"].append("CURRENT_G1_FAIL_FOR_LIVE")
        return out

    if case["sourceMode"] not in ("LIVE", "DEMO"):
        return finish("INVALID_SOURCE_MODE", decision="REJECT_INPUT")
    if not identity.get("rideId") or not identity.get("vehicleId") or not identity.get("routeKey") or not identity.get("direction"):
        return finish("NO_FIXED_RIDE_OR_VEHICLE_IDENTITY")
    if policy["state"] == "SYNTHETIC_TEST_ONLY" and (case["sourceMode"] != "DEMO" or case.get("kind") != "SYNTHETIC_TEST_ONLY"):
        return finish("TEST_THRESHOLDS_FORBIDDEN_FOR_LIVE", decision="REJECT_INPUT")
    if case.get("consented") is not True:
        return finish("NO_LOCATION_CONSENT", "UNAVAILABLE")
    if case.get("permission") != "granted_precise":
        return finish("PERMISSION_DENIED_OR_UNKNOWN", "UNAVAILABLE") if case.get("permission") in ("denied", "unknown") else finish("APPROXIMATE_LOCATION")
    if case.get("network") != "online":
        out["displayLabel"] = "기기 추정" if case.get("network") == "offline" else "위치 비교 대기"
        return finish("OFFLINE_OR_NETWORK_FAILURE")
    frames = case.get("frames", [])
    if not frames:
        return finish("NO_CURRENT_DEVICE_FIX", "UNAVAILABLE")
    if not isinstance(frames, list) or len(frames) > 16:
        return finish("INVALID_OR_UNBOUNDED_SAMPLE_BATCH", decision="REJECT_INPUT")
    try:
        now = stamp(case["evaluatedAt"])
        device_points, target_points, times, bands = [], [], [], []
        ages, skews, accuracies = [], [], []
        multiple_possible = False
        for frame in frames:
            device = frame["device"]
            coordinates(device)
            if device.get("mocked") is True:
                return finish("MOCKED_DEVICE_FIX")
            if device.get("accuracyM") is None or device.get("measuredAt") is None:
                return finish("DEVICE_ACCURACY_OR_MEASUREMENT_TIME_UNKNOWN")
            device_accuracy = number(device["accuracyM"], 0, float("inf"))
            measured = stamp(device["measuredAt"])
            age = (now-measured).total_seconds()
            if age < 0:
                return finish("FUTURE_DEVICE_FIX")
            candidates = frame["candidates"]
            if not isinstance(candidates, list):
                raise ValueError("INVALID_CANDIDATES")
            keys = [b["vehicleId"] for b in candidates]
            if len(keys) != len(set(keys)):
                return finish("DUPLICATE_CANDIDATE_ID")
            targets = [b for b in candidates if b["vehicleId"] == identity["vehicleId"]]
            if len(targets) != 1:
                return finish("TARGET_MISSING_OR_AMBIGUOUS")
            target = targets[0]
            if target.get("routeKey") != identity["routeKey"] or target.get("direction") != identity["direction"]:
                return finish("TARGET_ROUTE_OR_DIRECTION_MISMATCH")
            for bus in candidates:
                if bus.get("directionMappingVerified") is not True:
                    return finish("SOURCE_DIRECTION_MAPPING_UNVERIFIED")
                if bus.get("routeKey") != identity["routeKey"] or bus.get("direction") != identity["direction"]:
                    continue  # Only an explicit, validated metadata mismatch can exclude a candidate.
                coordinates(bus)
                if bus.get("observedAt") is None or bus.get("accuracyM") is None:
                    return finish("BUS_OBSERVATION_TIME_OR_ACCURACY_UNKNOWN")
                bus_accuracy = number(bus["accuracyM"], 0, float("inf"))
                observed = stamp(bus["observedAt"])
                bus_age, skew = (now-observed).total_seconds(), abs((measured-observed).total_seconds())
                if bus_age < 0:
                    return finish("FUTURE_BUS_OBSERVATION")
                d = distance_m(device, bus)
                # A nominal radius calculation, NOT a guaranteed bound/confidence interval.
                lower, upper = max(0, d-device_accuracy-bus_accuracy), d+device_accuracy+bus_accuracy
                ages.extend((age, bus_age)); skews.append(skew); accuracies.extend((device_accuracy, bus_accuracy))
                if bus is target:
                    bands.append((lower, upper, d))
                elif policy.get("maxDistanceM") is not None and lower <= policy["maxDistanceM"]:
                    multiple_possible = True
            sequence = target.get("sequence")
            if type(sequence) is not int or sequence < 1:
                return finish("SOURCE_PROGRESS_UNKNOWN")
            device_points.append(device); target_points.append(target); times.append(measured)
        out["diagnostics"] = {"sampleCount": len(frames), "lastDistanceM": round(bands[-1][2], 3),
            "nominalLastDistanceBandM": [round(v, 3) for v in bands[-1][:2]],
            "maximumAgeSeconds": max(ages), "maximumSkewSeconds": max(skews), "maximumAccuracyM": max(accuracies),
            "note": "Nominal uncertainty radii only; no guaranteed spatial bound or vehicle identity"}
        if policy["state"] != "SYNTHETIC_TEST_ONLY" or any(policy.get(k) is None for k in LIMIT_KEYS):
            return finish("OPERATING_THRESHOLDS_UNVERIFIED")
        if case["sourceMode"] != "DEMO" or case.get("kind") != "SYNTHETIC_TEST_ONLY":
            return finish("TEST_THRESHOLDS_FORBIDDEN_FOR_LIVE", decision="REJECT_INPUT")
        for key in LIMIT_KEYS:
            number(policy[key], 0, float("inf"))
        if type(policy["minimumConsecutiveSamples"]) is not int or policy["minimumConsecutiveSamples"] < 2:
            raise ValueError("INVALID_SAMPLE_COUNT")
        if len(frames) < policy["minimumConsecutiveSamples"]:
            return finish("INSUFFICIENT_CONSECUTIVE_SAMPLES")
        if max(accuracies) > policy["maxAccuracyM"]:
            return finish("ACCURACY_TOO_POOR_FOR_TEST_POLICY")
        if max(ages) > policy["maxAgeSeconds"] or max(skews) > policy["maxSkewSeconds"]:
            return finish("STALE_OR_ASYNCHRONOUS_TEST_SAMPLES")
        gaps = [(b-a).total_seconds() for a, b in zip(times, times[1:])]
        if any(g <= 0 or g > policy["maxGapSeconds"] for g in gaps):
            return finish("DUPLICATE_REVERSED_OR_GAPPED_DEVICE_TIME")
        bus_times = [stamp(b["observedAt"]) for b in target_points]
        if any(b <= a for a, b in zip(bus_times, bus_times[1:])):
            return finish("DUPLICATE_OR_REVERSED_BUS_TIME")
        if multiple_possible:
            return finish("MULTIPLE_NEARBY_CANDIDATES")
        progress = [b["sequence"] for b in target_points]
        if any(b < a for a, b in zip(progress, progress[1:])):
            return finish("REVERSE_OR_TURNAROUND_PROGRESS")
        user_travel, bus_travel = distance_m(device_points[0], device_points[-1]), distance_m(target_points[0], target_points[-1])
        out["diagnostics"].update(deviceEndpointTravelM=round(user_travel, 3), busEndpointTravelM=round(bus_travel, 3))
        if min(user_travel, bus_travel) < policy["minimumMovementM"] or len(set(progress)) < 2:
            return finish("STATIONARY_OR_MOVEMENT_INCONCLUSIVE")
        delta = abs(bearing(device_points[0], device_points[-1])-bearing(target_points[0], target_points[-1]))
        delta = min(delta, 360-delta)
        out["diagnostics"]["endpointHeadingDifferenceDegrees"] = round(delta, 3)
        if delta > policy["maxHeadingDifferenceDegrees"]:
            return finish("MOVEMENT_DIRECTION_CONTRADICTS_TEST_POLICY", "CONTRADICTS", "GEOMETRY_CONTRADICTS")
        if any(lower > policy["maxDistanceM"] for lower, upper, d in bands):
            return finish("DISTANCE_CONTRADICTS_TEST_POLICY", "CONTRADICTS", "GEOMETRY_CONTRADICTS")
        if any(upper > policy["maxDistanceM"] for lower, upper, d in bands):
            return finish("NOMINAL_UNCERTAINTY_CROSSES_TEST_DISTANCE")
        return finish("SYNTHETIC_GEOMETRY_SUPPORTS_ONLY", "SUPPORTS", "SUPPORTS_ONLY")
    except (ValueError, TypeError, KeyError, AttributeError, IndexError):
        return finish("INVALID_INPUT", decision="REJECT_INPUT")


def nfc_evaluate(case):
    """Static test-tag mapping is not physical bus/boarding authentication."""
    result = {"caseId": case["caseId"], "decision": "HOLD", "verificationResult": "UNCERTAIN", "publicEligible": False}
    if case.get("sourceMode") != "DEMO":
        return dict(result, reasonCode="NFC_LIVE_NOT_AUTHORIZED")
    conditions = ((case.get("enabled") is True, "P1_DISABLED"),
                  (case.get("readingAvailable") is True, "DEVICE_UNSUPPORTED_OR_UNVERIFIED"),
                  (case.get("installationPermission") == "AUTHORIZED_TEST_ONLY", "INSTALLATION_PERMISSION_NOT_SECURED"),
                  (case.get("network") == "online", "SERVER_MAPPING_UNAVAILABLE"),
                  (case.get("mappingActive") is True, "TAG_MAPPING_MISSING_OR_REVOKED"))
    for passed, reason in conditions:
        if not passed:
            return dict(result, reasonCode=reason)
    if (not case.get("tagId") or not case.get("vehicleId") or not case.get("mappedVehicleId")
            or case["tagId"] != case.get("mappingTagId") or case["vehicleId"] != case["mappedVehicleId"]):
        return dict(result, reasonCode="SERVER_TAG_MAPPING_TARGET_MISMATCH")
    return dict(result, decision="TEST_MAPPING_ONLY", reasonCode="STATIC_TAG_CAN_BE_COPIED_OR_REPLAYED")


def check_retry_envelope(original, retried):
    """Audit an immutable retry fixture; never send or modify a rating."""
    keys = ("rideId", "vehicleId")
    if any(not original.get(k) for k in keys):
        return {"decision": "REJECT_INVALID_ORIGINAL"}
    if any(original[k] != retried.get(k) for k in keys):
        return {"decision": "REJECT_IDENTITY_MUTATION"}
    return {"decision": "UNCHANGED" if original == retried else "REJECT_PAYLOAD_MUTATION"}


if __name__ == "__main__":
    # Future consented sample batches may be piped in memory. No input file,
    # location API, raw trace, or trajectory output is created by this program.
    import argparse
    import json
    import sys
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ephemeral-stdin", action="store_true", required=True)
    parser.parse_args()
    try:
        raw = sys.stdin.read(100_001)
        if len(raw) > 100_000:
            raise ValueError("INPUT_TOO_LARGE")
        result = evaluate(json.loads(raw))  # Operating policy stays UNVERIFIED.
    except (ValueError, KeyError, TypeError, AttributeError):
        result = {"decision": "REJECT_INPUT", "reasonCodes": ["INVALID_INPUT"], "rawDeviceCoordinatesRetained": False}
    print(json.dumps(result, ensure_ascii=False, allow_nan=False))
