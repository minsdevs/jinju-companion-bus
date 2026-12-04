import type { BoardLocation } from './locationEvidence';
import { oneLocation } from './locationEvidence';

// 웹은 사용자가 "현재 위치로 주변 정류장 보기"를 눌렀을 때만 위치를 묻는다.
// 자동 검증·시작 시 수집은 하지 않는다.
export async function readBoardLocation(_timeoutMs = 15000): Promise<{ location: BoardLocation; observedAt: string } | null> {
  if (typeof navigator === 'undefined' || !navigator.geolocation) return null;
  return oneLocation({
    permission: async () => true, // 브라우저가 getCurrentPosition에서 권한을 묻는다
    position: async () => {
      const sample = await new Promise<GeolocationPosition>((resolve, reject) => {
        navigator.geolocation.getCurrentPosition(resolve, reject, { enableHighAccuracy: false, timeout: 10000, maximumAge: 60000 });
      });
      return {
        latitude: sample.coords.latitude,
        longitude: sample.coords.longitude,
        accuracy: sample.coords.accuracy ?? null,
        timestamp: sample.timestamp,
      };
    },
  });
}

/** 한 번만 위치를 읽는다(권한이 이미 허용된 경우에만). 웹은 브라우저 위치를 쓴다. */
export async function currentPosition(): Promise<{ lat: number; lng: number } | null> {
  if (typeof navigator === 'undefined' || !navigator.geolocation) return null;
  try {
    const sample = await new Promise<GeolocationPosition>((resolve, reject) => {
      navigator.geolocation.getCurrentPosition(resolve, reject, { enableHighAccuracy: true, timeout: 8000, maximumAge: 5000 });
    });
    return { lat: sample.coords.latitude, lng: sample.coords.longitude };
  } catch { return null; }
}

/** 웹은 지도 화면이 없어 위치 구독을 쓰지 않는다(버튼을 눌렀을 때만 한 번 읽는다). */
export function watchPosition(_onChange: (position: { lat: number; lng: number }) => void): () => void {
  return () => {};
}
