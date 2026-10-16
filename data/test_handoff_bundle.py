"""Guard the boundary between reviewed analysis, completed collection and LIVE claims."""
import hashlib
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import handoff_bundle


class HandoffEvidenceTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        (self.root / "docs/data").mkdir(parents=True)
        (self.root / "data/source").mkdir(parents=True)
        self.write("data/static.json", {})
        self.write("data/source/001-location-130-0.json", {})
        self.collection = {"status": "WINDOW_FINISHED", "attempts": [
            {"job": "location-130-0", "result": "PROBE_SUCCEEDED"},
            {"job": "location-130-0", "result": "PROBE_SUCCEEDED"},
            {"job": "arrival-17011", "result": "PROBE_SUCCEEDED"}]}
        self.write("data/source/manifest.json", self.collection)
        self.field = {"g1Decision": "FAIL_FOR_LIVE", "publicEligible": False,
            "userCoordinatesPersisted": False, "individualGpsTimelinePersisted": False,
            "sourceDirectory": "data/source", "staticSource": "data/static.json",
            "sourceHashesUtf8Lf": {"001-location-130-0.json": hashlib.sha256(b"{}").hexdigest()},
            "evidenceOrigin": "SYNTHETIC_TEST_ONLY", "sourceStaticDirection": "2", "sourceOriginStopId": "17011",
            "sourceReceiptCutoff": "2026-10-16T17:40:00+09:00", "observationSessions": 1,
            "distinctSamples": 6, "onboardSamples": 4, "locationSnapshots": 1,
            "arrivalSnapshots": 1, "locationRows": 2}
        self.write_reports()
        self.root_patch = patch.object(handoff_bundle, "ROOT", self.root)
        self.root_patch.start()
        self.addCleanup(self.root_patch.stop)
        self.inventory_patch = patch.object(handoff_bundle, "inventory", return_value=[])
        self.inventory_patch.start()
        self.addCleanup(self.inventory_patch.stop)

    def write(self, path, value):
        (self.root / path).write_text(json.dumps(value), encoding="utf-8")

    def write_reports(self):
        for name in ("MIN-56-results.json", "MIN-56-reverse-results.json"):
            self.write("docs/data/" + name, self.field)

    def test_analysis_cutoff_and_full_collection_are_separate(self):
        evidence = handoff_bundle.build()["fieldEvidence"]
        self.assertEqual(evidence["analysisLocationSnapshots"], 2)
        self.assertEqual(evidence["collectionLocationSnapshots"], 4)
        self.assertEqual((evidence["reportedRides"], evidence["reportedGpsSamples"]), (2, 12))
        self.assertFalse(evidence["publicEligible"])
        self.assertEqual(evidence["sessions"][0]["analysisReceiptCutoff"], self.field["sourceReceiptCutoff"])

    def test_running_collection_cannot_be_frozen_as_final_handoff(self):
        self.collection["status"] = "COLLECTING"
        self.write("data/source/manifest.json", self.collection)
        with self.assertRaisesRegex(ValueError, "FIELD_COLLECTION_NOT_FINISHED"):
            handoff_bundle.build()

    def test_reviewed_source_digest_must_still_match(self):
        self.write("data/source/001-location-130-0.json", {"changed": True})
        with self.assertRaisesRegex(ValueError, "FIELD_SOURCE_HASH_MISMATCH"):
            handoff_bundle.build()

    def test_field_report_cannot_silently_promote_public_eligibility(self):
        self.field["publicEligible"] = True
        self.write_reports()
        with self.assertRaisesRegex(ValueError, "UNREVIEWED_FIELD_EVIDENCE_CLAIM"):
            handoff_bundle.build()

    def test_stationary_claims_must_match_source_recalculation(self):
        self.write("docs/data/MIN-56-stationary-results.json", {"reportedBusEvents": 30})
        with patch("stationary_observation_audit.build", return_value={"reportedBusEvents": 10}):
            with self.assertRaisesRegex(ValueError, "STATIONARY_EVIDENCE_MISMATCH"):
                handoff_bundle.build()


if __name__ == "__main__":
    unittest.main()
