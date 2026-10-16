"""MIN-56 acquisition boundaries and failures without external requests."""
from datetime import datetime, timedelta, timezone
import contextlib
import io
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import Mock, patch

import collect_min56_130 as field


class FieldCollectionTests(unittest.TestCase):
    def test_window_and_call_budget_are_bounded(self):
        result = field.plan("2026-10-15T19:20:00+09:00", "2026-10-15T20:45:00+09:00", 60)
        self.assertEqual(result["maximumExternalRequests"], 170)
        self.assertEqual(result["arrivalStopId"], 47009)
        self.assertFalse(result["userGpsCollected"])
        for start, end, interval in (("2026-10-15T19:20:00", "2026-10-15T20:45:00+09:00", 60),
                                     ("2026-10-15T19:20:00+09:00", "2026-10-15T19:20:00+09:00", 60),
                                     ("2026-10-15T19:20:00+09:00", "2026-10-15T21:20:00+09:00", 60),
                                     ("2026-10-15T19:20:00+09:00", "2026-10-15T20:45:00+09:00", 1)):
            with self.assertRaises(ValueError): field.plan(start, end, interval)

    def test_failure_stops_without_retry_or_private_output(self):
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(field.subprocess, "run", return_value=Mock(returncode=1, stderr=b"PRIVATE-URL")) as run, \
                contextlib.redirect_stdout(io.StringIO()):
            manifest = {"attempts": [], "completedSlots": 0}
            result = field.collect_slot(Path(directory), 0, manifest, datetime.now(timezone.utc)+timedelta(minutes=1))
            self.assertEqual(result, "EARLY_FAILURE_NO_RETRY")
            run.assert_called_once()
            self.assertNotIn("PRIVATE", json.dumps(manifest))
            self.assertNotIn("serviceKey", " ".join(run.call_args.args[0]))

    def test_correct_basic_route_and_stop_only(self):
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(field.subprocess, "run", return_value=Mock(returncode=0)) as run, \
                contextlib.redirect_stdout(io.StringIO()):
            manifest = {"attempts": [], "completedSlots": 0}
            self.assertEqual(field.collect_slot(Path(directory), 0, manifest,
                datetime.now(timezone.utc)+timedelta(minutes=1)), "SLOT_COMPLETE")
            self.assertEqual(len(manifest["attempts"]), 2)
            self.assertEqual(manifest["completedSlots"], 1)
            commands = [c.args[0] for c in run.call_args_list]
            self.assertIn("routeNo=130", commands[0])
            self.assertIn("suptNo=0", commands[0])
            self.assertIn("bstaSrvcId=47009", commands[-1])

    def test_reverse_origin_matches_public_stop_direction_and_collected_request(self):
        source = json.loads((Path(__file__).parent / "fixtures/min56-20261015-preflight/jinju-stops-130-0.json")
                            .read_text(encoding="utf-8"))
        stops = {row["bstaSrvcId"]: row for row in source["response"]["routeBsta"]["bsta"]}
        self.assertEqual(stops[17011]["drct"], "2")
        self.assertEqual(stops[17011]["bstaNm"], "진주남중학교/제일병원")
        self.assertEqual(stops[47010]["drct"], "2")
        self.assertLess(stops[17011]["sqno"], stops[47010]["sqno"])
        manifest = field.plan("2026-10-16T15:00:00+09:00", "2026-10-16T15:30:00+09:00", 60, 17011)
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(field.subprocess, "run", return_value=Mock(returncode=0)) as run, \
                contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(field.collect_slot(Path(directory), 0, manifest,
                datetime.now(timezone.utc)+timedelta(minutes=1)), "SLOT_COMPLETE")
            commands = [call.args[0] for call in run.call_args_list]
            self.assertEqual(len(commands), 2)
            self.assertIn("routeNo=130", commands[0])
            self.assertIn("suptNo=0", commands[0])
            self.assertIn("bstaSrvcId=17011", commands[1])
            self.assertNotIn("bstaSrvcId=47009", commands[1])
            self.assertEqual(manifest["attempts"][-1]["job"], "arrival-17011")
            self.assertEqual(manifest["maximumExternalRequests"], 60)

    def test_unreviewed_stop_is_rejected_before_any_request(self):
        for bad in (47010, 20013, 0, "17011", True):
            with self.subTest(stop=bad), patch.object(field.subprocess, "run") as run:
                with self.assertRaisesRegex(ValueError, "UNREVIEWED_ARRIVAL_STOP"):
                    field.plan("2026-10-16T15:00:00+09:00", "2026-10-16T15:30:00+09:00", 60, bad)
                with self.assertRaisesRegex(ValueError, "UNREVIEWED_ARRIVAL_STOP"):
                    field.collect_slot(Path("unused"), 0, {"arrivalStopId": bad}, datetime.now(timezone.utc))
                run.assert_not_called()

    def test_deadline_prevents_new_requests_and_timeout_is_not_retried(self):
        with tempfile.TemporaryDirectory() as directory, patch.object(field.subprocess, "run") as run:
            manifest = {"attempts": [], "completedSlots": 0}
            self.assertEqual(field.collect_slot(Path(directory), 0, manifest,
                datetime.now(timezone.utc)-timedelta(seconds=1)), "WINDOW_ENDED")
            run.assert_not_called()
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(field.subprocess, "run", side_effect=subprocess.TimeoutExpired("PRIVATE", 30)) as run, \
                contextlib.redirect_stdout(io.StringIO()):
            manifest = {"attempts": [], "completedSlots": 0}
            self.assertEqual(field.collect_slot(Path(directory), 0, manifest,
                datetime.now(timezone.utc)+timedelta(minutes=1)), "EARLY_FAILURE_NO_RETRY")
            self.assertEqual(manifest["attempts"][0]["result"], "PROBE_PROCESS_TIMEOUT")
            run.assert_called_once()


if __name__ == "__main__":
    unittest.main()
