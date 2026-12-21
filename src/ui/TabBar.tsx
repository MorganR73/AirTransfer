import React from 'react';
import { Pressable, StyleSheet, View, ViewStyle } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import type { Key } from '../i18n';
import type { Palette } from '../theme';
import { AppText, Icon, IconName, useApp } from './kit';

export type Tab = 'home' | 'devices' | 'files' | 'transfers' | 'settings';

const TABS: { id: Tab; icon: IconName; iconActive: IconName; label: Key }[] = [
  { id: 'home', icon: 'home', iconActive: 'home_fill', label: 'nav.home' },
  { id: 'devices', icon: 'devices', iconActive: 'devices_fill', label: 'nav.devices' },
  { id: 'files', icon: 'folder', iconActive: 'folder_fill', label: 'nav.files' },
  { id: 'transfers', icon: 'swap', iconActive: 'swap_bold', label: 'nav.transfers' },
  { id: 'settings', icon: 'settings', iconActive: 'settings_fill', label: 'nav.settings' },
];

/** Cahaya biru di sekeliling bilah + kilau tipis di tepi dalam atas, supaya terkesan kaca. */
function glassBar(p: Palette): ViewStyle {
  if (p.mode === 'dark') {
    return {
      boxShadow: [
        { offsetX: 0, offsetY: 0, blurRadius: 24, spreadDistance: 0, color: 'rgba(20,150,255,0.42)' },
        { offsetX: 0, offsetY: 1, blurRadius: 8, spreadDistance: 0, color: 'rgba(170,225,255,0.22)', inset: true },
      ],
    };
  }
  return {
    boxShadow: [
      { offsetX: 0, offsetY: 8, blurRadius: 26, spreadDistance: 0, color: 'rgba(60,120,210,0.26)' },
      { offsetX: 0, offsetY: 1, blurRadius: 6, spreadDistance: 0, color: 'rgba(255,255,255,0.95)', inset: true },
    ],
  };
}

/** Ubin tab aktif: kaca lebih terang dengan garis dan cahaya biru muda. */
function glassTile(p: Palette): ViewStyle {
  return {
    boxShadow: [
      {
        offsetX: 0,
        offsetY: 0,
        blurRadius: p.mode === 'dark' ? 14 : 12,
        spreadDistance: 0,
        color: p.mode === 'dark' ? 'rgba(31,200,245,0.45)' : 'rgba(10,139,255,0.30)',
      },
      {
        offsetX: 0,
        offsetY: 0,
        blurRadius: 10,
        spreadDistance: 0,
        color: p.mode === 'dark' ? 'rgba(31,200,245,0.22)' : 'rgba(10,139,255,0.14)',
        inset: true,
      },
    ],
  };
}

export function TabBar({ tab, onChange }: { tab: Tab; onChange: (t: Tab) => void }) {
  const { p, t } = useApp();
  const insets = useSafeAreaInsets();

  return (
    <View style={[styles.wrap, { paddingBottom: Math.max(insets.bottom, 8) }]}>
      <View style={[styles.pill, { backgroundColor: p.nav, borderColor: p.navBorder }, glassBar(p)]}>
        {/* kilau di separuh atas */}
        <View pointerEvents="none" style={[styles.sheen, { backgroundColor: p.navSheen }]} />
        {TABS.map(item => {
          const active = tab === item.id;
          const color = active ? p.accent : p.muted;
          return (
            <Pressable
              key={item.id}
              onPress={() => onChange(item.id)}
              accessibilityRole="tab"
              accessibilityState={{ selected: active }}
              accessibilityLabel={t(item.label)}
              style={[
                styles.tab,
                active
                  ? [{ backgroundColor: p.navActive, borderColor: p.btnBorderOn }, glassTile(p)]
                  : { borderColor: 'transparent' },
              ]}
            >
              <Icon name={active ? item.iconActive : item.icon} size={22} color={color} />
              <AppText
                weight={active ? 'medium' : 'regular'}
                numberOfLines={1}
                style={{ color, fontSize: 11, marginTop: 3 }}
              >
                {t(item.label)}
              </AppText>
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { paddingHorizontal: 16, paddingTop: 6 },
  pill: { flexDirection: 'row', borderRadius: 26, borderWidth: 1.2, padding: 5, gap: 2, overflow: 'hidden' },
  sheen: { position: 'absolute', top: 0, left: 0, right: 0, height: '50%' },
  tab: { flex: 1, minHeight: 54, borderRadius: 19, borderWidth: 1.2, alignItems: 'center', justifyContent: 'center' },
});
