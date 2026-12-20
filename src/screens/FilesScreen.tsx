import React, { useMemo, useState } from 'react';
import { Alert, Pressable, ScrollView, StyleSheet, TextInput, View } from 'react-native';
import type { HistoryItem } from '../native';
import { Category, fileCategory, formatSize } from '../format';
import {
  AppText,
  Card,
  Chip,
  Icon,
  IconName,
  IconTile,
  OptionSheet,
  RoundButton,
  ScreenTitle,
  SectionHeader,
  useApp,
} from '../ui/kit';
import { FileRow } from '../ui/Rows';

type Filter = 'all' | Category;
type Sort = 'new' | 'size' | 'name';

const CATS: { id: Category; icon: IconName; label: 'files.photo' | 'files.video' | 'files.doc' | 'files.audio' }[] = [
  { id: 'photo', icon: 'image', label: 'files.photo' },
  { id: 'video', icon: 'video', label: 'files.video' },
  { id: 'doc', icon: 'file_text', label: 'files.doc' },
  { id: 'audio', icon: 'music', label: 'files.audio' },
];

export function FilesScreen({
  history,
  onOpenItem,
  onRemoveItem,
}: {
  history: HistoryItem[];
  onOpenItem: (id: string) => void;
  onRemoveItem: (id: string) => void;
}) {
  const { p, t, lang } = useApp();
  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState<Filter>('all');
  const [sort, setSort] = useState<Sort>('new');
  const [sortOpen, setSortOpen] = useState(false);
  const [showAll, setShowAll] = useState(false);

  // Hanya berkas yang berhasil (link dan transfer gagal tidak dihitung).
  const files = useMemo(
    () => history.filter(i => i.kind !== 'link' && i.status === 'ok'),
    [history],
  );

  const stats = useMemo(() => {
    const out: Record<Category, { n: number; bytes: number }> = {
      photo: { n: 0, bytes: 0 },
      video: { n: 0, bytes: 0 },
      doc: { n: 0, bytes: 0 },
      audio: { n: 0, bytes: 0 },
    };
    for (const f of files) {
      const c = out[fileCategory(f.name, f.mime, f.kind)];
      c.n += 1;
      c.bytes += f.size;
    }
    return out;
  }, [files]);

  const searching = query.trim().length > 0 || filter !== 'all';

  const shown = useMemo(() => {
    const q = query.trim().toLowerCase();
    const list = files.filter(
      f =>
        (filter === 'all' || fileCategory(f.name, f.mime, f.kind) === filter) &&
        (q === '' || f.name.toLowerCase().includes(q)),
    );
    const sorted = [...list];
    if (sort === 'size') {
      sorted.sort((a, b) => b.size - a.size);
    } else if (sort === 'name') {
      sorted.sort((a, b) => a.name.localeCompare(b.name));
    } else {
      sorted.sort((a, b) => b.time - a.time);
    }
    return sorted;
  }, [files, query, filter, sort]);

  const visible = !searching && !showAll ? shown.slice(0, 4) : shown;

  const menu = (item: HistoryItem) =>
    Alert.alert(item.name, undefined, [
      { text: t('history.open'), onPress: () => onOpenItem(item.id) },
      { text: t('files.remove'), style: 'destructive', onPress: () => onRemoveItem(item.id) },
      { text: t('common.cancel'), style: 'cancel' },
    ]);

  const chips: { id: Filter; label: string }[] = [
    { id: 'all', label: t('files.all') },
    { id: 'photo', label: t('files.photo') },
    { id: 'video', label: t('files.video') },
    { id: 'doc', label: t('files.doc') },
    { id: 'audio', label: t('files.audio') },
  ];

  return (
    <ScrollView contentContainerStyle={styles.scroll} showsVerticalScrollIndicator={false} keyboardShouldPersistTaps="handled">
      <ScreenTitle
        title={t('files.title')}
        sub={t('files.sub')}
        right={<RoundButton icon="sliders" onPress={() => setSortOpen(true)} label={t('files.sort')} color={p.accent} />}
      />

      <View style={[styles.search, { backgroundColor: p.card, borderColor: p.border }]}>
        <Icon name="search" size={24} color={p.muted} />
        <TextInput
          value={query}
          onChangeText={setQuery}
          placeholder={t('files.search')}
          placeholderTextColor={p.muted}
          accessibilityLabel={t('files.search')}
          returnKeyType="search"
          style={[styles.input, { color: p.text, fontFamily: 'Roboto-Regular' }]}
        />
        {query ? (
          <Pressable onPress={() => setQuery('')} hitSlop={10} accessibilityRole="button" accessibilityLabel={t('common.cancel')}>
            <Icon name="close" size={22} color={p.muted} />
          </Pressable>
        ) : null}
      </View>

      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.chips}>
        {chips.map(c => (
          <Chip key={c.id} label={c.label} active={filter === c.id} onPress={() => setFilter(c.id)} />
        ))}
      </ScrollView>

      <View style={styles.grid}>
        {CATS.map(c => (
          <Pressable
            key={c.id}
            style={styles.gridCell}
            onPress={() => setFilter(filter === c.id ? 'all' : c.id)}
            accessibilityRole="button"
            accessibilityLabel={t(c.label)}
          >
            <Card
              style={[
                styles.cat,
                filter === c.id ? { borderColor: p.btnBorderOn } : null,
              ]}
            >
              <IconTile icon={c.icon} color={p.accent} size={46} />
              <View style={styles.flex}>
                <AppText weight="medium" numberOfLines={1} style={{ color: p.text, fontSize: 17 }}>
                  {t(c.label)}
                </AppText>
                <AppText numberOfLines={1} style={{ color: p.muted, fontSize: 13, marginTop: 2 }}>
                  {t('files.line', { n: stats[c.id].n, size: formatSize(stats[c.id].bytes, lang) || '0 MB' })}
                </AppText>
              </View>
            </Card>
          </Pressable>
        ))}
      </View>

      <SectionHeader
        title={searching ? t('files.results') : t('files.latest')}
        action={!searching && shown.length > 4 ? (showAll ? t('files.less') : t('files.seeAll')) : undefined}
        onAction={!searching && shown.length > 4 ? () => setShowAll(v => !v) : undefined}
      />

      {files.length === 0 ? (
        <Card style={styles.pad}>
          <AppText style={{ color: p.muted, fontSize: 15, lineHeight: 22 }}>{t('files.empty')}</AppText>
        </Card>
      ) : shown.length === 0 ? (
        <Card style={styles.pad}>
          <AppText style={{ color: p.muted, fontSize: 15 }}>{t('files.noMatch')}</AppText>
        </Card>
      ) : (
        <View style={styles.list}>
          {visible.map(item => (
            <FileRow key={item.id} item={item} onOpen={() => onOpenItem(item.id)} onMenu={() => menu(item)} />
          ))}
        </View>
      )}

      <OptionSheet<Sort>
        visible={sortOpen}
        title={t('files.sort')}
        options={[
          { key: 'new', label: t('files.sortNew') },
          { key: 'size', label: t('files.sortSize') },
          { key: 'name', label: t('files.sortName') },
        ]}
        selected={sort}
        onSelect={k => {
          setSort(k);
          setSortOpen(false);
        }}
        onClose={() => setSortOpen(false)}
      />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, minWidth: 0 },
  scroll: { paddingHorizontal: 20, paddingBottom: 24 },
  search: { marginTop: 20, minHeight: 56, borderRadius: 28, borderWidth: 1, flexDirection: 'row', alignItems: 'center', gap: 12, paddingHorizontal: 18 },
  input: { flex: 1, fontSize: 16.5, paddingVertical: 8 },
  chips: { gap: 10, paddingVertical: 16 },
  grid: { flexDirection: 'row', flexWrap: 'wrap', gap: 12 },
  gridCell: { width: '48.5%' },
  cat: { flexDirection: 'row', alignItems: 'center', gap: 12, padding: 12 },
  list: { gap: 12 },
  pad: { padding: 18 },
});
