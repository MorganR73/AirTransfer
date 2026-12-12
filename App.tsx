import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  View,
  Text,
  Image,
  Linking,
  Modal,
  StatusBar,
  StyleSheet,
  Pressable,
  ScrollView,
  PermissionsAndroid,
  Platform,
  Alert,
  NativeModules,
  requireNativeComponent,
} from 'react-native';
import type { Permission } from 'react-native';

type Status = {
  running: boolean;
  state: string;
  message: string;
  log: string;
  gesture: string;
  openness: number;
  fps: number;
  inferMs: number;
  frameSize: string;
  powerMode: string;
  projection: boolean;
  cameraOn: boolean;
  shotPath: string | null;
  shotTime: number;
  receivedName: string | null;
  receivedUri: string | null;
  receivedTime: number;
  receivedUnseen: boolean;
  pendingLink: string | null;
  receivedLink: string | null;
  linkUnseen: boolean;
};

type AirTransferNative = {
  start(): Promise<Status>;
  canDrawOverlays(): Promise<boolean>;
  isIgnoringBatteryOptimizations(): Promise<boolean>;
  requestIgnoreBatteryOptimizations(): Promise<boolean>;
  openOverlaySettings(): Promise<boolean>;
  stop(): Promise<Status>;
  getStatus(): Promise<Status>;
  markReceivedSeen(): Promise<boolean>;
  markLinkSeen(): Promise<boolean>;
  clearPendingLink(): Promise<boolean>;
};

const Native = NativeModules.AirTransfer as AirTransferNative;

const CameraPreview = requireNativeComponent<{
  active: boolean;
}>('CameraPreview');

const INITIAL_STATUS: Status = {
  running: false,
  state: 'OFF',
  message: '',
  log: '',
  gesture: 'NONE',
  openness: -1,
  fps: 0,
  inferMs: 0,
  frameSize: '',
  powerMode: 'OFF',
  projection: false,
  cameraOn: false,
  shotPath: null,
  shotTime: 0,
  receivedName: null,
  receivedUri: null,
  receivedTime: 0,
  receivedUnseen: false,
  pendingLink: null,
  receivedLink: null,
  linkUnseen: false,
};

const STATE_LABEL: Record<string, string> = {
  OFF: 'Off',
  IDLE: 'Standby',
  GRABBING: 'Mengambil layar',
  ARMED: 'Siap dikirim',
  RECEIVING: 'Mencari pengirim',
  TRANSFERRING: 'Transfer',
  ERROR: 'Error',
};

const GESTURE_LABEL: Record<string, string> = {
  NONE: 'Tidak ada tangan',
  FIST: 'Meremas',
  OPEN: 'Tangan terbuka',
  MID: 'Transisi',
};

async function requestAllPermissions(): Promise<boolean> {
  if (Platform.OS !== 'android') {
    return false;
  }

  const P = PermissionsAndroid.PERMISSIONS;
  const required: Permission[] = [P.CAMERA];
  const optional: Permission[] = [];
  const version = Number(Platform.Version);

  if (version >= 33) {
    optional.push(P.POST_NOTIFICATIONS);
    required.push(P.NEARBY_WIFI_DEVICES);
    // Foto galeri: untuk mengirim file asli (bukan tangkapan layar). Di Android 14 pilih "Izinkan semua".
    optional.push(P.READ_MEDIA_IMAGES);
  } else {
    optional.push(P.READ_EXTERNAL_STORAGE);
  }

  if (version >= 31) {
    required.push(P.BLUETOOTH_SCAN, P.BLUETOOTH_CONNECT, P.BLUETOOTH_ADVERTISE);
  }

  // Nearby Connections masih meminta izin lokasi untuk pemindaian BLE
  // (error 8034 MISSING_PERMISSION_ACCESS_COARSE_LOCATION). Cukup salah satu
  // (presisi atau perkiraan) yang diberikan.
  const location: Permission[] = [
    P.ACCESS_COARSE_LOCATION,
    P.ACCESS_FINE_LOCATION,
  ];

  const result = await PermissionsAndroid.requestMultiple([
    ...required,
    ...location,
    ...optional,
  ]);

  const isGranted = (permission: Permission) =>
    result[permission] === PermissionsAndroid.RESULTS.GRANTED;

  const denied = required.filter(permission => !isGranted(permission));

  if (!location.some(isGranted)) {
    denied.push('android.permission.LOCATION');
  }

  if (denied.length > 0) {
    Alert.alert(
      'Izin diperlukan',
      'AirTransfer membutuhkan izin kamera dan perangkat sekitar (Nearby) agar bisa mendeteksi gestur dan mengirim file.\n\nIzin yang ditolak:\n' +
        denied.map(d => d.split('.').pop()).join('\n'),
    );
    return false;
  }

  return true;
}

