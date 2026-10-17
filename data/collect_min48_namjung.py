"""Bounded Namjung 20013 arrivals and discovered route locations.

Discovery is API-visible arrivals, not a complete static service inventory.
"""
import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import subprocess
import sys
import time
from collect_min48_routes import arrival_routes

HERE = Path(__file__).resolve().parent
STOPS = ('20013',)  # User confirmed alighting side from Gaeyang.


def no_data(d):
    return (d.get('httpStatus') == 200 and
            str(d.get('response', {}).get('resultCode')) == '100' and
            d.get('response', {}).get('resultMsg') == '[101] 요청하신 데이터가 존재하지 않습니다.')


def run(output, minutes):
    if not 1 <= minutes <= 60:
        raise ValueError('DURATION_OUT_OF_RANGE')
    from datetime import timedelta
    start = datetime.now(timezone.utc)
    end = start + timedelta(minutes=minutes)
    output.mkdir(parents=True, exist_ok=False)
    known = {('130', '0'), ('120', '0')}
    manifest = dict(issue='MIN-48', status='COLLECTING', startAt=start.isoformat(),
                    endAt=end.isoformat(), arrivalStopIds=list(STOPS), intervalSeconds=60,
                    maximumRequests=1920, maximumRouteKeys=30, attempts=[],
                    automaticRetries=0, userGpsCollected=False, finishedAt=None,
                    coverage='Namjung 20013; all discovered arrival route/variant keys, not exhaustive service inventory')

    def save():
        manifest['routeKeys'] = sorted([list(k) for k in known])
        tmp = output/'manifest.tmp'
        tmp.write_text(json.dumps(manifest, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
        tmp.replace(output/'manifest.json')

    def probe(slot, kind, params, label):
        if datetime.now(timezone.utc) >= end or len(manifest['attempts']) >= 1920:
            raise RuntimeError('WINDOW_OR_BUDGET_END')
        target = output/f'{slot:03d}-{label}.json'
        command = [sys.executable, '-B', str(HERE/'jinju_probe.py'), kind, '--output', str(target)]
        for k, v in params.items():
            command += ['--param', f'{k}={v}']
        a = dict(kind=kind, parameters=params, startedAt=datetime.now(timezone.utc).isoformat())
        try:
            result = subprocess.run(command, capture_output=True, timeout=30)
            d = json.loads(target.read_text(encoding='utf-8')) if target.exists() else {}
            category = 'API_OK' if result.returncode == 0 else ('NO_DATA_RESPONSE' if no_data(d) else 'FAILED_NO_RETRY')
        except (OSError, subprocess.TimeoutExpired, ValueError):
            d, category = {}, 'FAILED_NO_RETRY'
        a.update(result=category, finishedAt=datetime.now(timezone.utc).isoformat(),
                 fixture=target.name if target.exists() else None)
        manifest['attempts'].append(a)
        save()
        if category == 'FAILED_NO_RETRY':
            raise RuntimeError('API_FAILURE_NO_RETRY')
        return d, category

    save()
    try:
        slot = 0
        while datetime.now(timezone.utc) < end:
            tick = time.monotonic()
            slot += 1
            for stop in STOPS:
                d, category = probe(slot, 'arrival', {'bstaSrvcId': stop}, f'arrival-{stop}')
                if category == 'API_OK':
                    known.update(arrival_routes(d, stop, exclude_130=False))
            if len(known) > 30:
                raise RuntimeError('ROUTE_BUDGET_EXCEEDED')
            for route, variant in sorted(known):
                probe(slot, 'location', {'routeNo': route, 'suptNo': variant}, f'location-{route}-{variant}')
            save()
            print(f'Slot {slot}: {len(known)} route keys, {len(manifest["attempts"])} attempts', flush=True)
            time.sleep(min(max(0,60-(time.monotonic()-tick)),max(0,(end-datetime.now(timezone.utc)).total_seconds())))
        manifest['status'] = 'WINDOW_FINISHED'
    except RuntimeError as exc:
        manifest['status'] = str(exc)
    except Exception:
        manifest['status'] = 'LOCAL_ERROR_NO_RETRY'
        raise
    finally:
        manifest['finishedAt'] = datetime.now(timezone.utc).isoformat()
        save()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-dir', type=Path, required=True)
    parser.add_argument('--minutes', type=int, default=60)
    args = parser.parse_args()
    run(args.output_dir.resolve(), args.minutes)
