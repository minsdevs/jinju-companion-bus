"""MIN-43 offline temporal audit. Response changes never establish source freshness."""
import argparse
from collections import Counter
from datetime import datetime, timedelta, timezone
import hashlib
import json
import math
from pathlib import Path

from arrival_match_poc import normalize_jinju, normalize_tago, tago_items
from quota_budget import report as quota_report

SEOUL_ASSUMPTION = timezone(timedelta(hours=9))


def stamp(value):
    result = datetime.fromisoformat(value)
    if result.tzinfo is None:
        raise ValueError("Client time must have an explicit timezone")
    return result


def distribution(values):
    ordered = sorted(values)
    return {"n": len(ordered), "min": ordered[0] if ordered else None,
            "median": (ordered[(len(ordered)-1)//2] + ordered[len(ordered)//2]) / 2 if ordered else None,
            "p95NearestRank": ordered[math.ceil(len(ordered)*.95)-1] if ordered else None,
            "max": ordered[-1] if ordered else None}


def fingerprint(rows, operational=False):
    if operational:
        rows = [{k: v for k, v in row.items() if k != "altrDtm"} for row in rows]
    # Ignore list ordering, preserve duplicate rows and all other source fields.
    return sorted(json.dumps(r, sort_keys=True, ensure_ascii=False) for r in rows)


def raw_age(value, fetched):
    """Diagnostic assumption only: neither timezone nor observation semantics verified."""
    try:
        if not isinstance(value, str) or len(value) != 14 or not value.isdigit():
            return None
        return (stamp(fetched) - datetime.strptime(value, "%Y%m%d%H%M%S").replace(tzinfo=SEOUL_ASSUMPTION)).total_seconds()
    except ValueError:
        return None


def selected_rows(envelope, job):
    provider, kind = job.split("-")
    normalizer = normalize_jinju if provider == "jinju" else normalize_tago
    normalized = normalizer(envelope, kind)  # Validates API code and row shapes.
    if provider == "jinju":
        payload = envelope["response"]
        raw = payload["busLoc"]["bus"] if kind == "location" else payload["bstaArrival"]
        return [row for row, n in zip(raw, normalized) if tuple(n["routeKey"][1:]) == ("120", "0")]
    raw = tago_items(envelope)
    return raw if kind == "location" else [r for r in raw if r.get("routeid") == "JJB381012010"]


def summarize(directory):
    directory = Path(directory)
    manifest = json.loads((directory / "manifest.json").read_text(encoding="utf-8"))
    groups = {}
    hashes = {"manifest.json": hashlib.sha256((directory / "manifest.json").read_text(encoding="utf-8").encode()).hexdigest()}
    for job in sorted({a["job"] for a in manifest["attempts"]}):
        attempts = [a for a in manifest["attempts"] if a["job"] == job]
        valid = []
        failures = []
        for attempt in attempts:
            name = attempt["fixture"]
            if not name:
                failures.append({"round": attempt["round"], "reason": attempt["result"]})
                continue
            # Reject paths that escape the explicitly selected session directory.
            path = directory / name
            if path.resolve().parent != directory.resolve():
                raise ValueError("Fixture path outside session")
            text = path.read_text(encoding="utf-8")
            hashes[name] = hashlib.sha256(text.encode("utf-8")).hexdigest()
            envelope = None
            try:
                envelope = json.loads(text)
                rows = selected_rows(envelope, job)
                duration = (stamp(envelope["fetchedAt"]) - stamp(envelope["requestStartedAt"])).total_seconds()
                if duration < 0:
                    raise ValueError("Negative client duration")
                valid.append((attempt, envelope, rows, duration))
            except (ValueError, KeyError, TypeError, AttributeError):
                payload = envelope.get("response", {}) if isinstance(envelope, dict) else {}
                code = payload.get("resultCode") if isinstance(payload, dict) else None
                if code is None and isinstance(payload, dict) and isinstance(payload.get("response"), dict):
                    header = payload["response"].get("header")
                    code = header.get("resultCode") if isinstance(header, dict) else None
                failures.append({"round": attempt["round"], "reason": "INVALID_OR_UNSUCCESSFUL_RESPONSE",
                                 "apiResultCode": str(code) if code is not None else None, "fixture": name})
        samples = []
        fields = Counter()
        missing = Counter()
        ages = []
        vehicles = {}
        previous = None
        for attempt, envelope, rows, duration in valid:
            fetched = envelope["fetchedAt"]
            provider, kind = job.split("-")
            expected = (("vhno", "drctNm", "pasgBstaSrvcId", "lgtd", "lttd", "altrDtm") if kind == "location"
                        else ("routeNo", "suptNo", "vhno", "drctNm", "resdlTime", "resdlBstaCnt")) if provider == "jinju" else (
                        ("vehicleno", "nodeid", "nodeord") if kind == "location" else ("routeid", "nodeid", "arrtime", "arrprevstationcnt"))
            sample_ages = []
            ids = [str(r.get("vhno" if provider == "jinju" else "vehicleno")) for r in rows]
            duplicates = sorted(k for k, n in Counter(ids).items() if n > 1)
            for row in rows:
                for field in expected:
                    fields[field] += 1
                    missing[field] += row.get(field) is None or row.get(field) == ""
                age = raw_age(row.get("altrDtm"), fetched)
                if age is not None:
                    ages.append(age)
                    sample_ages.append(age)
                if kind != "location":
                    continue
                vehicle = row.get("vhno" if provider == "jinju" else "vehicleno")
                if vehicle is None or str(vehicle) in duplicates:
                    continue  # Never silently choose a duplicate vehicle row.
                key = str(vehicle)
                state = vehicles.setdefault(key, {"vehicleNo": key, "samplesSeen": 0, "operationalTransitions": 0,
                    "rawTimeTransitions": 0, "longestUnchangedClientSpanSeconds": 0, "firstFetchedAt": fetched})
                current = fingerprint([row], operational=True)
                if state["samplesSeen"] and state["lastRound"] == attempt["round"] - 1:
                    state["operationalTransitions"] += current != state["lastOperational"]
                    state["rawTimeTransitions"] += row.get("altrDtm") != state["lastRawTime"]
                    if current != state["lastOperational"]:
                        state["unchangedSince"] = fetched
                else:
                    state["unchangedSince"] = fetched
                state["longestUnchangedClientSpanSeconds"] = max(state["longestUnchangedClientSpanSeconds"],
                    (stamp(fetched) - stamp(state["unchangedSince"])).total_seconds())
                state.update(samplesSeen=state["samplesSeen"] + 1, lastOperational=current, lastRawTime=row.get("altrDtm"),
                             lastRound=attempt["round"], lastFetchedAt=fetched)
            samples.append({"round": attempt["round"], "fixture": attempt["fixture"],
                "requestStartedAt": envelope["requestStartedAt"], "fetchedAt": fetched, "requestDurationSeconds": duration,
                "targetRows": len(rows), "duplicateVehicleKeys": duplicates if kind == "location" else None,
                "responseTimestampRaw": envelope.get("response", {}).get("timestamp"),
                "targetRowsChangedFromPreviousSuccessful": fingerprint(rows) != fingerprint(previous[2]) if previous else None,
                "operationalRowsChangedFromPreviousSuccessful": fingerprint(rows, True) != fingerprint(previous[2], True) if previous else None,
                "clientGapFromPreviousSeconds": (stamp(fetched) - stamp(previous[1]["fetchedAt"])).total_seconds() if previous else None,
                "rawChangeTimeAgeAssumingSeoulSeconds": distribution(sample_ages)})
            previous = (attempt, envelope, rows, duration)
        clean_vehicles = [{k: v for k, v in s.items() if k not in {"lastOperational", "lastRawTime", "lastRound", "unchangedSince"}}
                          for s in vehicles.values()]
        groups[job] = {"attempts": len(attempts), "validResponses": len(valid), "failedOrInvalidResponses": failures,
            "allAttemptProcessDurationSeconds": distribution([a["processElapsedSeconds"] for a in attempts if "processElapsedSeconds" in a]),
            "responseFailureFraction": len(failures) / len(attempts) if attempts else None,
            "targetArrivalAbsentValidResponses": sum(not s[2] for s in valid) if job.endswith("arrival") else None,
            "emptyTargetValidResponses": sum(not s[2] for s in valid),
            "requestDurationSeconds": distribution([s[3] for s in valid]),
            "clientSampleGapSeconds": distribution([s["clientGapFromPreviousSeconds"] for s in samples if s["clientGapFromPreviousSeconds"] is not None]),
            "changedTargetComparisons": sum(s["targetRowsChangedFromPreviousSuccessful"] is True for s in samples),
            "operationalChangedComparisons": sum(s["operationalRowsChangedFromPreviousSuccessful"] is True for s in samples),
            "comparisonCount": max(0, len(valid) - 1),
            "targetRowsTotalAcrossSnapshots": sum(len(s[2]) for s in valid),
            "fieldMissingCounts": {k: {"missing": missing[k], "rowDenominator": v} for k, v in fields.items()},
            "rawChangeTimeAgeAssumingSeoulSeconds": distribution(ages),
            "vehicles": clean_vehicles, "samples": samples,
            "observedAt": None, "sourceUpdateIntervalSeconds": None, "freshnessState": "UNKNOWN"}
    return {"issue": "MIN-43", "sourceMode": "LIVE", "session": directory.name,
            "startedAt": manifest["startedAt"], "finishedAt": manifest["finishedAt"],
            "attemptCount": len(manifest["attempts"]), "plannedMaximumRequests": manifest["maximumExternalRequests"],
            "completedRounds": manifest["completedRounds"], "inputHashEncoding": "SHA-256 of UTF-8 text with LF newlines",
            "inputSha256": hashes, "groups": groups,
            "limitations": ["One evening session on selected route/stop; no availability or city-wide accuracy estimate",
                            "Request duration includes client parsing; source observation-to-display latency unmeasured",
                            "altrDtm age assumes Asia/Seoul and datetime format only; observation meaning and clock accuracy unverified",
                            "Unchanged data may indicate a stopped bus, caching or stale source; no classification without independent evidence",
                            "Absent target arrivals are response outcomes, not proven lost vehicles",
                            "Sample gaps bound observed response changes; source update cadence and TTL remain unverified",
                            "No independent ride truth; public vehicle score joins remain blocked"]}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--session", type=Path, action="append", required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--quota-output", type=Path, required=True)
    args = parser.parse_args()
    sessions = [summarize(path) for path in args.session]
    combined = {"issue": "MIN-43", "sessions": sessions,
                "attemptCount": sum(s["attemptCount"] for s in sessions),
                "note": "Independent collection sessions; never bridge their gaps to infer cadence"}
    for path, result in ((args.output, combined), (args.quota_output, quota_report())):
        path.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
