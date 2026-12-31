import { useMutation, useQuery } from '@tanstack/react-query';
import {
  ArrowDown,
  ArrowUpRight,
  ArrowUp,
  Columns2,
  Minus,
  Plus,
  RectangleHorizontal,
  CalendarClock,
  Banknote,
  ChartPie,
  ReceiptText,
  Layers,
} from 'lucide-react-native';
import { useContext, useState } from 'react';
import { useWindowDimensions, View } from 'react-native';
import Animated, { LinearTransition, useReducedMotion } from 'react-native-reanimated';

import { api } from './api';
import type { Bill } from './bills';
import { deviceBook } from './device-book';
import type { Projection } from './forecast';
import { money, type Account } from './ledger';
import {
  Button,
  Notice,
  Sheet,
  T,
  Tap,
  Accent,
  colors,
  space,
  s,
  widgetTone,
  tileShape,
  accents,
  ink,
  amber,
  dataBlue,
} from './ui';
import {
  catalog,
  dashboardRows,
  widgets,
  placement,
  available,
  resizable,
  defaultWidgets,
  type Placement,
} from './widgets';

export function WidgetEditor({
  initial,
  recentFirst,
  save,
  close,
}: {
  initial: Placement[];
  recentFirst: boolean;
  save: (layout: Placement[]) => Promise<void>;
  close: () => void;
}) {
  const [items, set] = useState(initial);
  const { width: screen, fontScale } = useWindowDimensions();
  const narrow = screen / fontScale < 355;
  const rows = dashboardRows(items, screen / fontScale >= 320);
  const reduced = useReducedMotion();
  const commit = useMutation({ mutationFn: save, networkMode: 'always' });
  function move(i: number, step: number) {
    const copy = [...items];
    copy.splice(i + step, 0, ...copy.splice(i, 1));
    set(copy);
  }
  return (
    <Sheet
      title="Atur Dasbor"
      companion={false}
      close={() => {
        if (!commit.isPending) close();
      }}
    >
      <View accessible={false} aria-hidden importantForAccessibility="no-hide-descendants" style={{ gap: 4 }}>
        {rows.map((row) => (
          <View key={row[0].id} style={[s.row, { gap: 4 }]}>
            {row.map(({ id }) => {
              const wallet = id === 'balance-trend';
              return (
                <View
                  key={id}
                  style={{
                    flex: 1,
                    borderRadius: 11,
                    backgroundColor: widgetTone(id),
                    paddingVertical: wallet ? 11 : 5,
                    paddingHorizontal: 8,
                  }}
                >
                  <T face="caption" tone={colors.text} style={{ textAlign: 'center' }}>
                    {catalog[id]}
                  </T>
                </View>
              );
            })}
          </View>
        ))}
      </View>
      <T face="caption" tone={colors.muted}>
        Dua widget ringkas yang bersebelahan bisa berbagi baris.
      </T>
      <View>
        {items.map(({ id, width }, i) => (
          <Animated.View
            key={id}
            layout={reduced ? undefined : LinearTransition.duration(190)}
            style={{
              flexDirection: narrow ? 'column' : 'row',
              alignItems: narrow ? 'stretch' : 'center',
              paddingVertical: space.sm,
              borderTopWidth: 1,
              borderColor: colors.border,
            }}
          >
            <View style={narrow ? s.spread : [s.grow, s.compact]}>
              <T face="button" style={{ flexShrink: 1 }}>
                {catalog[id]}
              </T>
              <T face="caption" tone={colors.muted}>
                {width === 1 ? 'Ringkas' : 'Penuh'}
              </T>
            </View>
            <View style={narrow ? s.spread : [s.row, { gap: 0 }]}>
              <Button
                title={'Naikkan ' + catalog[id]}
                variant="link"
                iconOnly
                icon={ArrowUp}
                disabled={!i || commit.isPending}
                onPress={() => move(i, -1)}
              />
              <Button
                title={'Turunkan ' + catalog[id]}
                variant="link"
                iconOnly
                icon={ArrowDown}
                disabled={i === items.length - 1 || commit.isPending}
                onPress={() => move(i, 1)}
              />
              {resizable(id) && (
                <Button
                  title={(width === 1 ? 'Lebarkan ' : 'Ringkas ') + catalog[id]}
                  variant="link"
                  iconOnly
                  icon={width === 1 ? RectangleHorizontal : Columns2}
                  disabled={commit.isPending}
                  onPress={() => set(items.map((item) => (item.id === id ? placement(id, width === 1) : item)))}
                />
              )}
              <Button
                title={'Sembunyikan ' + catalog[id]}
                variant="link"
                iconOnly
                icon={Minus}
                disabled={items.length === 1 || commit.isPending}
                onPress={() => set(items.filter((item) => item.id !== id))}
              />
            </View>
          </Animated.View>
        ))}
      </View>
      {commit.isError && <Notice message="Susunan belum tersimpan. Coba lagi." />}
      <Button title="Simpan susunan" disabled={commit.isPending} onPress={() => commit.mutate(items)} />
      <View style={{ gap: space.sm }}>
        {widgets
          .filter((id) => available(id, !!deviceBook) && !items.some((item) => item.id === id))
          .map((id) => (
            <Button
              key={id}
              icon={Plus}
              title={'Tambahkan ' + catalog[id]}
              disabled={commit.isPending}
              variant="soft"
              onPress={() => set([...items, placement(id)])}
            />
          ))}
      </View>
      <Button
        title="Susunan awal"
        variant="link"
        disabled={commit.isPending}
        onPress={() => set(defaultWidgets(!!deviceBook, recentFirst))}
      />
    </Sheet>
  );
}

