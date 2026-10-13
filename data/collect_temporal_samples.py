"""MIN-43 bounded collection using the reviewed, single-request probes.

No daemon, automatic retries, credentials in arguments, or original overwrite.
"""
import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import subprocess
import sys
import time

HERE = Path(__file__).resolve().parent
JOBS = (
    ("jinju-location", "jinju_probe.py", "location", ("routeNo=120", "suptNo=0")),
    ("jinju-arrival", "jinju_probe.py", "arrival", ("bstaSrvcId=35006",)),
    ("tago-location", "tago_probe.py", "location", ("cityCode=38030", "routeId=JJB381012010")),
    ("tago-arrival", "tago_probe.py", "arrival", ("cityCode=38030", "nodeId=JJB381235006")),
)


def now():
    return datetime.now(timezone.utc).isoformat()


def collect(output, rounds, interval, provider="both"):
    jobs = [job for job in JOBS if provider == "both" or job[0].startswith(provider + "-")]
    if not jobs:
        raise ValueError("Unknown provider")
    # A session directory must be new. Even a failed run is retained for audit.
    output.mkdir(parents=True, exist_ok=False)
    manifest = {"issue": "MIN-43", "sourceMode": "LIVE", "startedAt": now(),
                "plannedRounds": rounds, "intervalSeconds": interval,
                "providerScope": provider, "maximumExternalRequests": rounds * len(jobs), "automaticRetries": 0,
                "scope": "Selected 120 route and cityhall stop; no city-wide or source freshness inference",
                "attempts": [], "completedRounds": 0, "finishedAt": None}
    try:
        for index in range(rounds):
            for name, script, kind, params in jobs:
                filename = f"{index + 1:02d}-{name}.json"
                command = [sys.executable, "-B", str(HERE / script), kind, "--output", str(output / filename)]
                for parameter in params:
                    command += ["--param", parameter]
                started = now()
                timer = time.monotonic()
                try:
                    result = subprocess.run(command, capture_output=True, timeout=30)
                    return_code = result.returncode
                    # Do not retain subprocess output/URLs or exception messages.
                    category = "PROBE_SUCCEEDED" if return_code == 0 else "PROBE_FAILED"
                except subprocess.TimeoutExpired:
                    return_code, category = None, "PROBE_PROCESS_TIMEOUT"
                manifest["attempts"].append({"round": index + 1, "job": name, "startedAt": started,
                    "finishedAt": now(), "processElapsedSeconds": round(time.monotonic() - timer, 6),
                    "returnCode": return_code, "result": category,
                    "fixture": filename if (output / filename).is_file() else None})
                print(f"Round {index + 1}/{rounds} {name}: {category}", flush=True)
                # Stop after any failure: no repeated authentication/network failure traffic.
                if category != "PROBE_SUCCEEDED":
                    return 1
            manifest["completedRounds"] += 1
            if index + 1 < rounds:
                time.sleep(interval)
        return 0
    finally:
        manifest["finishedAt"] = now()
        with (output / "manifest.json").open("x", encoding="utf-8", newline="\n") as stream:
            json.dump(manifest, stream, ensure_ascii=False, indent=2)
            stream.write("\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--rounds", type=int, default=1)
    parser.add_argument("--interval", type=float, default=30)
    parser.add_argument("--provider", choices=("both", "jinju", "tago"), default="both")
    args = parser.parse_args()
    if not 1 <= args.rounds <= 12 or not 10 <= args.interval <= 300:
        parser.error("Use 1..12 rounds and a 10..300 second interval")
    if args.output_dir.exists():
        parser.error("Session directory already exists; choose a new path")
    return collect(args.output_dir.resolve(), args.rounds, args.interval, args.provider)


if __name__ == "__main__":
    sys.exit(main())
