"""MIN-37: compare original failed requests with saved rechecks, offline."""
from datetime import datetime
import json
from pathlib import Path

from profile_fixtures import item_rows
from tago_probe import api_ok


def audit(directory):
    def read(name):
        return json.loads((directory / name).read_text(encoding="utf-8"))

    comparisons = []
    for old_name, new_name in (
        ("min37-arrival-110-out-terminal.json", "recheck-110-out-arrival.json"),
        ("min37-arrival-110-in-terminal.json", "recheck-110-in-arrival.json"),
    ):
        old, new = read(old_name), read(new_name)
        comparisons.append({
            "original": old_name, "recheck": new_name,
            "sameEndpoint": old["endpoint"] == new["endpoint"],
            "sameNonSecretParameters": old["parameters"] == new["parameters"],
            "originalApiOk": api_ok(old["response"]), "recheckApiOk": api_ok(new["response"]),
            "recheckRows": len(item_rows(new["response"])), "fetchedAt": new["fetchedAt"],
        })
    before, arrival, after = [read(name) for name in (
        "recheck-120-location-before.json", "recheck-120-arrival.json", "recheck-120-location-after.json")]
    delta = (datetime.fromisoformat(after["fetchedAt"]) - datetime.fromisoformat(before["requestStartedAt"])).total_seconds()
    locations = item_rows(before["response"])
    arrivals = item_rows(arrival["response"])
    return {
        "scope": "2026-10-07 MIN-37 request recheck; no ground truth or match certification",
        "requestComparisons": comparisons,
        "bracket": {
            "allApiOk": all(api_ok(d["response"]) for d in (before, arrival, after)),
            "requestStartToLastFetchSeconds": delta,
            "locationRowsBeforeAfterEqual": locations == item_rows(after["response"]),
            "locationRows": len(locations), "arrivalRows": len(arrivals),
            "targetRouteArrivalRows": sum(r.get("routeid") == "JJB381012010" for r in arrivals),
            "locationHasGps": any("gpslati" in r or "gpslong" in r for r in locations),
            "arrivalHasVehicleNo": any("vehicleno" in r for r in arrivals),
            "sourceObservationTimeVerified": False,
        },
        "originalRequestGroups": {
            "validLookup": {"requests": 13, "apiOk": 11, "apiErrors": 2},
            "deliberatelyInvalidOrNoSuchValue": {"requests": 2, "apiErrors": 2},
            "note": "Counts describe this fixed fixture set; not an uptime estimate.",
        },
    }


if __name__ == "__main__":
    print(json.dumps(audit(Path(__file__).resolve().parent / "fixtures"), ensure_ascii=False, indent=2))
