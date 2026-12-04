import React, { useEffect, useRef } from 'react';
import { Animated, Platform, Pressable, StyleSheet, Text, View, type StyleProp, type TextProps, type TextStyle, type ViewStyle } from 'react-native';
import Svg, { Circle, Line, Path, Polygon, Rect } from 'react-native-svg';
import { summaryLabel } from './fixtures';
import type { components } from './api.generated';

// Haptics are optional polish: a build without the native module keeps working silently.
let haptics: typeof import('expo-haptics') | null = null;
try { haptics = Platform.OS === 'web' ? null : require('expo-haptics'); } catch { haptics = null; }
export function tap(kind: 'light' | 'select' | 'success' | 'warn' = 'light') {
  if (!haptics) return;
  try {
    const run = kind === 'select' ? haptics.selectionAsync() : kind === 'success' ? haptics.notificationAsync(haptics.NotificationFeedbackType.Success)
      : kind === 'warn' ? haptics.notificationAsync(haptics.NotificationFeedbackType.Warning) : haptics.impactAsync(haptics.ImpactFeedbackStyle.Light);
    void run.catch(() => {});
  } catch { /* native module missing in an older build */ }
}

/*
 * Pastel design tokens. Contrast measured with WCAG 2.x relative luminance (see MINT_UI.md):
 * white/primary 5.15, primaryText/white 6.5+, secondary/white 7.19, tertiary/canvas 5.05,
 * routeFg/routeBg 6.47, skyText/sky 6.14, peachText/peach 5.41, lilacText/lilac 8.31, border/canvas 3.11.
 */
export const tokens = {
  color: {
    canvas: '#F6F8F7', paper: '#F6F8F7', surface: '#FFFFFF', white: '#FFFFFF',
    ink: '#14211D', secondary: '#4A5B55', tertiary: '#5D6E68', muted: '#4A5B55',
    line: '#E6ECE9', border: '#7C928A', starOff: '#C9D3CF', star: '#F0A92E',
    primary: '#2F7A62', primaryPressed: '#276B55', primaryText: '#24614E', primaryDeep: '#1F5C48',
    tint: '#EAF5F0', mint: '#EAF5F0', mintSoft: '#EAF5F0', routeBg: '#D7EFE4', routeFg: '#1F5C48', accent: '#7BC8A4',
    sky: '#E7F0FB', skyText: '#3D5A80', peach: '#FFEBDD', peachText: '#9A4A12', lilac: '#EEF0F6', lilacText: '#3D4466',
    warn: '#7A5A00', warnBg: '#FFF6E0', error: '#B42318', errorBg: '#FEF1F0',
    success: '#1F5C48', successBg: '#E4F4EC', info: '#14211D', infoBg: '#F0F3F2', danger: '#B42318',
    disabledBg: '#ECF0EE', disabledText: '#5D6E68',
  },
  space: { xs: 4, small: 8, medium: 16, large: 24, xl: 32 },
  type: { body: 16, small: 14, title: 22 },
  radius: { control: 16, card: 22, sheet: 28, pill: 999 },
};
export const font = { regular: 'Pretendard-Regular', semibold: 'Pretendard-SemiBold', bold: 'Pretendard-Bold', extrabold: 'Pretendard-ExtraBold' };
const shadow = Platform.select<ViewStyle>({
  web: { boxShadow: '0px 6px 20px rgba(11,46,34,0.08)' } as ViewStyle,
  default: { elevation: 3, shadowColor: '#0B2E22', shadowOpacity: 0.08, shadowRadius: 14, shadowOffset: { width: 0, height: 6 } },
});
export const elevation = { card: shadow, floating: Platform.select<ViewStyle>({ web: { boxShadow: '0px 8px 28px rgba(11,46,34,0.16)' } as ViewStyle, default: { elevation: 8, shadowColor: '#0B2E22', shadowOpacity: 0.16, shadowRadius: 20, shadowOffset: { width: 0, height: 8 } } }) };

