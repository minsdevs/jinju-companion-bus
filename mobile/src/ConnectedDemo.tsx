import React, { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, AppState, Keyboard, Platform, Pressable, ScrollView, Text, TextInput, useWindowDimensions, View } from 'react-native';
import * as Crypto from 'expo-crypto';
import type { components } from './api.generated';
import { ServerClient, ServerError, type RatingDraft } from './serverClient';
import { serverStore } from './serverStore';
import { Button, Card, Chip, elevation, EmptyState, font, Icon, IconButton, ListRow, Notice, RatingSummary, RouteBadge, SectionTitle, Skeleton, styles, T, tap, tokens, type } from './ui';
import { RideJourney } from './RideJourney';
import { StopMap } from './StopMap';
import { resolveRideOpen, type RideOpen } from './notificationData';
import { currentPosition, readBoardLocation } from './deviceLocation';
import { loadRecentStops, rememberStop, type RecentStop } from './recentStops';
import { rideProgress } from './ridePresentation';
import { busesToDestination, distanceMeters, formatDistance, groupStopsByName, reachableStops, type CandidateRoute, type ReachableStop, type StopGroup } from './routePlan';
import { notificationPermission } from './rideNotifications';
import { RideLive } from '../modules/ride-live';
type S = components['schemas'];
/** 같은 노선 후보를 응답의 도착 예정 초(없으면 응답 순서)로 구분한다. 차량 위치·실시간 순위를 새로 만들지 않는다. */
export function candidateNames(list: S['Arrival'][]): string[] {
  return list.map((bus, index) => {
    const same = list.map((other, at) => ({ other, at })).filter(({ other }) => other.routeNo === bus.routeNo);
    if (same.length < 2) return bus.routeNo;
    const known = same.every(({ other }) => other.etaSeconds !== null);
    const ordered = known ? [...same].sort((a, b) => a.other.etaSeconds! - b.other.etaSeconds! || a.at - b.at) : same;
    const order = ordered.findIndex(({ at }) => at === index);
    return known ? `${order === 0 ? '먼저 오는' : order === 1 ? '다음' : `${order + 1}번째`} ${bus.routeNo}` : `${bus.routeNo} 후보 ${order + 1}`;
  });
}
/** 정류장 보조 설명: 방면(서버 노선으로 계산)이 있으면 그것을, 없으면 거리만 쓴다. */
export function stopDetails(items: S['Stop'][], headings: Record<string, string> = {}): string[] {
  return items.map(stop => headings[stop.stopId] ?? (stop.distanceM !== null ? `${stop.distanceM}m` : ''));
}
/** 노선의 탑승 정류장 다음 정류장으로 ‘OO 방면’을 만든다. 마지막 정류장이면 ‘종점’. */
export function headingFrom(route: S['RouteStops'], boardingRouteStopId: string | null): string | null {
  const boarding = route.stops.find(stop => stop.routeStopId === boardingRouteStopId);
  if (!boarding) return null;
  const next = route.stops.find(stop => stop.sequence === boarding.sequence + 1);
  return next ? `${next.name} 방면` : '종점';
}
export const vehicleName = (vehicleNo?: string | null) => {
  if (!vehicleNo) return null;
  if (/^DEMO-V\d+$/.test(vehicleNo)) return vehicleNo.replace(/^DEMO-V(\d+)$/, '$1호차');
  // LIVE 원천의 vhno는 4자리 차량번호다(전체 번호판 아님).
  return /^\d{3,4}$/.test(vehicleNo) ? `차량 ${vehicleNo}` : vehicleNo;
};
async function lookupResponse<T>(request: Promise<T>): Promise<T> {
  try { return await request; }
  catch (error) { if (error instanceof ServerError) throw error; throw new Error('정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'); }
}

