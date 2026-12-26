export type Mode = 'light' | 'dark';

export type Palette = {
  mode: Mode;
  bg: string;
  card: string;
  sheet: string;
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
  navBorder: string;
  navActive: string;
  navSheen: string;
  danger: string;
  dangerSoft: string;
  ok: string;
  okSoft: string;
  scrim: string;
  tile: string;
  tileBorder: string;
  chipFill: string;
  chipBorder: string;
  chipActive: string;
  onChipActive: string;

  // Warna jenis berkas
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

  // Background
  bg: '#08090C',
  card: 'rgba(25,28,35,0.78)',
  sheet: '#17191F',

  // Border
  border: 'rgba(210,225,245,0.12)',
  divider: 'rgba(210,225,245,0.10)',

  // Text
  text: '#F5F7FA',
  muted: '#9299A5',

  // AirTransfer accent
  accent: '#20BDEB',
  accentSoft: 'rgba(32,189,235,0.14)',
  onAccent: '#021018',

  // Buttons
  btnFill: 'rgba(35,40,49,0.78)',
  btnBorder: 'rgba(190,210,235,0.18)',
  btnBorderOn: '#20BDEB',

  glow: 'transparent',

  // Segmented control
  segBg: 'rgba(30,34,42,0.85)',
  segActive: '#087FA8',
  segActiveBorder: 'rgba(255,255,255,0.10)',

  // Navigation
  nav: 'rgba(18,20,26,0.72)',
  navBorder: 'rgba(255,255,255,0.18)',
  navActive: 'rgba(255,255,255,0.15)',
  navSheen: 'transparent',

  // Status
  danger: '#FF496F',
  dangerSoft: 'rgba(255,73,111,0.14)',
  ok: '#25D6A0',
  okSoft: 'rgba(37,214,160,0.14)',

  scrim: 'rgba(0,0,0,0.76)',

  // Tiles
  tile: 'rgba(35,40,49,0.78)',
  tileBorder: 'rgba(190,210,235,0.14)',

  // Chips
  chipFill: 'rgba(30,34,42,0.82)',
  chipBorder: 'rgba(190,210,235,0.14)',
  chipActive: '#087FA8',
  onChipActive: '#FFFFFF',

  // File types
  tPdf: '#FF6B86',
  tSheet: '#2BC48A',
  tChart: '#EBB360',
  tText: '#3FB6FF',
  tImage: '#2BC4A8',
  tVideo: '#AD97E2',
  tAudio: '#FF7FB5',
  tLink: '#20BDEB',
  tApk: '#FF9A3D',
  tZip: '#3FB6FF',
};

export const PALETTES: Record<Mode, Palette> = {
  light: LIGHT,
  dark: DARK,
};