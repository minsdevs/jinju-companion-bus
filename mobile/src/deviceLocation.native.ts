import * as Location from 'expo-location';
import { oneLocation } from './locationEvidence';

type Sample = { latitude: number; longitude: number; accuracy: number | null; timestamp: number };

// 위치 요청은 한 번에 하나만 보낸다. 3초 갱신과 버튼 조회가 겹치면 Android가 새 요청을 거부한다.
let inflight: Promise<Sample | null> | null = null;

/** 최근 위치(15초·50m 이내)가 있으면 그대로, 없으면 새로 측정한다. 동시 호출은 같은 요청을 공유한다. */
function pendingFix(): Promise<Sample | null> {
  if (inflight) return inflight;
  inflight = (async () => {
    try {
      const last = await Location.getLastKnownPositionAsync({ maxAge: 15000, requiredAccuracy: 50 })
        .catch(() => null);
      const sample = last ?? await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
      return {
        latitude: sample.coords.latitude,
        longitude: sample.coords.longitude,
        accuracy: sample.coords.accuracy ?? null,
        timestamp: sample.timestamp ?? Date.now(),
      };
    }
    catch { return null; }
    finally { inflight = null; }
  })();
  return inflight;
}

function withTimeout<T>(promise: Promise<T | null>, ms: number): Promise<T | null> {
  return Promise.race([promise, new Promise<null>(resolve => setTimeout(() => resolve(null), ms))]);
}

export function readBoardLocation(timeoutMs = 15000) {
  return oneLocation({
    permission: async () => (await Location.requestForegroundPermissionsAsync()).granted,
    position: async () => {
      const sample = await pendingFix();
      if (!sample) throw new Error('위치를 확인하지 못했어요');
      return { latitude: sample.latitude, longitude: sample.longitude, accuracy: sample.accuracy, timestamp: sample.timestamp };
    },
  }, timeoutMs);
}

/** 한 번만 위치를 읽는다. 권한이 없으면 묻지 않고 null을 준다. */
export async function currentPosition(): Promise<{ lat: number; lng: number } | null> {
  try {
    if (!(await Location.getForegroundPermissionsAsync()).granted) return null;
    const sample = await withTimeout(pendingFix(), 3000);
    return sample ? { lat: sample.latitude, lng: sample.longitude } : null;
  } catch { return null; }
}
