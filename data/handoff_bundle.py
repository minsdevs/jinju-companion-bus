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
    field = json.loads((ROOT / "docs/data/MIN-56-results.json").read_text(encoding="utf-8"))
    return {"formatVersion": 1, "issue": "MIN-63", "snapshotDate": "2026-10-16 Asia/Seoul",
        "worker": "현준/data; execution Codex AI", "baseDataCommit": "dcd021269edd6e80310052c2fa1ad3d58e36eb37",
        "g1Decision": "FAIL_FOR_LIVE", "ratingPolicyVersion": "weighted-halflife7-min5-30d-v1",
        "fieldEvidence": {"origin": field["evidenceOrigin"], "reportedRides": field["observationSessions"],
            "reportedGpsSamples": field["distinctSamples"], "onboardSamples": field["onboardSamples"],
            "locationSnapshots": field["locationSnapshots"], "arrivalSnapshots": field["arrivalSnapshots"],
            "toolConfirmedVehicleMatches": 0, "publicEligible": False,
            "originalPhoneScreenshotsInspected": 0, "personalGpsTraceInBundle": False},
        "limitations": ["Integrity verification is not source freshness, physical testing or API/DB deployment",
            "Saved public responses, DEMO/synthetic inputs and derived reports keep their original evidence scope",
            "GPS distance recalculation needs separately consented temporary input; raw personal GPS is not bundled",
            "MIN-48 and MIN-56 physical acceptance remains incomplete; no operating GPS/polling thresholds confirmed"],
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
