import { useMutation } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { Wallet, ArrowLeftRight, Tags, CreditCard } from 'lucide-react-native';
import { useState } from 'react';
import { Keyboard, View, useWindowDimensions } from 'react-native';

import { api } from './api';
import { DateControl, Pick, RupiahInput, Segment } from './controls';
import { deviceBook } from './device-book';
import {
  localTime,
  zones,
  type Zone,
  amount,
  entryBalances,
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
import {
  Amount,
  EntryHeading,
  Perforation,
  Button,
  Card,
  Choices,
  Field,
  Notice,
  Sheet,
  T,
  colors,
  s,
  space,
} from './ui';

const digits = (v: string) => v.replace(/\D/g, '').slice(0, 12);
export function AccountForm({ hidden, done, close }: { hidden: boolean; done: () => void; close: () => void }) {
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
      concealed={hidden}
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
function BalanceRow({ label, value }: { label: string; value: number }) {
  return (
    <View style={[s.spread, { flexWrap: 'wrap' }]}>
      <T face="caption" tone={colors.muted}>
        {label}
      </T>
      <T face="button" tone={value < 0 ? colors.expense : colors.text}>
        {Number.isSafeInteger(value) ? money(value) : 'Di luar batas'}
      </T>
    </View>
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
  const { fontScale } = useWindowDimensions();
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
  const [review, setReview] = useState<ReturnType<typeof command>>();
  const [error, setError] = useState('');
  const source = accounts.find((a) => a.id === sourceId);
  const destination = loan ?? accounts.find((a) => a.id === dest);
  const isTransfer = kind === 'transfer';
  const stacked = fontScale > 1.25 || !!refund || !!loan;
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
      Keyboard.dismiss();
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
  const preview = source && entryBalances({ kind, value: Number(value), source, destination });
  return (
    <Sheet
      concealed={hidden}
      pending={projected || submit.isPending}
      step={review ? 'review' : 'input'}
      print={{
        word: review ? 'TINJAU' : isTransfer ? 'TRANSFER' : kind === 'expense' ? 'KELUAR' : 'MASUK',
        tone: review ? colors.paper : colors.accent,
      }}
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
      {planning && <T tone={colors.muted}>Rencana belum mengubah saldo.</T>}
      {projected && <T tone={colors.muted}>Saldo perkiraan sudah memperhitungkan antrean sebelumnya.</T>}
      {review ? (
        <>
          <Card style={{ overflow: 'hidden', gap: space.md }}>
            <EntryHeading
              kind={kind}
              label={
                loan ? 'Pembayaran pokok' : isTransfer ? 'Transfer' : kind === 'expense' ? 'Pengeluaran' : 'Pemasukan'
              }
            />
            <Amount large value={money(review.body.payload.amount)} />
            <T face="caption" tone={colors.muted}>
              {localTime(review.body.payload.time, zone).slice(0, 16).replace('T', ' · ').replace(':', '.')} {zone}
            </T>
            <T>
              {source?.name}
              {isTransfer ? ' → ' + destination?.name : ' • ' + (cats[selected] ?? 'Pengembalian')}
            </T>
            <T tone={colors.muted}>
              {payments[payment as keyof typeof payments]}
              {note ? ' · ' + note : ''}
            </T>
            <Perforation />
            <T tone={colors.muted} face="caption">
              {planning ? 'Proyeksi pada ' + date : 'Saldo sesudahnya'}
            </T>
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
              <T face="section">
                {money(review.body.accounts![0].balance + (kind === 'expense' ? -1 : 1) * Number(value))}
              </T>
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
          <View style={{ flexDirection: stacked ? 'column' : 'row', flexWrap: 'wrap', gap: space.sm }}>
            <Pick
              fullWidth={stacked}
              title={isTransfer ? 'Dari' : 'Rekening'}
              icon={Wallet}
              items={refund ? { [refund.accountId]: options[refund.accountId] } : options}
              value={sourceId}
              select={(v) => {
                setSource(v);
                setDest('');
              }}
            />
            {!loan &&
              !refund &&
              (isTransfer ? (
                <Pick
                  fullWidth={stacked}
                  title="Ke"
                  icon={Wallet}
                  items={Object.fromEntries(accounts.filter((a) => a.id !== sourceId).map((a) => [a.id, a.name]))}
                  value={dest}
                  select={setDest}
                />
              ) : (
                <Pick
                  fullWidth={stacked}
                  title="Kategori"
                  icon={Tags}
                  items={cats}
                  value={selected}
                  select={setCategory}
                />
              ))}
          </View>
          {preview && (
            <Card style={{ gap: space.sm, padding: space.md }}>
              <BalanceRow
                label={
                  planning
                    ? 'Proyeksi setelah jadwal'
                    : !value
                      ? 'Saldo saat ini'
                      : isTransfer
                        ? 'Sisa di rekening asal'
                        : 'Saldo setelah dicatat'
                }
                value={preview.source}
              />
              {preview.destination !== undefined && !!value && (
                <BalanceRow
                  label={loan ? 'Sisa pokok' : 'Saldo tujuan setelah transfer'}
                  value={loan ? -preview.destination : preview.destination}
                />
              )}
            </Card>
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
          <Notice message={preview?.error || error} />
          <Button
            title="Periksa transaksi"
            disabled={!preview || !preview.valid || !Number(value) || (isTransfer && !destination)}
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
