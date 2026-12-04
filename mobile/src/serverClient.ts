import type { components } from './api.generated';
import type { BoardLocation } from './locationEvidence';
type S = components['schemas'];
export interface LocalStore {
  get(key: string): Promise<string | null>;
  set(key: string, value: string): Promise<void>;
  remove(key: string): Promise<void>;
}
export function apiOrigin(input: string) {
  const url = new URL(input.trim());
  const host = url.hostname;
  const local = host === 'localhost' || host === '127.0.0.1' || /^10\.\d+\.\d+\.\d+$/.test(host) || /^192\.168\.\d+\.\d+$/.test(host) || /^172\.(1[6-9]|2\d|3[01])\.\d+\.\d+$/.test(host);
  if (url.username || url.password || url.search || url.hash || (url.pathname !== '/' && url.pathname !== '') || (url.protocol !== 'https:' && !(url.protocol === 'http:' && local)))
    throw new Error('시험 서버의 HTTPS 주소를 입력해주세요. HTTP는 로컬 시험 주소만 허용해요');
  return url.origin;
}
export class ServerError extends Error {
  constructor(public status: number, public code: string, public retryAfter: string | null = null) {
    super(`서버 요청 실패 (${status} · ${code})${retryAfter ? ' · 잠시 후 수동으로 다시 시도해주세요' : ''}`);
  }
}
export interface RatingDraft { score: number | null; reasonCodes: string[]; otherText: string; }
function readSelection(saved: string): { body: string; key: string } {
  try {
    const pending = JSON.parse(saved);
    if (!pending || typeof pending.key !== 'string' || !pending.key || typeof pending.body !== 'string') throw new Error();
    const body = JSON.parse(pending.body);
    if (!body || typeof body.boardingRouteStopId !== 'string' || !body.boardingRouteStopId || typeof body.destinationRouteStopId !== 'string' || !body.destinationRouteStopId || (body.candidateVehicleId != null && (typeof body.candidateVehicleId !== 'string' || !body.candidateVehicleId))) throw new Error();
    return { body: pending.body, key: pending.key };
  } catch {
    throw new Error('저장된 선택 정보를 읽지 못했어요. 서버에서 이용 상태를 복구해주세요. 새 선택 요청은 보내지 않았어요');
  }
}
export class ServerClient {
  private draftWrites: Promise<void> = Promise.resolve();
  readonly origin: string;
  private readonly prefix: string;
  constructor(origin: string, private store: LocalStore, private uuid: () => string, private transport: typeof fetch = (input, init) => fetch(input, init)) {
    this.origin = apiOrigin(origin);
    this.prefix = `server.${Array.from(this.origin).map(c => c.charCodeAt(0).toString(16).padStart(2, '0')).join('')}.`;
  }
  private key(name: string) { return this.prefix + name; }
  private async request<T>(path: string, method = 'GET', body?: unknown, key?: string, authenticated = true): Promise<T> {
    const token = authenticated ? await this.store.get(this.key('token')) : null;
    if (authenticated && !token) throw new Error('서버 연결을 먼저 시작해주세요');
    const abort = new AbortController();
    const timer = setTimeout(() => abort.abort(), 10000);
    try {
      const response = await this.transport(this.origin + '/api/v1' + path, {
        method, redirect: 'error', signal: abort.signal,
        headers: { ...(token ? { Authorization: `Bearer ${token}` } : {}), ...(body === undefined ? {} : { 'Content-Type': 'application/json' }), ...(key ? { 'Idempotency-Key': key } : {}) },
        ...(body === undefined ? {} : { body: JSON.stringify(body) }),
      });
      if (!response.ok) {
        const error = await response.json().catch(() => ({})) as { code?: unknown };
        throw new ServerError(response.status, typeof error.code === 'string' && /^[A-Z_]{1,50}$/.test(error.code) ? error.code : 'HTTP_ERROR', response.headers.get('Retry-After'));
      }
      if (response.status === 204) return undefined as T;
      return await response.json() as T;
    } catch (error) {
      if (error instanceof ServerError) throw error;
      throw new Error('서버 연결을 확인하지 못했어요. 같은 탑승과 입력을 유지했어요. 연결 후 직접 다시 시도해주세요');
    } finally { clearTimeout(timer); }
  }
  async hasSavedInstallation() { return !!await this.store.get(this.key('token')); }
  /** 기기에 남은 마지막 이용 id를 지운다(끝난 이용을 다시 열지 않게). */
  async forgetRide() { await this.store.remove(this.key('ride')); }
  /** 끝난 이용의 평가 초안·미전송 평가·이용 id를 모두 버린다('다음에 할게요' 선택). */
  async discardFinishedRide(id: string) {
    await this.clearRatingDraft(id);
    await this.store.remove(this.key(`rating.${id}`));
    await this.forgetRide();
  }
  setPushToken(body: S['PushTokenRequest']) { return this.request<void>('/installations/me/push-token', 'PUT', body); }
  removePushToken() { return this.request<void>('/installations/me/push-token', 'DELETE'); }
  async connect() {
    if (!await this.store.get(this.key('token'))) {
      const installation = await this.request<S['InstallationCreated']>('/installations', 'POST', undefined, undefined, false);
      if (typeof installation.token !== 'string' || !installation.token) throw new Error('설치 등록 응답을 확인하지 못했어요');
      await this.store.set(this.key('token'), installation.token);
    }
    return this.restore();
  }
  async restore() {
    const { ride } = await this.request<{ ride: S['Ride'] | null }>('/rides/active');
    if (ride) {
      await this.store.set(this.key('ride'), ride.rideId);
      const saved = await this.store.get(this.key('selection'));
      if (saved) {
        let body: S['CreateRideRequest'] | null = null;
        try { body = JSON.parse(readSelection(saved).body) as S['CreateRideRequest']; }
        catch { /* Preserve damaged pending data; it cannot invalidate the server's active ride. */ }
        if (body && body.boardingRouteStopId === ride.boarding.routeStopId && body.destinationRouteStopId === ride.destination.routeStopId && (!body.candidateVehicleId || body.candidateVehicleId === ride.vehicle?.vehicleId)) await this.store.remove(this.key('selection'));
      }
      return ride;
    }
    const id = await this.store.get(this.key('ride'));
    if (!id) return null;
    try {
      const restored = await this.request<S['Ride']>(`/rides/${encodeURIComponent(id)}`);
      if (restored.rating.submitted) { await this.store.remove(this.key(`rating.${id}`)); await this.clearRatingDraft(id); }
      // 이미 평가까지 끝난 이용·취소·만료된 이용은 앱을 다시 열 때 화면을 붙잡지 않는다.
      const finished = restored.status === 'CANCELLED' || restored.status === 'EXPIRED'
        || (restored.status === 'COMPLETED' && restored.rating.submitted);
      if (finished) { await this.store.remove(this.key('ride')); return null; }
      return restored;
    }
    catch (error) {
      if (error instanceof ServerError && error.status === 404) { await this.store.remove(this.key('ride')); return null; }
      throw error;
    }
  }
  stops(query: string) { return this.request<S['StopList']>(`/stops?query=${encodeURIComponent(query.trim())}`); }
  nearby(latitude: number, longitude: number, radiusM = 800) { return this.request<S['StopList']>(`/stops/nearby?lat=${latitude}&lng=${longitude}&radiusM=${radiusM}`); }
  arrivals(id: string) { return this.request<S['StopArrivals']>(`/stops/${encodeURIComponent(id)}/arrivals`); }
  route(id: string, direction: string) { return this.request<S['RouteStops']>(`/routes/${encodeURIComponent(id)}/stops?direction=${encodeURIComponent(direction)}`); }
  reasons() { return this.request<{ items: S['RatingReason'][] }>('/rating-reasons'); }
  async select(body: S['CreateRideRequest']) {
    const encoded = JSON.stringify(body);
    const saved = await this.store.get(this.key('selection'));
    const pending = saved ? readSelection(saved) : { body: encoded, key: this.uuid() };
    if (pending.body !== encoded) throw new Error('이전 선택의 결과를 먼저 복구하거나 같은 선택을 다시 시도해주세요');
    await this.store.set(this.key('selection'), JSON.stringify(pending));
    try {
      const ride = await this.request<S['Ride']>('/rides', 'POST', body, pending.key);
      await this.store.set(this.key('ride'), ride.rideId);
      await this.store.remove(this.key('selection'));
      return ride;
    } catch (error) {
      if (error instanceof ServerError && error.status === 400) await this.store.remove(this.key('selection'));
      throw error;
    }
  }
  async retrySelection() {
    const saved = await this.store.get(this.key('selection'));
    if (!saved) throw new Error('재시도할 선택 요청이 없어요');
    const pending = readSelection(saved);
    return this.select(JSON.parse(pending.body) as S['CreateRideRequest']);
  }
  board(id: string, location: BoardLocation | null = null) { return this.request<S['Ride']>(`/rides/${encodeURIComponent(id)}/board`, 'POST', { method: 'USER_CONFIRM', deviceLocation: location }); }
  changeDestination(id: string, routeStopId: string) { return this.request<S['Ride']>(`/rides/${encodeURIComponent(id)}/destination`, 'PATCH', { destinationRouteStopId: routeStopId }); }
  async restoreActiveFromAlert(rideId: string) {
    const { ride } = await this.request<{ ride: S['Ride'] | null }>('/rides/active');
    if (!ride || ride.rideId !== rideId || !['SELECTED', 'RIDING'].includes(ride.status)) return null;
    await this.store.set(this.key('ride'), ride.rideId);
    return ride;
  }
  complete(id: string) { return this.request<S['Ride']>(`/rides/${encodeURIComponent(id)}/complete`, 'POST'); }
  cancel(id: string) { return this.request<S['Ride']>(`/rides/${encodeURIComponent(id)}/cancel`, 'POST'); }
  saveRatingDraft(id: string, draft: RatingDraft): Promise<void> {
    // Snapshot now; serialize rapid keystrokes and deletion after submission.
    const encoded = JSON.stringify(draft);
    const write = this.draftWrites.then(() => this.store.set(this.key(`draft.${id}`), encoded));
    this.draftWrites = write.catch(() => {});
    return write;
  }
  async ratingDraft(id: string): Promise<RatingDraft | null> {
    await this.draftWrites;
    const pending = await this.pendingRating(id);
    if (pending) return { ...pending, otherText: pending.otherText ?? '' };
    const saved = await this.store.get(this.key(`draft.${id}`));
    return saved ? JSON.parse(saved) as RatingDraft : null;
  }
  async clearRatingDraft(id: string) {
    const clear = this.draftWrites.then(() => this.store.remove(this.key(`draft.${id}`)));
    this.draftWrites = clear.catch(() => {});
    await clear;
  }
  async rate(id: string, body: S['RatingRequest']) {
    const key = this.key(`rating.${id}`);
    const encoded = JSON.stringify(body);
    const saved = await this.store.get(key);
    if (saved && saved !== encoded) throw new Error('저장 결과가 미확인인 평가가 있어요. 같은 내용을 먼저 재시도해주세요');
    await this.store.set(key, encoded);
    try {
      const rating = await this.request<S['Rating']>(`/rides/${encodeURIComponent(id)}/rating`, 'POST', body);
      await this.store.remove(key);
      await this.clearRatingDraft(id);
      return rating;
    } catch (error) {
      if (error instanceof ServerError && error.status === 400) await this.store.remove(key);
      throw error;
    }
  }
  async pendingRating(id: string): Promise<S['RatingRequest'] | null> {
    const saved = await this.store.get(this.key(`rating.${id}`));
    return saved ? JSON.parse(saved) as S['RatingRequest'] : null;
  }
}
