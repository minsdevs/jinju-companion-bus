import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Keyboard, Platform, Pressable, ScrollView, StatusBar, Text, TextInput, View } from 'react-native';
import { SafeAreaProvider, useSafeAreaInsets } from 'react-native-safe-area-context';
import { useFonts } from 'expo-font';
import DevelopmentDemo from './DevelopmentDemo';
import { ConnectedDemo } from './src/ConnectedDemo';
import { subscribeRideOpens } from './src/rideNotifications';
import type { RideOpen } from './src/notificationData';
import { BrandMark, Button, Chip, font, Icon, IconButton, tap, tokens, type IconName } from './src/ui';

type Tab = 'map' | 'ride';
const TABS: { key: Tab; label: string; icon: IconName }[] = [{ key: 'map', label: '지도', icon: 'map' }, { key: 'ride', label: '내 이동', icon: 'route' }];
// 네이티브 빌드는 expo-font 플러그인으로 글꼴을 내장한다. 웹은 실행 중에 불러온다.
const FONTS = {
  'Pretendard-Regular': require('./assets/fonts/Pretendard-Regular.otf'),
  'Pretendard-SemiBold': require('./assets/fonts/Pretendard-SemiBold.otf'),
  'Pretendard-Bold': require('./assets/fonts/Pretendard-Bold.otf'),
  'Pretendard-ExtraBold': require('./assets/fonts/Pretendard-ExtraBold.otf'),
};

export default function App() {
  return <SafeAreaProvider><Shell /></SafeAreaProvider>;
}

function Shell() {
  const insets = useSafeAreaInsets();
  const [fontsLoaded] = useFonts(FONTS);
  const scroll = useRef<ScrollView>(null);
  const [tab, setTab] = useState<Tab>('map');
  const selectTab = (next: Tab) => { setTab(next); scroll.current?.scrollTo({ y: 0, animated: true }); };
  const [development, setDevelopment] = useState(false);
  // 서버 데이터 종류는 첫 응답에서 알 수 있다. 모르는 동안에는 칩을 숨긴다(DEMO로 단정하지 않음).
  const [sourceMode, setSourceMode] = useState<string>('');
  const [notificationOpen, setNotificationOpen] = useState<RideOpen | null>(null);
  const acknowledge = useCallback((id: string) => setNotificationOpen(current => current?.requestId === id ? null : current), []);
  useEffect(() => subscribeRideOpens(event => { setDevelopment(false); selectTab('ride'); setNotificationOpen(event); }), []);
  // Android edge-to-edge 창은 키보드가 열려도 크기가 줄지 않는다. 입력칸이 가려지지 않게 여백을 두고 입력칸까지 스크롤한다.
  const [keyboard, setKeyboard] = useState(0);
  const offset = useRef(0);
  useEffect(() => {
    if (Platform.OS !== 'android') return;
    const show = Keyboard.addListener('keyboardDidShow', event => {
      setKeyboard(event.endCoordinates.height);
      const input = TextInput.State.currentlyFocusedInput();
      setTimeout(() => input?.measureInWindow((_x, y, _w, h) => {
        const visibleBottom = event.endCoordinates.screenY - 24;
        if (y + h > visibleBottom) scroll.current?.scrollTo({ y: offset.current + (y + h - visibleBottom), animated: true });
      }), 80);
    });
    const hide = Keyboard.addListener('keyboardDidHide', () => setKeyboard(0));
    return () => { show.remove(); hide.remove(); };
  }, []);
  const tools = process.env.EXPO_PUBLIC_DEVELOPMENT_TOOLS === '1';
  if (Platform.OS === 'web' && !fontsLoaded) return null;
  if (development && tools) return <View style={{ flex: 1, paddingTop: insets.top }}><Button secondary label="사용자 화면으로" onPress={() => setDevelopment(false)} /><DevelopmentDemo /></View>;
  return <View style={{ flex: 1, backgroundColor: tokens.color.canvas }}>
    <StatusBar barStyle="dark-content" />
    <View style={{ paddingTop: insets.top + 6, paddingBottom: 10, paddingLeft: 16, paddingRight: 6, backgroundColor: '#FFFFFF', borderBottomWidth: 1, borderColor: tokens.color.line }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10, width: '100%', maxWidth: 620, alignSelf: 'center' }}>
        <BrandMark size={34} />
        <View style={{ flex: 1, flexDirection: 'row', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
          <Text accessibilityRole="header" maxFontSizeMultiplier={1.4} style={{ fontFamily: font.extrabold, fontSize: 20, lineHeight: 26, letterSpacing: -0.5, color: tokens.color.ink }}>진주동행버스</Text>
          {!!sourceMode && <Chip label={sourceMode === 'LIVE' ? 'LIVE' : 'DEMO'} tone={sourceMode === 'LIVE' ? 'sky' : 'neutral'} />}
        </View>
        <IconButton icon="bell" label="내 이동 열기" onPress={() => selectTab('ride')} />
      </View>
    </View>
    <ScrollView ref={scroll} onScroll={event => { offset.current = event.nativeEvent.contentOffset.y; }} scrollEventThrottle={64}
      contentContainerStyle={{ paddingBottom: 32 + keyboard, maxWidth: 620, width: '100%', alignSelf: 'center' }} keyboardShouldPersistTaps="handled" automaticallyAdjustKeyboardInsets>
      <ConnectedDemo tab={tab} onTabChange={selectTab} notificationOpen={notificationOpen} onNotificationHandled={acknowledge} onSourceMode={setSourceMode} />
      {tools && <View style={{ padding: 16 }}><Button secondary label="개발 설정 · 시험 화면" onPress={() => setDevelopment(true)} /></View>}
    </ScrollView>
    {keyboard === 0 && <View accessibilityRole="tablist" style={{ flexDirection: 'row', paddingHorizontal: 8, paddingTop: 4, paddingBottom: Math.max(insets.bottom, 8), backgroundColor: '#FFFFFF', borderTopWidth: 1, borderColor: tokens.color.line }}>
      {TABS.map(item => {
        const selected = tab === item.key;
        const color = selected ? tokens.color.primary : tokens.color.tertiary;
        return <Pressable key={item.key} accessibilityRole="tab" accessibilityLabel={`${item.label} 탭`} accessibilityState={{ selected }} onPress={() => { tap('select'); selectTab(item.key); }}
          style={{ flex: 1, minHeight: 56, alignItems: 'center', justifyContent: 'center', gap: 3, paddingVertical: 4 }}>
          <View style={{ width: 56, height: 30, borderRadius: 15, overflow: 'hidden', alignItems: 'center', justifyContent: 'center', backgroundColor: selected ? tokens.color.tint : 'rgba(232,245,239,0)' }}>
            <Icon name={item.icon} size={22} color={color} strokeWidth={selected ? 2.4 : 2} />
          </View>
          <Text maxFontSizeMultiplier={1.6} style={{ fontFamily: selected ? font.bold : font.semibold, fontSize: 13, lineHeight: 18, color }}>{item.label}</Text>
        </Pressable>;
      })}
    </View>}
  </View>;
}
