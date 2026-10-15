"""MIN-60: reuse Backend hand calculations and generate offline boundary fixtures."""
from copy import deepcopy
from datetime import timedelta
import hashlib
import json
from pathlib import Path

from rating_policy_poc import POLICY_VERSION, aggregate, instant, weighted_mean

ROOT = Path(__file__).resolve().parent.parent
BACKEND_CASES = ROOT / "backend/src/test/resources/rating/weighted-score-cases.json"
NOW = "2026-10-16T09:00:00+09:00"  # Frozen experiment clock, not actual test execution time.


def record(index, score=4, age_days=0, **changes):
    row = {"rideId": f"SYNTHETIC-RIDE-{index}", "routeId": "SYNTHETIC-ROUTE", "vehicleId": "SYNTHETIC-VEHICLE",
        "sourceMode": "LIVE", "rideStatus": "COMPLETED", "verificationResult": "CONFIRMED",
        "publicEligible": True, "score": score, "createdAt": (instant(NOW) - timedelta(days=age_days)).isoformat()}
    row.update(changes)
    return row


def cases():
    result = []
    def add(name, rows, count, state, score, excluded=None):
        result.append({"id": name, "evidenceOrigin": "SYNTHETIC_TEST_ONLY", "ratings": rows,
            "expected": {"publicCount": count, "displayState": state, "score": score, "excludedCounts": excluded or {}}})
    add("empty", [], 0, "NO_RATINGS", None)
    add("four-hidden", [record(i) for i in range(4)], 4, "INSUFFICIENT", None)
    add("five-published", [record(i) for i in range(5)], 5, "PUBLISHED", 4.0)
    add("half-up-not-bankers", [record(i, score=s) for i, s in enumerate([4, 4, 4, 5] * 2)], 8, "PUBLISHED", 4.3)
    add("exact-30-days-included", [record(i) for i in range(4)] + [record(4, age_days=30)], 5, "PUBLISHED", 4.0)
    older = record(4)
    older["createdAt"] = (instant(NOW) - timedelta(days=30, microseconds=1)).isoformat()
    add("outside-30-days-excluded", [record(i) for i in range(4)] + [older], 4, "INSUFFICIENT", None, {"OUTSIDE_30_DAYS": 1})
    add("future-excluded", [record(i) for i in range(4)] + [record(4, age_days=-0.5)], 4, "INSUFFICIENT", None, {"FUTURE_RATING": 1})
    excluded_changes = [("uncertain", {"verificationResult": "UNCERTAIN"}, "VEHICLE_NOT_CONFIRMED"),
        ("unmatched", {"verificationResult": "UNMATCHED"}, "VEHICLE_NOT_CONFIRMED"),
        ("cancelled", {"rideStatus": "CANCELLED"}, "RIDE_NOT_COMPLETED"),
        ("riding", {"rideStatus": "RIDING"}, "RIDE_NOT_COMPLETED"),
        ("demo", {"sourceMode": "DEMO"}, "DEMO_DATA"),
        ("private", {"publicEligible": False}, "PUBLIC_INELIGIBLE"),
        ("other-route", {"routeId": "OTHER"}, "OTHER_ROUTE"),
        ("other-vehicle", {"vehicleId": "OTHER"}, "OTHER_VEHICLE")]
    for name, changes, reason in excluded_changes:
        add(name + "-cannot-be-fifth", [record(i) for i in range(4)] + [record(4, score=1, **changes)], 4, "INSUFFICIENT", None, {reason: 1})
    rows = [record(i) for i in range(5)]
    add("identical-retry-counted-once", rows + [deepcopy(rows[0])], 5, "PUBLISHED", 4.0, {"DUPLICATE_RETRY": 1})
    add("conflicting-duplicate-not-first-wins", rows + [{**rows[0], "score": 1}], 4, "INSUFFICIENT", None, {"CONFLICTING_DUPLICATE_RIDE": 2})
    add("malformed-not-fifth", [record(i) for i in range(4)] + [record(4, score=True)], 4, "INSUFFICIENT", None, {"INVALID_RECORD": 1})
    add("recent-high-seven", [record(i, score=s, age_days=a) for i, (s, a) in enumerate(zip([5, 5, 1, 1, 1], [0, 0, 14, 14, 28]))], 5, "PUBLISHED", 4.1)
    add("recent-low-seven", [record(i, score=s, age_days=a) for i, (s, a) in enumerate(zip([1, 1, 5, 5, 5], [0, 0, 14, 14, 28]))], 5, "PUBLISHED", 1.9)
    return result


