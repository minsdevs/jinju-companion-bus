"""MIN-52 boundary, replay and no-promotion safety checks."""
from copy import deepcopy
from datetime import datetime, timedelta
import json
from pathlib import Path
import subprocess
import sys
import unittest

from progress_cases import build, synthetic_base, synthetic_cases
from progress_poc import evaluate, jinju_snapshot
from static_normalization import load_default_seed, source_key

HERE = Path(__file__).resolve().parent


class ProgressTests(unittest.TestCase):
    def test_named_expected_cases_and_fixed_identity(self):
        for case in synthetic_cases():
            packet = case["input"]
            before = deepcopy(packet)
            actual = evaluate(**packet)
            with self.subTest(case=case["id"]):
                self.assertEqual(actual["status"], case["expected"]["status"])
                self.assertEqual(actual["remainingStopsDiagnostic"], case["expected"]["remainingStopsDiagnostic"])
                if case["expected"]["reason"]:
                    self.assertIn(case["expected"]["reason"], actual["reasons"])
                self.assertEqual(packet, before)
                self.assertEqual(actual["selectedVehicleNo"], packet["context"]["selectedVehicleNo"])
                self.assertEqual(actual["rideId"], packet["context"]["rideId"])
                self.assertNotEqual(actual["verificationState"], "CONFIRMED")
                self.assertFalse(actual["publicEligible"])
                delta = actual["remainingStopsDiagnostic"]
                self.assertTrue(delta is None or type(delta) is int and delta >= 0)
                if actual["status"] == "HOLD" and packet["previous"] is not None:
                    self.assertEqual(actual["nextCursor"], packet["previous"])

    def test_live_source_replays_hold_and_never_invent_time_or_direction(self):
        fixture, report = build()
        self.assertEqual(report["counts"]["savedSourceReplays"], 4)
        for case in report["sourceReplays"]:
            envelope = json.loads((HERE.parent / case["file"]).read_text(encoding="utf-8"))
            snapshot = jinju_snapshot(envelope)
            for row in snapshot["rows"]:
                self.assertIsNone(row["observedAt"])
                self.assertIsNone(row["directionCode"])
            self.assertEqual(case["actual"]["status"], "HOLD")
            self.assertEqual(case["actual"]["remainingStopsDiagnostic"], case["expectedStaticOrdinalDelta"])
            self.assertIn("OPERATING_POLICY_UNVERIFIED", case["actual"]["reasons"])
            self.assertFalse(case["actual"]["progressUsableForDemo"])
        self.assertTrue(all(v is None for v in report["operatingPolicy"]["values"].values()))
        for case in fixture["cases"]:
            packet = {"seed": fixture["sharedSeed"], **case["input"]}
            self.assertEqual(evaluate(**packet)["status"], case["expected"]["status"])

    def test_synthetic_thresholds_cannot_be_applied_to_live(self):
        packet = synthetic_base()
        seed = load_default_seed()
        raw = json.loads((HERE / "fixtures/min39-jinju-location-110-0.json").read_text(encoding="utf-8"))
        snapshot = jinju_snapshot(raw)
        context = {**packet["context"], "sourceMode": "LIVE", "routeSourceId": source_key("route", "110", "0"),
            "boardSequence": 1, "destinationSequence": 3, "selectedVehicleNo": snapshot["rows"][0]["vehicleNo"]}
        actual = evaluate(seed, context, snapshot, raw["fetchedAt"], policy=packet["policy"])
        self.assertEqual(actual["status"], "REJECT_INPUT")
        self.assertIsNone(actual["remainingStopsDiagnostic"])
        self.assertFalse(actual["publicEligible"])

    def test_destination_requires_explicit_occurrence_and_direction(self):
        for key, value in (("direction", "MISSING"), ("destinationSequence", 99), ("destinationSequence", True),
                           ("boardSequence", "1"), ("destinationSequence", 1)):
            packet = synthetic_base()
            packet["context"][key] = value
            with self.subTest(key=key, value=value):
                self.assertEqual(evaluate(**packet)["status"], "REJECT_INPUT")
        packet = synthetic_base()
        packet["snapshot"]["rows"][0].update(sequence=3, stopSourceId=source_key("stop", "0001"))
        result = evaluate(**packet)
        self.assertEqual(result["currentOccurrence"]["sequence"], 3)
        self.assertEqual(result["remainingStopsDiagnostic"], 0)
        self.assertNotIn("rideState", result)

    def test_age_boundary_stationary_and_monotonic_progress(self):
        packet = synthetic_base()
        packet["previous"] = None
        now = datetime.fromisoformat(packet["now"])
        row = packet["snapshot"]["rows"][0]
        row["observedAt"] = (now - timedelta(seconds=30)).isoformat()
        self.assertEqual(evaluate(**packet)["status"], "DEMO_PROGRESS_OK")
        row["observedAt"] = (now - timedelta(seconds=30, microseconds=1)).isoformat()
        self.assertIn("SOURCE_STALE", evaluate(**packet)["reasons"])
        packet = synthetic_base()
        first = evaluate(**packet)
        packet["previous"] = first["nextCursor"]
        packet["snapshot"]["fetchedAt"] = "2026-10-15T14:00:09+00:00"
        packet["snapshot"]["rows"][0]["observedAt"] = "2026-10-15T14:00:08+00:00"
        second = evaluate(**packet)
        self.assertEqual(second["status"], "DEMO_PROGRESS_OK")
        self.assertEqual(second["remainingStopsDiagnostic"], 1)

    def test_invalid_policy_coordinates_envelope_and_scope_are_refused(self):
        for value in (True, -1, 0, float("nan"), float("inf"), "30", None):
            packet = synthetic_base()
            packet["policy"]["maxSourceAgeSeconds"] = value
            with self.subTest(policy=value):
                self.assertEqual(evaluate(**packet)["status"], "REJECT_INPUT")
        for point in ([35, None], [True, 128], [35, 181], [float("nan"), 128], [35], "35,128"):
            packet = synthetic_base()
            packet["snapshot"]["rows"][0]["point"] = point
            with self.subTest(point=point):
                self.assertEqual(evaluate(**packet)["status"], "REJECT_INPUT")
        raw = json.loads((HERE / "fixtures/min39-jinju-location-110-0.json").read_text(encoding="utf-8"))
        for field, value in (("httpStatus", 503), ("provider", "TAGO"), ("sourceMode", "OTHER")):
            changed = deepcopy(raw)
            changed[field] = value
            with self.subTest(field=field), self.assertRaises(ValueError):
                jinju_snapshot(changed)
        raw["parameters"]["routeNo"] = "120"
        with self.assertRaisesRegex(ValueError, "ROUTE_MISMATCH"):
            jinju_snapshot(raw)

    def test_extra_metadata_is_not_echoed_or_used_to_promote(self):
        packet = synthetic_base()
        packet["context"].update(verificationState="CONFIRMED", publicEligible=True, privateMetadata="PRIVATE_SENTINEL")
        packet["snapshot"]["rows"][0]["privateMetadata"] = "PRIVATE_SENTINEL"
        packet["previous"]["privateMetadata"] = "PRIVATE_SENTINEL"
        packet["snapshot"].update(rows=[])
        result = evaluate(**packet)
        self.assertNotIn("PRIVATE_SENTINEL", json.dumps(result))
        self.assertEqual(result["verificationState"], "UNMATCHED")
        self.assertFalse(result["publicEligible"])

    def test_report_generation_is_byte_stable_between_processes(self):
        paths = [HERE / "fixtures/min52-synthetic.json", HERE.parent / "docs/data/MIN-52-results.json"]
        for _ in range(2):
            subprocess.run([sys.executable, "-B", str(HERE / "progress_cases.py")], check=True, capture_output=True)
            current = [p.read_bytes() for p in paths]
            if _ == 0:
                previous = current
            else:
                self.assertEqual(current, previous)


if __name__ == "__main__":
    unittest.main()
