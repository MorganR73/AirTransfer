import React from 'react';
import { Alert, Image, Pressable, StyleSheet, View } from 'react-native';
import type { HistoryItem } from '../native';
import { fileTone, formatSize, formatWhen } from '../format';
import { AppText, Card, FileGlyph, OutlineButton, useApp } from './kit';

function useMeta(item: HistoryItem) {
  const { t, lang } = useApp();
  const device = item.device ? item.device : t('history.unknownDevice');
  const when = formatWhen(item.time, lang, t('history.today'), t('history.yesterday'));
  const size = item.kind === 'link' ? t('history.link') : formatSize(item.size, lang);
  return { device, when, size };
}

function Thumb({ item, size }: { item: HistoryItem; size: number }) {
  const { p } = useApp();
  const tone = fileTone(item.name, item.mime, item.kind);
  if (item.kind === 'image' && item.uri) {
    return (
      <Image
        source={{ uri: item.uri }}
        style={{ width: size, height: size, borderRadius: size * 0.22, backgroundColor: p.accentSoft }}
        resizeMode="cover"
      />
    );
  }
  return <FileGlyph tone={tone} size={size} />;
}

/** Baris ringkas untuk kartu "Transfer terbaru" di Beranda. */
export function CompactRow({ item, onPress }: { item: HistoryItem; onPress: () => void }) {
  const { p } = useApp();
  const { device, when, size } = useMeta(item);
  return (
    <Pressable
      onPress={onPress}
      android_ripple={{ color: p.accentSoft }}
      accessibilityRole="button"
      accessibilityLabel={item.name}
      style={styles.compact}
    >
      <Thumb item={item} size={40} />
      <View style={styles.flex}>
        <AppText weight="medium" numberOfLines={1} style={{ color: p.text, fontSize: 17 }}>
          {item.name}
        </AppText>
        <AppText numberOfLines={1} style={{ color: p.muted, fontSize: 14, marginTop: 2 }}>
          {device} · {when}
        </AppText>
      </View>
      <AppText style={{ color: p.muted, fontSize: 14 }}>{size}</AppText>
    </Pressable>
  );
}

/** Kartu penuh untuk halaman Riwayat. */
export function HistoryCard({
  item,
  onOpen,
  onRemove,
}: {
  item: HistoryItem;
  onOpen: () => void;
  onRemove: () => void;
}) {
  const { p, t } = useApp();
  const { device, when, size } = useMeta(item);

  const confirmRemove = () =>
    Alert.alert(t('history.deleteTitle'), t('history.deleteBody'), [
      { text: t('common.cancel'), style: 'cancel' },
      { text: t('common.delete'), style: 'destructive', onPress: onRemove },
    ]);

  return (
    <Pressable onLongPress={confirmRemove} delayLongPress={450} accessibilityHint={t('common.delete')}>
      <Card style={styles.card}>
        <Thumb item={item} size={44} />
        <View style={styles.flex}>
          <AppText weight="medium" numberOfLines={1} style={{ color: p.text, fontSize: 17 }}>
            {item.name}
          </AppText>
          <AppText numberOfLines={1} style={{ color: p.muted, fontSize: 15, marginTop: 2 }}>
            {device}
          </AppText>
          <View style={styles.metaRow}>
            <AppText numberOfLines={1} style={[styles.flex, { color: p.muted, fontSize: 13 }]}>
              {when}
            </AppText>
            <AppText style={{ color: p.text, fontSize: 14 }}>{size}</AppText>
          </View>
        </View>
        <OutlineButton label={t('history.open')} onPress={onOpen} accessibilityLabel={t('history.open') + ' ' + item.name} />
      </Card>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, minWidth: 0 },
  compact: { flexDirection: 'row', alignItems: 'center', gap: 14, paddingVertical: 14, paddingHorizontal: 16, minHeight: 68 },
  card: { flexDirection: 'row', alignItems: 'center', gap: 14, padding: 16 },
  metaRow: { flexDirection: 'row', alignItems: 'center', gap: 10, marginTop: 6 },
});