def build():
    backend = json.loads(BACKEND_CASES.read_text(encoding="utf-8"))
    backend_results = []
    for c in backend["cases"]:
        pairs = [(r["score"], r["ageDays"]) for r in c["ratings"]]
        raw7, rounded7 = weighted_mean(pairs, 7)
        raw14, rounded14 = weighted_mean(pairs, 14)
        backend_results.append({"name": c["name"], "sampleCount": len(pairs), "expectedSeven": c["expectedScore"],
            "seven": {"unrounded": raw7, "rounded": rounded7}, "fourteenComparison": {"unrounded": raw14, "rounded": rounded14},
            "simpleMean": sum(s for s, _ in pairs) / len(pairs), "publicScoreAllowedByCount": len(pairs) >= 5})
    suite = {"kind": "SYNTHETIC_TEST_ONLY_NOT_API_RESPONSE", "policyVersion": POLICY_VERSION,
        "now": NOW, "routeId": "SYNTHETIC-ROUTE", "vehicleId": "SYNTHETIC-VEHICLE", "cases": cases()}
    results = [{"id": c["id"], "expected": c["expected"],
        "actual": aggregate(c["ratings"], NOW, suite["routeId"], suite["vehicleId"])} for c in suite["cases"]]
    manual = {"recentHigh": {"simple": "13/5", "seven": "169/41", "fourteen": "45/13"},
        "recentLow": {"simple": "17/5", "seven": "77/41", "fourteen": "33/13"}}
    comparisons = []
    for case in suite["cases"]:
        if case["id"] in ("recent-high-seven", "recent-low-seven"):
            comparisons.append({"id": case["id"],
                "seven": aggregate(case["ratings"], NOW, suite["routeId"], suite["vehicleId"], 7),
                "fourteenComparison": aggregate(case["ratings"], NOW, suite["routeId"], suite["vehicleId"], 14)})
    sources = [BACKEND_CASES, ROOT / "backend/src/main/java/io/github/minsdevs/jinjubus/rating/RatingReadService.java",
        ROOT / "backend/src/main/java/io/github/minsdevs/jinjubus/rating/RatingReadRepository.java",
        ROOT / "backend/src/main/java/io/github/minsdevs/jinjubus/rating/RatingProperties.java", ROOT / "contracts/openapi.yaml"]
    report = {"issue": "MIN-60", "evidenceOrigin": "SYNTHETIC_TEST_ONLY", "policyVersion": POLICY_VERSION,
        "frozenClock": NOW, "actualPublicRatingsObserved": 0, "backendHandCalculations": backend_results,
        "boundaryCases": results, "manualFractions": manual, "policyComparisons": comparisons,
        "sourceFilesSha256Utf8Lf": {p.relative_to(ROOT).as_posix(): hashlib.sha256(p.read_text(encoding="utf-8").encode()).hexdigest() for p in sources},
        "decision": "RETAIN_EXISTING_POLICY_WITH_UNVERIFIED_STATISTICAL_VALIDITY",
        "notes": ["7-day half-life and minimum 5 are existing product policy, not proven statistical optima",
            "14-day and simple means are comparisons; no server configuration or policy version changed",
            "No field samples are converted to eligible ratings; current MIN-56 GPS samples remain ineligible",
            "Rounding calculations for fewer than 5 ratings do not authorize public score display",
            "Filtering/deduplication is an offline ledger experiment, not HTTP ownership or concurrent-write validation"]}
    return suite, report


def main():
    suite, report = build()
    for path, data in ((ROOT / "data/fixtures/min60-synthetic.json", suite), (ROOT / "docs/data/MIN-60-results.json", report)):
        path.write_text(json.dumps(data, ensure_ascii=False, indent=2, allow_nan=False) + "\n", encoding="utf-8")
    print(json.dumps({"backendHandCases": len(report["backendHandCalculations"]), "boundaryCases": len(report["boundaryCases"])}))


if __name__ == "__main__":
    main()
