import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Platform, Pressable, ScrollView, StatusBar, Text, View } from 'react-native';
import DevelopmentDemo from './DevelopmentDemo';
import { ConnectedDemo } from './src/ConnectedDemo';
import { subscribeRideOpens } from './src/rideNotifications';
import type { RideOpen } from './src/notificationData';
import { BusIcon, Button, LineIcon, mint, styles, tokens } from './src/ui';

export default function App() {
  const scroll = useRef<ScrollView>(null);
  const selectTab = (next: 'map' | 'bus' | 'ride') => { setTab(next); scroll.current?.scrollTo({ y: 0, animated: true }); };
  const [tab, setTab] = useState<'map' | 'bus' | 'ride'>('map');
  const [development, setDevelopment] = useState(false);
  const [notificationOpen, setNotificationOpen] = useState<RideOpen | null>(null);
  const acknowledge = useCallback((id: string) => setNotificationOpen(current => current?.requestId === id ? null : current), []);
  useEffect(() => subscribeRideOpens(event => { setDevelopment(false); selectTab('ride'); setNotificationOpen(event); }), []);
  const tools = process.env.EXPO_PUBLIC_DEVELOPMENT_TOOLS === '1';
  if (development && tools) return <><Button secondary label="사용자 화면으로" onPress={() => setDevelopment(false)} /><DevelopmentDemo /></>;
  return <View style={{ flex: 1, backgroundColor: tokens.color.paper }}>
    <StatusBar barStyle="dark-content" />
    <ScrollView ref={scroll} contentContainerStyle={{ paddingBottom: 24, maxWidth: 620, width: '100%', alignSelf: 'center' }} keyboardShouldPersistTaps="handled" automaticallyAdjustKeyboardInsets>
      <View style={mint.header}>
        <View style={mint.brandRow}><BusIcon size={32} /><Text accessibilityRole="header" style={mint.brand}>진주동행버스</Text><Text style={mint.badge}>DEMO</Text>
          <Pressable accessibilityRole="button" accessibilityLabel="내 이동과 시연 알림 열기" onPress={() => selectTab('ride')} style={{ marginLeft: 'auto', minWidth: 44, minHeight: 44, alignItems: 'center', justifyContent: 'center' }}><LineIcon name="bell" /></Pressable>
        </View>
        <Text style={styles.muted}>시연 데이터 · 실차 미검증</Text>
      </View>
      <ConnectedDemo tab={tab} onTabChange={selectTab} notificationOpen={notificationOpen} onNotificationHandled={acknowledge} />
      {tools && <Button secondary label="개발 설정 · 시험 화면" onPress={() => setDevelopment(true)} />}
    </ScrollView>
    <View style={[mint.tabs, { width: '100%', maxWidth: 620, alignSelf: 'center', paddingBottom: Platform.OS === 'android' ? 48 : 34 }]} accessibilityRole="tablist">
      {([{ key: 'map', label: '지도', icon: 'pin' }, { key: 'bus', label: '버스', icon: 'bus' }, { key: 'ride', label: '내 이동', icon: 'person' }] as const).map(item => <Pressable key={item.key} accessibilityRole="tab" accessibilityState={{ selected: tab === item.key }} onPress={() => selectTab(item.key)} style={[mint.tab, tab === item.key && { backgroundColor: '#DDF8EE' }]}>
        {item.icon === 'bus' ? <BusIcon color={tab === item.key ? tokens.color.primary : tokens.color.muted} /> : <LineIcon name={item.icon} color={tab === item.key ? tokens.color.primary : tokens.color.muted} />}
        <Text style={{ fontSize: 16, fontWeight: '700', color: tab === item.key ? tokens.color.primary : tokens.color.muted }}>{item.label}</Text>
      </Pressable>)}
    </View>
  </View>;
}
