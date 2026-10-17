"""MIN-56 offline stationary-observation audit. Never promote a source candidate to a ride."""
from collections import Counter
from datetime import datetime, timedelta
import hashlib
import json
from pathlib import Path
import re

from arrival_match_poc import normalize_jinju

ROOT = Path(__file__).resolve().parent.parent
OBSERVATIONS = ROOT / "data/fixtures/min56-stationary-observations.json"
DIRECTORIES = ("min56-20261016-213816-stationary", "min56-20261016-220816-stationary-continuation")


def at(value):
    result = datetime.fromisoformat(value)
    if result.tzinfo is None:
        raise ValueError("TIMEZONE_REQUIRED")
    return result


def correlate(event, frames, reported_minute_at=None):
    """Unknown reported routes stay unknown, even when the suffix has one source route."""
    suffix = event["plateSuffix"]
    route = event["routeNo"]
    matches, suffix_routes = [], set()
    duplicate = False
    for path, frame in frames:
        rows = normalize_jinju(frame, "arrival")
        keys = Counter((r["routeKey"], r["vehicleNo"]) for r in rows)
        for row in rows:
            if row["vehicleNo"] != suffix:
                continue
            suffix_routes.add(row["routeKey"][1])
            if route is not None and row["routeKey"][1] != route:
                continue
            duplicate |= keys[(row["routeKey"], row["vehicleNo"])] != 1
            matches.append({"fixture": path, "fetchedAt": frame["fetchedAt"],
                "sourceRouteNo": row["routeKey"][1], "sourceSuptNo": row["routeKey"][2],
                "remainingStopsRaw": row["remainingStops"]})
    if route is None:
        state = "REPORTED_ROUTE_UNCERTAIN"
    elif duplicate or len({(r["sourceRouteNo"], r["sourceSuptNo"]) for r in matches}) > 1:
        state = "AMBIGUOUS_SOURCE_CANDIDATE"
    elif matches:
        state = "REPORTED_ROUTE_SUFFIX_CORROBORATED"
    else:
        state = "NOT_SEEN_IN_CAPTURED_ARRIVALS"
    zero = [m for m in matches if m["remainingStopsRaw"] == 0]
    nearest = min(matches, key=lambda m: abs((at(m["fetchedAt"]) - reported_minute_at).total_seconds())) if matches and reported_minute_at else None
    return {**event, "sourceCorrespondence": state, "matchingResponseRows": len(matches),
            "sourceRoutesForReportedSuffix": sorted(suffix_routes),
            "candidateKeys": sorted({f"JINJU/{m['sourceRouteNo']}/{m['sourceSuptNo']}/{suffix}" for m in matches}),
            "firstCandidateReceipt": matches[0] if matches else None,
            "lastCandidateReceipt": matches[-1] if matches else None,
            "lastZeroRemainingStopsReceipt": zero[-1] if zero else None,
            "closestCandidateReceiptToReportedMinuteStart": nearest,
            "closestReceiptOffsetFromMinuteStartSeconds": round((at(nearest["fetchedAt"]) - reported_minute_at).total_seconds(), 3) if nearest else None,
            "supportingFixtures": sorted({m["fixture"] for m in matches}),
            "fullPlateIdentityVerified": False, "rideConfirmation": "NOT_TESTED", "publicEligible": False}


