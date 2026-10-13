"""MIN-48 offline evidence tests; no actual GPS/OS/NFC/network is exercised."""
from copy import deepcopy
import json
import math
from pathlib import Path
import subprocess
import sys
import unittest

from gps_crosscheck import UNVERIFIED_POLICY, check_retry_envelope, distance_m, evaluate, nfc_evaluate
from gps_cases import historical_source_audit, nfc_cases, synthetic_cases


class GpsTests(unittest.TestCase):
    def setUp(self):
        bundle = synthetic_cases()
        self.cases = {c["input"]["caseId"]: c for c in bundle["cases"]}
        self.base = deepcopy(self.cases["single-moving"]["input"])
        self.policy = deepcopy(self.cases["single-moving"]["policy"])

    def test_distance_is_in_meters_symmetric_and_validated(self):
        a, b = {"lat": 0, "lng": 0}, {"lat": 1, "lng": 0}
        self.assertAlmostEqual(distance_m(a, b), 6_371_008.8*math.pi/180, places=6)
        self.assertEqual(distance_m(a, b), distance_m(b, a))
        self.assertEqual(distance_m(a, a), 0)
        for bad in (float("nan"), True, 91, 10**1000):
            with self.assertRaises(ValueError): distance_m(dict(a, lat=bad), b)

    def test_support_never_promotes_an_unverified_vehicle(self):
        result = evaluate(self.base, self.policy)
        self.assertEqual(result["decision"], "SUPPORTS_ONLY")
        self.assertEqual(result["verification"]["gpsEvidence"], "SUPPORTS")
        self.assertEqual(result["verification"]["result"], "UNCERTAIN")
        self.assertFalse(result["publicEligible"])
        self.base["independentVerification"] = "UNMATCHED"
        self.assertEqual(evaluate(self.base, self.policy)["verification"]["result"], "UNMATCHED")

    def test_only_preexisting_demo_independent_confirmation_is_preserved_when_supported(self):
        case = self.cases["independently-confirmed-demo-only"]
        self.assertEqual(evaluate(case["input"], case["policy"])["verification"]["result"], "CONFIRMED")
        self.base["independentVerification"] = "CONFIRMED"
        self.base["permission"] = "denied"
        self.assertEqual(evaluate(self.base, self.policy)["verification"]["result"], "UNCERTAIN")

    def test_unset_policy_and_all_live_inputs_cannot_be_supported(self):
        self.assertEqual(evaluate(self.base)["decision"], "HOLD")
        self.base.update(sourceMode="LIVE", independentVerification="CONFIRMED")
        self.assertEqual(evaluate(self.base, self.policy)["decision"], "REJECT_INPUT")
        result = evaluate(self.base, UNVERIFIED_POLICY)
        self.assertEqual(result["verification"]["result"], "UNCERTAIN")
        self.assertIn("CURRENT_G1_FAIL_FOR_LIVE", result["reasonCodes"])

    def test_all_fixtures_match_expected_holds_or_invalid_inputs(self):
        expected = {"single-moving": "SUPPORTS_ONLY", "independently-confirmed-demo-only": "SUPPORTS_ONLY",
                    "test-limits-on-live-rejected": "REJECT_INPUT", "bad-coordinate": "REJECT_INPUT",
                    "negative-accuracy": "REJECT_INPUT", "far-moving-candidate": "GEOMETRY_CONTRADICTS"}
        for name, case in self.cases.items():
            with self.subTest(name=name):
                result = evaluate(case["input"], case["policy"])
                self.assertEqual(result["decision"], expected.get(name, "HOLD"))
                self.assertFalse(result["publicEligible"])

    def test_identity_inputs_are_immutable_and_outputs_omit_raw_coordinates(self):
        for name, case in self.cases.items():
            before = deepcopy(case["input"])
            result = evaluate(case["input"], case["policy"])
            self.assertEqual(case["input"], before)
            self.assertEqual(result["identity"], before["identity"])
            serialized = json.dumps(result)
            self.assertNotIn('"lat"', serialized)
            self.assertNotIn('"lng"', serialized)
            self.assertNotIn('"frames"', serialized)
        self.base["identity"]["rawLocation"] = {"lat": 35.1535, "lng": 128.0985}
        self.base["kind"] = {"lat": 35.1535}
        result = evaluate(self.base)
        self.assertNotIn('"lat"', json.dumps(result))
        self.assertNotIn("rawLocation", result["identity"])

    def test_clock_errors_duplicates_and_missing_device_accuracy_are_held(self):
        for mutation in ("future", "duplicate_time", "duplicate_bus", "missing_accuracy", "bad_time"):
            case = deepcopy(self.base)
            if mutation == "future": case["frames"][-1]["device"]["measuredAt"] = "2026-10-13T00:01:00+00:00"
            if mutation == "duplicate_time": case["frames"][-1]["device"]["measuredAt"] = case["frames"][-2]["device"]["measuredAt"]
            if mutation == "duplicate_bus": case["frames"][0]["candidates"] *= 2
            if mutation == "missing_accuracy": case["frames"][0]["device"]["accuracyM"] = None
            if mutation == "bad_time": case["frames"][0]["device"]["measuredAt"] = "not-a-time"
            with self.subTest(mutation=mutation):
                self.assertIn(evaluate(case, self.policy)["decision"], ("HOLD", "REJECT_INPUT"))

    def test_distance_band_crossing_threshold_is_not_claimed_as_support(self):
        self.policy["maxDistanceM"] = 10
        result = evaluate(self.base, self.policy)
        self.assertEqual(result["decision"], "HOLD")
        self.assertIn("NOMINAL_UNCERTAINTY_CROSSES_TEST_DISTANCE", result["reasonCodes"])

    def test_reverse_motion_is_different_from_reverse_route_sequence(self):
        for index, frame in enumerate(self.base["frames"]):
            frame["candidates"][0]["lat"] = 35.15355-index*.0002
        result = evaluate(self.base, self.policy)
        self.assertEqual(result["verification"]["gpsEvidence"], "CONTRADICTS")
        self.assertIn("MOVEMENT_DIRECTION_CONTRADICTS_TEST_POLICY", result["reasonCodes"])

    def test_history_audit_does_not_invent_user_accuracy_or_observation_time(self):
        result = historical_source_audit()
        self.assertEqual((result["responses"], result["busRows"], result["rowsWithCoordinates"]), (12, 208, 208))
        self.assertEqual(result["rowsWithAccuracyField"], 0)
        self.assertEqual(result["verifiedObservationTimeRows"], 0)
        self.assertEqual(result["consentedCurrentUserGpsSamples"], 0)

    def test_ephemeral_cli_returns_only_derived_evidence_and_handles_bad_json(self):
        command = [sys.executable, "-B", str(Path(__file__).with_name("gps_crosscheck.py")), "--ephemeral-stdin"]
        response = subprocess.run(command, input=json.dumps(self.base), capture_output=True, text=True, check=True)
        result = json.loads(response.stdout)
        self.assertEqual(result["decision"], "HOLD")
        self.assertNotIn('"lat"', response.stdout)
        self.assertNotIn('"lng"', response.stdout)
        self.assertEqual(response.stderr, "")
        invalid = subprocess.run(command, input='{"bad":', capture_output=True, text=True, check=True)
        self.assertEqual(json.loads(invalid.stdout)["decision"], "REJECT_INPUT")
        self.assertEqual(invalid.stderr, "")
        for key in ("caseId", "identity"):
            bad = deepcopy(self.base)
            if key == "caseId": bad[key] = {"lat": 35.1535}
            else: bad[key]["vehicleId"] = {"lat": 35.1535}
            response = subprocess.run(command, input=json.dumps(bad), capture_output=True, text=True, check=True)
            self.assertEqual(json.loads(response.stdout)["decision"], "REJECT_INPUT")
            self.assertNotIn('"lat"', response.stdout)
            self.assertEqual(response.stderr, "")


