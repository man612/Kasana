import { useQuery } from '@tanstack/react-query';
import {
  ArrowDownLeft,
  Wallet,
  Tags,
  CreditCard,
  ChevronLeft,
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
import { CashFlow, CompareMonths, TrendBars } from './cash-flow';
import { Spending, HistoryLine } from './charts';
import { Segment } from './controls';
import { deviceBook } from './device-book';
import { LedgerInk } from './ink';
import { FlipLedger, CashStroke } from './kinetik-ledger';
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
import { Oyen } from './mascot';
import { accents, ink, dataBlue, categoryInk, panelShape, widgetTone } from './ui';
import { Loading } from './ui';
import {
  Amount,
  ReviewRow,
  entryStyle,
  blueLabel,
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
  flush = false,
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
  flush?: boolean;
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

  const [analysis, setAnalysis] = useState('expense');
  const [compare, turn] = useState(false);
  const [month, chooseMonth] = useState(5);
  const changeMonth = (next: number) => {
    chooseMonth(5);
    setOffset(next);
  };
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
  // The dashboard always shows expenses. Switching the report must not overwrite that query.
  const [incomeReport, setIncomeReport] = useState(false);
  const incomeBreakdown = useQuery({
    queryKey: ['book', 'breakdown', accountIds, span, 'income'],
    enabled: !deviceBook && !!accountIds && (standalone || expanded) && analysis === 'expense' && incomeReport,
    queryFn: () =>
      api<Record<string, { name: string; amount: number }>>(
        '/stats/spendings-by-categories?' +
          new URLSearchParams({ ...span, accountIds, type: 'income', excludePlanned: 'true' }),
        undefined,
        { 'X-Timezone': zone },
      ),
  });
  function categoryRows(data?: Record<string, { name: string; amount: number }>) {
    return Object.entries(data ?? {})
      .filter(([, r]) => r.amount > 0)
      .sort(([, a], [, b]) => b.amount - a.amount)
      .map(([id, row]) => {
        const category = categories.find((c) => c.id === id);
        const key = categories.find((c) => c.id === category?.parentId)?.key ?? category?.key;
        return {
          id,
          tone: accent === accents.vivid ? categoryInk(key) : undefined,
          amount: row.amount,
          name: category ? categoryName(category) : row.name,
          icon: categoryIcons[key ?? ''] ?? ReceiptText,
        };
      });
  }
  const slices = categoryRows(breakdown.data);
  const reportData = incomeReport ? incomeBreakdown : breakdown;
  const show = (v?: number) => (hidden ? '••••••' : v === undefined ? '—' : money(v));
  const { width, fontScale } = useWindowDimensions();
  const narrow = width < 352;
  const columns = width / fontScale >= 320;
  const side = (Math.min(width, 560) - (narrow ? 24 : 40) - space.sm) / 2;
  const compareAvailable = !!accountIds && !hidden && !deviceBook;
  const stacked =
    Math.max(show(summary.data?.income).length, show(summary.data?.expense).length, 7) * 11 * fontScale >
    (Math.min(width, 560) - 48) * 0.5 - 8;
  const report = (
    <>
      {!deviceBook && (
        <Choices
          compact={narrow}
          value={analysis}
          select={setAnalysis}
          items={{ expense: 'Kategori', cash: 'Arus kas', wealth: 'Kekayaan bersih' }}
        />
      )}
      <MonthNav first={localTime(span.from, zone)} offset={offset} move={changeMonth} />
      {analysis === 'wealth' ? (
        <Wealth end={span.to} zone={zone} hidden={hidden} />
      ) : analysis === 'cash' ? (
        <CashFlow key={span.from} anchor={span.from} zone={zone} accountIds={accountIds} hidden={hidden} />
      ) : (
        <Card testID="category-report" style={{ gap: space.md, padding: space.md, ...panelShape }}>
          <Notice message={reportData.error?.message} />
          {reportData.isPending && <Loading label="Memuat kategori…" />}
          <Spending
            key={span.from + String(hidden) + String(incomeReport)}
            hidden={hidden}
            income={incomeReport}
            ready={!!reportData.data}
            rows={incomeReport ? categoryRows(incomeBreakdown.data) : slices}
            filter={
              !deviceBook && (
                <Segment
                  label="Jenis laporan kategori"
                  value={incomeReport ? 'income' : 'expense'}
                  select={(kind) => setIncomeReport(kind === 'income')}
                  items={{ expense: 'Pengeluaran', income: 'Pemasukan' }}
                />
              )
            }
          />
        </Card>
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
  function widget(id: WidgetId, square?: number) {
    switch (id) {
      case 'balance-trend':
        return (
          <BalancePocket
            flush={flush}
            accounts={accounts}
            lights={lights}
            hidden={hidden}
            open={openAccount}
            wideValue={show(total).length > 11}
            companion={{
              pending,
              joy,
              empty: !accountIds,
              lift: accountIds ? () => expand(true) : undefined,
            }}
          >
            <View style={{ alignItems: 'flex-start' }}>
              <View style={[s.row, { gap: 0 }]}>
                <T face="button" tone={colors.paper}>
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
            </View>
            <View style={{ marginTop: -8 }}>
              <Amount value={show(total)} large display tone={colors.paper} />
            </View>
          </BalancePocket>
        );
      case 'cash-flow':
        return (
          <View style={{ gap: 2, backgroundColor: colors.bg }}>
            <MonthNav
              compact={width < 320}
              dashboard
              first={localTime(span.from, zone)}
              offset={offset}
              move={changeMonth}
            />
            <View
              style={{
                flexDirection: stacked ? 'column' : 'row',
                gap: space.sm,
                backgroundColor: colors.bg,
                borderRadius: 22,
                overflow: 'hidden',
              }}
            >
              {(['income', 'expense'] as const).map((k) => {
                const income = k === 'income',
                  Icon = income ? ArrowDownLeft : ArrowUpRight,
                  surface =
                    accent === accents.vivid && !hidden && accountIds
                      ? income
                        ? '#123D34'
                        : '#223362'
                      : colors.raised,
                  tone =
                    accent === accents.vivid && !!accountIds && !hidden
                      ? income
                        ? '#31DAAC'
                        : '#699AFF'
                      : accent.signal;
                const canOpen = !!accountIds && (!deviceBook || !income);
                const style = {
                  ...(!stacked && { flex: 1 }),
                  backgroundColor: surface,
                  borderRadius: 20,
                  paddingHorizontal: narrow ? 12 : 16,
                  paddingVertical: 10,
                  minHeight: 76,
                  justifyContent: 'center' as const,
                  gap: space.xs,
                };
                const content = (
                  <>
                    <View style={[s.row, { gap: 6 }]}>
                      <View
                        style={{
                          width: 22,
                          height: 22,
                          alignItems: 'center',
                          justifyContent: 'center',
                          borderRadius: 11,
                          backgroundColor: tone,
                        }}
                      >
                        <Icon color={colors.ink} size={16} strokeWidth={2.5} />
                      </View>
                      <T face="tile" tone={colors.text}>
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
                          <CashStroke
                            fraction={summary.data[k] / Math.max(summary.data.income, summary.data.expense)}
                            tone={accent === accents.vivid && !income ? '#5989FF' : tone}
                            surface={surface}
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
            square={square}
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
        return (
          <TrendBars
            index={month}
            choose={chooseMonth}
            square={square}
            anchor={span.from}
            accountIds={accountIds}
            zone={zone}
            flip={() => turn(true)}
          />
        );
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
            square={square}
            id={id}
            accounts={accounts}
            hidden={hidden}
            open={() => {
              if (id === 'cash-accounts')
                openAccount(
                  accounts.find((a) => !a.excludeFromStats && a.accountCategory === 'cash')?.id ?? accounts[0]?.id,
                );
              else if (id === 'assets-liabilities') openAccount(accounts[0]?.id);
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
        paddingTop: space.sm,
        paddingHorizontal: space.md,
        paddingBottom: space.sm,
        ...panelShape,
        minHeight: 218,
        backgroundColor: widgetTone('net-flow'),
      }}
    >
      <View style={[s.spread, { paddingLeft: space.xs }]}>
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
          <View
            style={[
              s.row,
              {
                backgroundColor: colors.border,
                borderRadius: radius.round,
                paddingLeft: 6,
                paddingRight: 12,
                gap: 2,
                minHeight: 36,
              },
            ]}
          >
            <ChevronLeft size={18} color={colors.text} />
            <T face="tile">Kembali</T>
          </View>
        </Tap>
      </View>
      <CompareMonths
        index={month}
        choose={chooseMonth}
        key={span.from}
        anchor={span.from}
        zone={zone}
        accountIds={accountIds}
        active={comparing}
      />
    </View>
  );
  // The expanded chart already contains both totals for its selected month.
  // Flip the adjacent summary with it, without moving a customised widget.
  const rows = dashboardRows(visible, columns);
  const trendRow = rows.findIndex((row) => row.some(({ id }) => id === 'net-flow'));
  const joined = trendRow > 0 && rows[trendRow - 1][0].id === 'cash-flow';
  const renderRow = (row: Placement[]) => (
    <View style={{ flexDirection: 'row', gap: space.sm }}>
      {row.map(({ id }) => (
        <View key={id} testID={'widget-' + id} style={{ flex: 1, minHeight: row.length === 2 ? side : undefined }}>
          {widget(id, row.length === 2 ? side : undefined)}
        </View>
      ))}
    </View>
  );
  return (
    <Enter>
      <View style={{ marginHorizontal: narrow ? -space.sm : 0, gap: space.sm }}>
        {!layout.some((item) => item.id === 'balance-trend') && (
          <View style={s.spread}>
            <Oyen
              size={42}
              pending={pending}
              nap={hidden}
              joy={joy}
              lift={accountIds ? () => expand(true) : undefined}
            />
            <Button
              title={hidden ? 'Tampilkan saldo' : 'Sembunyikan saldo'}
              icon={hidden ? EyeOff : Eye}
              variant="link"
              onPress={() => {
                turn(false);
                toggle();
              }}
            />
          </View>
        )}
        {rows.map((row, i) => {
          if (joined && i === trendRow - 1) return null;
          const key = row.map((item) => item.id).join('/');
          if (i !== trendRow)
            return (
              <View key={key} style={flush && i === 0 ? { marginHorizontal: narrow ? -12 : -20 } : undefined}>
                {renderRow(row)}
              </View>
            );
          const overview = joined ? (
            <View
              style={
                row.length === 1
                  ? { borderRadius: 26, backgroundColor: colors.panel, overflow: 'hidden' }
                  : { gap: space.sm }
              }
            >
              {renderRow(rows[i - 1])}
              {renderRow(row)}
            </View>
          ) : (
            renderRow(row)
          );
          return <FlipLedger key={key} flipped={comparing} front={overview} back={comparison} />;
        })}
        {!!accounts.length && <Button title="Atur Dasbor" icon={LayoutDashboard} variant="link" onPress={edit} />}
      </View>
      {expanded && (
        <Sheet
          title="Analisis"
          companion={hidden}
          close={() => {
            expand(false);
            setIncomeReport(false);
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
              backgroundColor: colors.panel,
              borderRadius: 24,
              overflow: 'hidden',
              paddingHorizontal: space.md,
              paddingVertical: space.xs,
            }
          : s.stack
      }
    >
      {rows.length === 0 && <Empty title="Belum ada transaksi." icon={BookOpen} />}
      {rows.map((row) => {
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
              : dataBlue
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
        const ledgerKey = transfer ? 'transfer' : (parent?.key ?? category?.key ?? '');
        const badge = transfer ? ink.transfer : incoming ? ink.income : categoryInk(parent?.key ?? category?.key);
        const amount = (
          <T
            tone={incoming && !hidden ? tone : colors.text}
            face="button"
            style={recent ? { fontSize: 14, fontFamily: 'JakartaDemi' } : undefined}
            adjustsFontSizeToFit
            numberOfLines={1}
          >
            {signed}
          </T>
        );
        return (
          <View key={row.id} style={recent ? undefined : s.stack}>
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
                recent ? { minHeight: 60, gap: 12, paddingVertical: 7, paddingHorizontal: 4 } : { minHeight: 54 },
              ]}
            >
              {!hidden && vivid ? (
                <LedgerInk category={ledgerKey} />
              ) : (
                <View
                  style={[
                    s.icon,
                    { borderRadius: radius.round, backgroundColor: vivid ? tone + '24' : colors.panel },
                    recent && {
                      width: 40,
                      height: 40,
                      borderRadius: 20,
                      backgroundColor: vivid && !hidden ? badge + '2B' : '#FFFFFF13',
                    },
                  ]}
                >
                  <Icon
                    strokeWidth={1.8}
                    size={sizes.icon}
                    color={
                      recent && vivid
                        ? hidden
                          ? colors.muted
                          : badge === dataBlue
                            ? '#7CA8FF'
                            : badge
                        : vivid || incoming
                          ? tone
                          : colors.paper
                    }
                  />
                </View>
              )}
              <View style={[s.grow, s.compact]}>
                <T
                  numberOfLines={stacked || recent ? 2 : 1}
                  face="button"
                  style={
                    recent
                      ? {
                          fontSize: compactList ? 14 : 15,
                          lineHeight: compactList ? 19 : 21,
                          fontFamily: 'JakartaDemi',
                        }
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
            </Tap>
          </View>
        );
      })}
    </View>
  );
}
export function Detail({
  entry,
  account,
  category,
  zone,
  refund,
  visibility,
  edit,
}: {
  visibility: () => void;
  edit?: () => void;
  entry: Entry;
  account?: Account;
  category?: Category;
  zone: Zone;
  refund: () => void;
}) {
  const incoming = entry.transactionType === 'income';
  const transfer = entry.transferNature !== 'not_transfer';
  const time = localTime(entry.time, zone);
  const date = new Date(time).toLocaleDateString('id-ID', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  });
  const title = entry.note?.trim() || (transfer ? 'Transfer' : categoryName(category));
  const direction = transfer
    ? incoming
      ? 'Transfer masuk'
      : 'Transfer keluar'
    : incoming
      ? 'Pemasukan'
      : 'Pengeluaran';
  const { icon: Icon } = entryStyle[transfer ? 'transfer' : incoming ? 'income' : 'expense'];
  const accent = useContext(Accent);
  const tone = accent !== accents.vivid ? accent.signal : transfer ? ink.transfer : incoming ? ink.income : blueLabel;
  const { width } = useWindowDimensions();
  return (
    <View testID="transaction-detail" style={{ gap: space.lg }}>
      <View style={{ alignItems: 'center', gap: space.xs }}>
        <T face="section" style={{ textAlign: 'center' }}>
          {title}
        </T>
        <T tone={colors.muted} style={{ fontSize: 14 }}>
          {date} · {time.slice(11, 16).replace(':', '.')} {zone}
        </T>
        <Amount center large value={(incoming ? '+' : '−') + money(entry.amount)} />
        <View style={[s.row, { gap: space.xs }]}>
          <Icon size={18} color={tone} />
          <T tone={tone} face="button">
            {direction}
          </T>
        </View>
      </View>
      <Card style={{ gap: space.md, paddingHorizontal: width < 350 ? space.md : space.lg }}>
        <ReviewRow icon={Wallet} label="Rekening" value={account?.name ?? 'Tidak tersedia'} />
        {!transfer && <ReviewRow icon={Tags} label="Kategori" value={categoryName(category)} />}
        <ReviewRow
          icon={CreditCard}
          label="Pembayaran"
          value={payments[entry.paymentType as keyof typeof payments] ?? 'Lainnya'}
        />
        {entry.excludeFromStats && <T tone={colors.muted}>Di luar statistik</T>}
      </Card>
      <View style={{ gap: space.sm }}>
        {edit && !entry.refundLinked && <Button title="Ubah transaksi" onPress={edit} />}
        {!incoming && !transfer && <Button title="Catat pengembalian dana" variant="soft" onPress={refund} />}
        {edit && !(incoming && entry.refundLinked) && (
          <Button
            variant="link"
            title={entry.excludeFromStats ? 'Sertakan dalam statistik' : 'Keluarkan dari statistik'}
            onPress={visibility}
          />
        )}
      </View>
    </View>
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
