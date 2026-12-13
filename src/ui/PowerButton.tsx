import React, { useEffect, useRef } from 'react';
import { Animated, Easing, Pressable, StyleSheet, View } from 'react-native';
import { AppText, Icon, useApp } from './kit';

/**
 * Tombol Aktifkan/Nonaktifkan (On/Off) dengan animasi:
 *  - tekan: menyusut sedikit lalu memantul kembali
 *  - ganti status: warna bingkai dan ikon berganti halus, ikon memantul
 *  - aktif: tiga cincin radar berdenyut di belakang ikon status (lihat RadarIcon)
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

  const borderColor = mix.interpolate({ inputRange: [0, 1], outputRange: [p.btnBorder, p.btnBorderOn] });
  const backgroundColor = mix.interpolate({ inputRange: [0, 1], outputRange: [p.btnFill, p.accentSoft] });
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
        <Animated.View style={[styles.btn, { borderColor, backgroundColor, opacity: busy ? 0.7 : 1 }]}>
          <Animated.View style={{ transform: [{ scale: pop }], width: 30, height: 30 }}>
            <Animated.View style={[StyleSheet.absoluteFill, { opacity: iconOff }]}>
              <Icon name="power" size={30} color={p.muted} />
            </Animated.View>
            <Animated.View style={[StyleSheet.absoluteFill, { opacity: iconOn }]}>
              <Icon name="power" size={30} color={p.accent} />
            </Animated.View>
          </Animated.View>
          <AppText weight="medium" style={{ color: p.text, fontSize: 20 }}>
            {label}
          </AppText>
        </Animated.View>
      </Pressable>
    </Animated.View>
  );
}

/** Ikon radio di tengah dengan cincin radar berdenyut saat aktif. */
export function RadarIcon({ on }: { on: boolean }) {
  const { p } = useApp();
  const rings = useRef([0, 1, 2].map(() => new Animated.Value(0))).current;
  const tint = useRef(new Animated.Value(on ? 1 : 0)).current;

  useEffect(() => {
    Animated.timing(tint, { toValue: on ? 1 : 0, duration: 300, useNativeDriver: true }).start();

    if (!on) {
      rings.forEach(r => r.setValue(0));
      return;
    }

    const loops: Animated.CompositeAnimation[] = [];
    const timers: ReturnType<typeof setTimeout>[] = [];
    rings.forEach((r, i) => {
      timers.push(
        setTimeout(() => {
          const loop = Animated.loop(
            Animated.timing(r, {
              toValue: 1,
              duration: 2400,
              easing: Easing.out(Easing.quad),
              useNativeDriver: true,
            }),
          );
          loops.push(loop);
          loop.start();
        }, i * 800),
      );
    });

    return () => {
      timers.forEach(clearTimeout);
      loops.forEach(l => l.stop());
      rings.forEach(r => r.setValue(0));
    };
  }, [on, rings, tint]);

  return (
    <View style={styles.radar}>
      {rings.map((r, i) => (
        <Animated.View
          key={i}
          pointerEvents="none"
          style={[
            styles.ring,
            {
              borderColor: p.accent,
              opacity: r.interpolate({ inputRange: [0, 0.15, 1], outputRange: [0, 0.35, 0] }),
              transform: [{ scale: r.interpolate({ inputRange: [0, 1], outputRange: [1, 3.4] }) }],
            },
          ]}
        />
      ))}
      <View style={[styles.core, { backgroundColor: p.accentSoft }]}>
        <Animated.View style={[StyleSheet.absoluteFill, styles.center, { opacity: tint.interpolate({ inputRange: [0, 1], outputRange: [1, 0] }) }]}>
          <Icon name="radio" size={34} color={p.muted} />
        </Animated.View>
        <Animated.View style={[StyleSheet.absoluteFill, styles.center, { opacity: tint }]}>
          <Icon name="radio" size={34} color={p.accent} />
        </Animated.View>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  btn: {
    minHeight: 66,
    borderRadius: 24,
    borderWidth: 1.5,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 14,
    paddingHorizontal: 20,
  },
  radar: { width: 120, height: 120, alignItems: 'center', justifyContent: 'center' },
  ring: { position: 'absolute', width: 64, height: 64, borderRadius: 32, borderWidth: 2 },
  core: { width: 64, height: 64, borderRadius: 32 },
  center: { alignItems: 'center', justifyContent: 'center' },
});
