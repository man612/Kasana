import { useMutation } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { Wallet, ArrowLeftRight, Tags, CreditCard, ChevronRight } from 'lucide-react-native';
import { useState } from 'react';
import { View } from 'react-native';

import { api } from './api';
import { DateControl, Pick, RupiahInput, Segment } from './controls';
import { deviceBook } from './device-book';
import {
  localTime,
  zones,
  type Zone,
  amount,
  categoryName,
  command,
  revise,
  kinds,
  money,
  payments,
  type Account,
  type Category,
  type Draft,
  type Pending,
  type Entry,
} from './ledger';
import { Button, Card, Choices, Field, Notice, Sheet, T, colors, s } from './ui';

const digits = (v: string) => v.replace(/\D/g, '').slice(0, 12);
export function AccountForm({ done, close }: { done: () => void; close: () => void }) {
  const [name, setName] = useState('');
  const [start, setStart] = useState('');
  const [kind, setKind] = useState('cash');
  const save = useMutation({
    mutationFn: async () =>
      deviceBook
        ? deviceBook.create(randomUUID(), name.trim(), kind, amount(start || '0'))
        : api('/accounts', {
            currencyCode: 'IDR',
            name: name.trim(),
            initialBalance: amount(start || '0'),
            accountCategory: kind,
          }),
    onSuccess: done,
  });
  return (
    <Sheet
      title="Rekening baru"
      close={() => {
        if (!save.isPending) close();
      }}
    >
      <Field
        title="Nama rekening"
        value={name}
        onChangeText={setName}
        maxLength={60}
        placeholder="Misalnya, BCA Harian"
      />
      <Choices title="Jenis rekening" value={kind} select={setKind} items={kinds} />
      <Field
        title="Saldo awal (Rp)"
        value={start}
        keyboardType="number-pad"
        onChangeText={(v) => setStart(digits(v))}
        placeholder="0"
      />
      <Notice message={save.error?.message} />
      <Button title="Simpan rekening" disabled={!name.trim() || save.isPending} onPress={() => save.mutate()} />
    </Sheet>
  );
}
export function TransactionForm({
  hidden,
  projected,
  loan,
  planDate,
  planning: fromPlan,
  zone,
  accounts,
  categories,
  initial,
  close,
  save,
  refund,
}: {
  hidden: boolean;
  projected: boolean;
  loan?: Account;
  planDate?: string;
  planning: boolean;
  zone: Zone;
  accounts: Account[];
  categories: Category[];
  initial: string;
  close: () => void;
  save: (p: Pending) => Promise<void>;
  refund?: Entry;
}) {
  const [planning, setPlanning] = useState(fromPlan);
  const [past, setPast] = useState('');
  const [date, setDate] = useState(
    planDate ?? localTime(new Date(Date.now() + 86400000).toISOString(), zone).slice(0, 10),
  );
  const [kind, setKind] = useState<Draft['kind']>(loan ? 'transfer' : refund ? 'income' : 'expense');
  const [sourceId, setSource] = useState(refund?.accountId || initial || accounts[0]?.id);
  const [dest, setDest] = useState('');
  const [value, setValue] = useState(refund ? String(refund.amount) : '');
  const [payment, setPayment] = useState(loan ? 'bankTransfer' : 'qris');
  const [category, setCategory] = useState(refund?.categoryId || '');
  const [note, setNote] = useState(loan ? 'Bayar pokok ' + loan.name : refund ? 'Pengembalian dana' : '');
  const [review, setReview] = useState<Pending>();
  const [error, setError] = useState('');
  const source = accounts.find((a) => a.id === sourceId);
  const destination = loan ?? accounts.find((a) => a.id === dest);
  const isTransfer = kind === 'transfer';
  const options = Object.fromEntries(accounts.map((a) => [a.id, a.name]));
  const cats = Object.fromEntries(categories.filter((c) => !c.parentId).map((c) => [c.id, categoryName(c)]));
  const selected =
    category ||
    (kind === 'income'
      ? categories.find((c) => c.key === 'income')?.id
      : categories.find((c) => c.key === 'food')?.id) ||
    Object.keys(cats)[0] ||
    '';
  const submit = useMutation({ mutationFn: save, networkMode: 'always' });
  function check() {
    if (!source) return;
    try {
      const scheduled = new Date(date + 'T12:00:00+0' + zones[zone] + ':00');
      if (
        planning &&
        (!Number.isFinite(scheduled.getTime()) ||
          localTime(scheduled.toISOString(), zone).slice(0, 10) !== date ||
          scheduled.getTime() <= Date.now())
      )
        throw new Error('Pilih tanggal yang akan datang.');
      const posted = past ? new Date(past + 'T12:00:00+0' + zones[zone] + ':00') : new Date();
      if (
        !planning &&
        past &&
        (!Number.isFinite(posted.getTime()) ||
          posted.getTime() > Date.now() ||
          localTime(posted.toISOString(), zone).slice(0, 10) !== past)
      )
        throw new Error('Pilih hari ini atau tanggal sebelumnya.');
      setReview(
        command(
          {
            kind,
            value: amount(value),
            note,
            source,
            destination,
            categoryId: selected,
            payment,
            planned: planning,
            time: planning ? scheduled.toISOString() : posted.toISOString(),
            refund,
          },
          randomUUID(),
        ),
      );
      setError('');
    } catch (e) {
      setError((e as Error).message);
    }
  }
  const after = source ? source.currentBalance + (kind === 'income' ? 1 : -1) * Number(value) : 0;
  return (
    <Sheet
      concealed={hidden}
      title={
        loan
          ? 'Bayar pokok pinjaman'
          : planning
            ? 'Jadwalkan transaksi'
            : refund
              ? 'Pengembalian dana'
              : review
                ? 'Periksa transaksi'
                : 'Catat transaksi'
      }
      close={() => {
        if (!submit.isPending) close();
      }}
    >
      {projected && <T tone={colors.muted}>Saldo perkiraan sudah memperhitungkan antrean sebelumnya.</T>}
      {review ? (
        <>
          <Card>
            <T tone={colors.muted}>
              {loan ? 'Pembayaran pokok' : isTransfer ? 'Transfer' : kind === 'expense' ? 'Pengeluaran' : 'Pemasukan'}
            </T>
            <T face="balance" numberOfLines={1} adjustsFontSizeToFit>
              {money(Number(value))}
            </T>
            {!planning && !!past && (
              <T>
                {past} · 12.00 {zone}
              </T>
            )}
            <T>
              {source?.name}
              {isTransfer ? ' → ' + destination?.name : ' • ' + (cats[selected] ?? 'Pengembalian')}
            </T>
            <T tone={colors.muted}>
              {payments[payment as keyof typeof payments]}
              {note ? ' · ' + note : ''}
            </T>
            <View style={s.line} />
            <T>{planning ? 'Proyeksi pada ' + date : 'Saldo sesudahnya'}</T>
            {review.transfer && 'review' in review.body ? (
              <>
                <T>
                  {source?.name} · {money(review.body.review!.source - Number(value))}
                </T>
                <T>
                  {loan ? 'Sisa pokok' : destination?.name} ·{' '}
                  {money((loan ? -1 : 1) * (review.body.review!.destination + Number(value)))}
                </T>
              </>
            ) : (
              <T>{money(review.body.accounts![0].balance + (kind === 'expense' ? -1 : 1) * Number(value))}</T>
            )}
          </Card>
          <Notice message={submit.error?.message} />
          <Button
            title={submit.isPending ? 'Menyimpan…' : 'Simpan transaksi'}
            disabled={submit.isPending}
            onPress={() => submit.mutate(review)}
          />
          <Button title="Ubah isian" variant="link" disabled={submit.isPending} onPress={() => setReview(undefined)} />
        </>
      ) : (
        <>
          {!refund && !loan && (
            <Segment
              items={{ expense: 'Keluar', income: 'Masuk', ...(!planning ? { transfer: 'Transfer' } : {}) }}
              value={kind}
              select={(v) => {
                setKind(v as Draft['kind']);
                setCategory('');
                setDest('');
                setPayment(v === 'transfer' ? 'bankTransfer' : 'qris');
              }}
            />
          )}
          <RupiahInput value={value} change={(v) => setValue(digits(v))} />
          <DateControl
            zone={zone}
            value={planning ? date : past}
            change={planning ? setDate : setPast}
            planned={planning}
          />
          <View style={s.row}>
            <Pick
              title={isTransfer ? 'Dari' : 'Rekening'}
              icon={Wallet}
              items={refund ? { [refund.accountId]: options[refund.accountId] } : options}
              value={sourceId}
              select={(v) => {
                setSource(v);
                setDest('');
              }}
            />
            {!refund && !loan && <ChevronRight color={colors.muted} size={15} />}
            {!loan &&
              !refund &&
              (isTransfer ? (
                <Pick
                  title="Ke"
                  icon={Wallet}
                  items={Object.fromEntries(accounts.filter((a) => a.id !== sourceId).map((a) => [a.id, a.name]))}
                  value={dest}
                  select={setDest}
                />
              ) : (
                <Pick title="Kategori" icon={Tags} items={cats} value={selected} select={setCategory} />
              ))}
          </View>
          {source && (
            <View style={s.spread}>
              <T style={s.grow} face="caption" tone={colors.muted}>
                {planning ? 'Proyeksi setelah jadwal' : value ? 'Saldo setelah dicatat' : 'Saldo saat ini'}
              </T>
              <T face="button" tone={after < 0 ? colors.expense : colors.text}>
                {Number.isSafeInteger(after) ? money(after) : 'Di luar batas'}
              </T>
            </View>
          )}
          {loan ? (
            <Card>
              <T face="button">
                {loan.name} · {money(-loan.currentBalance)}
              </T>
              <T tone={colors.muted}>Catat bunga atau biaya sebagai pengeluaran terpisah.</T>
            </Card>
          ) : (
            isTransfer &&
            (accounts.length < 2 ? (
              <Notice message="Tambahkan rekening kedua untuk transfer." />
            ) : (
              <Button
                title="Tukar rekening"
                icon={ArrowLeftRight}
                variant="link"
                disabled={!destination}
                onPress={() => {
                  setSource(dest);
                  setDest(sourceId);
                }}
              />
            ))
          )}
          <Pick title="Pembayaran" icon={CreditCard} inline items={payments} value={payment} select={setPayment} />
          <Field title="Catatan" placeholder="Opsional" maxLength={160} value={note} onChangeText={setNote} />
          {!isTransfer && !refund && !fromPlan && (
            <Button
              title={planning ? 'Batalkan jadwal' : 'Jadwalkan untuk nanti'}
              variant="link"
              onPress={() => setPlanning(!planning)}
            />
          )}
          <Notice message={error} />
          <Button
            title="Periksa transaksi"
            disabled={!source || !Number(value) || (isTransfer && !destination)}
            onPress={check}
          />
        </>
      )}
    </Sheet>
  );
}

