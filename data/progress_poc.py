"""MIN-52 offline candidate/progress experiment; never changes a Ride or confirms it.

Inputs are public bus data or explicit DEMO fixtures, not device GPS. Numeric
policy is accepted only for synthetic DEMO. Unknown LIVE semantics remain HOLD.
"""
from datetime import datetime
import math

from arrival_match_poc import normalize_jinju
from static_normalization import check_envelope, coordinates, required_id, source_key, validate_seed

POLICY_FIELDS = ("maxSourceAgeSeconds", "maxReceiptAgeSeconds", "maxStepDistanceM", "maxSequenceStep")
UNVERIFIED_POLICY = {"kind": "UNVERIFIED", **dict.fromkeys(POLICY_FIELDS)}


def time_value(value):
    if not isinstance(value, str):
        raise ValueError("TIME_REQUIRES_TIMEZONE")
    try:
        result = datetime.fromisoformat(value)
    except ValueError:
        raise ValueError("INVALID_TIME") from None
    if result.utcoffset() is None:
        raise ValueError("TIME_REQUIRES_TIMEZONE")
    return result


def distance_m(a, b):
    lat1, lon1, lat2, lon2 = map(math.radians, (*a, *b))
    h = math.sin((lat2 - lat1) / 2) ** 2 + math.cos(lat1) * math.cos(lat2) * math.sin((lon2 - lon1) / 2) ** 2
    return 6371000 * 2 * math.asin(min(1, math.sqrt(h)))


def jinju_snapshot(envelope):
    """Reuse MIN-39/44 parsing. altrDtm/fetchedAt never become observedAt."""
    check_envelope(envelope, envelope.get("sourceMode"))
    context = envelope["response"].get("busLoc", {})
    if (str(context.get("routeNo")), str(context.get("suptNo"))) != (
            envelope["parameters"].get("routeNo"), envelope["parameters"].get("suptNo")):
        raise ValueError("REQUEST_RESPONSE_ROUTE_MISMATCH")
    rows = normalize_jinju(envelope, "location")
    if len(rows) > 500:
        raise ValueError("TOOL_ROW_LIMIT")
    projected = []
    for row, raw in zip(rows, context["bus"]):
        lat, lng = coordinates(raw.get("lttd"), raw.get("lgtd"))
        projected.append({"provider": "JINJU", "sourceMode": envelope["sourceMode"],
            "routeSourceId": source_key("route", *row["routeKey"][1:]),
            "vehicleNo": row["vehicleNo"], "stopSourceId": source_key("stop", row["stopId"]),
            "directionCode": None, "directionLabel": row["direction"], "sequence": row["stopOrder"],
            "observedAt": None, "point": None if lat is None else [lat, lng]})
    return {"provider": "JINJU", "sourceMode": envelope["sourceMode"],
            "fetchedAt": envelope["fetchedAt"], "rows": projected}


