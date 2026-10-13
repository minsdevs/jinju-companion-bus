"""MIN-44 offline seed/upsert verifier and Backend/Mobile handoff exporter.

Only a disposable SQLite mirror is executed. PostgreSQL SQL is exported, not run.
"""
import argparse
from collections import defaultdict
import json
from pathlib import Path
import sqlite3

from static_normalization import DEFAULT_ROUTES, load_seed, profile, validate_seed

# Local test mirror of only MIN-40's three static tables; not a server migration.
LOCAL_SCHEMA = """
PRAGMA foreign_keys=ON;
CREATE TABLE route(id INTEGER PRIMARY KEY, source_mode TEXT NOT NULL CHECK(source_mode IN ('LIVE','DEMO')),
 source_route_id TEXT NOT NULL, route_no TEXT NOT NULL, name TEXT, UNIQUE(source_mode,source_route_id));
CREATE TABLE stop(id INTEGER PRIMARY KEY, source_mode TEXT NOT NULL CHECK(source_mode IN ('LIVE','DEMO')),
 source_stop_id TEXT NOT NULL, name TEXT NOT NULL, latitude REAL CHECK(latitude BETWEEN -90 AND 90),
 longitude REAL CHECK(longitude BETWEEN -180 AND 180), CHECK((latitude IS NULL)=(longitude IS NULL)),
 UNIQUE(source_mode,source_stop_id));
CREATE TABLE route_stop(id INTEGER PRIMARY KEY, route_id INTEGER NOT NULL REFERENCES route(id),
 direction TEXT NOT NULL, stop_sequence INTEGER NOT NULL CHECK(stop_sequence>0),
 stop_id INTEGER NOT NULL REFERENCES stop(id), UNIQUE(route_id,direction,stop_sequence));
"""


def memory_db():
    connection = sqlite3.connect(":memory:")
    connection.executescript(LOCAL_SCHEMA)
    return connection


def apply_seed(connection, seed):
    validate_seed(seed)  # Fail before any write; reject duplicate/FK/shape corruption.
    mode = seed["sourceMode"]
    expected = {(r["route_source_id"], r["direction"], r["stop_sequence"]): r["stop_source_id"] for r in seed["routeStops"]}
    selected_routes = {r["source_route_id"] for r in seed["routes"]}
    # Repointing/removing an existing occurrence could change saved Ride meaning.
    # Preserve it and require Backend's explicit migration/retirement decision.
    existing = connection.execute("""SELECT r.source_route_id,rs.direction,rs.stop_sequence,s.source_stop_id,s.source_mode
      FROM route_stop rs JOIN route r ON r.id=rs.route_id JOIN stop s ON s.id=rs.stop_id
      WHERE r.source_mode=?""", (mode,)).fetchall()
    for route, direction, sequence, stop, stop_mode in existing:
        if route in selected_routes and (expected.get((route, direction, sequence)) != stop or stop_mode != mode):
            raise ValueError("EXISTING_OCCURRENCE_CHANGED_REQUIRES_BACKEND_REVIEW")
    with connection:
        connection.executemany("""INSERT INTO route(source_mode,source_route_id,route_no,name) VALUES(?,?,?,?)
          ON CONFLICT(source_mode,source_route_id) DO UPDATE SET route_no=excluded.route_no""",
          [(mode, r["source_route_id"], r["route_no"], r["name"]) for r in seed["routes"]])
        connection.executemany("""INSERT INTO stop(source_mode,source_stop_id,name,latitude,longitude) VALUES(?,?,?,?,?)
          ON CONFLICT(source_mode,source_stop_id) DO UPDATE SET name=excluded.name,latitude=excluded.latitude,longitude=excluded.longitude""",
          [(mode, s["source_stop_id"], s["name"], s["latitude"], s["longitude"]) for s in seed["stops"]])
        for row in seed["routeStops"]:
            connection.execute("""INSERT INTO route_stop(route_id,direction,stop_sequence,stop_id)
              SELECT r.id,?,?,s.id FROM route r,stop s WHERE r.source_mode=? AND r.source_route_id=?
              AND s.source_mode=? AND s.source_stop_id=? ON CONFLICT(route_id,direction,stop_sequence) DO NOTHING""",
              (row["direction"], row["stop_sequence"], mode, row["route_source_id"], mode, row["stop_source_id"]))


