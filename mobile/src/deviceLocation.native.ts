import * as Location from 'expo-location';
import { oneLocation } from './locationEvidence';

type Sample = { latitude: number; longitude: number; accuracy: number | null; timestamp: number };

// 위치 요청은 한 번에 하나만 보낸다. 3초 갱신과 버튼 조회가 겹치면 Android가 새 요청을 거부한다.
let inflight: Promise<Sample | null> | null = null;
let latest: Sample | null = null;
let warming = false;

const FRESH_MS = 15000;

function toSample(position: Location.LocationObject): Sample {
  return {
    latitude: position.coords.latitude,
    longitude: position.coords.longitude,
    accuracy: position.coords.accuracy ?? null,
    timestamp: position.timestamp ?? Date.now(),
  };
}

function isFresh(sample: Sample | null) {
  return !!sample && Date.now() - sample.timestamp < FRESH_MS;
}

/** 뒤에서 새 측정을 한 번만 시도해 다음 조회를 빠르게 만든다. */
function warm() {
  if (warming) return;
  warming = true;
  Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced })
    .then(position => { latest = toSample(position); })
    .catch(() => { /* 다음 기회에 다시 시도 */ })
    .finally(() => { warming = false; });
}

/**
 * 최근 위치를 즉시 돌려주고, 새 측정은 뒤에서 해 둔다.
 * 실내에서는 새 fix가 수 초~십수 초 걸리므로 화면이 기다리지 않게 한다.
 */
function pendingFix(): Promise<Sample | null> {
  if (isFresh(latest)) return Promise.resolve(latest);
  if (inflight) return inflight;
  inflight = (async () => {
    try {
      const last = await Location.getLastKnownPositionAsync({ maxAge: 600000 }).catch(() => null);
      if (last) {
        latest = toSample(last);
        warm();
        return latest;
      }
      const sample = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
      latest = toSample(sample);
      return latest;
    }
    catch { return latest; }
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
