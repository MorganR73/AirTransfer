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

  // Light mode: pertahankan navbar sebelumnya.
  if (p.mode === 'light') {
    return (
      <View
        style={[
          styles.lightWrap,
          {
            paddingBottom: Math.max(insets.bottom, 6),
            backgroundColor: p.bg,
            borderTopColor: p.divider,
          },
        ]}
      >
        <View style={styles.lightBar}>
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
                  styles.lightTab,
                  active && {
                    backgroundColor: p.navActive,
                    borderTopColor: p.accent,
                    borderTopWidth: 2,
                  },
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
                  minimumFontScale={0.78}
                  weight={active ? 'medium' : 'regular'}
                  style={{
                    color,
                    fontSize: 10.5,
                    marginTop: 3,
                    textAlign: 'center',
                  }}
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

  // Dark mode: iOS-style glass dock.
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
      <View style={styles.dock}>
        <BlurView
          style={StyleSheet.absoluteFill}
          blurType="dark"
          blurAmount={24}
          blurRadius={16}
          downsampleFactor={4}
          overlayColor="rgba(8,9,12,0.38)"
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
                pressed && styles.pressed,
              ]}
            >
              <Icon
                name={active ? item.iconActive : item.icon}
                size={23}
                color={active ? '#FFFFFF' : '#AEB5C0'}
              />

              <AppText
                numberOfLines={1}
                adjustsFontSizeToFit
                minimumFontScale={0.75}
                weight={active ? 'medium' : 'regular'}
                style={[
                  styles.dockLabel,
                  {
                    color: active ? '#FFFFFF' : '#AEB5C0',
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
  // Light mode
  lightWrap: {
    paddingHorizontal: 10,
    paddingTop: 7,
    borderTopWidth: StyleSheet.hairlineWidth,
  },

  lightBar: {
    flexDirection: 'row',
    paddingHorizontal: 2,
    gap: 2,
  },

  lightTab: {
    flex: 1,
    minWidth: 0,
    minHeight: 57,
    borderRadius: 10,
    borderTopWidth: 2,
    borderTopColor: 'transparent',
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 1,
  },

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
    fontSize: 10.5,
    marginTop: 4,
    textAlign: 'center',
  },

  pressed: {
    opacity: 0.72,
    transform: [{ scale: 0.96 }],
  },
});