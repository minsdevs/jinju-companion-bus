import unittest
from stationary_observation_audit import correlate


class StationaryEvidenceTests(unittest.TestCase):
    def event(self, route):
        return {"routeNo": route, "plateSuffix": "5838"}

    def frame(self, rows):
        return [("SYNTHETIC_ONLY.json", {"httpStatus": 200, "parameters": {"bstaSrvcId": "47009"},
            "fetchedAt": "2026-10-16T22:12:16+09:00",
            "response": {"resultCode": "200", "bstaArrival": rows}})]

    def row(self, route="120", supt="0"):
        return {"routeNo": route, "suptNo": supt, "vhno": "5838", "resdlBstaCnt": 0}

    def test_source_does_not_fill_unknown_observed_route(self):
        result = correlate(self.event(None), self.frame([self.row()]))
        self.assertIsNone(result["routeNo"])
        self.assertEqual(result["sourceCorrespondence"], "REPORTED_ROUTE_UNCERTAIN")
        self.assertFalse(result["publicEligible"])

    def test_different_route_is_not_correspondence(self):
        result = correlate(self.event("122"), self.frame([self.row()]))
        self.assertEqual(result["sourceCorrespondence"], "NOT_SEEN_IN_CAPTURED_ARRIVALS")
        self.assertEqual(result["matchingResponseRows"], 0)

    def test_duplicate_and_support_variant_ambiguity_are_retained(self):
        for rows in ([self.row(), self.row()], [self.row(), self.row(supt="1")]):
            result = correlate(self.event("120"), self.frame(rows))
            self.assertEqual(result["sourceCorrespondence"], "AMBIGUOUS_SOURCE_CANDIDATE")
            self.assertFalse(result["fullPlateIdentityVerified"])

    def test_candidate_is_not_confirmed_ride(self):
        result = correlate(self.event("120"), self.frame([self.row()]))
        self.assertEqual(result["sourceCorrespondence"], "REPORTED_ROUTE_SUFFIX_CORROBORATED")
        self.assertEqual(result["rideConfirmation"], "NOT_TESTED")
