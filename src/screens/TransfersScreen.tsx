import React, { useMemo, useState } from 'react';
import { Alert, Pressable, ScrollView, StyleSheet, View } from 'react-native';
import type { HistoryItem, Status } from '../native';
import { dayKey, dayLabel, formatSize } from '../format';
import { AppText, Card, Icon, IconName, RoundButton, ScreenTitle, SectionHeader, glassShadow, useApp } from '../ui/kit';
import { LiveRow, TransferRow } from '../ui/Rows';

type Tab = 'all' | 'out' | 'in';

export function TransfersScreen({
  status,
  history,
  onOpenItem,
  onRemoveItem,
  onClear,
}: {
  status: Status;
  history: HistoryItem[];
  onOpenItem: (id: string) => void;
  onRemoveItem: (id: string) => void;
  onClear: () => void;
}) {
  const { p, t, lang } = useApp();
  const [tab, setTab] = useState<Tab>('all');

  const sum = useMemo(() => {
    const acc = { inN: 0, inB: 0, outN: 0, outB: 0 };
    for (const i of history) {
      if (i.kind === 'link' || i.status !== 'ok') {
        continue;
      }
      if (i.dir === 'out') {
        acc.outN += 1;
        acc.outB += i.size;
      } else {
        acc.inN += 1;
        acc.inB += i.size;
      }
    }
    return acc;
  }, [history]);

  const groups = useMemo(() => {
    const list = history.filter(i => tab === 'all' || (tab === 'out' ? i.dir === 'out' : i.dir !== 'out'));
    const out: { key: string; label: string; items: HistoryItem[] }[] = [];
    for (const item of list) {
      const key = dayKey(item.time);
      let g = out.find(x => x.key === key);
      if (!g) {
        g = { key, label: dayLabel(item.time, lang, t('transfers.today'), t('transfers.yesterday')), items: [] };
        out.push(g);
      }
      g.items.push(item);
    }
    return out;
  }, [history, tab, lang, t]);

  const liveVisible = status.xferActive && (tab === 'all' || (tab === 'out' ? status.xferOut : !status.xferOut));

  const confirmClear = () =>
    Alert.alert(t('transfers.clearTitle'), t('transfers.clearBody'), [
      { text: t('common.cancel'), style: 'cancel' },
      { text: t('common.delete'), style: 'destructive', onPress: onClear },
    ]);

  const tabs: { id: Tab; label: string }[] = [
    { id: 'all', label: t('transfers.all') },
    { id: 'out', label: t('transfers.sent') },
    { id: 'in', label: t('transfers.received') },
  ];

  const summary = (icon: IconName, label: string, n: number, bytes: number) => (
    <Card style={styles.sumCard}>
      <View style={[styles.sumIcon, { borderColor: p.btnBorderOn }]}>
        <Icon name={icon} size={16} color={p.accent} />
      </View>
      <View style={styles.flex}>
        <AppText style={{ color: p.muted, fontSize: 11 }}>{label}</AppText>
        <AppText weight="bold" style={{ color: p.text, fontSize: 15, marginTop: 1 }}>
          {t('transfers.filesN', { n })}
        </AppText>
        <AppText style={{ color: p.muted, fontSize: 11 }}>{formatSize(bytes, lang) || '0 MB'}</AppText>
      </View>
    </Card>
  );

  return (
    <ScrollView contentContainerStyle={styles.scroll} showsVerticalScrollIndicator={false}>
      <ScreenTitle
        title={t('transfers.title')}
        sub={t('transfers.sub')}
        right={
          history.length > 0 ? (
            <RoundButton icon="trash" onPress={confirmClear} label={t('transfers.clearTitle')} color={p.danger} />
          ) : undefined
        }
      />

      <View style={[styles.seg, { backgroundColor: p.segBg, borderColor: p.border }, glassShadow(p)]}>
        {tabs.map(x => {
          const active = tab === x.id;
          return (
            <Pressable
              key={x.id}
              onPress={() => setTab(x.id)}
              accessibilityRole="tab"
              accessibilityState={{ selected: active }}
              style={[styles.segItem, active ? { backgroundColor: p.chipActive } : null]}
            >
              <AppText weight="medium" style={{ color: active ? p.onChipActive : p.text, fontSize: 13.5 }}>
                {x.label}
              </AppText>
            </Pressable>
          );
        })}
      </View>

      <View style={styles.sumRow}>
        {summary('arrow_down', t('transfers.received'), sum.inN, sum.inB)}
        {summary('arrow_up', t('transfers.sent'), sum.outN, sum.outB)}
      </View>

      {liveVisible ? (
        <>
          <SectionHeader title={t('transfers.ongoing')} />
          <LiveRow status={status} variant="full" />
        </>
      ) : null}

      {groups.length === 0 && !liveVisible ? (
        <Card style={styles.empty}>
          <AppText style={{ color: p.muted, fontSize: 13.5 }}>{t('transfers.empty')}</AppText>
        </Card>
      ) : null}

      {groups.map(g => (
        <View key={g.key}>
          <SectionHeader title={g.label} />
          <View style={styles.list}>
            {g.items.map(item => (
              <TransferRow
                key={item.id}
                item={item}
                variant="full"
                onOpen={() => onOpenItem(item.id)}
                onRemove={() => onRemoveItem(item.id)}
              />
            ))}
          </View>
        </View>
      ))}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, minWidth: 0 },
  scroll: { paddingHorizontal: 16, paddingBottom: 20 },
  seg: { marginTop: 14, height: 42, borderRadius: 21, borderWidth: 1, padding: 4, flexDirection: 'row' },
  segItem: { flex: 1, borderRadius: 17, alignItems: 'center', justifyContent: 'center' },
  sumRow: { flexDirection: 'row', gap: 10, marginTop: 12 },
  sumCard: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: 10, padding: 12 },
  sumIcon: { width: 32, height: 32, borderRadius: 11, borderWidth: 1.5, alignItems: 'center', justifyContent: 'center' },
  list: { gap: 10 },
  empty: { marginTop: 16, padding: 16 },
});
