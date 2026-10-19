"""MIN-63 inventory verification only; never calls providers or reads .env/GPS."""
import argparse
import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TARGET = ROOT / "docs/data/MIN-63-manifest.json"


def inventory():
    patterns = ("data/*.py", "data/*.ipynb", "data/fixtures/**/*.json", "data/seeds/**/*.json",
                "data/seeds/**/*.sql", "docs/data/*.md", "docs/data/*.json")
    paths = {p for pattern in patterns for p in ROOT.glob(pattern) if p.is_file() and p != TARGET}
    paths.add(ROOT / "data/README.md")
    # Read-only references used by MIN-60; source files are not modified.
    rating = json.loads((ROOT / "docs/data/MIN-60-results.json").read_text(encoding="utf-8"))
    for name in rating["sourceFilesSha256Utf8Lf"]:
        path = (ROOT / name).resolve()
        if not path.is_relative_to(ROOT) or not path.is_file():
            raise ValueError("INVALID_REFERENCE_PATH")
        paths.add(path)
    rows = []
    for path in sorted(paths):
        resolved = path.resolve()
        if not resolved.is_relative_to(ROOT):
            raise ValueError("ARTIFACT_OUTSIDE_WORKSPACE")
        content = path.read_text(encoding="utf-8")
        if "\ufffd" in content:
            raise ValueError("ENCODING_REPLACEMENT_CHARACTER")
        if path.suffix in (".json", ".ipynb"):
            json.loads(content)
        relative = path.relative_to(ROOT).as_posix()
        rows.append({"path": relative, "sha256Utf8Lf": hashlib.sha256(content.encode()).hexdigest()})
    return rows


def build():
    concurrent_path = ROOT / 'docs/data/MIN-48-concurrent-results.json'
    if concurrent_path.exists():
        from concurrent_gps_audit import verify_saved
        verify_saved(json.loads(concurrent_path.read_text(encoding='utf-8')), ROOT)
    sessions = []
    for name in ("MIN-56-results.json", "MIN-56-reverse-results.json"):
        field = json.loads((ROOT / "docs/data" / name).read_text(encoding="utf-8"))
        if (field["g1Decision"] != "FAIL_FOR_LIVE" or field["publicEligible"]
                or field["userCoordinatesPersisted"] or field["individualGpsTimelinePersisted"]):
            raise ValueError("UNREVIEWED_FIELD_EVIDENCE_CLAIM")
        source = (ROOT / field["sourceDirectory"]).resolve()
        static = (ROOT / field["staticSource"]).resolve()
        if not source.is_relative_to(ROOT) or not static.is_relative_to(ROOT):
            raise ValueError("FIELD_SOURCE_OUTSIDE_WORKSPACE")
        for filename, expected_hash in field["sourceHashesUtf8Lf"].items():
            path = static if filename == static.name else source / filename
            if Path(filename).name != filename:
                raise ValueError("INVALID_FIELD_SOURCE_FILENAME")
            if hashlib.sha256(path.read_text(encoding="utf-8").encode()).hexdigest() != expected_hash:
                raise ValueError("FIELD_SOURCE_HASH_MISMATCH")
        collection = json.loads((source / "manifest.json").read_text(encoding="utf-8"))
        if collection["status"] != "WINDOW_FINISHED":
            raise ValueError("FIELD_COLLECTION_NOT_FINISHED")
        successes = [a for a in collection["attempts"] if a["result"] == "PROBE_SUCCEEDED"]
        sessions.append({"report": "docs/data/" + name, "origin": field["evidenceOrigin"],
            "sourceDirectory": field["sourceDirectory"], "staticDirection": field["sourceStaticDirection"],
            "originStopId": field["sourceOriginStopId"], "analysisReceiptCutoff": field["sourceReceiptCutoff"],
            "reportedRides": field["observationSessions"], "reportedGpsSamples": field["distinctSamples"],
            "onboardSamples": field["onboardSamples"], "analysisLocationSnapshots": field["locationSnapshots"],
            "analysisArrivalSnapshots": field["arrivalSnapshots"], "analysisLocationRows": field["locationRows"],
            "collectionStatus": collection["status"], "collectionSuccessfulRequests": len(successes),
            "collectionLocationSnapshots": sum(a["job"] == "location-130-0" for a in successes),
            "collectionArrivalSnapshots": sum(a["job"].startswith("arrival-") for a in successes)})
    stationary = None
    stationary_path = ROOT / "docs/data/MIN-56-stationary-results.json"
    if stationary_path.is_file():
        from stationary_observation_audit import build as rebuild_stationary
        stationary = json.loads(stationary_path.read_text(encoding="utf-8"))
        if stationary != rebuild_stationary():
            raise ValueError("STATIONARY_EVIDENCE_MISMATCH")
        stationary = {k: stationary[k] for k in ("stationaryObservationSessions", "reportedBusEvents",
            "correspondenceCounts", "collections", "additionalRides", "additionalGpsSamples", "publicEligible",
            "originalPhotosInspectedCount", "stopOrPassUserReport")}
    return {"formatVersion": 2, "issue": "MIN-63", "snapshotDate": "2026-10-16 Asia/Seoul",
        "worker": "현준/data; execution Codex AI", "baseDataCommit": "f26430119e8db53cf35697a160eb9b0cb49cad8d",
        "g1Decision": "FAIL_FOR_LIVE", "ratingPolicyVersion": "weighted-halflife7-min5-30d-v1",
        "fieldEvidence": {"sessions": sessions,
            **{key: sum(s[key] for s in sessions) for key in ("reportedRides", "reportedGpsSamples", "onboardSamples",
                "analysisLocationSnapshots", "analysisArrivalSnapshots", "analysisLocationRows",
                "collectionSuccessfulRequests", "collectionLocationSnapshots", "collectionArrivalSnapshots")},
            "toolConfirmedVehicleMatches": 0, "publicEligible": False,
            "originalPhoneScreenshotsInspected": sum(json.loads((ROOT / s["report"]).read_text(encoding="utf-8")).get("originalGpsScreenshotsInspected", 0) for s in sessions),
            "personalGpsTraceInBundle": False},
        "stationaryFieldEvidence": stationary,
        "limitations": ["Integrity verification is not source freshness, physical testing or API/DB deployment",
            "Saved public responses, DEMO/synthetic inputs and derived reports keep their original evidence scope",
            "GPS distance recalculation needs separately consented temporary input; raw personal GPS is not bundled",
            "No operating GPS/polling thresholds confirmed; source observation time/accuracy and city-wide identity unverified",
            "Two reported rides are not six app Ride scenarios; 12 GPS points are not 30 verified matching cases",
            "Stationary observation is separate from rides/GPS; full-plate identity, exact side-by-side/large-error calibration and project app/NFC device tests unverified"],
        "files": inventory()}


def verify(expected):
    return expected == build()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="Explicitly refresh the generated handoff manifest")
    args = parser.parse_args()
    if args.write:
        TARGET.write_text(json.dumps(build(), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    expected = json.loads(TARGET.read_text(encoding="utf-8"))
    if not verify(expected):
        raise SystemExit("Handoff inventory changed; review the relevant issue before refreshing its manifest.")
    print(json.dumps({"issue": "MIN-63", "integrity": "PASS", "files": len(expected["files"]),
                      "g1Decision": expected["g1Decision"]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
