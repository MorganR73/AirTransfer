
import React, { useEffect, useRef } from 'react';
import {
  Animated,
  Easing,
  Pressable,
  ScrollView,
  StyleSheet,
  View,
} from 'react-native';

import type { HistoryItem, Status } from '../native';
import {
  AppText,
  Card,
  GestureFrame,
  Icon,
  IconTile,
  OutlineButton,
  SectionHeader,
  useApp,
} from '../ui/kit';
import { PowerButton } from '../ui/PowerButton';
import { LiveRow, TransferRow } from '../ui/Rows';
import { formatSizeOrZero, formatSpeed } from '../format';

export function HomeScreen({
  status,
  history,
  busy,
  onToggle,
  onSeeAll,
  onOpenItem,
  onRemoveItem,
  onClearPending,
}: {
  status: Status;
  history: HistoryItem[];
  busy: boolean;
  onToggle: () => void;
  onSeeAll: () => void;
  onOpenItem: (id: string) => void;
  onRemoveItem: (id: string) => void;
  onClearPending: () => void;
}) {
  const { p, t, lang } = useApp();

  const on = status.running;

  const fade = useRef(new Animated.Value(1)).current;
  const pulse = useRef(new Animated.Value(1)).current;
  const statPop = useRef(new Animated.Value(1)).current;

  useEffect(() => {
    fade.setValue(0.72);

    Animated.spring(fade, {
      toValue: 1,
      friction: 9,
      tension: 90,
      useNativeDriver: true,
    }).start();
  }, [on, status.state, fade]);

  useEffect(() => {
    if (!on) {
      pulse.stopAnimation();
      pulse.setValue(1);
      return;
    }

    const animation = Animated.loop(
      Animated.sequence([
        Animated.timing(pulse, {
          toValue: 0.45,
          duration: 850,
          easing: Easing.inOut(Easing.quad),
          useNativeDriver: true,
        }),
        Animated.timing(pulse, {
          toValue: 1,
          duration: 850,
          easing: Easing.inOut(Easing.quad),
          useNativeDriver: true,
        }),
      ]),
    );

    animation.start();

    return () => animation.stop();
  }, [on, pulse]);

  useEffect(() => {
    statPop.setValue(0.96);

    Animated.spring(statPop, {
      toValue: 1,
      friction: 7,
      tension: 110,
      useNativeDriver: true,
    }).start();
  }, [status.totalBytes, status.bestSpeed, statPop]);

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

  const hasPending =
    !!status.pendingLink || status.pendingFileCount > 0;

  const recent = history.slice(0, status.xferActive ? 1 : 2);

  return (
    <ScrollView
      contentContainerStyle={styles.scroll}
      showsVerticalScrollIndicator={false}
    >
      <View style={styles.topSpace} />

      {/* Intro */}
      <View style={styles.intro}>
        <View style={styles.introCopy}>
          <AppText
            weight="bold"
            style={{
              color: p.text,
              fontSize: 25,
              letterSpacing: -0.7,
            }}
          >
            {lang === 'id'
              ? 'Transfer lebih mudah.'
              : 'File sharing, simplified.'}
          </AppText>

          <AppText
            style={{
              color: p.muted,
              fontSize: 13,
              marginTop: 5,
            }}
          >
            {lang === 'id'
              ? 'Kirim dan terima file tanpa sentuhan.'
              : 'Send and receive files without touch.'}
          </AppText>
        </View>

        <View
          style={[
            styles.liveTag,
            {
              backgroundColor: on ? p.okSoft : p.dangerSoft,
            },
          ]}
        >
          <Animated.View
            style={[
              styles.liveDot,
              {
                backgroundColor: statusColor,
                opacity: on ? pulse : 1,
              },
            ]}
          />
        </View>
      </View>

      {/* Gesture Transfer */}
      <Animated.View
        style={{
          opacity: fade,
          transform: [
            {
              translateY: fade.interpolate({
                inputRange: [0.72, 1],
                outputRange: [8, 0],
              }),
            },
          ],
        }}
      >
        <Card style={styles.hero} glow={false}>
          <View style={styles.heroTop}>
            <View
              style={[
                styles.gestureIcon,
                { backgroundColor: p.accentSoft },
              ]}
            >
              <GestureFrame size={76} color={p.accent}>
                <Icon name="hand" size={39} color={p.accent} />
              </GestureFrame>
            </View>

            <View style={styles.heroCopy}>
              <AppText
                weight="medium"
                style={{
                  color: p.muted,
                  fontSize: 12,
                  letterSpacing: 0.35,
                }}
              >
                {t('home.gesture').toUpperCase()}
              </AppText>

              <View style={styles.statusRow}>
                <AppText
                  weight="bold"
                  numberOfLines={1}
                  adjustsFontSizeToFit
                  minimumFontScale={0.75}
                  style={{
                    color: statusColor,
                    fontSize: 25,
                    letterSpacing: -0.7,
                  }}
                >
                  {on ? t('home.statusOn') : t('home.statusOff')}
                </AppText>

                <Animated.View
                  style={[
                    styles.statusDot,
                    {
                      backgroundColor: statusColor,
                      opacity: on ? pulse : 1,
                    },
                  ]}
                />
              </View>

              <AppText
                style={{
                  color: p.muted,
                  fontSize: 12.5,
                  lineHeight: 18,
                  marginTop: 5,
                }}
                numberOfLines={2}
              >
                {desc}
              </AppText>
            </View>
          </View>

          <View
            style={[
              styles.heroDivider,
              { backgroundColor: p.divider },
            ]}
          />

          <PowerButton
            on={on}
            busy={busy}
            label={on ? t('home.btnOn') : t('home.btnOff')}
            onPress={onToggle}
          />

          {on && !status.cameraOn ? (
            <AppText
              style={{
                color: p.accent,
                fontSize: 11.5,
                marginTop: 8,
                textAlign: 'center',
              }}
            >
              {t('home.cameraHint')}
            </AppText>
          ) : null}
        </Card>
      </Animated.View>

      {/* Statistics */}
      <View style={styles.statsRow}>
        <Animated.View
          style={[
            styles.statWrap,
            { transform: [{ scale: statPop }] },
          ]}
        >
          <Card style={styles.statCard} glow={false}>
            <View
              style={[
                styles.statIcon,
                { backgroundColor: p.accentSoft },
              ]}
            >
              <Icon name="database" size={21} color={p.accent} />
            </View>

            <AppText
              weight="medium"
              style={{
                color: p.muted,
                fontSize: 14,
                marginTop: 12,
              }}
            >
              {t('home.total')}
            </AppText>

            <AppText
              weight="bold"
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.9}
              style={{
                color: p.text,
                fontSize: 25,
                marginTop: 5,
              }}
            >
              {formatSizeOrZero(status.totalBytes, lang)}
            </AppText>
          </Card>
        </Animated.View>

        <Animated.View
          style={[
            styles.statWrap,
            { transform: [{ scale: statPop }] },
          ]}
        >
          <Card style={styles.statCard} glow={false}>
            <View
              style={[
                styles.statIcon,
                { backgroundColor: p.accentSoft },
              ]}
            >
              <Icon name="bolt" size={21} color={p.accent} />
            </View>

            <AppText
              weight="medium"
              style={{
                color: p.muted,
                fontSize: 14,
                marginTop: 12,
              }}
            >
              {t('home.best')}
            </AppText>

            <AppText
              weight="bold"
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.9}
              style={{
                color: p.text,
                fontSize: 25,
                marginTop: 5,
              }}
            >
              {formatSpeed(status.bestSpeed, lang)}
            </AppText>
          </Card>
        </Animated.View>
      </View>

      {/* Pending transfer */}
      {hasPending ? (
        <Card style={styles.pending} glow={false}>
          <IconTile
            icon={status.pendingLink ? 'link' : 'file'}
            color={p.accent}
            size={42}
          />

          <View style={styles.flex}>
            <AppText
              weight="medium"
              style={{
                color: p.muted,
                fontSize: 10,
                letterSpacing: 0.8,
              }}
            >
              {t('home.pending').toUpperCase()}
            </AppText>

            <AppText
              weight="medium"
              numberOfLines={1}
              style={{
                color: p.text,
                fontSize: 14,
                marginTop: 2,
              }}
            >
              {pendingLabel}
            </AppText>
          </View>

          <OutlineButton
            label={t('home.remove')}
            onPress={onClearPending}
          />
        </Card>
      ) : null}

      {/* Recent transfers */}
      <SectionHeader
        title={t('home.recentTitle')}
        action={t('home.seeAll')}
        onAction={onSeeAll}
      />

      <View style={styles.list}>
        {status.xferActive ? (
          <LiveRow status={status} variant="compact" />
        ) : null}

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
          <Card style={styles.empty} glow={false}>
            <View
              style={[
                styles.emptyIcon,
                { backgroundColor: p.accentSoft },
              ]}
            >
              <Icon name="history" size={22} color={p.accent} />
            </View>

            <AppText
              style={{
                color: p.muted,
                fontSize: 13.5,
                marginTop: 10,
              }}
            >
              {t('home.empty')}
            </AppText>
          </Card>
        ) : null}
      </View>

      <View style={{ height: 10 }} />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  flex: {
    flex: 1,
    minWidth: 0,
  },

  scroll: {
    paddingHorizontal: 18,
    paddingBottom: 18,
  },

  topSpace: {
    height: 17,
  },

  intro: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 18,
    gap: 10,
  },

  introCopy: {
    flex: 1,
    minWidth: 0,
  },

  liveTag: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 10,
    paddingVertical: 7,
    borderRadius: 20,
  },

  liveDot: {
    width: 6,
    height: 6,
    borderRadius: 3,
  },

  hero: {
    marginTop: 0,
    padding: 16,
    borderRadius: 22,
    gap: 14,
  },

  heroTop: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 13,
  },

  gestureIcon: {
    width: 88,
    height: 88,
    borderRadius: 20,
    alignItems: 'center',
    justifyContent: 'center',
  },

  heroCopy: {
    flex: 1,
    minWidth: 0,
  },

  statusRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    marginTop: 3,
  },

  statusDot: {
    width: 8,
    height: 8,
    borderRadius: 4,
  },

  heroDivider: {
    height: StyleSheet.hairlineWidth,
    marginVertical: 1,
  },

  statsRow: {
    flexDirection: 'row',
    gap: 11,
    marginTop: 13,
  },

  statWrap: {
    flex: 1,
    minWidth: 0,
  },

  statCard: {
    padding: 14,
    borderRadius: 18,
    minHeight: 119,
    alignItems: 'flex-start',
  },

  statIcon: {
    width: 36,
    height: 36,
    borderRadius: 11,
    alignItems: 'center',
    justifyContent: 'center',
  },

  pending: {
    marginTop: 13,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    padding: 12,
    borderRadius: 16,
  },

  list: {
    gap: 8,
  },

  empty: {
    padding: 20,
    alignItems: 'center',
    borderRadius: 18,
  },

  emptyIcon: {
    width: 42,
    height: 42,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
