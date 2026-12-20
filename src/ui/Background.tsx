import React from 'react';
import { ImageBackground, StyleSheet } from 'react-native';
import type { Mode } from '../theme';

const IMAGES = {
  dark: require('../assets/bg/dark.jpg'),
  light: require('../assets/bg/light.jpg'),
};

/** Latar bergradasi dengan lengkung bercahaya, mengikuti mode terang atau gelap. */
export function Background({ mode, children }: { mode: Mode; children: React.ReactNode }) {
  return (
    <ImageBackground source={IMAGES[mode]} resizeMode="cover" fadeDuration={0} style={styles.fill}>
      {children}
    </ImageBackground>
  );
}

const styles = StyleSheet.create({ fill: { flex: 1 } });
