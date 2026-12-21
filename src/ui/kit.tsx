import React, { createContext, useContext } from 'react';
import {
  Image,
  Modal,
  Pressable,
  StyleSheet,
  Text,
  TextProps,
  View,
  ViewStyle,
  StyleProp,
} from 'react-native';
import type { Lang, TFn } from '../i18n';
import { makeT } from '../i18n';
import { LIGHT, Palette } from '../theme';
import type { FileTone } from '../format';

// ---------------------------------------------------------------- konteks tema + bahasa

export type AppCtx = { p: Palette; t: TFn; lang: Lang };

export const Ctx = createContext<AppCtx>({ p: LIGHT, t: makeT('id'), lang: 'id' });
export const useApp = () => useContext(Ctx);

// ---------------------------------------------------------------- teks (Roboto bawaan aplikasi)

export type Weight = 'regular' | 'medium' | 'bold';
const FONT: Record<Weight, string> = {
  regular: 'Roboto-Regular',
  medium: 'Roboto-Medium',
  bold: 'Roboto-Bold',
};

export function AppText({ weight = 'regular', style, ...rest }: TextProps & { weight?: Weight }) {
  return <Text maxFontSizeMultiplier={1.15} {...rest} style={[{ fontFamily: FONT[weight] }, style]} />;
}

// ---------------------------------------------------------------- ikon PNG yang bisa diwarnai

const ICONS = {
  alert: require('../assets/icons/alert.png'),
  android: require('../assets/icons/android.png'),
  archive: require('../assets/icons/archive.png'),
  arrow_down: require('../assets/icons/arrow_down.png'),
  arrow_up: require('../assets/icons/arrow_up.png'),
  bolt: require('../assets/icons/bolt.png'),
  bulb: require('../assets/icons/bulb.png'),
  check: require('../assets/icons/check.png'),
  chevron_down: require('../assets/icons/chevron_down.png'),
  chevron_left: require('../assets/icons/chevron_left.png'),
  chevron_right: require('../assets/icons/chevron_right.png'),
  close: require('../assets/icons/close.png'),
  database: require('../assets/icons/database.png'),
  devices: require('../assets/icons/devices.png'),
  devices_fill: require('../assets/icons/devices_fill.png'),
  file: require('../assets/icons/file.png'),
  file_chart: require('../assets/icons/file_chart.png'),
  file_sheet: require('../assets/icons/file_sheet.png'),
  file_text: require('../assets/icons/file_text.png'),
  file_zip: require('../assets/icons/file_zip.png'),
  folder: require('../assets/icons/folder.png'),
  folder_fill: require('../assets/icons/folder_fill.png'),
  folder_down: require('../assets/icons/folder_down.png'),
  globe: require('../assets/icons/globe.png'),
  hand: require('../assets/icons/hand.png'),
  history: require('../assets/icons/history.png'),
  home: require('../assets/icons/home.png'),
  home_fill: require('../assets/icons/home_fill.png'),
  image: require('../assets/icons/image.png'),
  info: require('../assets/icons/info.png'),
  link: require('../assets/icons/link.png'),
  message: require('../assets/icons/message.png'),
  more: require('../assets/icons/more.png'),
  music: require('../assets/icons/music.png'),
  play: require('../assets/icons/play.png'),
  plus: require('../assets/icons/plus.png'),
  power: require('../assets/icons/power.png'),
  radio: require('../assets/icons/radio.png'),
  refresh: require('../assets/icons/refresh.png'),
  scan: require('../assets/icons/scan.png'),
  search: require('../assets/icons/search.png'),
  send: require('../assets/icons/send.png'),
  settings: require('../assets/icons/settings.png'),
  settings_fill: require('../assets/icons/settings_fill.png'),
  sliders: require('../assets/icons/sliders.png'),
  swap: require('../assets/icons/swap.png'),
  swap_bold: require('../assets/icons/swap_bold.png'),
  theme: require('../assets/icons/theme.png'),
  trash: require('../assets/icons/trash.png'),
  video: require('../assets/icons/video.png'),
};

export type IconName = keyof typeof ICONS;

export function Icon({ name, size = 24, color }: { name: IconName; size?: number; color: string }) {
  return (
    <Image
      source={ICONS[name]}
      style={{ width: size, height: size, tintColor: color }}
      resizeMode="contain"
      accessible={false}
    />
  );
}

// ---------------------------------------------------------------- kartu kaca

