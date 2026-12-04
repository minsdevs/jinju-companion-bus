import * as Location from 'expo-location';
import { oneLocation } from './locationEvidence';

type Sample = { latitude: number; longitude: number; accuracy: number | null; timestamp: number };

// 네비게이션 앱처럼 위치를 한 번 구독해 두고 계속 갱신한다.
// 단발 조회(getCurrentPositionAsync)를 반복하면 Android가 요청을 거부하거나 늦어서 화면이 멈춘다.
let latest: Sample | null = null;
let subscription: Location.LocationSubscription | null = null;
let starting: Promise<void> | null = null;
const listeners = new Set<(sample: Sample) => void>();

const FRESH_MS = 15000;
const STALE_LIMIT_MS = 300000;

function toSample(position: Location.LocationObject): Sample {
  return {
    latitude: position.coords.latitude,
    longitude: position.coords.longitude,
    accuracy: position.coords.accuracy ?? null,
    timestamp: position.timestamp ?? Date.now(),
  };
}

function emit(sample: Sample) {
  latest = sample;
  for (const listener of listeners) {
    try { listener(sample); } catch { /* 한 구독의 오류가 다른 구독을 막지 않는다 */ }
  }
}

/** 구독을 한 번만 시작한다(권한이 없으면 시작하지 않는다). */
function ensureWatching(): Promise<void> {
  if (subscription) return Promise.resolve();
  if (starting) return starting;
  starting = (async () => {
    try {
      if (!(await Location.getForegroundPermissionsAsync()).granted) return;
      subscription = await Location.watchPositionAsync(
        { accuracy: Location.Accuracy.Balanced, timeInterval: 3000, distanceInterval: 5 },
        position => emit(toSample(position)),
      );
    }
    catch { subscription = null; }
    finally { starting = null; }
  })();
  return starting;
}

/** 위치 구독. 구독이 없으면 시작하고, 해제 시 마지막 구독이면 중지한다. */
export function watchPosition(onChange: (position: { lat: number; lng: number }) => void): () => void {
  const listener = (sample: Sample) => onChange({ lat: sample.latitude, lng: sample.longitude });
  listeners.add(listener);
  if (latest) listener(latest);
  void ensureWatching();
  return () => {
    listeners.delete(listener);
    if (listeners.size === 0 && subscription) {
      subscription.remove();
      subscription = null;
    }
  };
}

function fresh(): Sample | null {
  return latest && Date.now() - latest.timestamp < FRESH_MS ? latest : null;
}

/** 최근 위치(5분 이내)를 즉시 준다. 없으면 null. */
export async function currentPosition(): Promise<{ lat: number; lng: number } | null> {
  try {
    if (!(await Location.getForegroundPermissionsAsync()).granted) return null;
    void ensureWatching();
    const sample = fresh() ?? (latest && Date.now() - latest.timestamp < STALE_LIMIT_MS ? latest : null);
    return sample ? { lat: sample.latitude, lng: sample.longitude } : null;
  } catch { return null; }
}

/** 탑승 확인용 위치. 권한을 요청하고, 구독이 준 새 위치를 기다린다. */
export function readBoardLocation(timeoutMs = 15000) {
  return oneLocation({
    permission: async () => (await Location.requestForegroundPermissionsAsync()).granted,
    position: async () => {
      void ensureWatching();
      const sample = fresh() ?? await new Promise<Sample | null>(resolve => {
        const timer = setTimeout(() => { listeners.delete(listener); resolve(null); }, timeoutMs);
        const listener = (next: Sample) => { clearTimeout(timer); listeners.delete(listener); resolve(next); };
        listeners.add(listener);
      });
      if (!sample) throw new Error('위치를 확인하지 못했어요');
      return { latitude: sample.latitude, longitude: sample.longitude, accuracy: sample.accuracy, timestamp: sample.timestamp };
    },
  }, timeoutMs);
}