export function ConnectedDemo({ notificationOpen = null, onNotificationHandled, developer = false, tab = 'map', onTabChange, onSourceMode }: { tab?: 'map' | 'ride'; onTabChange?: (tab: 'map' | 'ride') => void; developer?: boolean; notificationOpen?: RideOpen | null; onNotificationHandled?: (requestId: string) => void; onSourceMode?: (mode: string) => void }) {
  const [open, setOpen] = useState(!developer);
  const { fontScale, height: windowHeight } = useWindowDimensions();
  const [address, setAddress] = useState<string>(process.env.EXPO_PUBLIC_API_URL ?? (Platform.OS === 'web' ? 'http://127.0.0.1:8080' : ''));
  const [client, setClient] = useState<ServerClient | null>(null);
  const [busy, setBusy] = useState(false);
  const lock = useRef(false);
  const handledOpen = useRef('');
  const [notificationNotice, setNotificationNotice] = useState('');
  useEffect(() => {
    let current = true;
    void serverStore.get('server.lastOrigin').then(origin => { if(current && origin)setAddress(value=>value || origin); }).catch(()=>{});
    return () => { current=false; };
  }, []);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [stops, setStops] = useState<S['StopList'] | null>(null);
  const [arrivals, setArrivals] = useState<S['StopArrivals'] | null>(null);
  const [candidate, setCandidate] = useState<S['Arrival'] | null>(null);
  const [route, setRoute] = useState<S['RouteStops'] | null>(null);
  const [destination, setDestination] = useState<string | null>(null);
  const [rideRoute, setRideRoute] = useState<S['RouteStops'] | null>(null);
  const [lastReceivedAt, setLastReceivedAt] = useState<string | null>(null);
  const [confirmedAt, setConfirmedAt] = useState<string | null>(null);
  const lookupGeneration = useRef(0);
  // 방면 표시용 노선 조회. 화면 보조 정보라 실패해도 흐름을 막지 않는다.
  const routeCache = useRef(new Map<string, Promise<S['RouteStops']>>());
  const cachedRoute = useCallback((api: ServerClient, routeId: string, code: string) => {
    const key = `${api.origin}|${routeId}|${code}`;
    if (!routeCache.current.has(key)) routeCache.current.set(key, api.route(routeId, code).catch(error => { routeCache.current.delete(key); throw error; }));
    return routeCache.current.get(key)!;
  }, []);
  const headingOf = useCallback(async (api: ServerClient, bus: S['Arrival']) => {
    if (!bus.direction || !bus.boardingRouteStopId) return null;
    return headingFrom(await cachedRoute(api, bus.routeId, bus.direction.code), bus.boardingRouteStopId);
  }, [cachedRoute]);
  const clearLookup = useCallback((scope: 'stops' | 'arrivals' | 'route' = 'arrivals') => {
    const generation = ++lookupGeneration.current;
    if (scope === 'stops') setStops(null);
    if (scope !== 'route') setArrivals(null);
    setCandidate(null); setRoute(null); setDestination(null);
    setDest(null); setMatches(null); setReachable(null); setCandidateRoutes(null); setBoardGroup(null);
    setDestFilter(''); setDestLimit(8); setBusLimit(8);
    return generation;
  }, []);
  useEffect(() => {
    const listener = AppState.addEventListener('change', state => {
      if (state === 'active') {
        // 앱으로 돌아오면 기다리지 않고 바로 서버 상태를 받아 온다(응답 전에는 마지막 값을 유지).
        resumeRefresh.current();
        return;
      }
      // 백그라운드로 갈 때만 조회 상태를 비운다. 돌아올 때 지우면 '확인 중'이 잠깐 보인다.
      clearLookup('stops');
    });
    return () => listener.remove();
  }, [clearLookup]);
  const clientRef = useRef<ServerClient | null>(null);
  const resumeRefresh = useRef<() => void>(() => {});
  const [ride, setRide] = useState<S['Ride'] | null>(null);
  const [reasons, setReasons] = useState<S['RatingReason'][]>([]);
  const [score, setScore] = useState<number | null>(null);
  const [codes, setCodes] = useState<string[]>([]);
  const [text, setText] = useState('');
  const [pendingRating, setPendingRating] = useState(false);
  const [dest, setDest] = useState<{ stopId: string; name: string } | null>(null);
  const [matches, setMatches] = useState<{ bus: S['Arrival']; destinationRouteStopId: string; stopsToDest: number }[] | null>(null);
  const [candidateRoutes, setCandidateRoutes] = useState<CandidateRoute[] | null>(null);
  const [reachable, setReachable] = useState<ReachableStop[] | null>(null);
  const [boardGroup, setBoardGroup] = useState<StopGroup | null>(null);
  const [recentStops, setRecentStops] = useState<RecentStop[]>([]);
  const [origin, setOrigin] = useState<{ lat: number; lng: number } | null>(null);
  const [mapFocus, setMapFocus] = useState<{ lat: number; lng: number; zoom?: number; seq?: number } | null>(null);
  // 목록을 불러오는 기준(지도 중심). 거리 표시 기준은 origin(내 위치)이다.
  const [mapCenter, setMapCenter] = useState<{ lat: number; lng: number }>({ lat: 35.1802, lng: 128.1076 });
  const [locating, setLocating] = useState(false);
  const locatingRef = useRef(false);
  const viewportTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  // 지도 이동 시 같은 구역을 반복 조회하지 않도록 좌표를 반올림해 캐시한다(반경 1km, 60초).
  const nearbyCache = useRef(new Map<string, { at: number; data: Awaited<ReturnType<ServerClient['nearby']>>; lat: number; lng: number }>());
  const lastNearby = useRef<{ lat: number; lng: number } | null>(null);
  const [destFilter, setDestFilter] = useState('');
  const [destLimit, setDestLimit] = useState(8);
  const [busLimit, setBusLimit] = useState(8);
  useEffect(() => {
    const mode = arrivals?.meta.sourceMode ?? stops?.sourceMode ?? ride?.sourceMode;
    if (mode) onSourceMode?.(mode);
  }, [arrivals, stops, ride, onSourceMode]);

  useEffect(() => { void loadRecentStops().then(setRecentStops); }, []);

  // 출발 정류장에 오는 노선·방향의 뒤쪽 정류장을 모아 "갈 수 있는 곳" 목록을 만든다.
  useEffect(() => {
    if (developer || !client || !arrivals?.arrivals.length) { setCandidateRoutes(null); setReachable(null); return; }
    let current = true;
    void Promise.all(arrivals.arrivals.map(async bus => {
      if (!bus.direction || !bus.boardingRouteStopId) return null;
      try { return { bus, stops: (await client.route(bus.routeId, bus.direction.code)).stops }; }
      catch { return null; }
    })).then(list => {
      if (!current) return;
      const routes = list.filter((item): item is CandidateRoute => !!item);
      setCandidateRoutes(routes);
      setReachable(reachableStops(routes));
    });
    return () => { current = false; };
  }, [arrivals, client, developer]);
  const [draftSaved, setDraftSaved] = useState(false);
  const draftVersion = useRef(0);
  const [rating, setRating] = useState<S['Rating'] | null>(null);
  clientRef.current = client;
  resumeRefresh.current = () => {
    const api = clientRef.current;
    // 화면에 보고 있는 이용이 있을 때만 새로 받는다. 없으면(지도 화면) 끝난 이용을 다시 불러오지 않는다.
    if (!api || !rideRef.current) return;
    void api.restore().then(next => {
      if (!next) return;
      if (rideRef.current?.rideId !== next.rideId) return;
      void updateRide(next, api);
    }).catch(() => { /* 다음 주기에 다시 시도 */ });
  };

  // 처리 중에 들어온 요청은 버리지 않고 마지막 하나를 이어서 실행한다(새로고침이 무시되지 않게).
  const queuedAction = useRef<(() => Promise<void>) | null>(null);
  async function run(action: () => Promise<void>) {
    if (lock.current) { queuedAction.current = action; return; }
    lock.current = true; setBusy(true); setError('');
    try { await action(); }
    catch (problem) { setConfirmedAt(null); setError(!developer && problem instanceof ServerError ? (problem.status === 401 ? '연결이 끊겼어요. 앱을 다시 열어 주세요.' : '요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.') : problem instanceof Error ? (!developer && /연결|서버|응답|네트워크|network|fetch/i.test(problem.message) ? '인터넷 연결을 확인하고 다시 시도해 주세요.' : problem.message) : '요청을 처리하지 못했어요.'); }
    finally {
      lock.current = false; setBusy(false);
      const next = queuedAction.current;
      queuedAction.current = null;
      if (next) void run(next);
    }
  }
  async function updateRide(next: S['Ride'] | null, api: ServerClient) {
    draftVersion.current++;
    setRide(sticky(next)); setConfirmedAt(new Date().toISOString()); setLastReceivedAt(new Date().toISOString()); setRating(null); setScore(null); setCodes([]); setText('');
    // 경로는 지우지 않는다. 지우면 새로고침 때 '노선 정보를 불러오지 못했어요'와 '확인 중'이 잠깐 깜빡인다.
    if (!next || !['SELECTED', 'RIDING'].includes(next.status)) setRideRoute(null);
    setPendingRating(false); setDraftSaved(false);
    if (next?.status === 'COMPLETED' && !next.rating.submitted) {
      const draft = await api.ratingDraft(next.rideId);
      setPendingRating(!!await api.pendingRating(next.rideId));
      if (draft) { setScore(draft.score); setCodes(draft.reasonCodes); setText(draft.otherText); setDraftSaved(true); }
      setReasons((await api.reasons()).items);
    }
    if (next && ['SELECTED', 'RIDING'].includes(next.status)) {
      const nextRoute = await api.route(next.route.routeId, next.route.direction.code);
      if (nextRoute.routeId === next.route.routeId) setRideRoute(nextRoute);
    }
  }
  /** 이름이 같은 정류장이 여럿이면 모두 조회해 후보를 합친다. 실제 탑승 정류장은 버스마다의 boardingRouteStopId로 정해진다. */
  async function chooseStopGroup(api: ServerClient, group: StopGroup) {
    const generation = clearLookup();
    setBoardGroup(group);
    void rememberStop(group).then(setRecentStops);
    const results = await Promise.all(group.stopIds.map(stopId => lookupResponse(api.arrivals(stopId))));
    if (generation !== lookupGeneration.current) return;
    const merged: S['Arrival'][] = [];
    const seen = new Set<string>();
    for (const result of results) for (const bus of result.arrivals) {
      // 같은 노선·방향이라도 차량·도착 예정이 다르면 다른 후보이므로 함께 남긴다.
      const key = [bus.routeId, bus.direction?.code ?? '', bus.boardingRouteStopId ?? '', bus.vehicle?.vehicleId ?? '', bus.etaSeconds ?? '', bus.remainingStops ?? ''].join('|');
      if (seen.has(key)) continue;
      seen.add(key); merged.push(bus);
    }
    setArrivals({ ...results[0], stop: { ...results[0].stop, name: group.name }, arrivals: merged });
  }
  useEffect(() => {
    if (!notificationOpen || busy || lock.current || handledOpen.current===notificationOpen.requestId) return;
    handledOpen.current=notificationOpen.requestId;setOpen(true);
    const event=notificationOpen;
    void run(async()=>{
      try {
      let api=client;
      if(!api){
        const savedOrigin=await serverStore.get('server.lastOrigin');
        if(!savedOrigin)throw new Error('알림의 이용 상태를 확인하려면 시험 서버에 먼저 연결해주세요');
        api=new ServerClient(savedOrigin,serverStore,Crypto.randomUUID);setAddress(api.origin);
        if(!await api.hasSavedInstallation())throw new Error('저장된 서버 설치 정보가 없어요. 먼저 서버에 직접 연결해주세요');
      }
      const current=await resolveRideOpen(api,event);
      setClient(api);
      if(current){await updateRide(current,api);setNotificationNotice('알림에서 지금 이동을 열었어요.');}
      else {await updateRide(await api.restore(),api);setNotificationNotice('이미 끝난 이동의 알림이에요. 지금 상태로 보여드려요.');}
      } finally { onNotificationHandled?.(event.requestId); }
    });
  },[notificationOpen,client,busy,onNotificationHandled]);
  function editRating(draft: RatingDraft) {
    if (!client || !ride || lock.current || pendingRating) return;
    setError('');
    const version = ++draftVersion.current;
    setScore(draft.score); setCodes(draft.reasonCodes); setText(draft.otherText); setDraftSaved(false);
    void client.saveRatingDraft(ride.rideId, draft).then(() => { if (version === draftVersion.current) setDraftSaved(true); }).catch(() => {
      if (version !== draftVersion.current) return;
      setDraftSaved(false); setError('작성 내용을 저장하지 못했어요. 다시 저장해 주세요.');
    });
  }

  async function connect() {
    const api = new ServerClient(address, serverStore, Crypto.randomUUID);
    const restored = await api.connect();
    await serverStore.set('server.lastOrigin', api.origin);
    handledOpen.current = ''; setClient(api); await updateRide(restored, api);
    // 앱을 열 때 위치 권한을 묻지 않는다. 화면에 보이는 지도(진주 중심)의 주변 정류장을 바로 채운다.
    try {
      onSourceMode?.((await api.stops('zzz')).sourceMode);
      if (!restored && Platform.OS !== 'web') {
        const center = { lat: 35.1802, lng: 128.1076 };
        setMapCenter(center);
        setStops(await nearbyCached(api, center.lat, center.lng, 1000));
        // 위치 권한은 앱을 열 때 묻지 않는다. 이미 허용된 경우에만 조용히 읽어 거리를 채우고,
        // 처음 쓰는 사용자는 '현재 위치로 주변 정류장 보기'를 누를 때 권한을 묻고 거리가 보인다.
        const here = await currentPosition().catch(() => null);
        if (here) setOrigin(here);
      }
    } catch { /* 표시만 못 할 뿐 연결은 유지한다 */ }
  }
  const started = useRef(false);
  useEffect(() => {
    if (developer || started.current || !process.env.EXPO_PUBLIC_API_URL) return;
    started.current = true; void run(connect);
  }, []);

  // 이용을 새로 선택·복구하면 하단 탭도 내 이동으로 맞춘다(이용 생성·취소는 하지 않음).
  useEffect(() => {
    const ongoing = ride?.status === 'SELECTED' || ride?.status === 'RIDING';
    if (!developer && ride?.rideId && ongoing) onTabChange?.('ride');
  }, [ride?.rideId, ride?.status]);
  // 탑승 중에는 서버 진행 정보를 주기적으로 다시 받아 화면과 상단 알림을 갱신한다(로딩 표시 없이 조용히).
  const rideRef = useRef(ride);
  rideRef.current = ride;
  // 원천이 잠깐 비는 응답이 와도 마지막 정상 진행을 유지해 '확인 중'이 깜빡이지 않게 한다.
  const lastProgress = useRef<{ at: number; value: NonNullable<S['Ride']['progress']> } | null>(null);
  function sticky(next: S['Ride'] | null): S['Ride'] | null {
    if (!next || next.status !== 'RIDING') return next;
    const has = !!next.progress && Number.isInteger(next.progress.currentSequence);
    if (has) { lastProgress.current = { at: Date.now(), value: next.progress! }; return next; }
    const kept = lastProgress.current;
    return kept && Date.now() - kept.at < 30_000 ? { ...next, progress: kept.value } : next;
  }
  useEffect(() => {
    if (developer || !client || ride?.status !== 'RIDING') return;
    const rideId = ride.rideId;
    const refresh = () => {
      if (lock.current) return;
      void client.restore().then(next => {
        // 내렸어요를 누른 뒤 늦게 도착한 응답이 화면을 다시 '탑승 중'으로 되돌리지 않게 한다.
        if (!next || next.rideId !== rideId || rideRef.current?.rideId !== rideId
          || rideRef.current?.status !== 'RIDING') return;
        if (next.status !== 'RIDING') { void updateRide(next, client); return; }
        const now = new Date().toISOString();
        setRide(sticky(next)); setConfirmedAt(now); setLastReceivedAt(now);
      }).catch(() => { /* 다음 주기에 다시 시도한다 */ });
    };
    // Android 네이티브 신호는 앱이 뒤에 있어도 온다. 없으면 일반 타이머를 쓴다.
    const stop = RideLive.onTick(5000, refresh);
    if (stop) return stop;
    const timer = setInterval(refresh, 5000);
    return () => clearInterval(timer);
  }, [ride?.rideId, ride?.status, client, developer]);
  // 출발지 고르는 화면에서는 3초마다 내 위치를 다시 읽어 거리 표시를 최신으로 유지한다(권한이 있을 때만, 팝업 없음).
  useEffect(() => {
    if (developer || !client || arrivals || route) return;
    let cancelled = false;
    let busy = false;
    const tick = async () => {
      if (busy) return;
      busy = true;
      try {
        const here = await currentPosition();
        if (!cancelled && here) {
          setOrigin(previous => (previous && distanceMeters(previous, here) < 3 ? previous : here));
        }
      }
      catch { /* 다음 주기에 다시 시도 */ }
      finally { busy = false; }
    };
    const timer = setInterval(() => void tick(), 3000);
    return () => { cancelled = true; clearInterval(timer); };
  }, [developer, client, arrivals, route]);

  // 다른 앱을 쓰는 동안에도 상단(알림·Android 16 상태바 칩)에서 남은 정류장을 보여준다.
  const liveState = useRef<{ rideId: string; alerted: number | null; last: string; asked: boolean } | null>(null);
  useEffect(() => {
    if (developer || !RideLive.available) return;
    if (!ride || ride.status !== 'RIDING') { if (liveState.current) { RideLive.end(); liveState.current = null; } return; }
    if (liveState.current?.rideId !== ride.rideId) {
      liveState.current = { rideId: ride.rideId, alerted: null, last: '', asked: false };
    }
    const state = liveState.current!;
    if (!state.asked && !RideLive.notificationsEnabled()) { state.asked = true; void notificationPermission(true).catch(() => {}); }
    const progress = rideProgress(ride, rideRoute, !!confirmedAt);
    const remaining = progress.remaining;
    // 앱 전환 직후처럼 잠시 확인되지 않은 순간에는 이전 표시를 유지한다.
    if (remaining === null && state.last) return;
    const total = Math.max(1, ride.destination.sequence - ride.boarding.sequence);
    const destination = ride.destination.name;
    const payload = {
      title: remaining === null ? `${destination}까지 가는 중` : remaining === 0 ? '이번 정류장에서 내려요' : `${destination}까지 ${remaining}정거장`,
      body: [`${ride.route.routeNo}번`, remaining === 0 ? destination : progress.next ? `다음 정류장 ${progress.next.name}` : null].filter(Boolean).join(' · '),
      chip: remaining === null ? ride.route.routeNo : remaining === 0 ? '하차' : `${remaining}정거장`,
      total,
      done: remaining === null ? 0 : Math.min(total, Math.max(0, total - remaining)),
    };
    const key = JSON.stringify(payload);
    if (key !== state.last) {
      state.last = key; RideLive.update(payload);
      RideLive.islandUpdate({ remaining, progress: payload.done / total, destination, message: remaining === 0 ? '지금 내리세요' : remaining === 1 ? '다음 정류장에서 내려요' : '' });
    }
    if (remaining !== null && remaining <= 1 && (state.alerted === null || remaining < state.alerted)) {
      state.alerted = remaining;
      RideLive.alert(remaining === 0 ? '지금 내리세요' : '다음 정류장에서 내려요', remaining === 0 ? `${destination}에 도착했어요` : `${destination} · 내릴 준비를 해 주세요`);
    }
  }, [ride, rideRoute, confirmedAt, developer]);
  useEffect(() => () => RideLive.end(), []);
  // 다이나믹 아일랜드형 상단 알약: 앱을 벗어나 있을 때만 띄우고, 앱으로 돌아오면 숨긴다.
  const [overlayAllowed, setOverlayAllowed] = useState(() => RideLive.canDrawOverlays());
  const riding = !developer && ride?.status === 'RIDING';
  useEffect(() => {
    if (!RideLive.available) return;
    const listener = AppState.addEventListener('change', next => {
      if (next === 'active') { RideLive.islandHide(); setOverlayAllowed(RideLive.canDrawOverlays()); }
      else if (rideRef.current?.status === 'RIDING' && !developer) RideLive.islandShow();
    });
    return () => listener.remove();
  }, [developer]);
  useEffect(() => { if (!riding) RideLive.islandHide(); }, [riding]);
  const boarding = route?.stops.find(stop => stop.routeStopId === candidate?.boardingRouteStopId);
  const later = boarding ? route!.stops.filter(stop => stop.sequence > boarding.sequence) : [];
  const active = ride?.status === 'SELECTED' || ride?.status === 'RIDING';
  const showLookup = developer || tab !== 'ride';
  // 지도에 그릴 정류장은 단계에 따라 다르다. 경로가 있으면 경로, 도착지를 고르는 중이면 갈 수 있는 곳만, 그 전에는 주변.
  const reachableMarkers = arrivals && !route
    ? (reachable ?? []).filter(item => !!item.location).map(item => ({ routeStopId: item.stopId, stopId: item.stopId, name: item.name, location: item.location!, sequence: item.stopsAway }))
    : null;
  const mapStopItems = route?.stops ?? reachableMarkers ?? stops?.items.map((stop, index) => ({ ...stop, routeStopId: stop.stopId, sequence: index + 1 })) ?? [];
  // 지도를 옮겨도 이미 고른 탑승 정류장은 마커에서 사라지지 않게 유지한다.
  const boardingMarker = arrivals && !mapStopItems.some(stop => stop.stopId === arrivals.stop.stopId) && arrivals.stop.location
    ? [{ routeStopId: arrivals.stop.stopId, stopId: arrivals.stop.stopId, name: arrivals.stop.name, location: arrivals.stop.location, sequence: 0 }]
    : [];
  const mapStops = [...mapStopItems, ...boardingMarker];
  const listMax = Math.max(160, Math.min(240, windowHeight * 0.3));
  const stopGroups = stops ? groupStopsByName(stops.items) : [];
  // 이름이 같은 정류장이 여럿이면 처음 좌표를 거리 표시에 쓴다.
  const stopLocations: Record<string, { lat: number; lng: number } | undefined> = {};
  for (const item of stops?.items ?? []) {
    if (item.location) stopLocations[item.name] = stopLocations[item.name] ?? { lat: item.location.lat, lng: item.location.lng };
  }
  const groupOf = (name: string) => stopGroups.find(group => group.name === name) ?? { name, stopIds: stops?.items.filter(item => item.name === name).map(item => item.stopId) ?? [] };
  const busList = arrivals ? (dest ? (matches ?? []).map(match => ({ bus: match.bus, match })) : arrivals.arrivals.map(bus => ({ bus, match: null as { bus: S['Arrival']; destinationRouteStopId: string; stopsToDest: number } | null }))) : [];
  // 가까운 순서(도착 예정)로 정렬하고, 이름은 화면에 실제로 보이는 후보 기준으로 붙인다.
  const sortedBuses = [...busList].sort((a, b) => (a.bus.etaSeconds ?? Number.MAX_SAFE_INTEGER) - (b.bus.etaSeconds ?? Number.MAX_SAFE_INTEGER));
  const names = candidateNames(sortedBuses.map(item => item.bus));
  const destMatches = reachable?.filter(item => item.name.includes(destFilter.trim())) ?? [];
  const shownDestinations = destMatches.slice(0, destLimit);
  const shownBuses = sortedBuses.slice(0, busLimit);
  const candidateName = candidate && arrivals ? names[arrivals.arrivals.indexOf(candidate)] ?? candidate.routeNo : candidate?.routeNo ?? '';
  /** 도착지 목록: 이 정류장에 오는 노선들이 실제로 지나가는 뒤쪽 정류장을 모아 가까운 순으로 보여 준다. */
  function chooseDestination(stopId: string, name: string) {
    if (!candidateRoutes) return;
    setDest({ stopId, name });
    setMatches(busesToDestination(candidateRoutes, stopId));
  }
  function startRide(match: { bus: S['Arrival']; destinationRouteStopId: string }) {
    if (!client) return;
    void run(async () => {
      const result = await client.select({ boardingRouteStopId: match.bus.boardingRouteStopId!, destinationRouteStopId: match.destinationRouteStopId, candidateVehicleId: match.bus.vehicle?.vehicleId ?? null });
      setDest(null); setMatches(null); await updateRide(result, client);
    });
  }

  /** 가까운 구역은 캐시에서, 그 외에는 원천에서 주변 정류장을 읽는다. */
  async function nearbyCached(api: ServerClient, lat: number, lng: number, radiusM = 1000) {
    const key = `${lat.toFixed(3)},${lng.toFixed(3)},${radiusM}`;
    const hit = nearbyCache.current.get(key);
    if (hit && Date.now() - hit.at < 60_000) return hit.data;
    const data = await api.nearby(lat, lng, radiusM);
    nearbyCache.current.set(key, { at: Date.now(), data, lat, lng });
    if (nearbyCache.current.size > 30) {
      const oldest = [...nearbyCache.current.entries()].sort((a, b) => a[1].at - b[1].at)[0];
      nearbyCache.current.delete(oldest[0]);
    }
    return data;
  }

  /** 지도를 옮겨 멈추면 그 중심의 주변 정류장을 다시 불러온다(디바운스). */
  function handleViewport(center: { lat: number; lng: number }) {
    if (developer || !client || arrivals || route) return;
    // 이미 불러온 중심에서 150m 안쪽이면 요청하지 않는다(작은 흔들림 무시).
    if (lastNearby.current && distanceMeters(lastNearby.current, center) < 150) { setMapCenter(center); return; }
    if (viewportTimer.current) clearTimeout(viewportTimer.current);
    viewportTimer.current = setTimeout(() => {
      void run(async () => {
        setMapCenter(center);
        lastNearby.current = center;
        setStops(await nearbyCached(client, center.lat, center.lng, 1000));
      });
    }, 500);
  }

  /** 위치를 한 번만 써서 주변 정류장을 불러온다. 위치를 기다리는 동안 화면 전체를 잠그지 않는다. */
  async function loadNearby(api: ServerClient) {
    if (locatingRef.current) return;
    locatingRef.current = true; setLocating(true); setError('');
    try {
      // 주변 정류장은 빨리 보여 주는 게 중요하므로 6초까지만 기다린다.
      const here = await readBoardLocation(6000).catch(() => null);
      if (!here) { setError('위치를 사용할 수 없어요. 정류장 이름으로 검색해 주세요.'); return; }
      setOrigin({ lat: here.location.lat, lng: here.location.lng });
      setMapFocus({ lat: here.location.lat, lng: here.location.lng, zoom: 14, seq: Date.now() });
      setStops(await nearbyCached(api, here.location.lat, here.location.lng, 800));
    }
    catch { setError('주변 정류장을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'); }
    finally { locatingRef.current = false; setLocating(false); }
  }

  async function searchStops() {
    if (!client) return;
    const generation = clearLookup('stops');
    const result = await lookupResponse(client.stops(query));
    if (generation === lookupGeneration.current) setStops(result);
  }
  function resetRide() {
    void client?.forgetRide();
    setRide(null); setRating(null); setRoute(null); setCandidate(null); setDestination(null); setScore(null); setCodes([]); setText('');
    onTabChange?.('map');
    // 복구된 이용으로 시작한 경우 정류장 목록이 비어 있으므로 기존 검색어로 다시 불러온다.
    if (!stops && query.trim()) void run(searchStops);
  }
  const errorNotice = !!error && <Notice tone="error">{error}</Notice>;
  const exclusion = rating ? (rating.publicEligible ? '다른 사람들이 보는 평점에 반영돼요.' : '이번 평가는 공개 평점에는 반영되지 않아요.') : '';
  const hasMap = Platform.OS !== 'web' && tab === 'map';
  const submitSearch = () => { Keyboard.dismiss(); void run(searchStops); };
  const searchBar = <View style={[{ flexDirection: 'row', alignItems: 'center', gap: 8, backgroundColor: '#FFFFFF', borderRadius: 16, paddingLeft: 14, paddingRight: 6, paddingVertical: 6, borderWidth: 1, borderColor: tokens.color.line }, elevation.floating]}>
    <Icon name="search" size={22} color={tokens.color.tertiary} />
    <TextInput accessibilityLabel="정류장 이름으로 검색" placeholder="정류장 이름으로 검색" placeholderTextColor={tokens.color.tertiary} style={{ flex: 1, minWidth: 0, minHeight: 48, fontFamily: font.regular, fontSize: 16, color: tokens.color.ink, paddingVertical: 8 }} value={query} onChangeText={setQuery} returnKeyType="search" onSubmitEditing={submitSearch} />
    {!!query && <IconButton icon="x" label="검색어 지우기" color={tokens.color.tertiary} onPress={() => setQuery('')} />}
    <Button size="md" label="검색" accessibilityLabel="정류장 검색" disabled={busy || !client || !query.trim()} onPress={submitSearch} />
  </View>;
  const ratingWords = ['', '아쉬워요', '조금 아쉬워요', '보통이에요', '좋아요', '아주 좋아요'];
  return <View style={developer ? styles.card : undefined}>
    {developer && <Text accessibilityRole="header" style={styles.body}>앱·서버 연결 시험</Text>}
    {developer && <Button secondary label={open ? '서버 시험 접기' : '서버 연결 시험 열기'} onPress={() => setOpen(!open)} />}
    {open && <>
      {developer && client && !ride && !!stops?.items.length && !arrivals && !route && <StopMap initiallyVisible showSequence={false} stops={mapStops} onSelect={stop => { if (!busy) void run(async () => chooseStopGroup(client, groupOf(stop.name))); }} />}
      {!developer && !ride && showLookup && (hasMap
        ? <View style={{ paddingBottom: 20, backgroundColor: '#E9EEEC' }}>
            <StopMap initiallyVisible compact compactRatio={arrivals || route ? .24 : .32} showSequence={false} stops={mapStops} selectedId={destination} onViewportChange={handleViewport} focus={mapFocus} onSelect={stop => {
              if (busy || !client) return;
              if (route) {
                if (later.some(item => item.routeStopId === stop.routeStopId)) { tap('select'); setDestination(stop.routeStopId); }
                else setError('타는 곳 다음 정류장부터 고를 수 있어요.');
              }
              else if (arrivals) {
                const target = (reachable ?? []).find(item => item.stopId === stop.stopId);
                if (target) { tap('select'); chooseDestination(target.stopId, target.name); }
                else setError('이 정류장에서 갈 수 있는 곳이 아니에요.');
              }
              else void run(async () => chooseStopGroup(client, groupOf(stop.name)));
            }} />
            {!arrivals && !route && <View style={{ position: 'absolute', top: 12, left: 16, right: 16 }}>{searchBar}</View>}
            {/* 위치를 아는 뒤에도 지도를 내 위치로 다시 맞출 수 있게 작은 버튼을 지도 위에 둔다. */}
            {!!origin && !route && <View style={{ position: 'absolute', right: 16, bottom: 60, borderRadius: 24, backgroundColor: tokens.color.surface, borderWidth: 1, borderColor: tokens.color.line, ...elevation.card }}>
              <IconButton icon="locate" label="내 위치로 지도 맞추기" color={tokens.color.routeFg}
                onPress={() => { if (client && !locatingRef.current) void loadNearby(client); }} />
            </View>}
          </View>
        : !arrivals && !route ? <View style={{ paddingHorizontal: 16, paddingTop: 16, gap: 12 }}>
            {searchBar}
            <Card flat style={{ alignItems: 'center', gap: 6, paddingVertical: 22 }}>
              <Icon name="map" size={28} color={tokens.color.routeFg} />
              <T v="bodyStrong">지도는 앱에서 볼 수 있어요</T>
              <T v="caption" style={{ textAlign: 'center' }}>웹에서는 정류장 목록과 거리로 자리를 찾아보세요.</T>
            </Card>
          </View> : null)}
      <View style={developer ? { gap: 12 } : [{ paddingHorizontal: 16, paddingTop: 20, paddingBottom: 8, gap: 16 }, !ride && showLookup && hasMap && { marginTop: -20, borderTopLeftRadius: 28, borderTopRightRadius: 28, backgroundColor: tokens.color.canvas }]}>
      {developer && <Notice>시연 데이터로 이용 흐름을 체험해요. 지도 배경은 실제 지도이며 정류장·버스 정보는 시연용이에요.</Notice>}
      {developer && Platform.OS === 'web' && <Text style={styles.muted}>웹 시험 토큰은 메모리에만 보관해요. 페이지를 새로 열면 새 설치로 연결돼요. 휴대폰은 보안 저장소를 사용해요.</Text>}
      {developer && busy && <ActivityIndicator color={tokens.color.primary} />}
      {!ride && errorNotice}
      {!client ? <>
        {developer && <TextInput accessibilityLabel="시험 서버 주소" autoCapitalize="none" autoCorrect={false} style={styles.input} value={address} onChangeText={setAddress} returnKeyType="done" blurOnSubmit submitBehavior="blurAndSubmit" onSubmitEditing={Keyboard.dismiss} placeholder="https://시험서버 또는 Mac의 로컬 주소:8080" />}
        {!developer && busy && <><Skeleton height={28} radius={8} /><Skeleton /><Skeleton /></>}
        {!address && !developer && <Notice tone="warn" title="서버에 연결할 수 없어요">잠시 후 다시 시도해 주세요.</Notice>}
        {(developer || !busy) && <Button label={developer ? '서버 연결 시작' : '다시 연결하기'} icon={developer ? undefined : 'refresh'} disabled={busy || !address} onPress={() => void run(connect)} />}
      </> : <>
        {developer && <Text style={styles.muted}>시험 서버 연결됨 · {client.origin}</Text>}
        {!ride && !developer && !!notificationNotice && <Notice>{notificationNotice}</Notice>}
        {!ride && !showLookup && <Card>
          <EmptyState icon="route" title="타고 있는 버스가 없어요" body="정류장에서 탈 버스를 골라 보세요.">
            <Button label="정류장 찾기" icon="search" onPress={() => onTabChange?.('map')} />
            <Button variant="text" label="새로고침" icon="refresh" disabled={busy} onPress={() => void run(async () => updateRide(await client.restore(), client))} />
          </EmptyState>
        </Card>}
        {!ride && showLookup && <>
          {(developer || !!error) && <Button secondary label="다시 불러오기" disabled={busy} onPress={() => void run(async () => updateRide(await client.retrySelection(), client))} />}
          {developer && <><TextInput accessibilityLabel="정류장 이름 검색" style={styles.input} value={query} onChangeText={setQuery} /><Button label="정류장 검색" disabled={busy || !query.trim()} onPress={() => void run(searchStops)} /></>}
          {developer && stops && <Text style={styles.muted}>정류장 데이터: {stops.sourceMode}</Text>}

          {!arrivals && !route && <>
            {!developer && (stops?.items.length ? <T v="label" accessibilityRole="header" color={tokens.color.secondary} style={{ marginLeft: 4 }}>출발 정류장을 선택해주세요</T>
              : !stops ? <T v="label" accessibilityRole="header" color={tokens.color.secondary} style={{ marginLeft: 4 }}>출발 정류장을 선택해주세요</T> : null)}
            {!developer && !origin && <Button variant="tonal" icon="locate" label={locating ? '위치 확인 중…' : '현재 위치로 주변 정류장 보기'} disabled={locating} onPress={() => { if (client && !locating) void loadNearby(client); }} />}
            {!developer && busy && !stops && <><Skeleton height={64} /><Skeleton height={64} /></>}
            {stops?.items.length === 0 && <Notice tone="warn" title="검색 결과가 없어요">다른 이름으로 검색해 보세요.</Notice>}
            {developer && stopGroups.map(group => <Button key={group.name} secondary label={`${group.name} · 정류장 ${group.stopIds.join(',')}`} disabled={busy} onPress={() => void run(async () => chooseStopGroup(client, group))} />)}
            {!developer && !!stopGroups.length && <Card flat style={{ paddingVertical: 4, paddingHorizontal: 4, gap: 0 }}>
              <ScrollView nestedScrollEnabled style={{ maxHeight: listMax }} contentContainerStyle={{ gap: 0 }} showsVerticalScrollIndicator>
                {stopGroups.map((group, index) => <View key={group.name}>
                  {index > 0 && <View style={[styles.divider, { marginLeft: 52 }]} />}
                  <Pressable accessibilityRole="button" accessibilityLabel={group.name} disabled={busy} onPress={() => { tap('select'); void run(async () => chooseStopGroup(client, group)); }}
                    style={({ pressed }) => [{ minHeight: 56, flexDirection: 'row', alignItems: 'center', gap: 12, paddingHorizontal: 12, paddingVertical: 8, borderRadius: 14 }, pressed && { backgroundColor: '#F2F7F5' }]}>
                    <Icon name="pin" size={22} color={tokens.color.routeFg} />
                    <View style={{ flex: 1 }}>
                      <T v="bodyStrong">{group.name}</T>
                      {!!origin && !!stopLocations[group.name] && <T v="caption">{formatDistance(distanceMeters(origin, stopLocations[group.name]!))}</T>}
                    </View>
                    <Icon name="chevron" size={18} color={tokens.color.tertiary} />
                  </Pressable>
                </View>)}
              </ScrollView>
            </Card>}
            {!developer && !!recentStops.length && <>
              <T v="label" accessibilityRole="header" color={tokens.color.secondary} style={{ marginLeft: 4 }}>최근 본 정류장</T>
              <Card flat style={{ paddingVertical: 4, paddingHorizontal: 4, gap: 0 }}>
                {recentStops.map((item, index) => <View key={item.name}>
                  {index > 0 && <View style={[styles.divider, { marginLeft: 52 }]} />}
                  <Pressable accessibilityRole="button" accessibilityLabel={`최근 본 정류장 ${item.name}`} disabled={busy} onPress={() => { tap('select'); void run(async () => chooseStopGroup(client!, item)); }}
                    style={({ pressed }) => [{ minHeight: 56, flexDirection: 'row', alignItems: 'center', gap: 12, paddingHorizontal: 12, paddingVertical: 8, borderRadius: 14 }, pressed && { backgroundColor: '#F2F7F5' }]}>
                    <Icon name="clock" size={20} color={tokens.color.routeFg} />
                    <View style={{ flex: 1 }}><T v="bodyStrong">{item.name}</T></View>
                    <Icon name="chevron" size={18} color={tokens.color.tertiary} />
                  </Pressable>
                </View>)}
              </Card>
            </>}
          </>}
          {arrivals && !route && <>
            {!developer && <Card style={{ flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 14 }}>
              <View style={{ width: 44, height: 44, borderRadius: 14, backgroundColor: tokens.color.routeBg, alignItems: 'center', justifyContent: 'center' }}><Icon name="pin" size={24} color={tokens.color.routeFg} filled /></View>
              <View style={{ flex: 1 }}>
                <T v="caption">타는 곳</T>
                <T v="title" accessibilityRole="header">{arrivals.stop.name}</T>
              </View>
              <Button variant="text" size="md" label="변경" accessibilityLabel="정류장 바꾸기" disabled={busy} onPress={() => clearLookup('arrivals')} />
            </Card>}
            {developer ? <Notice>도착 데이터: {arrivals.meta.sourceMode} · 최신 여부: {arrivals.meta.freshnessState} · 원천시각 {arrivals.meta.observedAt ?? '확인 불가'} · 수신시각 {arrivals.meta.fetchedAt}</Notice>
              : arrivals.meta.freshnessState === 'FRESH'
                ? null
                : arrivals.meta.freshnessState === 'STALE'
                  ? <Notice tone="warn" title="도착 정보를 다시 불러와 주세요" action={<Button variant="tonal" size="md" icon="refresh" label="새로고침" disabled={busy} onPress={() => void run(async () => chooseStopGroup(client, boardGroup ?? { name: arrivals.stop.name, stopIds: [arrivals.stop.stopId] }))} />}>정보가 오래돼서 도착 시간을 숨겼어요.</Notice>
                  : <Notice tone="info" title="도착 시간을 확인할 수 없어요" action={<Button variant="tonal" size="md" icon="refresh" label="새로고침" disabled={busy} onPress={() => void run(async () => chooseStopGroup(client, boardGroup ?? { name: arrivals.stop.name, stopIds: [arrivals.stop.stopId] }))} />}>지금은 도착 예정 시간을 제공하지 않아요. 버스는 목록에서 고를 수 있어요.</Notice>}
            {!developer && <>
              {!dest && <>
                <SectionTitle>도착 정류장을 선택해주세요</SectionTitle>
                {!reachable && <Skeleton height={56} radius={14} />}
                {!!reachable?.length && <>
                  <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8, backgroundColor: tokens.color.surface, borderRadius: 16, paddingLeft: 14, paddingRight: 6, paddingVertical: 6, borderWidth: 1, borderColor: tokens.color.line }}>
                    <Icon name="search" size={20} color={tokens.color.tertiary} />
                    <TextInput accessibilityLabel="도착지 이름 검색" placeholder="도착지 이름 검색" placeholderTextColor={tokens.color.tertiary}
                      style={{ flex: 1, minWidth: 0, minHeight: 44, fontFamily: font.regular, fontSize: 16, color: tokens.color.ink }}
                      value={destFilter} onChangeText={setDestFilter} returnKeyType="search" />
                    {!!destFilter && <IconButton icon="x" label="검색어 지우기" color={tokens.color.tertiary} onPress={() => setDestFilter('')} />}
                  </View>
                </>}
                {!!shownDestinations.length && <Card flat style={{ paddingVertical: 4, paddingHorizontal: 4, gap: 0 }}>
                  <ScrollView nestedScrollEnabled style={{ maxHeight: listMax }} contentContainerStyle={{ gap: 0 }} showsVerticalScrollIndicator>
                  {shownDestinations.map((item, index) => <View key={item.stopId}>
                    {index > 0 && <View style={[styles.divider, { marginLeft: 52 }]} />}
                    <Pressable accessibilityRole="button" accessibilityLabel={`${item.name}, ${item.stopsAway}정거장, 버스 ${item.routeCount}개`} disabled={busy} onPress={() => { tap('select'); chooseDestination(item.stopId, item.name); }}
                      style={({ pressed }) => [{ minHeight: 56, flexDirection: 'row', alignItems: 'center', gap: 12, paddingHorizontal: 12, paddingVertical: 8, borderRadius: 14 }, pressed && { backgroundColor: '#F2F7F5' }]}>
                      <Icon name="flag" size={20} color={tokens.color.routeFg} />
                      <View style={{ flex: 1 }}>
                        <T v="bodyStrong">{item.name}</T>
                        {!!origin && !!item.location && <T v="caption">{formatDistance(distanceMeters(origin, item.location))}</T>}
                      </View>
                      <Icon name="chevron" size={18} color={tokens.color.tertiary} />
                    </Pressable>
                  </View>)}
                  </ScrollView>
                </Card>}
                {!!destMatches.length && destMatches.length > destLimit && <Button variant="tonal" size="md" label={`도착지 더 보기 (${destMatches.length - destLimit}곳)`} disabled={busy} onPress={() => setDestLimit(value => value + 20)} />}
                {!!reachable?.length && !destMatches.length && <Notice tone="warn" title="검색 결과가 없어요">다른 이름으로 검색해 보세요.</Notice>}
                {reachable?.length === 0 && <Notice tone="warn" title="갈 수 있는 곳이 없어요">이 정류장에서 내릴 곳까지 가는 버스가 없어요. 정류장을 바꿔 보세요.</Notice>}
              </>}
              {!!dest && <Card style={{ flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 14 }}>
                <View style={{ width: 44, height: 44, borderRadius: 14, backgroundColor: tokens.color.routeBg, alignItems: 'center', justifyContent: 'center' }}><Icon name="flag" size={22} color={tokens.color.routeFg} filled /></View>
                <View style={{ flex: 1 }}><T v="caption">내리는 곳</T><T v="title" accessibilityRole="header">{dest.name}</T></View>
                <Button variant="text" size="md" label="변경" accessibilityLabel="내릴 정류장 바꾸기" disabled={busy} onPress={() => { setDest(null); setMatches(null); }} />
              </Card>}
            </>}
            {!developer && busy && <Skeleton height={140} radius={20} />}
            {!arrivals.arrivals.length && <Card><EmptyState icon="bus" title="곧 오는 버스가 없어요" body="잠시 후 다시 확인해 보세요.">
              {!developer && <Button variant="tonal" icon="refresh" label="새로고침" disabled={busy} onPress={() => void run(async () => chooseStopGroup(client, boardGroup ?? { name: arrivals.stop.name, stopIds: [arrivals.stop.stopId] }))} />}
            </EmptyState></Card>}
            {!developer && !!dest && busList.length > 0 && <SectionTitle>이 버스로 갈 수 있어요</SectionTitle>}
            {!developer && !!dest && !!matches && matches.length === 0 && <Card><EmptyState icon="bus" title="이 정류장에서 갈 수 있는 버스가 없어요" body="내릴 정류장을 바꾸거나 다른 정류장에서 타 보세요.">
              <Button variant="tonal" icon="refresh" label="도착지 바꾸기" disabled={busy} onPress={() => { setDest(null); setMatches(null); }} />
            </EmptyState></Card>}
            {!!dest && shownBuses.map(({ bus, match }, index) => {
              const name = names[index] ?? bus.routeNo;
              const fresh = arrivals.meta.freshnessState === 'FRESH';
              const minutes = fresh && bus.etaSeconds !== null ? Math.ceil(bus.etaSeconds / 60) : null;
              const selectable = !!match && !busy;
              const meta = vehicleName(bus.vehicle?.vehicleNo) ?? '차량 정보 없음';
              const key = `${bus.routeId}:${bus.direction?.code}:${bus.vehicle?.vehicleId ?? index}`;
              const choose = () => { if (match) startRide(match); };
              if (developer) return <Card key={key}>
                <Text style={styles.body}>{bus.routeNo} · {minutes !== null ? `약 ${minutes}분` : '시간 확인 불가'} · {meta}</Text>
                <Button secondary label={`서버 후보 ${index + 1} 선택`} disabled={busy || !selectable} onPress={choose} />
                {bus.vehicle && bus.direction && bus.boardingRouteStopId && <Button secondary label={`차량 지정 없이 후보 ${index + 1} 노선 선택`} disabled={busy} onPress={() => void run(async () => {
                  const generation = clearLookup('route');
                  const result = await lookupResponse(client.route(bus.routeId, bus.direction!.code));
                  if (generation !== lookupGeneration.current) return;
                  setRoute(result); setCandidate({ ...bus, vehicle: null, vehicleMatch: 'UNCERTAIN' }); setDestination(null);
                })} />}
              </Card>;
              const tag = name !== bus.routeNo ? (name.startsWith(bus.routeNo) ? name.replace(bus.routeNo, '').trim() : name.replace(` ${bus.routeNo}`, ' 버스')) : null;
              return <Pressable key={key} accessibilityRole="button" accessibilityState={{ disabled: busy || !selectable }} disabled={busy || !selectable}
                accessibilityLabel={`${name}, ${minutes !== null ? `도착 예정 약 ${minutes}분` : bus.remainingStops !== null && bus.remainingStops !== undefined ? `남은 정류장 ${bus.remainingStops}개` : fresh ? '도착 예정 정보 없음' : '새로고침 필요'}${match ? `, 정류장 ${match.stopsToDest}개 이동` : ''}, ${meta}${selectable ? `, ${name}번 타기` : ', 내릴 곳을 먼저 골라 주세요'}`}
                onPress={() => { tap('select'); choose(); }}
                style={({ pressed }) => [styles.card, elevation.card, { gap: 10 }, pressed && { backgroundColor: '#F1F6F4', transform: [{ scale: 0.99 }] }]}>
                <View style={{ flexDirection: 'row', alignItems: 'flex-start', gap: 12, flexWrap: 'wrap' }}>
                  <View style={{ flex: 1, minWidth: 140, gap: 8 }}>
                    <View style={{ flexDirection: 'row', gap: 6, flexWrap: 'wrap', alignItems: 'center' }}>
                      <RouteBadge routeNo={bus.routeNo} size="lg" />
                      {!!tag && <Chip label={tag} tone="neutral" />}
                      {minutes !== null && minutes <= 3 && <Chip label="곧 도착" icon="clock" tone="peach" />}
                    </View>
                    <T v="caption">{meta}</T>
                    {!!match && <T v="caption" color={tokens.color.routeFg}>정류장 {match.stopsToDest}개 이동</T>}
                  </View>
                  <View style={{ alignItems: 'flex-end', marginLeft: 'auto' }}>
                    <T v="caption">{minutes !== null ? '도착 예정' : bus.remainingStops !== null && bus.remainingStops !== undefined ? '남은 정류장' : '도착 예정'}</T>
                    {minutes !== null
                      ? <Text maxFontSizeMultiplier={2.2} style={[type.number, { fontSize: 26, lineHeight: 32, color: tokens.color.ink }]}>{minutes}<Text style={{ fontFamily: font.bold, fontSize: 17 }}>분</Text></Text>
                      : bus.remainingStops !== null && bus.remainingStops !== undefined
                        ? <Text maxFontSizeMultiplier={2.2} style={[type.number, { fontSize: 22, lineHeight: 30, color: tokens.color.ink }]}>{bus.remainingStops}<Text style={{ fontFamily: font.bold, fontSize: 15 }}>정거장 전</Text></Text>
                        : <T v="label" color={fresh ? tokens.color.warn : tokens.color.secondary} style={{ marginTop: 6 }}>{fresh ? '정보 없음' : arrivals.meta.freshnessState === 'STALE' ? '새로고침 필요' : '시간 미제공'}</T>}
                  </View>
                </View>
                {bus.vehicleMatch === 'CONFIRMED' ? <RatingSummary summary={bus.ratingSummary} /> : <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}><Icon name="star" size={16} color={tokens.color.tertiary} /><T v="caption">평점 정보 없음</T></View>}
                <View style={styles.divider} />
                {selectable
                  ? <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}><T v="label" color={tokens.color.primaryText}>{name}번 타기</T><Icon name="chevron" size={20} color={tokens.color.primaryText} /></View>
                  : <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}><Icon name="flag" size={18} color={tokens.color.tertiary} /><T v="label" color={tokens.color.secondary} style={{ flex: 1 }}>{dest ? '이 버스로는 내릴 곳에 갈 수 없어요' : '내릴 곳을 먼저 골라 주세요'}</T></View>}
              </Pressable>;
            })}
            {!!dest && sortedBuses.length > busLimit && <Button variant="tonal" size="md" label={`버스 더 보기 (${sortedBuses.length - busLimit}개)`} disabled={busy} onPress={() => setBusLimit(value => value + 10)} />}
          </>}

          {route && candidate && <>
            <Card style={{ gap: 10 }}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                <RouteBadge routeNo={candidate.routeNo} size="lg" />
                {candidateName !== candidate.routeNo && <Chip label={candidateName.replace(candidate.routeNo, '').trim() || candidateName} tone="neutral" />}
              </View>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}><Icon name="pin" size={18} color={tokens.color.routeFg} /><T v="bodyStrong" style={{ flex: 1 }}>{boarding?.name ?? arrivals?.stop.name ?? '타는 곳'}에서 타요</T></View>
            </Card>
            <SectionTitle>도착 정류장을 선택해주세요</SectionTitle>
            {(developer || tab !== 'map') && <StopMap initiallyVisible key={`${route.routeId}:${route.direction.code}`} stops={route.stops} selectedId={destination} onSelect={stop => {
              if (busy) return;
              if (later.some(item => item.routeStopId === stop.routeStopId)) setDestination(stop.routeStopId);
              else setError('타는 곳 다음 정류장부터 고를 수 있어요.');
            }} />}
            {!boarding && <Notice tone="warn" title="이 버스는 고를 수 없어요">다른 버스를 골라 주세요.</Notice>}
            {boarding && !later.length && <Notice tone="warn" title="마지막 정류장이에요">다른 버스나 정류장을 골라 주세요.</Notice>}
            {later.map(stop => developer
              ? <Button key={stop.routeStopId} secondary selected={destination === stop.routeStopId} label={`${stop.name} · ${stop.sequence}번째`} disabled={busy} onPress={() => setDestination(stop.routeStopId)} />
              : <ListRow key={stop.routeStopId} title={stop.name} detail={`${stop.sequence - boarding!.sequence}정거장`} selected={destination === stop.routeStopId} disabled={busy} onPress={() => setDestination(stop.routeStopId)} />)}
            <Button label={developer ? '이 목적지로 선택' : '여기서 내릴게요'} icon={developer ? undefined : 'flag'} haptic="success" disabled={busy || !boarding || !destination} accessibilityHint={destination ? undefined : '먼저 내릴 정류장을 골라 주세요'} onPress={() => void run(async () => {
              if (!later.some(stop => stop.routeStopId === destination)) throw new Error('내릴 정류장을 다시 골라 주세요.');
              const result = await client.select({ boardingRouteStopId: boarding!.routeStopId, destinationRouteStopId: destination!, candidateVehicleId: candidate.vehicle?.vehicleId ?? null });
              setScore(null); setCodes([]); setText(''); await updateRide(result, client);
            })} />
            {!developer && <View style={{ flexDirection: 'row', justifyContent: 'center', flexWrap: 'wrap' }}>
              <Button variant="text" size="md" label="버스 다시 고르기" disabled={busy} onPress={() => clearLookup('route')} />
              <Button variant="text" size="md" label="정류장 바꾸기" disabled={busy} onPress={() => clearLookup('arrivals')} />
            </View>}
          </>}
          {developer && (arrivals || route) && <Button variant="text" label="다른 정류장 선택" onPress={() => clearLookup('arrivals')} disabled={busy} />}
        </>}

        {ride && <Card style={{ gap: 14 }}>
          <RideJourney developer={developer} key={ride.rideId} api={client} ride={ride} route={rideRoute} busy={busy} confirmedAt={confirmedAt} lastReceivedAt={lastReceivedAt} run={run} onRide={next => updateRide(next, client)} onRefresh={() => void run(async () => updateRide(await client.restore(), client))} />
          {ride.status === 'RIDING' && RideLive.available && <View style={{ gap: 8 }}>
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}><Icon name="bell" size={16} color={tokens.color.tertiary} /><T v="caption" style={{ flex: 1 }}>{overlayAllowed ? '다른 앱을 쓰는 동안 화면 위쪽에 남은 정거장이 떠 있어요' : '다른 앱을 쓰는 동안에도 상단 알림에서 남은 정류장을 볼 수 있어요'}</T></View>
            {!overlayAllowed && <Button variant="tonal" size="md" icon="route" label="화면 위에 남은 정거장 띄우기" accessibilityHint="다른 앱 위에 표시 권한 설정 화면이 열려요" onPress={() => RideLive.openOverlaySettings()} />}
            {!RideLive.batteryIgnored() && <Button variant="tonal" size="md" icon="refresh" label="백그라운드에서도 표시 유지" accessibilityHint="배터리 최적화 예외를 요청하는 화면이 열려요" onPress={() => { RideLive.requestBatteryExemption(); setOverlayAllowed(RideLive.canDrawOverlays()); }} />}
          </View>}
          {ride.status !== 'COMPLETED' && errorNotice}
          {!rating && ride.rating.submitted && <Notice title="이미 평가했어요">평가는 한 번만 남길 수 있어요.</Notice>}
          {ride.status !== 'COMPLETED' && !active && <Button secondary label="처음으로" icon="map" accessibilityHint="지도 탭으로 돌아가요" disabled={busy} onPress={resetRide} />}
          {ride.status === 'COMPLETED' && !(ride.rating.canSubmit && !rating) && !rating && <Button secondary label="처음으로" icon="map" accessibilityHint="지도 탭으로 돌아가요" disabled={busy} onPress={resetRide} />}
        </Card>}

        {ride?.status === 'COMPLETED' && ride.rating.canSubmit && !rating && <Card style={{ gap: 14 }}>
          <SectionTitle>이번 버스는 어땠나요?</SectionTitle>
          <View style={{ flexDirection: 'row', justifyContent: 'space-between', flexWrap: fontScale > 1.3 ? 'wrap' : 'nowrap', gap: 4 }}>{[1,2,3,4,5].map(value => {
            const on = score !== null && value <= score;
            return <Pressable key={value} accessibilityRole="button" accessibilityLabel={`${value}점, ${ratingWords[value]}${score === value ? ', 선택됨' : ''}`} accessibilityState={{ selected: score === value, disabled: busy || pendingRating }} disabled={busy || pendingRating}
              onPress={() => { tap('select'); editRating({ score: value, reasonCodes: codes, otherText: text }); }}
              style={({ pressed }) => [{ flex: fontScale > 1.3 ? undefined : 1, width: fontScale > 1.3 ? '30%' : undefined, minHeight: 64, alignItems: 'center', justifyContent: 'center', borderRadius: 14, gap: 2 }, pressed && { backgroundColor: tokens.color.tint }]}>
              <Icon name="star" size={38} color={on ? tokens.color.star : tokens.color.starOff} filled={on} strokeWidth={1.8} />
              <Text maxFontSizeMultiplier={2} style={{ fontFamily: score === value ? font.bold : font.regular, fontSize: 13, lineHeight: 18, color: score === value ? tokens.color.ink : tokens.color.tertiary }}>{value}점</Text>
            </Pressable>;
          })}</View>
          <T v="bodyStrong" color={score ? tokens.color.ink : tokens.color.tertiary} style={{ textAlign: 'center' }} accessibilityLiveRegion="polite">{score ? `${score}점 · ${ratingWords[score]}` : '별을 눌러 주세요'}</T>
          {score !== null && score < 5 && <>
            <View style={styles.divider} />
            <T v="label">어떤 점이 아쉬웠나요?</T>
            {reasons.map(reason => <ListRow key={reason.code} title={reason.label} selected={codes.includes(reason.code)} disabled={busy || pendingRating} onPress={() => editRating({ score, reasonCodes: codes.includes(reason.code) ? codes.filter(code => code !== reason.code) : [...codes, reason.code], otherText: text })} />)}
            {codes.includes('OTHER') && <View style={{ gap: 6 }}>
              <T v="label">자세히 알려 주세요</T>
              <T v="caption">다른 사람에게 공개되지 않아요. 이름이나 연락처는 적지 말아 주세요.</T>
              <TextInput accessibilityLabel="기타 사유, 1자에서 100자" multiline style={[styles.input, { minHeight: 88, textAlignVertical: 'top' }]} value={text} editable={!busy && !pendingRating} returnKeyType="done" blurOnSubmit submitBehavior="blurAndSubmit" onSubmitEditing={Keyboard.dismiss} onChangeText={otherText => editRating({ score, reasonCodes: codes, otherText })} placeholder="예: 안내 방송이 잘 들리지 않았어요" placeholderTextColor={tokens.color.tertiary} />
              <T v="caption" style={{ alignSelf: 'flex-end' }}>{[...text].length}/100</T>
            </View>}
          </>}
          {draftSaved && <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}><Icon name="check" size={16} color={tokens.color.tertiary} /><T v="caption" style={{ flex: 1 }}>작성 중인 내용은 자동으로 저장돼요</T></View>}
          {pendingRating && <Notice tone="warn" title="전송됐는지 확인하지 못했어요">같은 내용으로 다시 보내 주세요.</Notice>}
          {errorNotice}
          <Button label={pendingRating ? '다시 보내기' : '평가 보내기'} haptic="success" disabled={busy || (score === null && !pendingRating)} accessibilityHint={score === null && !pendingRating ? '먼저 별점을 골라 주세요' : undefined} onPress={() => void run(async () => {
            if (!score || (score < 5 && !codes.length)) throw new Error(score ? '아쉬운 점을 하나 이상 골라 주세요.' : '별점을 먼저 골라 주세요.');
            const other = score < 5 && codes.includes('OTHER') ? text.trim() : null;
            if (other !== null && (!other || [...other].length > 100 || /[\u0000-\u001f\u007f]/u.test(text))) throw new Error('100자 이내로 한 줄만 적어 주세요.');
            try {
              setRating(await client.rate(ride.rideId, { score, reasonCodes: score === 5 ? [] : codes, otherText: other }));
              await client.forgetRide();
              setScore(null); setCodes([]); setText(''); setDraftSaved(false); tap('success');
            } finally { setPendingRating(!!await client.pendingRating(ride.rideId)); }
          })} />
          <View style={{ flexDirection: 'row', justifyContent: 'center', flexWrap: 'wrap' }}>
            {!draftSaved && !pendingRating && score !== null && <Button variant="text" size="md" label="임시 저장" disabled={busy} onPress={() => editRating({ score, reasonCodes: codes, otherText: text })} />}
            <Button variant="text" size="md" label="다음에 할게요" disabled={busy} onPress={() => {
              // 처음으로와 같은 상태로 만든다: 평가 초안·미전송 평가·이용 id를 모두 버린다.
              if (ride) void client?.discardFinishedRide(ride.rideId);
              setRide(null); setScore(null); setCodes([]); setText(''); setDraftSaved(false); setPendingRating(false);
              clearLookup('stops'); onTabChange?.('map');
              if (query.trim()) void run(searchStops);
            }} />
          </View>
        </Card>}

        {rating && <Card style={{ alignItems: 'center', gap: 10, paddingVertical: 28 }}>
          <View accessible accessibilityRole="summary" accessibilityLiveRegion="assertive" accessibilityLabel={`평가를 보냈어요. ${rating.score}점. ${exclusion}`} style={{ alignItems: 'center', gap: 10 }}>
            <View style={{ width: 72, height: 72, borderRadius: 36, backgroundColor: tokens.color.routeBg, alignItems: 'center', justifyContent: 'center' }}><Icon name="check" size={40} color={tokens.color.routeFg} strokeWidth={3} /></View>
            <T v="title" accessibilityRole="header">평가해 주셔서 고마워요</T>
            <T v="caption">저장한 점수</T>
            <View style={{ flexDirection: 'row', gap: 2 }}>{[1,2,3,4,5].map(value => <Icon key={value} name="star" size={22} color={value <= rating.score ? tokens.color.star : tokens.color.starOff} filled={value <= rating.score} />)}</View>
            <T v="headline">{rating.score}점 · {ratingWords[rating.score]}</T>
            <T v="body" color={tokens.color.secondary} style={{ textAlign: 'center' }}>{exclusion}</T>
          </View>
          <View style={{ alignSelf: 'stretch', marginTop: 8 }}><Button label="처음으로" icon="search" accessibilityHint="지도 탭으로 돌아가요" disabled={busy} onPress={resetRide} /></View>
        </Card>}

        {developer && <View style={{ gap: 4 }}>
                    {!!notificationNotice && <Notice>{notificationNotice}</Notice>}
          <Card flat style={{ paddingVertical: 6, paddingHorizontal: 6, gap: 0 }}>
            <Pressable accessibilityRole="button" accessibilityLabel={developer ? '서버에서 이용 상태 복구' : '새로고침'} disabled={busy} onPress={() => { tap('select'); void run(async () => updateRide(await client.restore(), client)); }}
              style={({ pressed }) => [{ minHeight: 56, flexDirection: 'row', alignItems: 'center', gap: 12, paddingHorizontal: 12, borderRadius: 14 }, pressed && { backgroundColor: '#F1F6F4' }]}>
              <Icon name="refresh" size={22} color={tokens.color.routeFg} />
              <View style={{ flex: 1 }}><T v="bodyStrong">{developer ? '서버에서 이용 상태 복구' : '새로고침'}</T><T v="caption">이동 상태를 다시 불러와요</T></View>
              <Icon name="chevron" size={20} color={tokens.color.tertiary} />
            </Pressable>
          </Card>
        </View>}
      </>}
      </View>
    </>}
  </View>;
}
