import React, { useState } from 'react';
import {
  View,
  Text,
  StatusBar,
  StyleSheet,
  Pressable,
  PermissionsAndroid,
  Platform,
  Alert,
  requireNativeComponent,
} from 'react-native';

type AppState = 'OFF' | 'ACTIVE' | 'TRANSFERRING';

const CameraPreview = requireNativeComponent<{
  active: boolean;
}>('CameraPreview');

export default function App() {
  const [appState, setAppState] = useState<AppState>('OFF');

  const isActive = appState !== 'OFF';

  const toggleService = async () => {
  if (appState !== 'OFF') {
    setAppState('OFF');
    return;
  }

  if (Platform.OS === 'android') {
    const permission = await PermissionsAndroid.request(
      PermissionsAndroid.PERMISSIONS.CAMERA,
    );

    if (permission !== PermissionsAndroid.RESULTS.GRANTED) {
      Alert.alert(
        'Camera Permission',
        'AirTransfer membutuhkan izin kamera untuk mendeteksi gestur tangan.',
      );
      return;
    }
  }

  setAppState('ACTIVE');
};

  return (
    <View style={styles.container}>
      <StatusBar
        barStyle="light-content"
        backgroundColor="#080B14"
      />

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
            {appState}
          </Text>
        </View>
      </View>

      <View style={styles.main}>
        <Text style={styles.greeting}>
          Gesture Sharing
        </Text>

        <Text style={styles.description}>
          Transfer files naturally using hand gestures.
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
              ? 'Gesture detection is enabled.'
              : 'Tap the button to activate AirTransfer.'}
          </Text>
        </View>

                {isActive && (
          <View style={styles.previewContainer}>
            <CameraPreview
              active={isActive}
              style={styles.cameraPreview}
            />

            <View style={styles.cameraBadge}>
              <View style={styles.cameraDot} />
              <Text style={styles.cameraBadgeText}>
                FRONT CAMERA ACTIVE
              </Text>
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
              value={isActive ? 'Running' : 'Inactive'}
            />

            <InfoRow
              label="Gesture Detection"
              value={isActive ? 'Standby' : 'Disabled'}
            />

            <InfoRow
              label="Nearby Devices"
              value="Not connected"
            />
          </View>
        </View>
      </View>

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
  main: {
    flex: 1,
    justifyContent: 'center',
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
});