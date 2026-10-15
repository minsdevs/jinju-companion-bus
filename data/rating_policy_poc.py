"""MIN-60 offline rating-ledger reference; not a server or eligibility authority."""
from collections import Counter, defaultdict
from datetime import datetime, timedelta, timezone
from decimal import Decimal, ROUND_HALF_UP
import math

POLICY_VERSION = "weighted-halflife7-min5-30d-v1"
MINIMUM_COUNT = 5
WINDOW_DAYS = 30


def instant(value):
    if not isinstance(value, str):
        raise ValueError("INVALID_TIMESTAMP")
    result = datetime.fromisoformat(value)
    if result.utcoffset() is None:
        raise ValueError("TIMESTAMP_REQUIRES_TIMEZONE")
    return result.astimezone(timezone.utc)


def identity(value):
    if not isinstance(value, str) or not value or value.strip() != value or any(ord(c) < 32 for c in value):
        raise ValueError("INVALID_ID")
    return value


def weighted_mean(score_ages, half_life_days=7):
    """Return unrounded double and HALF_UP decimal string, including small samples."""
    if type(half_life_days) not in (float, int) or not math.isfinite(half_life_days) or half_life_days <= 0:
        raise ValueError("INVALID_HALF_LIFE")
    pairs = list(score_ages)
    if not pairs:
        return None, None
    weights = []
    scores = []
    for score, age in pairs:
        if type(score) is not int or not 1 <= score <= 5:
            raise ValueError("INVALID_SCORE")
        if type(age) not in (float, int) or not math.isfinite(age) or age < 0:
            raise ValueError("INVALID_AGE")
        weights.append(2 ** (-age / half_life_days))
        scores.append(score)
    total = math.fsum(weights)
    if total == 0:
        raise ValueError("WEIGHTS_UNDERFLOW")
    raw = math.fsum(s * w for s, w in zip(scores, weights)) / total
    return raw, str(Decimal(str(raw)).quantize(Decimal("0.1"), rounding=ROUND_HALF_UP))


def project(row):
    if not isinstance(row, dict):
        raise ValueError("INVALID_RECORD")
    result = {k: identity(row[k]) for k in ("rideId", "routeId", "vehicleId")}
    if type(row["score"]) is not int or not 1 <= row["score"] <= 5:
        raise ValueError("INVALID_SCORE")
    if type(row["publicEligible"]) is not bool or row["sourceMode"] not in ("LIVE", "DEMO"):
        raise ValueError("INVALID_ELIGIBILITY")
    if row["verificationResult"] not in ("CONFIRMED", "UNCERTAIN", "UNMATCHED"):
        raise ValueError("INVALID_VERIFICATION")
    if row["rideStatus"] not in ("SELECTED", "RIDING", "COMPLETED", "CANCELLED", "EXPIRED"):
        raise ValueError("INVALID_RIDE_STATUS")
    result.update(score=row["score"], createdAt=instant(row["createdAt"]).isoformat(),
        publicEligible=row["publicEligible"], sourceMode=row["sourceMode"],
        verificationResult=row["verificationResult"], rideStatus=row["rideStatus"])
    return result


def aggregate(rows, now, route_id, vehicle_id, half_life_days=7):
    """Filter persisted-row examples; never infer public eligibility from GPS.

    Report counts belong to this offline input only. LIVE in a synthetic row
    simulates the filter and does not establish an actual verified vehicle.
    """
    clock = instant(now)
    route_id, vehicle_id = identity(route_id), identity(vehicle_id)
    if not isinstance(rows, list):
        raise ValueError("ROWS_MUST_BE_LIST")
    # Validate comparison policy even for empty/insufficient inputs.
    weighted_mean([], half_life_days)
    groups, excluded, accepted = defaultdict(list), Counter(), []
    for row in rows:
        try:
            value = project(row)
            groups[value["rideId"]].append(value)
        except (KeyError, TypeError, ValueError, OverflowError):
            excluded["INVALID_RECORD"] += 1
    for key in sorted(groups):
        group = groups[key]
        first = group[0]
        if any(other != first for other in group[1:]):
            excluded["CONFLICTING_DUPLICATE_RIDE"] += len(group)
            continue
        excluded["DUPLICATE_RETRY"] += len(group) - 1
        created = instant(first["createdAt"])
        reason = ("OTHER_ROUTE" if first["routeId"] != route_id else
            "OTHER_VEHICLE" if first["vehicleId"] != vehicle_id else
            "DEMO_DATA" if first["sourceMode"] != "LIVE" else
            "RIDE_NOT_COMPLETED" if first["rideStatus"] != "COMPLETED" else
            "VEHICLE_NOT_CONFIRMED" if first["verificationResult"] != "CONFIRMED" else
            "PUBLIC_INELIGIBLE" if not first["publicEligible"] else
            "FUTURE_RATING" if created > clock else
            "OUTSIDE_30_DAYS" if created < clock - timedelta(days=WINDOW_DAYS) else None)
        if reason:
            excluded[reason] += 1
            continue
        elapsed = clock - created
        # Same millisecond precision as the inspected Backend weightedScore.
        millis = elapsed.days * 86400000 + elapsed.seconds * 1000 + elapsed.microseconds // 1000
        accepted.append((first["score"], millis / 86400000))
    count = len(accepted)
    state = "NO_RATINGS" if count == 0 else "INSUFFICIENT" if count < MINIMUM_COUNT else "PUBLISHED"
    raw, rounded = weighted_mean(accepted, half_life_days)
    summary = {"vehicleId": vehicle_id, "routeId": route_id, "displayState": state,
        "publicCount": count, "score": float(rounded) if state == "PUBLISHED" else None,
        "minimumCount": MINIMUM_COUNT, "windowDays": WINDOW_DAYS}
    return {"summary": summary, "policyVersion": POLICY_VERSION if half_life_days == 7 else "COMPARISON_ONLY_HALFLIFE_14" if half_life_days == 14 else "COMPARISON_ONLY",
        "halfLifeDays": half_life_days, "inputRows": len(rows),
        "excludedCounts": {k: v for k, v in sorted(excluded.items()) if v},
        "diagnosticsOnly": {"unroundedWeightedMean": raw,
            "roundedCalculation": rounded, "simpleMean": math.fsum(s for s, _ in accepted) / count if count else None},
        "productionWritePerformed": False}
