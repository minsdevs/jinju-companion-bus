import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { summaryLabel } from './fixtures';
import type { components } from './api.generated';

export const tokens = {
  color: { paper: '#F2FBF7', ink: '#102522', muted: '#586B65', line: '#DFEBE6', primary: '#008A60', white: '#FFFFFF', warn: '#795513' },
  space: { small: 8, medium: 16, large: 24 },
  type: { body: 17, small: 14, title: 26 },
};
export function Button({ label, onPress, secondary = false, disabled = false, selected = false }: {
  label: string; onPress: () => void; secondary?: boolean; disabled?: boolean; selected?: boolean;
}) {
  return <Pressable accessibilityRole="button" accessibilityState={{ disabled, selected }} disabled={disabled} onPress={onPress}
    style={[styles.button, secondary && styles.secondary, selected && styles.selected, disabled && { opacity: 0.45 }]}>
    <Text style={[styles.buttonText, secondary && { color: tokens.color.ink }]}>{label}</Text>
  </Pressable>;
}
export function Card({ children }: { children: React.ReactNode }) { return <View style={styles.card}>{children}</View>; }
export function Notice({ children }: { children: React.ReactNode }) {
  return <View accessibilityLiveRegion="polite" style={styles.notice}><Text style={styles.body}>{children}</Text></View>;
}
export function RatingSummary({ summary }: { summary: components['schemas']['RatingSummary'] | null }) {
  const published = summary?.displayState === 'PUBLISHED' && summary.publicCount >= 5 && summary.score !== null;
  return <View><Text accessibilityLabel={published ? '공개 점수 표시 가능' : '점수 비공개'} style={{ color: published ? tokens.color.primary : tokens.color.muted, fontSize: 22 }}>☆☆☆☆☆</Text>
    <Text style={styles.body}>{summaryLabel(summary)}</Text></View>;
}
export const styles = StyleSheet.create({
  body: { fontSize: tokens.type.body, lineHeight: 26, color: tokens.color.ink, flexShrink: 1 },
  muted: { fontSize: tokens.type.small, lineHeight: 22, color: tokens.color.muted },
  title: { fontSize: tokens.type.title, fontWeight: '700', color: tokens.color.ink, marginBottom: 8 },
  card: { padding: 18, borderRadius: 26, borderWidth: 1, borderColor: tokens.color.line, backgroundColor: tokens.color.white, gap: 12 },
  button: { minHeight: 54, maxWidth: '100%', paddingHorizontal: 16, paddingVertical: 12, borderRadius: 18, backgroundColor: tokens.color.primary, alignItems: 'center', justifyContent: 'center' },
  buttonText: { fontSize: 16, lineHeight: 24, maxWidth: '100%', color: tokens.color.white, fontWeight: '600', textAlign: 'center', flexShrink: 1 },
  secondary: { backgroundColor: '#E2F7EE' },
  selected: { borderWidth: 2, borderColor: tokens.color.primary },
  notice: { backgroundColor: '#EDF8F2', borderRadius: 12, padding: 14 },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  input: { borderWidth: 1, borderColor: tokens.color.line, borderRadius: 12, padding: 14, fontSize: 17, color: tokens.color.ink, backgroundColor: tokens.color.white },
});

