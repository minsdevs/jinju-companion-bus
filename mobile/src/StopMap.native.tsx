import React, { useEffect, useRef, useState } from 'react';
import { Text, useWindowDimensions, View } from 'react-native';
import { Button, Notice, styles } from './ui';
import type { StopMapProps } from './StopMap';
import type { RouteStop } from './destinations';

class MapBoundary extends React.Component<{ children: React.ReactNode }, { failed: boolean }> {
  state = { failed: false };
  static getDerivedStateFromError() { return { failed: true }; }
  render() { return this.state.failed ? <Notice>지도를 불러오지 못했어요. 아래 목록에서 골라 주세요.</Notice> : this.props.children; }
}
function NativeMap({ stops, selectedId, showSequence = true, compact = false, compactRatio = .36, onSelect, onViewportChange, focus }: StopMapProps) {
  // Lazy load so older development builds still retain the manual path.
  const { NaverMapView, NaverMapMarkerOverlay } = require('@mj-studio/react-native-naver-map') as typeof import('@mj-studio/react-native-naver-map');
  const mapRef = useRef<import('@mj-studio/react-native-naver-map').NaverMapViewRef | null>(null);
  const { height } = useWindowDimensions();
  const [ready, setReady] = useState(false);
  const [waiting, setWaiting] = useState(false);
  useEffect(() => { const timer = setTimeout(() => setWaiting(true), 10000); return () => clearTimeout(timer); }, []);
  const located = stops.filter((stop): stop is RouteStop & { location: { lat: number; lng: number } } => !!stop.location && Number.isFinite(stop.location.lat) && Number.isFinite(stop.location.lng));
  // 정류장이 아직 없어도 지도는 진주 중심으로 띄운다(검색·주변 결과가 오면 마커가 붙는다).
  const center = located.find(stop => stop.routeStopId === selectedId) ?? located[0]
    ?? { routeStopId: 'jinju', location: { lat: 35.1802, lng: 128.1076 } };
  // 사용자가 지도를 옮기면 멈춘 시점의 중심으로 주변 정류장을 다시 불러오게 알린다.
  useEffect(() => {
    if (!focus) return;
    const timer = setTimeout(() => {
      try {
        mapRef.current?.animateCameraTo({ latitude: focus.lat, longitude: focus.lng, zoom: focus.zoom ?? 14 });
      }
      catch { /* 지도 준비 전이면 다음 조작에서 다시 시도한다 */ }
    }, 60);
    return () => clearTimeout(timer);
  }, [focus?.lat, focus?.lng, focus?.zoom, focus?.seq]);
  return <>
    <View style={{ height: compact ? Math.max(170, Math.min(340, height * compactRatio)) : 260, marginBottom: 0, borderRadius: compact ? 0 : 16, overflow: 'hidden' }}>
      <NaverMapView ref={mapRef} key="jinju-map" style={{ flex: 1 }}
        initialCamera={{ latitude: center.location.lat, longitude: center.location.lng, zoom: 13 }} isShowLocationButton={false} onInitialized={() => setReady(true)}
        onCameraIdle={event => onViewportChange?.({ lat: event.latitude, lng: event.longitude }, event.zoom ?? 13)}>
        {located.map(stop => <NaverMapMarkerOverlay key={stop.routeStopId} latitude={stop.location.lat} longitude={stop.location.lng} caption={compact && selectedId !== stop.routeStopId ? undefined : { text: showSequence ? `${stop.name} · ${stop.sequence}` : stop.name, requestedWidth: 130 }} width={selectedId === stop.routeStopId ? 32 : 24} height={selectedId === stop.routeStopId ? 40 : 32} onTap={() => onSelect(stop)} />)}
      </NaverMapView>
    </View>
  </>;
}
export function StopMap(props: StopMapProps) {
  const [visible, setVisible] = useState(props.initiallyVisible ?? false);
  return <>
    {!props.compact && <Button secondary label={visible ? '지도 접기' : '지도에서 고르기'} onPress={() => setVisible(!visible)} />}
    {visible && <MapBoundary><NativeMap {...props} /></MapBoundary>}
  </>;
}
