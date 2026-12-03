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

test('reachableStops 는 탑승지 뒤 정류장만 가까운 순서로 모은다', () => {
  const result = reachableStops(candidates);
  assert.deepEqual(result.map(item => item.name), ['서쪽', '중앙', '종점']);
  assert.equal(result[0].stopsAway, 1);
  assert.equal(result[2].stopsAway, 2);
  assert.equal(result[0].routeCount, 1);
});

test('reachableStops 는 여러 노선이 가는 정류장의 노선 수를 센다', () => {
  const shared: CandidateRoute[] = [
    { bus: bus('A', 'A1'), stops: [stop('A1', 1, 'S1', '출발'), stop('A2', 2, 'S2', '같은곳')] },
    { bus: bus('B', 'B1'), stops: [stop('B1', 1, 'S1', '출발'), stop('B2', 2, 'S2', '같은곳')] },
  ];
  const result = reachableStops(shared);
  assert.deepEqual(result, [{ stopId: 'S2', name: '같은곳', stopsAway: 1, routeCount: 2 }]);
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
