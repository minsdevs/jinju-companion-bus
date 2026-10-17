import * as SecureStore from 'expo-secure-store';
import type { LocalStore } from './serverClient';
export const serverStore: LocalStore = {
  get: key => SecureStore.getItemAsync(key),
  set: (key, value) => SecureStore.setItemAsync(key, value),
  remove: key => SecureStore.deleteItemAsync(key),
};
