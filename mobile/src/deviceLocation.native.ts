import * as Location from 'expo-location';
import { oneLocation } from './locationEvidence';
export function readBoardLocation() {
  return oneLocation({
    permission: async () => (await Location.requestForegroundPermissionsAsync()).granted,
    position: async () => {
      const sample = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
      return { latitude: sample.coords.latitude, longitude: sample.coords.longitude, accuracy: sample.coords.accuracy, timestamp: sample.timestamp };
    },
  });
}

/** 한 번만 위치를 읽는다. 권한이 없으면 묻지 않고 null을 준다. */
export async function currentPosition(): Promise<{ lat: number; lng: number } | null> {
  try {
    if (!(await Location.getForegroundPermissionsAsync()).granted) return null;
    // 실내에서는 fix가 늦다. 시작 화면이 기다리지 않도록 3초에서 포기한다.
    const sample = await Promise.race([
      Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced }),
      new Promise<null>(resolve => setTimeout(() => resolve(null), 3000)),
    ]);
    return sample ? { lat: sample.coords.latitude, lng: sample.coords.longitude } : null;
  } catch { return null; }
}
