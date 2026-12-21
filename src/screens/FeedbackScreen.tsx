import React, { useRef, useState } from 'react';
import {
  Alert,
  Animated,
  Easing,
  KeyboardAvoidingView,
  Linking,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  TextInput,
  View,
} from 'react-native';
import { AppText, Icon, useApp } from '../ui/kit';

// GANTI dengan alamat email penerima kritik dan saran.
export const FEEDBACK_EMAIL = 'ganti-dengan-emailmu@example.com';

type Phase = 'idle' | 'sending' | 'sent';

export function FeedbackScreen({ onBack, appVersion }: { onBack: () => void; appVersion: string }) {
  const { p, t } = useApp();
  const [text, setText] = useState('');
  const [phase, setPhase] = useState<Phase>('idle');
  const [error, setError] = useState('');

  const fly = useRef(new Animated.Value(0)).current;      // pesawat kertas terbang
  const label = useRef(new Animated.Value(1)).current;    // label tombol memudar
  const done = useRef(new Animated.Value(0)).current;     // centang membesar

  const send = () => {
    if (phase !== 'idle') {
      return;
    }
    if (!text.trim()) {
      setError(t('feedback.empty'));
      return;
    }
    setError('');
    setPhase('sending');
    fly.setValue(0);
    label.setValue(1);

    Animated.parallel([
      Animated.timing(label, { toValue: 0, duration: 220, useNativeDriver: true }),
      Animated.timing(fly, {
        toValue: 1,
        duration: 900,
        easing: Easing.in(Easing.cubic),
        useNativeDriver: true,
      }),
    ]).start(async () => {
      const model = (Platform.constants as { Model?: string; Release?: string | number }) ?? {};
      const body =
        text.trim() +
        `\n\n---\nAirTransfer ${appVersion} · Android ${model.Release ?? Platform.Version} · ${model.Model ?? ''}`;
      const url =
        'mailto:' +
        FEEDBACK_EMAIL +
        '?subject=' +
        encodeURIComponent('Kritik dan saran AirTransfer') +
        '&body=' +
        encodeURIComponent(body);

      try {
        await Linking.openURL(url);
      } catch {
        setPhase('idle');
        label.setValue(1);
        Alert.alert('AirTransfer', t('feedback.noMail'));
        return;
      }

      setPhase('sent');
      done.setValue(0);
      Animated.spring(done, { toValue: 1, friction: 5, tension: 140, useNativeDriver: true }).start();
    });
  };

  const again = () => {
    setText('');
    setPhase('idle');
    fly.setValue(0);
    label.setValue(1);
  };

  return (
    <KeyboardAvoidingView style={styles.flex} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
      <View style={styles.topBar}>
        <Pressable
          onPress={onBack}
          hitSlop={10}
          accessibilityRole="button"
          accessibilityLabel={t('settings.back')}
          style={styles.back}
        >
          <Icon name="chevron_left" size={22} color={p.accent} />
          <AppText weight="medium" style={{ color: p.accent, fontSize: 15 }}>
            {t('settings.back')}
          </AppText>
        </Pressable>
      </View>

      <ScrollView contentContainerStyle={styles.scroll} keyboardShouldPersistTaps="handled" showsVerticalScrollIndicator={false}>
        <AppText weight="bold" accessibilityRole="header" style={{ color: p.text, fontSize: 26 }}>
          {t('feedback.title')}
        </AppText>

        {phase === 'sent' ? (
          <View style={styles.sent}>
            <Animated.View
              style={[
                styles.checkCircle,
                { backgroundColor: p.accentSoft, transform: [{ scale: done }], opacity: done },
              ]}
            >
              <Icon name="check" size={36} color={p.accent} />
            </Animated.View>
            <AppText weight="medium" style={{ color: p.text, fontSize: 19, marginTop: 18 }}>
              {t('feedback.thanks')}
            </AppText>
            <AppText style={{ color: p.muted, fontSize: 13.5, textAlign: 'center', marginTop: 8, lineHeight: 20 }}>
              {t('feedback.thanksSub')}
            </AppText>
            <Pressable
              onPress={again}
              accessibilityRole="button"
              style={[styles.sendBtn, { backgroundColor: p.btnFill, borderColor: p.btnBorder, borderWidth: 1.5, marginTop: 22, alignSelf: 'stretch' }]}
            >
              <AppText weight="medium" style={{ color: p.text, fontSize: 15 }}>
                {t('feedback.again')}
              </AppText>
            </Pressable>
          </View>
        ) : (
          <>
            <AppText style={{ color: p.muted, fontSize: 13.5, marginTop: 6, lineHeight: 20 }}>{t('feedback.hint')}</AppText>

            <TextInput
              value={text}
              onChangeText={v => {
                setText(v);
                if (error) {
                  setError('');
                }
              }}
              editable={phase === 'idle'}
              multiline
              maxLength={2000}
              placeholder={t('feedback.placeholder')}
              placeholderTextColor={p.muted}
              textAlignVertical="top"
              accessibilityLabel={t('feedback.title')}
              style={[
                styles.input,
                { color: p.text, backgroundColor: p.card, borderColor: error ? p.danger : p.border, fontFamily: 'Roboto-Regular' },
              ]}
            />
            {error ? (
              <AppText style={{ color: p.danger, fontSize: 12, marginTop: 6 }}>{error}</AppText>
            ) : (
              <AppText style={{ color: p.muted, fontSize: 11, marginTop: 6, textAlign: 'right' }}>{text.length}/2000</AppText>
            )}

            <Pressable
              onPress={send}
              disabled={phase !== 'idle'}
              accessibilityRole="button"
              accessibilityLabel={t('feedback.send')}
              accessibilityState={{ busy: phase === 'sending' }}
              style={({ pressed }) => [styles.sendBtn, { backgroundColor: p.accent, opacity: pressed ? 0.85 : 1 }]}
            >
              <Animated.View style={[styles.sendInner, { opacity: label }]}>
                <Icon name="send" size={20} color={p.onAccent} />
                <AppText weight="medium" style={{ color: p.onAccent, fontSize: 15 }}>
                  {t('feedback.send')}
                </AppText>
              </Animated.View>

              <Animated.View
                pointerEvents="none"
                style={[
                  StyleSheet.absoluteFill,
                  styles.flyLayer,
                  {
                    opacity: fly.interpolate({ inputRange: [0, 0.05, 0.8, 1], outputRange: [0, 1, 1, 0] }),
                    transform: [
                      { translateX: fly.interpolate({ inputRange: [0, 1], outputRange: [0, 170] }) },
                      { translateY: fly.interpolate({ inputRange: [0, 1], outputRange: [0, -90] }) },
                      { scale: fly.interpolate({ inputRange: [0, 1], outputRange: [1, 0.5] }) },
                    ],
                  },
                ]}
              >
                <Icon name="send" size={22} color={p.onAccent} />
              </Animated.View>
            </Pressable>
          </>
        )}
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  topBar: { paddingHorizontal: 16, paddingTop: 12, minHeight: 56, justifyContent: 'center' },
  back: { minWidth: 88, minHeight: 40, flexDirection: 'row', alignItems: 'center' },
  scroll: { paddingHorizontal: 20, paddingTop: 14, paddingBottom: 32 },
  input: { minHeight: 170, borderWidth: 1.5, borderRadius: 16, padding: 14, fontSize: 14, lineHeight: 20, marginTop: 16 },
  sendBtn: { minHeight: 48, borderRadius: 16, alignItems: 'center', justifyContent: 'center', marginTop: 18, overflow: 'visible' },
  sendInner: { flexDirection: 'row', alignItems: 'center', gap: 10 },
  flyLayer: { alignItems: 'center', justifyContent: 'center' },
  sent: { alignItems: 'center', marginTop: 40 },
  checkCircle: { width: 76, height: 76, borderRadius: 38, alignItems: 'center', justifyContent: 'center' },
});
