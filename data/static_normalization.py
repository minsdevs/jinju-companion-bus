"""MIN-44: normalize saved Jinju static responses; no network or credentials.

Source IDs remain provider-scoped strings. DB identity IDs are assigned by Backend.
"""
from collections import Counter
from datetime import datetime
import hashlib
import json
import math
from pathlib import Path
from urllib.parse import quote, urlsplit

from arrival_match_poc import identifier, normalize_jinju

HERE = Path(__file__).resolve().parent
DEFAULT_ROUTES = HERE / "fixtures/min39-jinju-routes.json"
DEFAULT_STOPS = [HERE / f"fixtures/min39-jinju-stops-{number}-0.json" for number in ("110", "120")]


def required_id(value, field):
    result = identifier(value)
    if result is None or result != result.strip() or any(ord(c) < 32 for c in result):
        raise ValueError("MISSING_OR_INVALID_ID: " + field)
    return result


def name(value):
    if not isinstance(value, str) or not value.strip() or any(ord(c) < 32 for c in value):
        raise ValueError("MISSING_OR_INVALID_NAME")
    return value


def coordinates(lat, lng):
    if lat is None and lng is None:
        return None, None  # Unknown coordinates remain unknown.
    if any(type(v) not in (int, float) or not math.isfinite(v) for v in (lat, lng)):
        raise ValueError("INVALID_COORDINATES")
    if not -90 <= lat <= 90 or not -180 <= lng <= 180:
        raise ValueError("INVALID_COORDINATES")
    return lat, lng


def source_key(kind, *parts):
    return "JINJU:" + kind + ":" + ":".join(quote(required_id(p, kind), safe="") for p in parts)


def check_envelope(envelope, mode):
    if envelope.get("sourceMode") != mode or mode not in ("LIVE", "DEMO") or envelope.get("provider") != "JINJU":
        raise ValueError("PROVIDER_OR_MODE_MISMATCH")
    if envelope.get("httpStatus") != 200 or str(envelope.get("response", {}).get("resultCode")) != "200":
        raise ValueError("UNSUCCESSFUL_SOURCE_RESPONSE")
    for field in ("requestStartedAt", "fetchedAt"):
        if datetime.fromisoformat(envelope[field]).tzinfo is None:
            raise ValueError("CLIENT_TIME_REQUIRES_TIMEZONE")
    if datetime.fromisoformat(envelope["fetchedAt"]) < datetime.fromisoformat(envelope["requestStartedAt"]):
        raise ValueError("REVERSED_CLIENT_TIME")


def normalize_seed(route_envelope, stop_envelopes):
    mode = route_envelope.get("sourceMode")
    check_envelope(route_envelope, mode)
    route_rows = route_envelope["response"].get("routeAll")
    if not isinstance(route_rows, list) or not route_rows or any(not isinstance(r, dict) for r in route_rows):
        raise ValueError("EMPTY_OR_INVALID_ROUTE_CATALOG")
    if route_envelope["response"].get("totalCount") != len(route_rows):
        raise ValueError("INCOMPLETE_ROUTE_CATALOG")
    catalog = {}
    for row in route_rows:
        key = (required_id(row.get("routeNo"), "routeNo"), required_id(row.get("suptNo"), "suptNo"))
        if key in catalog:
            raise ValueError("DUPLICATE_ROUTE_KEY")
        catalog[key] = row
    routes, stops, occurrences = {}, {}, []
    for envelope in stop_envelopes:
        check_envelope(envelope, mode)
        normalized = normalize_jinju(envelope, "stops")  # Reuse reviewed success/list validation.
        context = envelope["response"]["routeBsta"]
        raw_key = (required_id(context.get("routeNo"), "routeNo"), required_id(context.get("suptNo"), "suptNo"))
        if raw_key != (envelope["parameters"].get("routeNo"), envelope["parameters"].get("suptNo")):
            raise ValueError("REQUEST_RESPONSE_ROUTE_MISMATCH")
        if raw_key not in catalog:
            raise ValueError("ROUTE_CATALOG_FK_MISSING")
        route_id = source_key("route", *raw_key)
        if route_id in routes:
            raise ValueError("DUPLICATE_ROUTE_INPUT")
        if not normalized:
            raise ValueError("EMPTY_ROUTE_STOPS")
        routes[route_id] = {"source_mode": mode, "source_route_id": route_id, "route_no": raw_key[0], "name": None}
        previous = {}
        for raw, row in zip(context["bsta"], normalized):
            if tuple(row["routeKey"][1:]) != raw_key:
                raise ValueError("ROW_ROUTE_MISMATCH")
            direction = required_id(row["directionCode"], "drct")
            sequence = row["stopOrder"]
            if type(sequence) is not int or sequence != previous.get(direction, 0) + 1:
                raise ValueError("DUPLICATE_REVERSED_OR_GAPPED_SEQUENCE")
            previous[direction] = sequence
            stop_id = source_key("stop", required_id(raw.get("bstaSrvcId"), "bstaSrvcId"))
            lat, lng = coordinates(raw.get("lttd"), raw.get("lgtd"))
            stop = {"source_mode": mode, "source_stop_id": stop_id, "name": name(raw.get("bstaNm")),
                    "latitude": lat, "longitude": lng}
            if stop_id in stops and stop != stops[stop_id]:
                raise ValueError("CONFLICTING_STOP_ATTRIBUTES")
            stops[stop_id] = stop
            occurrences.append({"route_source_id": route_id, "direction": direction,
                                "stop_sequence": sequence, "stop_source_id": stop_id})
    if not routes:
        raise ValueError("EMPTY_SEED")
    seed = {"formatVersion": 1, "issue": "MIN-44", "provider": "JINJU", "sourceMode": mode,
            "usage": "STATIC_PREPARATION_ONLY", "liveRideConfirmationAllowed": False,
            "observedAt": None, "freshnessState": "UNKNOWN", "directionLabelMapping": None,
            "routes": [routes[k] for k in sorted(routes)], "stops": [stops[k] for k in sorted(stops)],
            "routeStops": sorted(occurrences, key=lambda r: (r["route_source_id"], r["direction"], r["stop_sequence"]))}
    seed["tablesSha256"] = tables_hash(seed)
    validate_seed(seed)
    return seed


