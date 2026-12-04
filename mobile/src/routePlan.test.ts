import assert from 'node:assert/strict';
import test from 'node:test';
import { busesToDestination, reachableStops, type CandidateRoute } from './routePlan';

const stop = (routeStopId: string, sequence: number, stopId: string, name: string) =>
  ({ routeStopId, sequence, stopId, name, location: null });
const bus = (routeId: string, boardingRouteStopId: string) =>
  ({ routeId, routeNo: routeId, direction: { code: '1', label: null }, boardingRouteStopId } as CandidateRoute['bus']);

const candidates: CandidateRoute[] = [
  {
    bus: bus('A', 'A1'),
    stops: [stop('A1', 1, 'S1', '출발'), stop('A2', 2, 'S2', '중앙'), stop('A3', 3, 'S3', '종점')],
  },
  {
    bus: bus('B', 'B4'),
    stops: [stop('B1', 1, 'S9', '다른곳'), stop('B4', 2, 'S1', '출발'), stop('B5', 3, 'S4', '서쪽')],
  },
  { bus: bus('C', null as unknown as string), stops: [stop('C1', 1, 'S1', '출발')] },
];

test('reachableStops 는 걸어갈 거리(1정거장)를 뒤로 보내고 탈 수 있는 곳을 먼저 보여 준다', () => {
  const result = reachableStops(candidates);
  assert.deepEqual(result.map(item => item.name), ['종점', '서쪽', '중앙']);
  assert.equal(result[0].stopsAway, 2);
  assert.equal(result[0].walkable, false);
  assert.deepEqual(result.slice(1).map(item => item.walkable), [true, true]);
  assert.equal(result[0].routeCount, 1);
});

test('reachableStops 는 여러 노선이 가는 정류장의 노선 수를 센다', () => {
  const shared: CandidateRoute[] = [
    { bus: bus('A', 'A1'), stops: [stop('A1', 1, 'S1', '출발'), stop('A2', 2, 'S2', '같은곳')] },
    { bus: bus('B', 'B1'), stops: [stop('B1', 1, 'S1', '출발'), stop('B2', 2, 'S2', '같은곳')] },
  ];
  const result = reachableStops(shared);
  assert.deepEqual(result.map(item => [item.stopId, item.routeCount, item.walkable]), [['S2', 2, true]]);
});

test('busesToDestination 은 도착지가 뒤에 있는 후보만 남긴다', () => {
  const toJungang = busesToDestination(candidates, 'S2');
  assert.deepEqual(toJungang.map(item => item.bus.routeId), ['A']);
  assert.equal(toJungang[0].destinationRouteStopId, 'A2');

  assert.deepEqual(busesToDestination(candidates, 'S9'), []);
  assert.deepEqual(busesToDestination(candidates, 'S1'), []);
});

test('reachableStops 는 탑승지가 없는 후보를 무시한다', () => {
  const broken: CandidateRoute[] = [{ bus: bus('C', '없음'), stops: [stop('C1', 1, 'S1', '출발')] }];
  assert.deepEqual(reachableStops(broken), []);
});

test('groupStopsByName 은 같은 이름을 한 항목으로 묶고 순서를 유지한다', async () => {
  const { groupStopsByName } = await import('./routePlan');
  const groups = groupStopsByName([
    { stopId: 'a', name: '경상국립대 정문' },
    { stopId: 'b', name: '중앙시장' },
    { stopId: 'c', name: '경상국립대 정문' },
  ]);
  assert.deepEqual(groups, [
    { name: '경상국립대 정문', stopIds: ['a', 'c'] },
    { name: '중앙시장', stopIds: ['b'] },
  ]);
});

test('빨리 오는 버스가 있는 도착지를 먼저 보여 준다', () => {
  const soon = (routeId: string, etaSeconds: number | null): CandidateRoute => ({
    bus: { ...bus(routeId, `${routeId}1`), etaSeconds } as CandidateRoute['bus'],
    stops: [stop(`${routeId}1`, 1, 'S1', '출발'), stop(`${routeId}2`, 2, `${routeId}-far`, `${routeId} 도착`), stop(`${routeId}3`, 3, `${routeId}-vfar`, `${routeId} 먼곳`)],
  });
  const ranked = reachableStops([soon('A', 900), soon('B', 120), soon('C', null)]);
  // 1정거장(A-far 등)은 걸어갈 수 있어 뒤로, 2정거장은 버스 후보가 빨리 오는 순서(A 900초 vs B 120초 vs C 모름)
  assert.deepEqual(ranked.filter(item => !item.walkable).map(item => item.name), ['B 먼곳', 'A 먼곳', 'C 먼곳']);
  assert.equal(ranked.find(item => item.name === 'B 먼곳')?.soonestSeconds, 120);
});

test('distanceMeters 는 좌표 사이 거리를 m로 계산한다', async () => {
  const { distanceMeters } = await import('./routePlan');
  const a = { lat: 35.1535, lng: 128.0985 };
  const b = { lat: 35.1545, lng: 128.0985 }; // 위도 0.001도 ≈ 111m
  assert.ok(Math.abs(distanceMeters(a, b) - 111) < 3, String(distanceMeters(a, b)));
  assert.equal(Math.round(distanceMeters(a, a)), 0);
});

test('formatDistance 는 1km부터 소수 한 자리 km로 표기한다', async () => {
  const { formatDistance } = await import('./routePlan');
  assert.equal(formatDistance(0), '0m');
  assert.equal(formatDistance(550), '550m');
  assert.equal(formatDistance(999), '999m');
  assert.equal(formatDistance(1000), '1.0km');
  assert.equal(formatDistance(3536), '3.5km');
  assert.equal(formatDistance(10400), '10.4km');
});

test('rideEstimate 는 정류장당 시간으로 탑승 후 소요 시간을 추정한다', async () => {
  const { rideEstimate } = await import('./routePlan');
  // 3정거장 남았는데 180초 → 정류장당 60초, 목적지까지 5정거장이면 300초(5분)
  assert.deepEqual(rideEstimate({ etaSeconds: 180, remainingStops: 3 }, 5), { rideMinutes: 5, totalMinutes: 8 });
  assert.equal(rideEstimate({ etaSeconds: null, remainingStops: 3 }, 5), null);
  assert.equal(rideEstimate({ etaSeconds: 180, remainingStops: 0 }, 5), null);
  assert.equal(rideEstimate({ etaSeconds: 180, remainingStops: 3 }, 0), null);
});
