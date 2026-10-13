"""MIN-44 fixed source regression and explicitly synthetic integrity checks."""
from copy import deepcopy
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest

from static_normalization import load_default_seed, load_seed, normalize_seed, profile, source_key, tables_hash, validate_seed
from seed_static import apply_seed, memory_db, mobile_fixture, postgres_sql, query_destinations, snapshot, verify_twice

FIXTURES = Path(__file__).resolve().parent / "fixtures"


def synthetic_inputs():
    case = json.loads((FIXTURES / "min44-synthetic.json").read_text(encoding="utf-8"))
    return case["routeCatalog"], [case["stopEnvelope"]]


def synthetic_seed():
    return normalize_seed(*synthetic_inputs())


class NormalizationTests(unittest.TestCase):
    def test_new_snapshot_paths_work_without_changing_originals_and_secret_urls_are_refused(self):
        catalog, envelopes = synthetic_inputs()
        catalog["endpoint"] = "https://apis.data.go.kr/5310000/jinjubus/getRouteList"
        envelopes[0]["endpoint"] = "https://apis.data.go.kr/5310000/jinjubus/getRouteBsta"
        with tempfile.TemporaryDirectory() as directory:
            route_path, stop_path = Path(directory) / "catalog.json", Path(directory) / "stops.json"
            route_path.write_text(json.dumps(catalog), encoding="utf-8")
            stop_path.write_text(json.dumps(envelopes[0]), encoding="utf-8")
            self.assertEqual(len(load_seed(route_path, [stop_path])["routeStops"]), 5)
            envelopes[0]["endpoint"] += "?serviceKey=SYNTHETIC_SECRET"
            stop_path.write_text(json.dumps(envelopes[0]), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "UNSANITIZED_SOURCE_ENDPOINT"):
                load_seed(route_path, [stop_path])

    def test_frozen_live_sources_have_two_routes_four_direction_groups_and_no_orphans(self):
        seed = load_default_seed()
        p = profile(seed)
        self.assertEqual((p["routes"], p["stops"], p["routeStops"], p["directionGroups"]), (2, 111, 121, 4))
        self.assertEqual(p["missingCoordinateStops"], 0)
        self.assertEqual(p["repeatedStopWithinSameDirectionGroups"], 0)
        self.assertEqual(p["orphanRouteStops"], 0)
        self.assertEqual(len(seed["provenance"]), 3)
        self.assertEqual({r["direction"] for r in seed["routeStops"]}, {"1", "2"})
        self.assertFalse(seed["liveRideConfirmationAllowed"])

    def test_same_name_ids_and_repeated_occurrences_are_not_collapsed(self):
        seed = synthetic_seed()
        p = profile(seed)
        self.assertEqual((p["stops"], p["routeStops"]), (3, 5))
        self.assertEqual(p["repeatedStopWithinSameDirectionGroups"], 1)
        self.assertEqual(p["missingCoordinateStops"], 1)
        repeats = [r for r in seed["routeStops"] if r["direction"] == "1" and r["stop_source_id"].endswith(":0001")]
        self.assertEqual([r["stop_sequence"] for r in repeats], [1, 3])
        self.assertEqual(seed["routes"][0]["source_route_id"], "JINJU:route:SYNTHETIC:00")
        self.assertNotEqual(source_key("route", "a:b", "c"), source_key("route", "a", "b:c"))

    def test_missing_or_bool_id_and_missing_direction_are_rejected(self):
        for field, value in (("bstaSrvcId", None), ("bstaSrvcId", True), ("drct", None), ("bstaNm", "")):
            with self.subTest(field=field, value=value):
                catalog, envelopes = synthetic_inputs()
                envelopes[0]["response"]["routeBsta"]["bsta"][0][field] = value
                envelopes[0]["response"]["routeBsta"]["bsta"][0]["pasgBstaSrvcId"] = "UNRELATED_FIELD_MUST_NOT_REPLACE_BSTA_ID"
                with self.assertRaises(ValueError):
                    normalize_seed(catalog, envelopes)

    def test_duplicate_gap_and_reversed_order_are_rejected_without_renumbering(self):
        for values in ([1, 1, 3], [1, 3, 4], [3, 2, 1], [1, True, 3]):
            with self.subTest(values=values):
                catalog, envelopes = synthetic_inputs()
                for row, seq in zip(envelopes[0]["response"]["routeBsta"]["bsta"], values):
                    row["sqno"] = seq
                with self.assertRaisesRegex(ValueError, "SEQUENCE"):
                    normalize_seed(catalog, envelopes)

    def test_coordinates_require_finite_valid_pair(self):
        for lat, lng in ((35, None), (None, 128), (91, 128), (35, 181), (float("nan"), 128), (True, 128)):
            with self.subTest(lat=lat, lng=lng):
                catalog, envelopes = synthetic_inputs()
                row = envelopes[0]["response"]["routeBsta"]["bsta"][0]
                row.update(lttd=lat, lgtd=lng)
                with self.assertRaisesRegex(ValueError, "COORDINATES"):
                    normalize_seed(catalog, envelopes)

    def test_conflicting_attributes_of_one_id_are_not_last_writer_wins(self):
        catalog, envelopes = synthetic_inputs()
        envelopes[0]["response"]["routeBsta"]["bsta"][2]["bstaNm"] = "Conflicting name"
        with self.assertRaisesRegex(ValueError, "CONFLICTING_STOP"):
            normalize_seed(catalog, envelopes)

    def test_empty_or_failed_source_and_request_mismatch_do_not_make_a_seed(self):
        for change in ("empty", "failure", "provider", "mode", "request", "catalog"):
            with self.subTest(change=change):
                catalog, envelopes = synthetic_inputs()
                e = envelopes[0]
                if change == "empty": e["response"]["routeBsta"]["bsta"] = []
                if change == "failure": e["response"]["resultCode"] = "99"
                if change == "provider": e["provider"] = "TAGO"
                if change == "mode": e["sourceMode"] = "LIVE"
                if change == "request": e["parameters"]["routeNo"] = "Other"
                if change == "catalog": catalog["response"]["routeAll"][0]["suptNo"] = "Other"
                with self.assertRaises(ValueError): normalize_seed(catalog, envelopes)

    def test_catalog_duplicates_truncation_and_duplicate_route_input_are_rejected(self):
        for change in ("duplicate", "truncated", "duplicate_input"):
            catalog, envelopes = synthetic_inputs()
            if change == "duplicate":
                catalog["response"]["routeAll"] *= 2
                catalog["response"]["totalCount"] = 2
            if change == "truncated": catalog["response"]["totalCount"] = 2
            if change == "duplicate_input": envelopes *= 2
            with self.subTest(change=change), self.assertRaises(ValueError): normalize_seed(catalog, envelopes)

    def test_tampered_seed_fk_duplicate_and_hash_are_rejected(self):
        for change in ("orphan", "duplicate", "hash", "invalidRouteName"):
            seed = synthetic_seed()
            if change == "orphan": seed["routeStops"][0]["stop_source_id"] = "JINJU:stop:missing"
            if change == "duplicate": seed["stops"].append(deepcopy(seed["stops"][0]))
            if change == "hash": seed["stops"][0]["name"] = "Changed"
            if change == "invalidRouteName": seed["routes"][0]["name"] = True
            with self.subTest(change=change), self.assertRaises(ValueError): validate_seed(seed)