def tables_hash(seed):
    tables = {k: seed[k] for k in ("routes", "stops", "routeStops")}
    return hashlib.sha256(json.dumps(tables, ensure_ascii=False, sort_keys=True, separators=(",", ":"), allow_nan=False).encode()).hexdigest()


def validate_seed(seed):
    mode = seed["sourceMode"]
    if mode not in ("LIVE", "DEMO") or seed["formatVersion"] != 1 or seed["provider"] != "JINJU":
        raise ValueError("INVALID_SEED_FORMAT")
    if seed["liveRideConfirmationAllowed"] is not False or seed["observedAt"] is not None or seed["freshnessState"] != "UNKNOWN":
        raise ValueError("UNSUPPORTED_LIVE_CLAIM")
    routes, stops = {}, {}
    for route in seed["routes"]:
        key = required_id(route["source_route_id"], "source_route_id")
        required_id(route["route_no"], "route_no")
        if route["name"] is not None:
            name(route["name"])
        if route["source_mode"] != mode or not key.startswith("JINJU:route:") or key in routes:
            raise ValueError("INVALID_OR_DUPLICATE_ROUTE")
        routes[key] = route
    for stop in seed["stops"]:
        key = required_id(stop["source_stop_id"], "source_stop_id")
        name(stop["name"])
        coordinates(stop["latitude"], stop["longitude"])
        if stop["source_mode"] != mode or not key.startswith("JINJU:stop:") or key in stops:
            raise ValueError("INVALID_OR_DUPLICATE_STOP")
        stops[key] = stop
    sequences = {}
    for row in seed["routeStops"]:
        if row["route_source_id"] not in routes or row["stop_source_id"] not in stops:
            raise ValueError("ORPHAN_ROUTE_STOP")
        key = (row["route_source_id"], required_id(row["direction"], "direction"))
        seq = row["stop_sequence"]
        if type(seq) is not int or seq != sequences.get(key, 0) + 1:
            raise ValueError("DUPLICATE_REVERSED_OR_GAPPED_SEQUENCE")
        sequences[key] = seq
    if not routes or not stops or set(routes) != {r for r, d in sequences}:
        raise ValueError("EMPTY_OR_UNREFERENCED_ROUTE")
    if tables_hash(seed) != seed["tablesSha256"]:
        raise ValueError("TABLE_HASH_MISMATCH")


def load_seed(route_path=DEFAULT_ROUTES, stop_paths=None):
    paths = [Path(route_path), *(Path(p) for p in (DEFAULT_STOPS if stop_paths is None else stop_paths))]
    envelopes = [json.loads(p.read_text(encoding="utf-8")) for p in paths]
    seed = normalize_seed(envelopes[0], envelopes[1:])
    seed["provenance"] = []
    for index, (path, envelope) in enumerate(zip(paths, envelopes)):
        endpoint = urlsplit(envelope["endpoint"])
        if endpoint.scheme != "https" or endpoint.netloc != "apis.data.go.kr" or endpoint.query or endpoint.fragment:
            raise ValueError("UNSANITIZED_SOURCE_ENDPOINT")
        expected_path = "/5310000/jinjubus/" + ("getRouteList" if index == 0 else "getRouteBsta")
        if endpoint.path != expected_path:
            raise ValueError("UNEXPECTED_SOURCE_ENDPOINT")
        relative = path.resolve().relative_to(HERE.parent) if path.resolve().is_relative_to(HERE.parent) else Path(path.name)
        seed["provenance"].append({"file": relative.as_posix(), "fetchedAt": envelope["fetchedAt"],
            "requestStartedAt": envelope["requestStartedAt"], "endpoint": envelope["endpoint"],
            "parameters": {k: envelope["parameters"][k] for k in ("routeNo", "suptNo") if k in envelope["parameters"]},
            "sha256Utf8Lf": hashlib.sha256(path.read_text(encoding="utf-8").encode()).hexdigest()})
    return seed


def load_default_seed():
    return load_seed()


def profile(seed):
    validate_seed(seed)
    by_name = {}
    for stop in seed["stops"]:
        by_name.setdefault(stop["name"], []).append(stop["source_stop_id"])
    visits = Counter((r["route_source_id"], r["direction"], r["stop_source_id"]) for r in seed["routeStops"])
    return {"routes": len(seed["routes"]), "stops": len(seed["stops"]), "routeStops": len(seed["routeStops"]),
            "directionGroups": len({(r["route_source_id"], r["direction"]) for r in seed["routeStops"]}),
            "missingCoordinateStops": sum(s["latitude"] is None for s in seed["stops"]),
            "sameNameDistinctStopGroups": {k: v for k, v in by_name.items() if len(v) > 1},
            "repeatedStopWithinSameDirectionGroups": sum(n > 1 for n in visits.values()), "orphanRouteStops": 0}