export function ChangeForm({
  hidden,
  entry,
  account,
  confirm,
  visibility,
  zone,
  save,
  close,
}: {
  hidden: boolean;
  entry: Entry;
  account: Account;
  confirm: boolean;
  visibility: boolean;
  zone: Zone;
  save: (p: Pending) => Promise<void>;
  close: () => void;
}) {
  // Keep the balance the user actually reviewed even if a background refetch completes.
  const [before] = useState(account);
  const [value, setValue] = useState(String(entry.amount));
  const [note, setNote] = useState(entry.note ?? '');
  const income = entry.transactionType === 'income';
  const action = entry.excludeFromStats ? 'Sertakan dalam statistik' : 'Keluarkan dari statistik';
  const balance = visibility
    ? before.currentBalance
    : before.currentBalance + (income ? 1 : -1) * (Number(value) - (confirm ? 0 : entry.amount));
  const submit = useMutation({
    mutationFn: async () =>
      save(
        revise(
          before,
          entry,
          randomUUID(),
          confirm || visibility ? undefined : { amount: amount(value), note },
          visibility ? !entry.excludeFromStats : undefined,
        ),
      ),
  });
  return (
    <Sheet
      concealed={hidden}
      title={visibility ? action : confirm ? 'Konfirmasi jadwal' : 'Ubah transaksi'}
      close={() => {
        if (!submit.isPending) close();
      }}
    >
      <T tone={colors.muted}>
        {before.name} · {localTime(entry.time, zone).slice(0, 10)} {zone}
      </T>
      {confirm || visibility ? (
        <>
          <T face="title">{money(entry.amount)}</T>
          <T>{entry.note || (income ? 'Pemasukan' : 'Pengeluaran')}</T>
          <T tone={colors.muted}>
            {visibility ? (
              'Saldo dan jurnal tetap sama. Pengaturan ini juga berlaku untuk pengembalian dana terkait.'
            ) : (
              <>
                {income ? 'Konfirmasi jika uang sudah diterima.' : 'Konfirmasi jika sudah dibayar.'} Jadwal mendatang
                akan dicatat hari ini.
              </>
            )}
          </T>
        </>
      ) : (
        <>
          <Field
            title="Nominal (Rp)"
            value={value}
            onChangeText={(v) => setValue(digits(v))}
            keyboardType="number-pad"
          />
          <Field
            title="Catatan"
            value={note}
            onChangeText={setNote}
            maxLength={Math.max(160, entry.note?.length ?? 0)}
          />
        </>
      )}
      <Card>
        <T face="caption" tone={colors.muted}>
          Saldo {before.name}
        </T>
        <T>
          {money(before.currentBalance)} → {money(balance)}
        </T>
      </Card>
      <Notice message={submit.error?.message} />
      <Button
        title={submit.isPending ? 'Menyimpan…' : visibility ? action : confirm ? 'Catat sekarang' : 'Simpan perubahan'}
        disabled={
          submit.isPending ||
          !Number(value) ||
          (!confirm && !visibility && Number(value) === entry.amount && note.trim() === (entry.note ?? ''))
        }
        onPress={() => submit.mutate()}
      />
    </Sheet>
  );
}
