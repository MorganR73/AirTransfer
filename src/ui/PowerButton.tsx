import React, { useEffect, useRef } from 'react';
import { Animated, Easing, Pressable, StyleSheet } from 'react-native';
import { AppText, Icon, useApp } from './kit';

/**
 * Tombol On/Off berbentuk pil:
 *  - mati: merah lembut; hidup: hijau kebiruan
 *  - tekan: menyusut sedikit lalu memantul; ganti status: warna berganti halus dan ikon memantul
 */
export function PowerButton({
  on,
  busy,
  label,
  onPress,
}: {
  on: boolean;
  busy: boolean;
  label: string;
  onPress: () => void;
}) {
  const { p } = useApp();

  const mix = useRef(new Animated.Value(on ? 1 : 0)).current;   // warna (driver JS)
  const press = useRef(new Animated.Value(1)).current;          // skala tekan (driver native)
  const pop = useRef(new Animated.Value(1)).current;            // pantulan ikon (driver native)
  const first = useRef(true);

  useEffect(() => {
    Animated.timing(mix, {
      toValue: on ? 1 : 0,
      duration: 320,
      easing: Easing.out(Easing.cubic),
      useNativeDriver: false,
    }).start();

    if (first.current) {
      first.current = false;
      return;
    }
    pop.setValue(0.7);
    Animated.spring(pop, { toValue: 1, friction: 4, tension: 160, useNativeDriver: true }).start();
  }, [on, mix, pop]);

  const backgroundColor = mix.interpolate({ inputRange: [0, 1], outputRange: [p.danger, p.ok] });
  const iconOn = mix;
  const iconOff = mix.interpolate({ inputRange: [0, 1], outputRange: [1, 0] });

  const down = () =>
    Animated.spring(press, { toValue: 0.97, friction: 6, tension: 200, useNativeDriver: true }).start();
  const up = () =>
    Animated.spring(press, { toValue: 1, friction: 4, tension: 160, useNativeDriver: true }).start();

  return (
    <Animated.View style={{ transform: [{ scale: press }] }}>
      <Pressable
        onPress={onPress}
        onPressIn={down}
        onPressOut={up}
        disabled={busy}
        accessibilityRole="button"
        accessibilityLabel={label}
        accessibilityState={{ busy, checked: on }}
      >
        <Animated.View style={[styles.btn, { backgroundColor, opacity: busy ? 0.65 : 1 }]}>
          <Animated.View style={{ transform: [{ scale: pop }], width: 24, height: 24 }}>
            <Animated.View style={[StyleSheet.absoluteFill, { opacity: iconOff }]}>
              <Icon name="power" size={24} color="#FFFFFF" />
            </Animated.View>
            <Animated.View style={[StyleSheet.absoluteFill, { opacity: iconOn }]}>
              <Icon name="power" size={24} color="#FFFFFF" />
            </Animated.View>
          </Animated.View>
          <AppText weight="bold" style={{ color: '#FFFFFF', fontSize: 15.5, letterSpacing: 0.2 }}>
            {label}
          </AppText>
        </Animated.View>
      </Pressable>
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  btn: {
    minHeight: 50,
    borderRadius: 14,
    borderWidth: 0,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 10,
    paddingHorizontal: 16,
  },
});