class SeedTests(unittest.TestCase):
    def test_live_seed_twice_preserves_rows_and_identity_ids(self):
        report = verify_twice(load_default_seed())
        self.assertEqual(report["firstCounts"], {"route": 2, "stop": 111, "route_stop": 121})
        self.assertEqual(report["firstCounts"], report["secondCounts"])
        self.assertTrue(report["allRowsAndIdsUnchanged"])
        self.assertEqual(report["foreignKeyErrors"], 0)

    def test_real_same_name_opposite_direction_stops_keep_separate_ids_and_destinations(self):
        with memory_db() as db:
            seed = load_default_seed()
            apply_seed(db, seed)
            pair = db.execute("SELECT id,name,latitude,longitude FROM stop WHERE source_stop_id IN ('JINJU:stop:35005','JINJU:stop:35006') ORDER BY source_stop_id").fetchall()
            self.assertEqual(len(pair), 2)
            self.assertEqual(pair[0][1], pair[1][1])
            self.assertNotEqual(pair[0][0], pair[1][0])
            self.assertNotEqual(pair[0][2:], pair[1][2:])
            occurrences = db.execute("""SELECT rs.id,rs.direction,s.source_stop_id FROM route_stop rs
             JOIN route r ON r.id=rs.route_id JOIN stop s ON s.id=rs.stop_id
             WHERE r.source_route_id='JINJU:route:120:0' AND s.source_stop_id IN ('JINJU:stop:35005','JINJU:stop:35006')""").fetchall()
            self.assertEqual(len(occurrences), 2)
            self.assertNotEqual(occurrences[0][1], occurrences[1][1])
            for own, opposite in ((occurrences[0], occurrences[1]), (occurrences[1], occurrences[0])):
                self.assertNotIn(opposite[0], [r[0] for r in query_destinations(db, own[0])])

    def test_local_schema_enforces_foreign_keys(self):
        with memory_db() as db:
            with self.assertRaises(sqlite3.IntegrityError):
                db.execute("INSERT INTO route_stop(route_id,direction,stop_sequence,stop_id) VALUES(999,'1',1,999)")

    def test_repeated_stop_can_be_a_later_destination_and_other_direction_is_excluded(self):
        with memory_db() as db:
            apply_seed(db, synthetic_seed())
            first = db.execute("SELECT id FROM route_stop WHERE direction='1' AND stop_sequence=1").fetchone()[0]
            after = query_destinations(db, first)
            self.assertEqual([r[1] for r in after], [2, 3])
            self.assertEqual([r[2] for r in after], ["JINJU:stop:0002", "JINJU:stop:0001"])
            self.assertEqual(query_destinations(db, after[-1][0]), [])
            with self.assertRaisesRegex(ValueError, "UNKNOWN_BOARDING"): query_destinations(db, -1)

    def test_attribute_update_preserves_ids_but_occurrence_repoint_or_remove_is_refused(self):
        with memory_db() as db:
            seed = synthetic_seed()
            apply_seed(db, seed)
            before = snapshot(db)
            updated = deepcopy(seed)
            updated["stops"][0]["name"] = "Updated name"
            updated["tablesSha256"] = tables_hash(updated)
            apply_seed(db, updated)
            self.assertEqual([r[0] for r in before["stop"]], [r[0] for r in snapshot(db)["stop"]])
            for change in ("repoint", "remove"):
                invalid = deepcopy(updated)
                if change == "repoint": invalid["routeStops"][0]["stop_source_id"] = "JINJU:stop:0002"
                else: invalid["routeStops"] = [r for r in invalid["routeStops"] if not (r["direction"] == "1" and r["stop_sequence"] == 3)]
                invalid["tablesSha256"] = tables_hash(invalid)
                state = snapshot(db)
                with self.subTest(change=change), self.assertRaisesRegex(ValueError, "BACKEND_REVIEW"):
                    apply_seed(db, invalid)
                self.assertEqual(state, snapshot(db))

    def test_live_demo_namespaces_are_isolated_and_cross_mode_corruption_refused(self):
        with memory_db() as db:
            demo = synthetic_seed()
            live = deepcopy(demo)
            live["sourceMode"] = "LIVE"
            for row in live["routes"] + live["stops"]: row["source_mode"] = "LIVE"
            live["tablesSha256"] = tables_hash(live)
            apply_seed(db, demo)
            apply_seed(db, live)
            self.assertEqual(db.execute("SELECT count(*) FROM stop").fetchone()[0], 6)
            db.execute("""UPDATE route_stop SET stop_id=(SELECT id FROM stop WHERE source_mode='DEMO' AND source_stop_id='JINJU:stop:0001')
             WHERE route_id=(SELECT id FROM route WHERE source_mode='LIVE') AND direction='1' AND stop_sequence=1""")
            db.commit()
            with self.assertRaisesRegex(ValueError, "BACKEND_REVIEW"): apply_seed(db, live)

    def test_mobile_contract_payloads_have_explicit_demo_ids_and_raw_directions(self):
        fixture = mobile_fixture(load_default_seed())
        self.assertEqual(fixture["kind"], "DERIVED_DEMO_FIXTURE")
        self.assertEqual(len(fixture["routeStopsResponses"]), 4)
        for payload in fixture["routeStopsResponses"]:
            self.assertEqual(set(payload), {"routeId", "routeNo", "direction", "sourceMode", "stops"})
            self.assertEqual(payload["sourceMode"], "DEMO")
            self.assertIsNone(payload["direction"]["label"])
            self.assertEqual(payload["direction"]["code"] in ("1", "2"), True)
            self.assertTrue(all(s["routeStopId"].startswith("DEMO:MIN44:") for s in payload["stops"]))

    def test_postgres_export_escapes_names_and_only_uses_existing_static_tables(self):
        sql = postgres_sql(synthetic_seed())
        self.assertIn("Same stop''s name", sql)
        self.assertIn("ON CONFLICT", sql)
        self.assertIn("Backend migration/retirement review required", sql)
        self.assertNotIn("CREATE TABLE jinjubus", sql)
        self.assertNotIn("DELETE FROM", sql)
        self.assertNotIn("jinjubus.vehicle", sql)


if __name__ == "__main__":
    unittest.main()