def snapshot(connection):
    return {table: connection.execute(f"SELECT * FROM {table} ORDER BY id").fetchall() for table in ("route", "stop", "route_stop")}


def query_destinations(connection, boarding_id):
    boarding = connection.execute("SELECT route_id,direction,stop_sequence FROM route_stop WHERE id=?", (boarding_id,)).fetchone()
    if boarding is None:
        raise ValueError("UNKNOWN_BOARDING_OCCURRENCE")
    return connection.execute("""SELECT rs.id,rs.stop_sequence,s.source_stop_id,s.name FROM route_stop rs
      JOIN stop s ON s.id=rs.stop_id WHERE rs.route_id=? AND rs.direction=? AND rs.stop_sequence>?
      ORDER BY rs.stop_sequence""", boarding).fetchall()


def verify_twice(seed):
    with memory_db() as connection:
        apply_seed(connection, seed)
        first = snapshot(connection)
        apply_seed(connection, seed)
        second = snapshot(connection)
        if first != second:
            raise AssertionError("Repeat seed changed rows or IDs")
        fk_errors = connection.execute("PRAGMA foreign_key_check").fetchall()
        if fk_errors:
            raise AssertionError("Orphan FK")
        return {"engine": "SQLite disposable in-memory mirror of MIN-40 static keys/FKs",
                "firstCounts": {k: len(v) for k, v in first.items()},
                "secondCounts": {k: len(v) for k, v in second.items()},
                "allRowsAndIdsUnchanged": True, "foreignKeyErrors": len(fk_errors), "productionDbExecuted": False}


def literal(value):
    if value is None:
        return "NULL"
    if type(value) in (int, float):
        return str(value)
    return "'" + value.replace("'", "''") + "'"


def values(rows):
    return ",\n".join("(" + ", ".join(literal(v) for v in row) + ")" for row in rows)


def postgres_sql(seed):
    validate_seed(seed)
    mode = literal(seed["sourceMode"])
    routes = values([(r["source_mode"], r["source_route_id"], r["route_no"], r["name"]) for r in seed["routes"]])
    stops = values([(s["source_mode"], s["source_stop_id"], s["name"], s["latitude"], s["longitude"]) for s in seed["stops"]])
    occurrences = values([(r["route_source_id"], r["direction"], r["stop_sequence"], r["stop_source_id"]) for r in seed["routeStops"]])
    return f"""-- MIN-44 Backend handoff: existing MIN-40 tables only; NOT executed on PostgreSQL.
-- Static source snapshot only. G1 FAIL_FOR_LIVE; do not enable LIVE arrivals/Ride.
-- tablesSha256: {seed['tablesSha256']}
-- Apply in Backend's reviewed deployment transaction; no identity ID override/deletes.
BEGIN;
INSERT INTO jinjubus.route(source_mode,source_route_id,route_no,name) VALUES
{routes}
ON CONFLICT(source_mode,source_route_id) DO UPDATE SET route_no=excluded.route_no;
INSERT INTO jinjubus.stop(source_mode,source_stop_id,name,latitude,longitude) VALUES
{stops}
ON CONFLICT(source_mode,source_stop_id) DO UPDATE SET name=excluded.name,latitude=excluded.latitude,longitude=excluded.longitude;
CREATE TEMP TABLE min44_occurrence(route_source_id text,direction text,stop_sequence integer,stop_source_id text) ON COMMIT DROP;
INSERT INTO min44_occurrence VALUES
{occurrences};
DO $min44$
BEGIN
 IF EXISTS (
  SELECT 1 FROM jinjubus.route_stop rs JOIN jinjubus.route r ON r.id=rs.route_id
  JOIN jinjubus.stop s ON s.id=rs.stop_id
  WHERE r.source_mode={mode} AND r.source_route_id IN (SELECT route_source_id FROM min44_occurrence)
  AND NOT EXISTS (SELECT 1 FROM min44_occurrence v WHERE v.route_source_id=r.source_route_id
   AND v.direction=rs.direction AND v.stop_sequence=rs.stop_sequence AND v.stop_source_id=s.source_stop_id AND s.source_mode={mode})
 ) THEN RAISE EXCEPTION 'MIN44 existing occurrence changed; Backend migration/retirement review required'; END IF;
END;
$min44$;
INSERT INTO jinjubus.route_stop(route_id,direction,stop_sequence,stop_id)
SELECT r.id,v.direction,v.stop_sequence,s.id FROM min44_occurrence v
JOIN jinjubus.route r ON r.source_mode={mode} AND r.source_route_id=v.route_source_id
JOIN jinjubus.stop s ON s.source_mode={mode} AND s.source_stop_id=v.stop_source_id
ON CONFLICT(route_id,direction,stop_sequence) DO NOTHING;
DO $min44$
BEGIN
 IF EXISTS (
  SELECT 1 FROM min44_occurrence v
  LEFT JOIN jinjubus.route r ON r.source_mode={mode} AND r.source_route_id=v.route_source_id
  LEFT JOIN jinjubus.stop s ON s.source_mode={mode} AND s.source_stop_id=v.stop_source_id
  LEFT JOIN jinjubus.route_stop rs ON rs.route_id=r.id AND rs.direction=v.direction
    AND rs.stop_sequence=v.stop_sequence AND rs.stop_id=s.id
  WHERE rs.id IS NULL
 ) THEN RAISE EXCEPTION 'MIN44 orphan or missing seed occurrence'; END IF;
END;
$min44$;
COMMIT;
"""


