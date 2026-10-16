import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import source_identity_audit as audit


class SourceIdentityTests(unittest.TestCase):
    def test_duplicate_candidate_is_not_unique_and_timestamp_is_not_freshness(self):
        with tempfile.TemporaryDirectory() as temp, patch.object(audit, "ROOT", Path(temp)):
            root = Path(temp) / audit.SESSIONS[0]
            root.mkdir()
            for index, rows in enumerate((
                [{"vhno": "5444", "altrDtm": "same", "lttd": 35}],
                [{"vhno": "5444", "altrDtm": "same", "lttd": 36}],
                [{"vhno": "5444"}, {"vhno": "5444"}],
            )):
                frame = {"sourceMode": "LIVE", "provider": "JINJU", "httpStatus": 200,
                         "parameters": {"routeNo": "130", "suptNo": "0"},
                         "response": {"resultCode": "200", "busLoc": {"bus": rows}}}
                (root / f"{index:03}-location-130-0.json").write_text(json.dumps(frame), encoding="utf-8")
            result = audit.profile(root)
            self.assertEqual(result["counts"]["locationDuplicateKeyFrames"], 1)
            self.assertEqual(result["counts"]["unique5444CandidateFrames"], 2)
            self.assertEqual(result["counts"]["changedOperationalRowsWithUnchangedAltrDtm"], 1)
            frame["parameters"]["routeNo"] = "390"
            (root / "003-location-130-0.json").write_text(json.dumps(frame), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "SOURCE_SCOPE_MISMATCH"):
                audit.profile(root)