def evaluate(seed, context, snapshot, now, previous=None, policy=None):
    """Return one diagnostic format for saved LIVE and synthetic input.

    previous is an accepted DEMO cursor from this function, never a guessed
    occurrence. HOLD retains it, and no result can switch the selected vehicle.
    """
    policy = UNVERIFIED_POLICY if policy is None else policy
    result = {"sourceMode": None, "evidenceOrigin": None, "status": "REJECT_INPUT",
        "verificationState": "UNMATCHED", "publicEligible": False,
        "rideId": None, "selectedVehicleNo": None, "candidateCount": 0,
        "candidateVehicleNos": [], "currentOccurrence": None, "remainingStopsDiagnostic": None,
        "progressUsableForDemo": False, "destinationPassed": False, "nextCursor": None,
        "reasons": [], "operatingPolicy": "UNVERIFIED"}
    try:
        validate_seed(seed)
        mode = seed["sourceMode"]
        result.update(sourceMode=mode, evidenceOrigin="SAVED_PUBLIC_API" if mode == "LIVE" else "SYNTHETIC_TEST_ONLY")
        if not isinstance(context, dict) or not isinstance(snapshot, dict) or not isinstance(policy, dict):
            raise ValueError("INVALID_INPUT_SHAPE")
        result["rideId"] = required_id(context["rideId"], "rideId")
        selected = context.get("selectedVehicleNo")
        if selected is not None:
            selected = required_id(selected, "selectedVehicleNo")
        result["selectedVehicleNo"] = selected
        route = required_id(context["routeSourceId"], "routeSourceId")
        direction = required_id(context["direction"], "direction")
        if context.get("provider") != "JINJU" or context.get("sourceMode") != mode:
            raise ValueError("CONTEXT_PROVIDER_OR_MODE_MISMATCH")
        if snapshot.get("provider") != "JINJU" or snapshot.get("sourceMode") != mode:
            raise ValueError("SNAPSHOT_PROVIDER_OR_MODE_MISMATCH")
        route_stops = [r for r in seed["routeStops"] if r["route_source_id"] == route and r["direction"] == direction]
        occurrences = {r["stop_sequence"]: r for r in route_stops}
        board, destination = context["boardSequence"], context["destinationSequence"]
        if type(board) is not int or type(destination) is not int or board not in occurrences or destination not in occurrences or destination <= board:
            raise ValueError("DESTINATION_MUST_BE_LATER_OCCURRENCE_IN_SELECTED_DIRECTION")
        clock, received = time_value(now), time_value(snapshot["fetchedAt"])
        rows = snapshot["rows"]
        if not isinstance(rows, list) or len(rows) > 500 or any(not isinstance(r, dict) for r in rows):
            raise ValueError("INVALID_SOURCE_ROWS")
        if policy.get("kind") == "SYNTHETIC_TEST_ONLY":
            if mode != "DEMO":
                raise ValueError("SYNTHETIC_POLICY_FORBIDDEN_FOR_LIVE")
            for key in POLICY_FIELDS:
                value = policy.get(key)
                if type(value) not in (float, int) or not math.isfinite(value) or value <= 0:
                    raise ValueError("INVALID_SYNTHETIC_POLICY")
        elif policy.get("kind") != "UNVERIFIED" or any(policy.get(k) is not None for k in POLICY_FIELDS):
            raise ValueError("UNVERIFIED_POLICY_MUST_HAVE_NULL_LIMITS")
        if previous is not None:
            if not isinstance(previous, dict) or any(previous.get(k) != context.get(k) for k in (
                    "provider", "sourceMode", "routeSourceId", "direction", "rideId", "selectedVehicleNo")):
                raise ValueError("PREVIOUS_CURSOR_CONTEXT_MISMATCH")
            seq = previous.get("sequence")
            if type(seq) is not int or seq not in occurrences:
                raise ValueError("INVALID_PREVIOUS_OCCURRENCE")
            time_value(previous["observedAt"])
            time_value(previous["fetchedAt"])
            if previous.get("point") is not None:
                coordinates(*previous["point"])
            # Whitelist prevents arbitrary metadata being echoed by a held cursor.
            result["nextCursor"] = {k: previous[k] for k in (
                "provider", "sourceMode", "routeSourceId", "direction", "rideId", "selectedVehicleNo",
                "sequence", "observedAt", "fetchedAt", "point")}
        reasons = []
        def hold(reason):
            reasons.append(reason)
        if received > clock:
            hold("RECEIPT_TIME_IN_FUTURE")
        availability = snapshot.get("availability", "AVAILABLE")
        if availability not in ("AVAILABLE", "UPSTREAM_TIMEOUT", "NETWORK_UNAVAILABLE"):
            raise ValueError("INVALID_SOURCE_AVAILABILITY")
        if availability != "AVAILABLE":
            hold("SOURCE_UNAVAILABLE")
        eligible_rows = [r for r in rows if r.get("provider") == "JINJU" and r.get("sourceMode") == mode and r.get("routeSourceId") == route]
        if len(eligible_rows) != len(rows):
            hold("FOREIGN_ROUTE_PROVIDER_OR_MODE_ROWS_EXCLUDED")
        for row in eligible_rows:
            required_id(row["vehicleNo"], "vehicleNo")
        candidates = [r for r in eligible_rows if selected is None or r["vehicleNo"] == selected]
        result.update(candidateCount=len(candidates), candidateVehicleNos=sorted(set(
            r["vehicleNo"] for r in candidates)), verificationState="UNCERTAIN" if candidates else "UNMATCHED")
        if selected is None:
            hold("USER_SELECTION_MISSING")
        if not candidates:
            hold("SELECTED_VEHICLE_MISSING_NO_REPLACEMENT")
        if len(candidates) > 1:
            hold("MULTIPLE_CANDIDATES_OR_DUPLICATE_ID")
        if policy["kind"] == "UNVERIFIED":
            hold("OPERATING_POLICY_UNVERIFIED")
        else:
            if (clock - received).total_seconds() > policy["maxReceiptAgeSeconds"]:
                hold("RECEIPT_STALE")
        if len(candidates) == 1:
            row = candidates[0]
            stop = required_id(row["stopSourceId"], "stopSourceId")
            raw_direction = row.get("directionCode")
            if raw_direction is None:
                hold("SOURCE_DIRECTION_MAPPING_UNVERIFIED")
            elif raw_direction != direction:
                hold("DIRECTION_CHANGED_OR_WRONG_DIRECTION")
            seq = row.get("sequence")
            if seq is not None and type(seq) is not int:
                raise ValueError("INVALID_SOURCE_SEQUENCE")
            matches = [r for r in route_stops if r["stop_source_id"] == stop and (seq is None or r["stop_sequence"] == seq)]
            if len(matches) != 1:
                hold("SOURCE_OCCURRENCE_MISSING_OR_AMBIGUOUS")
            else:
                seq = matches[0]["stop_sequence"]
                result["currentOccurrence"] = {"routeSourceId": route, "direction": direction,
                    "sequence": seq, "stopSourceId": stop}
                if seq < board:
                    hold("BEFORE_BOARDING_OCCURRENCE")
                elif seq > destination:
                    result["destinationPassed"] = True
                    hold("DESTINATION_PASSED_NO_AUTOMATIC_COMPLETION")
                elif raw_direction in (None, direction):
                    result["remainingStopsDiagnostic"] = destination - seq
            point = row.get("point")
            if point is not None:
                if not isinstance(point, list) or len(point) != 2:
                    raise ValueError("INVALID_BUS_POINT")
                coordinates(*point)
                if point[0] is None:
                    point = None
            if point is None:
                hold("BUS_COORDINATES_UNKNOWN")
            observed = None if row.get("observedAt") is None else time_value(row["observedAt"])
            if observed is None:
                hold("SOURCE_OBSERVED_AT_UNKNOWN")
            elif observed > received or observed > clock:
                hold("SOURCE_OBSERVATION_IN_FUTURE")
            elif policy["kind"] == "SYNTHETIC_TEST_ONLY" and (clock - observed).total_seconds() > policy["maxSourceAgeSeconds"]:
                hold("SOURCE_STALE")
            if previous is not None:
                if received <= time_value(previous["fetchedAt"]):
                    hold("RECEIPT_DUPLICATE_OR_REVERSED")
                if observed is not None and observed <= time_value(previous["observedAt"]):
                    hold("SOURCE_TIME_DUPLICATE_OR_REVERSED")
                if len(matches) == 1 and seq < previous["sequence"]:
                    hold("REVERSE_PROGRESS_OR_TURNAROUND_NO_WRAP")
                if policy["kind"] == "SYNTHETIC_TEST_ONLY":
                    if len(matches) == 1 and seq - previous["sequence"] > policy["maxSequenceStep"]:
                        hold("SEQUENCE_JUMP")
                    if point is not None and previous["point"] is not None and distance_m(previous["point"], point) > policy["maxStepDistanceM"]:
                        hold("SPATIAL_JUMP")
                else:
                    hold("JUMP_CHECK_POLICY_UNVERIFIED")
            if not reasons:
                result["nextCursor"] = {k: context[k] for k in (
                    "provider", "sourceMode", "routeSourceId", "direction", "rideId", "selectedVehicleNo")}
                result["nextCursor"].update(sequence=seq, observedAt=row["observedAt"], fetchedAt=snapshot["fetchedAt"], point=point)
        result["reasons"] = sorted(set(reasons))
        result["status"] = "HOLD" if reasons else "DEMO_PROGRESS_OK"
        result["progressUsableForDemo"] = not reasons and mode == "DEMO"
        return result
    except (ValueError, KeyError, TypeError, OverflowError):
        # Fixed reason codes, never raw exceptions, source payloads or coordinates.
        result.update(status="REJECT_INPUT", reasons=["INVALID_INPUT_OR_POLICY"], nextCursor=None,
                      remainingStopsDiagnostic=None, progressUsableForDemo=False)
        return result
