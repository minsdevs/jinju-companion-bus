import type { RideOpen } from './notificationData';
export async function notificationPermission(_request = false): Promise<'granted' | 'denied' | 'not-requested'> { return 'not-requested'; }
export async function scheduleRideTrial(_rideId: string) { throw new Error('로컬 알림 시험은 설치한 휴대폰 앱에서 진행해주세요'); }
export async function cancelRideTrials() {}
export function subscribeRideOpens(_callback: (open: RideOpen) => void) { return () => {}; }
