import React from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import type { Key } from '../i18n';
import { AppText, Icon, IconName, useApp } from './kit';

export type Tab =
  | 'home'
  | 'devices'
  | 'files'
  | 'transfers'
  | 'settings';

const TABS: {
  id: Tab;
  icon: IconName;
  iconActive: IconName;
  label: Key;
}[] = [
  {
    id: 'home',
    icon: 'home',
    iconActive: 'home_fill',
    label: 'nav.home',
  },
  {
    id: 'devices',
    icon: 'devices',
    iconActive: 'devices_fill',
    label: 'nav.devices',
  },
  {
    id: 'files',
    icon: 'folder',
    iconActive: 'folder_fill',
    label: 'nav.files',
  },
  {
    id: 'transfers',
    icon: 'swap',
    iconActive: 'swap_bold',
    label: 'nav.transfers',
  },
  {
    id: 'settings',
    icon: 'settings',
    iconActive: 'settings_fill',
    label: 'nav.settings',
  },
];

export function TabBar({
  tab,
  onChange,
}: {
  tab: Tab;
  onChange: (t: Tab) => void;
}) {
  const { p, t } = useApp();
  const insets = useSafeAreaInsets();

  const isDark = p.mode === 'dark';

  const dockBackground = isDark
    ? 'rgba(25, 29, 38, 0.82)'
    : 'rgba(255, 255, 255, 0.78)';

  const dockBorder = isDark
    ? 'rgba(255, 255, 255, 0.13)'
    : 'rgba(255, 255, 255, 0.85)';

  const activeBackground = isDark
    ? 'rgba(255, 255, 255, 0.13)'
    : 'rgba(255, 255, 255, 0.92)';

  const activeBorder = isDark
    ? 'rgba(255, 255, 255, 0.12)'
    : 'rgba(8, 127, 229, 0.12)';

  return (
    <View
      pointerEvents="box-none"
      style={[
        styles.wrap,
        {
          paddingBottom: Math.max(insets.bottom, 10),
        },
      ]}
    >
      <View
        accessibilityRole="tablist"
        style={[
          styles.dock,
          {
            backgroundColor: dockBackground,
            borderColor: dockBorder,
            shadowColor: isDark ? '#000000' : '#426080',
          },
        ]}
      >
        {TABS.map(item => {
          const active = tab === item.id;
          const color = active ? p.accent : p.muted;

          return (
            <Pressable
              key={item.id}
              onPress={() => onChange(item.id)}
              accessibilityRole="tab"
              accessibilityState={{
                selected: active,
              }}
              accessibilityLabel={t(item.label)}
              style={({ pressed }) => [
                styles.tab,
                active && {
                  backgroundColor: activeBackground,
                  borderColor: activeBorder,
                  borderWidth: 1,
                },
                pressed && styles.pressed,
              ]}
            >
              <Icon
                name={active ? item.iconActive : item.icon}
                size={21}
                color={color}
              />

              <AppText
                numberOfLines={1}
                adjustsFontSizeToFit
                minimumFontScale={0.8}
                weight={active ? 'semibold' : 'regular'}
                style={[
                  styles.label,
                  {
                    color: active ? p.text : p.muted,
                  },
                ]}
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
  wrap: {
    paddingHorizontal: 16,
    paddingTop: 9,
  },

  dock: {
    minHeight: 76,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 6,
    paddingVertical: 6,
    borderRadius: 40,
    borderWidth: 1,

    shadowOffset: {
      width: 0,
      height: 5,
    },
    shadowOpacity: 0.16,
    shadowRadius: 16,
    elevation: 12,
  },

  tab: {
    flex: 1,
    height: 62,
    minWidth: 0,
    marginHorizontal: 2,
    borderRadius: 32,
    borderColor: 'transparent',
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 2,
  },

  label: {
    fontSize: 10.5,
    marginTop: 4,
    textAlign: 'center',
  },

  pressed: {
    opacity: 0.75,
    transform: [
      {
        scale: 0.96,
      },
    ],
  },
});