import React from 'react';
import { Notice } from './ui';
import type { RouteStop } from './destinations';
export interface StopMapProps {
  compact?: boolean;
  /** compact 지도 높이 비율(화면 높이 대비). 기본 0.36 */
  compactRatio?: number;
  stops: RouteStop[];
  selectedId?: string | null;
  showSequence?: boolean;
  initiallyVisible?: boolean;
  onSelect: (stop: RouteStop) => void;
  /** 지도가 멈췄을 때 보이는 중심 좌표(주변 정류장을 다시 불러오는 데 쓴다). */
  onViewportChange?: (center: { lat: number; lng: number }, zoom: number) => void;
  /** 이 좌표로 지도를 옮긴다(현재 위치로 찾기 등). */
  focus?: { lat: number; lng: number; zoom?: number; seq?: number } | null;
}
export function StopMap(_props: StopMapProps) {
  return <Notice>지도는 휴대폰 앱에서 볼 수 있어요.</Notice>;
}
