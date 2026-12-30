import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { View } from 'react-native';

import { api } from './api';
import { localTime, money, period, type Zone } from './ledger';
import { Loading, Amount, Tap, Card, Enter, Notice, T, s, colors, space, radius, sizes } from './ui';

type Month = { periodStart: string; income: number; expenses: number; netFlow: number };
const monthName = (day: string) =>
  new Date(day + 'T12:00:00Z').toLocaleDateString('id-ID', { month: 'short', timeZone: 'UTC' });
export function CashFlow({
  anchor,
  zone,
  accountIds,
  hidden,
}: {
  anchor: string;
  zone: Zone;
  accountIds: string;
  hidden: boolean;
}) {
  const from = localTime(period(anchor, zone, -5).from, zone).slice(0, 10);
  const to = localTime(period(anchor, zone).to, zone).slice(0, 10);
  const [index, choose] = useState(5);
  const flow = useQuery({
    queryKey: ['book', 'cash-flow', zone, accountIds, from, to],
    queryFn: async () =>
      api<{ periods: Month[] }>(
        '/stats/cash-flow?' +
          new URLSearchParams({
            from,
            to,
            accountIds,
            granularity: 'monthly',
            excludePlanned: 'true',
            alignToPayday: 'false',
          }),
        undefined,
        { 'X-Timezone': zone },
      ),
  });
  const rows = flow.data?.periods ?? [];
  const selected = rows[index];
  const peak = Math.max(1, ...rows.flatMap((m) => [m.income, m.expenses]));
  const show = (value: number) => (hidden ? '••••••' : money(value));
  if (flow.isPending) return <Loading label="Memuat arus kas…" />;
  if (!selected) return <Notice message={flow.error?.message ?? 'Belum ada data bulan ini.'} />;
  return (
    <Enter>
      <Card>
        <T face="caption" tone={colors.muted}>
          SELISIH BERSIH · {monthName(selected.periodStart).toUpperCase()} {selected.periodStart.slice(0, 4)} · {zone}
        </T>
        <Amount large value={show(selected.netFlow)} />
        {!hidden && (
          <View style={{ flexDirection: 'row' }}>
            {rows.map((m, i) => (
              <Tap
                feedback
                key={m.periodStart}
                accessibilityRole="button"
                accessibilityState={{ selected: i === index }}
                accessibilityLabel={
                  monthName(m.periodStart) +
                  ' ' +
                  m.periodStart.slice(0, 4) +
                  ', masuk ' +
                  money(m.income) +
                  ', keluar ' +
                  money(m.expenses)
                }
                onPress={() => choose(i)}
                style={[
                  s.grow,
                  s.compact,
                  {
                    alignItems: 'center',
                    borderRadius: radius.control,
                    backgroundColor: i === index ? colors.raised : colors.panel,
                    paddingVertical: space.sm,
                  },
                ]}
              >
                <View style={{ height: sizes.touch * 2, flexDirection: 'row', alignItems: 'flex-end', gap: space.xs }}>
                  {[m.income, m.expenses].map((v, k) => (
                    <View
                      key={k}
                      style={{
                        width: space.sm,
                        height: v > 0 ? Math.max(space.xs, (sizes.touch * 2 * v) / peak) : 1,
                        borderRadius: radius.round,
                        backgroundColor: v <= 0 ? colors.muted : k ? colors.expense : colors.mint,
                      }}
                    />
                  ))}
                </View>
                <T face="caption" tone={i === index ? colors.text : colors.muted}>
                  {monthName(m.periodStart)}
                </T>
              </Tap>
            ))}
          </View>
        )}
        <View style={s.spread}>
          <T tone={colors.mint}>Masuk bersih</T>
          <T face="button">{show(selected.income)}</T>
        </View>
        <View style={s.spread}>
          <T tone={colors.expense}>Keluar bersih</T>
          <T face="button">{show(selected.expenses)}</T>
        </View>
      </Card>
      <T tone={colors.muted}>
        Enam bulan sampai bulan yang dipilih. Ketuk bulan untuk melihat rinciannya. Pengembalian dana mengurangi
        pengeluaran asal. Transfer antarrekening dan jadwal belum dibayar tidak dihitung.
      </T>
    </Enter>
  );
}
