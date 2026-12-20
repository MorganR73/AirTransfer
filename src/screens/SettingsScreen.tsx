import React, { useState } from 'react';
import { Image, Linking, Modal, Pressable, ScrollView, StyleSheet, View } from 'react-native';
import type { Lang } from '../i18n';
import type { NativeSettings } from '../native';
import {
  AppText,
  Card,
  Divider,
  Icon,
  IconName,
  IconTile,
  OptionSheet,
  ScreenTitle,
  glassShadow,
  useApp,
} from '../ui/kit';

const REPO_URL = 'https://github.com/MorganR73/AirTransfer';

type Theme = NativeSettings['theme'];

function Row({
  icon,
  title,
  sub,
  onPress,
}: {
  icon: IconName;
  title: string;
  sub?: string;
  onPress?: () => void;
}) {
  const { p } = useApp();
  const body = (
    <View style={styles.row}>
      <IconTile icon={icon} color={p.accent} size={50} />
      <View style={styles.flex}>
        <AppText weight="medium" style={{ color: p.text, fontSize: 18 }}>
          {title}
        </AppText>
        {sub ? (
          <AppText numberOfLines={2} style={{ color: p.muted, fontSize: 14.5, marginTop: 3 }}>
            {sub}
          </AppText>
        ) : null}
      </View>
      {onPress ? <Icon name="chevron_right" size={24} color={p.muted} /> : null}
    </View>
  );
  if (!onPress) {
    return body;
  }
  return (
    <Pressable onPress={onPress} accessibilityRole="button" accessibilityLabel={title} android_ripple={{ color: p.accentSoft }}>
      {body}
    </Pressable>
  );
}

function Label({ text }: { text: string }) {
  const { p } = useApp();
  return (
    <AppText weight="medium" style={[styles.label, { color: p.accent }]}>
      {text.toUpperCase()}
    </AppText>
  );
}

