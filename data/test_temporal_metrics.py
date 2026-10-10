"""MIN-43 synthetic edge cases plus fixed source regression; offline only."""
from copy import deepcopy
import json
from pathlib import Path
import tempfile
import unittest

from quota_budget import calls, scenario
from temporal_metrics import distribution, fingerprint, raw_age, summarize


class BudgetTests(unittest.TestCase):
    def test_half_open_window_and_partial_interval(self):
        self.assertEqual(calls(60, 30, 1), 2)
        self.assertEqual(calls(61, 30, 1), 3)
        with self.assertRaises(ValueError):
            calls(3600, 0, 1)

    def test_shared_cache_depends_on_distinct_keys_not_user_count(self):
        one = scenario(7200, 30, 1, 1, 1, True)
        four = scenario(7200, 30, 4, 1, 1, True)
        unshared = scenario(7200, 30, 4, 1, 1, False)
        self.assertEqual(one["callsByFunction"], four["callsByFunction"])
        self.assertEqual(unshared["totalCallsAllFourFunctions"], four["totalCallsAllFourFunctions"] * 4)
        distinct = scenario(7200, 30, 4, 1, 4, True)
        self.assertEqual(distinct["callsByFunction"]["jinju-location"], 240)
        self.assertEqual(distinct["callsByFunction"]["jinju-arrival"], 960)

    def test_individual_and_hypothetical_shared_limits_are_separate(self):
        shared = scenario(86400, 30, 4, 1, 1, True)
        self.assertFalse(shared["anyFunctionAboveDisplayed10000"])
        self.assertFalse(shared["allFourFunctionsWithinHypotheticalShared10000"])
        self.assertTrue(scenario(86400, 30, 4, 4, 4, True)["anyFunctionAboveDisplayed10000"])


class TemporalTests(unittest.TestCase):
    def test_raw_time_age_is_an_explicit_timezone_assumption(self):
        self.assertEqual(raw_age("20261008180000", "2026-10-08T09:00:30+00:00"), 30)
        self.assertEqual(raw_age("20261008180031", "2026-10-08T09:00:30+00:00"), -1)
        self.assertIsNone(raw_age("unknown", "2026-10-08T09:00:30+00:00"))

    def test_row_order_does_not_count_as_update_but_duplicates_remain(self):
        rows = [{"vhno": "0001", "altrDtm": "old"}, {"vhno": "0002"}]
        self.assertEqual(fingerprint(rows), fingerprint(rows[::-1]))
        changed = deepcopy(rows)
        changed[0]["altrDtm"] = "new"
        self.assertNotEqual(fingerprint(rows), fingerprint(changed))
        self.assertEqual(fingerprint(rows, True), fingerprint(changed, True))
        self.assertNotEqual(fingerprint(rows), fingerprint(rows + [rows[0]]))

    def test_percentile_is_small_sample_nearest_rank(self):
        self.assertEqual(distribution([3, 1, 2])["p95NearestRank"], 3)
        self.assertIsNone(distribution([])["median"])

    def test_fixed_live_sessions_reconcile_errors_and_preserve_unknown_age(self):
        fixtures = Path(__file__).resolve().parent / "fixtures"
        interrupted = summarize(fixtures / "min43-20261008-evening")
        jinju = summarize(fixtures / "min43-20261008-jinju-evening")
        self.assertEqual(interrupted["attemptCount"] + jinju["attemptCount"], 31)
        failure = interrupted["groups"]["tago-location"]
        self.assertEqual(failure["attempts"], 2)
        self.assertEqual(failure["validResponses"], 1)
        self.assertEqual(failure["failedOrInvalidResponses"][0]["apiResultCode"], "99")
        location = jinju["groups"]["jinju-location"]
        self.assertEqual(location["validResponses"], 12)
        self.assertEqual(location["targetRowsTotalAcrossSnapshots"], 208)
        self.assertEqual(location["operationalChangedComparisons"], 11)
        self.assertLess(location["rawChangeTimeAgeAssumingSeoulSeconds"]["min"], 0)
        self.assertEqual(location["freshnessState"], "UNKNOWN")
        self.assertIsNone(location["observedAt"])
        self.assertEqual(jinju["groups"]["jinju-arrival"]["operationalChangedComparisons"], 3)

    def test_failures_empty_arrivals_and_static_bus_never_become_fresh(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)
            attempts = []
            for round_no, seconds in ((1, 0), (2, 30)):
                for kind in ("location", "arrival"):
                    name = f"{round_no}-{kind}.json"
                    time = f"2026-10-08T09:00:{seconds:02d}+00:00"
                    payload = {"resultCode": "200", "timestamp": "20261008180000"}
                    if kind == "location":
                        payload["busLoc"] = {"routeNo": "120", "suptNo": "0", "bus": [
                            {"vhno": "0001", "altrDtm": "20261008175000", "lgtd": 128, "lttd": 35}]}
                    else:
                        payload["bstaArrival"] = []
                    envelope = {"requestStartedAt": time, "fetchedAt": time, "response": payload}
                    (path / name).write_text(json.dumps(envelope), encoding="utf-8")
                    attempts.append({"round": round_no, "job": "jinju-" + kind, "fixture": name, "result": "PROBE_SUCCEEDED"})
            attempts.append({"round": 3, "job": "jinju-location", "fixture": None, "result": "PROBE_FAILED"})
            manifest = {"attempts": attempts, "startedAt": "2026-10-08T09:00:00+00:00",
                        "finishedAt": "2026-10-08T09:01:00+00:00", "maximumExternalRequests": 6, "completedRounds": 2}
            (path / "manifest.json").write_text(json.dumps(manifest), encoding="utf-8")
            result = summarize(path)
            location = result["groups"]["jinju-location"]
            self.assertEqual(location["responseFailureFraction"], 1/3)
            self.assertEqual(location["operationalChangedComparisons"], 0)
            self.assertEqual(location["vehicles"][0]["longestUnchangedClientSpanSeconds"], 30)
            self.assertEqual(location["freshnessState"], "UNKNOWN")
            self.assertIsNone(location["sourceUpdateIntervalSeconds"])
            self.assertEqual(result["groups"]["jinju-arrival"]["targetArrivalAbsentValidResponses"], 2)


if __name__ == "__main__":
    unittest.main()
