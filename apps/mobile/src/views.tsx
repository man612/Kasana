import { useQuery } from '@tanstack/react-query';
import {
  ArrowDownLeft,
  FlipHorizontal2,
  ChevronRight,
  Utensils,
  ShoppingBag,
  House,
  BusFront,
  CarFront,
  Sprout,
  Phone,
  ReceiptText,
  ChartCandlestick,
  Banknote,
  type LucideIcon,
  ArrowUpRight,
  ArrowLeftRight,
  LayoutDashboard,
  BookOpen,
  Eye,
  EyeOff,
} from 'lucide-react-native';
import { useContext, useState, type ReactNode } from 'react';
import { View, useWindowDimensions } from 'react-native';

import { api } from './api';
import { BalancePocket } from './balance-pocket';
import { MonthNav } from './calendar';
import { CashFlow, CompareMonths, DotFlow } from './cash-flow';
import { Spending, HistoryLine } from './charts';
import { deviceBook } from './device-book';
import { FlipLedger } from './kinetik-ledger';
import { CashTicks } from './kinetik-ledger';
import {
  categoryName,
  money,
  payments,
  localTime,
  period,
  zones,
  type MonthlyBalance,
  type Zone,
  type Account,
  type Category,
  type Entry,
  type Summary,
} from './ledger';
import { CategoryDial } from './ledger-edge';
import { Oyen, Companion } from './mascot';
import { accents, ink, spendingScale, widgetTone } from './ui';
import { Loading } from './ui';
import {
  Amount,
  Empty,
  Tap,
  Button,
  Card,
  Choices,
  Enter,
  Sheet,
  T,
  s,
  space,
  sizes,
  Accent,
  colors,
  radius,
  Notice,
} from './ui';
import { Wealth } from './wealth';
import { SummaryTile } from './widget-editor';
import { dashboardRows, type Placement, type WidgetId } from './widgets';
export function Balance({
  layout,
  recent,
  edit,
  plan,
  accounts,
  lights,
  openAccount,
  standalone,
  joy,
  pending,
  total,
  zone,
  hidden,
  toggle,
  accountIds,
  categories,
}: {
  layout: Placement[];
  recent: ReactNode;
  edit: () => void;
  plan: (kind: 'subscriptions' | 'budgets') => void;
  accounts: Account[];
  lights: boolean;
  openAccount: (id: string) => void;
  categories: Category[];
  accountIds: string;
  standalone: boolean;
  joy: number;
  pending: boolean;
  total: number;
  zone: Zone;
  hidden: boolean;
  toggle: () => void;
}) {
  const accent = useContext(Accent);
  const { look } = useContext(Companion);
  const [analysis, setAnalysis] = useState('expense');
  const [compare, turn] = useState(false);
  const comparing = compare && !hidden && !!accountIds && !deviceBook;
  const [expanded, expand] = useState(false);
  const [offset, setOffset] = useState(0);
  const span = period(new Date().toISOString(), zone, offset);
  const summary = useQuery({
    queryKey: ['book', 'summary', span, accountIds],
    enabled: !!accountIds,
    queryFn: async () =>
      deviceBook
        ? deviceBook.summary(span.from, span.to)
        : api<Summary>(
            '/transactions/summary?' +
              new URLSearchParams({
                ...span,
                accountIds,
                excludeTransfer: 'true',
                isPlanned: 'false',
                excludeBalanceAdjustments: 'true',
              }),
          ),
  });
  const breakdown = useQuery({
    queryKey: ['book', 'breakdown', accountIds, span],
    enabled:
      !!accountIds &&
      (((expanded || standalone) && analysis === 'expense') ||
        (!standalone && !hidden && layout.some((item) => item.id === 'spending-categories'))),
    queryFn: async (): Promise<Record<string, { name: string; amount: number }>> =>
      deviceBook
        ? deviceBook.spending(span.from, span.to)
        : api(
            '/stats/spendings-by-categories?' +
              new URLSearchParams({ ...span, accountIds, type: 'expense', excludePlanned: 'true' }),
            undefined,
            { 'X-Timezone': zone },
          ),
  });
  const spending = Object.entries(breakdown.data ?? {})
    .filter(([, r]) => r.amount > 0)
    .sort(([, a], [, b]) => b.amount - a.amount);
  const slices = spending.map(([id, row], i) => {
    const category = categories.find((c) => c.id === id);
    return {
      id,
      tone: accent === accents.vivid ? spendingScale[i % spendingScale.length] : undefined,
      amount: row.amount,
      name: category ? categoryName(category) : row.name,
    };
  });
  const show = (v?: number) => (hidden ? '••••••' : v === undefined ? '—' : money(v));
  const { width, fontScale } = useWindowDimensions();
  const narrow = width / fontScale < 375;
  const compareAvailable = !!accountIds && !hidden && !deviceBook;
  const stacked =
    Math.max(show(summary.data?.income).length, show(summary.data?.expense).length, 7) * 11 * fontScale >
    (Math.min(width, 560) - 48) * 0.5 - 8;
  const report = (
    <>
      {!deviceBook && (
        <Choices
          value={analysis}
          select={setAnalysis}
          items={{ expense: 'Pengeluaran bersih', cash: 'Arus kas', wealth: 'Kekayaan bersih' }}
        />
      )}
      <MonthNav first={localTime(span.from, zone)} offset={offset} move={setOffset} />
      {analysis === 'wealth' ? (
        <Wealth end={span.to} zone={zone} hidden={hidden} />
      ) : analysis === 'cash' ? (
        <CashFlow key={span.from} anchor={span.from} zone={zone} accountIds={accountIds} hidden={hidden} />
      ) : (
        <>
          <Notice message={breakdown.error?.message} />
          {breakdown.isPending && <Loading label="Memuat kategori…" />}
          {breakdown.data && <Spending key={span.from + String(hidden)} hidden={hidden} rows={slices} />}
        </>
      )}
    </>
  );
  if (standalone)
    return <Enter>{accountIds ? report : <T tone={colors.muted}>Tambahkan rekening untuk melihat analisis.</T>}</Enter>;
  const visible = layout.filter(
    ({ id }) =>
      (id !== 'net-flow' || compareAvailable) &&
      (id !== 'latest-records' || !!recent) &&
      (id !== 'spending-categories' || !!accountIds),
  );
  function widget(id: WidgetId) {
    switch (id) {
      case 'balance-trend':
        return (
          <BalancePocket accounts={accounts} lights={lights} hidden={hidden} open={openAccount}>
            <View style={s.spread}>
              <View style={[s.row, { gap: space.xs, flexShrink: 1 }]}>
                <T face="button" tone={colors.muted}>
                  Saldo gabungan
                </T>
                <Tap
                  feedback
                  style={s.touch}
                  accessibilityRole="button"
                  accessibilityLabel={hidden ? 'Tampilkan saldo' : 'Sembunyikan saldo'}
                  onPress={() => {
                    turn(false);
                    toggle();
                  }}
                >
                  {hidden ? <EyeOff size={20} color={colors.paper} /> : <Eye size={20} color={colors.paper} />}
                </Tap>
              </View>
              {!look.hidden && (
                <View style={s.grow}>
                  <Oyen
                    roam
                    size={35}
                    empty={!accountIds}
                    nap={hidden}
                    pending={pending}
                    joy={joy}
                    lift={accountIds ? () => expand(true) : undefined}
                  />
                </View>
              )}
            </View>
            <View style={{ paddingRight: accounts.length && !hidden ? 34 : 0 }}>
              <Amount value={show(total)} large tone={colors.paper} />
            </View>
          </BalancePocket>
        );
      case 'cash-flow':
        return (
          <View style={{ gap: 2 }}>
            <MonthNav compact={narrow} first={localTime(span.from, zone)} offset={offset} move={setOffset} />
            <View
              style={{
                flexDirection: stacked ? 'column' : 'row',
                gap: space.md,
                paddingBottom: 2,
              }}
            >
              {(['income', 'expense'] as const).map((k) => {
                const income = k === 'income',
                  Icon = income ? ArrowDownLeft : ArrowUpRight,
                  tone =
                    accent === accents.vivid
                      ? income
                        ? ink.income
                        : '#8DAAFF'
                      : income
                        ? colors.paper
                        : accent.signal;
                const canOpen = !!accountIds && (!deviceBook || !income);
                const style = {
                  ...(!stacked && { flex: 1 }),
                  minHeight: 54,
                  paddingHorizontal: space.xs,
                  justifyContent: 'center' as const,
                  gap: space.xs,
                };
                const content = (
                  <>
                    <View style={[s.row, { gap: space.xs }]}>
                      <View
                        style={{
                          width: 23,
                          height: 23,
                          backgroundColor: tone + '1e',
                          borderRadius: 12,
                          justifyContent: 'center',
                          alignItems: 'center',
                        }}
                      >
                        <Icon color={tone} size={15} />
                      </View>
                      <T face="caption" tone={colors.muted}>
                        {income ? 'Masuk' : 'Keluar'}
                      </T>
                    </View>
                    <Amount value={show(accountIds ? summary.data?.[k] : 0)} tone={colors.paper} />
                    {!hidden && summary.isPending && <View style={{ height: 13 }} />}
                    {!hidden &&
                      summary.data &&
                      (summary.data.income > 0 || summary.data.expense > 0) &&
                      summary.data.income >= 0 &&
                      summary.data.expense >= 0 && (
                        <View style={{ marginTop: 3 }}>
                          <CashTicks
                            fraction={summary.data[k] / Math.max(summary.data.income, summary.data.expense)}
                            tone={tone}
                          />
                        </View>
                      )}
                  </>
                );
                if (!canOpen)
                  return (
                    <View key={k} style={style}>
                      {content}
                    </View>
                  );
                return (
                  <Tap
                    key={k}
                    feedback
                    accessibilityRole="button"
                    accessibilityLabel={(income ? 'Masuk' : 'Keluar') + ', ' + show(accountIds ? summary.data?.[k] : 0)}
                    accessibilityHint={income ? 'Lihat arus kas' : 'Lihat pengeluaran bersih'}
                    onPress={() => {
                      setAnalysis(income ? 'cash' : 'expense');
                      expand(true);
                    }}
                    style={style}
                  >
                    {content}
                  </Tap>
                );
              })}
            </View>
            <Notice message={summary.error?.message} />
          </View>
        );
      case 'spending-categories': {
        const top = hidden ? undefined : slices[0];
        const caption = hidden
          ? 'Saldo disembunyikan'
          : breakdown.isError
            ? 'Gagal memuat'
            : breakdown.isPending
              ? 'Memuat…'
              : 'Belum ada pengeluaran';
        return (
          <CategoryDial
            loading={!hidden && breakdown.isPending}
            slices={hidden ? [] : slices}
            label={top?.name ?? caption}
            key={span.from + String(hidden)}
            total={top ? slices.reduce((sum, row) => sum + row.amount, 0) : 0}
            open={() => {
              setAnalysis('expense');
              expand(true);
            }}
          />
        );
      }
      case 'net-flow':
        return <DotFlow anchor={span.from} accountIds={accountIds} zone={zone} flip={() => turn(true)} />;
      case 'latest-records':
        return recent;
      case 'net-worth':
        return (
          <Wealth
            end={span.to}
            zone={zone}
            hidden={hidden}
            open={() => {
              setAnalysis('wealth');
              expand(true);
            }}
          />
        );
      default:
        return (
          <SummaryTile
            id={id}
            accounts={accounts}
            hidden={hidden}
            open={() => {
              if (id === 'assets-liabilities' || id === 'cash-accounts') openAccount(accounts[0]?.id);
              else plan(id === 'subscriptions-overview' ? 'subscriptions' : 'budgets');
            }}
          />
        );
    }
  }
  const comparison = (
    <View
      style={{
        overflow: 'hidden',
        paddingTop: space.xs,
        paddingHorizontal: space.md,
        paddingBottom: space.md,
        borderRadius: radius.card,

        minHeight: 218,
        backgroundColor: widgetTone('net-flow'),
      }}
    >
      <View style={[s.spread, { marginBottom: space.md }]}>
        <T face="section" tone={colors.text} style={s.grow}>
          Arus 6 bulan
        </T>
        <Tap
          feedback
          accessibilityRole="button"
          accessibilityLabel="Kembali ke ringkasan"
          style={s.touch}
          onPress={() => turn(false)}
        >
          <FlipHorizontal2 size={20} color={colors.text} />
          <T face="button" tone={colors.text}>
            Kembali
          </T>
        </Tap>
      </View>
      <CompareMonths key={span.from} anchor={span.from} zone={zone} accountIds={accountIds} active={comparing} />
    </View>
  );
  return (
    <Enter>
      <View style={{ marginHorizontal: width < 352 ? -space.xs : 0, gap: 9 }}>
        {!layout.some((item) => item.id === 'balance-trend') && (
          <Button
            title={hidden ? 'Tampilkan saldo' : 'Sembunyikan saldo'}
            icon={hidden ? EyeOff : Eye}
            variant="link"
            onPress={() => {
              turn(false);
              toggle();
            }}
          />
        )}
        {dashboardRows(visible, width / fontScale >= 320).map((row) => {
          const key = row.map((item) => item.id).join('/');
          const isComparing = comparing && row.some((it) => it.id === 'net-flow');
          const cells = (
            <View style={{ flexDirection: isComparing ? 'column' : 'row', gap: space.sm }}>
              {row
                .filter(({ id }) => !isComparing || id === 'net-flow')
                .map(({ id }) => (
                  <View
                    key={id}
                    testID={'widget-' + id}
                    style={
                      isComparing
                        ? undefined
                        : { flex: row.length > 1 && !narrow && id === 'spending-categories' ? 1.09 : 1 }
                    }
                  >
                    {id === 'net-flow' ? (
                      <FlipLedger flipped={isComparing} front={widget(id)} back={comparison} />
                    ) : (
                      widget(id)
                    )}
                  </View>
                ))}
            </View>
          );
          return <View key={key}>{cells}</View>;
        })}
        {!!accounts.length && <Button title="Atur Dasbor" icon={LayoutDashboard} variant="link" onPress={edit} />}
      </View>
      {expanded && (
        <Sheet
          title="Analisis"
          print={{ word: localTime(span.from, zone).slice(0, 7).split('-').reverse().join('/'), tone: colors.accent }}
          close={() => {
            expand(false);
            setAnalysis('expense');
          }}
        >
          {report}
        </Sheet>
      )}
    </Enter>
  );
}
const categoryIcons: Record<string, LucideIcon> = {
  food: Utensils,
  shopping: ShoppingBag,
  housing: House,
  transportation: BusFront,
  vehicle: CarFront,
  life: Sprout,
  communication: Phone,
  'financial-expenses': ReceiptText,
  investments: ChartCandlestick,
  income: Banknote,
};
export function Entries({
  recent = false,
  rows,
  accounts,
  categories,
  zone,
  hidden,
  select,
}: {
  recent?: boolean;
  rows: Entry[];
  accounts: Account[];
  categories: Category[];
  zone: Zone;
  hidden: boolean;
  select: (tx: Entry) => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const vivid = useContext(Accent) === accents.vivid;
  const compactList = recent && width < 350;
  let day = '';
  return (
    <View
      testID={recent ? 'recent-list' : undefined}
      style={
        recent
          ? {
              backgroundColor: '#202020',
              borderRadius: 23,
              overflow: 'hidden',
              paddingHorizontal: compactList ? 10 : 14,
              paddingVertical: 3,
            }
          : s.stack
      }
    >
      {rows.length === 0 && <Empty title="Belum ada transaksi." icon={BookOpen} />}
      {rows.map((row, index) => {
        const time = localTime(row.time, zone),
          date = time.slice(0, 10),
          newDay = date !== day;
        day = date;
        const incoming = row.transactionType === 'income',
          transfer = row.transferNature !== 'not_transfer';
        const category = categories.find((c) => c.id === row.categoryId);
        const parent = category?.parentId ? categories.find((c) => c.id === category.parentId) : undefined;
        const Icon = transfer
          ? ArrowLeftRight
          : (categoryIcons[category?.key ?? ''] ??
            categoryIcons[parent?.key ?? ''] ??
            (incoming ? ArrowDownLeft : ArrowUpRight));
        const tone = vivid
          ? transfer
            ? ink.transfer
            : incoming
              ? ink.income
              : ink.expense
          : transfer
            ? colors.lavender
            : incoming
              ? colors.mint
              : colors.expense;
        const account = accounts.find((a) => a.id === row.accountId);
        const signed = hidden ? '••••••' : (incoming ? '+' : '−') + money(row.amount);
        const stacked = recent
          ? (Math.min(width, 560) - 143) / fontScale < signed.length * 8 + 74
          : (Math.min(width, 560) - 128) / fontScale < signed.length * 9 + 145;
        const dateLabel = new Date(time).toLocaleDateString('id-ID', {
          timeZone: 'UTC',
          day: 'numeric',
          month: 'short',
          year: 'numeric',
        });
        const badge = incoming
          ? ink.income
          : transfer
            ? ink.transfer
            : Icon === Utensils
              ? '#D8C1A3'
              : Icon === ShoppingBag
                ? '#C4BADC'
                : ink.expense;

        const amount = (
          <T
            tone={incoming ? tone : colors.text}
            face="button"
            style={recent ? { fontSize: compactList ? 14 : 15, fontFamily: 'JakartaDemi' } : undefined}
            adjustsFontSizeToFit
            numberOfLines={1}
          >
            {signed}
          </T>
        );
        return (
          <View key={row.id} style={recent ? undefined : s.stack}>
            {recent && index > 0 && (
              <View style={[s.line, { marginLeft: compactList ? 40 : 47, backgroundColor: '#FFFFFF16' }]} />
            )}
            {!recent && newDay && (
              <T face="caption" tone={colors.muted}>
                {new Date(time).toLocaleDateString('id-ID', {
                  timeZone: 'UTC',
                  weekday: 'long',
                  day: 'numeric',
                  month: 'long',
                  year: 'numeric',
                })}
              </T>
            )}
            <Tap
              feedback
              accessibilityRole="button"
              accessibilityHint={recent && !hidden ? [account?.name, time.slice(11, 16), zone].join(' ') : undefined}
              onPress={() => select(row)}
              style={[
                s.row,
                recent ? { minHeight: 61, gap: compactList ? 6 : 9, paddingVertical: 7 } : { minHeight: 54 },
              ]}
            >
              <View
                style={[
                  s.icon,
                  { borderRadius: radius.round, backgroundColor: vivid ? tone + '24' : colors.panel },
                  recent && {
                    width: compactList ? 34 : 38,
                    height: compactList ? 34 : 38,
                    backgroundColor: vivid ? badge + '25' : '#FFFFFF13',
                  },
                ]}
              >
                <Icon
                  size={recent ? 19 : sizes.icon}
                  color={recent && vivid ? badge : vivid || incoming ? tone : colors.paper}
                />
              </View>
              <View style={[s.grow, s.compact]}>
                <T
                  numberOfLines={stacked || recent ? 2 : 1}
                  face="button"
                  style={
                    recent
                      ? { fontSize: compactList ? 14 : 16, lineHeight: compactList ? 20 : 24, fontFamily: 'Jakarta' }
                      : undefined
                  }
                >
                  {row.note || (transfer ? 'Transfer' : categoryName(category))}
                </T>
                <T
                  tone={colors.muted}
                  face="caption"
                  style={
                    recent
                      ? {
                          fontFamily: 'JakartaRegular',
                          fontSize: compactList ? 13 : 14,
                          lineHeight: compactList ? 18 : 20,
                        }
                      : undefined
                  }
                  numberOfLines={recent && !row.excludeFromStats ? 2 : undefined}
                >
                  {recent ? dateLabel : account?.name + ' · ' + time.slice(11, 16) + ' ' + zone}
                  {row.excludeFromStats ? ' · Di luar statistik' : ''}
                </T>
                {stacked && amount}
              </View>
              {!stacked && amount}
              {recent && <ChevronRight size={15} color="#A6A5AB" />}
            </Tap>
          </View>
        );
      })}
    </View>
  );
}
export function Detail({
  entry,
  zone,
  refund,
  visibility,
  edit,
}: {
  visibility: () => void;
  edit?: () => void;
  entry: Entry;
  zone: Zone;
  refund: () => void;
}) {
  return (
    <Card>
      <Amount
        large
        value={money(entry.amount)}
        tone={
          entry.transferNature !== 'not_transfer'
            ? colors.lavender
            : entry.transactionType === 'income'
              ? colors.mint
              : colors.expense
        }
      />
      <T>{entry.note || 'Tanpa catatan'}</T>
      <T tone={colors.muted}>
        {localTime(entry.time, zone).slice(0, 16).replace('T', ' ')} {zone} ·{' '}
        {payments[entry.paymentType as keyof typeof payments] ?? 'Lainnya'}
      </T>
      {edit && !(entry.transactionType === 'income' && entry.refundLinked) && (
        <Button
          variant="soft"
          title={entry.excludeFromStats ? 'Sertakan dalam statistik' : 'Keluarkan dari statistik'}
          onPress={visibility}
        />
      )}
      {edit && !entry.refundLinked && <Button title="Ubah transaksi" variant="soft" onPress={edit} />}
      {entry.transactionType === 'expense' && entry.transferNature === 'not_transfer' && (
        <Button title="Catat pengembalian dana" onPress={refund} />
      )}
    </Card>
  );
}

export function BalanceHistory({ account, zone, hidden }: { account: Account; zone: Zone; hidden: boolean }) {
  const [open, setOpen] = useState(false);
  const [offset, move] = useState(0);
  const { from, to } = period(new Date().toISOString(), zone, offset);
  const first = localTime(from, zone).slice(0, 10);
  const month = first.slice(0, 7);
  const history = useQuery({
    queryKey: ['book', 'balance-history', account.id, zone, month],
    enabled: open,
    queryFn: async () =>
      deviceBook
        ? deviceBook.history(account.id, from, to, zones[zone])
        : api<MonthlyBalance>(`/accounts/${account.id}/monthly-balance?month=${month}&zone=${zone}`),
  });
  const report = history.data;
  const show = (n: number) => (hidden ? '••••••' : money(n));
  return (
    <>
      <Button title="Riwayat saldo" variant="soft" onPress={() => setOpen(true)} />
      {open && (
        <Sheet title="Riwayat saldo" close={() => setOpen(false)}>
          <T tone={colors.muted}>
            {account.name} · {zone}
          </T>
          <MonthNav first={first} offset={offset} move={move} />
          <Notice message={history.error?.message} />
          {history.isPending && <Loading label="Memuat saldo…" />}
          {report && (
            <>
              <Card>
                <T face="caption" tone={colors.muted}>
                  {offset ? 'Saldo akhir bulan' : 'Saldo bulan ini'}
                </T>
                <Amount value={show(report.days[0]?.balance ?? report.opening)} large />
                {!hidden && <HistoryLine report={report} />}
                <T tone={colors.muted}>Saldo awal {show(report.opening)}</T>
              </Card>
              {report.days.length === 0 ? (
                <T>Tidak ada transaksi bulan ini.</T>
              ) : (
                <>
                  <T face="caption" tone={colors.muted}>
                    Perubahan dan saldo pada akhir setiap hari transaksi
                  </T>
                  {report.days.map(({ day, delta, balance }) => (
                    <View key={day} style={s.spread}>
                      <View style={s.compact}>
                        <T>
                          {new Date(day).toLocaleDateString('id-ID', {
                            day: 'numeric',
                            month: 'short',
                            weekday: 'short',
                            timeZone: 'UTC',
                          })}
                        </T>
                        <T
                          face="caption"
                          tone={hidden || !delta ? colors.muted : delta > 0 ? colors.mint : colors.expense}
                        >
                          {!hidden && delta > 0 ? '+' : ''}
                          {show(delta)}
                        </T>
                      </View>
                      <T face="button">{show(balance)}</T>
                    </View>
                  ))}
                </>
              )}
              <T tone={colors.muted} face="caption">
                Termasuk transfer dan transaksi yang dikecualikan dari statistik. Jadwal yang belum dibayar tidak
                dihitung.
              </T>
            </>
          )}
        </Sheet>
      )}
    </>
  );
}
