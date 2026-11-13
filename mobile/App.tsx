import React, { useCallback, useEffect, useState } from 'react';
import { ScrollView, Text, View } from 'react-native';
import DevelopmentDemo from './DevelopmentDemo';
import { ConnectedDemo } from './src/ConnectedDemo';
import { subscribeRideOpens } from './src/rideNotifications';
import type { RideOpen } from './src/notificationData';
import { Button, styles, tokens } from './src/ui';

export default function App() {
  const [development, setDevelopment] = useState(false);
  const [notificationOpen, setNotificationOpen] = useState<RideOpen | null>(null);
  const acknowledge = useCallback((id: string) => setNotificationOpen(current => current?.requestId === id ? null : current), []);
  useEffect(() => subscribeRideOpens(event => { setDevelopment(false); setNotificationOpen(event); }), []);
  const tools = process.env.EXPO_PUBLIC_DEVELOPMENT_TOOLS === '1';
  if (development && tools) return <><Button secondary label="사용자 화면으로" onPress={() => setDevelopment(false)} /><DevelopmentDemo /></>;
  return <ScrollView style={{ flex: 1, backgroundColor: tokens.color.paper }} contentContainerStyle={{ padding: 16, paddingTop: 52, paddingBottom: 48, gap: 16, maxWidth: 620, width: '100%', alignSelf: 'center' }} keyboardShouldPersistTaps="handled" automaticallyAdjustKeyboardInsets>
    <View style={{ gap: 8 }}><Text accessibilityRole="header" style={styles.title}>진주동행버스</Text><Text style={styles.muted}>시연 데이터 · 실차 미검증</Text></View>
    <ConnectedDemo notificationOpen={notificationOpen} onNotificationHandled={acknowledge} />
    {tools && <Button secondary label="개발 설정 · 시험 화면" onPress={() => setDevelopment(true)} />}
  </ScrollView>;
}
