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
}

/** 탑승 정류장에서 실제로 갈 수 있는 정류장을 가까운 순서로 모은다(같은 거리는 이름 순). */
export function reachableStops(candidates: CandidateRoute[]): ReachableStop[] {
  const found = new Map<string, { name: string; stopsAway: number; routes: Set<string> }>();
  for (const { bus, stops } of candidates) {
    const boarding = stops.find(stop => stop.routeStopId === bus.boardingRouteStopId);
    if (!boarding) continue;
    for (const stop of stops) {
      const away = stop.sequence - boarding.sequence;
      if (away <= 0) continue;
      const entry = found.get(stop.stopId) ?? { name: stop.name, stopsAway: away, routes: new Set<string>() };
      entry.stopsAway = Math.min(entry.stopsAway, away);
      entry.routes.add(bus.routeId);
      found.set(stop.stopId, entry);
    }
  }
  return [...found.entries()]
    .map(([stopId, value]) => ({ stopId, name: value.name, stopsAway: value.stopsAway, routeCount: value.routes.size }))
    .sort((a, b) => a.stopsAway - b.stopsAway || a.name.localeCompare(b.name, 'ko'));
}

/** 탑승 정류장과 도착 정류장을 이어 주는 후보만 남긴다(도착지가 뒤에 있는 노선·방향). */
export function busesToDestination(candidates: CandidateRoute[], destinationStopId: string) {
  return candidates.flatMap(({ bus, stops }) => {
    const boarding = stops.find(stop => stop.routeStopId === bus.boardingRouteStopId);
    const target = boarding ? stops.find(stop => stop.stopId === destinationStopId && stop.sequence > boarding.sequence) : undefined;
    return target ? [{ bus, destinationRouteStopId: target.routeStopId }] : [];
  });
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