export function SettingsScreen({
  theme,
  lang,
  folderLabel,
  customFolder,
  appVersion,
  onLanguage,
  onTheme,
  onPickFolder,
  onResetFolder,
  onFeedback,
}: {
  theme: Theme;
  lang: Lang;
  folderLabel: string;
  customFolder: boolean;
  appVersion: string;
  onLanguage: (l: Lang) => void;
  onTheme: (m: Theme) => void;
  onPickFolder: () => void;
  onResetFolder: () => void;
  onFeedback: () => void;
}) {
  const { p, t } = useApp();
  const [langOpen, setLangOpen] = useState(false);
  const [themeOpen, setThemeOpen] = useState(false);
  const [aboutOpen, setAboutOpen] = useState(false);

  const themeLabel =
    theme === 'system' ? t('settings.system') : theme === 'dark' ? t('settings.dark') : t('settings.light');

  return (
    <View style={styles.flex}>
      <ScrollView contentContainerStyle={styles.scroll} showsVerticalScrollIndicator={false}>
        <ScreenTitle title={t('settings.screenTitle')} sub={t('settings.screenSub')} />

        <Label text={t('settings.prefs')} />
        <Card>
          <Row
            icon="globe"
            title={t('settings.changeLang')}
            sub={t(lang === 'id' ? 'lang.idFull' : 'lang.enFull')}
            onPress={() => setLangOpen(true)}
          />
          <Divider inset={18} />
          <Row icon="folder_down" title={t('settings.changeFolder')} sub={folderLabel} onPress={onPickFolder} />
          {customFolder ? (
            <>
              <Divider inset={18} />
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
          <Divider inset={18} />
          <Row icon="theme" title={t('settings.changeTheme')} sub={themeLabel} onPress={() => setThemeOpen(true)} />
        </Card>

        <Label text={t('settings.support')} />
        <Card>
          <Row icon="message" title={t('settings.feedbackTitle')} sub={t('settings.feedbackSub2')} onPress={onFeedback} />
        </Card>

        <Label text={t('settings.about')} />
        <Card>
          <Row icon="info" title={t('settings.aboutTitle')} sub={t('settings.aboutSub')} onPress={() => setAboutOpen(true)} />
        </Card>

        <View style={styles.brand}>
          <Image source={require('../assets/logo.png')} style={styles.brandLogo} />
          <AppText weight="medium" style={{ color: p.text, fontSize: 21, marginTop: 12 }}>
            AirTransfer
          </AppText>
          <AppText style={{ color: p.muted, fontSize: 14, marginTop: 2 }}>{t('settings.version', { v: appVersion })}</AppText>
        </View>
      </ScrollView>

      <OptionSheet<Lang>
        visible={langOpen}
        title={t('settings.changeLang')}
        options={[
          { key: 'id', label: t('lang.idFull') },
          { key: 'en', label: t('lang.enFull') },
        ]}
        selected={lang}
        onSelect={l => {
          setLangOpen(false);
          onLanguage(l);
        }}
        onClose={() => setLangOpen(false)}
      />

      <OptionSheet<Theme>
        visible={themeOpen}
        title={t('settings.changeTheme')}
        options={[
          { key: 'system', label: t('settings.system') },
          { key: 'light', label: t('settings.light') },
          { key: 'dark', label: t('settings.dark') },
        ]}
        selected={theme}
        onSelect={m => {
          setThemeOpen(false);
          onTheme(m);
        }}
        onClose={() => setThemeOpen(false)}
      />

      <Modal visible={aboutOpen} transparent animationType="fade" statusBarTranslucent onRequestClose={() => setAboutOpen(false)}>
        <Pressable style={[styles.scrim, { backgroundColor: p.scrim }]} onPress={() => setAboutOpen(false)}>
          <Pressable
            onPress={() => undefined}
            style={[styles.about, { backgroundColor: p.sheet, borderColor: p.border }, glassShadow(p, true)]}
          >
            <Image source={require('../assets/logo.png')} style={styles.aboutLogo} />
            <AppText weight="bold" style={{ color: p.text, fontSize: 24, marginTop: 14 }}>
              AirTransfer
            </AppText>
            <AppText style={{ color: p.muted, fontSize: 14, marginTop: 2 }}>{t('settings.version', { v: appVersion })}</AppText>
            <AppText style={{ color: p.text, fontSize: 15, lineHeight: 23, marginTop: 16, textAlign: 'center' }}>
              {t('settings.aboutText')}
            </AppText>
            <AppText weight="medium" style={{ color: p.muted, fontSize: 13, marginTop: 18, alignSelf: 'flex-start' }}>
              {t('about.license').toUpperCase()}
            </AppText>
            <AppText style={{ color: p.muted, fontSize: 14, lineHeight: 21, marginTop: 4, alignSelf: 'flex-start' }}>
              {t('about.licenseText')}
            </AppText>
            <Pressable
              onPress={() => Linking.openURL(REPO_URL).catch(() => undefined)}
              accessibilityRole="link"
              style={styles.repo}
            >
              <Icon name="link" size={20} color={p.accent} />
              <AppText weight="medium" style={{ color: p.accent, fontSize: 15 }}>
                {t('about.repo')}
              </AppText>
            </Pressable>
            <Pressable
              onPress={() => setAboutOpen(false)}
              accessibilityRole="button"
              style={[styles.close, { backgroundColor: p.accent }]}
            >
              <AppText weight="medium" style={{ color: p.onAccent, fontSize: 16 }}>
                {t('about.close')}
              </AppText>
            </Pressable>
          </Pressable>
        </Pressable>
      </Modal>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, minWidth: 0 },
  scroll: { paddingHorizontal: 20, paddingBottom: 28 },
  label: { fontSize: 13.5, letterSpacing: 1.6, marginTop: 24, marginBottom: 10, marginLeft: 4 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 14, paddingVertical: 16, paddingHorizontal: 16 },
  resetRow: { paddingVertical: 14, paddingHorizontal: 18, minHeight: 50, justifyContent: 'center' },
  brand: { alignItems: 'center', marginTop: 34 },
  brandLogo: { width: 76, height: 78, borderRadius: 22 },
  scrim: { flex: 1, alignItems: 'center', justifyContent: 'center', padding: 28 },
  about: { width: '100%', maxWidth: 380, borderRadius: 28, borderWidth: 1, padding: 22, alignItems: 'center' },
  aboutLogo: { width: 72, height: 74, borderRadius: 20 },
  repo: { flexDirection: 'row', alignItems: 'center', gap: 8, marginTop: 18, alignSelf: 'flex-start', minHeight: 40 },
  close: { marginTop: 14, minHeight: 50, alignSelf: 'stretch', borderRadius: 25, alignItems: 'center', justifyContent: 'center' },
});