export const type = StyleSheet.create({
  display: { fontFamily: font.extrabold, fontSize: 28, lineHeight: 36, letterSpacing: -0.6, color: tokens.color.ink },
  title: { fontFamily: font.bold, fontSize: 22, lineHeight: 30, letterSpacing: -0.4, color: tokens.color.ink },
  headline: { fontFamily: font.bold, fontSize: 18, lineHeight: 26, letterSpacing: -0.3, color: tokens.color.ink },
  body: { fontFamily: font.regular, fontSize: 16, lineHeight: 24, letterSpacing: -0.2, color: tokens.color.ink },
  bodyStrong: { fontFamily: font.semibold, fontSize: 16, lineHeight: 24, letterSpacing: -0.2, color: tokens.color.ink },
  label: { fontFamily: font.semibold, fontSize: 15, lineHeight: 22, letterSpacing: -0.2, color: tokens.color.ink },
  caption: { fontFamily: font.regular, fontSize: 14, lineHeight: 20, letterSpacing: -0.1, color: tokens.color.tertiary },
  number: { fontFamily: font.extrabold, fontSize: 26, lineHeight: 32, letterSpacing: -0.6, color: tokens.color.ink, fontVariant: ['tabular-nums'] },
});
type Variant = keyof typeof type;
export function T({ v = 'body', color, style, ...rest }: TextProps & { v?: Variant; color?: string; style?: StyleProp<TextStyle> }) {
  return <Text {...rest} style={[type[v], color ? { color } : null, style]} />;
}

