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
  bg: '#F4F7FC',
  card: '#FFFFFF',
  sheet: '#FFFFFF',
  border: '#E4EAF2',
  divider: 'rgba(30,90,170,0.12)',
  text: '#0B1F5C',
  muted: '#56709A',
  accent: '#087FE5',
  accentSoft: 'rgba(10,139,255,0.12)',
  onAccent: '#FFFFFF',
  btnFill: '#F1F5F9',
  btnBorder: 'rgba(90,150,220,0.45)',
  btnBorderOn: '#0A8BFF',
  glow: 'transparent',
  segBg: '#E8EEF5',
  segActive: '#1E8DFF',
  segActiveBorder: 'rgba(255,255,255,0)',
  nav: '#FFFFFF',
  navBorder: '#E1E7EF',
  navActive: '#E5F4FF',
  navSheen: 'transparent',
  danger: '#F2366B',
  dangerSoft: 'rgba(242,54,107,0.10)',
  ok: '#0FB88A',
  okSoft: 'rgba(15,184,138,0.12)',
  scrim: 'rgba(10,25,60,0.4)',
  tile: '#E8F4FF',
  tileBorder: '#D5E8FA',
  chipFill: '#FFFFFF',
  chipBorder: '#D8E2EE',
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
  bg: '#080F1D',
  card: '#111D30',
  sheet: '#182438',
  border: '#22334A',
  divider: 'rgba(110,170,230,0.16)',
  text: '#F3F8FF',
  muted: '#8FA9C4',
  accent: '#20BDEB',
  accentSoft: 'rgba(31,200,245,0.14)',
  onAccent: '#021018',
  btnFill: '#1D2A3D',
  btnBorder: 'rgba(100,160,220,0.38)',
  btnBorderOn: '#1FC8F5',
  glow: 'transparent',
  segBg: '#1B293B',
  segActive: '#1E9BFF',
  segActiveBorder: 'rgba(255,255,255,0)',
  nav: '#151F30',
  navBorder: '#26364B',
  navActive: '#12364A',
  navSheen: 'transparent',
  danger: '#FF3B6B',
  dangerSoft: 'rgba(255,59,107,0.14)',
  ok: '#1DE9B6',
  okSoft: 'rgba(29,233,182,0.14)',
  scrim: 'rgba(0,6,14,0.7)',
  tile: '#1B344A',
  tileBorder: '#29445D',
  chipFill: '#182438',
  chipBorder: '#30435A',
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
