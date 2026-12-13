import React, { useEffect, useRef, useState } from 'react';
import { Animated, Easing, Modal, Pressable, ScrollView, StyleSheet, View } from 'react-native';
import type { Lang } from '../i18n';
import type { Mode } from '../theme';
import { AppText, Card, Divider, Icon, IconName, useApp } from '../ui/kit';

const APP_VERSION = '1.0.0';
const SEG_W = 64;

function Row({
  icon,
  title,
  sub,
  right,
  onPress,
  chevron,
}: {
  icon: IconName;
  title: string;
  sub?: string;
  right?: React.ReactNode;
  onPress?: () => void;
  chevron?: boolean;
}) {
  const { p } = useApp();
  const body = (
    <View style={styles.row}>
      <Icon name={icon} size={26} color={p.accent} />
      <View style={styles.flex}>
        <AppText weight="medium" style={{ color: p.text, fontSize: 17 }}>
          {title}
        </AppText>
        {sub ? (
          <AppText style={{ color: p.muted, fontSize: 14, marginTop: 3, lineHeight: 20 }}>{sub}</AppText>
        ) : null}
      </View>
      {right}
      {chevron ? <Icon name="chevron_right" size={22} color={p.muted} /> : null}
    </View>
  );
  if (!onPress) {
    return body;
  }
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityLabel={title}
      android_ripple={{ color: p.accentSoft }}
    >
      {body}
    </Pressable>
  );
}

function Segmented({
  value,
  onChange,
}: {
  value: Mode;
  onChange: (m: Mode) => void;
}) {
  const { p, t } = useApp();
  const x = useRef(new Animated.Value(value === 'light' ? 0 : 1)).current;

  useEffect(() => {
    Animated.timing(x, {
      toValue: value === 'light' ? 0 : 1,
      duration: 220,
      easing: Easing.out(Easing.cubic),
      useNativeDriver: true,
    }).start();
  }, [value, x]);

  const seg = (m: Mode, label: string) => (
    <Pressable
      key={m}
      onPress={() => onChange(m)}
      accessibilityRole="radio"
      accessibilityState={{ selected: value === m }}
      style={styles.seg}
    >
      <AppText weight={value === m ? 'medium' : 'regular'} style={{ color: value === m ? p.text : p.muted, fontSize: 15 }}>
        {label}
      </AppText>
    </Pressable>
  );

  return (
    <View style={[styles.segWrap, { backgroundColor: p.segBg }]}>
      <Animated.View
        style={[
          styles.segPill,
          {
            backgroundColor: p.segActive,
            borderColor: p.segActiveBorder,
            transform: [{ translateX: x.interpolate({ inputRange: [0, 1], outputRange: [0, SEG_W] }) }],
          },
        ]}
      />
      {seg('light', t('settings.light'))}
      {seg('dark', t('settings.dark'))}
    </View>
  );
}

