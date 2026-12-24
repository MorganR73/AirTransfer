import React from 'react';
import { View, StyleSheet } from 'react-native';
import type { Mode } from '../theme';

export function Background({ mode, children }: { mode: Mode; children: React.ReactNode }) {
  return <View style={[styles.fill, { backgroundColor: mode === 'dark' ? '#0B1220' : '#F3F6FA' }]}>{children}</View>;
}

const styles = StyleSheet.create({ fill: { flex: 1 } });
