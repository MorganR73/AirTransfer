import React from 'react';
import { Alert, Image, Pressable, StyleSheet, View } from 'react-native';
import type { HistoryItem, Status } from '../native';
import { fileTone, formatProgress, formatSize, formatSpeed, shortWhen } from '../format';
import { AppText, Card, FileGlyph, Icon, ProgressRing, StatusMark, useApp } from './kit';

export function Thumb({ item, size }: { item: HistoryItem; size: number }) {
  const { p } = useApp();
  const tone = fileTone(item.name, item.mime, item.kind);
  if (item.kind === 'image' && item.uri && item.status === 'ok') {
    return (
      <Image
        source={{ uri: item.uri }}
        style={{ width: size, height: size, borderRadius: size * 0.28, backgroundColor: p.tile }}
        resizeMode="cover"
      />
    );
  }
  return <FileGlyph tone={tone} size={size} />;
}

/** Ukuran dan waktu: "2,4 MB · 16.24". */
function useMeta(item: HistoryItem) {
  const { t, lang } = useApp();
  const size = item.kind === 'link' ? t('history.link') : formatSize(item.size, lang);
  const when = shortWhen(item.time, lang, t('transfers.yesterday'));
  return [size, when].filter(Boolean).join(' · ');
}

/**
 * Satu baris riwayat dalam kartu kaca.
 * compact: untuk Beranda ("Dari X"); full: untuk tab Transfers ("Diterima dari X", "Gagal dikirim ke X", ...).
 */
export function TransferRow({
  item,
  variant,
  onOpen,
  onRemove,
}: {
  item: HistoryItem;
  variant: 'compact' | 'full';
  onOpen: () => void;
  onRemove: () => void;
}) {
  const { p, t } = useApp();
  const meta = useMeta(item);
  const incoming = item.dir !== 'out';
  const device = item.device ? item.device : variant === 'compact' ? t('history.unknownDevice') : t('transfers.deviceUnknown');

  let sub: string;
  let subColor = p.muted;
  if (variant === 'compact') {
    sub = incoming ? t('home.from', { d: device }) : t('home.to', { d: device });
  } else if (item.status === 'failed') {
    sub = incoming ? t('transfers.failedFrom', { d: device }) : t('transfers.failedTo', { d: device });
    subColor = p.danger;
  } else if (item.status === 'cancelled') {
    sub = incoming ? t('transfers.cancelledFrom', { d: device }) : t('transfers.cancelledTo', { d: device });
  } else {
    sub = incoming ? t('transfers.receivedFrom', { d: device }) : t('transfers.sentTo', { d: device });
  }

  const confirmRemove = () =>
    Alert.alert(t('history.deleteTitle'), t('history.deleteBody'), [
      { text: t('common.cancel'), style: 'cancel' },
      { text: t('common.delete'), style: 'destructive', onPress: onRemove },
    ]);

  return (
    <Pressable
      onPress={item.status === 'ok' ? onOpen : undefined}
      onLongPress={confirmRemove}
      delayLongPress={450}
      accessibilityRole="button"
      accessibilityLabel={item.name}
      accessibilityHint={t('common.delete')}
    >
      <Card style={styles.row}>
        <Thumb item={item} size={58} />
        <View style={styles.flex}>
          <AppText weight="medium" numberOfLines={1} style={{ color: p.text, fontSize: 17 }}>
            {item.name}
          </AppText>
          <AppText numberOfLines={1} style={{ color: subColor, fontSize: 14, marginTop: 3 }}>
            {sub}
          </AppText>
          <AppText numberOfLines={1} style={{ color: p.muted, fontSize: 13.5, marginTop: 2 }}>
            {meta}
          </AppText>
        </View>
        <StatusMark status={item.status} />
      </Card>
    </Pressable>
  );
}

/** Transfer berkas yang sedang berjalan, dengan cincin persen. */
export function LiveRow({ status, variant }: { status: Status; variant: 'compact' | 'full' }) {
  const { p, t, lang } = useApp();
  const total = status.xferTotal;
  const frac = total > 0 ? Math.max(0, Math.min(1, status.xferDone / total)) : 0;
  const pct = Math.round(frac * 100);
  const peer = status.xferPeer || (variant === 'compact' ? t('history.unknownDevice') : t('transfers.deviceUnknown'));
  const sub = status.xferOut ? t('home.to', { d: peer }) : t('home.from', { d: peer });
  const meta =
    variant === 'compact'
      ? [formatSize(total, lang), pct + '%'].filter(Boolean).join(' · ')
      : formatProgress(status.xferDone, total, lang) + ' · ' + formatSpeed(status.xferSpeed, lang);

  return (
    <Card style={styles.row}>
      <FileGlyph tone={fileTone(status.xferName, '', 'file')} size={58} />
      <View style={styles.flex}>
        <AppText weight="medium" numberOfLines={1} style={{ color: p.text, fontSize: 17 }}>
          {status.xferName}
        </AppText>
        <AppText numberOfLines={1} style={{ color: p.muted, fontSize: 14, marginTop: 3 }}>
          {sub}
        </AppText>
        <AppText numberOfLines={1} style={{ color: p.muted, fontSize: 13.5, marginTop: 2 }}>
          {meta}
        </AppText>
      </View>
      <ProgressRing size={56} thickness={5} progress={frac} color={p.accent} track={p.divider}>
        <AppText weight="medium" style={{ color: p.text, fontSize: 14 }}>
          {pct}%
        </AppText>
      </ProgressRing>
    </Card>
  );
}

/** Baris berkas untuk tab Files, dengan tombol tiga titik. */
export function FileRow({
  item,
  onOpen,
  onMenu,
}: {
  item: HistoryItem;
  onOpen: () => void;
  onMenu: () => void;
}) {
  const { p } = useApp();
  const meta = useMeta(item);
  return (
    <Pressable onPress={onOpen} accessibilityRole="button" accessibilityLabel={item.name}>
      <Card style={styles.row}>
        <Thumb item={item} size={58} />
        <View style={styles.flex}>
          <AppText weight="medium" numberOfLines={1} style={{ color: p.text, fontSize: 17 }}>
            {item.name}
          </AppText>
          <AppText numberOfLines={1} style={{ color: p.muted, fontSize: 14, marginTop: 4 }}>
            {meta}
          </AppText>
        </View>
        <Pressable onPress={onMenu} hitSlop={10} accessibilityRole="button" style={styles.more}>
          <Icon name="more" size={24} color={p.muted} />
        </Pressable>
      </Card>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, minWidth: 0 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 14, padding: 14 },
  more: { width: 40, height: 44, alignItems: 'center', justifyContent: 'center' },
});
