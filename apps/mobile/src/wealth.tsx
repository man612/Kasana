import type { GetNetWorthHistoryResponse } from '@bt/shared/types/stats/net-worth';
import { useQuery } from '@tanstack/react-query';
import { ArrowUpRight } from 'lucide-react-native';
import { View } from 'react-native';

import { api } from './api';
import { Breakdown } from './charts';
import { localTime, money, type Zone } from './ledger';
import { Loading } from './ui';
import { Card, Enter, Notice, T, colors, s, Tap, tileShape, Amount } from './ui';

export function Wealth({ end, zone, hidden, open }: { end: string; zone: Zone; hidden: boolean; open?: () => void }) {
  const today = localTime(new Date().toISOString(), zone).slice(0, 10);
  const last = localTime(end, zone).slice(0, 10);
  const day = last > today ? today : last;
  const report = useQuery({
    queryKey: ['book', 'wealth', zone, day],
    queryFn: () =>
      api<GetNetWorthHistoryResponse>(
        '/stats/net-worth-history?' + new URLSearchParams({ from: day, to: day, granularity: 'monthly' }),
      ),
  });
  const point = report.data?.points[0];
  const show = (n: number) => (hidden ? '••••••' : money(n));
  if (report.isPending) return <Loading label="Menghitung aset…" />;
  if (!point)
    return (
      <Notice message={report.error?.message ?? (report.isPending ? 'Menghitung aset…' : 'Belum ada data aset.')} />
    );
  const date = new Date(point.date).toLocaleDateString('id-ID', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  });
  if (open)
    return (
      <Tap
        feedback
        accessibilityRole="button"
        onPress={open}
        style={[tileShape, { backgroundColor: colors.panel, gap: 8 }]}
      >
        <View style={s.spread}>
          <T face="button">Kekayaan bersih</T>
          <ArrowUpRight size={17} color={colors.muted} />
        </View>
        <Amount value={show(point.netWorth)} />
        <T face="caption" tone={colors.muted}>
          {date} · {zone}
          {report.data?.degraded ? ' · Sebagian harga acuan' : ''}
        </T>
      </Tap>
    );
  const line = (name: string, n: number) => (
    <View style={s.spread}>
      <T style={s.grow} tone={colors.muted}>
        {name}
      </T>
      <T face="button">{show(n)}</T>
    </View>
  );
  return (
    <Enter>
      <Card>
        <T face="caption" tone={colors.muted}>
          KEKAYAAN BERSIH · {date} · {zone}
        </T>
        <Breakdown
          label="Aset dan kewajiban"
          amount={show(point.netWorth)}
          hidden={hidden}
          values={[Math.abs(point.liabilitiesTotal), point.assetsTotal]}
        />
        <View style={s.line} />
        <T tone={colors.mint} face="button">
          Aset · {show(point.assetsTotal)}
        </T>
        {line('Kas dan rekening', point.assets.cash)}
        {line('Investasi', point.assets.investments)}
        {line('Kendaraan', point.assets.vehicles)}
        {line('Usaha', point.assets.ventures)}
        <View style={s.line} />
        <T tone={colors.expense} face="button">
          Kewajiban · {show(point.liabilitiesTotal)}
        </T>
        {line('Pinjaman', point.liabilities.loan)}
        {line('Kartu kredit', point.liabilities['credit-card'])}
        {line('Cerukan', point.liabilities.overdraft)}
      </Card>
      {report.data?.degraded && (
        <Notice message="Ada harga pasar yang belum tersedia. Sebagian nilai memakai harga acuan." />
      )}
      <T tone={colors.muted}>
        Nilai aset dikurangi kewajiban pada tanggal tersebut. Harga aset manual mengikuti pembaruan terakhir yang sudah
        dicatat saat itu.
      </T>
    </Enter>
  );
}
