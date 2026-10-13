import type { components } from './api.generated';
import { boardingOccurrence, route } from './fixtures';

type Schema = components['schemas'];
export type Screen = 'home' | 'stops' | 'buses' | 'destination' | 'confirm' | 'riding' | 'exit' | 'rating' | 'done';
export type Draft = { score: number | null; other: boolean; text: string };
export type Flow = {
  screen: Screen; rideStatus: Schema['RideStatus'] | null; destination: string | null;
  boardingRouteStopId: string | null;
  rideId: string | null; submittedBody: string | null; candidate: number; editing: boolean; originalDestination: string | null; draft: Draft; error: string | null;
};
export const initial: Flow = {
  screen: 'home', rideStatus: null, destination: null, rideId: null, submittedBody: null, candidate: 0, editing: false, originalDestination: null,
  boardingRouteStopId: null,
  draft: { score: null, other: false, text: '' }, error: null,
};
export type Action =
  | { type: 'screen'; screen: Screen }
  | { type: 'choose'; candidate: number; arrival: Schema['Arrival'] }
  | { type: 'destination'; id: string }
  | { type: 'edit' } | { type: 'confirm' } | { type: 'board' } | { type: 'complete' }
  | { type: 'cancel' } | { type: 'back' } | { type: 'submit'; unavailable: boolean }
  | { type: 'draft'; draft: Draft } | { type: 'clearError' };

export function ratingRequest(draft: Draft): Schema['RatingRequest'] | string {
  if (draft.score === null || !Number.isInteger(draft.score) || draft.score < 1 || draft.score > 5)
    return '별점을 1~5점에서 선택해주세요';
  if (draft.score < 5 && !draft.other) return '1~4점은 사유를 한 개 이상 선택해주세요';
  const text = draft.text.trim();
  if (draft.score < 5 && draft.other && (!text || [...text].length > 100 || /[\u0000-\u001f\u007f]/u.test(draft.text)))
    return '기타 글을 공백 제외 1~100자로 입력해주세요. 줄바꿈과 제어문자는 사용할 수 없어요';
  return { score: draft.score, reasonCodes: draft.score === 5 ? [] : ['OTHER'], otherText: draft.score === 5 ? null : text };
}

// Mock-only state transitions. No network success or server vehicle verification is inferred.
export function reduce(state: Flow, action: Action): Flow {
  switch (action.type) {
    case 'screen': return { ...state, screen: action.screen, error: null };
    case 'clearError': return { ...state, error: null };
    case 'choose': {
      const boarding = boardingOccurrence(action.arrival);
      if (!boarding) return { ...state, error: '방향과 탑승 위치를 확인할 수 없어 선택할 수 없어요' };
      return { ...initial, candidate: action.candidate, boardingRouteStopId: boarding.routeStopId, screen: 'destination' };
    }
    case 'destination': return { ...state, destination: action.id, error: null };
    case 'draft': return { ...state, draft: action.draft, error: null };
    case 'edit': return { ...state, editing: true, originalDestination: state.destination, screen: 'destination', error: null };
    case 'confirm': {
      const stop = route.stops.find(s => s.routeStopId === state.destination);
      const boarding = route.stops.find(s => s.routeStopId === state.boardingRouteStopId);
      if (!boarding || !stop || stop.sequence <= boarding.sequence)
        return { ...state, error: '이 버스가 앞으로 지나는 정류장을 골라주세요' };
      return { ...state, editing: false, rideId: state.rideId ?? '0b9f7a52-41c3-4d7e-9a8b-2c1d3e4f5a6b', rideStatus: state.editing ? 'RIDING' : 'SELECTED', screen: state.editing ? 'riding' : 'confirm', error: null };
    }
    case 'board': return state.rideStatus === 'SELECTED' ? { ...state, rideStatus: 'RIDING', screen: 'riding', error: null } : state;
    case 'complete': return state.rideStatus === 'RIDING' ? { ...state, rideStatus: 'COMPLETED', screen: 'rating', error: null } : state;
    case 'cancel': return { ...initial, rideStatus: 'CANCELLED', screen: state.rideStatus === 'SELECTED' ? 'buses' : 'home' };
    case 'submit': {
      if (state.rideStatus !== 'COMPLETED') return { ...state, error: '하차 상태를 먼저 확인해주세요' };
      const request = ratingRequest(state.draft);
      if (typeof request === 'string') return { ...state, error: request };
      if (state.submittedBody && state.submittedBody !== JSON.stringify(request)) return { ...state, error: '이미 저장한 평가와 내용이 달라요' };
      if (action.unavailable) return { ...state, error: '저장 여부를 확인하지 못했어요. 입력을 유지했어요. 연결 후 다시 시도해주세요' };
      return { ...state, screen: 'done', submittedBody: JSON.stringify(request), error: null };
    }
    case 'back': {
      const previous: Record<Screen, Screen> = { home: 'home', stops: 'home', buses: 'stops', destination: state.editing ? 'riding' : 'buses', confirm: 'buses', riding: 'home', exit: 'riding', rating: 'home', done: 'home' };
      if (state.screen === 'confirm') return { ...state, error: '선택을 취소하려면 선택 취소를 눌러주세요' };
      return { ...state, screen: previous[state.screen], destination: state.editing ? state.originalDestination : state.destination, editing: false, error: null };
    }
  }
}
