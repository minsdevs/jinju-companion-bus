export interface RideOpen { rideId: string; requestId: string; kind: 'local-demo' | 'server'; }
export function parseRideOpen(data: unknown, requestId: string): RideOpen | null {
  if (typeof requestId !== 'string' || !data || typeof data !== 'object' || !requestId || requestId.length > 256) return null;
  const value = data as Record<string, unknown>;
  if (typeof value.rideId !== 'string' || !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value.rideId)) return null;
  if (value.type === 'DEMO_RIDE_OPEN' && Object.keys(value).every(key => ['type','rideId'].includes(key)))
    return { rideId:value.rideId, requestId, kind:'local-demo' };
  if (value.type === 'RIDE_STOP_ALERT' && Object.keys(value).every(key => ['type','rideId','threshold','remainingStops'].includes(key)) && [1,2].includes(value.threshold as number) && Number.isInteger(value.remainingStops) && (value.remainingStops as number) >= 0)
    return { rideId:value.rideId, requestId, kind:'server' };
  return null;
}

export async function resolveRideOpen(api: Pick<import('./serverClient').ServerClient, 'restoreActiveFromAlert'>, event: RideOpen) {
  const ride=await api.restoreActiveFromAlert(event.rideId);
  return ride?.rideId===event.rideId && ride.status==='RIDING' ? ride : null;
}
