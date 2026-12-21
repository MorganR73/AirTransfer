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
  // Cahaya di sekeliling kata status (hanya mode gelap).
  const glow =
    p.mode === 'dark'
      ? { textShadowColor: statusColor, textShadowOffset: { width: 0, height: 0 }, textShadowRadius: 10 }
      : null;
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
          <GestureFrame size={72} color={p.accent}>
            <Icon name="hand" size={36} color={p.accent} />
          </GestureFrame>
          <View style={[styles.vline, { backgroundColor: p.divider }]} />
          <Animated.View style={[styles.flex, { opacity: fade }]}>
            <AppText weight="medium" style={{ color: p.text, fontSize: 14.5 }}>
              {t('home.gesture')}
            </AppText>
            <View style={styles.statusRow}>
              <AppText
                weight="bold"
                numberOfLines={1}
                adjustsFontSizeToFit
                minimumFontScale={0.7}
                style={[{ color: statusColor, fontSize: 22, letterSpacing: 0.3, flexShrink: 1 }, glow]}
              >
                {on ? t('home.statusOn') : t('home.statusOff')}
              </AppText>
              <View style={[styles.dot, { backgroundColor: statusColor }]} />
            </View>
            <AppText style={{ color: p.muted, fontSize: 12, lineHeight: 17, marginTop: 3 }}>{desc}</AppText>
          </Animated.View>
          <View style={styles.chev}>
            <Icon name="chevron_right" size={20} color={p.muted} />
          </View>
        </Pressable>
        <PowerButton on={on} busy={busy} label={on ? t('home.btnOn') : t('home.btnOff')} onPress={onToggle} />
        {on && !status.cameraOn ? (
          <AppText style={{ color: p.accent, fontSize: 12, marginTop: 8, textAlign: 'center' }}>
            {t('home.cameraHint')}
          </AppText>
        ) : null}
      </Card>

      {/* Statistik */}
      <Card style={styles.stats}>
        <View style={styles.statCell}>
          <Icon name="database" size={26} color={p.accent} />
          <View style={styles.flex}>
            <AppText style={{ color: p.muted, fontSize: 11 }}>{t('home.total')}</AppText>
            <AppText weight="bold" style={{ color: p.text, fontSize: 16, marginTop: 1 }}>
              {formatSizeOrZero(status.totalBytes, lang)}
            </AppText>
          </View>
        </View>
        <View style={[styles.vline, { backgroundColor: p.divider, height: 38 }]} />
        <View style={styles.statCell}>
          <Icon name="bolt" size={24} color={p.accent} />
          <View style={styles.flex}>
            <AppText style={{ color: p.muted, fontSize: 11 }}>{t('home.best')}</AppText>
            <AppText weight="bold" style={{ color: p.text, fontSize: 16, marginTop: 1 }}>
              {formatSpeed(status.bestSpeed, lang)}
            </AppText>
          </View>
        </View>
      </Card>

      {hasPending ? (
        <Card style={styles.pending}>
          <IconTile icon={status.pendingLink ? 'link' : 'file'} color={p.accent} size={42} />
          <View style={styles.flex}>
            <AppText weight="medium" style={{ color: p.muted, fontSize: 10, letterSpacing: 0.8 }}>
              {t('home.pending').toUpperCase()}
            </AppText>
            <AppText weight="medium" numberOfLines={1} style={{ color: p.text, fontSize: 14, marginTop: 2 }}>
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
            <AppText style={{ color: p.muted, fontSize: 13.5 }}>{t('home.empty')}</AppText>
          </Card>
        ) : null}
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, minWidth: 0 },
  scroll: { paddingHorizontal: 16, paddingBottom: 20 },
  hero: { marginTop: 14, padding: 14, gap: 14 },
  heroTop: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  vline: { width: StyleSheet.hairlineWidth * 2, alignSelf: 'stretch' },
  statusRow: { flexDirection: 'row', alignItems: 'center', gap: 8, marginTop: 1 },
  dot: { width: 9, height: 9, borderRadius: 5 },
  chev: { alignSelf: 'flex-start' },
  stats: { marginTop: 12, paddingVertical: 14, paddingHorizontal: 14, flexDirection: 'row', alignItems: 'center', gap: 10 },
  statCell: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: 10, minWidth: 0 },
  pending: { marginTop: 12, flexDirection: 'row', alignItems: 'center', gap: 12, padding: 12 },
  list: { gap: 10 },
  empty: { padding: 16 },
});
