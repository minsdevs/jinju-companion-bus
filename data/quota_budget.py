"""MIN-43 hypothetical call counts; displayed limits are not live balances."""
import math


def calls(seconds, interval, keys):
    if seconds <= 0 or interval <= 0 or type(keys) is not int or keys < 1:
        raise ValueError("Positive window, interval and integer key count required")
    # One call at t=0 per active key, none at the excluded window end.
    return math.ceil(seconds / interval) * keys


def scenario(seconds, interval, users, route_keys, stop_keys, shared):
    if type(users) is not int or users < 1 or not 1 <= route_keys <= users or not 1 <= stop_keys <= users:
        raise ValueError("Key counts must be 1..users")
    location = calls(seconds, interval, route_keys if shared else users)
    arrival = calls(seconds, interval, stop_keys if shared else users)
    per_function = {"jinju-location": location, "jinju-arrival": arrival,
                    "tago-location": location, "tago-arrival": arrival}
    return {"durationSeconds": seconds, "intervalSeconds": interval, "users": users,
            "distinctRouteKeys": route_keys, "distinctStopKeys": stop_keys,
            "sharedCache": shared, "callsByFunction": per_function,
            "totalCallsAllFourFunctions": sum(per_function.values()),
            "jinjuTwoFunctionsCombined": location + arrival,
            "anyFunctionAboveDisplayed10000": any(v > 10000 for v in per_function.values()),
            "allFourFunctionsWithinHypotheticalShared10000": sum(per_function.values()) <= 10000}


def report():
    return {
        "issue": "MIN-43", "sourceMode": "CALCULATED_SCENARIOS",
        "displayedDailyLimitPerFunction": 10000,
        "limitEvidenceDate": "2026-10-07 Asia/Seoul account detail; not rechecked today",
        "actualEnforcementScope": "UNVERIFIED", "todayRemainingQuota": None,
        "assumptions": ["Four functions enabled: Jinju/TAGO location and arrival; deployment may choose fewer",
                        "Active keys remain constant; ideal shared cache and one in-flight fill per exact provider/function/parameters",
                        "Half-open active window, initial call included, static requests/retries/other consumers excluded",
                        "Intervals are workload scenarios, not recommended polling or production TTL values",
                        "24h rows compare hypothetical usage with a displayed daily limit; actual reset time unknown"],
        "scenarios": [dict(name=name, **scenario(hours * 3600, interval, users, routes, stops, shared))
                      for hours in (2, 24) for interval in (5, 10, 15, 30, 60)
                      for name, users, routes, stops, shared in (
                          ("one-user", 1, 1, 1, True),
                          ("four-users-same-keys-shared", 4, 1, 1, True),
                          ("four-users-same-keys-unshared", 4, 1, 1, False),
                          ("four-users-distinct-stops", 4, 1, 4, True),
                          ("four-users-distinct-routes-and-stops", 4, 4, 4, True))]}
