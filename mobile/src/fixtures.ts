import type { components } from './api.generated';

type Schema = components['schemas'];
export type Scenario = 'normal' | 'zero' | 'four' | 'five' | 'loading' | 'empty' | 'error' | 'offline' | 'uncertain' | 'stale' | 'unknownRoute' | 'unknownBoarding';
export const scenarios: Record<Scenario, string> = {
  normal: '정상', zero: '평가 0건', four: '평가 4건', five: '평가 5건',
  loading: '로딩', empty: '빈 목록', error: 'API 실패', offline: '오프라인',
  uncertain: '차량 불확실', stale: '오래된 정보', unknownRoute: '방향 미확인', unknownBoarding: '탑승 위치 미확인',
};
// OpenAPI RouteStops normal example. Source mode is explicitly changed to DEMO.
export const route: Schema['RouteStops'] = {
  routeId: '12', routeNo: '100', direction: { code: '0', label: '진주역 방면' }, sourceMode: 'DEMO',
  stops: [
    { routeStopId: '5501', sequence: 14, stopId: '1024', name: '경상국립대학교', location: null },
    { routeStopId: '5502', sequence: 15, stopId: '1031', name: '가좌동', location: null },
    { routeStopId: '5530', sequence: 43, stopId: '1024', name: '경상국립대학교', location: null },
  ],
};
export const reasons: Schema['RatingReason'][] = [{ code: 'OTHER', label: '기타', allowsText: true }];
export function arrivals(scenario: Scenario): Schema['StopArrivals'] {
  const count = scenario === 'zero' ? 0 : scenario === 'four' ? 4 : 5;
  const uncertain = scenario === 'uncertain';
  return {
    stop: { stopId: '1024', name: '경상국립대학교', location: null, distanceM: null },
    meta: {
      sourceMode: 'DEMO', freshnessState: scenario === 'stale' ? 'STALE' : 'UNKNOWN',
      observedAt: scenario === 'stale' ? '2026-10-07T08:52:00+09:00' : null, fetchedAt: '2026-10-07T09:00:07+09:00',
      notices: scenario === 'stale' ? ['STALE_DATA'] : uncertain ? ['VEHICLE_UNCERTAIN'] : [],
    },
    arrivals: scenario === 'empty' ? [] : [
      {
        routeId: '12', routeNo: '100', direction: scenario === 'unknownRoute' ? null : route.direction,
        boardingRouteStopId: scenario === 'unknownRoute' || scenario === 'unknownBoarding' ? null : '5501',
        etaSeconds: null, remainingStops: null,
        vehicle: uncertain ? null : { vehicleId: '88', vehicleNo: '경남71자1234' },
        vehicleMatch: uncertain ? 'UNCERTAIN' : 'CONFIRMED',
        ratingSummary: uncertain ? null : {
          vehicleId: '88', routeId: '12', displayState: count === 0 ? 'NO_RATINGS' : count < 5 ? 'INSUFFICIENT' : 'PUBLISHED',
          publicCount: count, score: count < 5 ? null : 4.3, minimumCount: 5, windowDays: 30,
        },
      },
      {
        routeId: '12', routeNo: '100', direction: scenario === 'unknownRoute' ? null : route.direction,
        boardingRouteStopId: scenario === 'unknownRoute' || scenario === 'unknownBoarding' ? null : '5501',
        etaSeconds: null, remainingStops: null, vehicle: null, vehicleMatch: 'UNCERTAIN', ratingSummary: null,
      },
    ],
  };
}

export function summaryLabel(summary: Schema['RatingSummary'] | null): string {
  if (!summary) return '차량을 확인하지 못했어요';
  if (summary.displayState === 'NO_RATINGS') return '아직 평가가 없어요';
  if (summary.displayState !== 'PUBLISHED' || summary.publicCount < 5 || summary.score === null)
    return `평가가 부족해요 · ${summary.publicCount}/5건`;
  return `시연 점수 ${summary.score.toFixed(1)} · ${summary.publicCount}건`;
}

// Only resolved occurrences can populate a selectable route/direction menu.
export function arrivalDirections(data: Schema['StopArrivals']) {
  return [...new Map(data.arrivals.flatMap(bus => {
    if (!bus.direction || !bus.boardingRouteStopId) return [];
    const key = JSON.stringify([bus.routeId, bus.direction.code]);
    return [[key, { key, routeNo: bus.routeNo, label: bus.direction.label ?? '방향 이름 확인 불가' }] as const];
  })).values()];
}

export function boardingOccurrence(bus: Schema['Arrival'] | undefined) {
  if (!bus || bus.routeId !== route.routeId || bus.direction?.code !== route.direction.code) return undefined;
  return route.stops.find(stop => stop.routeStopId === bus.boardingRouteStopId);
}
