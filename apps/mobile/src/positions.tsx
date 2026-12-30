import { useMutation, useQuery } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { useState } from 'react';
import { View } from 'react-native';

import { api } from './api';
import { Breakdown, seriesColor } from './charts';
import { amount, money, localTime, type Zone } from './ledger';
import { Loading, Button, Card, Field, Notice, Sheet, T, colors, s } from './ui';

type Position = {
  symbol: string;
  name: string;
  cost: number;
  price: number;
  units: number;
  value: number;
  version: string;
  recordedAt: string;
};
function unitsOf(input: string) {
  const [whole, fraction = ''] = input.trim().replace(',', '.').split('.');
  if (!/^\d{1,9}([.,]\d{1,6})?$/.test(input.trim()))
    throw Error('Masukkan jumlah unit dengan maksimal enam angka desimal.');
  const units = Number(whole) * 1000000 + Number(fraction.padEnd(6, '0'));
  if (units < 1) throw Error('Jumlah unit harus lebih dari nol.');
  return units;
}
export function Positions({
  portfolio,
  zone,
  hidden,
  close,
}: {
  portfolio: { id: string; name: string };
  zone: Zone;
  hidden: boolean;
  close: () => void;
}) {
  const path = '/investments/portfolios/' + portfolio.id + '/positions';
  const list = useQuery({ queryKey: ['book', 'positions', portfolio.id], queryFn: () => api<Position[]>(path) });
  const [edit, select] = useState<Position | 'new'>();
  const [symbol, setSymbol] = useState('');
  const [name, setName] = useState('');
  const [units, setUnits] = useState('');
  const [cost, setCost] = useState('');
  const [price, setPrice] = useState('');
  const [version, setVersion] = useState('');
  const show = (n: number) => (hidden ? '••••••' : money(n));
  const value = list.data?.reduce((sum, row) => sum + row.value, 0) ?? 0;
  const capital = list.data?.reduce((sum, row) => sum + row.cost, 0) ?? 0;
  const save = useMutation({
    mutationFn: async () => {
      if (!edit || !version) throw Error('Pilih aset terlebih dahulu.');
      const asset =
        edit === 'new'
          ? {
              symbol: symbol.trim().toUpperCase(),
              name: name.trim(),
              units: unitsOf(units),
              cost: amount(cost),
              previous: null,
            }
          : { symbol: edit.symbol, name: edit.name, units: edit.units, cost: edit.cost, previous: edit.version };
      if (!/^[A-Z0-9][A-Z0-9.-]{0,19}$/.test(asset.symbol))
        throw Error('Gunakan huruf, angka, titik atau tanda hubung untuk kode.');
      const result = await api<{ version: string }>(path, { ...asset, price: amount(price), version });
      if (result.version !== version) throw Error('Harga belum terkonfirmasi.');
    },
    onSuccess: async () => {
      await list.refetch();
      select(undefined);
    },
    onError: () => void list.refetch(),
  });
  const open = (entry: Position | 'new') => {
    setVersion(randomUUID());
    save.reset();
    select(entry);
    setSymbol('');
    setName('');
    setUnits('');
    setCost('');
    setPrice('');
  };
  const back = () => {
    if (!save.isPending) {
      if (edit) select(undefined);
      else close();
    }
  };
  return (
    <Sheet
      key={edit ? 'edit' : 'overview'}
      concealed={hidden && !!edit}
      title={edit ? (edit === 'new' ? 'Aset baru' : 'Perbarui harga') : portfolio.name}
      close={back}
    >
      <Notice message={list.error?.message} />
      {edit ? (
        <>
          {edit === 'new' ? (
            <>
              <Field title="Nama aset" value={name} onChangeText={setName} maxLength={80} placeholder="Emas batangan" />
              <Field
                title="Kode aset"
                value={symbol}
                onChangeText={setSymbol}
                autoCapitalize="characters"
                maxLength={20}
                placeholder="EMAS"
              />
              <Field
                title="Jumlah unit"
                value={units}
                onChangeText={setUnits}
                keyboardType="decimal-pad"
                placeholder="1,5"
              />
              <Field
                title="Total modal (Rp)"
                value={cost}
                onChangeText={setCost}
                keyboardType="number-pad"
                maxLength={12}
              />
            </>
          ) : (
            <Card>
              <T face="section">{edit.name}</T>
              <T>Harga terakhir · {money(edit.price)}</T>
            </Card>
          )}
          <Field
            title="Harga per unit (Rp)"
            value={price}
            onChangeText={setPrice}
            keyboardType="number-pad"
            maxLength={12}
          />
          <T tone={colors.muted}>Pencatatan nilai aset tidak memindahkan uang dari rekening.</T>
          <Notice message={save.error?.message} />
          <Button
            title={edit === 'new' ? 'Simpan aset' : 'Simpan harga'}
            disabled={
              save.isPending || !price || (edit === 'new' && (!name.trim() || !symbol.trim() || !units || !cost))
            }
            onPress={() => save.mutate()}
          />
        </>
      ) : (
        <>
          {list.isPending && <Loading label="Memuat portofolio…" />}
          {list.data && (
            <Card>
              <Breakdown
                label="Nilai aset manual"
                amount={show(value)}
                hidden={hidden}
                values={list.data.map((r) => r.value)}
              />
              <T>Modal · {show(capital)}</T>
              <T tone={hidden ? colors.muted : value >= capital ? colors.mint : colors.expense}>
                Selisih · {show(value - capital)}
              </T>
            </Card>
          )}
          {list.data?.map((row, i) => (
            <Card key={row.symbol}>
              <View style={s.spread}>
                <T style={s.grow} face="button">
                  {row.name}
                </T>
                <T tone={seriesColor(i)} face="label">
                  {row.symbol}
                </T>
              </View>
              <T face="section">{show(row.value)}</T>
              <T tone={colors.muted}>
                {hidden ? '••••••' : (row.units / 1000000).toLocaleString('id-ID', { maximumFractionDigits: 6 })} unit ×{' '}
                {show(row.price)}
              </T>
              <T face="caption" tone={colors.muted}>
                Diperbarui {localTime(row.recordedAt, zone).slice(0, 16).replace('T', ' ')} {zone}
              </T>
              <Button title="Perbarui harga" variant="soft" onPress={() => open(row)} />
            </Card>
          ))}
          <Button title="Tambah aset" onPress={() => open('new')} disabled={!list.data} />
        </>
      )}
    </Sheet>
  );
}
