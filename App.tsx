import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Alert,
  Animated,
  AppState,
  BackHandler,
  Easing,
  Linking,
  Modal,
  Pressable,
  StatusBar,
  StyleSheet,
  View,
  useColorScheme,
} from 'react-native';
import { SafeAreaProvider, useSafeAreaInsets } from 'react-native-safe-area-context';

import { HistoryItem, INITIAL_STATUS, Native, NativeSettings, Status } from './src/native';
import { Lang, makeT } from './src/i18n';
import { Mode, PALETTES } from './src/theme';
import { requestAllPermissions } from './src/permissions';
import { AppText, Ctx } from './src/ui/kit';
import { Background } from './src/ui/Background';
import { Tab, TabBar } from './src/ui/TabBar';
import { HomeScreen } from './src/screens/HomeScreen';
import { DevicesScreen } from './src/screens/DevicesScreen';
import { FilesScreen } from './src/screens/FilesScreen';
import { TransfersScreen } from './src/screens/TransfersScreen';
import { SettingsScreen } from './src/screens/SettingsScreen';
import { FeedbackScreen } from './src/screens/FeedbackScreen';

type Route = Tab | 'feedback';

// Cadangan bila versi dari sistem tidak terbaca; versi sebenarnya dibaca dari paket aplikasi.
const APP_VERSION = '1.0.1-beta';

const DEFAULT_SETTINGS: NativeSettings = {
  language: 'id',
  theme: 'system',
  folderLabel: 'Download/AirTransfer',
  customFolder: false,
  appVersion: '',
};

export default function App() {
  return (
    <SafeAreaProvider>
      <Root />
    </SafeAreaProvider>
  );
}

