import React from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import type { Key } from '../i18n';
import { AppText, Icon, IconName, useApp } from './kit';

export type Tab = 'home' | 'devices' | 'files' | 'transfers' | 'settings';
const TABS: { id: Tab; icon: IconName; iconActive: IconName; label: Key }[] = [
  { id: 'home', icon: 'home', iconActive: 'home_fill', label: 'nav.home' },
  { id: 'devices', icon: 'devices', iconActive: 'devices_fill', label: 'nav.devices' },
  { id: 'files', icon: 'folder', iconActive: 'folder_fill', label: 'nav.files' },
  { id: 'transfers', icon: 'swap', iconActive: 'swap_bold', label: 'nav.transfers' },
  { id: 'settings', icon: 'settings', iconActive: 'settings_fill', label: 'nav.settings' },
];

export function TabBar({ tab, onChange }: { tab: Tab; onChange: (t: Tab) => void }) {
  const { p, t } = useApp();
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.wrap, { paddingBottom: Math.max(insets.bottom, 8) }]}>
      <View style={[styles.bar, { backgroundColor: p.nav, borderColor: p.navBorder }]}>
        {TABS.map(item => {
          const active = tab === item.id;
          const color = active ? p.accent : p.muted;
          return (
            <Pressable key={item.id} onPress={() => onChange(item.id)} accessibilityRole="tab" accessibilityState={{ selected: active }} accessibilityLabel={t(item.label)} style={[styles.tab, active && { backgroundColor: p.navActive }]}>
              <Icon name={active ? item.iconActive : item.icon} size={21} color={color} />
              <AppText numberOfLines={1} adjustsFontSizeToFit minimumFontScale={0.78} weight={active ? 'medium' : 'regular'} style={{ color, fontSize: 10.5, marginTop: 3, textAlign: 'center' }}>{t(item.label)}</AppText>
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { paddingHorizontal: 16, paddingTop: 8 },
  bar: { flexDirection: 'row', borderRadius: 16, borderWidth: 1, padding: 5, gap: 3 },
  tab: { flex: 1, minWidth: 0, minHeight: 54, borderRadius: 11, alignItems: 'center', justifyContent: 'center', paddingHorizontal: 1 },
});
