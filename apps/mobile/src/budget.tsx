import type { BudgetPlanPeriod, BudgetPlanPeriodView, BudgetPlanPeriodViewLine } from '@bt/shared/types/budget-plans';
import { useMutation, useQuery } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight } from 'lucide-react-native';
import { useState } from 'react';
import { View } from 'react-native';

import { api } from './api';
import { amount, categoryName, money, type Category } from './ledger';
import { Amount, Progress, Loading, Button, Card, Choices, Field, Notice, Sheet, T, colors, s } from './ui';

export function BudgetSheet({
  id,
  hidden,
  categories,
  close,
}: {
  id: string;
  hidden: boolean;
  categories: Category[];
  close: () => void;
}) {
  const root = '/budget-plans/' + id;
  const [chosen, choose] = useState('');
  const [category, select] = useState('');
  const [edit, setEdit] = useState<BudgetPlanPeriodViewLine>();
  const [value, setValue] = useState('');
  const [scope, setScope] = useState('this_period');
  const periods = useQuery({
    queryKey: ['book', 'periods', id],
    queryFn: () => api<BudgetPlanPeriod[]>(root + '/periods'),
  });
  const dates = periods.data ?? [];
  const index = dates.findIndex((p) => (chosen ? p.id === chosen : p.isCurrent));
  const period = dates[index];
  const path = root + '/periods/' + period?.id;
  const view = useQuery({
    queryKey: ['book', 'budget', id, period?.id],
    enabled: !!period,
    queryFn: () => api<BudgetPlanPeriodView>(path),
  });
  const report = view.data;
  const show = (n: number) => (hidden ? '••••••' : money(n));
  const used = new Set(report?.lines.flatMap((line) => line.categoryIds));
  const available = categories.filter((c) => !c.parentId && c.key !== 'income' && !used.has(c.id));
  const add = useMutation({
    mutationFn: async () => {
      const picked = available.find((c) => c.id === category);
      if (!picked) throw new Error('Pilih kategori untuk pos baru.');
      return api(root + '/lines', { name: categoryName(picked), categoryIds: [picked.id] });
    },
    onSuccess: async () => {
      select('');
      await view.refetch();
    },
    onError: () => void view.refetch(),
  });
  const save = useMutation({
    mutationFn: async () => {
      if (!edit) throw new Error('Buka kembali pos anggaran.');
      return api(path + '/lines/' + edit.lineId + '/assignment', { amount: amount(value), scope }, {}, 'PUT');
    },
    onSuccess: async () => {
      setEdit(undefined);
      await view.refetch();
    },
  });
  const busy = add.isPending || save.isPending;
  const go = (i: number) => {
    const next = dates[i];
    if (!next || busy) return;
    add.reset();
    save.reset();
    choose(next.id);
    select('');
  };
  const label = period
    ? new Date(period.startDate).toLocaleDateString('id-ID', { month: 'long', year: 'numeric', timeZone: 'UTC' })
    : '';
  return (
    <Sheet
      key={edit ? 'edit' : 'overview'}
      concealed={hidden && !!edit}
      title={edit ? 'Batas pengeluaran' : 'Rincian anggaran'}
      close={() => {
        if (!busy) {
          if (edit) setEdit(undefined);
          else close();
        }
      }}
    >
      <View style={s.spread}>
        <T face="section" style={s.grow}>
          {label}
        </T>
        {!edit && (
          <View style={s.row}>
            <Button
              icon={ChevronLeft}
              title="Periode sebelumnya"
              iconOnly
              variant="soft"
              disabled={busy || index <= 0}
              onPress={() => go(index - 1)}
            />
            <Button
              icon={ChevronRight}
              title="Periode berikutnya"
              iconOnly
              variant="soft"
              disabled={busy || !dates[index + 1]}
              onPress={() => go(index + 1)}
            />
          </View>
        )}
      </View>
      <Notice message={periods.error?.message ?? view.error?.message} />
      {periods.isPending || (period && view.isPending) ? <Loading label="Memuat anggaran…" /> : null}
      {edit ? (
        <>
          <T face="button">{edit.name}</T>
          <Field
            title="Batas (Rp)"
            keyboardType="number-pad"
            value={value}
            onChangeText={(n) => setValue(n.replace(/\D/g, '').slice(0, 12))}
          />
          <Choices
            title="Berlaku untuk"
            items={{ this_period: 'Bulan ini saja', from_here: 'Mulai bulan ini' }}
            value={scope}
            select={setScope}
          />
          <T tone={colors.muted}>Batas khusus satu bulan mengesampingkan batas rutin pada bulan tersebut.</T>
          <Notice message={save.error?.message} />
          <Button title="Simpan batas" disabled={busy || !value} onPress={() => save.mutate()} />
        </>
      ) : (
        report && (
          <>
            <Card>
              <T tone={colors.muted}>Sisa anggaran</T>
              <Amount large value={show(report.header.totalAvailable)} />
              <T>Alokasi · {show(report.header.totalAssigned)}</T>
              <T>Pengeluaran bersih · {show(-report.header.totalActivity)}</T>
            </Card>
            {report.lines.map((line) => (
              <Card key={line.lineId}>
                <T face="button">{line.name}</T>
                {!hidden && line.assigned > 0 && (
                  <Progress
                    fraction={-line.activity / line.assigned}
                    tone={line.available < 0 ? colors.expense : colors.accent}
                  />
                )}
                <T>
                  {show(-line.activity)} dari {show(line.assigned)}
                </T>
                <T tone={hidden ? colors.muted : line.available < 0 ? colors.expense : colors.mint}>
                  {hidden
                    ? 'Sisa disembunyikan'
                    : line.available < 0
                      ? 'Melebihi batas ' + money(-line.available)
                      : 'Sisa ' + money(line.available)}
                </T>
                <Button
                  title="Atur batas"
                  variant="soft"
                  disabled={busy}
                  onPress={() => {
                    setEdit(line);
                    setValue(String(line.assigned));
                    setScope('this_period');
                    save.reset();
                  }}
                />
              </Card>
            ))}
            {report.unbudgeted.some((c) => c.activity < 0) && (
              <Card>
                <T face="button">Di luar pos anggaran</T>
                {report.unbudgeted
                  .filter((c) => c.activity < 0)
                  .map((c) => (
                    <View style={s.spread} key={c.categoryId}>
                      <T style={s.grow}>{categoryName(categories.find((item) => item.id === c.categoryId))}</T>
                      <T>{show(-c.activity)}</T>
                    </View>
                  ))}
              </Card>
            )}
            {period?.isCurrent && available.length > 0 && (
              <>
                <Choices
                  title="Kategori pos baru"
                  items={Object.fromEntries(available.map((c) => [c.id, categoryName(c)]))}
                  value={category}
                  select={select}
                />
                <Notice message={add.error?.message} />
                <Button title="Tambah pos" disabled={!category || busy} onPress={() => add.mutate()} />
              </>
            )}
          </>
        )
      )}
    </Sheet>
  );
}
