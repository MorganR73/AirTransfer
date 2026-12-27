import { NativeModules } from 'react-native';

export type Status = {
  running: boolean;
  state: string;
  message: string;
  gesture: string;
  cameraOn: boolean;
  pendingLink: string | null;
  receivedLink: string | null;
  linkUnseen: boolean;
  historyRev: number;
  pendingFileCount: number;
  pendingFileName: string | null;
  pendingFileSize: number;
  // transfer berkas yang sedang berjalan
  xferActive: boolean;
  xferOut: boolean;
  xferName: string;
  xferPeer: string;
  xferDone: number;
  xferTotal: number;
  xferSpeed: number; // byte/detik
  // statistik dan info perangkat
  totalBytes: number;
  bestSpeed: number; // byte/detik
  deviceName: string;
  peers: string[];
  radiosOff: string[]; // 'bluetooth' | 'wifi' | 'location'
};

export type NativeSettings = {
  language: 'id' | 'en';
  theme: 'system' | 'light' | 'dark';
  folderLabel: string;
  customFolder: boolean;
  wifiLock: boolean;
  appVersion: string;
};

export type HistoryItem = {
  id: string;
  kind: 'image' | 'file' | 'link';
  name: string;
  device: string;
  size: number;
  time: number;
  uri: string | null;
  mime: string;
  url: string | null;
  dir: 'in' | 'out';
  status: 'ok' | 'failed' | 'cancelled';
  error: string;
};

type AirTransferNative = {
  start(): Promise<Status>;
  stop(): Promise<Status>;
  getStatus(): Promise<Status>;
  canDrawOverlays(): Promise<boolean>;
  openOverlaySettings(): Promise<boolean>;
  isIgnoringBatteryOptimizations(): Promise<boolean>;
  requestIgnoreBatteryOptimizations(): Promise<boolean>;
  markLinkSeen(): Promise<boolean>;
  clearPendingLink(): Promise<boolean>;
  clearPendingFiles(): Promise<boolean>;
  getSettings(): Promise<NativeSettings>;
  setSetting(key: 'language' | 'theme' | 'wifi_lock', value: string): Promise<boolean>;
  pickStorageFolder(): Promise<string | null>;
  resetStorageFolder(): Promise<string>;
  getHistory(): Promise<string>;
  removeHistoryItem(id: string): Promise<boolean>;
  clearHistory(): Promise<boolean>;
  openHistoryItem(id: string): Promise<boolean>;
};

export const Native = NativeModules.AirTransfer as AirTransferNative;

export const INITIAL_STATUS: Status = {
  running: false,
  state: 'OFF',
  message: '',
  gesture: 'NONE',
  cameraOn: false,
  pendingLink: null,
  receivedLink: null,
  linkUnseen: false,
  historyRev: 0,
  pendingFileCount: 0,
  pendingFileName: null,
  pendingFileSize: 0,
  xferActive: false,
  xferOut: false,
  xferName: '',
  xferPeer: '',
  xferDone: 0,
  xferTotal: 0,
  xferSpeed: 0,
  totalBytes: 0,
  bestSpeed: 0,
  deviceName: '',
  peers: [],
  radiosOff: [],
};