export function SettingsScreen({
  mode,
  lang,
  folderLabel,
  customFolder,
  onBack,
  onLanguage,
  onTheme,
  onPickFolder,
  onResetFolder,
  onFeedback,
}: {
  mode: Mode;
  lang: Lang;
  folderLabel: string;
  customFolder: boolean;
  onBack: () => void;
  onLanguage: (l: Lang) => void;
  onTheme: (m: Mode) => void;
  onPickFolder: () => void;
  onResetFolder: () => void;
  onFeedback: () => void;
}) {
  const { p, t } = useApp();
  const [langOpen, setLangOpen] = useState(false);

  return (
    <View style={styles.flex}>
      <View style={styles.topBar}>
        <Pressable
          onPress={onBack}
          hitSlop={10}
          accessibilityRole="button"
          accessibilityLabel={t('settings.back')}
          style={styles.back}
        >
          <Icon name="chevron_left" size={26} color={p.accent} />
          <AppText weight="medium" style={{ color: p.accent, fontSize: 17 }}>
            {t('settings.back')}
          </AppText>
        </Pressable>
        <AppText weight="medium" style={[styles.topTitle, { color: p.text }]}>
          {t('settings.title')}
        </AppText>
        <View style={styles.back} />
      </View>

      <ScrollView contentContainerStyle={styles.scroll} showsVerticalScrollIndicator={false}>
        <AppText weight="bold" accessibilityRole="header" style={{ color: p.text, fontSize: 36 }}>
          {t('settings.title')}
        </AppText>
        <AppText style={{ color: p.muted, fontSize: 16, marginTop: 8 }}>{t('settings.sub')}</AppText>

        <AppText weight="medium" style={[styles.section, { color: p.text }]}>
          {t('settings.prefs')}
        </AppText>
        <Card>
          <Row
            icon="globe"
            title={t('settings.language')}
            sub={t('settings.languageSub')}
            right={
              <Pressable
                onPress={() => setLangOpen(true)}
                accessibilityRole="button"
                accessibilityLabel={t('settings.language')}
                style={[styles.dropdown, { borderColor: p.btnBorder, backgroundColor: p.btnFill }]}
              >
                <AppText style={{ color: p.text, fontSize: 16 }}>{t(lang === 'id' ? 'lang.id' : 'lang.en')}</AppText>
                <Icon name="chevron_down" size={20} color={p.text} />
              </Pressable>
            }
          />
          <Divider inset={16} />
          <Row icon="folder" title={t('settings.folder')} sub={folderLabel} chevron onPress={onPickFolder} />
          {customFolder ? (
            <>
              <Divider inset={16} />
              <Pressable
                onPress={onResetFolder}
                accessibilityRole="button"
                android_ripple={{ color: p.accentSoft }}
                style={styles.resetRow}
              >
                <AppText weight="medium" style={{ color: p.accent, fontSize: 15 }}>
                  {t('settings.folderReset')}
                </AppText>
              </Pressable>
            </>
          ) : null}
        </Card>

        <Card style={{ marginTop: 18 }}>
          <Row
            icon="theme"
            title={t('settings.theme')}
            sub={t('settings.themeSub')}
            right={<Segmented value={mode} onChange={onTheme} />}
          />
        </Card>

        <AppText weight="medium" style={[styles.section, { color: p.text }]}>
          {t('settings.support')}
        </AppText>
        <Card>
          <Row icon="message" title={t('settings.feedback')} sub={t('settings.feedbackSub')} chevron onPress={onFeedback} />
        </Card>

        <AppText weight="medium" style={[styles.section, { color: p.text }]}>
          {t('settings.about')}
        </AppText>
        <Card>
          <View style={[styles.row, { alignItems: 'flex-start' }]}>
            <Icon name="info" size={26} color={p.accent} />
            <View style={styles.flex}>
              <AppText weight="medium" style={{ color: p.text, fontSize: 17 }}>
                {t('settings.aboutTitle')}
              </AppText>
              <AppText style={{ color: p.muted, fontSize: 15, lineHeight: 24, marginTop: 8 }}>
                {t('settings.aboutText')}
              </AppText>
              <AppText style={{ color: p.muted, fontSize: 13, marginTop: 14 }}>
                {t('settings.version', { v: APP_VERSION })}
              </AppText>
            </View>
          </View>
        </Card>
      </ScrollView>

      <Modal visible={langOpen} transparent animationType="fade" statusBarTranslucent onRequestClose={() => setLangOpen(false)}>
        <Pressable style={[styles.scrim, { backgroundColor: p.scrim }]} onPress={() => setLangOpen(false)}>
          <View style={[styles.sheet, { backgroundColor: p.card, borderColor: p.border }]}>
            {(['id', 'en'] as Lang[]).map((l, i) => (
              <View key={l}>
                {i > 0 ? <Divider /> : null}
                <Pressable
                  onPress={() => {
                    setLangOpen(false);
                    onLanguage(l);
                  }}
                  accessibilityRole="radio"
                  accessibilityState={{ selected: lang === l }}
                  android_ripple={{ color: p.accentSoft }}
                  style={styles.option}
                >
                  <AppText weight={lang === l ? 'medium' : 'regular'} style={{ color: p.text, fontSize: 17 }}>
                    {t(l === 'id' ? 'lang.id' : 'lang.en')}
                  </AppText>
                  {lang === l ? <Icon name="check" size={22} color={p.accent} /> : null}
                </Pressable>
              </View>
            ))}
          </View>
        </Pressable>
      </Modal>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, minWidth: 0 },
  topBar: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingHorizontal: 16, paddingTop: 12, minHeight: 56 },
  back: { minWidth: 96, minHeight: 44, flexDirection: 'row', alignItems: 'center' },
  topTitle: { fontSize: 18, textAlign: 'center' },
  scroll: { paddingHorizontal: 24, paddingTop: 20, paddingBottom: 40 },
  section: { fontSize: 22, marginTop: 30, marginBottom: 14 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 16, paddingVertical: 20, paddingHorizontal: 18 },
  resetRow: { paddingVertical: 16, paddingHorizontal: 18, minHeight: 52, justifyContent: 'center' },
  dropdown: { minHeight: 44, minWidth: 128, borderWidth: 1, borderRadius: 14, paddingHorizontal: 14, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
  segWrap: { width: SEG_W * 2 + 8, height: 44, borderRadius: 14, padding: 4, flexDirection: 'row' },
  seg: { width: SEG_W, alignItems: 'center', justifyContent: 'center' },
  segPill: { position: 'absolute', top: 4, left: 4, width: SEG_W, height: 36, borderRadius: 11, borderWidth: 1 },
  scrim: { flex: 1, alignItems: 'center', justifyContent: 'center', padding: 32 },
  sheet: { width: '100%', maxWidth: 360, borderRadius: 22, borderWidth: 1, overflow: 'hidden' },
  option: { minHeight: 60, paddingHorizontal: 22, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
});
