import React from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import type { Key } from '../i18n';
import { Icon, IconName, useApp } from './kit';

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
            backgroundColor: p.nav,
            borderColor: p.navBorder,
            shadowColor: p.mode === 'dark' ? '#000000' : '#18304D',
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
                  backgroundColor: p.navActive,
                },
                pressed && styles.pressed,
              ]}
            >
              <Icon
                name={active ? item.iconActive : item.icon}
                size={23}
                color={color}
              />

              {active && (
                <View
                  style={[
                    styles.activeDot,
                    {
                      backgroundColor: p.accent,
                    },
                  ]}
                />
              )}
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
    paddingTop: 8,
  },

  dock: {
    minHeight: 66,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-around',
    paddingHorizontal: 7,
    paddingVertical: 7,
    borderRadius: 24,
    borderWidth: 1,

    shadowOffset: {
      width: 0,
      height: 5,
    },
    shadowOpacity: 0.14,
    shadowRadius: 14,
    elevation: 12,
  },

  tab: {
    flex: 1,
    minWidth: 0,
    height: 50,
    marginHorizontal: 2,
    borderRadius: 17,
    alignItems: 'center',
    justifyContent: 'center',
  },

  activeDot: {
    position: 'absolute',
    bottom: 2,
    width: 4,
    height: 4,
    borderRadius: 2,
  },

  pressed: {
    opacity: 0.72,
    transform: [
      {
        scale: 0.94,
      },
    ],
  },
});