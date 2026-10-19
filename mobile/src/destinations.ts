import fixture from './min44-destinations.json';
import type { components } from './api.generated';

export type RouteStops = components['schemas']['RouteStops'];
export type RouteStop = RouteStops['stops'][number];
// These derived DEMO IDs must never be sent as real server IDs.
export const staticRoutes: RouteStops[] = fixture.routeStopsResponses.map(route => {
  if (route.sourceMode !== 'DEMO') throw new Error('Static destination fixtures must be DEMO');
  return { ...route, sourceMode: 'DEMO' };
});
export const routeKey = (route: RouteStops) => JSON.stringify([route.routeId, route.direction.code]);
export function routeLabel(route: RouteStops) {
  return `${route.routeNo}번 · ${route.direction.label ?? '방향 이름 확인 불가'} · 방향 코드 ${route.direction.code} · ${route.stops[0]?.name ?? '?'} → ${route.stops.at(-1)?.name ?? '?'}`;
}
export function findStops(routes: RouteStops[], query: string) {
  const text = query.trim();
  return routes.flatMap(route => route.stops.filter(stop => stop.name.includes(text)).map(stop => ({ route, stop })));
}
export function destinationError(route: RouteStops, boardingId: string, destinationRoute: RouteStops, destinationId: string): string | null {
  if (routeKey(route) !== routeKey(destinationRoute)) return '선택한 노선·방향 밖의 정류장이에요. 다른 노선이나 방향을 선택해주세요';
  const boarding = route.stops.find(stop => stop.routeStopId === boardingId);
  const destination = route.stops.find(stop => stop.routeStopId === destinationId);
  if (!boarding || !destination || destination.sequence <= boarding.sequence) return '탑승 위치 이후에 지나는 정류장을 선택해주세요';
  return null;
}
export function laterStops(route: RouteStops, boardingId: string) {
  const boarding = route.stops.find(stop => stop.routeStopId === boardingId);
  return boarding ? route.stops.filter(stop => stop.sequence > boarding.sequence) : [];
}
