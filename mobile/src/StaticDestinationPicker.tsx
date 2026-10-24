import React, { useState } from 'react';
import { Text, TextInput, View } from 'react-native';
import { Button, Card, Notice, styles } from './ui';
import { destinationError, findStops, laterStops, routeKey, routeLabel, staticRoutes, type RouteStops, type RouteStop } from './destinations';
import { StopMap } from './StopMap';

export function StaticDestinationPicker() {
  const [open, setOpen] = useState(true);
  const [route, setRoute] = useState<RouteStops>(staticRoutes[0]);
  const [boarding, setBoarding] = useState<RouteStop | null>(null);
  const [destination, setDestination] = useState<RouteStop | null>(null);
  const [query, setQuery] = useState('시청');
  const [direct, setDirect] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [confirmed, setConfirmed] = useState(false);
  function changeRoute(next: RouteStops) {
    setRoute(next); setBoarding(null); setDestination(null); setError(null); setConfirmed(false); setDirect(false);
  }
  function chooseDestination(candidateRoute: RouteStops, stop: RouteStop) {
    const problem = destinationError(route, boarding?.routeStopId ?? '', candidateRoute, stop.routeStopId);
    setError(problem); setConfirmed(false);
    // Invalid attempts must not overwrite an already valid destination.
    if (!problem) setDestination(stop);
  }
  function chooseBoarding(stop: RouteStop) {
    setBoarding(stop); setQuery(''); setDestination(null); setConfirmed(false); setError(null);
  }
  const boardingStops = route.stops.filter(stop => stop.name.includes(query.trim()));
  const destinations = direct ? findStops(staticRoutes, query) : laterStops(route, boarding?.routeStopId ?? '').map(stop => ({ route, stop }));
  return <Card>
    <Text accessibilityRole="header" style={styles.body}>110·120번 정적 노선 목적지 시험 · DEMO</Text>
    <Text style={styles.muted}>실제 정적 자료에서 파생한 시험 목록이에요. 현재 운행·차량·도착 정보가 아니며 기존 100번 시연 탑승과 연결하지 않아요.</Text>
    <Button secondary label={open ? '정적 목록 닫기' : '정적 노선으로 목적지 고르기'} onPress={() => setOpen(!open)} />
    {open && <>
      <Notice>지도·위치 권한을 사용할 수 없어도 아래 수동 목록·검색으로 선택할 수 있어요.</Notice>
      <View style={styles.row}>{staticRoutes.map(item => <Button key={routeKey(item)} secondary selected={routeKey(route) === routeKey(item)} label={routeLabel(item)} onPress={() => changeRoute(item)} />)}</View>
      <Text style={styles.muted}>같은 이름이어도 정류장 ID·방향 코드·방문 순서를 구분해주세요. 방향 이름은 확인되지 않았어요.</Text>
      <StopMap initiallyVisible key={routeKey(route)} stops={route.stops} selectedId={destination?.routeStopId ?? boarding?.routeStopId} onSelect={stop => boarding ? chooseDestination(route, stop) : chooseBoarding(stop)} />
      {(!boarding || direct) && <TextInput accessibilityLabel={boarding ? '직접 찾을 목적지' : '탑승 정류장 검색'} style={styles.input} value={query} onChangeText={setQuery} placeholder="정류장 이름 검색" />}
      {!boarding ? <>
        <Text style={styles.body}>탑승 정류장을 선택해주세요</Text>
        {!boardingStops.length && <Notice>검색 결과가 없어요. 검색어를 지우거나 바꿔주세요.</Notice>}
        {boardingStops.map(stop => <Button key={stop.routeStopId} secondary label={`${stop.name} · ${stop.sequence}번째 · 정류장 ${stop.stopId.split(':').at(-1)}`} onPress={() => chooseBoarding(stop)} />)}
      </> : <>
        <Text style={styles.body}>탑승: {boarding.name} · {boarding.sequence}번째</Text>
        <Button secondary label="탑승 정류장 다시 선택" onPress={() => { setBoarding(null); setDestination(null); setConfirmed(false); setError(null); }} />
        <View style={styles.row}><Button secondary selected={!direct} label="이후 정류장 목록" onPress={() => { setDirect(false); setQuery(''); setError(null); }} /><Button secondary selected={direct} label="직접 찾기" onPress={() => { setDirect(true); setError(null); }} /></View>
        {error && <Notice>{error}</Notice>}
        {destination && <Text style={styles.body}>목적지: {destination.name} · {destination.sequence}번째</Text>}
        <Button label="정적 목적지 확인" disabled={!destination} onPress={() => {
          const problem = destinationError(route, boarding.routeStopId, route, destination?.routeStopId ?? '');
          setError(problem); setConfirmed(!problem);
        }} />
        {confirmed && <Notice>DEMO 목적지를 확인했어요: {boarding.name} → {destination?.name}. 실제 탑승·알림은 시작하지 않았어요.</Notice>}
        {!destinations.length && <Notice>{direct ? '검색 결과가 없어요. 검색어를 바꿔주세요.' : '이후 정류장이 없어요. 탑승 정류장이나 노선을 다시 선택해주세요.'}</Notice>}
        {destinations.map(item => <Button key={`${routeKey(item.route)}:${item.stop.routeStopId}`} secondary selected={destination?.routeStopId === item.stop.routeStopId} label={`${item.stop.name} · ${item.route.routeNo}번 · 방향 ${item.route.direction.code} · ${item.stop.sequence}번째 · 정류장 ${item.stop.stopId.split(':').at(-1)}`} onPress={() => chooseDestination(item.route, item.stop)} />)}
      </>}
    </>}
  </Card>;
}
