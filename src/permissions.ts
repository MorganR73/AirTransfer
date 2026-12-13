import { Alert, PermissionsAndroid, Platform } from 'react-native';
import type { Permission } from 'react-native';
import type { TFn } from './i18n';

/** Meminta semua izin runtime. Mengembalikan false bila ada izin wajib yang ditolak. */
export async function requestAllPermissions(t: TFn): Promise<boolean> {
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
    // Foto galeri: untuk mengirim file asli. Di Android 14 pilih "Izinkan semua".
    optional.push(P.READ_MEDIA_IMAGES);
  } else {
    optional.push(P.READ_EXTERNAL_STORAGE);
  }

  if (version >= 31) {
    required.push(P.BLUETOOTH_SCAN, P.BLUETOOTH_CONNECT, P.BLUETOOTH_ADVERTISE);
  }

  // Nearby Connections masih meminta izin lokasi untuk pemindaian BLE. Cukup salah satu.
  const location: Permission[] = [P.ACCESS_COARSE_LOCATION, P.ACCESS_FINE_LOCATION];

  const result = await PermissionsAndroid.requestMultiple([...required, ...location, ...optional]);
  const isGranted = (permission: Permission) => result[permission] === PermissionsAndroid.RESULTS.GRANTED;

  const denied: string[] = required.filter(permission => !isGranted(permission));
  if (!location.some(isGranted)) {
    denied.push('android.permission.LOCATION');
  }

  if (denied.length > 0) {
    Alert.alert(
      t('perm.title'),
      t('perm.body', { list: denied.map(d => d.split('.').pop()).join('\n') }),
    );
    return false;
  }
  return true;
}
