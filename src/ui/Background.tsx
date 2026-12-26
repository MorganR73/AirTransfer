import React from 'react';
import { View, StyleSheet } from 'react-native';
import type { Mode } from '../theme';

export function Background({
  mode,
  children,
}: {
  mode: Mode;
  children: React.ReactNode;
}) {
  return (
    <View
      style={[
        styles.fill,
        {
          backgroundColor:
            mode === 'dark' ? '#08090C' : '#F4F7FC',
        },
      ]}
    >
      {children}
    </View>
  );
}

const styles = StyleSheet.create({
  fill: {
    flex: 1,
  },
});