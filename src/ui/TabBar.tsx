
import React from 'react';
import {
  Pressable,
  StyleSheet,
  View,
} from 'react-native';
import { BlurView } from '@react-native-community/blur';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import type { Key } from '../i18n';
import {
  AppText,
  Icon,
  IconName,
  useApp,
} from './kit';

export type Tab =
  | 'home'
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

  const light = p.mode === 'light';
  const on = light ? p.accent : '#FFFFFF';
  const off = light ? p.muted : '#AEB5C0';

  // Dock kaca yang sama untuk kedua tema; hanya warnanya yang berbeda.
  return (
    <View
      pointerEvents="box-none"
      style={[
        styles.darkWrap,
        {
          paddingBottom: Math.max(insets.bottom, 10),
        },
      ]}
    >
      <View style={[styles.dock, light && styles.dockLight]}>
        <BlurView
          style={StyleSheet.absoluteFill}
          blurType={light ? 'light' : 'dark'}
          blurAmount={24}
          blurRadius={16}
          downsampleFactor={4}
          overlayColor={light ? 'rgba(255,255,255,0.55)' : 'rgba(8,9,12,0.38)'}
        />

        <View style={styles.dockHighlight} />

        {TABS.map(item => {
          const active = tab === item.id;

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
                styles.dockTab,
                active && styles.dockTabActive,
                active && light && styles.dockTabActiveLight,
                pressed && styles.pressed,
              ]}
            >
              <Icon
                name={active ? item.iconActive : item.icon}
                size={24}
                color={active ? on : off}
              />

              <AppText
                numberOfLines={1}
                weight={active ? 'semibold' : 'medium'}
                style={[
                  styles.dockLabel,
                  {
                    color: active ? on : off,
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
  // Dark mode
  darkWrap: {
    paddingHorizontal: 20,
    paddingTop: 8,
  },

  dock: {
    height: 78,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-around',
    paddingHorizontal: 5,

    borderRadius: 42,
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.22)',

    backgroundColor: 'rgba(18,20,26,0.55)',
    overflow: 'hidden',

    shadowColor: '#000000',
    shadowOffset: {
      width: 0,
      height: 7,
    },
    shadowOpacity: 0.35,
    shadowRadius: 18,
    elevation: 16,
  },

  dockLight: {
    backgroundColor: 'rgba(255,255,255,0.72)',
    borderColor: 'rgba(30,90,170,0.16)',
    elevation: 6,
  },

  dockTabActiveLight: {
    backgroundColor: 'rgba(8,127,229,0.12)',
    borderColor: 'rgba(8,127,229,0.18)',
  },

  dockHighlight: {
    position: 'absolute',
    top: 0,
    left: 30,
    right: 30,
    height: 1,
    backgroundColor: 'rgba(255,255,255,0.25)',
  },

  dockTab: {
    flex: 1,
    height: 66,
    minWidth: 0,
    marginHorizontal: 2,
    borderRadius: 36,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 2,
  },

  dockTabActive: {
    backgroundColor: 'rgba(255,255,255,0.16)',
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.17)',
  },

  dockLabel: {
    fontSize: 12,
    marginTop: 5,
    textAlign: 'center',
  },

  pressed: {
    opacity: 0.72,
    transform: [{ scale: 0.96 }],
  },
});
