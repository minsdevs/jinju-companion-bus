import React, { useEffect, useRef, useState } from 'react';
import { Platform, Text, View } from 'react-native';
import type { components } from './api.generated';
import type { ServerClient } from './serverClient';
import { readBoardLocation } from './deviceLocation';
import { destinationOptions, rideProgress } from './ridePresentation';
import { Button, Notice, styles } from './ui';
type S = components['schemas'];
export function RideJourney({ api, ride, route, busy, confirmedAt, lastReceivedAt, run, onRide, developer = false }: { developer?: boolean;
  api: ServerClient; ride: S['Ride']; route: S['RouteStops'] | null; busy: boolean; confirmedAt: string | null; lastReceivedAt: string | null;
  run: (action: () => Promise<void>) => Promise<void>; onRide: (ride: S['Ride']) => Promise<void>;
}) {
  const mounted = useRef(true);
  useEffect(() => { mounted.current = true; return () => { mounted.current = false; }; }, []);
  const [menu, setMenu] = useState(false);
  const [editing, setEditing] = useState(false);
  const [selected, setSelected] = useState<string | null>(null);
  const [locationNote, setLocationNote] = useState('이번 화면에서는 위치를 요청하지 않았어요. 위치 없이 수동 탑승할 수 있어요.');
  const progress = rideProgress(ride, route, !!confirmedAt);
  const options = destinationOptions(ride, route);
  const active = ride.status === 'SELECTED' || ride.status === 'RIDING';
  return <>
    <Text style={styles.muted}>{developer ? `이용 상태: ${ride.status} · ${ride.sourceMode}` : ({ SELECTED: '탑승 전 확인', RIDING: '탑승 중', COMPLETED: '하차 완료', CANCELLED: '이용 취소', EXPIRED: '선택 만료' }[ride.status])}</Text>
    <Text accessibilityRole="header" style={styles.title}>목적지 · {ride.destination.name}</Text>
    <Text style={styles.body}>{ride.route.routeNo}번 · {ride.boarding.name} → {ride.destination.name}</Text>
    <Text style={styles.body}>선택 차량: {ride.vehicle?.vehicleNo?.replace(/^DEMO-V(\d+)$/, '시연 차량 $1') ?? '확인할 수 없어요'} · {ride.verification.result === 'CONFIRMED' ? '차량 확인됨' : '차량 확인이 불확실해요'}</Text>
    <Text style={styles.muted}>기기 위치는 차량 식별이나 평가 대상을 바꾸지 않아요.</Text>
    {!confirmedAt && <Notice>현재 이용 상태를 확인하지 못했어요. 기존 이용은 유지하며 진행 수치를 숨겼어요. 연결 후 ‘이용 상태 다시 확인’을 눌러주세요.</Notice>}
    {ride.status === 'RIDING' && <>
      <Text style={styles.title}>{progress.remaining === null ? '남은 정류장 확인 불가' : `확인 당시 남은 정류장 ${progress.remaining}개`}</Text>
      <Text style={styles.body}>현재: {progress.current?.name ?? '확인 불가'} · 다음: {progress.next?.name ?? '확인 불가'}</Text>
      {developer && <Text style={styles.muted}>마지막 서버 확인(기기 수신시각): {lastReceivedAt ?? '미확인'}{ride.progress ? ` · 원천 관측시각: ${ride.progress.meta.observedAt ?? '미확인'} · 원천 수신시각: ${ride.progress.meta.fetchedAt}` : ''}</Text>}
      {progress.passed && <Notice>서버 응답에서 목적지를 지난 것으로 보여요. 자동 종료하지 않아요. 직접 하차하거나 목적지를 다시 선택해주세요.</Notice>}
      {!route && <Notice>노선 목록을 불러오지 못했어요. 기존 목적지와 수동 하차는 유지돼요.</Notice>}
      {progress.stops.length > 0 && <View style={{ gap: 8 }}>
        <Text style={styles.body}>노선 진행 목록 · 위치가 아닌 정류장 순서예요</Text>
        {progress.stops.map(stop => <Text key={stop.routeStopId} style={styles.muted}>{stop.sequence}번째 · {stop.name}{stop.routeStopId === ride.destination.routeStopId ? ' · 목적지' : ''}{stop.routeStopId === progress.current?.routeStopId ? ' · 현재(서버 응답)' : ''}</Text>)}
      </View>}
    </>}
    {ride.status === 'SELECTED' && <>
      {ride.vehicle === null && <Notice>차량이 확인되지 않았어요. 수동 탑승해도 차량을 확정하거나 공개 평가 자격을 만들지 않아요.</Notice>}
      <Button label="위치 없이 탑승했어요" disabled={busy} onPress={() => void run(async () => onRide(await api.board(ride.rideId)))} />
      <Text style={styles.muted}>선택 사항: 위치를 포함하면 좌표·정확도를 연결된 서비스에 한 번 전송해요. 원시 좌표를 앱에 보관하거나 화면·로그에 표시하지 않아요. 위치 거부·실패 시 위 수동 버튼을 이용해주세요.</Text>
      {Platform.OS !== 'web' && <Button secondary label="위치를 한 번 확인하고 탑승" disabled={busy} onPress={() => void run(async () => {
        setLocationNote('위치 권한과 일회성 위치를 확인하고 있어요.');
        let sample: Awaited<ReturnType<typeof readBoardLocation>>;
        try {
          sample = await readBoardLocation();
        } catch {
          if (!mounted.current) return;
          setLocationNote('기기 위치를 측정하지 못했어요. 서버 탑승 요청은 보내지 않았어요. 위치 없이 수동 탑승할 수 있어요.');
          throw new Error('기기 위치 측정에 실패했어요. 위치 없이 수동 탑승하거나 위치 설정을 확인해주세요');
        }
        if (!mounted.current) return;
        if (!sample) { setLocationNote('위치 권한이 거부됐어요. 위치 없이 수동 탑승할 수 있어요.'); return; }
        setLocationNote('기기 위치를 한 번 확인했어요. 기기 추정 위치이며 차량 확인을 보장하지 않아요.');
        let boarded: S['Ride'];
        try { boarded = await api.board(ride.rideId, sample.location); }
        catch { throw new Error('기기 위치는 측정했지만 서버 탑승 응답을 확인하지 못했어요. 위치 측정만으로 탑승·차량 확인이 완료되지 않아요. 연결 후 이용 상태를 복구해주세요.'); }
        await onRide(boarded);
      })} />}
    </>}
    {active && <Notice>{locationNote}</Notice>}
    {active && <>
      <Button secondary label={editing ? '목적지 변경 닫기' : '목적지 변경'} disabled={busy} onPress={() => { setEditing(!editing); setSelected(null); }} />
      {editing && <>
        <Notice>같은 노선·방향에서 탑승 정류장 이후만 선택해요. 서버 저장 성공 전까지 기존 목적지를 유지해요.</Notice>
        {!options.length && <Text style={styles.body}>목적지 목록을 확인할 수 없어요. 이용 상태를 복구해주세요.</Text>}
        {options.map(stop => <Button key={stop.routeStopId} secondary label={`새 목적지 ${stop.name} · ${stop.sequence}번째`} selected={selected === stop.routeStopId} disabled={busy} onPress={() => setSelected(stop.routeStopId)} />)}
        <Button label="목적지 변경하기" disabled={busy || !selected} onPress={() => void run(async () => {
          if (!options.some(stop => stop.routeStopId === selected)) throw new Error('목적지를 다시 선택해주세요');
          await onRide(await api.changeDestination(ride.rideId, selected!)); setEditing(false); setSelected(null);
        })} />
      </>}
    </>}
    {ride.status === 'RIDING' && <Button label="하차했어요" disabled={busy} onPress={() => void run(async () => onRide(await api.complete(ride.rideId)))} />}
    {active && <>
      <Button secondary label={menu ? '이용 종료 메뉴 닫기' : '다른 이용 종료 방법'} disabled={busy} onPress={() => setMenu(!menu)} />
      {menu && <>
        <Notice>잘못 고른 이용 취소는 평가 없이 끝나요. 실제로 탔다가 중간에 내렸다면 중간 하차를 선택해주세요.</Notice>
        {ride.status === 'RIDING' && <Button secondary label="실제 탑승 후 중간 하차 · 평가로 이동" disabled={busy} onPress={() => void run(async () => onRide(await api.complete(ride.rideId)))} />}
        <Button secondary label="잘못 선택한 이용 취소 · 평가 없음" disabled={busy} onPress={() => void run(async () => onRide(await api.cancel(ride.rideId)))} />
      </>}
    </>}
    {ride.status === 'EXPIRED' && <Notice>선택한 이용이 만료됐어요. 다른 이용 조회에서 다시 선택해주세요.</Notice>}
    {ride.status === 'CANCELLED' && <Notice>잘못 선택한 이용을 취소했어요. 이 이용은 평가할 수 없어요.</Notice>}
  </>;
}
