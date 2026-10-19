"""MIN-56 one bounded public-API field session; no phone GPS collection.

Fixed reviewed scope: route 130/0 and reviewed origin stop 47009 or 17011.
No credentials in arguments, automatic retries, or continuous service.
"""
import argparse
from datetime import datetime, timedelta, timezone
import json
import math
from pathlib import Path
import subprocess
import sys
import time

HERE = Path(__file__).resolve().parent
JOBS = (("location-130-0", "location", ("routeNo=130", "suptNo=0")),
        ("arrival-47009", "arrival", ("bstaSrvcId=47009",)))
REVIEWED_ARRIVAL_STOPS = (47009, 17011)


def session_jobs(arrival_stop_id):
    if type(arrival_stop_id) is not int or arrival_stop_id not in REVIEWED_ARRIVAL_STOPS:
        raise ValueError("UNREVIEWED_ARRIVAL_STOP")
    return (JOBS[0], (f"arrival-{arrival_stop_id}", "arrival", (f"bstaSrvcId={arrival_stop_id}",)))


def plan(start, end, interval, arrival_stop_id=47009):
    jobs = session_jobs(arrival_stop_id)
    start, end = datetime.fromisoformat(start), datetime.fromisoformat(end)
    if start.tzinfo is None or end.tzinfo is None:
        raise ValueError("TIMEZONE_REQUIRED")
    seconds = (end-start).total_seconds()
    if not 0 < seconds <= 90*60 or not 60 <= interval <= 300:
        raise ValueError("Use a positive window <=90 minutes and interval 60..300 seconds")
    slots = math.ceil(seconds/interval)
    return {"issue": "MIN-56", "sourceMode": "LIVE", "status": "READY",
            "requestedStartAt": start.isoformat(), "requestedEndAt": end.isoformat(),
            "intervalSeconds": interval, "maximumExternalRequests": slots*len(jobs),
            "arrivalStopId": arrival_stop_id,
            "plannedSlots": slots, "completedSlots": 0, "skippedSlots": 0,
            "automaticRetries": 0, "userGpsCollected": False,
            "scope": f"Public Jinju 130/0; origin arrival {arrival_stop_id}. Support variants excluded after preflight; source observation time/accuracy unverified.",
            "attempts": [], "finishedAt": None}


def collect_slot(output, slot, manifest, end):
    for name, kind, params in session_jobs(manifest.get("arrivalStopId", 47009)):
        if datetime.now(timezone.utc) >= end:
            return "WINDOW_ENDED"
        target = output / f"{slot+1:03d}-{name}.json"
        command = [sys.executable, "-B", str(HERE / "jinju_probe.py"), kind, "--output", str(target)]
        for parameter in params:
            command += ["--param", parameter]
        attempt = {"slot": slot+1, "job": name, "requestStartedAt": datetime.now(timezone.utc).isoformat()}
        try:
            result = subprocess.run(command, capture_output=True, timeout=30)
            category = "PROBE_SUCCEEDED" if result.returncode == 0 else "PROBE_FAILED"
        except subprocess.TimeoutExpired:
            category = "PROBE_PROCESS_TIMEOUT"
        except OSError:
            category = "PROBE_PROCESS_ERROR"
        # Never retain subprocess messages, exception details, or credential URLs.
        attempt.update(result=category, finishedAt=datetime.now(timezone.utc).isoformat(),
                       fixture=target.name if target.is_file() else None)
        manifest["attempts"].append(attempt)
        print(f"Slot {slot+1} {name}: {category}", flush=True)
        if category != "PROBE_SUCCEEDED":
            return "EARLY_FAILURE_NO_RETRY"
    manifest["completedSlots"] += 1
    return "SLOT_COMPLETE"


def collect(output, manifest):
    start = datetime.fromisoformat(manifest["requestedStartAt"])
    end = datetime.fromisoformat(manifest["requestedEndAt"])
    output.mkdir(parents=True, exist_ok=False)

    def save():
        temporary = output / "manifest.tmp"
        temporary.write_text(json.dumps(manifest, ensure_ascii=False, indent=2)+"\n", encoding="utf-8")
        temporary.replace(output / "manifest.json")

    manifest["status"] = "WAITING_FOR_WINDOW"
    save()
    print(f"Waiting for {start.isoformat()}; hard stop {end.isoformat()}", flush=True)
    try:
        for slot in range(manifest["plannedSlots"]):
            target_time = start + timedelta(seconds=slot*manifest["intervalSeconds"])
            while datetime.now(timezone.utc) < target_time:
                time.sleep(max(0, min(30, (target_time-datetime.now(timezone.utc)).total_seconds())))
            current = datetime.now(timezone.utc)
            if current >= end:
                break
            if current >= target_time+timedelta(seconds=manifest["intervalSeconds"]):
                manifest["skippedSlots"] += 1  # No catch-up burst after a delayed start or sleep.
                continue
            manifest["status"] = "COLLECTING"
            category = collect_slot(output, slot, manifest, end)
            save()
            if category == "EARLY_FAILURE_NO_RETRY":
                manifest["status"] = category
                return 1
            if category == "WINDOW_ENDED":
                break
        manifest["status"] = "WINDOW_FINISHED"
        return 0
    except KeyboardInterrupt:
        manifest["status"] = "USER_STOPPED"
        return 130
    finally:
        manifest["finishedAt"] = datetime.now(timezone.utc).isoformat()
        save()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--start-at", required=True)
    parser.add_argument("--end-at", required=True)
    parser.add_argument("--interval", type=int, default=60)
    parser.add_argument("--arrival-stop-id", type=int, choices=REVIEWED_ARRIVAL_STOPS, default=47009)
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--plan-only", action="store_true")
    args = parser.parse_args()
    try:
        manifest = plan(args.start_at, args.end_at, args.interval, args.arrival_stop_id)
        if args.plan_only:
            print(json.dumps(manifest, ensure_ascii=False, indent=2))
        else:
            if args.output_dir.exists():
                parser.error("Session directory exists; choose a new path")
            sys.exit(collect(args.output_dir.resolve(), manifest))
    except ValueError as error:
        parser.error(str(error))
