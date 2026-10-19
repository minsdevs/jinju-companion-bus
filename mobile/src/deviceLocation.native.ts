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
