import React, { useCallback, useEffect, useReducer, useRef, useState } from 'react';
import { BackHandler, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { arrivals, arrivalDirections, boardingOccurrence, route, scenarios, type Scenario } from './src/fixtures';
import { initial, reduce, type Screen } from './src/flow';
import { mockPermissions, type Permission, type PermissionResult } from './src/permissions';
import { Button, Card, Notice, RatingSummary, styles, tokens } from './src/ui';
import { StaticDestinationPicker } from './src/StaticDestinationPicker';
import { ConnectedDemo } from './src/ConnectedDemo';
import { subscribeRideOpens } from './src/rideNotifications';
import type { RideOpen } from './src/notificationData';

const titles: Record<Screen, string> = { home: '어디서 타시나요?', stops: '정류장과 방향', buses: '버스를 비교해요', destination: '어디서 내리시나요?', confirm: '탑승 전 확인', riding: '목적지까지 함께', exit: '지금 내리셨나요?', rating: '이용은 어떠셨나요?', done: '평가를 저장했어요' };
export default function App() {
  const [flow, dispatch] = useReducer(reduce, initial);
  const [notificationOpen, setNotificationOpen] = useState<RideOpen | null>(null);
  const acknowledgeNotification = useCallback((id: string) => setNotificationOpen(current => current?.requestId===id ? null : current), []);
  useEffect(() => subscribeRideOpens(event => {
    setNotificationOpen(event); dispatch({ type: 'screen', screen: 'home' });
  }), []);
  const [scenario, setScenario] = useState<Scenario>('normal');
  const [query, setQuery] = useState('');
  const stopSearch = useRef<TextInput>(null);
  const [searchError, setSearchError] = useState('');
  const [direct, setDirect] = useState(false);
  const [detail, setDetail] = useState(false);
  const [detailCandidate, setDetailCandidate] = useState(0);
  const [cancel, setCancel] = useState(false);
  const [permission, setPermission] = useState<Permission | null>(null);
  const [permissionResult, setPermissionResult] = useState<PermissionResult>('denied');
  const [locationNotice, setLocationNotice] = useState('');
  const [notificationNotice, setNotificationNotice] = useState('');
  const data = arrivals(scenario);
  const candidate = data.arrivals[flow.candidate];
  const directions = arrivalDirections(data);
  const blocked = ['loading', 'error', 'offline'].includes(scenario);
  const destination = route.stops.find(s => s.routeStopId === flow.destination);
  const boarding = route.stops.find(s => s.routeStopId === flow.boardingRouteStopId);
  const active = flow.rideStatus === 'SELECTED' || flow.rideStatus === 'RIDING';
  function back() {
    if (permission) setPermission(null);
    else if (cancel) setCancel(false);
    else if (detail) setDetail(false);
    else if (flow.screen === 'confirm') setCancel(true);
    else dispatch({ type: 'back' });
  }
  useEffect(() => {
    const listener = BackHandler.addEventListener('hardwareBackPress', () => { back(); return true; });
    return () => listener.remove();
  });
  function search() {
    const value = query.trim();
    if (!value || [...value].length > 30) { setSearchError('정류장 이름을 1~30자로 입력해주세요'); return; }
    setSearchError('');
  }
  async function requestPermission() {
    if (!permission) return;
    const result = await mockPermissions(permissionResult).request(permission);
    if (permission === 'location') setLocationNotice(result === 'denied' ? '위치 없이 정류장을 직접 고를 수 있어요' : 'DEMO 위치 허용 상태예요. 실제 위치는 조회하지 않아요');
    else setNotificationNotice(result === 'denied' ? '알림이 꺼져 있어요. 앱에서 남은 정류장을 확인해주세요' : 'DEMO 알림 허용 상태예요. 실제 알림은 발송하지 않아요');
    setPermission(null);
  }
  function retry() { setScenario('normal'); dispatch({ type: 'clearError' }); }
  function go(screen: Screen) { setQuery(''); setSearchError(''); dispatch({ type: 'screen', screen }); }
  const filtered = route.stops.filter(s => !direct || s.name.includes(query.trim()));
  return <ScrollView style={app.page} contentContainerStyle={app.content} keyboardShouldPersistTaps="handled">
    <View style={app.header}><Text style={app.brand}>진주동행버스</Text><Text style={app.badge}>DEMO · 시연 전용</Text></View>
    <Text style={styles.muted}>기본 화면은 시연용이며 실제 운행 안내가 아닙니다</Text>
    <View style={styles.row}>{(Object.keys(scenarios) as Scenario[]).map(key => <Button key={key} label={scenarios[key]} secondary selected={scenario === key} onPress={() => setScenario(key)} />)}</View>
    <Text style={styles.muted}>시험 상태 전환 · 입력과 탑승 상태는 유지돼요</Text>
    {flow.screen !== 'home' && <Button secondary label="뒤로" onPress={back} />}
    <Text accessibilityRole="header" style={styles.title}>{titles[flow.screen]}</Text>
    {flow.error && <Notice>{flow.error}</Notice>}
    {scenario === 'loading' && <Notice>불러오는 중이에요. 시험 상태에서 정상을 선택하면 계속할 수 있어요.</Notice>}
    {scenario === 'error' && <Card><Notice>정보를 불러오지 못했어요</Notice><Button label="다시 시도" onPress={retry} /></Card>}
    {scenario === 'offline' && <Card><Notice>인터넷 연결을 확인해주세요. 보이는 내용은 이전 시연 정보예요.</Notice><Button label="연결 복구 후 다시 시도" onPress={retry} /></Card>}
    {scenario === 'stale' && <Notice>최신 정보가 아닐 수 있어요. 화면을 유지하고 다시 불러올 수 있어요.</Notice>}
    {permission && <Card>
      <Text style={styles.body}>{permission === 'location' ? '내 주변 정류장을 찾을 때 위치를 사용해요. 거부해도 이름으로 찾을 수 있어요.' : '하차 시점을 안내하기 위한 알림이에요. 거부해도 앱에서 확인할 수 있어요.'}</Text>
      <Text style={styles.muted}>OS 팝업 대신 시험 결과를 선택합니다</Text>
      <View style={styles.row}>{(['granted', 'denied'] as const).map(result => <Button key={result} secondary selected={permissionResult === result} label={result === 'granted' ? '허용 시험' : '거부 시험'} onPress={() => setPermissionResult(result)} />)}</View>
      <Button label="권한 요청 시험" onPress={requestPermission} /><Button secondary label="나중에" onPress={() => setPermission(null)} />
    </Card>}
    {cancel && <Card><Text style={styles.body}>선택한 버스를 취소할까요? 실제 중간 하차는 하차 완료를 사용해주세요.</Text>
      <Button label="취소할게요" onPress={() => { dispatch({ type: 'cancel' }); setCancel(false); }} />
      <Button secondary label="선택 유지" onPress={() => setCancel(false)} /></Card>}
    {flow.screen === 'home' && <>
      <View style={app.map}><Text style={styles.muted}>시연 지도 영역 · 지도 SDK 미연결</Text><Text style={app.mapStop}>● 정류장</Text><Text style={styles.muted}>좌표는 확인되지 않았어요</Text><Button secondary label="내 위치" onPress={() => setPermission('location')} /></View>
      {locationNotice ? <Notice>{locationNotice}</Notice> : null}
      <Card><Text style={styles.body}>경상국립대학교 · 시연 정류장</Text>
        {active ? <Button label="선택한 이용으로 돌아가기" onPress={() => go(flow.rideStatus === 'RIDING' ? 'riding' : 'confirm')} /> : <Button label="정류장 변경" onPress={() => go('stops')} />}
        {flow.rideStatus === 'COMPLETED' && !flow.submittedBody && <Button secondary label="평가 이어쓰기" onPress={() => go('rating')} />}
      </Card>
      <StaticDestinationPicker />
      <ConnectedDemo notificationOpen={notificationOpen} onNotificationHandled={acknowledgeNotification} />
    </>}
    {flow.screen === 'stops' && <Card>
      <TextInput ref={stopSearch} accessibilityLabel="정류장 이름" placeholder="정류장 이름 검색" value={query} onChangeText={value => { setQuery(value); setSearchError(''); }} style={styles.input} />
      <Button secondary label="이름 검색" onPress={search} />
      {searchError ? <Notice>{searchError}</Notice> : null}
      {query && !data.stop.name.includes(query.trim()) ? <Notice>검색 결과가 없어요. 이름을 바꾸거나 다른 시험 상태를 선택해주세요.</Notice> : <>
        <Text style={styles.body}>{data.stop.name}</Text>
        {!directions.length && <><Notice>{data.arrivals.length ? '방향 또는 탑승 위치를 확인할 수 없어요' : '현재 도착 정보가 없어요'}</Notice><Button secondary label="새로고침" onPress={retry} /><Button secondary label="정류장 변경" onPress={() => { setQuery(''); setSearchError(''); stopSearch.current?.focus(); }} /></>}
        {directions.map(direction => <View key={direction.key} style={{ gap: 8 }}>
          <Text style={styles.body}>{direction.routeNo}번 · {direction.label} · DEMO</Text>
          <Button label="이 방향 버스 보기" disabled={blocked || !!searchError} onPress={() => go('buses')} />
        </View>)}
      </>}
    </Card>}
    {flow.screen === 'buses' && <>
      <Text style={styles.body}>{directions.map(d => `${d.routeNo}번 · ${d.label}`).join(' / ')}</Text><Text style={styles.muted}>{data.meta.observedAt ? `시연 관측 시각 ${data.meta.observedAt}` : '원천 관측 시각 확인 불가'} · 시연 수신 시각 {data.meta.fetchedAt}</Text>
      <Button secondary label="다시 불러오기" onPress={retry} />
      {!data.arrivals.length && <Card><Notice>현재 도착 정보가 없어요</Notice><Button label="정류장 변경" onPress={() => go('stops')} /></Card>}
      {data.arrivals.map((bus, index) => <Card key={index}>
        <Text style={styles.body}>{index === 0 ? '첫 번째 후보' : '다음 후보'} · {bus.vehicle?.vehicleNo ?? '차량 확인 불가'}</Text>
        <Text style={styles.body}>도착 예정 시간 확인 불가</Text><RatingSummary summary={bus.ratingSummary} />
        {!boardingOccurrence(bus) && <Notice>방향 또는 탑승 위치를 확인할 수 없어 선택할 수 없어요</Notice>}
        <Button secondary label={`후보 ${index + 1} 평가 상세`} onPress={() => { setDetailCandidate(index); setDetail(true); }} />
        <Button label={`후보 ${index + 1} 선택`} disabled={blocked || !boardingOccurrence(bus)} onPress={() => { dispatch({ type: 'choose', candidate: index, arrival: bus }); setDirect(false); setQuery(''); }} />
      </Card>)}
      {detail && <Card><Text style={styles.body}>최근 30일 공개 평가 · DEMO</Text><RatingSummary summary={data.arrivals[detailCandidate]?.ratingSummary ?? null} /><Text style={styles.muted}>기타 자유글은 공개하지 않아요. 상세 사유 집계는 이 Mock에 없습니다.</Text><Button label="상세 닫기" onPress={() => setDetail(false)} /></Card>}
    </>}
    {flow.screen === 'destination' && <Card>
      <View style={styles.row}><Button label="이후 정류장 목록" secondary selected={!direct} onPress={() => { setDirect(false); setQuery(''); }} /><Button label="직접 찾기" secondary selected={direct} onPress={() => setDirect(true)} /></View>
      {direct && <><TextInput accessibilityLabel="목적지 이름" placeholder="정류장 이름으로 찾기" value={query} onChangeText={setQuery} style={styles.input} /><Text style={styles.muted}>지도 선택은 실제 지도 연결 후 제공해요. 같은 노선의 이후 정류장만 선택할 수 있어요.</Text></>}
      {scenario === 'empty' || !filtered.length ? <Notice>이후 정류장을 찾지 못했어요. 검색어를 바꾸거나 뒤로 돌아가세요.</Notice> : filtered.map(stop => <Button secondary selected={flow.destination === stop.routeStopId} key={stop.routeStopId} label={`${stop.name} · ${stop.sequence}번째${stop.routeStopId === boarding?.routeStopId ? ' (탑승 위치)' : ''}`} onPress={() => dispatch({ type: 'destination', id: stop.routeStopId })} />)}
      <Button label="목적지 확인" disabled={blocked || scenario === 'empty'} onPress={() => dispatch({ type: 'confirm' })} />
    </Card>}
    {flow.screen === 'confirm' && <Card>
      <Text style={styles.body}>100번 · 진주역 방면</Text><Text style={styles.body}>경상국립대학교 → {destination?.name}</Text>
      <Text style={styles.body}>{candidate?.vehicle?.vehicleNo ?? '차량을 확인하지 못했어요'}</Text>
      <Text style={styles.muted}>수동 탑승 버튼은 차량 확인을 보장하지 않아요</Text>
      <Button label="탑승했어요" disabled={blocked} onPress={() => dispatch({ type: 'board' })} /><Button secondary label="선택 취소" onPress={() => setCancel(true)} />
    </Card>}
    {flow.screen === 'riding' && <Card>
      <Text style={styles.body}>목적지 · {destination?.name}</Text><Text style={styles.title}>남은 정류장 확인 불가</Text>
      <Text style={styles.muted}>GPS 보조 정보 없음 · 차량 판정에 사용하지 않아요</Text>
      <Button secondary label="목적지 변경" onPress={() => { setQuery(''); dispatch({ type: 'edit' }); }} />
      <Button secondary label="알림 권한 안내" onPress={() => setPermission('notifications')} />
      {notificationNotice ? <Notice>{notificationNotice}</Notice> : null}
      <Button label="하차했어요" onPress={() => go('exit')} /><Button secondary label="잘못 탄 버스예요" onPress={() => setCancel(true)} />
    </Card>}
    {flow.screen === 'exit' && <Card><Text style={styles.body}>목적지 전 중간 하차도 하차 완료예요. 목적지를 지나도 자동 종료하지 않아요.</Text><Button label="하차 완료" disabled={blocked} onPress={() => dispatch({ type: 'complete' })} /><Button secondary label="계속 탑승" onPress={() => go('riding')} /></Card>}
    {flow.screen === 'rating' && <Card>
      <Text style={styles.body}>별점을 선택해주세요</Text><View style={styles.row}>{[1, 2, 3, 4, 5].map(score => <Button key={score} secondary selected={flow.draft.score === score} label={`${score}점`} onPress={() => dispatch({ type: 'draft', draft: { ...flow.draft, score, other: score === 5 ? false : flow.draft.other } })} />)}</View>
      {flow.draft.score !== 5 && <><Text style={styles.body}>1~4점은 사유가 필요해요. 현재 계약 사유는 기타뿐이에요.</Text><Button secondary selected={flow.draft.other} label="기타" onPress={() => dispatch({ type: 'draft', draft: { ...flow.draft, other: !flow.draft.other } })} /></>}
      {flow.draft.other && flow.draft.score !== 5 && <><Text style={styles.muted}>개인정보 입력 금지 · 비공개 저장 · 1~100자</Text><TextInput multiline accessibilityLabel="기타 사유" placeholder="짧은 글을 입력해주세요" value={flow.draft.text} onChangeText={text => dispatch({ type: 'draft', draft: { ...flow.draft, text } })} style={styles.input} /><Text style={styles.muted}>{[...flow.draft.text.trim()].length}/100자</Text></>}
      <Button label="평가 제출" disabled={scenario === 'loading'} onPress={() => dispatch({ type: 'submit', unavailable: scenario === 'offline' || scenario === 'error' })} />
      {flow.error && blocked && <Button label="연결 복구 후 재시도 준비" secondary onPress={retry} />}
      <Button secondary label="건너뛰기" onPress={() => go('home')} />
    </Card>}
    {flow.screen === 'done' && <Card><Notice>DEMO 평가 저장을 시험했어요. 실제 서버에 저장하지 않았으며 공개 집계에 포함되지 않아요.</Notice><Button label="지도로 돌아가기" onPress={() => go('home')} /></Card>}
    <Text style={styles.muted}>이용 상태: {flow.rideStatus ?? '선택 전'} · 데이터 계약 1.0.0</Text>
  </ScrollView>;
}
const app = StyleSheet.create({
  page: { flex: 1, backgroundColor: tokens.color.paper },
  content: { padding: 20, paddingTop: 56, paddingBottom: 48, gap: 16, maxWidth: 620, width: '100%', alignSelf: 'center' },
  header: { flexDirection: 'row', flexWrap: 'wrap', gap: 10, alignItems: 'center', justifyContent: 'space-between' },
  brand: { fontSize: 18, fontWeight: '700', color: tokens.color.ink },
  badge: { fontSize: 13, color: tokens.color.primary, backgroundColor: '#DDF2EC', padding: 8, borderRadius: 10 },
  map: { minHeight: 240, backgroundColor: '#E1E9E6', borderRadius: 24, padding: 20, justifyContent: 'space-between', gap: 12 },
  mapStop: { fontSize: 25, color: tokens.color.primary, textAlign: 'center' },
});
