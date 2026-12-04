import type { StopGroup } from './routePlan';

/** 최근 고른 정류장. 검색어·토큰과 달리 비밀이 아니므로 웹에서는 localStorage에 남긴다. */
export interface RecentStop extends StopGroup {
  usedAt: number;
}

const KEY = 'jinju.recent.stops.v1';
const LIMIT = 3;

export async function loadRecentStops(): Promise<RecentStop[]> {
  try {
    const raw = typeof localStorage === 'undefined' ? null : localStorage.getItem(KEY);
    const parsed = raw ? JSON.parse(raw) : [];
    if (!Array.isArray(parsed)) return [];
    return parsed.filter((item): item is RecentStop => !!item && typeof item.name === 'string' && Array.isArray(item.stopIds)).slice(0, LIMIT);
  }
  catch { return []; }
}

export async function rememberStop(stop: StopGroup): Promise<RecentStop[]> {
  const previous = await loadRecentStops();
  const next: RecentStop[] = [{ name: stop.name, stopIds: stop.stopIds, usedAt: Date.now() },
    ...previous.filter(item => item.name !== stop.name)].slice(0, LIMIT);
  try { if (typeof localStorage !== 'undefined') localStorage.setItem(KEY, JSON.stringify(next)); }
  catch { /* 저장할 수 없으면 이번 세션만 기억한다 */ }
  return next;
}
