import { Platform } from 'react-native';
import { requireOptionalNativeModule } from 'expo';

export type RideLivePayload = {
  /** 예: "중앙시장까지 2정거장" */ title: string;
  /** 예: "100번 · 다음 정류장 중앙시장" */ body: string;
  /** Android 16 상태바 칩 글자(짧게). 예: "2정거장" */ chip?: string;
  /** 타는 곳~내리는 곳 구간 수 */ total: number;
  /** 지나온 구간 수 */ done: number;
};
export type IslandPayload = { remaining: number | null; progress: number; destination: string; message: string };
type Native = {
  update(payload: RideLivePayload): void; alert(title: string, body: string): void; end(): void; promotedAvailable(): boolean; notificationsEnabled(): boolean;
  canDrawOverlays(): boolean; openOverlaySettings(): void; batteryOptimizationIgnored(): boolean; requestIgnoreBatteryOptimizations(): void; startTicker(ms: number): void; stopTicker(): void;
  addListener(event: 'onTick', listener: () => void): { remove(): void }; islandUpdate(payload: IslandPayload): void; islandShow(): void; islandHide(): void;
};
// 네이티브 모듈이 없는 빌드(웹·iOS·이전 APK)에서는 아무것도 하지 않는다.
const native = Platform.OS === 'android' ? requireOptionalNativeModule<Native>('RideLive') : null;
export const RideLive = {
  available: !!native,
  update(payload: RideLivePayload) { try { native?.update(payload); } catch { /* 알림 실패는 이용 흐름을 막지 않는다 */ } },
  alert(title: string, body: string) { try { native?.alert(title, body); } catch { /* 무시 */ } },
  end() { try { native?.end(); } catch { /* 무시 */ } },
  promotedAvailable() { try { return native?.promotedAvailable() ?? false; } catch { return false; } },
  notificationsEnabled() { try { return native?.notificationsEnabled() ?? false; } catch { return false; } },
  /** 다이나믹 아일랜드형 상단 알약(다른 앱 위에 표시 권한 필요). */
  canDrawOverlays() { try { return native?.canDrawOverlays() ?? false; } catch { return false; } },
  openOverlaySettings() { try { native?.openOverlaySettings(); } catch { /* 무시 */ } },
  islandUpdate(payload: IslandPayload) { try { native?.islandUpdate(payload); } catch { /* 무시 */ } },
  islandShow() { try { native?.islandShow(); } catch { /* 무시 */ } },
  islandHide() { try { native?.islandHide(); } catch { /* 무시 */ } },
  /** 배터리 최적화 예외가 적용돼 있는지. 백그라운드에서 프로세스가 유지되는 데 영향을 준다. */
  batteryIgnored() { try { return native?.batteryOptimizationIgnored() ?? true; } catch { return true; } },
  requestBatteryExemption() { try { native?.requestIgnoreBatteryOptimizations(); } catch { /* 무시 */ } },
  /** 앱이 화면 뒤에 있어도 동작하는 주기 신호. 없으면 null을 돌려준다. */
  onTick(intervalMs: number, listener: () => void): (() => void) | null {
    if (!native) return null;
    try {
      const subscription = native.addListener('onTick', listener);
      native.startTicker(intervalMs);
      return () => { try { native.stopTicker(); subscription.remove(); } catch { /* 무시 */ } };
    } catch { return null; }
  },
};
