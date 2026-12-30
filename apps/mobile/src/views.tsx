import { useQuery } from '@tanstack/react-query';
import {
  ArrowDownLeft,
  ArrowUpRight,
  ArrowLeftRight,
  ChartNoAxesCombined,
  BookOpen,
  Wallet,
  Eye,
  EyeOff,
  ChevronRight,
  Landmark,
  Plus,
} from 'lucide-react-native';
import { useState } from 'react';
import { View, Pressable } from 'react-native';

import { api } from './api';
import { MonthNav } from './calendar';
import { CashFlow } from './cash-flow';
import { deviceBook } from './device-book';
import {
  categoryName,
  money,
  kinds,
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
import {
  Amount,
  Empty,
  Progress,
  Senja,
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
  total: number;
  zone: Zone;
  hidden: boolean;
  toggle: () => void;
}) {
  const [analysis, setAnalysis] = useState('expense');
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
  const totalSpent = spending.reduce((sum, [, r]) => sum + r.amount, 0);
  const show = (v?: number) => (hidden ? '••••••' : v === undefined ? '—' : money(v));
  const report = (
    <>
      {' '}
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
          {breakdown.isPending && <T tone={colors.muted}>Memuat kategori…</T>}
          {breakdown.data && (
            <>
              <T face="title">{show(totalSpent)}</T>
              <T tone={colors.muted}>
                Pengembalian dana mengurangi pengeluaran pada bulan asalnya. Transfer dan jadwal yang belum dibayar
                tidak dihitung.
              </T>
              {!spending.length && <T>Belum ada pengeluaran di bulan ini.</T>}
              {spending.map(([id, row], index) => {
                const category = categories.find((c) => c.id === id);
                const percentage = (100 * row.amount) / totalSpent;
                return (
                  <View key={id} style={s.compact}>
                    <View style={s.spread}>
                      <T style={s.grow}>{category ? categoryName(category) : row.name}</T>
                      <T face="button">{show(row.amount)}</T>
                    </View>
                    {!hidden && (
                      <View style={s.row}>
                        <View style={s.grow}>
                          <Progress fraction={percentage / 100} tone={index === 0 ? colors.expense : colors.lavender} />
                        </View>
                        <T face="caption" tone={colors.muted}>
                          {Math.round(percentage)}%
                        </T>
                      </View>
                    )}
                  </View>
                );
              })}
            </>
          )}
        </>
      )}
    </>
  );
  if (standalone)
    return <Enter>{accountIds ? report : <T tone={colors.muted}>Tambahkan rekening untuk melihat analisis.</T>}</Enter>;
  return (
    <Enter>
      <Senja>
        <View style={[s.row, { gap: space.sm }]}>
          <T face="button" tone={colors.paper}>
            Total saldo
          </T>
          <Tap
            feedback
            style={{ padding: 6 }}
            hitSlop={9}
            accessibilityRole="button"
            accessibilityLabel={hidden ? 'Tampilkan saldo' : 'Sembunyikan saldo'}
            onPress={toggle}
          >
            {hidden ? <EyeOff size={18} color={colors.paper} /> : <Eye size={18} color={colors.paper} />}
          </Tap>
        </View>
        <Amount value={show(total)} large tone={colors.paper} />
        <View style={{ flex: 1, minHeight: 80 }} />
        <T face="label" tone={colors.paper}>
          RUPIAH / {zone}
        </T>
      </Senja>
      <Card style={{ gap: space.md }}>
        <MonthNav first={localTime(span.from, zone)} offset={offset} move={setOffset} />
        <View style={s.row}>
          {(['income', 'expense'] as const).map((k) => {
            const income = k === 'income',
              Icon = income ? ArrowDownLeft : ArrowUpRight,
              tone = income ? colors.mint : colors.expense;
            return (
              <View key={k} style={[s.grow, { gap: space.sm }]}>
                <View style={[s.row, { gap: space.xs }]}>
                  <Icon color={tone} size={sizes.smallIcon} />
                  <T tone={colors.muted} face="caption">
                    {income ? 'Masuk' : 'Keluar'}
                  </T>
                </View>
                <Amount value={show(accountIds ? summary.data?.[k] : 0)} />
              </View>
            );
          })}
        </View>
        {!hidden &&
          summary.data &&
          summary.data.income >= 0 &&
          summary.data.expense >= 0 &&
          summary.data.income + summary.data.expense > 0 && (
            <View style={{ flexDirection: 'row', height: 6, gap: 3 }}>
              <View
                style={{
                  flex: summary.data.income / (summary.data.income + summary.data.expense),
                  backgroundColor: colors.mint,
                  borderRadius: 4,
                }}
              />
              <View
                style={{
                  flex: summary.data.expense / (summary.data.income + summary.data.expense),
                  backgroundColor: colors.expense,
                  borderRadius: 4,
                }}
              />
            </View>
          )}
        <Notice message={summary.error?.message} />
        {!!accountIds && (
          <Button title="Analisis pengeluaran" icon={ChartNoAxesCombined} variant="soft" onPress={() => expand(true)} />
        )}
      </Card>
      {expanded && (
        <Sheet
          title="Analisis"
          close={() => {
            expand(false);
            setAnalysis('expense');
          }}
        >
          {report}{' '}
        </Sheet>
      )}
    </Enter>
  );
}
export function AccountList({
  accounts,
  hidden,
  open,
  create,
}: {
  accounts: Account[];
  hidden: boolean;
  open: (id: string) => void;
  create: () => void;
}) {
  return (
    <Enter i={1}>
      <View style={s.spread}>
        <T face="section">Rekening saya</T>
        <Button title="Tambah" onPress={create} icon={Plus} variant="link" />
      </View>
      {accounts.map((a) => {
        const Icon = a.accountCategory === 'current-account' ? Landmark : Wallet;
        return (
          <Pressable key={a.id} accessibilityRole="button" onPress={() => open(a.id)}>
            <Card style={s.row}>
              <View style={s.icon}>
                <Icon size={sizes.icon} color={colors.lavender} />
              </View>
              <View style={[s.grow, s.compact]}>
                <T face="button">{a.name}</T>
                <T tone={colors.muted} face="caption">
                  {kinds[a.accountCategory as keyof typeof kinds] ?? 'Aset'}
                </T>
              </View>
              <T face="button">{hidden ? '••••••' : money(a.currentBalance)}</T>
              <ChevronRight size={sizes.smallIcon} color={colors.muted} />
            </Card>
          </Pressable>
        );
      })}
    </Enter>
  );
}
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
        const Icon = transfer ? ArrowLeftRight : incoming ? ArrowDownLeft : ArrowUpRight;
        const tone = transfer ? colors.lavender : incoming ? colors.mint : colors.expense;
        const account = accounts.find((a) => a.id === row.accountId);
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
                <T numberOfLines={1} face="button">
                  {row.note || (transfer ? 'Transfer' : categoryName(categories.find((c) => c.id === row.categoryId)))}
                </T>
                <T tone={colors.muted} numberOfLines={1} face="caption">
                  {account?.name} · {time.slice(11, 16)} {zone}
                  {row.excludeFromStats ? ' · Di luar statistik' : ''}
                </T>
              </View>
              <T tone={tone} face="button">
                {hidden ? '••••••' : (incoming ? '+' : '−') + money(row.amount)}
              </T>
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
      <T face="title">{money(entry.amount)}</T>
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
          {history.isPending && <T>Memuat saldo…</T>}
          {report && (
            <>
              <Card>
                <T face="caption" tone={colors.muted}>
                  {offset ? 'Saldo akhir bulan' : 'Saldo bulan ini'}
                </T>
                <T face="title">{show(report.days[0]?.balance ?? report.opening)}</T>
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