export default function App() {
  const [status, setStatus] = useState<Status>(INITIAL_STATUS);
  const [busy, setBusy] = useState(false);
  const [viewerUri, setViewerUri] = useState<string | null>(null);
  const [linkPrompt, setLinkPrompt] = useState<string | null>(null);
  const batteryAsked = useRef(false);

  const isActive = status.running;

  // Status mesin native (service) diambil lewat polling.
  useEffect(() => {
    let cancelled = false;

    const poll = async () => {
      try {
        const next = await Native.getStatus();
        if (!cancelled) {
          setStatus(next);

          // Foto baru diterima: tampilkan langsung di aplikasi.
          if (next.receivedUnseen && next.receivedUri) {
            setViewerUri(next.receivedUri);
            Native.markReceivedSeen();
          }

          // Link dari domain yang belum dipercaya: minta konfirmasi dulu.
          if (next.linkUnseen && next.receivedLink) {
            setLinkPrompt(next.receivedLink);
            Native.markLinkSeen();
          }
        }
      } catch {
        // abaikan, coba lagi pada polling berikutnya
      }
    };

    poll();
    const timer = setInterval(poll, 600);

    return () => {
      cancelled = true;
      clearInterval(timer);
    };
  }, []);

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

      const granted = await requestAllPermissions();
      if (!granted) {
        return;
      }

      if (!(await Native.canDrawOverlays())) {
        Alert.alert(
          'Izin tampil di atas aplikasi lain',
          'AirTransfer menampilkan tombol bubble di atas aplikasi lain. Aktifkan izinnya, lalu tekan tombol Start lagi.',
          [
            { text: 'Batal', style: 'cancel' },
            {
              text: 'Buka Pengaturan',
              onPress: () => {
                Native.openOverlaySettings();
              },
            },
          ],
        );
        return;
      }

      // Agar pencarian Nearby tidak dihentikan sistem saat app di background.
      if (
        !batteryAsked.current &&
        !(await Native.isIgnoringBatteryOptimizations())
      ) {
        batteryAsked.current = true;
        Alert.alert(
          'Jangan batasi baterai',
          'Supaya pencarian dan transfer tidak dihentikan sistem saat kamu memakai aplikasi lain, izinkan AirTransfer berjalan tanpa pembatasan baterai.',
          [
            { text: 'Nanti saja', style: 'cancel' },
            {
              text: 'Izinkan',
              onPress: () => {
                Native.requestIgnoreBatteryOptimizations();
              },
            },
          ],
        );
      }

      // Android akan menampilkan dialog "Mulai merekam layar".
      // Pilih "Seluruh layar" agar tangkapan layar bisa diambil dari aplikasi lain.
      setStatus(await Native.start());
    } catch (error) {
      Alert.alert('AirTransfer', (error as Error).message ?? String(error));
    } finally {
      setBusy(false);
    }
  }, [busy, status.running]);

  const stateLabel = STATE_LABEL[status.state] ?? status.state;

  return (
    <View style={styles.container}>
      <StatusBar
        barStyle="light-content"
        backgroundColor="#080B14"
      />

      <Modal
        visible={linkPrompt !== null}
        transparent
        animationType="fade"
        statusBarTranslucent
        onRequestClose={() => setLinkPrompt(null)}
      >
        <View style={styles.linkBackdrop}>
          <View style={styles.linkCard}>
            <Text style={styles.linkTitle}>Link diterima</Text>
            <Text style={styles.linkUrl} numberOfLines={4}>
              {linkPrompt}
            </Text>
            <Text style={styles.linkWarn}>
              Domain ini belum ada di daftar tepercaya. Buka hanya kalau kamu
              mengenal pengirimnya.
            </Text>
            <View style={styles.linkRow}>
              <Pressable
                onPress={() => setLinkPrompt(null)}
                style={({ pressed }) => [
                  styles.linkButton,
                  pressed && styles.pressed,
                ]}
              >
                <Text style={styles.linkButtonText}>Abaikan</Text>
              </Pressable>
              <Pressable
                onPress={() => {
                  const target = linkPrompt;
                  setLinkPrompt(null);
                  if (target) {
                    Linking.openURL(target).catch(() =>
                      Alert.alert('AirTransfer', 'Link tidak bisa dibuka.'),
                    );
                  }
                }}
                style={({ pressed }) => [
                  styles.linkButton,
                  styles.linkButtonPrimary,
                  pressed && styles.pressed,
                ]}
              >
                <Text style={styles.linkButtonText}>Buka</Text>
              </Pressable>
            </View>
          </View>
        </View>
      </Modal>

      <Modal
        visible={viewerUri !== null}
        animationType="fade"
        statusBarTranslucent
        onRequestClose={() => setViewerUri(null)}
      >
        <View style={styles.viewer}>
          <Image
            source={{ uri: viewerUri ?? undefined }}
            style={styles.viewerImage}
            resizeMode="contain"
          />
          <Text style={styles.viewerCaption}>
            Diterima • tersimpan di Galeri (Pictures/AirTransfer)
          </Text>
          <Pressable
            onPress={() => setViewerUri(null)}
            style={({ pressed }) => [
              styles.viewerButton,
              pressed && styles.pressed,
            ]}
          >
            <Text style={styles.viewerButtonText}>Tutup</Text>
          </Pressable>
        </View>
      </Modal>

      <View style={styles.header}>
        <View>
          <Text style={styles.brand}>AIR TRANSFER</Text>
          <Text style={styles.subtitle}>
            Wireless gesture sharing
          </Text>
        </View>

        <View style={styles.statusBadge}>
          <View
            style={[
              styles.statusDot,
              { backgroundColor: isActive ? '#22C55E' : '#64748B' },
            ]}
          />
          <Text style={styles.statusText}>
            {stateLabel.toUpperCase()}
          </Text>
        </View>
      </View>

      <ScrollView
        style={styles.scroll}
        contentContainerStyle={styles.main}
        showsVerticalScrollIndicator={false}
      >
        <Text style={styles.greeting}>
          Gesture Sharing
        </Text>

        <Text style={styles.description}>
          Kirim: tangan terbuka lalu remas. Terima: remas lalu buka tangan di perangkat tujuan.
        </Text>

        <View style={styles.controlCard}>
          <Text style={styles.cardLabel}>
            AIR TRANSFER CONTROL
          </Text>

          <Pressable
            onPress={toggleService}
            style={({ pressed }) => [
              styles.powerButton,
              isActive && styles.powerButtonActive,
              pressed && styles.pressed,
            ]}
          >
            <Text style={styles.powerIcon}>
              {isActive ? 'Ⅱ' : '⏻'}
            </Text>
          </Pressable>

          <Text style={styles.powerTitle}>
            {isActive ? 'AirTransfer Active' : 'AirTransfer Off'}
          </Text>

          <Text style={styles.powerDescription}>
            {isActive
              ? status.message || 'Gesture detection is enabled.'
              : status.message || 'Tap the button to activate AirTransfer.'}
          </Text>
        </View>

        {status.cameraOn && (
          <View style={styles.previewContainer}>
            <CameraPreview
              active={isActive}
              style={styles.cameraPreview}
            />

            <View style={styles.cameraBadge}>
              <View style={styles.cameraDot} />
              <Text style={styles.cameraBadgeText}>
                {(GESTURE_LABEL[status.gesture] ?? status.gesture).toUpperCase()}
              </Text>
            </View>
          </View>
        )}

        {status.pendingLink && (
          <View style={styles.pendingCard}>
            <View style={styles.pendingText}>
              <Text style={styles.pendingLabel}>LINK SIAP DIKIRIM</Text>
              <Text style={styles.pendingUrl} numberOfLines={1}>
                {status.pendingLink}
              </Text>
            </View>
            <Pressable
              onPress={() => {
                Native.clearPendingLink();
              }}
              style={({ pressed }) => [
                styles.pendingButton,
                pressed && styles.pressed,
              ]}
            >
              <Text style={styles.pendingButtonText}>Hapus</Text>
            </Pressable>
          </View>
        )}

        {(status.shotPath || status.receivedUri) && (
          <View style={styles.shotRow}>
            {status.shotPath && (
              <View style={styles.shotItem}>
                <Image
                  key={status.shotTime}
                  source={{ uri: 'file://' + status.shotPath }}
                  style={styles.shotImage}
                  resizeMode="cover"
                />
                <Text style={styles.shotLabel}>TERAKHIR DIAMBIL</Text>
              </View>
            )}

            {status.receivedUri && (
              <View style={styles.shotItem}>
                <Image
                  key={status.receivedTime}
                  source={{ uri: status.receivedUri }}
                  style={styles.shotImage}
                  resizeMode="cover"
                />
                <Text style={styles.shotLabel}>TERAKHIR DITERIMA</Text>
              </View>
            )}
          </View>
        )}

        {status.log !== '' && (
          <View style={styles.infoSection}>
            <Text style={styles.sectionTitle}>LOG</Text>
            <View style={styles.infoCard}>
              <Text style={styles.logText}>{status.log}</Text>
            </View>
          </View>
        )}

        <View style={styles.infoSection}>
          <Text style={styles.sectionTitle}>
            SYSTEM STATUS
          </Text>

          <View style={styles.infoCard}>
            <InfoRow
              label="Front Camera"
              value={status.cameraOn ? 'Running' : isActive ? 'Standby' : 'Inactive'}
            />

            <InfoRow
              label="Gesture Detection"
              value={
                status.cameraOn
                  ? (GESTURE_LABEL[status.gesture] ?? status.gesture) +
                    (status.openness >= 0
                      ? ` (${Math.round(status.openness * 100)}%)`
                      : '')
                  : isActive
                  ? 'Standby'
                  : 'Disabled'
              }
            />

            <InfoRow
              label="Detection Speed"
              value={
                status.cameraOn
                  ? `${status.powerMode} • ${status.fps} fps • ${status.inferMs} ms • ${status.frameSize}`
                  : '-'
              }
            />

            <InfoRow
              label="Screen Capture"
              value={status.projection ? 'Ready' : 'Off'}
            />

            <InfoRow
              label="Nearby Transfer"
              value={stateLabel}
            />
          </View>
        </View>
      </ScrollView>

      <Text style={styles.footer}>
        AIRTRANSFER • DEVELOPMENT BUILD
      </Text>
    </View>
  );
}

