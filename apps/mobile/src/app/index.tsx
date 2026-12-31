import {
  QueryClient,
  QueryClientProvider,
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query';
import { BlurTargetView } from 'expo-blur';
import { CalendarDays, Check, ArrowLeft, Plus, Settings2, ArrowDownToLine } from 'lucide-react-native';
import type { ComponentRef } from 'react';
import { useEffect, useRef, useState } from 'react';
import {
  AppState,
  useWindowDimensions,
  BackHandler,
  Platform,
  RefreshControl,
  ScrollView,
  Switch,
  View,
} from 'react-native';
import Animated, {
  FadeIn,
  useSharedValue,
  useDerivedValue,
  useAnimatedScrollHandler,
  useAnimatedStyle,
  interpolateColor,
  withTiming,
} from 'react-native-reanimated';
import { SafeAreaView } from 'react-native-safe-area-context';

import { api, authClient, ApiError, bootstrap, origin, storage } from '../api';
import { deviceBook } from '../device-book';
import { AccountForm, ChangeForm, TransactionForm } from '../forms';
import { ImportReview } from '../import-review';
import { labels, journalQuery, zones, type Zone, type Account, type Category, type Entry } from '../ledger';
import { Login } from '../login';
import { Oyen } from '../mascot';
import { Dock, Workspace, tabs, type Tab } from '../navigation';
import { project } from '../outbox';
import { OyenStudio } from '../oyen-studio';
import { Planning } from '../planning';
import { SyncPanel, useBookSync } from '../sync';
import { panelShape, pocketTone } from '../ui';
import {
  Tap,
  Accent,
  accents,
  Button,
  Brand,
  Card,
  Choices,
  Field,
  Notice,
  Sheet,
  T,
  s,
  colors,
  Loading,
  space,
} from '../ui';
import { Balance, BalanceHistory, Detail, Entries } from '../views';
import { WalletStack } from '../wallet';
import { WidgetEditor } from '../widget-editor';
import { defaultWidgets, readWidgets, type Placement } from '../widgets';

function Wait({ error, retry }: { error?: string; retry?: () => void }) {
  return (
    <SafeAreaView style={[s.screen, { justifyContent: 'center' }]}>
      <View style={s.body}>
        <Brand />
        {error ? (
          <>
            <Notice message={error} />
            {retry && <Button title="Coba lagi" onPress={retry} />}
          </>
        ) : (
          <Loading />
        )}
      </View>
    </SafeAreaView>
  );
}
export default function Index() {
  return deviceBook ? <BookSession id="local-v1" /> : <ConnectedBook />;
}
function ConnectedBook() {
  const session = authClient().useSession();
  const id = session.data?.user.id;
  if (session.isPending) return <Wait />;
  if (session.error && !id) return <Wait error="Server Lajur tidak terhubung." retry={() => session.refetch()} />;
  return id ? <BookSession key={id} id={id} /> : <Login />;
}

// Keep a single cache for the lifetime of this authenticated book. A session
// change unmounts it. Clearing a shared cache while observers are mounted can
// leave the account and journal displaying data from before a recovered POST.
function BookSession({ id }: { id: string }) {
  const [client] = useState(
    () =>
      new QueryClient({
        defaultOptions: { queries: { retry: 1, staleTime: 15000 }, mutations: { retry: false } },
      }),
  );
  return (
    <QueryClientProvider client={client}>
      <Book id={id} />
    </QueryClientProvider>
  );
}
type Overlay =
  | 'import'
  | 'repay'
  | 'plan'
  | 'widgets'
  | 'settings'
  | 'account'
  | 'transaction'
  | 'detail'
  | 'refund'
  | 'edit'
  | 'confirm'
  | 'visibility';
const pageSize = 25;
function Book({ id }: { id: string }) {
  const cache = useQueryClient();
  const target = useRef<ComponentRef<typeof View>>(null);
  const [tab, setTab] = useState<Tab | 'plans'>('home');
  const originTab = useRef<Tab>('home');
  const scroll = useRef<ComponentRef<typeof ScrollView>>(null);
  const depth = useSharedValue(0);
  const current = useSharedValue(0);
  const drift = useSharedValue(0);
  const [scheme, setScheme] = useState<keyof typeof accents>('vivid');
  const accent = accents[scheme];
  const palette = useMutation({
    networkMode: 'always',
    scope: { id: 'lajur.accent' },
    mutationFn: (next: keyof typeof accents) => storage.write('lajur.accent', next),
    onSuccess: (_, next) => setScheme(next),
  });
  const [lights, setLights] = useState(true);
  const lighting = useMutation({
    scope: { id: 'lajur.lights' },
    mutationFn: (next: boolean) => storage.write('lajur.lights', next ? null : 'off'),
    onSuccess: (_, next) => setLights(next),
  });
  const [water, setWater] = useState(false);
  const [swipe, setSwipe] = useState(true);
  const { width: windowWidth, height: windowHeight } = useWindowDimensions();
  const [recentFirst] = useState(windowHeight < 790);

  const onScroll = useAnimatedScrollHandler({
    onScroll: (e) => {
      depth.value = Math.max(0, Math.min(1, e.contentOffset.y / 112));
      if (water) current.value = e.contentOffset.y / 1250;
    },
    onMomentumEnd: () => {
      if (water) drift.value = withTiming(drift.value + 1, { duration: 4380 });
    },
  });
  const turns = useDerivedValue(() => current.value + drift.value);
  useEffect(() => {
    if (tab === 'home') depth.set(0);
  }, [tab, depth]);
  const selectTab = (next: Tab) => {
    if (next !== tab && water) drift.value = withTiming(drift.value + 1, { duration: 4380 });
    setTab(next);
  };

  const [overlay, show] = useState<Overlay>();
  const [planDate, setPlanDate] = useState<string>();
  const [loan, setLoan] = useState<Account>();
  const [detail, setDetail] = useState<Entry>();
  const [filter, filterBy] = useState('');
  // A card is presentation state for this book, never the selected transaction source.
  const [frontCard, setFrontCard] = useState<string>();
  const [search, setSearch] = useState('');
  const [query, setQuery] = useState('');
  const [hidden, hide] = useState(true);
  const [zone, setZone] = useState<Zone>('WIB');
  const [actor, setActor] = useState<number>();
  const sync = useBookSync(id, actor, () => show(undefined));
  const pending = sync.head;
  const key = 'lajur.' + id + '.pending';
  const privacyKey = 'lajur.' + encodeURIComponent(origin).replace(/%/g, '_') + '.' + id + '.hidden';
  const widgetKey = privacyKey.replace(/hidden$/, 'widgets');
  const [layout, setLayout] = useState(() => defaultWidgets(!!deviceBook, recentFirst));
  const [planKind, setPlanKind] = useState<'budgets' | 'subscriptions'>('budgets');
  const privacy = useMutation({
    networkMode: 'always',
    scope: { id: privacyKey },
    mutationFn: (next: boolean) => storage.write(privacyKey, next ? '1' : null),
    onMutate: (next) => {
      if (next) hide(true);
    },
    onSuccess: (_, next) => hide(next),
  });
  const init = useQuery({
    queryKey: ['user', id],
    staleTime: Infinity,
    gcTime: 0,
    retry: false,
    queryFn: async () => {
      await sync.initialize();
      const saved = await storage.read('lajur.accent');
      setScheme(saved === 'white' || saved === 'blue' ? saved : 'vivid');
      setLights((await storage.read('lajur.lights')) !== 'off');
      setWater((await storage.read('lajur.dock')) === 'water');
      setSwipe((await storage.read('lajur.swipe')) !== 'off');
      setLayout(readWidgets(await storage.read(widgetKey), !!deviceBook, recentFirst));
      hide((await storage.read(privacyKey)) !== null);
      const [profile, tz] = deviceBook
        ? ([{ id: 0 }, await storage.read(key + '.zone')] as const)
        : await Promise.all([
            bootstrap(),
            api<{ timezone?: Zone }>('/user/settings').then((settings) => settings.timezone),
          ]);
      if (tz && Object.hasOwn(zones, tz)) setZone(tz as Zone);

      setActor(profile.id);
      return profile;
    },
  });
  const enabled = !!init.data;
  const accounts = useQuery({
    queryKey: ['book', id, 'accounts'],
    queryFn: async () => (deviceBook ? deviceBook.accounts() : api<Account[]>('/accounts')),
    enabled,
  });
  const categories = useQuery({
    queryKey: ['book', id, 'categories'],
    queryFn: async () =>
      deviceBook
        ? Object.entries(labels).map(([key, name]) => ({ id: key, name, key, parentId: null }))
        : api<Category[]>('/categories'),
    enabled,
  });
  const list = journalQuery(tab === 'journal' ? query : '', tab === 'journal' ? filter : '');
  const journal = useInfiniteQuery({
    queryKey: ['book', id, 'journal', list],
    enabled: enabled && (tab === 'home' || tab === 'journal'),
    initialPageParam: 0,
    queryFn: async ({ pageParam }) =>
      deviceBook
        ? deviceBook.entries(list, pageSize, pageParam)
        : api<Entry[]>('/transactions?' + list + '&limit=' + pageSize + '&offset=' + pageParam, undefined, {
            'X-Lajur-Review': '1',
          }),
    getNextPageParam: (last, pages) => (last.length === pageSize ? pages.length * pageSize : undefined),
  });
  function refresh() {
    return cache.invalidateQueries({ queryKey: ['book'] });
  }
  useEffect(() => {
    const t = setTimeout(() => setQuery(search), 280);
    return () => clearTimeout(t);
  }, [search]);
  useEffect(() => {
    const sub = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        void cache.invalidateQueries({ queryKey: ['book'] });
        if (!deviceBook) void authClient().getSession();
      }
    });
    return () => sub.remove();
  }, [cache]);
  useEffect(() => {
    if (Platform.OS !== 'android') return;
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      if (tab === 'home') return false;
      setTab(tab === 'plans' ? originTab.current : 'home');
      return true;
    });
    return () => sub.remove();
  }, [tab]);
  const zoneChange = useMutation({
    mutationFn: async (timezone: Zone) => {
      if (deviceBook) await storage.write(key + '.zone', timezone);
      else {
        const saved = await api<{ timezone: Zone }>('/user/settings', { timezone }, {}, 'PATCH');
        if (saved.timezone !== timezone) throw Error('Zona waktu belum tersimpan.');
      }
      return timezone;
    },
    onSuccess: setZone,
  });
  const logout = useMutation({
    mutationFn: async () => {
      const result = await authClient().signOut();
      if (result.error) throw new Error('Keluar gagal. Coba lagi.');
    },
  });
  const error = init.error ?? accounts.error ?? categories.error ?? journal.error;
  useEffect(() => {
    if (error instanceof ApiError && error.status === 401) void authClient().signOut();
  }, [error, cache]);
  const home = tab === 'home';
  const flush =
    home && windowWidth <= 560 && layout[0]?.id === 'balance-trend' && !error && !privacy.isError && !pending;
  const blueField = pocketTone(accent);
  const crown = useAnimatedStyle(() => ({
    backgroundColor: flush ? interpolateColor(depth.value, [0, 1], [blueField, colors.bg]) : colors.bg,
  }));
  if (init.error || (!accounts.data && accounts.error))
    return (
      <Wait
        error={error?.message}
        retry={() => {
          void init.refetch();
          void refresh();
        }}
      />
    );
  if (!init.data || !accounts.data) return <Wait />;
  const all = accounts.data.filter(
    (a) => a.userId === init.data.id && a.status === 'active' && a.currencyCode === 'IDR',
  );
  const usable = all.filter(
    (a) =>
      a.type === 'system' &&
      !['loan', 'vehicle', 'investment'].includes(a.accountCategory) &&
      Number.isSafeInteger(a.currentBalance),
  );
  const total = all.filter((a) => !a.excludeFromStats).reduce((sum, a) => sum + a.currentBalance, 0);
  const rows = journal.data?.pages.flat() ?? [];
  const close = () => show(undefined);
  const openJournal = (a = '') => {
    setSearch('');
    setQuery('');
    filterBy(a);
    setTab('journal');
  };
  const filteredAccount = usable.find((a) => a.id === filter);
  const selectedAccount = usable.find((a) => a.id === detail?.accountId);
  const create = () => show('account');
  const add = () => show(usable.length ? 'transaction' : 'account');
  const plannedAccounts = project(usable, sync.queue);
  return (
    <Accent.Provider value={accent}>
      <View style={s.screen}>
        {/* The Android window extends behind the system bars. Only content takes insets. */}
        <SafeAreaView style={s.grow}>
          <Animated.View
            pointerEvents="none"
            style={[{ position: 'absolute', left: 0, right: 0, top: 0, height: '50%' }, crown]}
          />
          <View
            testID="book-header"
            style={[
              s.body,
              s.spread,
              {
                paddingHorizontal: home ? space.lg : space.xl,
                paddingVertical: home ? 2 : space.sm,
                gap: home ? space.xs : space.sm,
              },
            ]}
          >
            {tab === 'plans' ? (
              <>
                <Button
                  iconOnly
                  title="Kembali"
                  icon={ArrowLeft}
                  variant="soft"
                  onPress={() => setTab(originTab.current)}
                />
                <T face="title" style={{ flexShrink: 1 }}>
                  Rencana
                </T>
              </>
            ) : home ? (
              <Brand compact />
            ) : (
              <T face="title" style={{ flexShrink: 1 }}>
                {tabs[tab].title}
              </T>
            )}
            {home && <View style={s.grow} />}
            {home ? (
              <T
                face="label"
                tone={flush ? colors.text : colors.muted}
                style={{ flexShrink: 1, fontSize: 10, letterSpacing: 0.4, marginRight: space.xs }}
              >
                {deviceBook ? 'UJI OFFLINE' : __DEV__ ? 'SERVER UJI' : ''}
              </T>
            ) : (
              <View style={[s.grow, { minWidth: 64 }]}>
                <Oyen roam size={36} nap={hidden} pending={!!pending} joy={sync.posted} />
              </View>
            )}
            <View style={[s.row, { gap: 0 }]}>
              {home && (
                <View
                  pointerEvents="none"
                  style={{
                    position: 'absolute',
                    left: 1,
                    right: 1,
                    top: 5,
                    bottom: 5,
                    backgroundColor: flush ? '#00000032' : colors.raised,
                    borderRadius: 24,
                  }}
                />
              )}
              {tab !== 'plans' && (
                <Button
                  title="Rencana"
                  iconOnly
                  icon={CalendarDays}
                  variant={home ? 'link' : 'soft'}
                  onPress={() => {
                    setPlanKind('budgets');
                    originTab.current = tab;
                    setTab('plans');
                  }}
                />
              )}
              <Button
                title="Pengaturan"
                icon={Settings2}
                iconOnly
                variant={home ? 'link' : 'soft'}
                onPress={() => show('settings')}
              />
            </View>
          </View>
          <View style={[s.grow, { backgroundColor: colors.bg }]}>
            <BlurTargetView ref={target} style={s.grow}>
              <Workspace
                tab={tab === 'plans' ? originTab.current : tab}
                select={selectTab}
                enabled={tab !== 'plans' && !overlay && swipe}
              >
                <Animated.View key={tab} entering={FadeIn.duration(140)} style={s.grow}>
                  <Animated.ScrollView
                    ref={scroll}
                    onScroll={water || home ? onScroll : undefined}
                    scrollEventThrottle={16}
                    contentContainerStyle={[
                      s.body,
                      { paddingBottom: tab === 'plans' ? 36 : 102, paddingTop: flush ? 0 : home ? space.xs : space.sm },
                    ]}
                    keyboardShouldPersistTaps="handled"
                    refreshControl={
                      <RefreshControl refreshing={accounts.isRefetching} tintColor={colors.mint} onRefresh={refresh} />
                    }
                  >
                    <Notice message={error?.message} />
                    {privacy.isError && <Notice message="Pengaturan saldo belum tersimpan. Coba lagi." />}
                    <SyncPanel sync={sync} accounts={all} hidden={hidden} />
                    {(home || tab === 'analysis') && (
                      <Balance
                        flush={flush}
                        layout={layout}
                        edit={() => show('widgets')}
                        plan={(kind) => {
                          setPlanKind(kind);
                          originTab.current = 'home';
                          setTab('plans');
                        }}
                        recent={
                          all.length ? (
                            <View style={{ ...panelShape, backgroundColor: colors.panel, paddingBottom: 4 }}>
                              <View style={[s.spread, { paddingHorizontal: space.lg, minHeight: 62 }]}>
                                <View style={s.grow}>
                                  <T face="section">Transaksi terbaru</T>
                                  <T face="caption" tone={colors.muted}>
                                    Semua waktu
                                  </T>
                                </View>
                                <Tap
                                  feedback
                                  accessibilityRole="button"
                                  accessibilityLabel="Lihat semua"
                                  onPress={() => openJournal()}
                                  style={s.touch}
                                >
                                  <View
                                    style={{
                                      minHeight: 36,
                                      justifyContent: 'center',
                                      paddingHorizontal: space.md,
                                      backgroundColor: colors.border,
                                      borderRadius: 24,
                                    }}
                                  >
                                    <T face="tile" tone={colors.text}>
                                      Lihat semua
                                    </T>
                                  </View>
                                </Tap>
                              </View>
                              {journal.isPending ? (
                                <Loading />
                              ) : (
                                <Entries
                                  recent
                                  rows={rows.slice(0, 5)}
                                  accounts={all}
                                  categories={categories.data ?? []}
                                  hidden={hidden}
                                  zone={zone}
                                  select={(row) => {
                                    setDetail(row);
                                    show('detail');
                                  }}
                                />
                              )}
                            </View>
                          ) : null
                        }
                        accounts={all}
                        lights={lights}
                        openAccount={(accountId) => {
                          setFrontCard(accountId);
                          selectTab('accounts');
                        }}
                        joy={sync.posted}
                        pending={!!pending}
                        standalone={tab === 'analysis'}
                        categories={categories.data ?? []}
                        accountIds={all
                          .filter((a) => !a.excludeFromStats)
                          .map((a) => a.id)
                          .join(',')}
                        total={total}
                        zone={zone}
                        hidden={hidden}
                        toggle={() => {
                          if (!privacy.isPending) privacy.mutate(!hidden);
                        }}
                      />
                    )}
                    {tab === 'analysis' ? null : tab === 'plans' ? (
                      <Planning
                        initialKind={planKind}
                        categories={categories.data ?? []}
                        owner={init.data.id}
                        balancesReady={accounts.isSuccess && !accounts.isFetching}
                        accounts={usable}
                        hidden={hidden}
                        zone={zone}
                        repay={
                          pending || sync.blocked
                            ? undefined
                            : (target) => {
                                setLoan(target);
                                show('repay');
                              }
                        }
                        confirm={
                          pending || sync.busy
                            ? undefined
                            : (row) => {
                                setDetail(row);
                                show('confirm');
                              }
                        }
                        plan={
                          sync.blocked
                            ? undefined
                            : (date) => {
                                setPlanDate(date);
                                show('plan');
                              }
                        }
                        refresh={refresh}
                      />
                    ) : !all.length ? (
                      <Card style={panelShape}>
                        <T face="section">Rekening pertama</T>
                        <T tone={colors.muted}>Mulai dengan saldo tunai, bank, atau e-wallet.</T>
                        <Button title="Tambah rekening" onPress={create} icon={Plus} />
                      </Card>
                    ) : home ? null : tab === 'accounts' ? (
                      <WalletStack
                        lights={lights}
                        accounts={all}
                        id={frontCard}
                        choose={setFrontCard}
                        hidden={hidden}
                        open={openJournal}
                        create={create}
                      />
                    ) : (
                      <>
                        <Field
                          title="Cari di jurnal"
                          placeholder="Catatan atau nominal rupiah"
                          value={search}
                          onChangeText={setSearch}
                          maxLength={80}
                        />
                        <Choices
                          value={filter}
                          select={filterBy}
                          items={{ '': 'Semua', ...Object.fromEntries(all.map((a) => [a.id, a.name])) }}
                        />
                        {!deviceBook && usable.length > 0 && (
                          <Button
                            title="Impor mutasi"
                            icon={ArrowDownToLine}
                            variant="soft"
                            disabled={!!pending || sync.blocked}
                            onPress={() => show('import')}
                          />
                        )}
                        {filteredAccount && (
                          <BalanceHistory
                            key={filteredAccount.id}
                            account={filteredAccount}
                            zone={zone}
                            hidden={hidden}
                          />
                        )}
                        {journal.isPending ? (
                          <Loading />
                        ) : (
                          <Entries
                            rows={rows}
                            accounts={all}
                            categories={categories.data ?? []}
                            hidden={hidden}
                            zone={zone}
                            select={(row) => {
                              setDetail(row);
                              show('detail');
                            }}
                          />
                        )}
                        {journal.hasNextPage && (
                          <Button
                            variant="soft"
                            title="Muat lagi"
                            disabled={journal.isFetchingNextPage}
                            onPress={() => journal.fetchNextPage()}
                          />
                        )}
                      </>
                    )}
                  </Animated.ScrollView>
                </Animated.View>
              </Workspace>
            </BlurTargetView>
            {tab !== 'plans' && (
              <Dock
                lights={lights}
                target={target}
                tab={tab}
                select={selectTab}
                top={(animated) => scroll.current?.scrollTo({ y: 0, animated })}
                water={water}
                current={turns}
                add={add}
                disabled={sync.blocked}
                label={usable.length ? 'Tambah transaksi' : 'Buat rekening'}
              />
            )}
          </View>
          {overlay === 'widgets' && (
            <WidgetEditor
              initial={layout}
              recentFirst={recentFirst}
              close={close}
              save={async (next: Placement[]) => {
                await storage.write(widgetKey, JSON.stringify(next));
                setLayout(next);
                close();
              }}
            />
          )}
          {overlay === 'settings' && (
            <Sheet title="Pengaturan" close={close} companion={false}>
              {(deviceBook || __DEV__) && (
                <T face="label" tone={colors.muted}>
                  {deviceBook ? 'UJI OFFLINE' : 'SERVER UJI'} · DATA CONTOH
                </T>
              )}
              <View style={[s.spread, { minHeight: 48 }]}>
                <View style={s.grow}>
                  <T face="button">Efek cahaya</T>
                  <T face="caption" tone={colors.muted}>
                    Pantulan kartu saat bergerak
                  </T>
                </View>
                <Switch
                  accessibilityLabel="Efek cahaya"
                  value={lights}
                  thumbColor={lights ? accent.glyph : colors.paper}
                  disabled={lighting.isPending}
                  trackColor={{ false: colors.raised, true: accent.action }}
                  onValueChange={(value) => lighting.mutate(value)}
                />
              </View>
              {lighting.isError && <Notice message="Pilihan cahaya belum tersimpan. Coba lagi." />}
              <View
                accessibilityRole="radiogroup"
                accessibilityLabel="Aksen Dasbor"
                style={[s.spread, { flexWrap: 'wrap' }]}
              >
                <T face="button">Aksen Dasbor</T>
                <View style={[s.row, { flexWrap: 'wrap' }]}>
                  {(['vivid', 'blue', 'white'] as const).map((key) => {
                    const active = key === scheme;
                    const label = key === 'vivid' ? 'Warna' : key === 'blue' ? 'Biru' : 'Putih';
                    return (
                      <Tap
                        key={key}
                        accessibilityRole="radio"
                        accessibilityLabel={'Aksen ' + label}
                        aria-checked={active}
                        disabled={palette.isPending}
                        onPress={() => {
                          if (!active) palette.mutate(key);
                        }}
                        style={[
                          s.touch,
                          {
                            borderRadius: 28,
                            paddingHorizontal: space.md,
                            backgroundColor: active ? accents[key].action : colors.raised,
                          },
                        ]}
                      >
                        {active && <Check size={16} color={accents[key].glyph} />}
                        <T face="button" tone={active ? accents[key].glyph : colors.text}>
                          {label}
                        </T>
                      </Tap>
                    );
                  })}
                </View>
              </View>
              {palette.isError && <Notice message="Pilihan aksen belum tersimpan. Coba lagi." />}
              <Button title="Susun widget Dasbor" variant="soft" onPress={() => show('widgets')} />
              <OyenStudio />
              <Choices
                title="Navigasi"
                items={{ glass: 'Kaca', water: 'Air' }}
                value={water ? 'water' : 'glass'}
                select={(v) => {
                  setWater(v === 'water');
                  void storage.write('lajur.dock', v).catch(() => undefined);
                }}
              />
              <Choices
                title="Geser halaman"
                items={{ on: 'Aktif', off: 'Nonaktif' }}
                value={swipe ? 'on' : 'off'}
                select={(v) => {
                  setSwipe(v === 'on');
                  void storage.write('lajur.swipe', v).catch(() => undefined);
                }}
              />
              <Choices
                title="Zona waktu jurnal"
                value={zone}
                items={Object.fromEntries(Object.keys(zones).map((k) => [k, k]))}
                select={(k) => {
                  if (!zoneChange.isPending && k !== zone) zoneChange.mutate(k as Zone);
                }}
              />
              <Notice message={zoneChange.error?.message} />
              <T tone={colors.muted}>
                {zoneChange.isPending ? 'Menyimpan zona waktu…' : 'Indonesia · Rupiah (IDR) · ' + zone}
              </T>
              {deviceBook ? (
                <T>
                  Data uji tersimpan di HP ini saja. Jangan masukkan data pribadi. Buku ini tidak akan dikirim ke
                  server.
                </T>
              ) : (
                <>
                  <Notice message={logout.error?.message} />
                  <Button
                    variant="soft"
                    title="Keluar"
                    disabled={logout.isPending || sync.busy || zoneChange.isPending}
                    onPress={() => logout.mutate()}
                  />
                </>
              )}
            </Sheet>
          )}
          {overlay === 'account' && (
            <AccountForm
              hidden={hidden}
              close={close}
              done={() => {
                close();
                void refresh();
              }}
            />
          )}
          {overlay === 'detail' && detail && (
            <Sheet title="Detail transaksi" close={close} concealed={hidden} companion={false}>
              <Detail
                entry={detail}
                account={selectedAccount}
                category={categories.data?.find((c) => c.id === detail.categoryId)}
                visibility={() => show('visibility')}
                edit={
                  selectedAccount && !pending && detail.reviewVersion && detail.transferNature === 'not_transfer'
                    ? () => show('edit')
                    : undefined
                }
                zone={zone}
                refund={() => {
                  if (!pending) show('refund');
                }}
              />
            </Sheet>
          )}
          {(overlay === 'edit' || overlay === 'visibility' || overlay === 'confirm') && detail && selectedAccount && (
            <ChangeForm
              hidden={hidden}
              entry={detail}
              account={selectedAccount}
              confirm={overlay === 'confirm'}
              visibility={overlay === 'visibility'}
              zone={zone}
              close={close}
              save={sync.save}
            />
          )}
          {overlay === 'import' && (
            <ImportReview
              accounts={usable}
              categories={categories.data ?? []}
              initial={usable.some((a) => a.id === filter) ? filter : ''}
              zone={zone}
              hidden={hidden}
              close={close}
              refresh={refresh}
              enabled={!pending && !sync.blocked}
            />
          )}
          {(overlay === 'repay' || overlay === 'transaction' || overlay === 'plan' || overlay === 'refund') && (
            <TransactionForm
              lights={lights}
              hidden={hidden}
              zone={zone}
              loan={overlay === 'repay' ? loan : undefined}
              planDate={planDate}
              planning={overlay === 'plan'}
              accounts={plannedAccounts}
              projected={!!pending}
              categories={categories.data ?? []}
              initial={tab === 'journal' && usable.some((a) => a.id === filter) ? filter : ''}
              refund={overlay === 'refund' ? detail : undefined}
              close={close}
              save={sync.save}
            />
          )}
        </SafeAreaView>
      </View>
    </Accent.Provider>
  );
}
