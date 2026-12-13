import React from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import type { HistoryItem } from '../native';
import { AppHeader, AppText, useApp } from '../ui/kit';
import { HistoryCard } from '../ui/HistoryRow';

export function HistoryScreen({
  history,
  onSettings,
  onOpenItem,
  onRemoveItem,
}: {
  history: HistoryItem[];
  onSettings: () => void;
  onOpenItem: (id: string) => void;
  onRemoveItem: (id: string) => void;
}) {
  const { p, t } = useApp();

  return (
    <ScrollView contentContainerStyle={styles.scroll} showsVerticalScrollIndicator={false}>
      <AppHeader onSettings={onSettings} />

      <AppText weight="bold" accessibilityRole="header" style={[styles.h1, { color: p.text }]}>
        {t('history.title')}
      </AppText>

      <View style={styles.subRow}>
        <AppText style={[styles.flex, { color: p.muted, fontSize: 16 }]}>{t('history.sub')}</AppText>
        <AppText style={{ color: p.muted, fontSize: 14 }}>{t('history.count', { n: history.length })}</AppText>
      </View>

      {history.length === 0 ? (
        <AppText style={{ color: p.muted, fontSize: 16, lineHeight: 24, marginTop: 40, textAlign: 'center' }}>
          {t('history.empty')}
        </AppText>
      ) : (
        <View style={styles.list}>
          {history.map(item => (
            <HistoryCard
              key={item.id}
              item={item}
              onOpen={() => onOpenItem(item.id)}
              onRemove={() => onRemoveItem(item.id)}
            />
          ))}
        </View>
      )}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  scroll: { paddingHorizontal: 24, paddingBottom: 32 },
  h1: { fontSize: 36, marginTop: 20 },
  subRow: { flexDirection: 'row', alignItems: 'center', gap: 12, marginTop: 6, marginBottom: 20 },
  flex: { flex: 1 },
  list: { gap: 14 },
});