function Root() {
  const system = useColorScheme(); // 'light' | 'dark' | null (null -> terang)
  const insets = useSafeAreaInsets();

  const [settings, setSettings] = useState<NativeSettings>(DEFAULT_SETTINGS);
  const [ready, setReady] = useState(false);
  const [status, setStatus] = useState<Status>(INITIAL_STATUS);
  const [history, setHistory] = useState<HistoryItem[]>([]);
  const [route, setRoute] = useState<Route>('home');
  const [busy, setBusy] = useState(false);
  const [linkPrompt, setLinkPrompt] = useState<string | null>(null);
  const batteryAsked = useRef(false);
  const lastRev = useRef(-1);

  // ---- tema dan bahasa
  const mode: Mode = settings.theme === 'system' ? (system === 'dark' ? 'dark' : 'light') : settings.theme;
  const p = PALETTES[mode];
  const lang: Lang = settings.language;
  const t = useMemo(() => makeT(lang), [lang]);
  const ctx = useMemo(() => ({ p, t, lang }), [p, t, lang]);

  // ---- muat pengaturan dan riwayat
  const loadHistory = useCallback(async () => {
    try {
      const raw = await Native.getHistory();
      setHistory(JSON.parse(raw) as HistoryItem[]);
    } catch {
      // abaikan
    }
  }, []);

  useEffect(() => {
    (async () => {
      try {
        setSettings(await Native.getSettings());
      } catch {
        // pakai default
      }
      await loadHistory();
      setReady(true);
    })();
  }, [loadHistory]);

  // ---- polling status mesin native
  useEffect(() => {
    let cancelled = false;

    const poll = async () => {
      try {
        const next = await Native.getStatus();
        if (cancelled) {
          return;
        }
        setStatus(next);

        if (next.historyRev !== lastRev.current) {
          lastRev.current = next.historyRev;
          loadHistory();
        }

        // Link dari domain yang belum dipercaya: minta konfirmasi dulu.
        if (next.linkUnseen && next.receivedLink) {
          setLinkPrompt(next.receivedLink);
          Native.markLinkSeen();
        }
      } catch {
        // coba lagi pada polling berikutnya
      }
    };

    poll();
    const timer = setInterval(poll, 700);
    const sub = AppState.addEventListener('change', s => {
      if (s === 'active') {
        poll();
      }
    });

    return () => {
      cancelled = true;
      clearInterval(timer);
      sub.remove();
    };
  }, [loadHistory]);

  // ---- tombol Kembali Android
  useEffect(() => {
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      if (route === 'feedback') {
        setRoute('settings');
        return true;
      }
      if (route !== 'home') {
        setRoute('home');
        return true;
      }
      return false;
    });
    return () => sub.remove();
  }, [route]);

  // ---- transisi antar layar
  const enter = useRef(new Animated.Value(1)).current;
  const go = useCallback(
    (next: Route) => {
      setRoute(next);
      enter.setValue(0);
      Animated.timing(enter, {
        toValue: 1,
        duration: 220,
        easing: Easing.out(Easing.cubic),
        useNativeDriver: true,
      }).start();
    },
    [enter],
  );

  // ---- aktifkan / nonaktifkan
  const toggleService = useCallback(async () => {
    if (busy) {
      return;
    }
    setBusy(true);
    try {
      if (status.running) {
        setStatus(await Native.stop());
        return;
      }

      if (!(await requestAllPermissions(t))) {
        return;
      }

      if (!(await Native.canDrawOverlays())) {
        Alert.alert(t('overlay.title'), t('overlay.body'), [
          { text: t('overlay.cancel'), style: 'cancel' },
          { text: t('overlay.open'), onPress: () => Native.openOverlaySettings() },
        ]);
        return;
      }

      if (!batteryAsked.current && !(await Native.isIgnoringBatteryOptimizations())) {
        batteryAsked.current = true;
        Alert.alert(t('battery.title'), t('battery.body'), [
          { text: t('battery.later'), style: 'cancel' },
          { text: t('battery.allow'), onPress: () => Native.requestIgnoreBatteryOptimizations() },
        ]);
      }

      // Izin rekam layar TIDAK diminta di sini; baru diminta saat gestur kirim tanpa berkas/link.
      setStatus(await Native.start());
    } catch (error) {
      Alert.alert('AirTransfer', (error as Error).message ?? String(error));
    } finally {
      setBusy(false);
    }
  }, [busy, status.running, t]);

  const clearPending = useCallback(() => {
    if (status.pendingLink) {
      Native.clearPendingLink();
    }
    if (status.pendingFileCount > 0) {
      Native.clearPendingFiles();
    }
  }, [status.pendingLink, status.pendingFileCount]);

  const openItem = useCallback(
    (id: string) => {
      Native.openHistoryItem(id).catch(() => Alert.alert('AirTransfer', t('history.openFail')));
    },
    [t],
  );

  const removeItem = useCallback(
    async (id: string) => {
      await Native.removeHistoryItem(id);
      loadHistory();
    },
    [loadHistory],
  );

  // ---- pengaturan
  const changeLanguage = useCallback((l: Lang) => {
    setSettings(s => ({ ...s, language: l }));
    Native.setSetting('language', l);
  }, []);

  const changeTheme = useCallback((m: NativeSettings['theme']) => {
    setSettings(s => ({ ...s, theme: m }));
    Native.setSetting('theme', m);
  }, []);

  const pickFolder = useCallback(async () => {
    try {
      const label = await Native.pickStorageFolder();
      if (label) {
        setSettings(s => ({ ...s, folderLabel: label, customFolder: true }));
      }
    } catch {
      Alert.alert('AirTransfer', t('settings.folderFail'));
    }
  }, [t]);

  const resetFolder = useCallback(async () => {
    const label = await Native.resetStorageFolder();
    setSettings(s => ({ ...s, folderLabel: label, customFolder: false }));
  }, []);

  const clearHistory = useCallback(async () => {
    await Native.clearHistory();
    loadHistory();
  }, [loadHistory]);

  const showTabs = route !== 'feedback';
  const version = settings.appVersion || APP_VERSION;

  return (
    <Ctx.Provider value={ctx}>
      <Background mode={mode}>
      <View style={[styles.root, { paddingTop: insets.top }]}>
        <StatusBar
          barStyle={mode === 'dark' ? 'light-content' : 'dark-content'}
          backgroundColor="transparent"
          translucent
        />

        {ready ? (
          <>
            <Animated.View
              style={[
                styles.flex,
                {
                  opacity: enter,
                  transform: [{ translateY: enter.interpolate({ inputRange: [0, 1], outputRange: [10, 0] }) }],
                },
              ]}
            >
              {route === 'home' && (
                <HomeScreen
                  status={status}
                  history={history}
                  busy={busy}
                  onToggle={toggleService}
                  onSeeAll={() => go('transfers')}
                  onSettings={() => go('settings')}
                  onDevices={() => go('devices')}
                  onOpenItem={openItem}
                  onRemoveItem={removeItem}
                  onClearPending={clearPending}
                />
              )}
              {route === 'devices' && <DevicesScreen status={status} busy={busy} onToggle={toggleService} />}
              {route === 'files' && <FilesScreen history={history} onOpenItem={openItem} onRemoveItem={removeItem} />}
              {route === 'transfers' && (
                <TransfersScreen
                  status={status}
                  history={history}
                  onOpenItem={openItem}
                  onRemoveItem={removeItem}
                  onClear={clearHistory}
                />
              )}
              {route === 'settings' && (
                <SettingsScreen
                  theme={settings.theme}
                  lang={lang}
                  folderLabel={settings.folderLabel}
                  customFolder={settings.customFolder}
                  appVersion={version}
                  onLanguage={changeLanguage}
                  onTheme={changeTheme}
                  onPickFolder={pickFolder}
                  onResetFolder={resetFolder}
                  onFeedback={() => go('feedback')}
                />
              )}
              {route === 'feedback' && <FeedbackScreen onBack={() => go('settings')} appVersion={version} />}
            </Animated.View>

            {showTabs ? <TabBar tab={route as Tab} onChange={go} /> : <View style={{ height: insets.bottom }} />}
          </>
        ) : null}

        <Modal
          visible={linkPrompt !== null}
          transparent
          animationType="fade"
          statusBarTranslucent
          onRequestClose={() => setLinkPrompt(null)}
        >
          <View style={[styles.scrim, { backgroundColor: p.scrim }]}>
            <View style={[styles.dialog, { backgroundColor: p.sheet, borderColor: p.border }]}>
              <AppText weight="medium" style={{ color: p.text, fontSize: 17 }}>
                {t('link.title')}
              </AppText>
              <AppText numberOfLines={4} style={{ color: p.accent, fontSize: 13, marginTop: 10 }}>
                {linkPrompt}
              </AppText>
              <AppText style={{ color: p.muted, fontSize: 12.5, lineHeight: 18, marginTop: 10 }}>{t('link.warn')}</AppText>
              <View style={styles.dialogRow}>
                <Pressable
                  onPress={() => setLinkPrompt(null)}
                  accessibilityRole="button"
                  style={[styles.dialogBtn, { borderColor: p.btnBorder, backgroundColor: p.btnFill }]}
                >
                  <AppText weight="medium" style={{ color: p.text, fontSize: 14 }}>
                    {t('link.ignore')}
                  </AppText>
                </Pressable>
                <Pressable
                  onPress={() => {
                    const target = linkPrompt;
                    setLinkPrompt(null);
                    if (target) {
                      Linking.openURL(target).catch(() => Alert.alert('AirTransfer', t('link.fail')));
                    }
                  }}
                  accessibilityRole="button"
                  style={[styles.dialogBtn, { borderColor: p.accent, backgroundColor: p.accent }]}
                >
                  <AppText weight="medium" style={{ color: p.onAccent, fontSize: 14 }}>
                    {t('link.open')}
                  </AppText>
                </Pressable>
              </View>
            </View>
          </View>
        </Modal>
      </View>
      </Background>
    </Ctx.Provider>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  flex: { flex: 1 },
  scrim: { flex: 1, alignItems: 'center', justifyContent: 'center', padding: 28 },
  dialog: { width: '100%', maxWidth: 340, borderRadius: 22, borderWidth: 1, padding: 18 },
  dialogRow: { flexDirection: 'row', gap: 10, marginTop: 18 },
  dialogBtn: { flex: 1, minHeight: 42, borderRadius: 12, borderWidth: 1, alignItems: 'center', justifyContent: 'center' },
});
