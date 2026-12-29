import type { Lang } from './i18n';

const DAYS: Record<Lang, string[]> = {
  id: ['Min', 'Sen', 'Sel', 'Rab', 'Kam', 'Jum', 'Sab'],
  en: ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'],
};
const MONTHS: Record<Lang, string[]> = {
  id: ['Jan', 'Feb', 'Mar', 'Apr', 'Mei', 'Jun', 'Jul', 'Agu', 'Sep', 'Okt', 'Nov', 'Des'],
  en: ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'],
};

export function formatSize(bytes: number, lang: Lang): string {
  if (!bytes || bytes <= 0) {
    return '';
  }
  const dec = (n: number, digits: number) => {
    const s = n.toFixed(digits);
    return lang === 'id' ? s.replace('.', ',') : s;
  };
  if (bytes >= 1024 ** 3) {
    return dec(bytes / 1024 ** 3, 1) + ' GB';
  }
  if (bytes >= 1024 ** 2) {
    return dec(bytes / 1024 ** 2, 1) + ' MB';
  }
  if (bytes >= 1024) {
    return Math.round(bytes / 1024) + ' KB';
  }
  return bytes + ' B';
}

function clock(d: Date, lang: Lang): string {
  const m = String(d.getMinutes()).padStart(2, '0');
  if (lang === 'id') {
    return String(d.getHours()).padStart(2, '0') + '.' + m;
  }
  const h = d.getHours();
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return h12 + ':' + m + ' ' + (h < 12 ? 'AM' : 'PM');
}

export function formatWhen(ts: number, lang: Lang, today: string, yesterday: string): string {
  const d = new Date(ts);
  const now = new Date();
  const startOf = (x: Date) => new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime();
  const diffDays = Math.round((startOf(now) - startOf(d)) / 86400000);

  if (diffDays === 0) {
    return today + ' · ' + clock(d, lang);
  }
  if (diffDays === 1) {
    return yesterday + ' · ' + clock(d, lang);
  }
  const day = DAYS[lang][d.getDay()];
  const month = MONTHS[lang][d.getMonth()];
  const label = lang === 'id' ? `${day}, ${d.getDate()} ${month}` : `${day}, ${month} ${d.getDate()}`;
  return label + ' · ' + clock(d, lang);
}

export type FileTone =
  | 'pdf' | 'sheet' | 'chart' | 'text' | 'zip' | 'apk' | 'image' | 'video' | 'audio' | 'link' | 'file';

export function fileTone(name: string, mime: string, kind: string): FileTone {
  if (kind === 'link') {
    return 'link';
  }
  const ext = (name.split('.').pop() ?? '').toLowerCase();
  if (kind === 'image' || mime.startsWith('image/')) {
    return 'image';
  }
  if (mime.startsWith('video/') || ['mp4', 'mkv', 'mov', 'avi', 'webm', '3gp'].includes(ext)) {
    return 'video';
  }
  if (mime.startsWith('audio/') || ['mp3', 'm4a', 'aac', 'wav', 'ogg', 'flac', 'opus', 'amr'].includes(ext)) {
    return 'audio';
  }
  if (ext === 'pdf') {
    return 'pdf';
  }
  if (['xls', 'xlsx', 'csv', 'ods', 'tsv'].includes(ext)) {
    return 'sheet';
  }
  if (['ppt', 'pptx', 'odp', 'key'].includes(ext)) {
    return 'chart';
  }
  if (['doc', 'docx', 'txt', 'rtf', 'odt', 'md'].includes(ext)) {
    return 'text';
  }
  if (ext === 'apk' || ext === 'xapk' || ext === 'aab') {
    return 'apk';
  }
  if (['zip', 'rar', '7z', 'tar', 'gz', 'bundle', 'tgz'].includes(ext)) {
    return 'zip';
  }
  return 'file';
}

export type Category = 'photo' | 'video' | 'doc' | 'audio';