export type IconName = 'search' | 'pin' | 'bus' | 'route' | 'bell' | 'chevron' | 'back' | 'check' | 'x' | 'info' | 'alert' | 'star' | 'clock' | 'refresh' | 'flag' | 'locate' | 'map' | 'person';
/** 앱 전용 선형 아이콘. 장식용이므로 스크린리더에서 숨긴다. */
export function Icon({ name, size = 24, color = tokens.color.ink, filled = false, strokeWidth = 2 }: { name: IconName; size?: number; color?: string; filled?: boolean; strokeWidth?: number }) {
  const p = { stroke: color, strokeWidth, strokeLinecap: 'round' as const, strokeLinejoin: 'round' as const, fill: 'none' };
  return <View accessibilityElementsHidden importantForAccessibility="no-hide-descendants" pointerEvents="none">
    <Svg width={size} height={size} viewBox="0 0 24 24">
      {name === 'search' && <><Circle cx={11} cy={11} r={6.5} {...p} /><Line x1={16} y1={16} x2={20.5} y2={20.5} {...p} /></>}
      {name === 'pin' && <><Path d="M12 21.2s-6.8-5.9-6.8-11.4a6.8 6.8 0 0 1 13.6 0c0 5.5-6.8 11.4-6.8 11.4z" {...p} fill={filled ? color : 'none'} /><Circle cx={12} cy={9.8} r={2.4} {...p} fill={filled ? '#FFFFFF' : 'none'} stroke={filled ? '#FFFFFF' : color} /></>}
      {name === 'bus' && <><Rect x={4.5} y={3} width={15} height={15} rx={3.5} {...p} fill={filled ? color : 'none'} /><Line x1={4.5} y1={10.5} x2={19.5} y2={10.5} {...p} stroke={filled ? '#FFFFFF' : color} /><Circle cx={8.5} cy={14.5} r={1} fill={filled ? '#FFFFFF' : color} /><Circle cx={15.5} cy={14.5} r={1} fill={filled ? '#FFFFFF' : color} /><Line x1={7.5} y1={18} x2={7.5} y2={20.5} {...p} /><Line x1={16.5} y1={18} x2={16.5} y2={20.5} {...p} /></>}
      {name === 'route' && <><Circle cx={6} cy={18} r={2.2} {...p} fill={filled ? color : 'none'} /><Circle cx={18} cy={6} r={2.2} {...p} fill={filled ? color : 'none'} /><Path d="M8.2 18H15a3 3 0 0 0 0-6H9a3 3 0 0 1 0-6h6.8" {...p} /></>}
      {name === 'person' && <><Circle cx={12} cy={8} r={3.5} {...p} /><Path d="M5 20c.8-3.6 3.6-5.5 7-5.5s6.2 1.9 7 5.5" {...p} /></>}
      {name === 'bell' && <><Path d="M6.5 16.5V11a5.5 5.5 0 0 1 11 0v5.5l1.8 1.8H4.7z" {...p} /><Path d="M10 20.5a2.2 2.2 0 0 0 4 0" {...p} /></>}
      {name === 'chevron' && <Path d="M9.5 6l6 6-6 6" {...p} />}
      {name === 'back' && <Path d="M14.5 6l-6 6 6 6" {...p} />}
      {name === 'check' && <Path d="M5.5 12.5l4.2 4.2L18.5 8" {...p} />}
      {name === 'x' && <><Line x1={7} y1={7} x2={17} y2={17} {...p} /><Line x1={17} y1={7} x2={7} y2={17} {...p} /></>}
      {name === 'info' && <><Circle cx={12} cy={12} r={9} {...p} /><Line x1={12} y1={11} x2={12} y2={16.5} {...p} /><Circle cx={12} cy={7.7} r={1.1} fill={color} /></>}
      {name === 'alert' && <><Circle cx={12} cy={12} r={9} {...p} /><Line x1={12} y1={7} x2={12} y2={13} {...p} /><Circle cx={12} cy={16.4} r={1.1} fill={color} /></>}
      {name === 'star' && <Polygon points="12,3.2 14.7,8.9 20.9,9.6 16.3,13.9 17.5,20.1 12,17 6.5,20.1 7.7,13.9 3.1,9.6 9.3,8.9" {...p} fill={filled ? color : 'none'} />}
      {name === 'clock' && <><Circle cx={12} cy={12} r={9} {...p} /><Path d="M12 7.5V12l3 2" {...p} /></>}
      {name === 'refresh' && <><Path d="M19.5 12a7.5 7.5 0 1 1-2.2-5.3" {...p} /><Path d="M19.5 4.5v4.2h-4.2" {...p} /></>}
      {name === 'flag' && <><Line x1={7.2} y1={3.5} x2={7.2} y2={21} {...p} /><Path d="M8.4 4h11.4L8.4 13.6z" {...p} fill={filled ? color : 'none'} /></>}
      {name === 'locate' && <><Circle cx={12} cy={12} r={7} {...p} /><Circle cx={12} cy={12} r={2.5} {...p} fill={color} /><Line x1={12} y1={2} x2={12} y2={5} {...p} /><Line x1={12} y1={19} x2={12} y2={22} {...p} /><Line x1={2} y1={12} x2={5} y2={12} {...p} /><Line x1={19} y1={12} x2={22} y2={12} {...p} /></>}
      {name === 'map' && <><Path d="M9 4.5 3.5 6.5v13l5.5-2 6 2 5.5-2v-13l-5.5 2-6-2z" {...p} /><Line x1={9} y1={4.5} x2={9} y2={17.5} {...p} /><Line x1={15} y1={6.5} x2={15} y2={19.5} {...p} /></>}
    </Svg>
  </View>;
}

/** 브랜드 마크: 둥근 사각형 위 버스. */
export function BrandMark({ size = 32 }: { size?: number }) {
  return <View accessibilityElementsHidden importantForAccessibility="no-hide-descendants" style={{ width: size, height: size, borderRadius: size * .32, backgroundColor: tokens.color.routeBg, alignItems: 'center', justifyContent: 'center' }}>
    <Icon name="bus" size={size * .62} color={tokens.color.routeFg} strokeWidth={2.2} />
  </View>;
}
// 이전 화면 코드 호환용(개발 시험 화면 등).
export function BusIcon({ size = 24, color = tokens.color.primary }: { size?: number; color?: string }) { return <Icon name="bus" size={size} color={color} />; }
export function LineIcon({ name, color = tokens.color.primary }: { name: 'pin' | 'person' | 'bell' | 'search'; color?: string }) { return <Icon name={name} color={color} />; }

