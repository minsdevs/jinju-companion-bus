"""Bounded collector tests use synthetic processes, never external requests."""
import contextlib
import io
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import Mock, patch

import collect_temporal_samples as collector


class CollectorTests(unittest.TestCase):
    def test_successful_round_has_four_calls_and_no_credentials(self):
        with tempfile.TemporaryDirectory() as directory, patch.object(collector.subprocess, "run", return_value=Mock(returncode=0)) as run, \
                patch.object(collector.time, "sleep") as sleep, contextlib.redirect_stdout(io.StringIO()):
            target = Path(directory) / "session"
            self.assertEqual(collector.collect(target, 2, 30), 0)
            manifest = json.loads((target / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(len(manifest["attempts"]), 8)
            self.assertEqual(manifest["completedRounds"], 2)
            self.assertEqual(manifest["automaticRetries"], 0)
            sleep.assert_called_once_with(30)
            for call in run.call_args_list:
                self.assertNotIn("serviceKey", " ".join(call.args[0]))

    def test_failure_stops_and_preserves_attempt_without_raw_output(self):
        with tempfile.TemporaryDirectory() as directory, patch.object(collector.subprocess, "run", return_value=Mock(returncode=1, stderr=b"PRIVATE-URL")) as run, \
                contextlib.redirect_stdout(io.StringIO()):
            target = Path(directory) / "session"
            self.assertEqual(collector.collect(target, 12, 30), 1)
            text = (target / "manifest.json").read_text(encoding="utf-8")
            self.assertEqual(len(json.loads(text)["attempts"]), 1)
            self.assertNotIn("PRIVATE", text)
            run.assert_called_once()

    def test_process_timeout_is_recorded_and_not_retried(self):
        with tempfile.TemporaryDirectory() as directory, patch.object(collector.subprocess, "run", side_effect=subprocess.TimeoutExpired("PRIVATE", 30)), \
                contextlib.redirect_stdout(io.StringIO()):
            target = Path(directory) / "session"
            self.assertEqual(collector.collect(target, 1, 30), 1)
            result = json.loads((target / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(result["attempts"][0]["result"], "PROBE_PROCESS_TIMEOUT")
            self.assertIsNone(result["attempts"][0]["fixture"])

    def test_existing_session_is_preserved(self):
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(FileExistsError):
                collector.collect(Path(directory), 1, 30)


if __name__ == "__main__":
    unittest.main()