// Small native shapes keep the same icons on iOS, Android and web without a font dependency.
export function BusIcon({ size = 24, color = tokens.color.primary }: { size?: number; color?: string }) {
  return <View accessibilityElementsHidden importantForAccessibility="no-hide-descendants" style={{ width: size, height: size, alignItems: 'center', justifyContent: 'center' }}>
    <View style={{ width: size * .75, height: size * .78, borderWidth: 2.5, borderColor: color, borderRadius: 5, padding: 3, justifyContent: 'space-between' }}>
      <View style={{ height: size * .28, borderRadius: 2, backgroundColor: color }} />
      <View style={{ flexDirection: 'row', justifyContent: 'space-between' }}>{[0,1].map(i => <View key={i} style={{ width: 3, height: 3, borderRadius: 2, backgroundColor: color }} />)}</View>
    </View>
  </View>;
}
export function LineIcon({ name, color = tokens.color.primary }: { name: 'pin' | 'person' | 'bell' | 'search'; color?: string }) {
  return <View accessibilityElementsHidden importantForAccessibility="no-hide-descendants" style={{ width: 28, height: 28, alignItems: 'center', justifyContent: 'center' }}>
    {name === 'pin' ? <><View style={{ width: 19, height: 19, borderRadius: 12, borderBottomRightRadius: 2, transform: [{ rotate: '45deg' }], backgroundColor: color }} /><View style={{ position: 'absolute', top: 8, width: 7, height: 7, borderRadius: 5, backgroundColor: '#FFFFFF' }} /></> : name === 'person' ? <><View style={{ width: 10, height: 10, borderRadius: 8, borderWidth: 2, borderColor: color }} /><View style={{ width: 23, height: 12, borderWidth: 2, borderBottomWidth: 0, borderColor: color, borderTopLeftRadius: 16, borderTopRightRadius: 16, marginTop: 3 }} /></> : name === 'bell' ? <><View style={{ width: 19, height: 20, borderWidth: 2, borderColor: color, borderTopLeftRadius: 12, borderTopRightRadius: 12, borderBottomLeftRadius: 3, borderBottomRightRadius: 3 }} /><View style={{ width: 5, height: 3, backgroundColor: color, borderBottomLeftRadius: 3, borderBottomRightRadius: 3, marginTop: 2 }} /></> : <><View style={{ width: 18, height: 18, borderRadius: 15, borderWidth: 2, borderColor: color }} /><View style={{ width: 10, height: 2, backgroundColor: color, transform: [{ rotate: '45deg' }], position: 'absolute', right: 0, bottom: 3 }} /></>}
  </View>;
}
export const mint = StyleSheet.create({
  header: { paddingHorizontal: 22, paddingTop: 40, paddingBottom: 12, backgroundColor: '#DDF8EE', gap: 8 },
  brandRow: { flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: 10 },
  brand: { fontSize: 25, fontWeight: '800', color: '#102522', flexShrink: 1 },
  badge: { backgroundColor: '#B9EFDB', color: '#006D45', paddingHorizontal: 12, paddingVertical: 5, borderRadius: 18, fontSize: 13, fontWeight: '800' },
  search: { marginHorizontal: 18, marginVertical: 10, borderRadius: 28, backgroundColor: '#FFFFFF', borderWidth: 1, borderColor: '#D5EDE2', paddingLeft: 18, paddingRight: 8, paddingVertical: 8, flexDirection: 'row', alignItems: 'center', gap: 10, boxShadow: '0px 4px 16px rgba(0,80,50,0.09)' },
  searchInput: { flex: 1, minWidth: 0, fontSize: 17, color: '#102522', paddingVertical: 8 },
  sheet: { borderTopLeftRadius: 30, borderTopRightRadius: 30, backgroundColor: '#FFFFFF', padding: 20, gap: 16, marginTop: -24, borderWidth: 1, borderColor: '#DFEBE6' },
  handle: { alignSelf: 'center', width: 44, height: 4, borderRadius: 4, backgroundColor: '#C2CCC8', marginBottom: 4 },
  station: { flexDirection: 'row', alignItems: 'center', gap: 14, flexWrap: 'wrap', paddingBottom: 16, borderBottomWidth: 1, borderColor: '#DFEBE6' },
  stationIcon: { backgroundColor: '#D6F7E9', padding: 14, borderRadius: 25 },
  stationName: { fontSize: 24, fontWeight: '800', color: '#102522', flexShrink: 1 },
  busRow: { flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: 12 },
  busNumber: { fontSize: 32, fontWeight: '800', color: '#102522' },
  eta: { paddingHorizontal: 16, paddingVertical: 8, borderRadius: 24, backgroundColor: '#DDF8EE', color: '#006D45', fontSize: 20, fontWeight: '800' },
  tabs: { flexDirection: 'row', padding: 8, gap: 6, backgroundColor: '#FFFFFF', borderTopWidth: 1, borderColor: '#DFEBE6' },
  tab: { flex: 1, minHeight: 66, borderRadius: 22, alignItems: 'center', justifyContent: 'center', padding: 10, gap: 4 },
});
