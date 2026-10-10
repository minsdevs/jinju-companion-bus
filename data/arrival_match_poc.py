"""MIN-39 offline evidence comparison. A source ID join never confirms a ride."""
import json
from pathlib import Path


def identifier(value):
    """Preserve IDs exactly; do not invent a cross-provider mapping."""
    return str(value) if isinstance(value, (str, int)) and not isinstance(value, bool) and str(value).strip() else None


def integer(value):
    return value if type(value) is int else None


def tago_items(envelope):
    payload = envelope.get("response", {}).get("response", {})
    if str(payload.get("header", {}).get("resultCode")) not in {"0", "00"}:
        raise ValueError("TAGO response is not successful")
    body = payload.get("body", {})
    items = body.get("items")
    rows = items.get("item", []) if isinstance(items, dict) else []
    rows = rows if isinstance(rows, list) else [rows]
    if any(not isinstance(row, dict) for row in rows):
        raise ValueError("Invalid TAGO item")
    if body.get("totalCount", 0) and not rows:
        raise ValueError("Nonempty TAGO count without items")
    return rows


def tago_route(envelope, route_id):
    return ("TAGO", identifier(envelope.get("parameters", {}).get("cityCode")), identifier(route_id))


def normalize_tago(envelope, kind):
    rows = tago_items(envelope)
    output = []
    for index, row in enumerate(rows):
        route_id = row.get("routeid") if kind != "location" else envelope.get("parameters", {}).get("routeId")
        output.append({
            "routeKey": tago_route(envelope, route_id), "direction": None,
            "vehicleNo": identifier(row.get("vehicleno")), "stopId": identifier(row.get("nodeid")),
            "stopOrder": integer(row.get("nodeord")),
            "remainingStops": integer(row.get("arrprevstationcnt")), "etaSeconds": integer(row.get("arrtime")),
            "observedAt": None, "fetchedAt": envelope.get("fetchedAt"), "rowIndex": index,
        })
    return output


def normalize_jinju(envelope, kind):
    """Use only the official field names; response timestamp is not observedAt."""
    payload = envelope.get("response", {})
    # Official success code must be established from an actual response first.
    if envelope.get("httpStatus", 200) != 200 or str(payload.get("resultCode")) != "200":
        raise ValueError("Jinju response success not established")
    if kind == "arrival":
        rows = payload.get("bstaArrival")
        context = {}
    else:
        context = payload.get("busLoc" if kind == "location" else "routeBsta", {})
        rows = context.get("bus" if kind == "location" else "bsta")
    if not isinstance(rows, list) or any(not isinstance(row, dict) for row in rows):
        raise ValueError("Invalid Jinju list")
    result = []
    for index, row in enumerate(rows):
        result.append({
            "routeKey": ("JINJU", identifier(row.get("routeNo", context.get("routeNo"))), identifier(row.get("suptNo", context.get("suptNo")))),
            "direction": identifier(row.get("drctNm")), "vehicleNo": identifier(row.get("vhno")),
            "directionCode": identifier(row.get("drct")),
            "stopId": identifier(row.get("pasgBstaSrvcId", row.get("bstaSrvcId", envelope.get("parameters", {}).get("bstaSrvcId")))),
            "stopOrder": integer(row.get("sqno")), "remainingStops": integer(row.get("resdlBstaCnt")),
            # resdlTime unit not specified in inspected Swagger: do not rename to seconds.
            "etaSeconds": None, "remainingTimeRaw": row.get("resdlTime"),
            "sourceChangeTimeRaw": row.get("altrDtm"), "responseTimestampRaw": payload.get("timestamp"),
            "observedAt": None, "fetchedAt": envelope.get("fetchedAt"), "rowIndex": index,
        })
    return result


