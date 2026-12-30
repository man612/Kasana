import { useMutation, useQuery } from '@tanstack/react-query';
import {
  ArrowDown,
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
import { useState } from 'react';
import { View } from 'react-native';
import Animated, { LinearTransition, useReducedMotion } from 'react-native-reanimated';

import { api } from './api';
import type { Bill } from './bills';
import { deviceBook } from './device-book';
import type { Projection } from './forecast';
import { money, type Account } from './ledger';
import { Button, Notice, Sheet, T, Tap, colors, space, s } from './ui';
import { catalog, widgets, placement, available, resizable, defaultWidgets, type Placement } from './widgets';

export function WidgetEditor({
  initial,
  save,
  close,
}: {
  initial: Placement[];
  save: (layout: Placement[]) => Promise<void>;
  close: () => void;
}) {
  const [items, set] = useState(initial);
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
      <T tone={colors.muted}>Urutkan dari atas. Dua widget ringkas yang bersebelahan bisa berbagi baris.</T>
      <View style={{ gap: space.sm }}>
        {items.map(({ id, width }, i) => (
          <Animated.View
            key={id}
            layout={reduced ? undefined : LinearTransition.duration(190)}
            style={[s.panel, { padding: space.sm, gap: space.xs }]}
          >
            <View style={[s.spread, { paddingHorizontal: space.sm }]}>
              <T face="button" style={s.grow}>
                {catalog[id]}
              </T>
              <T face="caption" tone={colors.muted}>
                {width === 1 ? 'Ringkas' : 'Penuh'}
              </T>
            </View>
            <View style={s.spread}>
              <Button
                title={'Naikkan ' + catalog[id]}
                variant="soft"
                iconOnly
                icon={ArrowUp}
                disabled={!i || commit.isPending}
                onPress={() => move(i, -1)}
              />
              <Button
                title={'Turunkan ' + catalog[id]}
                variant="soft"
                iconOnly
                icon={ArrowDown}
                disabled={i === items.length - 1 || commit.isPending}
                onPress={() => move(i, 1)}
              />
              {resizable(id) && (
                <Button
                  title={(width === 1 ? 'Lebarkan ' : 'Ringkas ') + catalog[id]}
                  variant="soft"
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
      {commit.isError && <Notice message="Susunan belum tersimpan. Coba lagi." />}
      <Button title="Simpan susunan" disabled={commit.isPending} onPress={() => commit.mutate(items)} />
      <Button
        title="Susunan awal"
        variant="link"
        disabled={commit.isPending}
        onPress={() => set(defaultWidgets(!!deviceBook))}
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
  id,
  accounts,
  hidden,
  open,
}: {
  id: SummaryWidget;
  accounts: Account[];
  hidden: boolean;
  open: () => void;
}) {
  const Icon = symbols[id];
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
    <Tap accessibilityRole="button" feedback onPress={open} style={[s.panel, { flexGrow: 1, gap: space.sm }]}>
      <Icon size={19} color={colors.accent} />
      <T face="caption" tone={colors.muted}>
        {catalog[id]}
      </T>
      <T face="button">{value()}</T>
    </Tap>
  );
}
