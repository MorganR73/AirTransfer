import React from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import type { Key } from '../i18n';
import { AppText, Icon, IconName, glassShadow, useApp } from './kit';

export type Tab = 'home' | 'devices' | 'files' | 'transfers' | 'settings';

const TABS: { id: Tab; icon: IconName; label: Key }[] = [
  { id: 'home', icon: 'home', label: 'nav.home' },
  { id: 'devices', icon: 'devices', label: 'nav.devices' },
  { id: 'files', icon: 'folder', label: 'nav.files' },
  { id: 'transfers', icon: 'swap', label: 'nav.transfers' },
  { id: 'settings', icon: 'settings', label: 'nav.settings' },
];

export function TabBar({ tab, onChange }: { tab: Tab; onChange: (t: Tab) => void }) {
  const { p, t } = useApp();
  const insets = useSafeAreaInsets();

  return (
    <View style={[styles.wrap, { paddingBottom: Math.max(insets.bottom, 10) }]}>
      <View style={[styles.pill, { backgroundColor: p.nav, borderColor: p.navBorder }, glassShadow(p, true)]}>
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
                active ? { backgroundColor: p.navActive, borderColor: p.btnBorderOn } : { borderColor: 'transparent' },
              ]}
            >
              <Icon name={item.icon} size={25} color={color} />
              <AppText weight={active ? 'medium' : 'regular'} style={{ color, fontSize: 12, marginTop: 3 }} numberOfLines={1}>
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
  wrap: { paddingHorizontal: 14, paddingTop: 8 },
  pill: { flexDirection: 'row', borderRadius: 32, borderWidth: 1.2, padding: 6, gap: 2 },
  tab: { flex: 1, minHeight: 58, borderRadius: 26, borderWidth: 1, alignItems: 'center', justifyContent: 'center' },
});
