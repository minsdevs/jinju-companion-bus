"""MIN-60 independent expected fractions, display gate and exclusion boundaries."""
from copy import deepcopy
from fractions import Fraction
import json
from pathlib import Path
import subprocess
import sys
import unittest

from rating_policy_cases import BACKEND_CASES, NOW, build, cases, record
from rating_policy_poc import aggregate, weighted_mean

ROOT = Path(__file__).resolve().parent.parent


def summarize(rows, **kwargs):
    return aggregate(rows, NOW, "SYNTHETIC-ROUTE", "SYNTHETIC-VEHICLE", **kwargs)


class RatingPolicyTests(unittest.TestCase):
    def test_all_boundary_expected_values_and_conservation(self):
        for case in cases():
            original = deepcopy(case["ratings"])
            actual = summarize(case["ratings"])
            with self.subTest(case=case["id"]):
                for field in ("publicCount", "displayState", "score"):
                    self.assertEqual(actual["summary"][field], case["expected"][field])
                self.assertEqual(actual["excludedCounts"], case["expected"]["excludedCounts"])
                self.assertEqual(actual["inputRows"], actual["summary"]["publicCount"] + sum(actual["excludedCounts"].values()))
                self.assertEqual(original, case["ratings"])
                self.assertFalse(actual["productionWritePerformed"])

    def test_backend_six_hand_calculations_and_small_sample_gate(self):
        f = json.loads(BACKEND_CASES.read_text(encoding="utf-8"))
        self.assertEqual(f["policyVersion"], "weighted-halflife7-min5-30d-v1")
        self.assertEqual(f["halfLifeDays"], 7)
        for case in f["cases"]:
            pairs = [(r["score"], r["ageDays"]) for r in case["ratings"]]
            raw, rounded = weighted_mean(pairs)
            with self.subTest(case=case["name"]):
                self.assertEqual(rounded, case["expectedScore"])
                self.assertAlmostEqual(raw, case["unroundedScore"], places=5)
        small = summarize([record(i, score=s) for i, s in enumerate([4, 4, 4, 5])])
        self.assertEqual(small["diagnosticsOnly"]["roundedCalculation"], "4.3")
        self.assertIsNone(small["summary"]["score"])

    def test_exact_manual_fractions_for_seven_fourteen_and_simple(self):
        for scores, expected7, expected14, simple in (
                ([5, 5, 1, 1, 1], Fraction(169, 41), Fraction(45, 13), Fraction(13, 5)),
                ([1, 1, 5, 5, 5], Fraction(77, 41), Fraction(33, 13), Fraction(17, 5))):
            pairs = list(zip(scores, [0, 0, 14, 14, 28]))
            self.assertAlmostEqual(weighted_mean(pairs, 7)[0], float(expected7), places=13)
            self.assertAlmostEqual(weighted_mean(pairs, 14)[0], float(expected14), places=13)
            rows = [record(i, score=s, age_days=a) for i, (s, a) in enumerate(pairs)]
            self.assertEqual(summarize(rows)["diagnosticsOnly"]["simpleMean"], float(simple))
            self.assertEqual(summarize(rows, half_life_days=14)["policyVersion"], "COMPARISON_ONLY_HALFLIFE_14")

    def test_timezone_equivalence_and_fractional_millisecond_age(self):
        rows = [record(i) for i in range(5)]
        rows[0]["createdAt"] = "2026-10-16T09:00:00+09:00"
        result = summarize(rows)
        self.assertEqual(result["summary"]["publicCount"], 5)
        rows[0]["createdAt"] = "2026-10-15T23:59:59.999500+00:00"
        self.assertEqual(summarize(rows)["diagnosticsOnly"]["unroundedWeightedMean"], 4)
        rows[0]["createdAt"] = "2026-10-16T09:00:00"
        self.assertEqual(summarize(rows)["summary"]["publicCount"], 4)
        self.assertEqual(summarize(rows)["excludedCounts"], {"INVALID_RECORD": 1})

    def test_excluded_scores_do_not_change_weight_denominator(self):
        rows = [record(i, score=s, age_days=a) for i, (s, a) in enumerate(zip([5, 5, 1, 1, 1], [0, 0, 14, 14, 28]))]
        baseline = summarize(rows)
        extras = [record(100 + i, score=1, **change) for i, change in enumerate((
            {"publicEligible": False}, {"sourceMode": "DEMO"}, {"verificationResult": "UNCERTAIN"},
            {"rideStatus": "CANCELLED"}, {"routeId": "OTHER"}, {"vehicleId": "OTHER"}))]
        actual = summarize(rows + extras)
        self.assertEqual(actual["summary"], baseline["summary"])
        self.assertEqual(actual["diagnosticsOnly"], baseline["diagnosticsOnly"])

    def test_invalid_records_policy_and_private_metadata(self):
        for changed in ({"score": True}, {"score": 6}, {"publicEligible": "false"}, {"sourceMode": "UNKNOWN"},
                        {"verificationResult": "YES"}, {"rideStatus": "FINISHED"}, {"rideId": " bad "}):
            with self.subTest(changed=changed):
                self.assertEqual(summarize([record(0, **changed)])["summary"]["publicCount"], 0)
        for value in (True, 0, -7, float("nan"), float("inf"), "7"):
            with self.subTest(policy=value), self.assertRaises(ValueError):
                summarize([], half_life_days=value)
        rows = [record(i, otherText="PRIVATE_SENTINEL", nested={"value": "PRIVATE_SENTINEL"}) for i in range(5)]
        self.assertNotIn("PRIVATE_SENTINEL", json.dumps(summarize(rows)))

    def test_duplicate_conflict_is_order_independent(self):
        rows = [record(i) for i in range(5)] + [record(0, score=1)]
        self.assertEqual(summarize(rows), summarize(list(reversed(rows))))
        self.assertIsNone(summarize(rows)["summary"]["score"])

    def test_generation_is_byte_stable(self):
        paths = [ROOT / "data/fixtures/min60-synthetic.json", ROOT / "docs/data/MIN-60-results.json"]
        snapshots = []
        for _ in range(2):
            subprocess.run([sys.executable, "-B", str(ROOT / "data/rating_policy_cases.py")], check=True, capture_output=True)
            snapshots.append([p.read_bytes() for p in paths])
        self.assertEqual(*snapshots)


if __name__ == "__main__":
    unittest.main()
