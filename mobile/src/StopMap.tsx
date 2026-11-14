import React from 'react';
import { Notice } from './ui';
import type { RouteStop } from './destinations';
export interface StopMapProps {
  compact?: boolean;
  stops: RouteStop[];
  selectedId?: string | null;
  showSequence?: boolean;
  initiallyVisible?: boolean;
  onSelect: (stop: RouteStop) => void;
}
export function StopMap(_props: StopMapProps) {
  return <Notice>실제 지도는 설치한 휴대폰 앱에서 확인해요. 아래 목록·검색은 지도 없이도 사용할 수 있어요.</Notice>;
}
