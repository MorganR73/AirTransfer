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
  | 'pdf' | 'sheet' | 'chart' | 'text' | 'zip' | 'apk' | 'image' | 'video' | 'link' | 'file';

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
