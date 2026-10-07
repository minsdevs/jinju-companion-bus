"""Synthetic negative cases plus fixed LIVE fixture regression; no external calls."""
from copy import deepcopy
import unittest

from arrival_match_poc import compare, normalize_jinju, normalize_tago
from min39_cases import report


class MatchingTests(unittest.TestCase):
    def setUp(self):
        self.arrival = {"routeKey": ("JINJU", "120", "0"), "vehicleNo": "0012", "direction": "east", "stopId": "20", "remainingStops": 5}
        self.locations = [{"routeKey": ("JINJU", "120", "0"), "vehicleNo": "0012", "direction": "east", "stopId": "15", "rowIndex": 0}]
        self.stops = [{"routeKey": ("JINJU", "120", "0"), "stopId": str(i), "stopOrder": i} for i in (15, 20)]

    def test_exact_source_id_is_not_ride_confirmation(self):
        result = compare(self.arrival, self.locations, self.stops)
        self.assertEqual(result["sourceJoinState"], "EXACT_ID_CANDIDATE")
        self.assertEqual(result["verificationState"], "UNCERTAIN")
        self.assertIsNone(result["vehicleId"])
        self.assertFalse(result["publicEligible"])

    def test_single_arithmetic_candidate_without_vehicle_id_is_uncertain(self):
        self.arrival["vehicleNo"] = None
        result = compare(self.arrival, self.locations, self.stops)
        self.assertTrue(result["candidates"][0]["equalsRemainingStopsDiagnostic"])
        self.assertEqual(result["sourceJoinState"], "ROUTE_CANDIDATES")

    def test_identifier_mismatch_never_falls_back_to_eta(self):
        self.arrival["vehicleNo"] = "wrong"
        self.assertEqual(compare(self.arrival, self.locations, self.stops)["verificationState"], "UNMATCHED")

    def test_route_support_number_and_provider_do_not_cross(self):
        for key in (("JINJU", "120", "1"), ("JINJU", "121", "0"), ("TAGO", "120", "0")):
            self.locations[0]["routeKey"] = key
            self.assertEqual(compare(self.arrival, self.locations, self.stops)["candidates"], [])

    def test_opposite_direction_is_excluded(self):
        self.locations[0]["direction"] = "west"
        self.assertEqual(compare(self.arrival, self.locations, self.stops)["verificationState"], "UNMATCHED")

    def test_duplicate_vehicle_rows_are_not_unique(self):
        self.locations += deepcopy(self.locations)
        result = compare(self.arrival, self.locations, self.stops)
        self.assertEqual(len(result["candidates"]), 2)
        self.assertNotEqual(result["sourceJoinState"], "EXACT_ID_CANDIDATE")

    def test_repeated_stop_does_not_choose_first_occurrence(self):
        self.stops.append({**self.stops[-1], "stopOrder": 40})
        result = compare(self.arrival, self.locations, self.stops)
        self.assertIn("STOP_OCCURRENCE_MISSING_OR_AMBIGUOUS", result["reasons"])
        self.assertIsNone(result["candidates"][0]["ordinalDeltaDiagnostic"])

    def test_null_ids_do_not_match_each_other(self):
        self.arrival["routeKey"] = ("JINJU", None, "0")
        self.locations[0]["routeKey"] = self.arrival["routeKey"]
        self.assertEqual(compare(self.arrival, self.locations, self.stops)["sourceJoinState"], "INVALID_INPUT")

    def test_turnaround_negative_delta_is_not_an_identity_rule(self):
        self.stops[0]["stopOrder"] = 30
        result = compare(self.arrival, self.locations, self.stops)
        self.assertEqual(result["verificationState"], "UNCERTAIN")
        self.assertIn("NEGATIVE_DELTA_OR_TURNAROUND_NOT_VALIDATED", result["candidates"][0]["reasons"])

    def test_stop_orders_on_different_directions_are_not_subtracted(self):
        self.stops[0]["directionCode"] = "1"
        self.stops[1]["directionCode"] = "2"
        candidate = compare(self.arrival, self.locations, self.stops)["candidates"][0]
        self.assertIsNone(candidate["ordinalDeltaDiagnostic"])
        self.assertIn("DIFFERENT_STOP_DIRECTION_OCCURRENCES", candidate["reasons"])

    def test_same_eta_does_not_merge_two_vehicles(self):
        arrivals = [{**self.arrival, "vehicleNo": v, "etaSeconds": 100} for v in ("0012", "0013")]
        self.locations.append({**self.locations[0], "vehicleNo": "0013", "rowIndex": 1})
        keys = [compare(a, self.locations, self.stops)["candidates"][0]["vehicleKey"] for a in arrivals]
        self.assertNotEqual(keys[0], keys[1])

    def test_response_timestamp_is_not_observed_at_or_eta_unit(self):
        e = {"parameters": {"bstaSrvcId": 20}, "fetchedAt": "2026-10-07T00:00:00Z", "response": {
            "resultCode": "200", "timestamp": "20261007090000", "bstaArrival": [
                {"routeNo": "120", "suptNo": "0", "vhno": "0012", "resdlTime": 123}]}}
        row = normalize_jinju(e, "arrival")[0]
        self.assertEqual(row["vehicleNo"], "0012")
        self.assertEqual(row["routeKey"][-1], "0")
        self.assertIsNone(row["observedAt"])
        self.assertIsNone(row["etaSeconds"])
        self.assertEqual(row["remainingTimeRaw"], 123)

    def test_api_errors_are_rejected(self):
        with self.assertRaises(ValueError):
            normalize_jinju({"response": {"resultCode": "100"}}, "arrival")
        with self.assertRaises(ValueError):
            normalize_tago({"response": {"response": {"header": {"resultCode": "99"}}}}, "arrival")

    def test_fixed_live_cases_keep_missing_and_uncertain_results(self):
        result = report()
        self.assertEqual(result["summary"]["caseCount"], 8)
        self.assertEqual(result["summary"]["sameUniqueIdInBothLocationSnapshotsCount"], 3)
        self.assertEqual(result["summary"]["exactIdWithArrivalInsideBracketCount"], 2)
        self.assertFalse(next(c for c in result["cases"] if c["caseId"] == "jinju-120-garage-in")["arrivalInsideLocationBracket"])
        self.assertEqual(result["summary"]["targetArrivalAbsentCases"], 1)
        self.assertEqual(result["summary"]["independentGroundTruthCases"], 0)
        for case in result["cases"]:
            for row in case["results"]:
                self.assertFalse(row["before"]["publicEligible"])
                self.assertEqual(row["before"]["verificationState"], "UNCERTAIN")


if __name__ == "__main__":
    unittest.main()