def mobile_fixture(seed):
    """Contract-shaped DEMO copies. IDs are fixture-local, never server DB IDs."""
    validate_seed(seed)
    stop_index = {s["source_stop_id"]: s for s in seed["stops"]}
    grouped = defaultdict(list)
    for row in seed["routeStops"]:
        grouped[(row["route_source_id"], row["direction"])].append(row)
    payloads = []
    for route in seed["routes"]:
        route_id = route["source_route_id"]
        for direction in sorted(d for r, d in grouped if r == route_id):
            stops = []
            for row in grouped[(route_id, direction)]:
                s = stop_index[row["stop_source_id"]]
                stops.append({"routeStopId": f"DEMO:MIN44:{route_id}:{direction}:{row['stop_sequence']}",
                              "sequence": row["stop_sequence"], "stopId": "DEMO:MIN44:" + s["source_stop_id"],
                              "name": s["name"], "location": {"lat": s["latitude"], "lng": s["longitude"]} if s["latitude"] is not None else None})
            payloads.append({"routeId": "DEMO:MIN44:" + route_id, "routeNo": route["route_no"],
                             "direction": {"code": direction, "label": None}, "sourceMode": "DEMO", "stops": stops})
    return {"issue": "MIN-44", "kind": "DERIVED_DEMO_FIXTURE", "originalSourceMode": seed["sourceMode"],
            "seedTablesSha256": seed["tablesSha256"], "idScope": "FIXTURE_ONLY_NOT_SERVER_IDS",
            "note": "Static original names/coordinates copied for UI tests; no live vehicle/ETA/Ride confirmation",
            "routeStopsResponses": payloads}


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2, allow_nan=False) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--routes", type=Path, default=DEFAULT_ROUTES, help="New sanitized catalog snapshot; default frozen MIN-39 input")
    parser.add_argument("--stops", type=Path, action="append", help="One sanitized route-stop snapshot per selected route; repeat flag")
    parser.add_argument("--output-dir", type=Path)
    parser.add_argument("--fixture-output", type=Path)
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()
    seed = load_seed(args.routes, args.stops)
    result = {"issue": "MIN-44", "inputScope": "Explicit saved Jinju static inputs in seed provenance; no API calls from this script",
              "tablesSha256": seed["tablesSha256"], "profile": profile(seed), "repeatSeed": verify_twice(seed),
              "g1Decision": "FAIL_FOR_LIVE", "postgresSqlExecuted": False}
    if args.output_dir:
        write_json(args.output_dir / "static-seed.json", seed)
        (args.output_dir / "upsert-static.sql").write_text(postgres_sql(seed), encoding="utf-8")
    if args.fixture_output:
        write_json(args.fixture_output, mobile_fixture(seed))
    if args.report:
        write_json(args.report, result)
    print(json.dumps({"profileCounts": {k: v for k, v in result["profile"].items() if isinstance(v, int)},
                      "repeatSeed": result["repeatSeed"]}, ensure_ascii=True))


if __name__ == "__main__":
    main()
