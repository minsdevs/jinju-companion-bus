"""Bounded supplemental locations for routes observed at stop 47009.

Reads existing arrival captures; never duplicates the running 130/0 collector.
No phone GPS, credentials in arguments, retries, or catch-up bursts.
"""
import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import re
import subprocess
import sys
import time

HERE = Path(__file__).resolve().parent
MAX_ROUTES = 24
MAX_REQUESTS = 1440


def arrival_routes(envelope, stop_id='47009', exclude_130=True):
    if envelope.get('parameters') != {'bstaSrvcId': str(stop_id)}:
        raise ValueError('WRONG_STOP')
    response = envelope.get('response', {})
    if envelope.get('httpStatus') != 200 or str(response.get('resultCode')) != '200':
        raise ValueError('FAILED_SOURCE')
    rows = response.get('bstaArrival', []) or []
    if isinstance(rows, dict):
        rows = [rows]
    found = set()
    for row in rows:
        route, variant = str(row.get('routeNo', '')), str(row.get('suptNo', ''))
        if not re.fullmatch(r'[0-9]{1,5}(?:-[0-9]{1,3})?', route) or not re.fullmatch(r'[0-9]{1,3}', variant):
            raise ValueError('INVALID_ROUTE_KEY')
        if not exclude_130 or (route, variant) != ('130', '0'):
            found.add((route, variant))
    return found


def collect(source, output, end):
    now = datetime.now(timezone.utc)
    if end.tzinfo is None or not 0 < (end-now).total_seconds() <= 3600:
        raise ValueError('WINDOW_MUST_BE_WITHIN_NEXT_HOUR')
    output.mkdir(parents=True, exist_ok=False)
    # Yesterday's actual arrivals seed routes before they reappear today.
    historical = [HERE/'fixtures'/name for name in (
        'min56-20261016-213816-stationary',
        'min56-20261016-220816-stationary-continuation')]
    known = {('122', '0')}  # Reviewed official static route response in photo recheck.
    manifest = dict(issue='MIN-48', status='COLLECTING', startAt=now.isoformat(),
                    endAt=end.isoformat(), intervalSeconds=60, maximumRequests=MAX_REQUESTS,
                    maximumRoutes=MAX_ROUTES, attempts=[], sourceArrivalDirectory=str(source),
                    userGpsCollected=False, automaticRetries=0, finishedAt=None,
                    scope='Supplemental observed route/variant locations; excludes 130/0; not all city routes')

    def save():
        manifest['routeKeys'] = sorted([list(k) for k in known])
        temp = output/'manifest.tmp'
        temp.write_text(json.dumps(manifest, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
        temp.replace(output/'manifest.json')

    seen = set()
    slot = 0
    try:
        while datetime.now(timezone.utc) < end:
            tick = time.monotonic()
            slot += 1
            for folder in historical+[source]:
                for path in sorted(folder.glob('*-arrival-47009.json')):
                    if path in seen:
                        continue
                    try:
                        envelope = json.loads(path.read_text(encoding='utf-8'))
                    except json.JSONDecodeError:
                        continue  # Writer may still be finishing; retry read next slot.
                    known.update(arrival_routes(envelope))
                    seen.add(path)
            if len(known) > MAX_ROUTES:
                manifest['status'] = 'ROUTE_BUDGET_EXCEEDED'
                break
            save()
            for route, variant in sorted(known):
                if datetime.now(timezone.utc) >= end:
                    break
                if len(manifest['attempts']) >= MAX_REQUESTS:
                    manifest['status'] = 'REQUEST_BUDGET_EXHAUSTED'
                    return
                target = output/f'{slot:03d}-location-{route}-{variant}.json'
                attempt = dict(routeNo=route, suptNo=variant, startedAt=datetime.now(timezone.utc).isoformat())
                try:
                    result = subprocess.run([sys.executable, '-B', str(HERE/'jinju_probe.py'),
                        'location', '--param', f'routeNo={route}', '--param', f'suptNo={variant}',
                        '--output', str(target)], capture_output=True, timeout=30)
                    ok = result.returncode == 0
                    empty = False
                    if not ok and target.exists():
                        saved = json.loads(target.read_text(encoding='utf-8'))
                        empty = (saved.get('httpStatus') == 200 and
                                 str(saved.get('response', {}).get('resultCode')) == '100' and
                                 saved.get('response', {}).get('resultMsg') == '[101] 요청하신 데이터가 존재하지 않습니다.')
                        ok = empty
                except (subprocess.TimeoutExpired, OSError):
                    ok = False
                    empty = False
                attempt.update(result='NO_DATA_RESPONSE' if empty else ('API_OK' if ok else 'FAILED_NO_RETRY'),
                               finishedAt=datetime.now(timezone.utc).isoformat(),
                               fixture=target.name if target.exists() else None)
                manifest['attempts'].append(attempt)
                save()
                if not ok:
                    manifest['status'] = 'EARLY_FAILURE_NO_RETRY'
                    return
            print(f'Slot {slot}: {len(known)} route keys; {len(manifest["attempts"])} requests', flush=True)
            delay = min(max(0, 60-(time.monotonic()-tick)), max(0, (end-datetime.now(timezone.utc)).total_seconds()))
            time.sleep(delay)
        if manifest['status'] == 'COLLECTING':
            manifest['status'] = 'WINDOW_FINISHED'
    except Exception:
        manifest['status'] = 'LOCAL_ERROR_NO_RETRY'
        raise
    finally:
        manifest['finishedAt'] = datetime.now(timezone.utc).isoformat()
        save()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source-dir', type=Path, required=True)
    parser.add_argument('--output-dir', type=Path, required=True)
    parser.add_argument('--end-at', required=True)
    args = parser.parse_args()
    collect(args.source_dir.resolve(), args.output_dir.resolve(), datetime.fromisoformat(args.end_at))
