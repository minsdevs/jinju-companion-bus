import React, { useCallback, useEffect, useRef, useState } from 'react';
import { AppState, Keyboard, Platform, Text, TextInput, View } from 'react-native';
import * as Crypto from 'expo-crypto';
import type { components } from './api.generated';
import { ServerClient, ServerError, type RatingDraft } from './serverClient';
import { serverStore } from './serverStore';
import { BusIcon, Button, Card, LineIcon, mint, Notice, RatingSummary, styles } from './ui';
import { RideJourney } from './RideJourney';
import { NotificationControls } from './NotificationControls';
import { StopMap } from './StopMap';
import { resolveRideOpen, type RideOpen } from './notificationData';
type S = components['schemas'];
async function lookupResponse<T>(request: Promise<T>): Promise<T> {
  try { return await request; }
  catch (error) { if (error instanceof ServerError) throw error; throw new Error(`${error instanceof Error ? error.message : '조회를 확인하지 못했어요'} · 정류장 검색 또는 정류장·후보 버튼으로 다시 조회해주세요. 이전 목적지 선택은 사용하지 않아요.`); }
}

export function ConnectedDemo({ notificationOpen = null, onNotificationHandled, developer = false, tab = 'map', onTabChange }: { tab?: 'map' | 'bus' | 'ride'; onTabChange?: (tab: 'map' | 'bus' | 'ride') => void; developer?: boolean; notificationOpen?: RideOpen | null; onNotificationHandled?: (requestId: string) => void }) {
  const [open, setOpen] = useState(!developer);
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
  const [query, setQuery] = useState('시연 대학');
  const [stops, setStops] = useState<S['StopList'] | null>(null);
  const [arrivals, setArrivals] = useState<S['StopArrivals'] | null>(null);
  const [candidate, setCandidate] = useState<S['Arrival'] | null>(null);
  const [route, setRoute] = useState<S['RouteStops'] | null>(null);
  const [destination, setDestination] = useState<string | null>(null);
  const [rideRoute, setRideRoute] = useState<S['RouteStops'] | null>(null);
  const [lastReceivedAt, setLastReceivedAt] = useState<string | null>(null);
  const [confirmedAt, setConfirmedAt] = useState<string | null>(null);
  const lookupGeneration = useRef(0);
  const clearLookup = useCallback((scope: 'stops' | 'arrivals' | 'route' = 'arrivals') => {
    const generation = ++lookupGeneration.current;
    if (scope === 'stops') setStops(null);
    if (scope !== 'route') setArrivals(null);
    setCandidate(null); setRoute(null); setDestination(null);
    return generation;
  }, []);
  useEffect(() => {
    const listener = AppState.addEventListener('change', () => { setConfirmedAt(null); clearLookup('stops'); });
    return () => listener.remove();
  }, [clearLookup]);
  const [ride, setRide] = useState<S['Ride'] | null>(null);
  const [reasons, setReasons] = useState<S['RatingReason'][]>([]);
  const [score, setScore] = useState<number | null>(null);
  const [codes, setCodes] = useState<string[]>([]);
  const [text, setText] = useState('');
  const [pendingRating, setPendingRating] = useState(false);
  const [draftSaved, setDraftSaved] = useState(false);
  const draftVersion = useRef(0);
  const [rating, setRating] = useState<S['Rating'] | null>(null);
  async function run(action: () => Promise<void>) {
    if (lock.current) return;
    lock.current = true; setBusy(true); setError('');
    try { await action(); }
    catch (problem) { setConfirmedAt(null); setError(!developer && problem instanceof ServerError ? (problem.status === 401 ? '연결 정보가 만료됐어요. 시연 담당자에게 연결 점검을 요청해주세요. 이전 이용을 새 이용으로 바꾸지 않아요.' : '요청을 완료하지 못했어요. 입력과 이용을 유지했어요. 연결을 확인한 뒤 다시 시도해주세요.') : problem instanceof Error ? problem.message : '요청을 확인하지 못했어요'); }
    finally { lock.current = false; setBusy(false); }
  }
  async function updateRide(next: S['Ride'] | null, api: ServerClient) {
    draftVersion.current++;
    setRide(next); setConfirmedAt(new Date().toISOString()); setLastReceivedAt(new Date().toISOString()); setRideRoute(null); setRating(null); setScore(null); setCodes([]); setText('');
    setPendingRating(false); setDraftSaved(false);
    if (next?.status === 'COMPLETED' && !next.rating.submitted) {
      const draft = await api.ratingDraft(next.rideId);
      setPendingRating(!!await api.pendingRating(next.rideId));
      if (draft) { setScore(draft.score); setCodes(draft.reasonCodes); setText(draft.otherText); setDraftSaved(true); }
      setReasons((await api.reasons()).items);
    }
    if (next && ['SELECTED', 'RIDING'].includes(next.status)) setRideRoute(await api.route(next.route.routeId, next.route.direction.code));
  }
  async function chooseServerStop(api: ServerClient, stopId: string) {
    const generation = clearLookup();
    const result = await lookupResponse(api.arrivals(stopId));
    if (generation === lookupGeneration.current) setArrivals(result);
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
      if(current){await updateRide(current,api);setNotificationNotice('알림에서 현재 탑승 중인 이용을 열었어요.');}
      else {await updateRide(await api.restore(),api);setNotificationNotice('이전 또는 종료된 이용 알림을 무시했어요. 현재 서버 이용 상태를 확인했어요.');}
      } finally { onNotificationHandled?.(event.requestId); }
    });
  },[notificationOpen,client,busy,onNotificationHandled]);
  function editRating(draft: RatingDraft) {
    if (!client || !ride || lock.current || pendingRating) return;
    const version = ++draftVersion.current;
    setScore(draft.score); setCodes(draft.reasonCodes); setText(draft.otherText); setDraftSaved(false);
    void client.saveRatingDraft(ride.rideId, draft).then(() => { if (version === draftVersion.current) setDraftSaved(true); }).catch(() => {
      if (version !== draftVersion.current) return;
      setDraftSaved(false); setError('기기 저장에 실패했어요. 입력을 유지하고 앱을 닫기 전에 다시 시도해주세요');
    });
  }

  async function connect() {
    const api = new ServerClient(address, serverStore, Crypto.randomUUID);
    const restored = await api.connect();
    await serverStore.set('server.lastOrigin', api.origin);
    handledOpen.current = ''; setClient(api); await updateRide(restored, api);
    if (!restored) setStops(await api.stops('시연 대학'));
  }
  const started = useRef(false);
  useEffect(() => {
    if (developer || started.current || !process.env.EXPO_PUBLIC_API_URL) return;
    started.current = true; void run(connect);
  }, []);

  const boarding = route?.stops.find(stop => stop.routeStopId === candidate?.boardingRouteStopId);
  const later = boarding ? route!.stops.filter(stop => stop.sequence > boarding.sequence) : [];
  const active = ride?.status === 'SELECTED' || ride?.status === 'RIDING';
  const showLookup = developer || tab !== 'ride';
  const mapStops = route?.stops ?? stops?.items.map((stop, index) => ({ ...stop, routeStopId: stop.stopId, sequence: index + 1 })) ?? [];
  async function searchStops() {
    if (!client) return;
    const generation = clearLookup('stops');
    const result = await lookupResponse(client.stops(query));
    if (generation === lookupGeneration.current) setStops(result);
  }
  return <View style={developer ? styles.card : undefined}>
    {developer && <Text accessibilityRole="header" style={styles.body}>{developer ? '앱·서버 연결 시험' : ride ? '나의 이용' : route ? '목적지를 골라주세요' : arrivals ? '버스를 비교해요' : '어디서 타시나요?'}</Text>}
    {developer && <Button secondary label={open ? '서버 시험 접기' : '서버 연결 시험 열기'} onPress={() => setOpen(!open)} />}
    {open && <>
      {developer && client && !ride && !!stops?.items.length && !arrivals && !route && <StopMap initiallyVisible showSequence={false} stops={mapStops} onSelect={stop => { if (!busy) void run(() => chooseServerStop(client, stop.stopId)); }} />}
      {!developer && !ride && showLookup && <>
        <View style={mint.search}><LineIcon name="search" color="#586B65" /><TextInput accessibilityLabel="정류장 이름 검색" placeholder="어디서 타시나요?" style={mint.searchInput} value={query} onChangeText={setQuery} returnKeyType="search" onSubmitEditing={() => { Keyboard.dismiss(); void run(searchStops); }} /><Button secondary label="검색" disabled={busy || !client || !query.trim()} onPress={() => { Keyboard.dismiss(); void run(searchStops); }} /></View>
        {tab === 'map' && mapStops.length > 0 && <StopMap initiallyVisible compact showSequence={false} stops={mapStops} selectedId={destination} onSelect={stop => {
          if (busy || !client) return;
          if (route) { if (later.some(item => item.routeStopId === stop.routeStopId)) setDestination(stop.routeStopId); else setError('탑승 위치 이후의 정류장만 목적지로 선택할 수 있어요.'); }
          else void run(() => chooseServerStop(client, stop.stopId));
        }} />}
      </>}
      <View style={developer ? { gap: 12 } : [mint.sheet, (ride || tab !== 'map' || !mapStops.length) && { marginTop: 0 }]}>
      {!developer && <><View style={mint.handle} /><View style={mint.station}><View style={mint.stationIcon}><BusIcon size={28} /></View><View style={{ flex: 1, minWidth: 130 }}><Text style={styles.muted}>{ride ? '내 이동' : arrivals ? '선택한 정류장' : '탑승 정류장을 선택하세요'}</Text><Text accessibilityRole="header" style={mint.stationName}>{ride ? '하차 도우미' : arrivals?.stop.name ?? '어디서 출발하시나요?'}</Text></View></View></>}
      {developer && <Notice>시연 데이터로 이용 흐름을 체험해요. 지도 배경은 실제 지도이며 정류장·버스 정보는 시연용이에요.</Notice>}
      {developer && Platform.OS === 'web' && <Text style={styles.muted}>웹 시험 토큰은 메모리에만 보관해요. 페이지를 새로 열면 새 설치로 연결돼요. 휴대폰은 보안 저장소를 사용해요.</Text>}
      {!client ? <>
        {developer && <TextInput accessibilityLabel="시험 서버 주소" autoCapitalize="none" autoCorrect={false} style={styles.input} value={address} onChangeText={setAddress} returnKeyType="done" blurOnSubmit submitBehavior="blurAndSubmit" onSubmitEditing={Keyboard.dismiss} placeholder="https://시험서버 또는 Mac의 로컬 주소:8080" />}
        {!address && !developer && <Notice>연결 주소가 설정되지 않았어요. 시연 담당자가 앱의 연결 설정을 확인해야 해요.</Notice>}
        <Button label={developer ? '서버 연결 시작' : '다시 연결하기'} disabled={busy || !address} onPress={() => void run(connect)} />
      </> : <>
        {developer && <Text style={styles.muted}>시험 서버 연결됨 · {client.origin}</Text>}
        {(developer || !!ride || tab === 'ride') && <Button secondary label={developer ? "서버에서 이용 상태 복구" : "이용 상태 다시 확인"} disabled={busy} onPress={() => void run(async () => updateRide(await client.restore(), client))} />}
        {!!notificationNotice && <Notice>{notificationNotice}</Notice>}
        <NotificationControls developer={developer} api={client} ridingId={ride?.status==='RIDING'?ride.rideId:null} busy={busy} run={run} />
        {!ride && !showLookup && <><Notice>현재 표시할 이용이 없어요. 지도에서 정류장과 버스를 골라주세요.</Notice><Button label="지도에서 시작하기" onPress={() => onTabChange?.('map')} /></>}
        {!ride && showLookup && <>
          {(developer || !!error) && <Button secondary label="선택 결과 다시 확인" disabled={busy} onPress={() => void run(async () => updateRide(await client.retrySelection(), client))} />}
          {developer && <><TextInput accessibilityLabel="정류장 이름 검색" style={styles.input} value={query} onChangeText={setQuery} /><Button label="정류장 검색" disabled={busy || !query.trim()} onPress={() => void run(searchStops)} /></>}
          {developer && stops && <Text style={styles.muted}>정류장 데이터: {stops.sourceMode}</Text>}
          {stops?.items.length === 0 && <Notice>검색 결과가 없어요. 검색어를 바꿔주세요.</Notice>}
          {!arrivals && !route && stops?.items.map(stop => <Button key={stop.stopId} secondary label={developer ? `${stop.name} · 정류장 ${stop.stopId}` : stop.name} disabled={busy} onPress={() => void run(async () => {
            await chooseServerStop(client, stop.stopId);
          })} />)}
          {arrivals && !route && <>
            {developer ? <Notice>도착 데이터: {arrivals.meta.sourceMode} · 최신 여부: {arrivals.meta.freshnessState} · 원천시각 {arrivals.meta.observedAt ?? '확인 불가'} · 수신시각 {arrivals.meta.fetchedAt}</Notice> : <Notice>{arrivals.meta.freshnessState === 'FRESH' ? '시연용 도착 정보예요.' : '최신 정보인지 확인할 수 없어요. 다시 조회해주세요.'}</Notice>}
            {!arrivals.arrivals.length && <Notice>현재 도착 정보가 없어요. 정류장을 다시 조회해주세요.</Notice>}
            {arrivals.arrivals.map((bus, index) => <Card key={`${bus.routeId}:${bus.direction?.code}:${bus.vehicle?.vehicleId ?? index}`}>
              <View style={mint.busRow}><BusIcon size={28} /><Text style={mint.busNumber}>{bus.routeNo}</Text><Text style={[styles.body, { flex: 1, minWidth: 110 }]}>{bus.direction?.label ?? '방향 확인 불가'}</Text></View>
              <Text style={mint.eta}>{arrivals.meta.freshnessState !== 'FRESH' ? '도착 시간 확인 보류' : bus.etaSeconds === null ? '도착 시간 확인 불가' : `도착 예정 약 ${Math.ceil(bus.etaSeconds / 60)}분`} · {bus.vehicle?.vehicleNo?.replace(/^DEMO-V(\d+)$/, '시연 차량 $1') ?? '차량 확인 불가'}</Text>
              {bus.vehicleMatch === 'CONFIRMED' ? <RatingSummary summary={bus.ratingSummary} /> : <Notice>차량이 불확실해 공개 점수를 표시하지 않아요.</Notice>}
              <Button label={developer ? `서버 후보 ${index + 1} 선택` : `${index + 1}번째 버스 · 목적지 선택 →`} secondary disabled={busy || !bus.direction || !bus.boardingRouteStopId} onPress={() => void run(async () => {
                const generation = clearLookup('route');
                const result = await lookupResponse(client.route(bus.routeId, bus.direction!.code));
                if (generation !== lookupGeneration.current) return;
                setRoute(result); setCandidate(bus); setDestination(null);
              })} />
              {developer && bus.vehicle && bus.direction && bus.boardingRouteStopId && <Button secondary label={`차량 지정 없이 후보 ${index + 1} 노선 선택`} disabled={busy} onPress={() => void run(async () => {
                const generation = clearLookup('route');
                const result = await lookupResponse(client.route(bus.routeId, bus.direction!.code));
                if (generation !== lookupGeneration.current) return;
                setRoute(result); setCandidate({ ...bus, vehicle: null, vehicleMatch: 'UNCERTAIN' }); setDestination(null);
              })} />}
            </Card>)}
          </>}
          {(arrivals || route) && <Button secondary label="다른 정류장 선택" onPress={() => clearLookup('stops')} disabled={busy} />}
          {route && candidate && <Card>
            <Text style={styles.body}>어디서 내리시나요?</Text>
            {(developer || tab !== 'map') && <StopMap initiallyVisible key={`${route.routeId}:${route.direction.code}`} stops={route.stops} selectedId={destination} onSelect={stop => {
              if (busy) return;
              if (later.some(item => item.routeStopId === stop.routeStopId)) setDestination(stop.routeStopId);
              else setError('탑승 위치 이후의 정류장만 목적지로 선택할 수 있어요. 아래 목록에서도 고를 수 있어요.');
            }} />}
            {!boarding && <Notice>탑승 위치를 확인할 수 없어 선택할 수 없어요.</Notice>}
            {boarding && !later.length && <Notice>이후 정류장이 없어요. 다른 정류장을 선택해주세요.</Notice>}
            {later.map(stop => <Button key={stop.routeStopId} secondary selected={destination === stop.routeStopId} label={`${stop.name} · ${stop.sequence}번째`} disabled={busy} onPress={() => setDestination(stop.routeStopId)} />)}
            <Button label="이 목적지로 선택" disabled={busy || !boarding || !destination} onPress={() => void run(async () => {
              if (!later.some(stop => stop.routeStopId === destination)) throw new Error('이후 정류장을 다시 선택해주세요');
              const result = await client.select({ boardingRouteStopId: boarding!.routeStopId, destinationRouteStopId: destination!, candidateVehicleId: candidate.vehicle?.vehicleId ?? null });
              setScore(null); setCodes([]); setText(''); await updateRide(result, client);
            })} />
          </Card>}
        </>}
        {ride && <Card>
          <RideJourney developer={developer} key={ride.rideId} api={client} ride={ride} route={rideRoute} busy={busy} confirmedAt={confirmedAt} lastReceivedAt={lastReceivedAt} run={run} onRide={next => updateRide(next, client)} />
          {ride.status === 'COMPLETED' && ride.rating.canSubmit && !rating && <>
            <Text style={styles.body}>평가 입력 · 1~4점은 사유가 필요해요</Text>
            <View style={styles.row}>{[1,2,3,4,5].map(value => <Button key={value} secondary label={`${value}점`} selected={score === value} disabled={busy || pendingRating} onPress={() => editRating({ score: value, reasonCodes: codes, otherText: text })} />)}</View>
            {score !== 5 && reasons.map(reason => <Button key={reason.code} secondary label={reason.label} selected={codes.includes(reason.code)} disabled={busy || pendingRating} onPress={() => editRating({ score, reasonCodes: codes.includes(reason.code) ? codes.filter(code => code !== reason.code) : [...codes, reason.code], otherText: text })} />)}
            {score !== 5 && codes.includes('OTHER') && <><Text style={styles.muted}>개인정보 입력 금지 · 기타 글은 비공개 · 1~100자</Text><TextInput accessibilityLabel="기타 사유" multiline style={styles.input} value={text} editable={!busy && !pendingRating} returnKeyType="done" blurOnSubmit submitBehavior="blurAndSubmit" onSubmitEditing={Keyboard.dismiss} onChangeText={otherText => editRating({ score, reasonCodes: codes, otherText })} /></>}
            {draftSaved && <Text style={styles.muted}>입력을 기기에 보관했어요. 같은 서버·이용을 복구하면 이어 쓸 수 있어요.</Text>}
            {!draftSaved && !pendingRating && <Button secondary label="입력을 기기에 다시 보관" disabled={busy} onPress={() => editRating({ score, reasonCodes: codes, otherText: text })} />}
            {pendingRating && <Notice>이전 제출 결과를 확인하지 못했어요. 입력을 유지했으며 같은 내용으로만 재시도해요.</Notice>}
            <Button label={pendingRating ? "같은 내용으로 다시 제출" : "평가 제출"} disabled={busy} onPress={() => void run(async () => {
              if (!score || (score < 5 && !codes.length)) throw new Error('별점과 필요한 사유를 선택해주세요');
              const other = score < 5 && codes.includes('OTHER') ? text.trim() : null;
              if (other !== null && (!other || [...other].length > 100 || /[\u0000-\u001f\u007f]/u.test(text))) throw new Error('기타는 줄바꿈 없이 1~100자로 입력해주세요');
              try {
                setRating(await client.rate(ride.rideId, { score, reasonCodes: score === 5 ? [] : codes, otherText: other }));
                setScore(null); setCodes([]); setText(''); setDraftSaved(false);
              } finally { setPendingRating(!!await client.pendingRating(ride.rideId)); }
            })} />
            <Button secondary label="평가 나중에 하기" disabled={busy} onPress={() => { setRide(null); clearLookup("stops"); }} />
          </>}
          {rating && <Notice>평가를 저장했어요 · {rating.score}점 · {rating.publicEligible ? '공개 평가에 포함돼요.' : rating.excludedReason === 'DEMO_DATA' ? '시연 데이터로 공개 평가에는 포함되지 않아요.' : '차량 확인 조건을 충족하지 않아 공개 평가에는 포함되지 않아요.'}</Notice>}
          {!rating && ride.rating.submitted && <Notice>이미 평가한 이용이에요. 평가를 중복으로 저장하지 않아요.</Notice>}
          {!active && <Button secondary label="다른 이용 조회" disabled={busy} onPress={() => { setRide(null); setRating(null); setRoute(null); setCandidate(null); setDestination(null); setScore(null); setCodes([]); setText(''); }} />}
        </Card>}
      </>}
      {busy && <Notice>불러오는 중이에요. 잠시 기다려주세요.</Notice>}
      {!!error && <Notice>{error}</Notice>}
      </View>
    </>}
  </View>;
}
