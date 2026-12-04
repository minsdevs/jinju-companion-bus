import type { components } from './api.generated';
type S = components['schemas'];

/** 출발 정류장에 오는 후보 버스와, 그 버스가 지나는 정류장 목록. */
export interface CandidateRoute {
  bus: S['Arrival'];
  stops: S['RouteStops']['stops'];
}

export interface ReachableStop {
  stopId: string;
  name: string;
  /** 탑승 정류장에서 가장 가까운 후보 기준 남은 정거장 수 */
  stopsAway: number;
  /** 이 정류장에 갈 수 있는 버스(노선·방향) 수 */
  routeCount: number;
  /** 이 곳으로 가는 버스 중 가장 빨리 오는 도착 예정(초). 원천이 시간을 안 주면 null */
  soonestSeconds: number | null;
  /** 한 정거장 거리 = 걸어갈 수 있는 곳. 버스를 타지 않으므로 목록 뒤로 보낸다. */
  walkable: boolean;
  /** 도착 정류장 좌표(거리 표시용). 원천에 없으면 null */
  location: { lat: number; lng: number } | null;
}

/** 탑승 정류장에서 실제로 갈 수 있는 정류장을 가까운 순서로 모은다(같은 거리는 이름 순). */
export function reachableStops(candidates: CandidateRoute[]): ReachableStop[] {
  const found = new Map<string, { name: string; stopsAway: number; routes: Set<string>; soonest: number | null; location: { lat: number; lng: number } | null }>();
  for (const { bus, stops } of candidates) {
    const boarding = stops.find(stop => stop.routeStopId === bus.boardingRouteStopId);
    if (!boarding) continue;
    for (const stop of stops) {
      const away = stop.sequence - boarding.sequence;
      if (away <= 0) continue;
      const entry = found.get(stop.stopId) ?? { name: stop.name, stopsAway: away, routes: new Set<string>(), soonest: null, location: stop.location ?? null };
      entry.stopsAway = Math.min(entry.stopsAway, away);
      entry.routes.add(bus.routeId);
      if (bus.etaSeconds !== null && bus.etaSeconds !== undefined) {
        entry.soonest = entry.soonest === null ? bus.etaSeconds : Math.min(entry.soonest, bus.etaSeconds);
      }
      found.set(stop.stopId, entry);
    }
  }
  return [...found.entries()]
    .map(([stopId, value]) => ({
      stopId,
      name: value.name,
      stopsAway: value.stopsAway,
      routeCount: value.routes.size,
      soonestSeconds: value.soonest,
      walkable: value.stopsAway <= 1,
      location: value.location,
    }))
    // 걸어갈 수 있는 곳은 뒤로. 그다음은 지금 탈 수 있는 버스가 빨리 오는 순서, 연결이 많은 순.
    .sort((a, b) => Number(a.walkable) - Number(b.walkable)
      || (a.soonestSeconds ?? Number.MAX_SAFE_INTEGER) - (b.soonestSeconds ?? Number.MAX_SAFE_INTEGER)
      || b.routeCount - a.routeCount
      || a.name.localeCompare(b.name, 'ko'));
}

/** 탑승 정류장과 도착 정류장을 이어 주는 후보만 남긴다(도착지가 뒤에 있는 노선·방향). */
export function busesToDestination(candidates: CandidateRoute[], destinationStopId: string) {
  return candidates.flatMap(({ bus, stops }) => {
    const boarding = stops.find(stop => stop.routeStopId === bus.boardingRouteStopId);
    const target = boarding ? stops.find(stop => stop.stopId === destinationStopId && stop.sequence > boarding.sequence) : undefined;
    return target ? [{ bus, destinationRouteStopId: target.routeStopId, stopsToDest: target.sequence - boarding!.sequence }] : [];
  });
}

/**
 * 지금 이 버스로 내릴 곳까지 가는 데 걸리는 시간을 원천 값으로 추정한다.
 * 버스의 "도착까지 남은 초 ÷ 남은 정류장"으로 정류장당 시간을 구해 목적지까지 정거장 수를 곱한다.
 * 정류장 간격이 구간마다 달라 실제와 차이가 있을 수 있어 '약'으로만 쓴다.
 */
export function rideEstimate(bus: { etaSeconds: number | null; remainingStops: number | null }, stopsToDest: number | null | undefined) {
  if (stopsToDest === null || stopsToDest === undefined || stopsToDest <= 0) return null;
  const seconds = bus.etaSeconds;
  const remaining = bus.remainingStops;
  if (seconds === null || seconds === undefined || !remaining || remaining <= 0) return null;
  const perStop = seconds / remaining;
  const rideSeconds = perStop * stopsToDest;
  return {
    rideMinutes: Math.max(1, Math.ceil(rideSeconds / 60)),
    totalMinutes: Math.max(1, Math.ceil((seconds + rideSeconds) / 60)),
  };
}

export interface StopGroup {
  name: string;
  /** 같은 이름의 실제 정류장들(길 양쪽 등). 도착지를 고르면 이 중 갈 수 있는 쪽만 남는다. */
  stopIds: string[];
}

/** 이름이 같은 정류장을 한 항목으로 묶는다(처음 나온 순서 유지). */
export function groupStopsByName(stops: { stopId: string; name: string }[]): StopGroup[] {
  const grouped = new Map<string, string[]>();
  for (const stop of stops) {
    const list = grouped.get(stop.name) ?? [];
    list.push(stop.stopId);
    grouped.set(stop.name, list);
  }
  return [...grouped.entries()].map(([name, stopIds]) => ({ name, stopIds }));
}

/** 두 좌표 사이 거리(m). 표시용이며 정확도 보정은 하지 않는다. */
export function distanceMeters(from: { lat: number; lng: number }, to: { lat: number; lng: number }): number {
  const R = 6371000;
  const rad = (value: number) => value * Math.PI / 180;
  const dLat = rad(to.lat - from.lat);
  const dLng = rad(to.lng - from.lng);
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(rad(from.lat)) * Math.cos(rad(to.lat)) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(a));
}

/** 사람이 읽는 거리: 1km 미만은 m, 그 이상은 소수 한 자리 km. */
export function formatDistance(meters: number): string {
  if (!Number.isFinite(meters) || meters < 0) return '';
  return meters < 1000 ? `${Math.round(meters)}m` : `${(meters / 1000).toFixed(1)}km`;
}