/** Cahaya lembut di sekeliling kartu: kebiruan di mode gelap, bayangan halus di mode terang. */
export function glassShadow(p: Palette, strong = false): ViewStyle {
  if (p.mode === 'dark') {
    return {
      boxShadow: [
        { offsetX: 0, offsetY: 0, blurRadius: strong ? 24 : 16, spreadDistance: 0, color: 'rgba(30,140,255,0.32)' },
        { offsetX: 0, offsetY: 1, blurRadius: 8, spreadDistance: 0, color: 'rgba(140,210,255,0.16)', inset: true },
      ],
    };
  }
  return {
    boxShadow: [
      { offsetX: 0, offsetY: 5, blurRadius: strong ? 24 : 18, spreadDistance: 0, color: 'rgba(60,120,210,0.20)' },
      { offsetX: 0, offsetY: 1, blurRadius: 6, spreadDistance: 0, color: 'rgba(255,255,255,0.9)', inset: true },
    ],
  };
}

export function Card({
  children,
  style,
  glow = true,
}: {
  children: React.ReactNode;
  style?: StyleProp<ViewStyle>;
  glow?: boolean;
}) {
  const { p } = useApp();
  return (
    <View style={[styles.card, { backgroundColor: p.card, borderColor: p.border }, glow ? glassShadow(p) : null, style]}>
      {children}
    </View>
  );
}

export function Divider({ inset = 0 }: { inset?: number }) {
  const { p } = useApp();
  return <View style={{ height: StyleSheet.hairlineWidth * 2, backgroundColor: p.divider, marginHorizontal: inset }} />;
}

// ---------------------------------------------------------------- ubin ikon dan ikon jenis berkas

