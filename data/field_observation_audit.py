"""MIN-56 receipt-time comparison of ephemeral, user-transcribed GPS samples.

Read GPS JSON from stdin only. Output derived distances, times and quality flags;
never output/persist user latitude/longitude. No identity promotion or API calls.
"""
from datetime import datetime
from collections import Counter
import argparse
import hashlib
import json
import math
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parent.parent


def timestamp(value):
    result = datetime.fromisoformat(value)
    if result.tzinfo is None:
        raise ValueError("TIMEZONE_REQUIRED")
    return result


def numeric(value, low, high):
    if type(value) not in (int, float) or not math.isfinite(value) or not low <= value <= high:
        raise ValueError("INVALID_NUMBER")
    return value


def distance(a, b):
    lat1, lng1 = numeric(a[0], -90, 90), numeric(a[1], -180, 180)
    lat2, lng2 = numeric(b[0], -90, 90), numeric(b[1], -180, 180)
    x, y = math.radians(lat2-lat1), math.radians(lng2-lng1)
    h = math.sin(x/2)**2 + math.cos(math.radians(lat1))*math.cos(math.radians(lat2))*math.sin(y/2)**2
    return 2*6_371_008.8*math.asin(math.sqrt(min(1, max(0, h))))


def bracket(frames, at):
    before = [f for f in frames if timestamp(f[1]["fetchedAt"]) <= at]
    after = [f for f in frames if timestamp(f[1]["fetchedAt"]) >= at]
    return [("before", before[-1])] if before and not after else \
           [("after", after[0])] if after and not before else \
           [("before", before[-1]), ("after", after[0])] if before and after else []


