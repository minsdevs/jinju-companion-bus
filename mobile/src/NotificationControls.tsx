import React, { useEffect, useState } from 'react';
import { AppState, Platform, Text } from 'react-native';
import type { ServerClient } from './serverClient';
import { cancelRideTrials, notificationPermission, scheduleRideTrial } from './rideNotifications';
import { Button, Notice, styles } from './ui';
export function NotificationControls({api,ridingId,busy,run,developer = false}: {developer?:boolean;api:ServerClient;ridingId:string|null;busy:boolean;run:(action:()=>Promise<void>)=>Promise<void>}) {
  const [permission,setPermission]=useState('미확인');
  const [notice,setNotice]=useState('');
  useEffect(()=>{
    if(ridingId)return;
    let current=true;
    void cancelRideTrials().catch(()=>{if(current)setNotice('대기 중인 시험 알림을 취소하지 못했어요. 시험 알림 취소 버튼으로 다시 시도해주세요. 수동 이용은 유지해요.');});
    return ()=>{current=false;};
  },[ridingId]);
  useEffect(()=>{
    let current=true;
    async function refresh() {
      try {
        const next=await notificationPermission(); if(!current)return;
        setPermission(next);
        if(next==='denied') { setNotice('알림이 꺼져 있어요. 앱 안의 수동 확인·하차는 계속할 수 있어요.'); await cancelRideTrials(); await api.removePushToken(); }
      } catch { if(current)setNotice('알림 설정 또는 서버 등록 해제를 확인하지 못했어요. 연결 후 직접 다시 확인해주세요. 수동 이용은 유지해요.'); }
    }
    void refresh(); const listener=AppState.addEventListener('change',state=>{if(state==='active')void refresh();});
    return ()=>{current=false;listener.remove();};
  },[api]);
  if (!developer && !ridingId) return null;
  if(Platform.OS==='web')return <Text style={styles.muted}>기기 알림 시험은 설치한 휴대폰 앱에서 진행해요. 원격 푸시 자격·서버 연결은 아직 준비 중이에요.</Text>;
  return <>
    <Text accessibilityRole="header" style={styles.body}>시연 알림 · 권한 {permission==='granted'?'허용됨':permission==='denied'?'거부됨':permission==='not-requested'?'요청 전':'미확인'}</Text>
    <Notice>휴대폰에서 울리는 시연용 알림이에요. 실제 하차 시점이나 서버에서 보낸 알림이 아니에요.</Notice>
    <Button secondary label="알림 허용하기" disabled={busy} onPress={()=>void run(async()=>{
      const next=await notificationPermission(true);setPermission(next);
      if(next==='denied'){await cancelRideTrials();await api.removePushToken();setNotice('알림이 거부됐어요. 수동 확인·하차는 계속할 수 있어요.');}
      else setNotice(next==='granted'?'알림 권한이 허용됐어요. 로컬 시험 알림을 예약할 수 있어요.':'알림 권한을 확인하지 못했어요. 수동 이용은 유지해요.');
    })}/>
    <Button secondary label="5초 뒤 시연 알림 받기" disabled={busy||!ridingId||permission!=='granted'} onPress={()=>void run(async()=>{
      if(!ridingId)throw new Error('서버에서 탑승 중인 이용을 먼저 확인해주세요');
      await scheduleRideTrial(ridingId);setNotice('5초 뒤 시연 알림을 예약했어요. 알림을 누르면 현재 이용을 확인해요.');
    })}/>
    {!ridingId&&<Notice>알림을 예약하려면 탑승 중이어야 해요. 목적지를 선택한 뒤 ‘위치 없이 탑승했어요’를 눌러주세요. 완료·취소한 이용은 새 이용을 선택해야 해요.</Notice>}
    <Button secondary label="시연 알림 취소" disabled={busy} onPress={()=>void run(async()=>{
      await cancelRideTrials();await api.removePushToken();setNotice('예약한 시연 알림을 취소했어요. OS 알림 권한 변경은 휴대폰 설정에서 직접 할 수 있어요.');
    })}/>
    {!!notice&&<Notice>{notice}</Notice>}
  </>;
}
