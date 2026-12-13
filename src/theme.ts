export type Mode = 'light' | 'dark';

export type Palette = {
  mode: Mode;
  bg: string;
  card: string;
  border: string;
  divider: string;
  text: string;
  muted: string;
  accent: string;
  accentSoft: string;
  onAccent: string;
  btnFill: string;
  btnBorder: string;
  btnBorderOn: string;
  glow: string;
  segBg: string;
  segActive: string;
  segActiveBorder: string;
  nav: string;
  danger: string;
  ok: string;
  scrim: string;
  // warna jenis berkas
  tPdf: string;
  tSheet: string;
  tChart: string;
  tText: string;
  tImage: string;
  tVideo: string;
  tLink: string;
  tApk: string;
  tZip: string;
};

export const LIGHT: Palette = {
  mode: 'light',
  bg: '#F8FCFF',
  card: '#FDFFFE',
  border: '#E1E4E5',
  divider: '#D8DFE7',
  text: '#0B1B26',
  muted: '#4B5E6B',
  accent: '#007FAC',
  accentSoft: '#E3F3F9',
  onAccent: '#FFFFFF',
  btnFill: '#F8FCFF',
  btnBorder: '#B6D4DE',
  btnBorderOn: '#8CC3D4',
  glow: '#E5F2F8',
  segBg: '#ECF1F5',
  segActive: '#FFFFFF',
  segActiveBorder: '#E1E4E5',
  nav: '#F9FDFE',
  danger: '#D02B31',
  ok: '#0C8F5B',
  scrim: 'rgba(8,17,24,0.45)',
  tPdf: '#D02B31',
  tSheet: '#0C8F3C',
  tChart: '#E07B00',
  tText: '#007FAC',
  tImage: '#0C9C85',
  tVideo: '#8B5CF6',
  tLink: '#007FAC',
  tApk: '#FF7C00',
  tZip: '#007FAC',
};

export const DARK: Palette = {
  mode: 'dark',
  bg: '#081118',
  card: '#121D23',
  border: '#1D262D',
  divider: '#2D383E',
  text: '#E4EDF2',
  muted: '#93A4AF',
  accent: '#12B5D9',
  accentSoft: '#0E2A33',
  onAccent: '#04141A',
  btnFill: '#131C21',
  btnBorder: '#2F383D',
  btnBorderOn: '#1C6F82',
  glow: '#0A2630',
  segBg: '#19242A',
  segActive: '#19242A',
  segActiveBorder: '#464F56',
  nav: '#081116',
  danger: '#EF6562',
  ok: '#2BC48A',
  scrim: 'rgba(0,0,0,0.6)',
  tPdf: '#EF6562',
  tSheet: '#2BC48A',
  tChart: '#EBB360',
  tText: '#17B3BF',
  tImage: '#2BC4A8',
  tVideo: '#AD97E2',
  tLink: '#12B5D9',
  tApk: '#FF7C00',
  tZip: '#07BDE2',
};

export const PALETTES: Record<Mode, Palette> = { light: LIGHT, dark: DARK };
