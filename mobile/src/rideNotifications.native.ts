import { Platform } from 'react-native';
import * as Notifications from 'expo-notifications';
import { parseRideOpen, type RideOpen } from './notificationData';
import { LocalRideTrials } from './localRideTrials';
// Local permission/scheduling only: no APNs registration, Expo project or remote token request.
Notifications.setNotificationHandler({ handleNotification: async notification => ({
  shouldShowBanner: !!parseRideOpen(notification.request.content.data,notification.request.identifier),
  shouldShowList: !!parseRideOpen(notification.request.content.data,notification.request.identifier),
  shouldPlaySound: false, shouldSetBadge: false,
}) });
function allowed(status: Notifications.NotificationPermissionsStatus) {
  return Platform.OS === 'ios' ? [Notifications.IosAuthorizationStatus.AUTHORIZED,Notifications.IosAuthorizationStatus.PROVISIONAL,Notifications.IosAuthorizationStatus.EPHEMERAL].includes(status.ios?.status ?? Notifications.IosAuthorizationStatus.NOT_DETERMINED) : status.granted;
}
export async function notificationPermission(request = false) {
  if (request && Platform.OS === 'android') await Notifications.setNotificationChannelAsync('demo-ride-test',{name:'DEMO 이용 화면 열기 시험',importance:Notifications.AndroidImportance.DEFAULT});
  const status = request ? await Notifications.requestPermissionsAsync({ios:{allowAlert:true,allowBadge:false,allowSound:false}}) : await Notifications.getPermissionsAsync();
  return allowed(status) ? 'granted' as const : status.status === 'denied' ? 'denied' as const : 'not-requested' as const;
}
const trials = new LocalRideTrials({
  pending: async () => (await Notifications.getAllScheduledNotificationsAsync()).map(item=>({identifier:item.identifier,data:item.content.data})),
  cancel: identifier => Notifications.cancelScheduledNotificationAsync(identifier),
  schedule: async rideId => {
    if (await notificationPermission() !== 'granted') throw new Error('알림 권한을 먼저 허용해주세요. 수동 이용은 계속할 수 있어요');
    await Notifications.scheduleNotificationAsync({
      content:{title:'DEMO · 이용 화면 열기 시험',body:'실제 하차 알림이 아니에요. 눌러서 현재 서버 이용 상태를 확인해요.',data:{type:'DEMO_RIDE_OPEN',rideId}},
      trigger:{type:Notifications.SchedulableTriggerInputTypes.TIME_INTERVAL,seconds:5,repeats:false,...(Platform.OS === 'android' ? {channelId:'demo-ride-test'} : {})},
    });
  },
});
export async function scheduleRideTrial(rideId: string) {
  await trials.schedule(rideId);
}
export async function cancelRideTrials() {
  await trials.cancel();
}
export function subscribeRideOpens(callback: (open: RideOpen) => void) {
  const receive=(response: Notifications.NotificationResponse) => {
    if(response.actionIdentifier!==Notifications.DEFAULT_ACTION_IDENTIFIER) return;
    const event=parseRideOpen(response.notification.request.content.data,response.notification.request.identifier);
    if(event) callback(event);
    Notifications.clearLastNotificationResponse();
  };
  const listener=Notifications.addNotificationResponseReceivedListener(receive);
  const previous=Notifications.getLastNotificationResponse(); if(previous) receive(previous);
  return () => listener.remove();
}