class NfcAndRetryTests(unittest.TestCase):
    def test_nfc_static_mapping_and_replay_never_prove_boarding(self):
        cases = {c["caseId"]: c for c in nfc_cases()}
        for key in ("test-mapping", "same-tag-replayed"):
            result = nfc_evaluate(cases[key])
            self.assertEqual(result["decision"], "TEST_MAPPING_ONLY")
            self.assertEqual(result["verificationResult"], "UNCERTAIN")
            self.assertFalse(result["publicEligible"])
        for key, case in cases.items():
            if key not in ("test-mapping", "same-tag-replayed"):
                self.assertEqual(nfc_evaluate(case)["decision"], "HOLD")
        self.assertEqual(nfc_evaluate(dict(cases["test-mapping"], vehicleId=None, mappedVehicleId=None))["decision"], "HOLD")

    def test_rating_retry_rejects_identity_and_payload_changes(self):
        original = {"rideId": "R1", "vehicleId": "V1", "body": {"score": 5}}
        self.assertEqual(check_retry_envelope(original, deepcopy(original))["decision"], "UNCHANGED")
        for key in ("rideId", "vehicleId"):
            self.assertEqual(check_retry_envelope(original, dict(original, **{key: "OTHER"}))["decision"], "REJECT_IDENTITY_MUTATION")
        self.assertEqual(check_retry_envelope(original, dict(original, body={"score": 1}))["decision"], "REJECT_PAYLOAD_MUTATION")


if __name__ == "__main__":
    unittest.main()
