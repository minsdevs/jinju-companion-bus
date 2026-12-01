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
}
export function StopMap(_props: StopMapProps) {
  return <Notice>지도는 휴대폰 앱에서 볼 수 있어요.</Notice>;
}