function InfoRow({
  label,
  value,
}: {
  label: string;
  value: string;
}) {
  return (
    <View style={styles.infoRow}>
      <Text style={styles.infoLabel}>{label}</Text>
      <Text style={styles.infoValue}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: '#080B14',
    paddingHorizontal: 24,
    paddingTop: 20,
  },
  header: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  brand: {
    color: '#A78BFA',
    fontSize: 17,
    fontWeight: '800',
    letterSpacing: 2,
  },
  subtitle: {
    color: '#64748B',
    fontSize: 12,
    marginTop: 5,
  },
  statusBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: '#151B29',
    paddingHorizontal: 12,
    paddingVertical: 8,
    borderRadius: 20,
    gap: 7,
  },
  statusDot: {
    width: 7,
    height: 7,
    borderRadius: 10,
  },
  statusText: {
    color: '#E2E8F0',
    fontSize: 11,
    fontWeight: '700',
  },
  scroll: {
    flex: 1,
  },
  main: {
    flexGrow: 1,
    justifyContent: 'center',
    paddingVertical: 16,
  },
  greeting: {
    color: '#F8FAFC',
    fontSize: 27,
    fontWeight: '800',
  },
  description: {
    color: '#64748B',
    fontSize: 13,
    marginTop: 8,
    marginBottom: 32,
  },
  controlCard: {
    backgroundColor: '#111827',
    borderRadius: 24,
    padding: 25,
    alignItems: 'center',
    borderWidth: 1,
    borderColor: '#242D40',
  },
  cardLabel: {
    color: '#64748B',
    fontSize: 10,
    fontWeight: '800',
    letterSpacing: 2,
    marginBottom: 25,
  },
  powerButton: {
    width: 105,
    height: 105,
    borderRadius: 60,
    backgroundColor: '#252D40',
    borderWidth: 2,
    borderColor: '#475569',
    alignItems: 'center',
    justifyContent: 'center',
  },
  powerButtonActive: {
    backgroundColor: '#312E81',
    borderColor: '#8B5CF6',
  },
  powerIcon: {
    color: '#FFFFFF',
    fontSize: 43,
  },
  pressed: {
    opacity: 0.7,
    transform: [{ scale: 0.95 }],
  },
  powerTitle: {
    color: '#F8FAFC',
    fontSize: 19,
    fontWeight: '700',
    marginTop: 22,
  },
  powerDescription: {
    color: '#64748B',
    fontSize: 12,
    marginTop: 8,
    textAlign: 'center',
  },
  infoSection: {
    marginTop: 30,
  },
  sectionTitle: {
    color: '#94A3B8',
    fontSize: 11,
    fontWeight: '800',
    letterSpacing: 1.5,
    marginBottom: 13,
  },
  infoCard: {
    backgroundColor: '#111827',
    borderRadius: 16,
    paddingHorizontal: 17,
    borderWidth: 1,
    borderColor: '#242D40',
  },
  infoRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    paddingVertical: 17,
    borderBottomWidth: 1,
    borderBottomColor: '#242D40',
  },
  infoLabel: {
    color: '#94A3B8',
    fontSize: 12,
  },
  infoValue: {
    color: '#A78BFA',
    fontSize: 12,
    fontWeight: '600',
  },
  footer: {
    color: '#475569',
    fontSize: 9,
    textAlign: 'center',
    paddingVertical: 15,
    letterSpacing: 1,
  },
    previewContainer: {
    height: 220,
    backgroundColor: '#111827',
    borderRadius: 20,
    overflow: 'hidden',
    marginTop: 22,
    borderWidth: 1,
    borderColor: '#8B5CF6',
  },
  cameraPreview: {
    width: '100%',
    height: '100%',
  },
  cameraBadge: {
    position: 'absolute',
    bottom: 12,
    left: 12,
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: '#080B14',
    paddingHorizontal: 10,
    paddingVertical: 7,
    borderRadius: 10,
    gap: 7,
  },
  cameraDot: {
    width: 7,
    height: 7,
    borderRadius: 10,
    backgroundColor: '#22C55E',
  },
  cameraBadgeText: {
    color: '#FFFFFF',
    fontSize: 9,
    fontWeight: '800',
  },
  shotRow: {
    flexDirection: 'row',
    gap: 12,
    marginTop: 18,
  },
  shotItem: {
    flex: 1,
  },
  shotImage: {
    height: 120,
    borderRadius: 14,
    backgroundColor: '#111827',
    borderWidth: 1,
    borderColor: '#242D40',
  },
  shotLabel: {
    color: '#64748B',
    fontSize: 9,
    fontWeight: '800',
    letterSpacing: 1,
    marginTop: 6,
    textAlign: 'center',
  },
  viewer: {
    flex: 1,
    backgroundColor: '#000000',
    alignItems: 'center',
    justifyContent: 'center',
    paddingVertical: 32,
  },
  viewerImage: {
    flex: 1,
    width: '100%',
  },
  viewerCaption: {
    color: '#94A3B8',
    fontSize: 12,
    marginTop: 12,
  },
  viewerButton: {
    marginTop: 16,
    paddingVertical: 12,
    paddingHorizontal: 36,
    borderRadius: 999,
    backgroundColor: '#1E293B',
  },
  viewerButtonText: {
    color: '#FFFFFF',
    fontWeight: '700',
  },
  logText: {
    color: '#94A3B8',
    fontSize: 10,
    lineHeight: 15,
    fontFamily: 'monospace',
  },
  pendingCard: {
    flexDirection: 'row',
    alignItems: 'center',
    marginTop: 18,
    padding: 14,
    borderRadius: 16,
    backgroundColor: '#1E1B0F',
    borderWidth: 1,
    borderColor: '#F59E0B',
  },
  pendingText: {
    flex: 1,
  },
  pendingLabel: {
    color: '#F59E0B',
    fontSize: 9,
    fontWeight: '800',
    letterSpacing: 1,
  },
  pendingUrl: {
    color: '#E2E8F0',
    fontSize: 12,
    marginTop: 4,
  },
  pendingButton: {
    marginLeft: 12,
    paddingVertical: 8,
    paddingHorizontal: 14,
    borderRadius: 999,
    backgroundColor: '#292524',
  },
  pendingButtonText: {
    color: '#F59E0B',
    fontWeight: '700',
    fontSize: 12,
  },
  linkBackdrop: {
    flex: 1,
    backgroundColor: 'rgba(0,0,0,0.7)',
    alignItems: 'center',
    justifyContent: 'center',
    padding: 24,
  },
  linkCard: {
    width: '100%',
    borderRadius: 20,
    padding: 20,
    backgroundColor: '#0F172A',
    borderWidth: 1,
    borderColor: '#242D40',
  },
  linkTitle: {
    color: '#FFFFFF',
    fontSize: 18,
    fontWeight: '800',
  },
  linkUrl: {
    color: '#93C5FD',
    fontSize: 13,
    marginTop: 12,
  },
  linkWarn: {
    color: '#94A3B8',
    fontSize: 12,
    marginTop: 12,
    lineHeight: 18,
  },
  linkRow: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    gap: 10,
    marginTop: 18,
  },
  linkButton: {
    paddingVertical: 10,
    paddingHorizontal: 22,
    borderRadius: 999,
    backgroundColor: '#1E293B',
  },
  linkButtonPrimary: {
    backgroundColor: '#2563EB',
  },
  linkButtonText: {
    color: '#FFFFFF',
    fontWeight: '700',
  },
});
