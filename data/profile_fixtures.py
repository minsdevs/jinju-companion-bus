"""Offline MIN-37 evidence profile; never calls an API or reads credentials."""
from collections import Counter
import json
from pathlib import Path

from tago_probe import api_ok


def item_rows(payload):
    response = payload.get("response", {})
    body = response.get("body", {}) if isinstance(response, dict) else {}
    items = body.get("items", {}) if isinstance(body, dict) else {}
    item = items.get("item", []) if isinstance(items, dict) else []
    return item if isinstance(item, list) else [item] if isinstance(item, dict) else []


def profile(directory):
    summaries = []
    for path in sorted(directory.glob("min37-*.json")):
        envelope = json.loads(path.read_text(encoding="utf-8"))
        payload = envelope["response"]
        rows = item_rows(payload)
        fields = sorted(set().union(*(row.keys() for row in rows))) if rows else []
        body = payload.get("response", {}).get("body", {})
        total = body.get("totalCount") if isinstance(body, dict) else None
        summaries.append({
            "file": path.name, "apiOk": api_ok(payload), "fetchedAt": envelope["fetchedAt"],
            "rows": len(rows), "totalCount": total,
            "truncated": isinstance(total, int) and len(rows) < total,
            "exactDuplicateRows": len(rows) - len({json.dumps(row, sort_keys=True) for row in rows}),
            "fields": {field: {
                "types": sorted({type(row[field]).__name__ for row in rows if field in row}),
                "missingOrEmpty": sum(field not in row or row[field] is None or row[field] == "" for row in rows)
            } for field in fields},
        })
    joins = []
    for suffix in ("110-out", "110-in", "120-out"):
        location = json.loads((directory / f"min37-location-{suffix}.json").read_text(encoding="utf-8"))
        stops = json.loads((directory / f"min37-stops-{suffix}.json").read_text(encoding="utf-8"))
        vehicles, stop_rows = item_rows(location["response"]), item_rows(stops["response"])
        occurrence_counts = Counter((s.get("nodeid"), s.get("nodeord")) for s in stop_rows)
        ordinal_counts = Counter(v.get("nodeord") for v in vehicles)
        joins.append({"routeSample": suffix, "vehicles": len(vehicles),
                      "uniqueVehicleNumbers": len({v.get("vehicleno") for v in vehicles}),
                      "uniqueStopOccurrenceMatches": sum(occurrence_counts[(v.get("nodeid"), v.get("nodeord"))] == 1 for v in vehicles),
                      "vehiclesSharingStopOrdinal": sum(n for n in ordinal_counts.values() if n > 1),
                      "duplicateStopIds": [k for k, n in Counter(s.get("nodeid") for s in stop_rows).items() if n > 1]})
    return {"scope": "2026-10-07 one bounded collection; no vehicle-arrival ground truth or freshness inference",
            "samples": summaries, "locationToRouteStopChecks": joins}


if __name__ == "__main__":
    print(json.dumps(profile(Path(__file__).resolve().parent / "fixtures"), ensure_ascii=False, indent=2))