const symbols = {
  'cash-accounts': Banknote,
  'assets-liabilities': Layers,
  'planned-overview': CalendarClock,
  'subscriptions-overview': ReceiptText,
  budget: ChartPie,
};
export type SummaryWidget = keyof typeof symbols;
export function SummaryTile({
  square,
  id,
  accounts,
  hidden,
  open,
}: {
  square?: number;
  id: SummaryWidget;
  accounts: Account[];
  hidden: boolean;
  open: () => void;
}) {
  const Icon = symbols[id];
  const accent = useContext(Accent);
  const tone =
    accent !== accents.vivid
      ? accent.signal
      : id === 'cash-accounts'
        ? ink.income
        : id === 'budget'
          ? dataBlue
          : id === 'assets-liabilities'
            ? ink.transfer
            : amber;
  const summary = useQuery({
    queryKey: ['book', 'projection'],
    enabled: !hidden && id === 'planned-overview',
    queryFn: async () => (deviceBook ? deviceBook.projections() : api<Projection[]>('/transactions/planned-summary')),
  });
  const bills = useQuery({
    queryKey: ['book', 'subscriptions', 'active'],
    enabled: !hidden && id === 'subscriptions-overview',
    queryFn: () => api<Bill[]>('/subscriptions?isActive=true&sortBy=dueDate'),
  });
  const plans = useQuery({
    queryKey: ['book', 'widget', 'budgets'],
    enabled: !hidden && id === 'budget',
    queryFn: () => api<{ id: string }[]>('/budget-plans'),
  });
  const data =
    id === 'planned-overview' ? summary : id === 'subscriptions-overview' ? bills : id === 'budget' ? plans : null;
  const visible = accounts.filter((a) => !a.excludeFromStats);
  function value() {
    if (hidden) return '••••••';
    if (data?.isError) return 'Gagal memuat';
    if (data?.isPending) return 'Memuat…';
    if (id === 'planned-overview') return summary.data?.reduce((sum, p) => sum + p.count, 0) + ' jadwal';
    if (id === 'subscriptions-overview') return bills.data?.length + ' aktif';
    if (id === 'budget') return plans.data?.length + ' anggaran';
    if (id === 'cash-accounts')
      return money(visible.filter((a) => a.accountCategory === 'cash').reduce((sum, a) => sum + a.currentBalance, 0));
    return (
      'Aset ' +
      money(visible.reduce((sum, a) => sum + Math.max(a.currentBalance, 0), 0)) +
      '\nUtang ' +
      money(visible.reduce((sum, a) => sum + Math.max(-a.currentBalance, 0), 0))
    );
  }
  return (
    <Tap
      accessibilityRole="button"
      feedback
      onPress={open}
      style={[
        tileShape,
        {
          backgroundColor: widgetTone(id),
          flexGrow: 1,
          gap: 12,
          padding: square ? 14 : 16,
          minHeight: square ?? 94,
          alignItems: square ? 'stretch' : 'center',
          flexDirection: square ? 'column' : 'row',
          justifyContent: square ? 'space-between' : 'flex-start',
        },
      ]}
    >
      <View style={s.spread}>
        <View
          style={{
            width: 42,
            height: 42,
            borderRadius: 15,
            backgroundColor: tone + '24',
            justifyContent: 'center',
            alignItems: 'center',
          }}
        >
          <Icon size={22} strokeWidth={1.9} color={tone === dataBlue ? '#86ACFF' : tone} />
        </View>
        {!!square && <ArrowUpRight color={colors.muted} size={17} />}
      </View>
      <View style={[s.compact, !square && s.grow]}>
        <T face="button" tone={colors.muted}>
          {catalog[id]}
        </T>
        <T face="section" style={{ fontSize: id === 'assets-liabilities' ? 15 : 18 }}>
          {value()}
        </T>
      </View>
      {!square && <ArrowUpRight color={colors.muted} size={17} />}
    </Tap>
  );
}
