import React, { useEffect, useState } from 'react';
import { AppState, Platform, Text, View } from 'react-native';
import type { ServerClient } from './serverClient';
import { cancelRideTrials, notificationPermission, scheduleRideTrial } from './rideNotifications';
import { Button, Card, Chip, Icon, Notice, styles, T, tokens } from './ui';
export function NotificationControls({api,ridingId,busy,run,developer = false}: {developer?:boolean;api:ServerClient;ridingId:string|null;busy:boolean;run:(action:()=>Promise<void>)=>Promise<void>}) {
  const [permission,setPermission]=useState('미확인');
  const [notice,setNotice]=useState('');
  useEffect(()=>{
    if(ridingId)return;
    let current=true;
    void cancelRideTrials().catch(()=>{if(current)setNotice('예약된 알림을 취소하지 못했어요. 다시 시도해 주세요.');});
    return ()=>{current=false;};
  },[ridingId]);
  useEffect(()=>{
    let current=true;
    async function refresh() {
      try {
        const next=await notificationPermission(); if(!current)return;
        setPermission(next);
        if(next==='denied') { setNotice('알림이 꺼져 있어요. 휴대폰 설정에서 켤 수 있어요.'); await cancelRideTrials(); await api.removePushToken(); }
      } catch { if(current)setNotice('알림 설정을 확인하지 못했어요.'); }
    }
    void refresh(); const listener=AppState.addEventListener('change',state=>{if(state==='active')void refresh();});
    return ()=>{current=false;listener.remove();};
  },[api]);
  if (!developer && !ridingId) return null;
  if(Platform.OS==='web')return <Text style={styles.muted}>알림은 휴대폰 앱에서 받을 수 있어요.</Text>;
  const permissionLabel = permission==='granted'?'허용됨':permission==='denied'?'꺼짐':permission==='not-requested'?'요청 전':'미확인';
  return <Card flat style={{gap:10}}>
    <View style={{flexDirection:'row',alignItems:'center',gap:10}}>
      <Icon name="bell" size={22} color={tokens.color.routeFg}/>
      <View style={{flex:1}}><T v="bodyStrong" accessibilityRole="header">하차 알림 미리보기</T><T v="caption">알림이 어떻게 오는지 미리 받아볼 수 있어요.</T></View>
      <Chip label={permissionLabel} tone={permission==='granted'?'tint':permission==='denied'?'warn':'neutral'}/>
    </View>
    {permission!=='granted'&&<Button variant="tonal" size="md" label="알림 켜기" disabled={busy} onPress={()=>void run(async()=>{
      const next=await notificationPermission(true);setPermission(next);
      if(next==='denied'){await cancelRideTrials();await api.removePushToken();setNotice('알림을 허용하지 않았어요. 휴대폰 설정에서 바꿀 수 있어요.');}
      else setNotice(next==='granted'?'알림을 켰어요.':'알림 설정을 확인하지 못했어요.');
    })}/>}
    {permission==='granted'&&<Button variant="tonal" size="md" label="5초 뒤 알림 받아보기" disabled={busy||!ridingId} onPress={()=>void run(async()=>{
      if(!ridingId)throw new Error('버스에 탄 뒤에 받아볼 수 있어요.');
      await scheduleRideTrial(ridingId);setNotice('5초 뒤에 알림이 와요.');
    })}/>}
    {!ridingId&&<T v="caption">버스에 탄 뒤에 받아볼 수 있어요.</T>}
    <Button variant="text" size="md" label="알림 취소" disabled={busy} onPress={()=>void run(async()=>{
      await cancelRideTrials();await api.removePushToken();setNotice('예약한 알림을 취소했어요.');
    })}/>
    {!!notice&&<Notice tone={/못했|실패/.test(notice)?'error':/꺼져|거부/.test(notice)?'warn':'info'}>{notice}</Notice>}
  </Card>;
}