/** Kelompok untuk tab Files: foto, video, audio, dan sisanya dihitung sebagai dokumen. */
export function fileCategory(name: string, mime: string, kind: string): Category {
  const tone = fileTone(name, mime, kind);
  if (tone === 'image') {
    return 'photo';
  }
  if (tone === 'video') {
    return 'video';
  }
  if (tone === 'audio') {
    return 'audio';
  }
  return 'doc';
}

/** Seperti formatSize, tetapi nol ditulis "0 MB" (untuk statistik). */
export function formatSizeOrZero(bytes: number, lang: Lang): string {
  if (!bytes || bytes <= 0) {
    return lang === 'id' ? '0 MB' : '0 MB';
  }
  return formatSize(bytes, lang);
}

export function formatSpeed(bytesPerSec: number, lang: Lang): string {
  if (!bytesPerSec || bytesPerSec <= 0) {
    return '0 MB/s';
  }
  const dec = (n: number) => {
    const s = n.toFixed(1);
    return lang === 'id' ? s.replace('.', ',') : s;
  };
  if (bytesPerSec >= 1024 ** 2) {
    return dec(bytesPerSec / 1024 ** 2) + ' MB/s';
  }
  return Math.max(1, Math.round(bytesPerSec / 1024)) + ' KB/s';
}

/** "11,3 / 15,7 MB" */
export function formatProgress(done: number, total: number, lang: Lang): string {
  const dec = (n: number) => {
    const s = n.toFixed(1);
    return lang === 'id' ? s.replace('.', ',') : s;
  };
  if (total >= 1024 ** 3) {
    return dec(done / 1024 ** 3) + ' / ' + dec(total / 1024 ** 3) + ' GB';
  }
  if (total >= 1024 ** 2) {
    return dec(done / 1024 ** 2) + ' / ' + dec(total / 1024 ** 2) + ' MB';
  }
  return Math.round(done / 1024) + ' / ' + Math.round(total / 1024) + ' KB';
}

export function clockOnly(ts: number, lang: Lang): string {
  return clock(new Date(ts), lang);
}

/** Kunci hari (YYYY-MM-DD, waktu lokal) untuk mengelompokkan daftar. */
export function dayKey(ts: number): string {
  const d = new Date(ts);
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}

/** Judul grup: Hari Ini / Kemarin / "Sen, 14 Des". */
export function dayLabel(ts: number, lang: Lang, today: string, yesterday: string): string {
  const d = new Date(ts);
  const now = new Date();
  const startOf = (x: Date) => new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime();
  const diff = Math.round((startOf(now) - startOf(d)) / 86400000);
  if (diff === 0) {
    return today;
  }
  if (diff === 1) {
    return yesterday;
  }
  const day = DAYS[lang][d.getDay()];
  const month = MONTHS[lang][d.getMonth()];
  return lang === 'id' ? `${day}, ${d.getDate()} ${month}` : `${day}, ${month} ${d.getDate()}`;
}

/** Waktu singkat untuk baris daftar: jam bila hari ini, "Kemarin", atau "14 Des". */
export function shortWhen(ts: number, lang: Lang, yesterday: string): string {
  const d = new Date(ts);
  const now = new Date();
  const startOf = (x: Date) => new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime();
  const diff = Math.round((startOf(now) - startOf(d)) / 86400000);
  if (diff === 0) {
    return clock(d, lang);
  }
  if (diff === 1) {
    return yesterday;
  }
  const month = MONTHS[lang][d.getMonth()];
  return lang === 'id' ? `${d.getDate()} ${month}` : `${month} ${d.getDate()}`;
}

/** Kecepatan dalam megabit per detik (1 Mb = 1.000.000 bit). */
export function formatSpeedMbit(bytesPerSec: number, lang: Lang): string {
  const s = (Math.max(0, bytesPerSec || 0) * 8 / 1e6).toFixed(1);
  return (lang === 'id' ? s.replace('.', ',') : s) + ' Mb/s';
}