def compare(arrival, locations, stops):
    """Retain route candidates; arithmetic is diagnostic until field semantics are validated."""
    route = arrival.get("routeKey")
    reasons = []
    if not route or any(part is None for part in route) or not arrival.get("stopId"):
        return {"verificationState": "UNMATCHED", "sourceJoinState": "INVALID_INPUT", "vehicleId": None,
                "publicEligible": False, "candidates": [], "reasons": ["MISSING_ROUTE_OR_STOP_ID"]}
    route = tuple(route)
    targets = [s for s in stops if tuple(s.get("routeKey", ())) == route and s.get("stopId") == arrival["stopId"]]
    if len(targets) != 1:
        reasons.append("STOP_OCCURRENCE_MISSING_OR_AMBIGUOUS")
    if not arrival.get("vehicleNo"):
        reasons.append("ARRIVAL_HAS_NO_VEHICLE_ID")
    if not arrival.get("direction"):
        reasons.append("ARRIVAL_DIRECTION_UNKNOWN")
    if not arrival.get("observedAt"):
        reasons.append("ARRIVAL_SOURCE_TIME_UNKNOWN")
    candidates = []
    excluded = []
    for location in locations:
        key = tuple(location.get("routeKey", ()))
        if key != route:
            excluded.append({"rowIndex": location.get("rowIndex"), "reason": "DIFFERENT_ROUTE_OR_PROVIDER"})
            continue
        if not location.get("vehicleNo"):
            reasons.append("LOCATION_VEHICLE_ID_MISSING")
            continue
        if arrival.get("vehicleNo") and location["vehicleNo"] != arrival["vehicleNo"]:
            excluded.append({"rowIndex": location.get("rowIndex"), "reason": "DIFFERENT_VEHICLE_ID"})
            continue
        if arrival.get("direction") and location.get("direction") and arrival["direction"] != location["direction"]:
            excluded.append({"rowIndex": location.get("rowIndex"), "reason": "DIFFERENT_DIRECTION"})
            continue
        occurrences = [s for s in stops if tuple(s.get("routeKey", ())) == route and s.get("stopId") == location.get("stopId")
                       and (location.get("stopOrder") is None or s.get("stopOrder") == location["stopOrder"])]
        delta = None
        candidate_reasons = []
        if len(targets) == 1 and len(occurrences) == 1:
            a, b = targets[0].get("stopOrder"), occurrences[0].get("stopOrder")
            target_direction = targets[0].get("directionCode")
            location_direction = occurrences[0].get("directionCode")
            if target_direction and location_direction and target_direction != location_direction:
                candidate_reasons.append("DIFFERENT_STOP_DIRECTION_OCCURRENCES")
            elif type(a) is int and type(b) is int:
                delta = a - b
        if len(occurrences) != 1:
            candidate_reasons.append("LOCATION_OCCURRENCE_MISSING_OR_AMBIGUOUS")
        if not location.get("observedAt"):
            candidate_reasons.append("LOCATION_SOURCE_TIME_UNKNOWN")
        if not location.get("direction"):
            candidate_reasons.append("LOCATION_DIRECTION_UNKNOWN")
        if delta is not None and delta < 0:
            candidate_reasons.append("NEGATIVE_DELTA_OR_TURNAROUND_NOT_VALIDATED")
        candidates.append({
            "vehicleKey": [*route, location["vehicleNo"]], "vehicleNo": location["vehicleNo"],
            "locationRowIndex": location.get("rowIndex"), "stopId": location.get("stopId"),
            "stopOrder": location.get("stopOrder"), "direction": location.get("direction"),
            "locationOccurrenceCount": len(occurrences), "ordinalDeltaDiagnostic": delta,
            "equalsRemainingStopsDiagnostic": delta == arrival.get("remainingStops") if delta is not None and arrival.get("remainingStops") is not None else None,
            "reasons": candidate_reasons,
        })
    if len(candidates) > 1:
        reasons.append("MULTIPLE_CANDIDATES_OR_DUPLICATE_ROWS")
    if not candidates:
        reasons.append("NO_COMPATIBLE_LOCATION")
    if any(c["equalsRemainingStopsDiagnostic"] for c in candidates):
        reasons.append("ORDINAL_ARITHMETIC_NOT_VALIDATED_AS_IDENTITY")
    # Even a unique exact source ID joins records only. Ride/public eligibility needs independent evidence.
    reasons.append("RIDE_GROUND_TRUTH_NOT_VERIFIED")
    return {
        "verificationState": "UNCERTAIN" if candidates else "UNMATCHED",
        "sourceJoinState": ("EXACT_ID_CANDIDATE" if arrival.get("vehicleNo") and len(candidates) == 1 else "ROUTE_CANDIDATES" if candidates else "UNMATCHED"),
        "vehicleId": None, "publicEligible": False,
        "arrivalVehicleNo": arrival.get("vehicleNo"), "targetOccurrenceCount": len(targets),
        "candidates": candidates, "excluded": excluded, "reasons": sorted(set(reasons)),
    }


def load(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))
