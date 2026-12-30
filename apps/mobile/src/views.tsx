import { useQuery } from '@tanstack/react-query';
import {
  ArrowDownLeft,
  ArrowUpRight,
  ArrowLeftRight,
  Wallet,
  Eye,
  EyeOff,
  ChevronRight,
  ChevronLeft,
  Landmark,
  Plus,
} from 'lucide-react-native';
import { useState } from 'react';
import { View, Pressable } from 'react-native';
import Svg, { Path } from 'react-native-svg';

import { api } from './api';
import { deviceBook } from './device-book';
import {
  categoryName,
  money,
  kinds,
  payments,
  localTime,
  period,
  type Zone,
  type Account,
  type Category,
  type Entry,
  type Summary,
} from './ledger';
import { Button, Card, Enter, T, s, space, sizes, colors, radius, Notice } from './ui';

export function Balance({
  total,
  zone,
  hidden,
  toggle,
  accountIds,
}: {
  accountIds: string;
  total: number;
  zone: Zone;
  hidden: boolean;
  toggle: () => void;
}) {
  const [offset, setOffset] = useState(0);
  const span = period(new Date().toISOString(), zone, offset);
  const month = new Date(localTime(span.from, zone)).toLocaleString('id-ID', {
    month: 'long',
    year: 'numeric',
    timeZone: 'UTC',
  });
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
  const show = (v?: number) => (hidden ? '••••••' : v === undefined ? '—' : money(v));
  return (
    <Enter>
      <Card
        style={{ backgroundColor: colors.mint, borderWidth: 0, overflow: 'hidden', gap: space.xs, padding: space.xl }}
      >
        <View
          pointerEvents="none"
          style={{ position: 'absolute', right: -55, top: -65, transform: [{ rotate: '-16deg' }] }}
        >
          <Svg width={260} height={245} viewBox="0 0 260 245">
            {Array.from({ length: 19 }, (_, i) => (
              <Path
                key={i}
                d={`M ${45 + i * 7} -20 Q ${210 + i * 7} 84 ${93 + i * 7} 119 T ${115 + i * 7} 270`}
                stroke={colors.ink}
                opacity={0.19}
                strokeWidth={1.2}
                fill="none"
              />
            ))}
          </Svg>
        </View>
        <View style={s.spread}>
          <T face="button" tone={colors.ink}>
            Total saldo
          </T>
          <Pressable
            hitSlop={12}
            accessibilityRole="button"
            accessibilityLabel={hidden ? 'Tampilkan saldo' : 'Sembunyikan saldo'}
            onPress={toggle}
          >
            {hidden ? <EyeOff color={colors.ink} size={sizes.icon} /> : <Eye color={colors.ink} size={sizes.icon} />}
          </Pressable>
        </View>
        <T
          face="balance"
          adjustsFontSizeToFit
          numberOfLines={1}
          tone={colors.ink}
          style={{ marginTop: space.sm, marginBottom: space.xl }}
        >
          {show(total)}
        </T>
        <T tone={colors.ink} face="label">
          RUPIAH / {zone}
        </T>
      </Card>
      <View style={s.spread}>
        <T face="section">{month}</T>
        <View style={s.row}>
          <Button
            title="Bulan sebelumnya"
            icon={ChevronLeft}
            iconOnly
            variant="soft"
            onPress={() => setOffset(offset - 1)}
          />
          <Button
            title="Bulan sesudahnya"
            icon={ChevronRight}
            iconOnly
            variant="soft"
            disabled={offset === 0}
            onPress={() => setOffset(offset + 1)}
          />
        </View>
      </View>
      <View style={s.row}>
        {(['income', 'expense'] as const).map((k) => {
          const income = k === 'income',
            Icon = income ? ArrowDownLeft : ArrowUpRight,
            tone = income ? colors.mint : colors.expense;
          return (
            <Card key={k} style={[s.grow, { padding: space.md, gap: space.sm }]}>
              <View style={[s.row, { gap: space.xs }]}>
                <Icon color={tone} size={sizes.smallIcon} />
                <T tone={colors.muted} face="caption">
                  {income ? 'Masuk' : 'Keluar'}
                </T>
              </View>
              <T numberOfLines={1} adjustsFontSizeToFit face="section">
                {show(accountIds ? summary.data?.[k] : 0)}
              </T>
            </Card>
          );
        })}
      </View>
      <Notice message={summary.error?.message} />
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
      {rows.length === 0 && (
        <Card>
          <T tone={colors.muted}>Belum ada transaksi.</T>
        </Card>
      )}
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
            <Pressable accessibilityRole="button" onPress={() => select(row)} style={s.row}>
              <View style={[s.icon, { borderRadius: radius.round, backgroundColor: tone + '18' }]}>
                <Icon size={sizes.icon} color={tone} />
              </View>
              <View style={[s.grow, s.compact]}>
                <T numberOfLines={1} face="button">
                  {row.note || (transfer ? 'Transfer' : categoryName(categories.find((c) => c.id === row.categoryId)))}
                </T>
                <T tone={colors.muted} numberOfLines={1} face="caption">
                  {account?.name} · {time.slice(11, 16)}
                </T>
              </View>
              <T tone={tone} face="button">
                {hidden ? '••••••' : (incoming ? '+' : '−') + money(row.amount)}
              </T>
            </Pressable>
          </View>
        );
      })}
    </View>
  );
}
export function Detail({ entry, zone, refund }: { entry: Entry; zone: Zone; refund: () => void }) {
  return (
    <Card>
      <T face="title">{money(entry.amount)}</T>
      <T>{entry.note || 'Tanpa catatan'}</T>
      <T tone={colors.muted}>
        {localTime(entry.time, zone).slice(0, 16).replace('T', ' ')} {zone} ·{' '}
        {payments[entry.paymentType as keyof typeof payments] ?? 'Lainnya'}
      </T>
      {entry.transactionType === 'expense' && entry.transferNature === 'not_transfer' && (
        <Button title="Catat pengembalian dana" onPress={refund} />
      )}
    </Card>
  );
}
