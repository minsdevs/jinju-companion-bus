import type { components } from './api.generated';
export type BoardLocation = NonNullable<components['schemas']['BoardRideRequest']['deviceLocation']>;
export interface LocationPort {
  permission(): Promise<boolean>;
  position(): Promise<{ latitude: number; longitude: number; accuracy: number | null; timestamp: number }>;
}
export async function oneLocation(port: LocationPort, timeoutMs = 15000): Promise<{ location: BoardLocation; observedAt: string } | null> {
  if (!await port.permission()) return null;
  let timer: ReturnType<typeof setTimeout> | undefined;
  try {
    const value = await Promise.race([
      port.position(),
      new Promise<never>((_, reject) => { timer = setTimeout(() => reject(new Error('위치 확인 시간이 지났어요. 위치 없이 수동으로 탑승할 수 있어요')), timeoutMs); }),
    ]);
    if (!Number.isFinite(value.latitude) || Math.abs(value.latitude) > 90 || !Number.isFinite(value.longitude) || Math.abs(value.longitude) > 180 || value.accuracy === null || !Number.isFinite(value.accuracy) || value.accuracy < 0 || !Number.isFinite(value.timestamp) || !Number.isFinite(new Date(value.timestamp).getTime()))
      throw new Error('위치 근거를 확인하지 못했어요. 위치 없이 수동으로 탑승할 수 있어요');
    return { location: { lat: value.latitude, lng: value.longitude, accuracyM: value.accuracy }, observedAt: new Date(value.timestamp).toISOString() };
  } finally { if (timer) clearTimeout(timer); }
}
