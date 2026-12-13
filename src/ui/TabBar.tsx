import React from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { AppText, Icon, useApp } from './kit';

export type Tab = 'home' | 'history';

export function TabBar({ tab, onChange }: { tab: Tab; onChange: (t: Tab) => void }) {
  const { p, t } = useApp();
  const insets = useSafeAreaInsets();

  const item = (id: Tab, icon: 'home' | 'history', label: string) => {
    const active = tab === id;
    const color = active ? p.accent : p.muted;
    return (
      <Pressable
        key={id}
        onPress={() => onChange(id)}
        accessibilityRole="tab"
        accessibilityState={{ selected: active }}
        accessibilityLabel={label}
        android_ripple={{ color: p.accentSoft }}
        style={styles.tab}
      >
        <Icon name={icon} size={26} color={color} />
        <AppText weight={active ? 'medium' : 'regular'} style={{ color, fontSize: 13, marginTop: 4 }}>
          {label}
        </AppText>
      </Pressable>
    );
  };

  return (
    <View
      style={[
        styles.bar,
        { backgroundColor: p.nav, borderTopColor: p.border, paddingBottom: Math.max(insets.bottom, 8) },
      ]}
    >
      {item('home', 'home', t('nav.home'))}
      {item('history', 'history', t('nav.history'))}
    </View>
  );
}

const styles = StyleSheet.create({
  bar: { flexDirection: 'row', borderTopWidth: StyleSheet.hairlineWidth * 2, paddingTop: 8 },
  tab: { flex: 1, alignItems: 'center', justifyContent: 'center', minHeight: 56 },
});