def audit(packet, source_dir, stop_path, *, static_direction="1", arrival_stop_id=47009,
          receipt_cutoff=None, corrected_transcription=False):
    if (static_direction, arrival_stop_id) not in (("1", 47009), ("2", 17011)):
        raise ValueError("DIRECTION_OR_ORIGIN_OUTSIDE_REVIEWED_SCOPE")
    cutoff = timestamp(receipt_cutoff) if receipt_cutoff else None
    if packet["routeNo"] != "130":
        raise ValueError("OUTSIDE_REVIEWED_ROUTE")
    suffix = re.search(r"(\d{4})$", packet["plate"].replace(" ", ""))
    if suffix is None:
        raise ValueError("PLATE_SUFFIX_MISSING")
    suffix = suffix.group(1)
    board, alight = timestamp(packet["boardAt"]), timestamp(packet["alightAt"])
    if alight <= board:
        raise ValueError("INVALID_RIDE_TIME")
    route = json.loads(stop_path.read_text(encoding="utf-8"))["response"]["routeBsta"]
    if str(route["routeNo"]) != "130" or str(route["suptNo"]) != "0" or not 1 <= len(packet["samples"]) <= 16:
        raise ValueError("STATIC_SCOPE_OR_SAMPLE_COUNT_INVALID")
    direction_stops = [s for s in route["bsta"] if str(s["drct"]) == static_direction]
    name_counts = Counter(s["bstaNm"] for s in direction_stops)
    stops = {s["bstaNm"]: s for s in direction_stops}
    paths = sorted(source_dir.glob("*-location-130-0.json"))
    frames = [(p, json.loads(p.read_text(encoding="utf-8"))) for p in paths]
    if cutoff:
        frames = [f for f in frames if timestamp(f[1]["fetchedAt"]) <= cutoff]
        paths = [p for p, f in frames]
    frames.sort(key=lambda f: timestamp(f[1]["fetchedAt"]))
    rows = []
    for p, f in frames:
        if (f.get("sourceMode") != "LIVE" or f.get("provider") != "JINJU"
                or f.get("parameters") != {"routeNo": "130", "suptNo": "0"}
                or str(f["response"].get("resultCode")) != "200"):
            raise ValueError("SOURCE_SCOPE_OR_SCHEMA_MISMATCH")
        rows.extend(f["response"]["busLoc"]["bus"])
    results, seen, duplicates, previous = [], set(), 0, None
    for sample in packet["samples"]:
        if name_counts[sample["stopName"]] != 1:
            raise ValueError("MISSING_OR_AMBIGUOUS_STATIC_STOP_NAME")
        stop = stops[sample["stopName"]]
        at = timestamp(sample["capturedAt"])
        gps_at = timestamp(sample["gpsTimeReportedAt"])
        point = (sample["lat"], sample["lng"])
        accuracy = numeric(sample["hAccuracyM"], 0, float("inf"))
        vertical = numeric(sample["vAccuracyM"], 0, float("inf"))
        key = (at, point, accuracy, vertical, stop["bstaSrvcId"], sample["state"])
        if key in seen:
            duplicates += 1
            continue
        seen.add(key)
        state = sample["state"]
        if state not in ("BEFORE_BOARD", "PASSING", "STOPPED", "AFTER_ALIGHT"):
            raise ValueError("INVALID_OBSERVATION_STATE")
        flags = []
        if gps_at != at:
            flags.append("REPORTED_GPS_TIME_DIFFERS_FROM_CAPTURE")
        if state in ("PASSING", "STOPPED") and not board <= at <= alight:
            flags.append("ONBOARD_SAMPLE_OUTSIDE_REPORTED_RIDE")
        if state == "BEFORE_BOARD" and at > board:
            flags.append("BEFORE_BOARD_SAMPLE_AFTER_BOARDING")
        if state == "AFTER_ALIGHT" and at < alight:
            flags.append("AFTER_ALIGHT_SAMPLE_BEFORE_ALIGHTING")
        if previous and at <= previous[0]:
            flags.append("NON_INCREASING_SAMPLE_TIME")
        if previous and stop["sqno"] <= previous[2]:
            flags.append("NON_INCREASING_STATIC_SEQUENCE")
        out = {"stopName": stop["bstaNm"], "sourceStopId": str(stop["bstaSrvcId"]),
               "staticDirection": static_direction, "staticSequence": stop["sqno"], "reportedState": state,
               "captureTimeReported": at.isoformat(), "gpsTimeUserReported": gps_at.isoformat(),
               "hAccuracyM": accuracy, "vAccuracyM": vertical,
               "distanceToPublicStopPointM": round(distance(point, (stop["lttd"], stop["lgtd"])), 3),
               "phase": "ONBOARD" if board <= at <= alight else "BEFORE_OR_AFTER_RIDE",
               "qualityFlags": flags, "receiptBrackets": [],
               "verificationResult": "UNCERTAIN", "publicEligible": False}
        out["screenReviewed"] = sample.get("screenReviewed") is True
        if previous:
            seconds = (at-previous[0]).total_seconds()
            out["secondsSincePreviousCapture"] = seconds
            out["endpointDistanceSincePreviousM"] = round(distance(point, previous[1]), 3)
        for side, (p, frame) in bracket(frames, at):
            candidates = [r for r in frame["response"]["busLoc"]["bus"] if str(r.get("vhno")) == suffix]
            b = {"side": side, "fixture": p.relative_to(ROOT).as_posix(), "fetchedAt": frame["fetchedAt"],
                 "receiptOffsetSeconds": round((timestamp(frame["fetchedAt"])-at).total_seconds(), 3),
                 "targetIdRowCount": len(candidates), "state": "EXACT_ID_CANDIDATE" if len(candidates) == 1 else "HOLD"}
            if len(candidates) == 1:
                row = candidates[0]
                b.update(distanceToReportedDeviceFixM=round(distance(point, (row["lttd"], row["lgtd"])), 3),
                         sourcePassedStopId=str(row.get("pasgBstaSrvcId")), sourceDirectionName=row.get("drctNm"),
                         sourceAltrDtmRaw=row.get("altrDtm"))
                # Compare source candidates without selecting a different identity.
                label = row.get("drctNm")
                others = [r for r in frame["response"]["busLoc"]["bus"]
                          if label and r.get("drctNm") == label and str(r.get("vhno")) != suffix]
                other_distances = [(str(r.get("vhno")), distance(point, (r["lttd"], r["lgtd"]))) for r in others]
                b["sameSourceDirectionLabelCandidateCount"] = len(others) + 1
                b["closerOtherSourceCandidates"] = sum(d < distance(point, (row["lttd"], row["lgtd"])) for _, d in other_distances)
                if other_distances:
                    other_id, other_distance = min(other_distances, key=lambda v: v[1])
                    b.update(closestOtherSourceSuffix=other_id, closestOtherSourceDistanceM=round(other_distance, 3))
            out["receiptBrackets"].append(b)
        if len(out["receiptBrackets"]) != 2:
            flags.append("RECEIPT_WINDOW_NOT_BRACKETED")
        if out["receiptBrackets"]:
            nearest = min(out["receiptBrackets"], key=lambda b: abs(b["receiptOffsetSeconds"]))
            out["nearestReceiptSide"] = nearest["side"]
            out["nearestReceiptOffsetSeconds"] = nearest["receiptOffsetSeconds"]
            out["nearestReceiptBusDistanceM"] = nearest.get("distanceToReportedDeviceFixM")
        results.append(out)
        previous = (at, point, stop["sqno"])
    arrivals = [(p, json.loads(p.read_text(encoding="utf-8")))
                for p in sorted(source_dir.glob(f"*-arrival-{arrival_stop_id}.json"))]
    if cutoff:
        arrivals = [f for f in arrivals if timestamp(f[1]["fetchedAt"]) <= cutoff]
    arrivals.sort(key=lambda f: timestamp(f[1]["fetchedAt"]))
    arrival_rows = []
    for p, frame in arrivals:
        if (frame.get("sourceMode") != "LIVE" or frame.get("provider") != "JINJU"
                or frame.get("parameters") != {"bstaSrvcId": str(arrival_stop_id)}
                or str(frame["response"].get("resultCode")) != "200"):
            raise ValueError("ARRIVAL_SCOPE_MISMATCH")
        arrival_rows.extend(frame["response"]["bstaArrival"])

    def is_target_arrival(row):
        return (str(row.get("routeNo")), str(row.get("suptNo")), str(row.get("vhno"))) == ("130", "0", suffix)

    boarding_arrivals = []
    for side, (p, frame) in bracket(arrivals, board):
        candidates = [r for r in frame["response"]["bstaArrival"] if is_target_arrival(r)]
        boarding_arrivals.append({"side": side, "fixture": p.relative_to(ROOT).as_posix(),
            "fetchedAt": frame["fetchedAt"], "exactRouteAndVehicleRows": len(candidates),
            "resdlTimeRaw": [r.get("resdlTime") for r in candidates], "resdlTimeUnit": "UNVERIFIED"})
    origin = "USER_TRANSCRIBED_CORRECTED" if corrected_transcription else "USER_TRANSCRIBED"
    return {"issue": "MIN-56", "evidenceOrigin": f"{origin}_{board.date().isoformat()}",
            "sourceStaticDirection": static_direction, "sourceOriginStopId": str(arrival_stop_id),
            "sourceReceiptCutoff": cutoff.isoformat() if cutoff else None,
            "routeNo": "130", "sourceSuptNo": "0", "reportedPlate": packet["plate"], "sourceVehicleSuffixCandidate": suffix,
            "deviceReported": {k: packet["device"][k] for k in ("model", "androidVersion")},
            "boardAtReported": board.isoformat(), "alightAtReported": alight.isoformat(),
            "reportedRideDurationSeconds": (alight-board).total_seconds(),
            "inputSamples": len(packet["samples"]), "distinctSamples": len(results), "duplicateSamplesExcluded": duplicates,
            "samples": results, "locationSnapshots": len(frames), "locationRows": len(rows),
            "arrivalSnapshots": len(arrivals), "arrivalRows": len(arrival_rows),
            "targetArrivalRows": sum(is_target_arrival(r) for r in arrival_rows),
            "targetArrivalSnapshots": sum(any(is_target_arrival(r) for r in f["response"]["bstaArrival"]) for p, f in arrivals),
            "boardingArrivalBrackets": boarding_arrivals,
            "targetIdSnapshots": sum(sum(str(r.get("vhno")) == suffix for r in f["response"]["busLoc"]["bus"]) == 1 for p, f in frames),
            "sourceFieldNames": sorted({k for r in rows for k in r}),
            "sourceHashesUtf8Lf": {p.name: hashlib.sha256(p.read_text(encoding="utf-8").encode()).hexdigest()
                                    for p in paths + [p for p, f in arrivals] + [stop_path]},
            "operatingThresholds": "UNVERIFIED", "g1Decision": "FAIL_FOR_LIVE", "decision": "HOLD_FOR_LIVE_CONFIRMATION",
            "rawDeviceCoordinatesRetained": False,
            "limitations": ["Original phone screenshots were not inspected; times/OS/device/plate/states are user-transcribed reports",
                            "Reported app Time treated as Asia/Seoul per user statement, no OS/GNSS clock calibration performed",
                            "Bus source altrDtm semantics/timezone/accuracy remain unverified; fetchedAt is receipt time only",
                            "Distances to public stop coordinates are proximity diagnostics, not independently measured GPS error",
                            "Receipt-bracket device/bus distances are asynchronous diagnostics, not a guaranteed bound or identity proof",
                            "Last four plate digits match a source candidate, not proven city-wide unique mapping",
                            "Before-board and after-alight locations are not onboard co-movement samples",
                            "One reported ride does not establish 30 matching cases/6 Ride scenarios or all physical failure conditions"]}


