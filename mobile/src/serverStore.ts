import type { LocalStore } from './serverClient';
// Web DEMO credentials live only in memory; never put installation tokens in browser storage.
const values = new Map<string, string>();
export const serverStore: LocalStore = {
  get: async key => values.get(key) ?? null,
  set: async (key, value) => { values.set(key, value); },
  remove: async key => { values.delete(key); },
};
