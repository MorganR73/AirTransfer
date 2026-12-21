export type Mode = 'light' | 'dark';

export type Palette = {
  mode: Mode;
  bg: string;
  card: string;       // kaca (semi-transparan) untuk kartu
  sheet: string;      // solid, untuk dialog dan lembar pilihan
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
  glow: string;       // warna cahaya di tepi kartu
  segBg: string;
  segActive: string;
  segActiveBorder: string;
  nav: string;
  navBorder: string;
  navActive: string;
  navSheen: string;
  danger: string;
  dangerSoft: string;
  ok: string;
  okSoft: string;
  scrim: string;
  tile: string;       // ubin ikon
  tileBorder: string;
  chipFill: string;
  chipBorder: string;
  chipActive: string;
  onChipActive: string;
  // warna jenis berkas
  tPdf: string;
  tSheet: string;
  tChart: string;
  tText: string;
  tImage: string;
  tVideo: string;
  tAudio: string;
  tLink: string;
  tApk: string;
  tZip: string;
};

export const LIGHT: Palette = {
  mode: 'light',
  bg: '#E2EEFD',
  card: 'rgba(255,255,255,0.66)',
  sheet: '#F7FBFF',
  border: 'rgba(255,255,255,0.95)',
  divider: 'rgba(30,90,170,0.12)',
  text: '#0B1F5C',
  muted: '#56709A',
  accent: '#0A8BFF',
  accentSoft: 'rgba(10,139,255,0.12)',
  onAccent: '#FFFFFF',
  btnFill: 'rgba(255,255,255,0.7)',
  btnBorder: 'rgba(90,150,220,0.45)',
  btnBorderOn: '#0A8BFF',
  glow: 'rgba(60,150,255,0.35)',
  segBg: 'rgba(255,255,255,0.6)',
  segActive: '#1E8DFF',
  segActiveBorder: 'rgba(255,255,255,0)',
  nav: 'rgba(255,255,255,0.50)',
  navBorder: 'rgba(255,255,255,0.95)',
  navActive: 'rgba(255,255,255,0.65)',
  navSheen: 'rgba(255,255,255,0.35)',
  danger: '#F2366B',
  dangerSoft: 'rgba(242,54,107,0.10)',
  ok: '#0FB88A',
  okSoft: 'rgba(15,184,138,0.12)',
  scrim: 'rgba(10,25,60,0.4)',
  tile: 'rgba(255,255,255,0.75)',
  tileBorder: 'rgba(150,195,250,0.7)',
  chipFill: 'rgba(255,255,255,0.65)',
  chipBorder: 'rgba(150,195,250,0.7)',
  chipActive: '#1E8DFF',
  onChipActive: '#FFFFFF',
  tPdf: '#E0314F',
  tSheet: '#0C8F3C',
  tChart: '#E07B00',
  tText: '#0A8BFF',
  tImage: '#0C9C85',
  tVideo: '#8B5CF6',
  tAudio: '#E0488B',
  tLink: '#0A8BFF',
  tApk: '#FF7C00',
  tZip: '#0A8BFF',
};

export const DARK: Palette = {
  mode: 'dark',
  bg: '#020B16',
  card: 'rgba(14,38,66,0.62)',
  sheet: '#0E1F36',
  border: 'rgba(70,170,255,0.38)',
  divider: 'rgba(110,170,230,0.16)',
  text: '#F3F8FF',
  muted: '#8FA9C4',
  accent: '#1FC8F5',
  accentSoft: 'rgba(31,200,245,0.14)',
  onAccent: '#021018',
  btnFill: 'rgba(16,36,62,0.7)',
  btnBorder: 'rgba(100,160,220,0.38)',
  btnBorderOn: '#1FC8F5',
  glow: 'rgba(30,140,255,0.55)',
  segBg: 'rgba(12,30,54,0.7)',
  segActive: '#1E9BFF',
  segActiveBorder: 'rgba(255,255,255,0)',
  nav: 'rgba(12,30,58,0.42)',
  navBorder: 'rgba(110,200,255,0.55)',
  navActive: 'rgba(31,200,245,0.10)',
  navSheen: 'rgba(255,255,255,0.05)',
  danger: '#FF3B6B',
  dangerSoft: 'rgba(255,59,107,0.14)',
  ok: '#1DE9B6',
  okSoft: 'rgba(29,233,182,0.14)',
  scrim: 'rgba(0,6,14,0.7)',
  tile: 'rgba(30,110,200,0.22)',
  tileBorder: 'rgba(70,170,255,0.30)',
  chipFill: 'rgba(14,34,60,0.7)',
  chipBorder: 'rgba(90,150,220,0.35)',
  chipActive: '#1E9BFF',
  onChipActive: '#FFFFFF',
  tPdf: '#FF6B86',
  tSheet: '#2BC48A',
  tChart: '#EBB360',
  tText: '#3FB6FF',
  tImage: '#2BC4A8',
  tVideo: '#AD97E2',
  tAudio: '#FF7FB5',
  tLink: '#1FC8F5',
  tApk: '#FF9A3D',
  tZip: '#3FB6FF',
};

export const PALETTES: Record<Mode, Palette> = { light: LIGHT, dark: DARK };
