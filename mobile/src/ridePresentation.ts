import type { components } from './api.generated';
type S = components['schemas'];
export function rideProgress(ride: S['Ride'], route: S['RouteStops'] | null, responseConfirmed: boolean) {
  const progress = ride.progress;
  const trustedRoute = route?.routeId === ride.route.routeId && route.direction.code === ride.route.direction.code && route.sourceMode === ride.sourceMode ? route : null;
  const fresh = responseConfirmed && ride.status === 'RIDING' && progress?.meta.sourceMode === ride.sourceMode && progress.meta.freshnessState === 'FRESH';
  const current = fresh && Number.isInteger(progress?.currentSequence) ? trustedRoute?.stops.find(stop => stop.sequence === progress!.currentSequence) ?? null : null;
  const remaining = fresh && Number.isInteger(progress?.remainingStops) && progress!.remainingStops! >= 0 ? progress!.remainingStops : null;
  return {
    remaining,
    current,
    next: current ? trustedRoute?.stops.find(stop => stop.sequence === current.sequence + 1) ?? null : null,
    passed: !!current && current.sequence > ride.destination.sequence,
    stops: trustedRoute?.stops.filter(stop => stop.sequence >= ride.boarding.sequence) ?? [],
  };
}
export function destinationOptions(ride: S['Ride'], route: S['RouteStops'] | null) {
  if (!route || route.routeId !== ride.route.routeId || route.direction.code !== ride.route.direction.code || route.sourceMode !== ride.sourceMode) return [];
  return route.stops.filter(stop => stop.sequence > ride.boarding.sequence);
}