type ButtonVariant = 'primary' | 'secondary' | 'text' | 'danger' | 'tonal';
/** primary: 지금 할 행동 · secondary/tonal: 보조 행동 · text: 덜 중요한 이동 · danger: 취소·종료 */
export function Button({ label, onPress, secondary = false, variant, disabled = false, selected = false, accessibilityLabel, accessibilityHint, icon, size = 'lg', haptic }: {
  label: string; onPress: () => void; secondary?: boolean; variant?: ButtonVariant; disabled?: boolean; selected?: boolean; accessibilityLabel?: string; accessibilityHint?: string; icon?: IconName; size?: 'lg' | 'md'; haptic?: 'light' | 'select' | 'success' | 'warn';
}) {
  const kind: ButtonVariant = variant ?? (secondary ? 'secondary' : 'primary');
  const fg = disabled ? tokens.color.disabledText : kind === 'primary' ? '#FFFFFF' : kind === 'danger' ? tokens.color.danger : tokens.color.primaryText;
  return <Pressable accessibilityRole="button" accessibilityLabel={accessibilityLabel ?? (selected ? `${label}, 선택됨` : label)} accessibilityHint={accessibilityHint} accessibilityState={{ disabled, selected }} disabled={disabled}
    onPress={() => { tap(haptic ?? (kind === 'primary' ? 'light' : 'select')); onPress(); }}
    style={({ pressed }) => [styles.button, size === 'md' && { minHeight: 48, paddingVertical: 10 }, buttonStyle[kind], selected && styles.selected, pressed && !disabled && pressedStyle[kind], pressed && !disabled && { transform: [{ scale: 0.985 }] }, disabled && kind !== 'text' && styles.disabled]}>
    <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8, flexWrap: 'wrap', maxWidth: '100%' }}>
      {!!icon && <Icon name={icon} size={20} color={fg} />}
      <Text maxFontSizeMultiplier={2.2} style={[styles.buttonText, { color: fg }, kind === 'text' && { fontFamily: font.semibold }]}>{selected ? `✓ ${label}` : label}</Text>
    </View>
  </Pressable>;
}
const buttonStyle = StyleSheet.create({
  primary: { backgroundColor: '#2F7A62' },
  secondary: { backgroundColor: '#FFFFFF', borderWidth: 1.5, borderColor: '#2F7A62' },
  tonal: { backgroundColor: '#EAF5F0' },
  text: { backgroundColor: 'transparent', minHeight: 48 },
  danger: { backgroundColor: '#FFFFFF', borderWidth: 1.5, borderColor: '#B42318' },
});
const pressedStyle = StyleSheet.create({
  primary: { backgroundColor: '#276B55' }, secondary: { backgroundColor: '#EAF5F0' }, tonal: { backgroundColor: '#D7EFE4' }, text: { backgroundColor: '#EEF3F1' }, danger: { backgroundColor: '#FEF1F0' },
});

