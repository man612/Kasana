import { useQuery } from '@tanstack/react-query';
import {
  ArrowDownLeft,
  FlipHorizontal2,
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
  ChartNoAxesCombined,
  ChevronRight,
  BookOpen,
  Eye,
  EyeOff,
} from 'lucide-react-native';
import { useContext } from 'react';
import { useState } from 'react';
import { View, useWindowDimensions } from 'react-native';

import { api } from './api';
import { MonthNav } from './calendar';
import { CashFlow, CompareMonths } from './cash-flow';
import { Spending, HistoryLine } from './charts';
import { deviceBook } from './device-book';
import { FlipLedger } from './kinetik-ledger';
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
import { Edge, FlowStrip } from './ledger-edge';
import { Oyen, Companion } from './mascot';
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
  colors,
  radius,
  Notice,
} from './ui';
import { Wealth } from './wealth';
export function Balance({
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
    enabled: (expanded || standalone) && analysis === 'expense' && !!accountIds,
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
  const show = (v?: number) => (hidden ? '••••••' : v === undefined ? '—' : money(v));
  const { width, fontScale } = useWindowDimensions();
  const narrow = width / fontScale < 375;
  const stacked =
    Math.max(show(summary.data?.income).length, show(summary.data?.expense).length, 7) * 11 * fontScale >
    (Math.min(width, 560) - 84) / 2;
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
          {breakdown.data && (
            <Spending
              key={span.from + String(hidden)}
              hidden={hidden}
              rows={spending.map(([id, row]) => {
                const category = categories.find((c) => c.id === id);
                return { id, amount: row.amount, name: category ? categoryName(category) : row.name };
              })}
            />
          )}
        </>
      )}
    </>
  );
  if (standalone)
    return <Enter>{accountIds ? report : <T tone={colors.muted}>Tambahkan rekening untuk melihat analisis.</T>}</Enter>;
  return (
    <Enter>
      <View style={{ borderRadius: radius.card, overflow: 'hidden', marginHorizontal: width < 352 ? -space.xs : 0 }}>
        <View style={{ paddingBottom: space.lg }}>
          <View style={s.spread}>
            <View style={[s.row, { gap: space.xs }]}>
              <T face="button" tone={colors.muted}>
                Total saldo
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
                  size={42}
                  empty={!accountIds}
                  nap={hidden}
                  pending={pending}
                  joy={joy}
                  lift={accountIds ? () => expand(true) : undefined}
                />
              </View>
            )}
          </View>
          <Amount value={show(total)} large tone={colors.paper} />
          <T face="label" tone={colors.muted} style={{ marginTop: space.sm }}>
            RUPIAH / {zone}
          </T>
        </View>
        <FlipLedger
          flipped={comparing}
          back={
            !hidden &&
            !!accountIds &&
            !deviceBook && (
              <View
                style={{
                  overflow: 'hidden',
                  paddingTop: space.xs,
                  paddingHorizontal: space.md,
                  paddingBottom: space.md,
                  borderRadius: radius.card,
                  minHeight: 222,
                }}
              >
                <Edge shape="month" base={colors.pulp} />
                <View style={[s.spread, { marginBottom: space.md }]}>
                  <T face="section" tone={colors.ink} style={s.grow}>
                    Arus 6 bulan
                  </T>
                  <Tap
                    feedback
                    accessibilityRole="button"
                    accessibilityLabel="Kembali ke ringkasan"
                    style={s.touch}
                    onPress={() => turn(false)}
                  >
                    <FlipHorizontal2 size={20} color={colors.accent} />
                    <T face="button" tone={colors.accent}>
                      Kembali
                    </T>
                  </Tap>
                </View>
                <CompareMonths
                  key={span.from}
                  anchor={span.from}
                  zone={zone}
                  accountIds={accountIds}
                  active={comparing}
                />
              </View>
            )
          }
          front={
            <View
              style={{
                gap: space.md,
                paddingHorizontal: space.lg,
                paddingTop: space.xs,
                paddingBottom: space.sm,
                borderRadius: radius.card,
                overflow: 'hidden',
              }}
            >
              <Edge shape="month" base={colors.depth} />
              <MonthNav compact={narrow} first={localTime(span.from, zone)} offset={offset} move={setOffset} />
              <View style={[stacked ? { gap: space.md } : s.row, { paddingTop: space.md }]}>
                {(['income', 'expense'] as const).map((k) => {
                  const income = k === 'income',
                    Icon = income ? ArrowDownLeft : ArrowUpRight,
                    tone = income ? colors.mint : colors.expense;
                  const canOpen = !!accountIds && (!deviceBook || !income);
                  const style = [stacked ? { gap: space.xs } : [s.grow, { gap: space.sm }], { minHeight: 48 }];
                  const content = (
                    <>
                      <View style={[s.row, { gap: space.xs }]}>
                        <View style={{ padding: space.xs, borderRadius: radius.round, backgroundColor: tone + '20' }}>
                          <Icon color={tone} size={sizes.smallIcon} />
                        </View>
                        <T tone={colors.muted} face="caption">
                          {income ? 'Masuk' : 'Keluar'}
                        </T>
                        {canOpen && <ChevronRight color={colors.muted} size={13} />}
                      </View>
                      <Amount value={show(accountIds ? summary.data?.[k] : 0)} />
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
                      accessibilityLabel={
                        (income ? 'Masuk' : 'Keluar') + ', ' + show(accountIds ? summary.data?.[k] : 0)
                      }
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
              {!hidden &&
                summary.data &&
                summary.data.income >= 0 &&
                summary.data.expense >= 0 &&
                summary.data.income + summary.data.expense > 0 && (
                  <FlowStrip
                    key={span.from}
                    income={summary.data.income}
                    expense={summary.data.expense}
                    mint={colors.mint}
                    coral={colors.expense}
                  />
                )}
              <Notice message={summary.error?.message} />
              {!!accountIds && (
                <View style={[s.spread, { flexWrap: 'wrap' }]}>
                  <Button
                    title={narrow ? 'Rincian' : 'Analisis pengeluaran'}
                    icon={ChartNoAxesCombined}
                    variant="link"
                    onPress={() => expand(true)}
                  />
                  {!hidden && !deviceBook && (
                    <Tap
                      feedback
                      accessibilityRole="button"
                      accessibilityLabel="Bandingkan enam bulan"
                      onPress={() => turn(true)}
                      style={[
                        s.touch,
                        { paddingHorizontal: space.md, backgroundColor: colors.pulp, borderRadius: radius.round },
                      ]}
                    >
                      <FlipHorizontal2 size={17} color={colors.ink} />
                      <T face="button" tone={colors.ink}>
                        6 bulan
                      </T>
                    </Tap>
                  )}
                </View>
              )}
            </View>
          }
        />
      </View>
      {expanded && (
        <Sheet
          title="Analisis"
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
  rows,
  accounts,
  categories,
  zone,
  hidden,
  select,
}: {
  rows: Entry[];
  accounts: Account[];
  categories: Category[];
  zone: Zone;
  hidden: boolean;
  select: (tx: Entry) => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  let day = '';
  return (
    <View style={s.stack}>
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
        const tone = transfer ? colors.lavender : incoming ? colors.mint : colors.expense;
        const account = accounts.find((a) => a.id === row.accountId);
        const signed = hidden ? '••••••' : (incoming ? '+' : '−') + money(row.amount);
        const stacked = (Math.min(width, 560) - 128) / fontScale < signed.length * 9 + 145;
        const amount = (
          <T tone={tone} face="button" adjustsFontSizeToFit numberOfLines={1}>
            {signed}
          </T>
        );
        return (
          <View key={row.id} style={s.stack}>
            {newDay && (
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
            <Tap feedback accessibilityRole="button" onPress={() => select(row)} style={[s.row, { minHeight: 54 }]}>
              <View style={[s.icon, { borderRadius: radius.round, backgroundColor: tone + '18' }]}>
                <Icon size={sizes.icon} color={tone} />
              </View>
              <View style={[s.grow, s.compact]}>
                <T numberOfLines={stacked ? 2 : 1} face="button">
                  {row.note || (transfer ? 'Transfer' : categoryName(category))}
                </T>
                <T tone={colors.muted} face="caption">
                  {account?.name} · {time.slice(11, 16)} {zone}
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
