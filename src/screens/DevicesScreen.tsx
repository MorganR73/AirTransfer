import React from 'react';
import { Alert, Pressable, ScrollView, StyleSheet, View } from 'react-native';
import type { Status } from '../native';
import {
  AppText,
  Card,
  GestureFrame,
  Icon,
  IconTile,
  Pill,
  RoundButton,
  ScreenTitle,
  SectionHeader,
  glassShadow,
  useApp,
} from '../ui/kit';
import { formatSize } from '../format';
import type { Key } from '../i18n';

const RADIOS: { id: string; label: Key }[] = [
  { id: 'bluetooth', label: 'radio.bluetooth' },
  { id: 'wifi', label: 'radio.wifi' },
  { id: 'location', label: 'radio.location' },
];

export function DevicesScreen({
  status,
  busy,
  onToggle,
}: {
  status: Status;
  busy: boolean;
  onToggle: () => void;
}) {
  const { p, t, lang } = useApp();
  const on = status.running;
  const color = on ? p.ok : p.danger;

  const help = () => Alert.alert(t('devices.helpTitle'), t('devices.helpBody'), [{ text: t('devices.helpOk') }]);

  const busyChip = status.xferActive
    ? status.xferOut
      ? t('devices.chipSending')
      : t('devices.chipReceiving')
    : t('devices.connected');
  const chipColor = status.xferActive ? p.accent : p.ok;
  const chipFill = status.xferActive ? p.accentSoft : p.okSoft;

  return (
    <ScrollView contentContainerStyle={styles.scroll} showsVerticalScrollIndicator={false}>
      <ScreenTitle
        title={t('devices.title')}
        sub={t('devices.sub')}
        right={<RoundButton icon="plus" onPress={help} label={t('devices.helpTitle')} color={p.accent} />}
      />

      {/* Perangkat ini */}
      <Card style={styles.hero}>
        <View style={styles.heroTop}>
          <GestureFrame size={84} color={p.accent}>
            <Icon name="devices" size={44} color={p.accent} />
          </GestureFrame>
          <View style={[styles.vline, { backgroundColor: p.divider }]} />
          <View style={styles.flex}>
            <AppText weight="medium" style={{ color: p.text, fontSize: 19 }}>
              {t('devices.thisDevice')}
            </AppText>
            <View style={styles.statusRow}>
              <AppText weight="bold" style={{ color, fontSize: 32, letterSpacing: 0.3 }}>
                {on ? t('devices.visible') : t('devices.hidden')}
              </AppText>
              <View style={[styles.dot, { backgroundColor: color }]} />
            </View>
            <AppText style={{ color: p.muted, fontSize: 14.5, lineHeight: 21, marginTop: 4 }}>
              {on ? t('devices.visibleSub') : t('devices.hiddenSub')}
            </AppText>
          </View>
        </View>
        {status.deviceName ? (
          <AppText numberOfLines={1} style={{ color: p.muted, fontSize: 14, textAlign: 'center' }}>
            {status.deviceName}
          </AppText>
        ) : null}
        <Pressable
          onPress={onToggle}
          disabled={busy}
          accessibilityRole="button"
          accessibilityLabel={on ? t('devices.turnOff') : t('devices.turnOn')}
          style={({ pressed }) => [
            styles.action,
            glassShadow(p),
            { borderColor: p.btnBorderOn, backgroundColor: pressed ? p.accentSoft : p.btnFill, opacity: busy ? 0.7 : 1 },
          ]}
        >
          <Icon name="power" size={24} color={p.accent} />
          <AppText weight="medium" style={{ color: p.text, fontSize: 18 }}>
            {on ? t('devices.turnOff') : t('devices.turnOn')}
          </AppText>
        </Pressable>
      </Card>

      {/* Terhubung */}
      <SectionHeader title={t('devices.connected')} action={t('devices.count', { n: status.peers.length })} />
      {status.peers.length === 0 ? (
        <Card style={styles.pad}>
          <AppText style={{ color: p.muted, fontSize: 15, lineHeight: 22 }}>{t('devices.none')}</AppText>
        </Card>
      ) : (
        <View style={styles.list}>
          {status.peers.map((name, i) => (
            <Card key={name + i} style={styles.peer}>
              <IconTile icon="devices" color={p.accent} size={50} />
              <View style={styles.flex}>
                <AppText weight="medium" numberOfLines={1} style={{ color: p.text, fontSize: 17 }}>
                  {name}
                </AppText>
                <AppText numberOfLines={1} style={{ color: p.muted, fontSize: 14, marginTop: 3 }}>
                  {status.xferActive && status.xferName
                    ? status.xferName + (status.xferTotal > 0 ? ' · ' + formatSize(status.xferTotal, lang) : '')
                    : t('devices.visibleSub')}
                </AppText>
              </View>
              <Pill label={busyChip} color={chipColor} fill={chipFill} />
            </Card>
          ))}
        </View>
      )}

      {/* Status radio */}
      <SectionHeader title={t('devices.radios')} />
      <Card>
        {RADIOS.map((r, i) => {
          const off = status.radiosOff.includes(r.id);
          return (
            <View key={r.id}>
              {i > 0 ? <View style={[styles.hline, { backgroundColor: p.divider }]} /> : null}
              <View style={styles.radioRow}>
                <AppText weight="medium" style={{ color: p.text, fontSize: 17 }}>
                  {t(r.label)}
                </AppText>
                <Pill
                  label={off ? t('devices.off') : t('devices.on')}
                  color={off ? p.danger : p.ok}
                  fill={off ? p.dangerSoft : p.okSoft}
                />
              </View>
            </View>
          );
        })}
      </Card>

      <Card style={styles.tip}>
        <Icon name="bulb" size={26} color={p.accent} />
        <AppText style={[styles.flex, { color: p.muted, fontSize: 14.5, lineHeight: 21 }]}>{t('devices.tip')}</AppText>
      </Card>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, minWidth: 0 },
  scroll: { paddingHorizontal: 20, paddingBottom: 24 },
  hero: { marginTop: 20, padding: 18, gap: 14 },
  heroTop: { flexDirection: 'row', alignItems: 'center', gap: 14 },
  vline: { width: StyleSheet.hairlineWidth * 2, alignSelf: 'stretch' },
  hline: { height: StyleSheet.hairlineWidth * 2, marginHorizontal: 18 },
  statusRow: { flexDirection: 'row', alignItems: 'center', gap: 10, marginTop: 2 },
  dot: { width: 12, height: 12, borderRadius: 6 },
  action: { minHeight: 58, borderRadius: 29, borderWidth: 1.5, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 12 },
  list: { gap: 12 },
  pad: { padding: 18 },
  peer: { flexDirection: 'row', alignItems: 'center', gap: 14, padding: 14 },
  radioRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingVertical: 16, paddingHorizontal: 18 },
  tip: { marginTop: 18, flexDirection: 'row', alignItems: 'center', gap: 14, padding: 16 },
});