export function IconTile({
  icon,
  color,
  size = 48,
}: {
  icon: IconName;
  color: string;
  size?: number;
}) {
  const { p } = useApp();
  return (
    <View
      style={{
        width: size,
        height: size,
        borderRadius: size * 0.3,
        backgroundColor: p.tile,
        borderWidth: 1,
        borderColor: p.tileBorder,
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <Icon name={icon} size={size * 0.52} color={color} />
    </View>
  );
}

export function FileGlyph({ tone, size = 48 }: { tone: FileTone; size?: number }) {
  const { p } = useApp();
  const map: Record<FileTone, { icon: IconName; color: string }> = {
    pdf: { icon: 'file_text', color: p.tPdf },
    sheet: { icon: 'file_sheet', color: p.tSheet },
    chart: { icon: 'file_chart', color: p.tChart },
    text: { icon: 'file_text', color: p.tText },
    image: { icon: 'image', color: p.tImage },
    video: { icon: 'video', color: p.tVideo },
    audio: { icon: 'music', color: p.tAudio },
    link: { icon: 'link', color: p.tLink },
    apk: { icon: 'android', color: p.tApk },
    zip: { icon: 'archive', color: p.tZip },
    file: { icon: 'file', color: p.muted },
  };
  const m = map[tone] ?? map.file;
  return <IconTile icon={m.icon} color={m.color} size={size} />;
}

// ---------------------------------------------------------------- tombol bulat dan chip

export function RoundButton({
  icon,
  onPress,
  label,
  size = 40,
  color,
}: {
  icon: IconName;
  onPress: () => void;
  label: string;
  size?: number;
  color?: string;
}) {
  const { p } = useApp();
  return (
    <Pressable
      onPress={onPress}
      hitSlop={6}
      accessibilityRole="button"
      accessibilityLabel={label}
      style={({ pressed }) => [
        {
          width: size,
          height: size,
          borderRadius: size / 2,
          backgroundColor: pressed ? p.accentSoft : p.tile,
          borderWidth: 1,
          borderColor: p.tileBorder,
          alignItems: 'center',
          justifyContent: 'center',
        },
        glassShadow(p),
      ]}
    >
      <Icon name={icon} size={size * 0.5} color={color ?? p.text} />
    </Pressable>
  );
}

export function Chip({
  label,
  active,
  onPress,
}: {
  label: string;
  active: boolean;
  onPress: () => void;
}) {
  const { p } = useApp();
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityState={{ selected: active }}
      style={[
        styles.chip,
        active
          ? { backgroundColor: p.chipActive, borderColor: p.chipActive }
          : { backgroundColor: p.chipFill, borderColor: p.chipBorder },
      ]}
    >
      <AppText weight="medium" style={{ color: active ? p.onChipActive : p.text, fontSize: 13 }}>
        {label}
      </AppText>
    </Pressable>
  );
}

/** Label status kecil berwarna (mis. Terhubung, Aktif, Mati). */
export function Pill({ label, color, fill }: { label: string; color: string; fill: string }) {
  return (
    <View style={[styles.pill, { backgroundColor: fill, borderColor: color }]}>
      <AppText weight="medium" style={{ color, fontSize: 11.5 }}>
        {label}
      </AppText>
    </View>
  );
}

// ---------------------------------------------------------------- cincin progres (tanpa pustaka tambahan)

export function ProgressRing({
  size = 52,
  thickness = 4,
  progress,
  color,
  track,
  children,
}: {
  size?: number;
  thickness?: number;
  progress: number;
  color: string;
  track: string;
  children?: React.ReactNode;
}) {
  const N = 48;
  const r = size / 2 - thickness / 2;
  const segLen = ((2 * Math.PI * r) / N) * 1.3;
  const lit = Math.round(Math.max(0, Math.min(1, progress)) * N);
  const segs = [];
  for (let i = 0; i < N; i++) {
    segs.push(
      <View
        key={i}
        style={{
          position: 'absolute',
          left: size / 2 - thickness / 2,
          top: size / 2 - segLen / 2,
          width: thickness,
          height: segLen,
          borderRadius: thickness / 2,
          backgroundColor: i < lit ? color : track,
          transform: [{ rotate: (i / N) * 360 + 'deg' }, { translateY: -r }],
        }}
      />,
    );
  }
  return (
    <View style={{ width: size, height: size, alignItems: 'center', justifyContent: 'center' }}>
      {segs}
      {children}
    </View>
  );
}

/** Tanda status di kanan baris riwayat: centang, tanda seru, atau silang. */
export function StatusMark({ status, size = 28 }: { status: 'ok' | 'failed' | 'cancelled'; size?: number }) {
  const { p } = useApp();
  const color = status === 'ok' ? p.ok : status === 'failed' ? p.danger : p.muted;
  const icon: IconName = status === 'ok' ? 'check' : status === 'failed' ? 'alert' : 'close';
  return (
    <View
      style={{
        width: size,
        height: size,
        borderRadius: size / 2,
        borderWidth: 2,
        borderColor: color,
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <Icon name={icon} size={size * 0.5} color={color} />
    </View>
  );
}

// ---------------------------------------------------------------- bingkai gestur (empat sudut)

export function GestureFrame({
  size = 72,
  color,
  children,
}: {
  size?: number;
  color: string;
  children?: React.ReactNode;
}) {
  const { p } = useApp();
  const arm = size * 0.34;
  const t = 2.5;
  const r = 9;
  const base: ViewStyle = { position: 'absolute', width: arm, height: arm, borderColor: color };
  return (
    <View style={{ width: size, height: size, alignItems: 'center', justifyContent: 'center' }}>
      <View
        style={{
          position: 'absolute',
          top: 5,
          left: 5,
          right: 5,
          bottom: 5,
          borderRadius: 14,
          backgroundColor: p.tile,
        }}
      />
      <View style={[base, { top: 0, left: 0, borderTopWidth: t, borderLeftWidth: t, borderTopLeftRadius: r }]} />
      <View style={[base, { top: 0, right: 0, borderTopWidth: t, borderRightWidth: t, borderTopRightRadius: r }]} />
      <View style={[base, { bottom: 0, left: 0, borderBottomWidth: t, borderLeftWidth: t, borderBottomLeftRadius: r }]} />
      <View style={[base, { bottom: 0, right: 0, borderBottomWidth: t, borderRightWidth: t, borderBottomRightRadius: r }]} />
      {children}
    </View>
  );
}

// ---------------------------------------------------------------- judul layar, seksi, header

export function ScreenTitle({
  title,
  sub,
  right,
}: {
  title: string;
  sub?: string;
  right?: React.ReactNode;
}) {
  const { p } = useApp();
  return (
    <View style={styles.titleRow}>
      <View style={styles.flex}>
        <AppText weight="bold" accessibilityRole="header" style={{ color: p.text, fontSize: 27, letterSpacing: 0.2 }}>
          {title}
        </AppText>
        {sub ? <AppText style={{ color: p.muted, fontSize: 13, marginTop: 1 }}>{sub}</AppText> : null}
      </View>
      {right}
    </View>
  );
}

export function SectionHeader({
  title,
  action,
  onAction,
}: {
  title: string;
  action?: string;
  onAction?: () => void;
}) {
  const { p } = useApp();
  return (
    <View style={styles.sectionRow}>
      <AppText weight="bold" style={{ color: p.text, fontSize: 19 }}>
        {title}
      </AppText>
      {action ? (
        onAction ? (
          <Pressable onPress={onAction} hitSlop={10} accessibilityRole="button" style={styles.actionRow}>
            <AppText weight="medium" style={{ color: p.accent, fontSize: 13 }}>
              {action}
            </AppText>
            <Icon name="chevron_right" size={16} color={p.accent} />
          </Pressable>
        ) : (
          <AppText weight="medium" style={{ color: p.accent, fontSize: 12.5 }}>
            {action}
          </AppText>
        )
      ) : null}
    </View>
  );
}

export function AppHeader({ onSettings }: { onSettings: () => void }) {
  const { p, t } = useApp();
  return (
    <View style={styles.header}>
      <View style={styles.brand}>
        <Image source={require('../assets/logo.png')} style={styles.logo} />
        <AppText weight="medium" style={{ color: p.text, fontSize: 19, letterSpacing: 0.2 }}>
          AirTransfer
        </AppText>
      </View>
      <RoundButton icon="settings" onPress={onSettings} label={t('nav.settings')} />
    </View>
  );
}

// ---------------------------------------------------------------- lembar pilihan (bahasa, tema, urutan)

export function OptionSheet<K extends string>({
  visible,
  title,
  options,
  selected,
  onSelect,
  onClose,
}: {
  visible: boolean;
  title: string;
  options: { key: K; label: string }[];
  selected: K;
  onSelect: (k: K) => void;
  onClose: () => void;
}) {
  const { p } = useApp();
  return (
    <Modal visible={visible} transparent animationType="fade" statusBarTranslucent onRequestClose={onClose}>
      <Pressable style={[styles.scrim, { backgroundColor: p.scrim }]} onPress={onClose}>
        <View style={[styles.sheet, { backgroundColor: p.sheet, borderColor: p.border }, glassShadow(p, true)]}>
          <AppText weight="medium" style={{ color: p.muted, fontSize: 12.5, padding: 16, paddingBottom: 4 }}>
            {title}
          </AppText>
          {options.map((o, i) => (
            <View key={o.key}>
              {i > 0 ? <Divider inset={18} /> : null}
              <Pressable
                onPress={() => onSelect(o.key)}
                accessibilityRole="radio"
                accessibilityState={{ selected: selected === o.key }}
                android_ripple={{ color: p.accentSoft }}
                style={styles.option}
              >
                <AppText weight={selected === o.key ? 'medium' : 'regular'} style={{ color: p.text, fontSize: 15 }}>
                  {o.label}
                </AppText>
                {selected === o.key ? <Icon name="check" size={20} color={p.accent} /> : null}
              </Pressable>
            </View>
          ))}
        </View>
      </Pressable>
    </Modal>
  );
}

// ---------------------------------------------------------------- tombol kecil berbingkai

export function OutlineButton({
  label,
  onPress,
  accessibilityLabel,
}: {
  label: string;
  onPress: () => void;
  accessibilityLabel?: string;
}) {
  const { p } = useApp();
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel ?? label}
      android_ripple={{ color: p.accentSoft, borderless: false }}
      style={({ pressed }) => [
        styles.outlineBtn,
        { borderColor: p.btnBorder, backgroundColor: pressed ? p.accentSoft : p.btnFill },
      ]}
    >
      <AppText weight="medium" style={{ color: p.text, fontSize: 13.5 }}>
        {label}
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, minWidth: 0 },
  card: { borderWidth: 1, borderRadius: 22 },
  outlineBtn: {
    minHeight: 38,
    paddingHorizontal: 14,
    borderRadius: 12,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  chip: {
    minHeight: 34,
    paddingHorizontal: 15,
    borderRadius: 17,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  pill: { paddingHorizontal: 10, minHeight: 26, borderRadius: 13, borderWidth: 1, alignItems: 'center', justifyContent: 'center' },
  titleRow: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingTop: 14 },
  sectionRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 22, marginBottom: 10 },
  actionRow: { flexDirection: 'row', alignItems: 'center', gap: 2 },
  header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingTop: 8 },
  brand: { flexDirection: 'row', alignItems: 'center', gap: 10 },
  logo: { width: 36, height: 37, borderRadius: 10 },
  scrim: { flex: 1, alignItems: 'center', justifyContent: 'center', padding: 36 },
  sheet: { width: '100%', maxWidth: 320, borderRadius: 22, borderWidth: 1, overflow: 'hidden', paddingBottom: 6 },
  option: { minHeight: 50, paddingHorizontal: 16, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
});
