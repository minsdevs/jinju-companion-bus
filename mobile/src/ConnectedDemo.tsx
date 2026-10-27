import React, { useCallback, useEffect, useRef, useState } from 'react';
import { AppState, Keyboard, Platform, Text, TextInput, View } from 'react-native';
import * as Crypto from 'expo-crypto';
import type { components } from './api.generated';
import { ServerClient, type RatingDraft } from './serverClient';
import { serverStore } from './serverStore';
import { Button, Card, Notice, RatingSummary, styles } from './ui';
import { RideJourney } from './RideJourney';
import { NotificationControls } from './NotificationControls';
import { StopMap } from './StopMap';
import { resolveRideOpen, type RideOpen } from './notificationData';
type S = components['schemas'];
async function lookupResponse<T>(request: Promise<T>): Promise<T> {
  try { return await request; }
  catch (error) { throw new Error(`${error instanceof Error ? error.message : '조회를 확인하지 못했어요'} · 정류장 검색 또는 정류장·후보 버튼으로 다시 조회해주세요. 이전 목적지 선택은 사용하지 않아요.`); }
}

export function ConnectedDemo({ notificationOpen = null, onNotificationHandled }: { notificationOpen?: RideOpen | null; onNotificationHandled?: (requestId: string) => void }) {
  const [open, setOpen] = useState(false);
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
    catch (problem) { setConfirmedAt(null); setError(problem instanceof Error ? problem.message : '요청을 확인하지 못했어요'); }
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
      if(current){await updateRide(current,api);setNotificationNotice('알림을 눌러 현재 탑승 중인 서버 이용을 복구했어요.');}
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

  const boarding = route?.stops.find(stop => stop.routeStopId === candidate?.boardingRouteStopId);
  const later = boarding ? route!.stops.filter(stop => stop.sequence > boarding.sequence) : [];
  const active = ride?.status === 'SELECTED' || ride?.status === 'RIDING';
  return <Card>
    <Text accessibilityRole="header" style={styles.body}>앱·서버 연결 시험</Text>
    <Button secondary label={open ? '서버 시험 접기' : '서버 연결 시험 열기'} onPress={() => setOpen(!open)} />
    {open && <>
      <Notice>실제 HTTP 응답을 사용해요. DEMO는 실제 운행이 아니에요. 지도 배경과 운행 데이터는 구분하며, 알림은 로컬 시험용이에요. 기기 위치는 선택한 경우에만 일회성 탑승 보조로 사용해요.</Notice>
      {Platform.OS === 'web' && <Text style={styles.muted}>웹 시험 토큰은 메모리에만 보관해요. 페이지를 새로 열면 새 설치로 연결돼요. 휴대폰은 보안 저장소를 사용해요.</Text>}
      {!client ? <>
        <TextInput accessibilityLabel="시험 서버 주소" autoCapitalize="none" autoCorrect={false} style={styles.input} value={address} onChangeText={setAddress} returnKeyType="done" blurOnSubmit submitBehavior="blurAndSubmit" onSubmitEditing={Keyboard.dismiss} placeholder="https://시험서버 또는 Mac의 로컬 주소:8080" />
        <Button label="서버 연결 시작" disabled={busy} onPress={() => void run(async () => {
          const api = new ServerClient(address, serverStore, Crypto.randomUUID);
          const restored = await api.connect();
          await serverStore.set('server.lastOrigin',api.origin); handledOpen.current='';
          setClient(api); await updateRide(restored, api);

        })} />
      </> : <>
        <Text style={styles.muted}>시험 서버 연결됨 · {client.origin}</Text>
        <Button secondary label="서버에서 이용 상태 복구" disabled={busy} onPress={() => void run(async () => updateRide(await client.restore(), client))} />
        {!!notificationNotice && <Notice>{notificationNotice}</Notice>}
        <NotificationControls api={client} ridingId={ride?.status==='RIDING'?ride.rideId:null} busy={busy} run={run} />
        {!ride && <>
          <Button secondary label="결과 미확인 선택 요청 재시도" disabled={busy} onPress={() => void run(async () => updateRide(await client.retrySelection(), client))} />
          <TextInput accessibilityLabel="서버 정류장 검색" style={styles.input} value={query} onChangeText={setQuery} />
          <Button label="서버에서 정류장 검색" disabled={busy || !query.trim()} onPress={() => void run(async () => {
            const generation = clearLookup('stops');
            const result = await lookupResponse(client.stops(query));
            if (generation === lookupGeneration.current) setStops(result);
          })} />
          {stops && <Text style={styles.muted}>정류장 데이터: {stops.sourceMode}</Text>}
          {stops?.items.length === 0 && <Notice>검색 결과가 없어요. 검색어를 바꿔주세요.</Notice>}
          {!!stops?.items.length && !route && <StopMap showSequence={false} stops={stops.items.map((stop, index) => ({ ...stop, routeStopId: stop.stopId, sequence: index + 1 }))} onSelect={stop => { if (!busy) void run(() => chooseServerStop(client, stop.stopId)); }} />}
          {stops?.items.map(stop => <Button key={stop.stopId} secondary label={`${stop.name} · 정류장 ${stop.stopId}`} disabled={busy} onPress={() => void run(async () => {
            await chooseServerStop(client, stop.stopId);
          })} />)}
          {arrivals && <>
            <Notice>도착 데이터: {arrivals.meta.sourceMode} · 최신 여부: {arrivals.meta.freshnessState} · 원천시각 {arrivals.meta.observedAt ?? '확인 불가'} · 수신시각 {arrivals.meta.fetchedAt}</Notice>
            {!arrivals.arrivals.length && <Notice>현재 도착 정보가 없어요. 정류장을 다시 조회해주세요.</Notice>}
            {arrivals.arrivals.map((bus, index) => <Card key={`${bus.routeId}:${bus.direction?.code}:${bus.vehicle?.vehicleId ?? index}`}>
              <Text style={styles.body}>{bus.routeNo}번 · {bus.direction?.label ?? '방향 이름 확인 불가'} · 방향 코드 {bus.direction?.code ?? '확인 불가'}</Text>
              <Text style={styles.body}>{arrivals.meta.freshnessState !== 'FRESH' ? '도착 시간 확인 보류' : bus.etaSeconds === null ? '도착 시간 확인 불가' : `도착 예정 약 ${Math.ceil(bus.etaSeconds / 60)}분`} · {bus.vehicle?.vehicleNo ?? '차량 확인 불가'}</Text>
              {bus.vehicleMatch === 'CONFIRMED' ? <RatingSummary summary={bus.ratingSummary} /> : <Notice>차량이 불확실해 공개 점수를 표시하지 않아요.</Notice>}
              <Button label={`서버 후보 ${index + 1} 선택`} secondary disabled={busy || !bus.direction || !bus.boardingRouteStopId} onPress={() => void run(async () => {
                const generation = clearLookup('route');
                const result = await lookupResponse(client.route(bus.routeId, bus.direction!.code));
                if (generation !== lookupGeneration.current) return;
                setRoute(result); setCandidate(bus); setDestination(null);
              })} />
              {bus.vehicle && bus.direction && bus.boardingRouteStopId && <Button secondary label={`차량 지정 없이 후보 ${index + 1} 노선 선택`} disabled={busy} onPress={() => void run(async () => {
                const generation = clearLookup('route');
                const result = await lookupResponse(client.route(bus.routeId, bus.direction!.code));
                if (generation !== lookupGeneration.current) return;
                setRoute(result); setCandidate({ ...bus, vehicle: null, vehicleMatch: 'UNCERTAIN' }); setDestination(null);
              })} />}
            </Card>)}
          </>}
          {route && candidate && <Card>
            <Text style={styles.body}>목적지 선택 · {route.sourceMode}</Text>
            <StopMap key={`${route.routeId}:${route.direction.code}`} stops={route.stops} selectedId={destination} onSelect={stop => {
              if (busy) return;
              if (later.some(item => item.routeStopId === stop.routeStopId)) setDestination(stop.routeStopId);
              else setError('탑승 위치 이후의 정류장만 목적지로 선택할 수 있어요. 아래 목록에서도 고를 수 있어요.');
            }} />
            {!boarding && <Notice>탑승 위치를 확인할 수 없어 선택할 수 없어요.</Notice>}
            {boarding && !later.length && <Notice>이후 정류장이 없어요. 다른 정류장을 선택해주세요.</Notice>}
            {later.map(stop => <Button key={stop.routeStopId} secondary selected={destination === stop.routeStopId} label={`${stop.name} · ${stop.sequence}번째`} disabled={busy} onPress={() => setDestination(stop.routeStopId)} />)}
            <Button label="서버에 목적지 선택 저장" disabled={busy || !boarding || !destination} onPress={() => void run(async () => {
              if (!later.some(stop => stop.routeStopId === destination)) throw new Error('이후 정류장을 다시 선택해주세요');
              const result = await client.select({ boardingRouteStopId: boarding!.routeStopId, destinationRouteStopId: destination!, candidateVehicleId: candidate.vehicle?.vehicleId ?? null });
              setScore(null); setCodes([]); setText(''); await updateRide(result, client);
            })} />
          </Card>}
        </>}
        {ride && <Card>
          <RideJourney key={ride.rideId} api={client} ride={ride} route={rideRoute} busy={busy} confirmedAt={confirmedAt} lastReceivedAt={lastReceivedAt} run={run} onRide={next => updateRide(next, client)} />
          {ride.status === 'COMPLETED' && ride.rating.canSubmit && !rating && <>
            <Text style={styles.body}>평가 입력 · 1~4점은 사유가 필요해요</Text>
            <View style={styles.row}>{[1,2,3,4,5].map(value => <Button key={value} secondary label={`서버 평가 ${value}점`} selected={score === value} disabled={busy || pendingRating} onPress={() => editRating({ score: value, reasonCodes: codes, otherText: text })} />)}</View>
            {score !== 5 && reasons.map(reason => <Button key={reason.code} secondary label={reason.label} selected={codes.includes(reason.code)} disabled={busy || pendingRating} onPress={() => editRating({ score, reasonCodes: codes.includes(reason.code) ? codes.filter(code => code !== reason.code) : [...codes, reason.code], otherText: text })} />)}
            {score !== 5 && codes.includes('OTHER') && <><Text style={styles.muted}>개인정보 입력 금지 · 기타 글은 비공개 · 1~100자</Text><TextInput accessibilityLabel="서버 평가 기타 사유" multiline style={styles.input} value={text} editable={!busy && !pendingRating} returnKeyType="done" blurOnSubmit submitBehavior="blurAndSubmit" onSubmitEditing={Keyboard.dismiss} onChangeText={otherText => editRating({ score, reasonCodes: codes, otherText })} /></>}
            {draftSaved && <Text style={styles.muted}>입력을 기기에 보관했어요. 같은 서버·이용을 복구하면 이어 쓸 수 있어요.</Text>}
            {!draftSaved && !pendingRating && <Button secondary label="입력을 기기에 다시 보관" disabled={busy} onPress={() => editRating({ score, reasonCodes: codes, otherText: text })} />}
            {pendingRating && <Notice>이전 제출 결과를 확인하지 못했어요. 입력을 유지했으며 같은 내용으로만 재시도해요.</Notice>}
            <Button label="서버에 평가 제출 또는 같은 내용 재시도" disabled={busy} onPress={() => void run(async () => {
              if (!score || (score < 5 && !codes.length)) throw new Error('별점과 필요한 사유를 선택해주세요');
              const other = score < 5 && codes.includes('OTHER') ? text.trim() : null;
              if (other !== null && (!other || [...other].length > 100 || /[\u0000-\u001f\u007f]/u.test(text))) throw new Error('기타는 줄바꿈 없이 1~100자로 입력해주세요');
              try {
                setRating(await client.rate(ride.rideId, { score, reasonCodes: score === 5 ? [] : codes, otherText: other }));
                setScore(null); setCodes([]); setText(''); setDraftSaved(false);
              } finally { setPendingRating(!!await client.pendingRating(ride.rideId)); }
            })} />
            <Button secondary label="평가 건너뛰고 접기" disabled={busy} onPress={() => setOpen(false)} />
          </>}
          {rating && <Notice>서버 평가 저장 확인 · {rating.score}점 · 공개 집계 {rating.publicEligible ? '대상' : `제외 (${rating.excludedReason ?? '미확인'})`}</Notice>}
          {!rating && ride.rating.submitted && <Notice>서버에서 이미 평가한 이용으로 확인했어요. 새 평가를 만들지 않아요.</Notice>}
          {!active && <Button secondary label="다른 이용 조회" disabled={busy} onPress={() => { setRide(null); setRating(null); setRoute(null); setCandidate(null); setDestination(null); setScore(null); setCodes([]); setText(''); }} />}
        </Card>}
      </>}
      {busy && <Notice>서버 응답을 기다리고 있어요. 중복 요청을 막고 있어요.</Notice>}
      {!!error && <Notice>{error}</Notice>}
    </>}
  </Card>;
}
