import React, { createContext, useContext } from 'react';
import {
  Image,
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
  return <Text {...rest} style={[{ fontFamily: FONT[weight] }, style]} />;
}

// ---------------------------------------------------------------- ikon PNG yang bisa diwarnai

const ICONS = {
  android: require('../assets/icons/android.png'),
  check: require('../assets/icons/check.png'),
  chevron_down: require('../assets/icons/chevron_down.png'),
  chevron_left: require('../assets/icons/chevron_left.png'),
  chevron_right: require('../assets/icons/chevron_right.png'),
  close: require('../assets/icons/close.png'),
  file: require('../assets/icons/file.png'),
  file_chart: require('../assets/icons/file_chart.png'),
  file_sheet: require('../assets/icons/file_sheet.png'),
  file_text: require('../assets/icons/file_text.png'),
  file_zip: require('../assets/icons/file_zip.png'),
  folder: require('../assets/icons/folder.png'),
  globe: require('../assets/icons/globe.png'),
  history: require('../assets/icons/history.png'),
  home: require('../assets/icons/home.png'),
  image: require('../assets/icons/image.png'),
  info: require('../assets/icons/info.png'),
  link: require('../assets/icons/link.png'),
  message: require('../assets/icons/message.png'),
  power: require('../assets/icons/power.png'),
  radio: require('../assets/icons/radio.png'),
  send: require('../assets/icons/send.png'),
  settings: require('../assets/icons/settings.png'),
  theme: require('../assets/icons/theme.png'),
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

// ---------------------------------------------------------------- kartu

export function Card({ children, style }: { children: React.ReactNode; style?: StyleProp<ViewStyle> }) {
  const { p } = useApp();
  return (
    <View style={[styles.card, { backgroundColor: p.card, borderColor: p.border }, style]}>
      {children}
    </View>
  );
}

export function Divider({ inset = 0 }: { inset?: number }) {
  const { p } = useApp();
  return <View style={{ height: StyleSheet.hairlineWidth * 2, backgroundColor: p.divider, marginHorizontal: inset }} />;
}

// ---------------------------------------------------------------- ikon jenis berkas

export function FileGlyph({ tone, size = 40 }: { tone: FileTone; size?: number }) {
  const { p } = useApp();

  if (tone === 'apk' || tone === 'zip') {
    const bg = tone === 'apk' ? p.tApk : p.tZip;
    return (
      <View style={{ width: size, height: size, borderRadius: size * 0.28, backgroundColor: bg, alignItems: 'center', justifyContent: 'center' }}>
        <Icon name={tone === 'apk' ? 'android' : 'file_zip'} size={size * 0.62} color="#FFFFFF" />
      </View>
    );
  }

  const map: Record<string, { icon: IconName; color: string }> = {
    pdf: { icon: 'file_text', color: p.tPdf },
    sheet: { icon: 'file_sheet', color: p.tSheet },
    chart: { icon: 'file_chart', color: p.tChart },
    text: { icon: 'file_text', color: p.tText },
    image: { icon: 'image', color: p.tImage },
    video: { icon: 'video', color: p.tVideo },
    link: { icon: 'link', color: p.tLink },
    file: { icon: 'file', color: p.muted },
  };
  const m = map[tone] ?? map.file;
  return (
    <View style={{ width: size, height: size, alignItems: 'center', justifyContent: 'center' }}>
      <Icon name={m.icon} size={size * 0.72} color={m.color} />
    </View>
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
      <AppText weight="medium" style={{ color: p.text, fontSize: 15 }}>
        {label}
      </AppText>
    </Pressable>
  );
}

// ---------------------------------------------------------------- header (logo + roda gigi)

export function AppHeader({ onSettings }: { onSettings: () => void }) {
  const { p, t } = useApp();
  return (
    <View style={styles.header}>
      <View style={styles.brand}>
        <Image source={require('../assets/logo.png')} style={styles.logo} />
        <AppText weight="medium" style={{ color: p.text, fontSize: 18, letterSpacing: 0.2 }}>
          AirTransfer
        </AppText>
      </View>
      <Pressable
        onPress={onSettings}
        hitSlop={8}
        accessibilityRole="button"
        accessibilityLabel={t('settings.title')}
        style={({ pressed }) => [styles.gear, pressed && { backgroundColor: p.accentSoft }]}
      >
        <Icon name="settings" size={26} color={p.text} />
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderWidth: 1, borderRadius: 24 },
  outlineBtn: {
    minHeight: 44,
    paddingHorizontal: 16,
    borderRadius: 14,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingTop: 12 },
  brand: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  logo: { width: 33, height: 34, borderRadius: 9 },
  gear: { width: 44, height: 44, borderRadius: 22, alignItems: 'center', justifyContent: 'center' },
});
