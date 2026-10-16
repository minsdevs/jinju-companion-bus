"""Offline MIN-56 source profile. Candidate correspondence is not ride confirmation."""
from collections import Counter
import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SESSIONS = ("min56-20261015-evening", "min56-20261016-reverse-171905")


def profile(directory):
    counts = Counter()
    fields = {"location": set(), "arrival": set()}
    hashes, ids = {}, set()
    previous = {}
    for path in sorted(directory.glob("*.json")):
        if "-location-" not in path.name and "-arrival-" not in path.name:
            continue
        frame = json.loads(path.read_text(encoding="utf-8"))
        kind = "location" if "-location-" in path.name else "arrival"
        response = frame["response"]
        if frame.get("sourceMode") != "LIVE" or frame.get("provider") != "JINJU" or frame.get("httpStatus") != 200 or str(response.get("resultCode")) != "200":
            raise ValueError("INVALID_SOURCE_RESPONSE")
        expected = {"routeNo": "130", "suptNo": "0"} if kind == "location" else {"bstaSrvcId": "47009" if directory.name == SESSIONS[0] else "17011"}
        if frame["parameters"] != expected:
            raise ValueError("SOURCE_SCOPE_MISMATCH")
        rows = response["busLoc"]["bus"] if kind == "location" else response["bstaArrival"]
        counts[kind + "Frames"] += 1
        counts[kind + "Rows"] += len(rows)
        keys = Counter()
        for row in rows:
            fields[kind].update(row)
            key = ("130", "0", str(row.get("vhno"))) if kind == "location" else tuple(str(row.get(k)) for k in ("routeNo", "suptNo", "vhno"))
            keys[key] += 1
            if kind == "location":
                ids.add(key)
                if key in previous:
                    prior = previous[key]
                    operational = lambda r: {k: v for k, v in r.items() if k != "altrDtm"}
                    if prior.get("altrDtm") == row.get("altrDtm") and operational(prior) != operational(row):
                        counts["changedOperationalRowsWithUnchangedAltrDtm"] += 1
                previous[key] = row
        counts[kind + "DuplicateKeyFrames"] += any(n > 1 for n in keys.values())
        if kind == "location":
            counts["unique5444CandidateFrames"] += keys[("130", "0", "5444")] == 1
        hashes[path.relative_to(ROOT).as_posix()] = hashlib.sha256(path.read_text(encoding="utf-8").encode()).hexdigest()
    return {"directory": directory.relative_to(ROOT).as_posix(), "counts": dict(counts),
            "distinctLocationCandidateKeys": len(ids), "fieldNames": {k: sorted(v) for k, v in fields.items()},
            "sourceHashesUtf8Lf": hashes}


def build():
    return {"issue": "MIN-56", "scope": "SAVED_PUBLIC_RESPONSES_ONLY", "newApiCalls": 0,
            "sessions": [profile(ROOT / "data/fixtures" / name) for name in SESSIONS],
            "interpretation": [
                "Unique route/suptNo/vhno in a response is a source candidate, not proven city-wide full-plate identity",
                "Repeated frames and rows are not independent physically verified matching cases",
                "field_observation_audit HOLD is a fixed conservative gate, not a measured matching failure rate",
                "No source timestamp semantics or operational GPS threshold is inferred from this profile",
                "Full collection profiled; reverse ride analysis used a shorter receipt cutoff",
                "Stationary partial-plate observation is audited separately in MIN-56-stationary-results.json; full-plate identity remains unverified"]}


if __name__ == "__main__":
    target = ROOT / "docs/data/MIN-56-source-profile.json"
    target.write_text(json.dumps(build(), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"output": str(target), "sessions": [{k: v for k, v in s.items() if k != "sourceHashesUtf8Lf"} for s in build()["sessions"]]}, ensure_ascii=False))