export function IconButton({ icon, label, onPress, color = tokens.color.ink }: { icon: IconName; label: string; onPress: () => void; color?: string }) {
  return <Pressable accessibilityRole="button" accessibilityLabel={label} onPress={() => { tap('select'); onPress(); }} hitSlop={4}
    style={({ pressed }) => [{ width: 48, height: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center' }, pressed && { backgroundColor: 'rgba(47,122,98,0.10)' }]}>
    <Icon name={icon} color={color} />
  </Pressable>;
}

export function Card({ children, style, flat = false }: { children: React.ReactNode; style?: StyleProp<ViewStyle>; flat?: boolean }) {
  return <View style={[styles.card, !flat && elevation.card, flat && { borderWidth: 1, borderColor: tokens.color.line }, style]}>{children}</View>;
}

type Tone = 'info' | 'warn' | 'error' | 'success';
const toneStyle: Record<Tone, { bg: string; fg: string; icon: IconName; label: string }> = {
  info: { bg: tokens.color.infoBg, fg: tokens.color.ink, icon: 'info', label: '안내' },
  warn: { bg: tokens.color.warnBg, fg: tokens.color.warn, icon: 'alert', label: '확인 필요' },
  error: { bg: tokens.color.errorBg, fg: tokens.color.error, icon: 'x', label: '실패' },
  success: { bg: tokens.color.successBg, fg: tokens.color.success, icon: 'check', label: '완료' },
};
/** 상태 안내. 색 외에 아이콘과 제목으로 지연·확인 불가·실패·완료를 구분한다. */
export function Notice({ children, tone = 'info', title, action }: { children?: React.ReactNode; tone?: Tone; title?: string; action?: React.ReactNode }) {
  const t = toneStyle[tone];
  return <View accessible={!action} accessibilityLiveRegion={tone === 'error' || tone === 'success' ? 'assertive' : 'polite'} accessibilityLabel={`${t.label}. ${title ?? ''} ${typeof children === 'string' ? children : ''}`.trim()}
    style={[styles.notice, { backgroundColor: t.bg }]}>
    <View style={{ flexDirection: 'row', gap: 10, alignItems: 'flex-start' }}>
      <View style={{ marginTop: 1 }}><Icon name={t.icon} size={20} color={t.fg} strokeWidth={2.2} /></View>
      <View style={{ flex: 1, gap: 2 }}>
        {!!title && <T v="label" color={t.fg}>{title}</T>}
        {children !== undefined && children !== null && children !== '' && <T v="body" color={tone === 'info' ? tokens.color.secondary : t.fg} style={{ fontSize: 15, lineHeight: 22 }}>{children}</T>}
      </View>
    </View>
    {action}
  </View>;
}

export type ChipTone = 'tint' | 'solid' | 'neutral' | 'warn' | 'sky' | 'peach' | 'lilac';
export function Chip({ label, tone = 'tint', icon }: { label: string; tone?: ChipTone; icon?: IconName }) {
  const k = tokens.color;
  const c = { tint: { bg: k.routeBg, fg: k.routeFg }, solid: { bg: k.primary, fg: '#FFFFFF' }, neutral: { bg: '#EEF2F0', fg: k.secondary }, warn: { bg: k.warnBg, fg: k.warn }, sky: { bg: k.sky, fg: k.skyText }, peach: { bg: k.peach, fg: k.peachText }, lilac: { bg: k.lilac, fg: k.lilacText } }[tone];
  return <View style={{ flexDirection: 'row', alignItems: 'center', gap: 4, alignSelf: 'flex-start', backgroundColor: c.bg, borderRadius: 8, paddingHorizontal: 8, paddingVertical: 3 }}>
    {!!icon && <Icon name={icon} size={14} color={c.fg} strokeWidth={2.4} />}
    <Text maxFontSizeMultiplier={2} style={{ fontFamily: font.bold, fontSize: 13, lineHeight: 18, color: c.fg }}>{label}</Text>
  </View>;
}

/** 노선 번호 배지. 실제 노선 색이 확인되지 않아 파스텔 브랜드 색 하나만 쓴다. */
export function RouteBadge({ routeNo, size = 'md' }: { routeNo: string; size?: 'md' | 'lg' }) {
  return <View style={{ alignSelf: 'flex-start', backgroundColor: tokens.color.routeBg, borderRadius: 10, paddingHorizontal: size === 'lg' ? 12 : 10, paddingVertical: size === 'lg' ? 5 : 3, flexDirection: 'row', alignItems: 'center', gap: 5 }}>
    <Icon name="bus" size={size === 'lg' ? 18 : 16} color={tokens.color.routeFg} strokeWidth={2.2} />
    <Text maxFontSizeMultiplier={2} style={{ fontFamily: font.extrabold, fontSize: size === 'lg' ? 20 : 17, lineHeight: size === 'lg' ? 26 : 22, color: tokens.color.routeFg, letterSpacing: -0.3 }}>{routeNo}</Text>
  </View>;
}

/** 공개 평점은 실제 공개 조건을 만족할 때만 별로 표시하고, 그 외에는 짧은 상태 문구만 쓴다. */
export function RatingSummary({ summary }: { summary: components['schemas']['RatingSummary'] | null }) {
  const published = summary?.displayState === 'PUBLISHED' && summary.publicCount >= 5 && summary.score !== null;
  return <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
    <Icon name="star" size={16} color={published ? tokens.color.star : tokens.color.tertiary} filled={published} />
    <T v="caption" color={published ? tokens.color.ink : tokens.color.tertiary} style={published ? { fontFamily: font.semibold } : null}>{summaryLabel(summary)}</T>
  </View>;
}

export function SectionTitle({ children, caption, right }: { children: React.ReactNode; caption?: string; right?: React.ReactNode }) {
  return <View style={{ flexDirection: 'row', alignItems: 'flex-end', gap: 12 }}>
    <View style={{ flex: 1, gap: 2 }}>
      <T v="headline" accessibilityRole="header">{children}</T>
      {!!caption && <T v="caption">{caption}</T>}
    </View>
    {right}
  </View>;
}

/** 목록에서 한 항목을 고르는 행. 선택 상태는 색·테두리·‘선택됨’ 문구를 함께 쓴다. */
export function ListRow({ title, detail, onPress, selected = false, disabled = false, accessibilityLabel, kind = 'select', icon }: {
  title: string; detail?: string; onPress: () => void; selected?: boolean; disabled?: boolean; accessibilityLabel?: string; kind?: 'select' | 'nav'; icon?: IconName;
}) {
  return <Pressable accessibilityRole="button" accessibilityLabel={accessibilityLabel ?? [title, detail, selected ? '선택됨' : ''].filter(Boolean).join(', ')} accessibilityState={{ selected, disabled }} disabled={disabled}
    onPress={() => { tap('select'); onPress(); }}
    style={({ pressed }) => [styles.listRow, selected && styles.listRowSelected, pressed && !selected && { backgroundColor: '#F2F7F5' }, disabled && { opacity: 0.55 }]}>
    {kind === 'nav'
      ? <View style={{ width: 40, height: 40, borderRadius: 12, backgroundColor: tokens.color.tint, alignItems: 'center', justifyContent: 'center' }}><Icon name={icon ?? 'pin'} size={22} color={tokens.color.routeFg} /></View>
      : <View style={[styles.radio, selected && { borderColor: tokens.color.primary, backgroundColor: tokens.color.primary }]}>{selected && <Icon name="check" size={16} color="#FFFFFF" strokeWidth={3} />}</View>}
    <View style={{ flex: 1, gap: 2 }}>
      <T v="bodyStrong">{title}</T>
      {!!detail && <T v="caption">{detail}</T>}
    </View>
    {selected ? <T v="label" color={tokens.color.primaryText} style={{ fontSize: 14 }}>선택됨</T> : kind === 'nav' ? <Icon name="chevron" size={20} color={tokens.color.tertiary} /> : null}
  </Pressable>;
}

/** 불러오는 동안 자리 표시. 움직임을 줄이도록 느린 투명도 변화만 쓴다. */
export function Skeleton({ height = 72, radius = 16 }: { height?: number; radius?: number }) {
  const value = useRef(new Animated.Value(0.55)).current;
  useEffect(() => {
    const loop = Animated.loop(Animated.sequence([Animated.timing(value, { toValue: 1, duration: 700, useNativeDriver: Platform.OS !== 'web' }), Animated.timing(value, { toValue: 0.55, duration: 700, useNativeDriver: Platform.OS !== 'web' })]));
    loop.start(); return () => loop.stop();
  }, [value]);
  return <Animated.View accessibilityElementsHidden importantForAccessibility="no-hide-descendants" style={{ height, borderRadius: radius, backgroundColor: '#E6ECE9', opacity: value }} />;
}

export function EmptyState({ icon, title, body, children }: { icon: IconName; title: string; body?: string; children?: React.ReactNode }) {
  return <View style={{ alignItems: 'center', gap: 10, paddingVertical: 24, paddingHorizontal: 8 }}>
    <View style={{ width: 72, height: 72, borderRadius: 24, backgroundColor: tokens.color.routeBg, alignItems: 'center', justifyContent: 'center' }}><Icon name={icon} size={34} color={tokens.color.routeFg} /></View>
    <T v="headline" accessibilityRole="header" style={{ textAlign: 'center' }}>{title}</T>
    {!!body && <T v="body" color={tokens.color.secondary} style={{ textAlign: 'center' }}>{body}</T>}
    {!!children && <View style={{ alignSelf: 'stretch', gap: 8, marginTop: 6 }}>{children}</View>}
  </View>;
}

export const styles = StyleSheet.create({
  body: type.body as TextStyle,
  muted: { ...type.caption, color: tokens.color.secondary },
  meta: type.caption as TextStyle,
  title: type.title as TextStyle,
  section: type.headline as TextStyle,
  card: { padding: 18, borderRadius: tokens.radius.card, backgroundColor: tokens.color.surface, gap: 12 },
  button: { minHeight: 56, maxWidth: '100%', paddingHorizontal: 20, paddingVertical: 14, borderRadius: tokens.radius.control, alignItems: 'center', justifyContent: 'center' },
  buttonText: { fontFamily: font.bold, fontSize: 17, lineHeight: 24, letterSpacing: -0.3, textAlign: 'center', flexShrink: 1 },
  disabled: { backgroundColor: tokens.color.disabledBg, borderColor: tokens.color.disabledBg },
  secondary: { backgroundColor: tokens.color.white, borderWidth: 1.5, borderColor: tokens.color.primary },
  selected: { borderWidth: 2, borderColor: tokens.color.primary, backgroundColor: tokens.color.tint },
  notice: { gap: 10, borderRadius: 16, paddingVertical: 14, paddingHorizontal: 16 },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  input: { borderWidth: 1.5, borderColor: tokens.color.border, borderRadius: 14, paddingHorizontal: 16, paddingVertical: 14, fontSize: 16, fontFamily: font.regular, color: tokens.color.ink, backgroundColor: tokens.color.white },
  listRow: { minHeight: 64, flexDirection: 'row', alignItems: 'center', gap: 14, paddingVertical: 12, paddingHorizontal: 14, borderRadius: 16, borderWidth: 1.5, borderColor: tokens.color.line, backgroundColor: tokens.color.white },
  listRowSelected: { borderWidth: 2, borderColor: tokens.color.primary, backgroundColor: tokens.color.tint },
  radio: { width: 26, height: 26, borderRadius: 13, borderWidth: 2, borderColor: tokens.color.border, alignItems: 'center', justifyContent: 'center' },
  divider: { height: 1, backgroundColor: tokens.color.line },
});

// 이전 이름 호환. 새 화면은 위 토큰·컴포넌트를 쓴다.
export const mint = StyleSheet.create({
  sheet: { borderTopLeftRadius: tokens.radius.sheet, borderTopRightRadius: tokens.radius.sheet, backgroundColor: tokens.color.canvas, paddingHorizontal: 16, paddingTop: 20, paddingBottom: 24, gap: 16, marginTop: -24 },
  tabs: { flexDirection: 'row', paddingHorizontal: 8, paddingTop: 6, backgroundColor: '#FFFFFF', borderTopWidth: StyleSheet.hairlineWidth, borderColor: '#C9D4CF' },
  tab: { flex: 1, minHeight: 56, alignItems: 'center', justifyContent: 'center', paddingVertical: 4, gap: 2 },
});
