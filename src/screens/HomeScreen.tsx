import React, { useEffect, useRef } from 'react';
import { Animated, Pressable, ScrollView, StyleSheet, View } from 'react-native';
import type { HistoryItem, Status } from '../native';
import { AppHeader, AppText, Card, GestureFrame, Icon, IconTile, OutlineButton, SectionHeader, useApp } from '../ui/kit';
import { PowerButton } from '../ui/PowerButton';
import { LiveRow, TransferRow } from '../ui/Rows';
import { formatSizeOrZero, formatSpeed } from '../format';

export function HomeScreen({
  status,
  history,
  busy,
  onToggle,
  onSeeAll,
  onSettings,
  onDevices,
  onOpenItem,
  onRemoveItem,
  onClearPending,
}: {
  status: Status;
  history: HistoryItem[];
  busy: boolean;
  onToggle: () => void;
  onSeeAll: () => void;
  onSettings: () => void;
  onDevices: () => void;
  onOpenItem: (id: string) => void;
  onRemoveItem: (id: string) => void;
  onClearPending: () => void;
}) {
  const { p, t, lang } = useApp();
  const on = status.running;

  // Kata status memudar masuk setiap kali berganti.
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

  const statusColor = on ? p.ok : p.danger;
  const desc = on ? (busyText ?? t('home.descOn')) : t('home.descOff');

  const pendingLabel = status.pendingLink
    ? status.pendingLink
    : status.pendingFileCount > 1
      ? t('home.pendingFiles', { n: status.pendingFileCount })
      : (status.pendingFileName ?? '');
  const hasPending = !!status.pendingLink || status.pendingFileCount > 0;

  const recent = history.slice(0, status.xferActive ? 1 : 2);

  return (
    <ScrollView contentContainerStyle={styles.scroll} showsVerticalScrollIndicator={false}>
      <AppHeader onSettings={onSettings} />

      {/* Kartu Gesture Transfer */}
      <Card style={styles.hero}>
        <Pressable onPress={onDevices} accessibilityRole="button" accessibilityLabel={t('nav.devices')} style={styles.heroTop}>
          <GestureFrame size={86} color={p.accent}>
            <Icon name="hand" size={46} color={p.accent} />
          </GestureFrame>
          <View style={[styles.vline, { backgroundColor: p.divider }]} />
          <Animated.View style={[styles.flex, { opacity: fade }]}>
            <AppText weight="medium" style={{ color: p.text, fontSize: 19 }}>
              {t('home.gesture')}
            </AppText>
            <View style={styles.statusRow}>
              <AppText weight="bold" style={{ color: statusColor, fontSize: 38, letterSpacing: 0.4 }}>
                {on ? t('home.statusOn') : t('home.statusOff')}
              </AppText>
              <View style={[styles.dot, { backgroundColor: statusColor }]} />
            </View>
            <AppText style={{ color: p.muted, fontSize: 14.5, lineHeight: 21, marginTop: 4 }}>{desc}</AppText>
          </Animated.View>
          <View style={styles.chev}>
            <Icon name="chevron_right" size={24} color={p.muted} />
          </View>
        </Pressable>
        <PowerButton on={on} busy={busy} label={on ? t('home.btnOn') : t('home.btnOff')} onPress={onToggle} />
        {on && !status.cameraOn ? (
          <AppText style={{ color: p.accent, fontSize: 14, marginTop: 12, textAlign: 'center' }}>
            {t('home.cameraHint')}
          </AppText>
        ) : null}
      </Card>

      {/* Statistik */}
      <Card style={styles.stats}>
        <View style={styles.statCell}>
          <Icon name="database" size={38} color={p.accent} />
          <View style={styles.flex}>
            <AppText style={{ color: p.muted, fontSize: 14 }}>{t('home.total')}</AppText>
            <AppText weight="bold" style={{ color: p.text, fontSize: 22, marginTop: 2 }}>
              {formatSizeOrZero(status.totalBytes, lang)}
            </AppText>
          </View>
        </View>
        <View style={[styles.vline, { backgroundColor: p.divider, height: 46 }]} />
        <View style={styles.statCell}>
          <Icon name="bolt" size={36} color={p.accent} />
          <View style={styles.flex}>
            <AppText style={{ color: p.muted, fontSize: 14 }}>{t('home.best')}</AppText>
            <AppText weight="bold" style={{ color: p.text, fontSize: 22, marginTop: 2 }}>
              {formatSpeed(status.bestSpeed, lang)}
            </AppText>
          </View>
        </View>
      </Card>

      {hasPending ? (
        <Card style={styles.pending}>
          <IconTile icon={status.pendingLink ? 'link' : 'file'} color={p.accent} size={50} />
          <View style={styles.flex}>
            <AppText weight="medium" style={{ color: p.muted, fontSize: 12, letterSpacing: 0.8 }}>
              {t('home.pending').toUpperCase()}
            </AppText>
            <AppText weight="medium" numberOfLines={1} style={{ color: p.text, fontSize: 16, marginTop: 3 }}>
              {pendingLabel}
            </AppText>
          </View>
          <OutlineButton label={t('home.remove')} onPress={onClearPending} />
        </Card>
      ) : null}

      {/* Transfer terbaru */}
      <SectionHeader title={t('home.recentTitle')} action={t('home.seeAll')} onAction={onSeeAll} />
      <View style={styles.list}>
        {status.xferActive ? <LiveRow status={status} variant="compact" /> : null}
        {recent.map(item => (
          <TransferRow
            key={item.id}
            item={item}
            variant="compact"
            onOpen={() => onOpenItem(item.id)}
            onRemove={() => onRemoveItem(item.id)}
          />
        ))}
        {!status.xferActive && recent.length === 0 ? (
          <Card style={styles.empty}>
            <AppText style={{ color: p.muted, fontSize: 15.5 }}>{t('home.empty')}</AppText>
          </Card>
        ) : null}
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, minWidth: 0 },
  scroll: { paddingHorizontal: 20, paddingBottom: 24 },
  hero: { marginTop: 22, padding: 18, gap: 18 },
  heroTop: { flexDirection: 'row', alignItems: 'center', gap: 14 },
  vline: { width: StyleSheet.hairlineWidth * 2, alignSelf: 'stretch' },
  statusRow: { flexDirection: 'row', alignItems: 'center', gap: 10, marginTop: 2 },
  dot: { width: 13, height: 13, borderRadius: 7 },
  chev: { alignSelf: 'flex-start' },
  stats: { marginTop: 16, paddingVertical: 20, paddingHorizontal: 18, flexDirection: 'row', alignItems: 'center', gap: 14 },
  statCell: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: 12, minWidth: 0 },
  pending: { marginTop: 16, flexDirection: 'row', alignItems: 'center', gap: 14, padding: 14 },
  list: { gap: 12 },
  empty: { padding: 20 },
});
