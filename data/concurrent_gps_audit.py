"""MIN-48 consented GPS in stdin; only derived diagnostics leave this process.

No network, location service, personal coordinate/time persistence, or identity assignment.
"""
import hashlib
import json
import math
from datetime import datetime
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]


def coordinates(point):
    if (not isinstance(point, (list, tuple)) or len(point) != 2
            or any(type(v) not in (int, float) for v in point)
            or not -90 <= point[0] <= 90 or not -180 <= point[1] <= 180):
        # Range comparisons reject NaN/infinity as well as impossible positions.
        raise ValueError('INVALID_COORDINATES')
    return point


def distance(a, b):
    lat1, lon1, lat2, lon2 = map(math.radians, (*coordinates(a), *coordinates(b)))
    h = math.sin((lat2-lat1)/2)**2 + math.cos(lat1)*math.cos(lat2)*math.sin((lon2-lon1)/2)**2
    return 6371000*2*math.asin(min(1, math.sqrt(h)))


def rows(d, route, variant):
    if d.get('parameters') != {'routeNo': route, 'suptNo': variant}:
        raise ValueError('WRONG_ROUTE_SCOPE')
    if d.get('httpStatus') != 200 or str(d.get('response', {}).get('resultCode')) != '200':
        return []
    groups = d['response'].get('busLoc', []) or []
    groups = [groups] if isinstance(groups, dict) else groups
    result = []
    for group in groups:
        if str(group.get('routeNo')) != route or str(group.get('suptNo')) != variant:
            raise ValueError('RESPONSE_ROUTE_MISMATCH')
        buses = group.get('bus', []) or []
        result += buses if isinstance(buses, list) else [buses]
    return result


def analyze(packet):
    t = datetime.fromisoformat(packet['gpsTime'])
    if t.tzinfo is None:
        raise ValueError('TIMEZONE_REQUIRED')
    point = coordinates(packet['coordinates'])
    vehicles, hashes, positions = [], {}, {}
    for vehicle in packet['vehicles']:
        route, variant, suffix = vehicle['routeNo'], vehicle['suptNo'], vehicle['suffix']
        source = (ROOT / vehicle['sourceDirectory']).resolve()
        if not source.is_relative_to(ROOT/'data'/'fixtures'):
            raise ValueError('SOURCE_OUTSIDE_FIXTURES')
        frames = []
        for path in source.glob(f'*-location-{route}-{variant}.json'):
            text = path.read_text(encoding='utf-8')
            d = json.loads(text)
            delta = (datetime.fromisoformat(d['fetchedAt'])-t).total_seconds()
            frames.append((delta, path, d, text))
        before = [f for f in frames if f[0] <= 0]
        after = [f for f in frames if f[0] > 0]
        selected = ([('before', max(before, key=lambda f:f[0]))] if before else []) + ([('after', min(after,key=lambda f:f[0]))] if after else [])
        comparisons = []
        for side, (delta, path, d, text) in selected:
            candidates = [r for r in rows(d, route, variant) if str(r.get('vhno')) == suffix]
            relative = path.relative_to(ROOT).as_posix()
            hashes[relative] = hashlib.sha256(text.encode()).hexdigest()
            item = dict(side=side, receiptOffsetSeconds=round(delta,3), suffixMatches=len(candidates), source=relative)
            if len(candidates) == 1:
                row = candidates[0]
                try:
                    if any(isinstance(row[k], bool) for k in ('lttd', 'lgtd')):
                        raise ValueError('INVALID_COORDINATES')
                    buspoint = coordinates((float(row['lttd']), float(row['lgtd'])))
                except (KeyError, TypeError, ValueError, OverflowError):
                    raise ValueError('INVALID_COORDINATES') from None
                item.update(distanceToReportedGpsM=round(distance(point,buspoint),3),
                            sourceStopId=row.get('pasgBstaSrvcId'), sourceDirectionLabel=row.get('drctNm'))
                positions.setdefault(side, []).append(buspoint)
            comparisons.append(item)
        vehicles.append(dict(routeNo=route, suptNo=variant, reportedPlateSuffix=suffix,
                             comparisons=comparisons, hasBothReceiptSides=bool(before and after)))
    separation = {side:round(distance(points[0],points[1]),3) for side,points in positions.items()
                  if len(points)==2 and all(v['hasBothReceiptSides'] for v in vehicles)}
    return dict(issue='MIN-48', date='2026-10-17 Asia/Seoul', scene=packet['scene'],
                reportedCoPresence=packet['coPresent'], timeUpdatingUserConfirmed=packet['timeUpdating'],
                reportedFrontToBack=packet['frontToBack'], horizontalAccuracyEstimateM=packet['hAcc'],
                verticalAccuracyEstimateM=packet['vAcc'], vehicles=vehicles,
                sourceVehicleSeparationM=separation, sourceHashesUtf8Lf=hashes,
                decision='HOLD', publicEligible=False, sourceObservedAtVerified=False,
                sourceAccuracyVerified=False, personalCoordinatesPersisted=False,
                personalGpsTimePersisted=False, additionalRides=0,
                limitations=['Receipt brackets are asynchronous, not simultaneous vehicle measurements',
                             'Plate suffix and physical order are user reports, not vehicle photo verification',
                             'Phone accuracy is an estimate, not surveyed true error',
                             'No production distance/time/accuracy thresholds or nearest-vehicle identity assignment'])


def verify_saved(report, root=ROOT):
    if report['publicEligible'] or report['operatingThresholdsEstablished']:
        raise ValueError('UNSUPPORTED_PROMOTION')
    for scene in report['scenes']:
        if scene['decision'] != 'HOLD' or scene['personalCoordinatesPersisted'] or scene['personalGpsTimePersisted']:
            raise ValueError('UNSAFE_FIELD_REPORT')
        for name, digest in scene['sourceHashesUtf8Lf'].items():
            path=(root/name).resolve()
            if not path.is_relative_to(root.resolve()) or hashlib.sha256(path.read_text(encoding='utf-8').encode()).hexdigest()!=digest:
                raise ValueError('SOURCE_HASH_MISMATCH')
    from collections import Counter
    for collection in report['collections']:
        folder=root/collection['sourceDirectory']
        manifest=json.loads((folder/'manifest.json').read_text(encoding='utf-8'))
        if not manifest['finishedAt'] or manifest['status']!=collection['status']:
            raise ValueError('COLLECTION_NOT_FINAL')
        attempts=manifest['attempts']
        if len(attempts)!=collection['attempts'] or dict(Counter(a['result'] for a in attempts))!=collection['resultCounts']:
            raise ValueError('COLLECTION_COUNTS_MISMATCH')
        names=[a['fixture'] for a in attempts if a.get('fixture')]
        if len(set(names))!=len(names) or set(names)!={p.name for p in folder.glob('*.json') if p.name!='manifest.json'}:
            raise ValueError('UNLOGGED_OR_DUPLICATED_SOURCE')
    return True


if __name__ == '__main__':
    print(json.dumps(analyze(json.load(sys.stdin)),ensure_ascii=False,indent=2,allow_nan=False))
