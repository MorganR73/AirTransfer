import React, { useEffect, useRef } from 'react';
import { Animated, Pressable, ScrollView, StyleSheet, View } from 'react-native';
import type { HistoryItem, Status } from '../native';
import { AppHeader, AppText, Card, Divider, useApp } from '../ui/kit';
import { PowerButton, RadarIcon } from '../ui/PowerButton';
import { CompactRow } from '../ui/HistoryRow';
import { formatSize } from '../format';

export function HomeScreen({
  status,
  history,
  busy,
  onToggle,
  onSeeAll,
  onSettings,
  onOpenItem,
  onClearPending,
}: {
  status: Status;
  history: HistoryItem[];
  busy: boolean;
  onToggle: () => void;
  onSeeAll: () => void;
  onSettings: () => void;
  onOpenItem: (id: string) => void;
  onClearPending: () => void;
}) {
  const { p, t, lang } = useApp();
  const on = status.running;

  // Judul status memudar masuk setiap kali berganti.
  const fade = useRef(new Animated.Value(1)).current;
  useEffect(() => {
    fade.setValue(0);
    Animated.timing(fade, { toValue: 1, duration: 280, useNativeDriver: true }).start();
  }, [on, status.state, fade]);

  const busyText =
    status.state === 'ARMED' || status.state === 'GRABBING'
      ? t('home.busyArmed')
      : status.state === 'RECEIVING'
        ? t('home.busyReceiving')
        : status.state === 'TRANSFERRING'
          ? t('home.busyTransferring')
          : null;

  const title = on ? t('home.readyTitle') : t('home.offTitle');
  const sub = on ? (busyText ?? t('home.readySub')) : t('home.offSub');

  const pendingLabel = status.pendingLink
    ? status.pendingLink
    : status.pendingFileCount > 1
      ? t('home.pendingFiles', { n: status.pendingFileCount })
      : (status.pendingFileName ?? '');
  const hasPending = !!status.pendingLink || status.pendingFileCount > 0;

  return (
    <ScrollView contentContainerStyle={styles.scroll} showsVerticalScrollIndicator={false}>
      <AppHeader onSettings={onSettings} />

      <AppText weight="bold" accessibilityRole="header" style={[styles.h1, { color: p.text }]}>
        {t('home.title')}
      </AppText>

      <View style={styles.hero}>
        <RadarIcon on={on} />
        <Animated.View style={[styles.heroText, { opacity: fade }]}>
          <AppText weight="medium" style={{ color: p.text, fontSize: 28, textAlign: 'center' }}>
            {title}
          </AppText>
          <AppText style={{ color: p.muted, fontSize: 16, textAlign: 'center', marginTop: 10, lineHeight: 23 }}>
            {sub}
          </AppText>
        </Animated.View>
      </View>

      <PowerButton on={on} busy={busy} label={on ? t('home.btnOn') : t('home.btnOff')} onPress={onToggle} />

      <AppText style={{ color: p.muted, fontSize: 15, lineHeight: 24, marginTop: 20 }}>{t('home.hint')}</AppText>
      {on && !status.cameraOn ? (
        <AppText style={{ color: p.accent, fontSize: 14, marginTop: 8 }}>{t('home.cameraHint')}</AppText>
      ) : null}

      {hasPending ? (
        <Card style={styles.pending}>
          <View style={styles.flex}>
            <AppText weight="medium" style={{ color: p.muted, fontSize: 12, letterSpacing: 0.8 }}>
              {t('home.pending').toUpperCase()}
            </AppText>
            <AppText weight="medium" numberOfLines={1} style={{ color: p.text, fontSize: 16, marginTop: 4 }}>
              {pendingLabel}
            </AppText>
            {status.pendingFileSize > 0 ? (
              <AppText style={{ color: p.muted, fontSize: 13, marginTop: 2 }}>
                {formatSize(status.pendingFileSize, lang)}
              </AppText>
            ) : null}
          </View>
          <Pressable
            onPress={onClearPending}
            accessibilityRole="button"
            accessibilityLabel={t('home.remove')}
            style={({ pressed }) => [styles.removeBtn, { borderColor: p.btnBorder, backgroundColor: pressed ? p.accentSoft : p.btnFill }]}
          >
            <AppText weight="medium" style={{ color: p.text, fontSize: 14 }}>
              {t('home.remove')}
            </AppText>
          </Pressable>
        </Card>
      ) : null}

      <View style={styles.recentHeader}>
        <AppText weight="medium" accessibilityRole="header" style={{ color: p.text, fontSize: 24 }}>
          {t('home.recent')}
        </AppText>
        <Pressable onPress={onSeeAll} hitSlop={10} accessibilityRole="link" style={styles.seeAll}>
          <AppText weight="medium" style={{ color: p.accent, fontSize: 16 }}>
            {t('home.seeAll')}
          </AppText>
        </Pressable>
      </View>

      <Card style={{ overflow: 'hidden' }}>
        {history.length === 0 ? (
          <AppText style={{ color: p.muted, fontSize: 15, padding: 20 }}>{t('home.empty')}</AppText>
        ) : (
          history.slice(0, 2).map((item, i) => (
            <View key={item.id}>
              {i > 0 ? <Divider inset={16} /> : null}
              <CompactRow item={item} onPress={() => onOpenItem(item.id)} />
            </View>
          ))
        )}
      </Card>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  scroll: { paddingHorizontal: 24, paddingBottom: 32 },
  h1: { fontSize: 36, marginTop: 20 },
  hero: { alignItems: 'center', marginTop: 8, marginBottom: 18 },
  heroText: { alignItems: 'center', marginTop: 4, paddingHorizontal: 8 },
  flex: { flex: 1, minWidth: 0 },
  pending: { flexDirection: 'row', alignItems: 'center', gap: 12, padding: 16, marginTop: 20 },
  removeBtn: { minHeight: 40, paddingHorizontal: 16, borderRadius: 12, borderWidth: 1, alignItems: 'center', justifyContent: 'center' },
  recentHeader: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 32, marginBottom: 14 },
  seeAll: { minHeight: 44, justifyContent: 'center' },
});