def share_summary(result):
    """Keep individual capture/ride timestamps and stop-by-stop GPS records private."""
    samples = result["samples"]
    onboard = [s for s in samples if s["phase"] == "ONBOARD"]

    def extent(values):
        return {"minimum": min(values), "maximum": max(values)} if values else None

    public_keys = ("issue", "evidenceOrigin", "routeNo", "sourceSuptNo", "sourceVehicleSuffixCandidate",
                   "sourceStaticDirection", "sourceOriginStopId", "sourceReceiptCutoff",
                   "reportedRideDurationSeconds", "inputSamples", "distinctSamples", "duplicateSamplesExcluded",
                   "locationSnapshots", "locationRows", "arrivalSnapshots", "arrivalRows", "targetArrivalRows",
                   "targetArrivalSnapshots", "targetIdSnapshots",
                   "sourceFieldNames", "sourceHashesUtf8Lf", "operatingThresholds", "g1Decision", "decision", "limitations")
    public = {k: result[k] for k in public_keys}
    public.update(reportedDevice=result["deviceReported"], observationSessions=1,
        boardingArrivalTargetRows={b["side"]: b["exactRouteAndVehicleRows"] for b in result["boardingArrivalBrackets"]},
        sampleStateCounts=dict(Counter(s["reportedState"] for s in samples)),
        sampleQualityFlagCounts=dict(Counter(flag for s in samples for flag in s["qualityFlags"])),
        hAccuracyM=extent([s["hAccuracyM"] for s in samples]),
        vAccuracyM=extent([s["vAccuracyM"] for s in samples]),
        publicStopPointDistanceM=extent([s["distanceToPublicStopPointM"] for s in samples]),
        onboardSamples=len(onboard),
        onboardNearestReceiptDistanceM=extent([s["nearestReceiptBusDistanceM"] for s in onboard
                                               if s.get("nearestReceiptBusDistanceM") is not None]),
        onboardAbsoluteReceiptOffsetSeconds=extent([abs(s["nearestReceiptOffsetSeconds"]) for s in onboard
                                                    if s.get("nearestReceiptOffsetSeconds") is not None]),
        allSamplesReceiptBracketed=all(len(s["receiptBrackets"])==2 for s in samples),
        allBracketedTargetIdsUnique=bool(samples) and all(len(s["receiptBrackets"]) == 2
            and all(b["targetIdRowCount"] == 1 for b in s["receiptBrackets"]) for s in samples),
        userCoordinatesPersisted=False, individualGpsTimelinePersisted=False, publicEligible=False)
    reviewed = [s for s in samples if s.get("screenReviewed")]
    if reviewed:
        comparisons = [b for s in reviewed for b in s["receiptBrackets"] if "closestOtherSourceDistanceM" in b]
        public["reviewedScreenCandidateComparison"] = {
            "reviewedSamples": len(reviewed), "receiptComparisons": len(comparisons),
            "comparisonsWithCloserOtherCandidate": sum(b["closerOtherSourceCandidates"] > 0 for b in comparisons),
            "closestOtherSourceSuffixCounts": dict(Counter(b["closestOtherSourceSuffix"] for b in comparisons)),
            "targetDistanceM": extent([b["distanceToReportedDeviceFixM"] for b in comparisons]),
            "closestOtherDistanceM": extent([b["closestOtherSourceDistanceM"] for b in comparisons]),
            "sourceDirectionLabelCandidateCount": extent([b["sameSourceDirectionLabelCandidateCount"] for b in comparisons]),
            "note": "Two receipt comparisons per screen are correlated, asynchronous diagnostics; no physical side-by-side, true GPS error or automatic identity proof"}
    return public


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-dir", type=Path, required=True)
    parser.add_argument("--stops", type=Path, required=True)
    parser.add_argument("--static-direction", choices=("1", "2"), default="1")
    parser.add_argument("--arrival-stop-id", type=int, choices=(47009, 17011), default=47009)
    parser.add_argument("--through-receipt-at")
    parser.add_argument("--corrected-transcription", action="store_true")
    args = parser.parse_args()
    try:
        raw = sys.stdin.read(100_001)
        if len(raw) > 100_000:
            raise ValueError("INPUT_TOO_LARGE")
        result = audit(json.loads(raw), args.source_dir.resolve(), args.stops.resolve(),
            static_direction=args.static_direction, arrival_stop_id=args.arrival_stop_id,
            receipt_cutoff=args.through_receipt_at, corrected_transcription=args.corrected_transcription)
        print(json.dumps(share_summary(result), ensure_ascii=False, indent=2, allow_nan=False))
    except (ValueError, KeyError, TypeError, AttributeError, OverflowError, OSError):
        print(json.dumps({"decision": "REJECT_INPUT", "rawDeviceCoordinatesRetained": False}))
        sys.exit(1)
