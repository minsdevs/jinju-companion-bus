import React, { useEffect, useRef, useState } from 'react';
import { Platform, ScrollView, Text, useWindowDimensions, View } from 'react-native';
import type { components } from './api.generated';
import type { ServerClient } from './serverClient';
import { readBoardLocation } from './deviceLocation';
import { destinationOptions, rideProgress } from './ridePresentation';
import { distanceMeters } from './routePlan';
import { Button, Chip, font, Icon, ListRow, Notice, RouteBadge, styles, T, tokens } from './ui';
type S = components['schemas'];
const INITIAL_LOCATION_NOTE = '';
/** 서버 판정 기준(jinjubus.gps.evidence-max-distance-m)과 같은 값으로 먼저 거절한다. */
const GPS_MAX_DISTANCE_M = 100;
export function RideJourney({ api, ride, route, busy, confirmedAt, lastReceivedAt, run, onRide, developer = false, gps = null, onRefresh }: { developer?: boolean;
  api: ServerClient; ride: S['Ride']; route: S['RouteStops'] | null; busy: boolean; confirmedAt: string | null; lastReceivedAt: string | null;
  run: (action: () => Promise<void>) => Promise<void>; onRide: (ride: S['Ride']) => Promise<void>;
  gps?: { lat: number; lng: number } | null; onRefresh?: () => void;
}) {
  const { height: windowHeight } = useWindowDimensions();
  // 운행 경로는 기기 높이에 맞춰 제한하고 그 안에서 스크롤한다.
  const routeListMax = Math.max(200, Math.min(380, windowHeight * 0.42));
  const mounted = useRef(true);
  useEffect(() => { mounted.current = true; return () => { mounted.current = false; }; }, []);
  const [menu, setMenu] = useState(false);
  const [editing, setEditing] = useState(false);
  const [selected, setSelected] = useState<string | null>(null);
  const [locationNote, setLocationNote] = useState(INITIAL_LOCATION_NOTE);
  const progress = rideProgress(ride, route, !!confirmedAt);
  // 서버 진행 정보가 없으면 내 위치에서 가장 가까운 앞 정류장으로 보정한다(추정).
  const gpsAhead = progress.remaining === null && gps && route
    ? nearestAhead(route.stops, gps, ride.destination.routeStopId) : null;
  const options = destinationOptions(ride, route);
  const active = ride.status === 'SELECTED' || ride.status === 'RIDING';
  const statusLabel = { SELECTED: '탑승 전', RIDING: '타고 가는 중', COMPLETED: '하차 완료', CANCELLED: '취소됨', EXPIRED: '시간 만료' }[ride.status];
  const vehicle = ride.vehicle?.vehicleNo?.replace(/^DEMO-V(\d+)$/, '$1호차') ?? '차량 정보 없음';
  const node = (kind: 'start' | 'end') => <View style={{ width: 28, alignItems: 'center', paddingTop: 2 }}>
    {kind === 'start'
      ? <View style={{ width: 16, height: 16, borderRadius: 8, borderWidth: 3, borderColor: tokens.color.accent, backgroundColor: '#FFFFFF', marginTop: 4 }} />
      : <View style={{ width: 28, height: 28, borderRadius: 14, backgroundColor: tokens.color.routeBg, alignItems: 'center', justifyContent: 'center' }}><Icon name="flag" size={16} color={tokens.color.routeFg} filled strokeWidth={2.2} /></View>}
  </View>;
  const boardManually = () => void run(async () => onRide(await api.board(ride.rideId)));
  return <>
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
      <RouteBadge routeNo={ride.route.routeNo} size="lg" />
      <View accessible accessibilityLabel={`상태 ${statusLabel}`} style={{ marginLeft: 'auto' }}><Chip label={statusLabel} tone={ride.status === 'RIDING' ? 'sky' : ride.status === 'SELECTED' ? 'lilac' : ride.status === 'COMPLETED' ? 'tint' : 'neutral'} icon={ride.status === 'COMPLETED' ? 'check' : ride.status === 'RIDING' ? 'bus' : undefined} /></View>
      {developer && <Text style={styles.muted}>이용 상태: {ride.status} · {ride.sourceMode}</Text>}
    </View>
    <View accessible accessibilityLabel={`${ride.boarding.name}에서 타고 ${ride.destination.name}에서 내려요`}>
      <View style={{ flexDirection: 'row', gap: 10 }}>{node('start')}<View style={{ flex: 1, paddingBottom: 10 }}><T v="caption">타는 곳</T><T v="bodyStrong">{ride.boarding.name}</T></View></View>
      <View style={{ position: 'absolute', left: 12.5, top: 24, bottom: 30, width: 3, borderRadius: 2, backgroundColor: tokens.color.tint }} />
      <View style={{ flexDirection: 'row', gap: 10 }}>{node('end')}<View style={{ flex: 1 }}><T v="caption">내리는 곳</T><T v="display" accessibilityRole="header">{ride.destination.name}</T></View></View>
    </View>
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}><Icon name="bus" size={16} color={tokens.color.tertiary} /><T v="caption" style={{ flex: 1 }}>{vehicle}{ride.verification.result === 'CONFIRMED' ? ' · 차량 확인됨' : ''}</T></View>
    {!confirmedAt && active && <Notice tone="warn" title="최신 상태를 불러오지 못했어요">아래 ‘새로고침’을 눌러 주세요.</Notice>}
    {ride.status === 'RIDING' && <>
      <View style={{ padding: 16, borderRadius: 18, backgroundColor: tokens.color.sky, gap: 4 }}>
        <Text maxFontSizeMultiplier={2} style={{ fontFamily: font.semibold, fontSize: 14, lineHeight: 20, color: tokens.color.skyText }}>{progress.remaining === 0 ? '이번 정류장' : '다음 정류장'}</Text>
        <Text maxFontSizeMultiplier={2.2} style={{ fontFamily: font.extrabold, fontSize: 24, lineHeight: 32, letterSpacing: -0.5, color: tokens.color.ink }}>{progress.remaining === 0 ? ride.destination.name : progress.next?.name ?? gpsAhead?.next.name ?? '확인 중'}</Text>
        {(progress.remaining ?? gpsAhead?.remaining) !== null && (progress.remaining ?? gpsAhead?.remaining) !== undefined && <Text maxFontSizeMultiplier={2} style={{ fontFamily: font.semibold, fontSize: 15, lineHeight: 22, color: tokens.color.skyText }}>{(progress.remaining ?? gpsAhead?.remaining) === 0 ? '이번 정류장에서 내려요' : `내릴 곳까지 ${progress.remaining ?? gpsAhead?.remaining}정거장${progress.remaining === null ? ' · 내 위치 기준' : ''}`}</Text>}
      </View>
      {onRefresh && <Button variant="tonal" size="md" icon="refresh" label="새로고침" disabled={busy} onPress={onRefresh} />}
      {developer && <Text style={styles.muted}>마지막 서버 확인(기기 수신시각): {lastReceivedAt ?? '미확인'}{ride.progress ? ` · 원천 관측시각: ${ride.progress.meta.observedAt ?? '미확인'} · 원천 수신시각: ${ride.progress.meta.fetchedAt}` : ''}</Text>}
      {progress.passed && <Notice tone="warn" title="내릴 곳을 지난 것 같아요">내렸다면 ‘내렸어요’를 눌러 주세요.</Notice>}
      {!route && <Notice tone="warn" title="노선 정보를 불러오지 못했어요">하차 버튼은 그대로 쓸 수 있어요.</Notice>}
      <Button label="내렸어요" icon="check" haptic="success" disabled={busy} onPress={() => void run(async () => onRide(await api.complete(ride.rideId)))} />
      {progress.stops.length > 0 && <View style={{ gap: 0 }}>
        <T v="label" color={tokens.color.secondary} style={{ marginBottom: 8 }}>운행 경로</T>
        <ScrollView nestedScrollEnabled showsVerticalScrollIndicator style={{ maxHeight: routeListMax }} contentContainerStyle={{ gap: 0 }}>
        {progress.stops.map((stop, index) => {
          const isDestination = stop.routeStopId === ride.destination.routeStopId;
          const isCurrent = stop.routeStopId === progress.current?.routeStopId;
          const passed = !!progress.current && stop.sequence < progress.current.sequence;
          const last = index === progress.stops.length - 1;
          return <View key={stop.routeStopId} style={{ flexDirection: 'row', gap: 12, minHeight: 40 }}>
            <View style={{ width: 20, alignItems: 'center' }}>
              <View style={{ width: isCurrent || isDestination ? 16 : 12, height: isCurrent || isDestination ? 16 : 12, borderRadius: 8, marginTop: isCurrent || isDestination ? 3 : 5, backgroundColor: isDestination ? tokens.color.accent : isCurrent ? '#FFFFFF' : passed ? tokens.color.starOff : '#FFFFFF', borderWidth: isCurrent ? 4 : 2, borderColor: isCurrent ? tokens.color.skyText : isDestination ? tokens.color.accent : tokens.color.border }} />
              {!last && <View style={{ flex: 1, width: 2, backgroundColor: passed ? tokens.color.border : tokens.color.line, marginVertical: 2 }} />}
            </View>
            <T v={isCurrent || isDestination ? 'bodyStrong' : 'body'} color={isCurrent ? tokens.color.skyText : isDestination ? tokens.color.routeFg : passed ? tokens.color.tertiary : tokens.color.ink} style={{ flex: 1, paddingBottom: 12 }}>
              {stop.name}{isDestination ? ' · 내리는 곳' : ''}{isCurrent ? ' · 지금' : ''}
            </T>
          </View>;
        })}
        </ScrollView>
      </View>}
    </>}
    {ride.status === 'SELECTED' && <>
      {ride.vehicle === null && <Notice title="차량 정보가 없어요">탑승은 할 수 있지만 평점에는 반영되지 않아요.</Notice>}
      <Button label="버스에 탔어요" icon="bus" haptic="success" disabled={busy} onPress={boardManually} />
      {Platform.OS !== 'web' && <View style={{ gap: 10, padding: 14, borderRadius: 16, backgroundColor: tokens.color.canvas }}>
        <View style={{ flexDirection: 'row', gap: 10, alignItems: 'flex-start' }}>
          <Icon name="locate" size={22} color={tokens.color.primary} />
          <View style={{ flex: 1, gap: 2 }}>
            <T v="label">위치와 함께 탑승하기</T>
            <T v="caption">지금 위치를 한 번만 보내 탑승을 함께 기록해요. 위치는 저장하지 않아요.</T>
          </View>
        </View>
        <Button variant="secondary" size="md" label="위치와 함께 탑승" disabled={busy} onPress={() => void run(async () => {
          setLocationNote('위치를 확인하고 있어요…');
          let sample: Awaited<ReturnType<typeof readBoardLocation>>;
          try {
            sample = await readBoardLocation();
          } catch {
            if (!mounted.current) return;
            setLocationNote('');
            throw new Error('위치를 확인하지 못했어요. ‘버스에 탔어요’로 계속할 수 있어요.');
          }
          if (!mounted.current) return;
          if (!sample) { setLocationNote('위치 권한이 꺼져 있어요. ‘버스에 탔어요’로 계속할 수 있어요.'); return; }
          // 탑승 전에 정류장과의 거리를 먼저 확인한다. 너무 멀면 탑승을 거절하고 다시 시도하게 한다.
          const boardingStop = route?.stops.find(stop => stop.routeStopId === ride.boarding.routeStopId);
          if (boardingStop?.location) {
            const away = Math.round(distanceMeters(sample.location, boardingStop.location));
            if (away > GPS_MAX_DISTANCE_M) {
              setLocationNote(`탑승 정류장에서 ${away}m 떨어져 있어요. 정류장 근처에서 다시 시도해 주세요.`);
              return;
            }
          }
          setLocationNote('위치를 확인했어요.');
          let boarded: S['Ride'];
          try { boarded = await api.board(ride.rideId, sample.location); }
          catch { throw new Error('탑승을 확인하지 못했어요. 새로고침 후 다시 시도해 주세요.'); }
          await onRide(boarded);
        })} />
        {!!locationNote && <T v="caption" accessibilityLiveRegion="polite">{locationNote}</T>}
      </View>}
    </>}
    {ride.status === 'RIDING' && !!locationNote && <T v="caption" accessibilityLiveRegion="polite">{locationNote}</T>}
    {ride.status === 'RIDING' && ride.verification.gpsEvidence === 'CONTRADICTS' && <Notice tone="warn" title="위치가 탑승 정류장과 멀어요">차량 확인이 취소되어 이번 평가는 공개 평점에 반영되지 않아요.</Notice>}
    {active && <View style={{ gap: 8 }}>
      <View style={styles.divider} />
      <View style={{ flexDirection: 'row', gap: 8, flexWrap: 'wrap' }}>
        <View style={{ flexGrow: 1, flexBasis: 140 }}><Button variant="tonal" size="md" label={editing ? '닫기' : '내릴 곳 변경'} disabled={busy} onPress={() => { setEditing(!editing); setMenu(false); setSelected(null); }} /></View>
        <View style={{ flexGrow: 1, flexBasis: 140 }}><Button variant="tonal" size="md" icon="x" label={menu ? '닫기' : '이용 종료'} accessibilityLabel={menu ? '이용 종료 메뉴 닫기' : '이용 종료'} disabled={busy} onPress={() => { setMenu(!menu); setEditing(false); }} /></View>
      </View>
      {editing && <View style={{ gap: 8, paddingTop: 4 }}>
        <T v="caption">타는 곳 다음 정류장부터 고를 수 있어요.</T>
        {!options.length && <Notice tone="warn" title="정류장 목록을 불러오지 못했어요">새로고침 후 다시 시도해 주세요.</Notice>}
        {options.map(stop => developer
          ? <Button key={stop.routeStopId} secondary label={`새 목적지 ${stop.name} · ${stop.sequence}번째`} selected={selected === stop.routeStopId} disabled={busy} onPress={() => setSelected(stop.routeStopId)} />
          : <ListRow key={stop.routeStopId} title={stop.name} detail={`${stop.sequence - ride.boarding.sequence}정거장${stop.routeStopId === ride.destination.routeStopId ? ' · 현재 선택' : ''}`} selected={selected === stop.routeStopId} disabled={busy} onPress={() => setSelected(stop.routeStopId)} />)}
        <Button label="이곳으로 변경" disabled={busy || !selected} onPress={() => void run(async () => {
          if (!options.some(stop => stop.routeStopId === selected)) throw new Error('내릴 곳을 다시 골라 주세요.');
          await onRide(await api.changeDestination(ride.rideId, selected!)); setEditing(false); setSelected(null);
        })} />
      </View>}
      {menu && <View style={{ gap: 8, paddingTop: 4 }}>
        <T v="caption">타고 가다 먼저 내렸다면 ‘중간에 내렸어요’를, 버스를 잘못 골랐다면 ‘이용 취소’를 눌러 주세요.</T>
        {ride.status === 'RIDING' && <Button secondary label="중간에 내렸어요" disabled={busy} onPress={() => void run(async () => onRide(await api.complete(ride.rideId)))} />}
        <Button variant="danger" haptic="warn" label="이용 취소" disabled={busy} onPress={() => void run(async () => onRide(await api.cancel(ride.rideId)))} />
      </View>}
    </View>}
    {ride.status === 'EXPIRED' && <Notice tone="warn" title="선택 시간이 지났어요">처음부터 다시 골라 주세요.</Notice>}
    {ride.status === 'CANCELLED' && <Notice title="이용을 취소했어요">취소한 이동은 평가하지 않아요.</Notice>}
  </>;
}

/** 내 위치에서 가장 가까운 정류장을 찾아 목적지까지 남은 정거장을 추정한다(화면 보정용). */
function nearestAhead(stops: S['RouteStops']['stops'], gps: { lat: number; lng: number }, destinationRouteStopId: string) {
  const located = stops.filter(stop => !!stop.location);
  if (!located.length) return null;
  const distance = (a: { lat: number; lng: number }) => {
    const R = 6371000, rad = (v: number) => v * Math.PI / 180;
    const dLat = rad(a.lat - gps.lat), dLng = rad(a.lng - gps.lng);
    const h = Math.sin(dLat / 2) ** 2 + Math.cos(rad(gps.lat)) * Math.cos(rad(a.lat)) * Math.sin(dLng / 2) ** 2;
    return 2 * R * Math.asin(Math.sqrt(h));
  };
  const nearest = located.reduce((best, stop) => distance(stop.location!) < distance(best.location!) ? stop : best, located[0]);
  const destination = stops.find(stop => stop.routeStopId === destinationRouteStopId);
  if (!destination || nearest.sequence >= destination.sequence) return null;
  return { next: nearest, remaining: destination.sequence - nearest.sequence };
}
