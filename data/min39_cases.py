"""Reproduce MIN-39 source joins from fixed LIVE responses, without network/key."""
import argparse
from collections import Counter
from datetime import datetime
import hashlib
import json
from pathlib import Path

from arrival_match_poc import compare, load, normalize_jinju, normalize_tago

FIXTURES = Path(__file__).resolve().parent / "fixtures"
# A missing target arrival is a measured outcome, never manufactured as a match.
CASES = [
    ("tago-110-one-out", "TAGO", "JJB381011010", "recheck-110-out-arrival.json", "min37-location-110-out.json", None, "min37-stops-110-out.json"),
    ("tago-110-one-in", "TAGO", "JJB381011020", "recheck-110-in-arrival.json", "min37-location-110-in.json", None, "min37-stops-110-in.json"),
    ("tago-120-multiple-including-shared-order", "TAGO", "JJB381012010", "min37-arrival-120-cityhall.json", "min37-location-120-out.json", None, "min37-stops-120-out.json"),
    ("tago-120-short-bracket", "TAGO", "JJB381012010", "recheck-120-arrival.json", "recheck-120-location-before.json", "recheck-120-location-after.json", "min37-stops-120-out.json"),
    ("jinju-120-cityhall-out", "JINJU", ("120", "0"), "min39-jinju-arrival-35006.json", "min39-jinju-120-bracket-before.json", "min39-jinju-120-bracket-after.json", "min39-jinju-stops-120-0.json"),
    ("jinju-120-cityhall-in", "JINJU", ("120", "0"), "min39-jinju-arrival-35005.json", "min39-jinju-120-bracket-before.json", "min39-jinju-120-bracket-after.json", "min39-jinju-stops-120-0.json"),
    ("jinju-120-garage-in", "JINJU", ("120", "0"), "min39-jinju-arrival-2118.json", "min39-jinju-120-bracket-before.json", "min39-jinju-120-bracket-after.json", "min39-jinju-stops-120-0.json"),
    ("jinju-110-one-no-arrival", "JINJU", ("110", "0"), "min39-jinju-arrival-2118.json", "min39-jinju-110-bracket-before.json", "min39-jinju-110-bracket-after.json", "min39-jinju-stops-110-0.json"),
]


def report():
    cases = []
    files = {}
    for case_id, provider, route, arrival_file, before_file, after_file, stops_file in CASES:
        names = [arrival_file, before_file, stops_file] + ([after_file] if after_file else [])
        for name in names:
            # Git may convert LF/CRLF on checkout; retain a portable text hash.
            files[name] = hashlib.sha256((FIXTURES / name).read_text(encoding="utf-8").encode("utf-8")).hexdigest()
        arrival, before, stops = [load(FIXTURES / name) for name in (arrival_file, before_file, stops_file)]
        after = load(FIXTURES / after_file) if after_file else None
        normalize = normalize_tago if provider == "TAGO" else normalize_jinju
        all_arrivals = normalize(arrival, "arrival")
        selected = [a for a in all_arrivals if (a["routeKey"][-1] == route if provider == "TAGO" else tuple(a["routeKey"][1:]) == tuple(route))]
        locations = normalize(before, "location")
        static = normalize(stops, "stops")
        last_locations = normalize(after, "location") if after else None
        inputs = [arrival, before] + ([after] if after else [])
        start = min(datetime.fromisoformat(x["requestStartedAt"]) for x in inputs)
        end = max(datetime.fromisoformat(x["fetchedAt"]) for x in inputs)
        inside_bracket = (datetime.fromisoformat(before["fetchedAt"]) <= datetime.fromisoformat(arrival["requestStartedAt"])
                          and datetime.fromisoformat(arrival["fetchedAt"]) <= datetime.fromisoformat(after["requestStartedAt"])) if after else None
        results = []
        for a in selected:
            first = compare(a, locations, static)
            last = compare(a, last_locations, static) if after else None
            results.append({"arrival": a, "before": first, "after": last,
                            "sameUniqueIdInBothLocationSnapshots": bool(last and first["sourceJoinState"] == last["sourceJoinState"] == "EXACT_ID_CANDIDATE"
                                                               and first["candidates"][0]["vehicleKey"] == last["candidates"][0]["vehicleKey"])})
        cases.append({
            "caseId": case_id, "sourceMode": "LIVE", "provider": provider,
            "inputFiles": {"arrival": arrival_file, "before": before_file, "after": after_file, "stops": stops_file},
            "requestSpanSeconds": (end - start).total_seconds(), "sourceSimultaneityVerified": False,
            "arrivalInsideLocationBracket": inside_bracket,
            "locationRows": len(locations), "totalArrivalRows": len(all_arrivals), "targetArrivalRows": len(selected),
            "outcome": "TARGET_ARRIVAL_ABSENT" if not selected else "SOURCE_COMPARISON_ONLY",
            "normalizedLocationsBefore": locations, "normalizedLocationsAfter": last_locations,
            "results": results, "groundTruthState": "NOT_OBSERVED", "publicEligible": False,
        })
    results = [r for c in cases for r in c["results"]]
    return {"issue": "MIN-39", "worker": "현준 / data", "date": "2026-10-07 Asia/Seoul",
            "scope": "Fixed sample source joins only; no ride confirmation, field accuracy or city-wide rate",
            "inputHashEncoding": "SHA-256 of UTF-8 text with LF newlines; independent of Git checkout line endings",
            "inputSha256": files, "cases": cases,
            "summary": {"caseCount": len(cases), "targetArrivalRows": len(results),
                        "sourceJoinBeforeCounts": dict(Counter(r["before"]["sourceJoinState"] for r in results)),
                        "sameUniqueIdInBothLocationSnapshotsCount": sum(r["sameUniqueIdInBothLocationSnapshots"] for r in results),
                        "exactIdWithArrivalInsideBracketCount": sum(r["sameUniqueIdInBothLocationSnapshots"] and c["arrivalInsideLocationBracket"] is True for c in cases for r in c["results"]),
                        "targetArrivalAbsentCases": sum(c["targetArrivalRows"] == 0 for c in cases),
                        "independentGroundTruthCases": 0, "confirmedRides": 0,
                        "note": "Denominators include missing/uncertain cases; no accuracy percentage without independent truth"}}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    text = json.dumps(report(), ensure_ascii=False, indent=2) + "\n"
    if args.output:
        args.output.write_text(text, encoding="utf-8")
    else:
        print(text, end="")