def build():
    packet = json.loads(OBSERVATIONS.read_text(encoding="utf-8"))
    if not packet["observationCompletedReported"] or packet["plannedSourceStopId"] != "47009":
        raise ValueError("OBSERVATION_INCOMPLETE_OR_WRONG_STOP")
    start, end = at(packet["observationStartAtReported"]), at(packet["observationEndAtReported"])
    if end <= start:
        raise ValueError("INVALID_OBSERVATION_WINDOW")
    # Review padding is an analysis selection, never an operating freshness threshold.
    lower, upper = start - timedelta(minutes=5), end + timedelta(minutes=5)
    hashes, frames, collections = {}, [], []
    for directory in DIRECTORIES:
        source = ROOT / "data/fixtures" / directory
        manifest = json.loads((source / "manifest.json").read_text(encoding="utf-8"))
        if manifest["status"] != "WINDOW_FINISHED" or any(a["result"] != "PROBE_SUCCEEDED" for a in manifest["attempts"]):
            raise ValueError("COLLECTION_INCOMPLETE_OR_FAILED")
        counts = Counter()
        for path in sorted(source.glob("*.json")):
            relative = path.relative_to(ROOT).as_posix()
            hashes[relative] = hashlib.sha256(path.read_text(encoding="utf-8").encode()).hexdigest()
            if path.name == "manifest.json":
                continue
            frame = json.loads(path.read_text(encoding="utf-8"))
            arrival = "-arrival-47009.json" in path.name
            expected = {"bstaSrvcId": "47009"} if arrival else {"routeNo": "130", "suptNo": "0"}
            if (frame.get("provider") != "JINJU" or frame.get("sourceMode") != "LIVE"
                    or frame.get("httpStatus") != 200 or str(frame["response"].get("resultCode")) != "200"
                    or frame.get("parameters") != expected):
                raise ValueError("SOURCE_SCOPE_OR_RESPONSE_INVALID")
            counts["arrivalFrames" if arrival else "locationFrames"] += 1
            if arrival and lower <= at(frame["fetchedAt"]) <= upper:
                frames.append((relative, frame))
        if sum(counts.values()) != len(manifest["attempts"]):
            raise ValueError("COLLECTION_FILE_COUNT_MISMATCH")
        collections.append({"sourceDirectory": source.relative_to(ROOT).as_posix(),
            "status": manifest["status"], "successfulRequests": len(manifest["attempts"]),
            "requestedStartAt": manifest["requestedStartAt"], "requestedEndAt": manifest["requestedEndAt"],
            "finishedAt": manifest["finishedAt"], **dict(counts)})
    hashes[OBSERVATIONS.relative_to(ROOT).as_posix()] = hashlib.sha256(OBSERVATIONS.read_text(encoding="utf-8").encode()).hexdigest()
    frames.sort(key=lambda f: at(f[1]["fetchedAt"]))
    events, seen = [], set()
    for event in packet["events"]:
        if not re.fullmatch(r"\d{4}", event["plateSuffix"]):
            raise ValueError("INVALID_REPORTED_SUFFIX")
        event_at = at(f"{packet['dateKst']}T{event['arrivalMinuteKst']}+09:00")
        if not start <= event_at <= end:
            raise ValueError("EVENT_OUTSIDE_REPORTED_WINDOW")
        key = (event["arrivalMinuteKst"], event["routeNo"], event["plateSuffix"])
        if key in seen:
            raise ValueError("DUPLICATE_OBSERVATION")
        seen.add(key)
        events.append(correlate(event, frames, event_at))
    return {"issue": "MIN-56", "evidenceOrigin": packet["evidenceOrigin"],
        "observationWindowReported": {"startAt": packet["observationStartAtReported"],
            "endAt": packet["observationEndAtReported"], "durationMinutes": (end-start).total_seconds()/60,
            "timePrecision": "MINUTE", "clockCalibrationVerified": False},
        "stationaryObservationSessions": 1, "reportedBusEvents": len(events),
        "originalPhotosInspectedCount": packet.get("originalPhotosInspectedCount", 0),
        "stopOrPassUserReport": packet.get("stopOrPassUserReport", "NOT_PROVIDED"),
        "correspondenceCounts": dict(Counter(e["sourceCorrespondence"] for e in events)),
        "collections": collections, "reviewArrivalSnapshots": len(frames),
        "reviewReceiptSelection": {"from": lower.isoformat(), "through": upper.isoformat(), "paddingMinutes": 5,
            "note": "Offline selection only; not a validated freshness or match tolerance"},
        "events": events, "sourceHashesUtf8Lf": hashes,
        "verifiedWrongVehicleAssignments": None, "matchingAccuracyRate": None,
        "additionalRides": 0, "additionalGpsSamples": 0, "publicEligible": False,
        "limitations": ["User-reported minute arrival timestamps and partial plates; visual evidence applies only to events carrying photoEvidence",
            "Photo EXIF capture time is separate from arrival time; camera clock and stopped/passing state unverified",
            "Source route/suffix corroboration does not prove city-wide full-plate identity or a CONFIRMED ride",
            "Missing arrival candidate may reflect sampling, source omission, different service or reporting error; cause unknown",
            "Unknown route is not filled from source even if its suffix has one candidate",
            "Repeated source frames are not independent field events; this stationary session is not an app Ride",
            "No simultaneous side-by-side GPS trial, independent large-error measurement, app integration or NFC read added",
            "Source observedAt/accuracy and ETA units unverified; no actual arrival latency calculated"]}


if __name__ == "__main__":
    result = build()
    target = ROOT / "docs/data/MIN-56-stationary-results.json"
    target.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"reportedBusEvents": result["reportedBusEvents"], "counts": result["correspondenceCounts"],
                      "collections": result["collections"], "reviewArrivalSnapshots": result["reviewArrivalSnapshots"]}, ensure_ascii=False))
