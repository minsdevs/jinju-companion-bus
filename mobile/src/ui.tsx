import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { summaryLabel } from './fixtures';
import type { components } from './api.generated';

export const tokens = {
  color: { paper: '#F5F7F8', ink: '#182B31', muted: '#576B72', line: '#D5E0E3', primary: '#086D61', white: '#FFFFFF', warn: '#795513' },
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
  card: { padding: 18, borderRadius: 20, borderWidth: 1, borderColor: tokens.color.line, backgroundColor: tokens.color.white, gap: 12 },
  button: { minHeight: 48, maxWidth: '100%', paddingHorizontal: 16, paddingVertical: 12, borderRadius: 14, backgroundColor: tokens.color.primary, alignItems: 'center', justifyContent: 'center' },
  buttonText: { fontSize: 16, lineHeight: 24, maxWidth: '100%', color: tokens.color.white, fontWeight: '600', textAlign: 'center', flexShrink: 1 },
  secondary: { backgroundColor: '#EAF0F2' },
  selected: { borderWidth: 2, borderColor: tokens.color.primary },
  notice: { backgroundColor: '#FFF4D8', borderRadius: 12, padding: 14 },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  input: { borderWidth: 1, borderColor: tokens.color.line, borderRadius: 12, padding: 14, fontSize: 17, color: tokens.color.ink, backgroundColor: tokens.color.white },
});
