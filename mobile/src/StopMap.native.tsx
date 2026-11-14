import React, { useEffect, useState } from 'react';
import { Text, useWindowDimensions, View } from 'react-native';
import { Button, Notice, styles } from './ui';
import type { StopMapProps } from './StopMap';
import type { RouteStop } from './destinations';

class MapBoundary extends React.Component<{ children: React.ReactNode }, { failed: boolean }> {
  state = { failed: false };
  static getDerivedStateFromError() { return { failed: true }; }
  render() { return this.state.failed ? <Notice>이 빌드에서 지도를 열지 못했어요. 아래 목록·검색으로 계속 선택할 수 있어요.</Notice> : this.props.children; }
}
function NativeMap({ stops, selectedId, showSequence = true, compact = false, onSelect }: StopMapProps) {
  // Lazy load so older development builds still retain the manual path.
  const { NaverMapView, NaverMapMarkerOverlay } = require('@mj-studio/react-native-naver-map') as typeof import('@mj-studio/react-native-naver-map');
  const { height } = useWindowDimensions();
  const [ready, setReady] = useState(false);
  const [waiting, setWaiting] = useState(false);
  useEffect(() => { const timer = setTimeout(() => setWaiting(true), 10000); return () => clearTimeout(timer); }, []);
  const located = stops.filter((stop): stop is RouteStop & { location: { lat: number; lng: number } } => !!stop.location && Number.isFinite(stop.location.lat) && Number.isFinite(stop.location.lng));
  const center = located.find(stop => stop.routeStopId === selectedId) ?? located[0];
  if (!center) return <Notice>선택 목록에 지도 좌표가 없어요. 아래 이름 목록으로 선택해주세요.</Notice>;
  return <>
    {!compact && <Text style={styles.muted}>시연 정류장이에요. 현재 차량 위치는 표시하지 않아요.</Text>}
    <View style={{ height: compact ? Math.max(160, Math.min(300, height * .28)) : 280, marginBottom: compact ? 24 : 0, borderRadius: compact ? 0 : 12, overflow: 'hidden' }}>
      <NaverMapView key={center.routeStopId} style={{ flex: 1 }} initialCamera={{ latitude: center.location.lat, longitude: center.location.lng, zoom: 13 }} isShowLocationButton={false} onInitialized={() => setReady(true)}>
        {located.map(stop => <NaverMapMarkerOverlay key={stop.routeStopId} latitude={stop.location.lat} longitude={stop.location.lng} caption={compact && selectedId !== stop.routeStopId ? undefined : { text: showSequence ? `${stop.name} · ${stop.sequence}` : stop.name, requestedWidth: 130 }} width={selectedId === stop.routeStopId ? 32 : 24} height={selectedId === stop.routeStopId ? 40 : 32} onTap={() => onSelect(stop)} />)}
      </NaverMapView>
    </View>
    {!compact && <Notice>{waiting || ready ? '지도가 보이지 않으면 아래 목록·검색으로 선택해주세요.' : '지도를 준비하고 있어요. 기다리는 동안 아래 목록·검색을 사용할 수 있어요.'}</Notice>}
  </>;
}
export function StopMap(props: StopMapProps) {
  const [visible, setVisible] = useState(props.initiallyVisible ?? false);
  return <>
    {!props.compact && <Button secondary label={visible ? '실제 지도 접기' : '실제 지도로 정류장 선택'} onPress={() => setVisible(!visible)} />}
    {visible && <MapBoundary><NativeMap {...props} /></MapBoundary>}
  </>;
}
