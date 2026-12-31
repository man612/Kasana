import { useMutation } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { Wallet, ArrowLeftRight, Tags, CreditCard, CalendarClock, ArrowRight, NotebookPen } from 'lucide-react-native';
import { useContext, useRef, useState } from 'react';
import { Keyboard, Switch, TextInput, View, useWindowDimensions } from 'react-native';

import { api } from './api';
import { DateControl, Pick, RupiahInput, Segment } from './controls';
import { deviceBook } from './device-book';
import { EntryAction } from './entry-action';
import { Fold } from './fold';
import { LedgerInk } from './ink';
import {
  localTime,
  zones,
  type Zone,
  amount,
  suggestedPayment,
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
import { useFieldAttention } from './mascot';
import {
  Accent,
  accents,
  ink,
  radius,
  entrySurface,
  Tap,
  Amount,
  EntryHeading,
  Perforation,
  ReviewRow,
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
function NoteRow({ note, setNote }: { note: string; setNote: (v: string) => void }) {
  const attention = useFieldAttention();
  const { fontScale } = useWindowDimensions();
  return (
    <View
      style={[
        s.row,
        { paddingHorizontal: space.sm, minHeight: 52, flexWrap: fontScale > 1.25 ? 'wrap' : 'nowrap', gap: space.sm },
      ]}
    >
      <NotebookPen size={17} color={entrySurface.subtle} />
      <T>Catatan</T>
      <TextInput
        {...attention}
        accessibilityLabel="Catatan"
        placeholder="Opsional"
        placeholderTextColor={colors.muted}
        maxLength={160}
        value={note}
        onChangeText={setNote}
        keyboardAppearance="dark"
        selectionColor={colors.text}
        style={{
          fontFamily: 'Jakarta',
          color: colors.text,
          minHeight: 48,
          fontSize: 15,
          flexGrow: 1,
          minWidth: 0,
          flexShrink: 1,
          flexBasis: fontScale > 1.25 ? '100%' : 90,
          textAlign: fontScale > 1.25 ? 'left' : 'right',
        }}
      />
    </View>
  );
}
export function TransactionForm({
  lights,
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
  lights: boolean;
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
  const { fontScale, width } = useWindowDimensions();
  const [planning, setPlanning] = useState(fromPlan);
  const [past, setPast] = useState('');
  const [date, setDate] = useState(
    planDate ?? localTime(new Date(Date.now() + 86400000).toISOString(), zone).slice(0, 10),
  );
  const [kind, setKind] = useState<Draft['kind']>(loan ? 'transfer' : refund ? 'income' : 'expense');
  const [sourceId, setSource] = useState(refund?.accountId || initial || accounts[0]?.id);
  const [dest, setDest] = useState('');
  const [editBeat, beat] = useState(0);
  const [value, setValue] = useState(refund ? String(refund.amount) : '');
  const [chosenPayment, setPayment] = useState<string>();
  const [category, setCategory] = useState(refund?.categoryId || '');
  const [note, setNote] = useState(loan ? 'Bayar pokok ' + loan.name : refund ? 'Pengembalian dana' : '');
  const [review, setReview] = useState<ReturnType<typeof command>>();
  const [error, setError] = useState('');
  const source = accounts.find((a) => a.id === sourceId);
  const destination = loan ?? accounts.find((a) => a.id === dest);
  const payment = chosenPayment ?? suggestedPayment(kind, source?.accountCategory);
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
  const sending = useRef(false);
  function confirm() {
    if (!review) {
      check();
      return;
    }
    // A second tap can arrive before the pending state reaches the button.
    if (sending.current || submit.isPending) return;
    sending.current = true;
    submit.mutate(review, {
      onSettled: () => {
        sending.current = false;
      },
    });
  }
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
  const accent = useContext(Accent);
  const edit = () => {
    if (!submit.isPending) setReview(undefined);
  };
  const disabled = review ? submit.isPending : !preview?.valid || !Number(value) || (isTransfer && !destination);
  const action = review ? (submit.isPending ? 'Menyimpan…' : 'Simpan transaksi') : 'Periksa transaksi';

  const reviewedBalance =
    review && !review.transfer ? review.body.accounts![0].balance + (kind === 'expense' ? -1 : 1) * Number(value) : 0;
  const actions = (
    <View style={{ flexDirection: fontScale > 1.18 ? 'column' : 'row', gap: space.sm, alignItems: 'stretch' }}>
      {review && (
        <Tap
          feedback
          accessibilityRole="button"
          accessibilityLabel="Ubah isian"
          onPress={edit}
          disabled={submit.isPending}
          style={[
            s.touch,
            { minHeight: 56, paddingHorizontal: space.md, borderRadius: radius.round, backgroundColor: colors.raised },
          ]}
        >
          <T face="button">Ubah isian</T>
        </Tap>
      )}
      <EntryAction
        review={!!review}
        busy={submit.isPending}
        disabled={disabled}
        action={action}
        failed={!!submit.error && !!review}
        onPress={confirm}
      />
    </View>
  );
  return (
    <Sheet
      entry={{ kind, lights, actions, onBack: review ? edit : undefined }}
      concealed={hidden}
      pending={projected || submit.isPending}
      step={review ? 'review' : 'input'}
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
          <View style={{ backgroundColor: entrySurface.group, borderRadius: 26, overflow: 'hidden' }}>
            <Fold
              panel
              review
              kind={kind}
              failed={!!submit.error}
              pending={projected || submit.isPending}
              wideValue={money(Number(value)).length > 10 || (loan && width < 355)}
            >
              <EntryHeading
                kind={kind}
                label={
                  loan ? 'Pembayaran pokok' : isTransfer ? 'Transfer' : kind === 'expense' ? 'Pengeluaran' : 'Pemasukan'
                }
              />
              <View style={{ marginTop: space.xs }}>
                <Amount large display tone={colors.ink} value={money(review.body.payload.amount)} />
              </View>
            </Fold>
            <View
              style={[
                s.row,
                { justifyContent: 'center', flexWrap: 'wrap', gap: 8, paddingHorizontal: 8, paddingVertical: 10 },
              ]}
            >
              <View
                style={[
                  s.row,
                  { backgroundColor: colors.panel, borderRadius: 10, gap: 4, paddingVertical: 4, paddingHorizontal: 8 },
                ]}
              >
                {!hidden && accent === accents.vivid && <LedgerInk category="financial-expenses" size={22} />}
                <T face="label" tone={colors.text}>
                  DRAF
                </T>
              </View>
              <T face="caption" style={{ textAlign: 'center', fontSize: 14 }} tone={colors.text}>
                {new Date(localTime(review.body.payload.time, zone)).toLocaleDateString('id-ID', {
                  day: 'numeric',
                  month: 'short',
                  year: 'numeric',
                  timeZone: 'UTC',
                })}{' '}
                · {localTime(review.body.payload.time, zone).slice(11, 16).replace(':', '.')} {zone}
              </T>
            </View>
            <View style={{ gap: space.md, paddingHorizontal: space.lg, paddingBottom: space.lg }}>
              <View style={s.line} />
              <ReviewRow icon={Wallet} label={isTransfer ? 'Dari' : 'Rekening'} value={source?.name} />
              <ReviewRow
                icon={isTransfer ? Wallet : Tags}
                label={isTransfer ? 'Ke' : 'Kategori'}
                value={isTransfer ? destination?.name : (cats[selected] ?? 'Pengembalian')}
              />
              <ReviewRow icon={CreditCard} label="Pembayaran" value={payments[payment as keyof typeof payments]} />
              {!!note && <T tone={entrySurface.subtle}>{note}</T>}
              <Perforation background={entrySurface.base} />
              {review.transfer && (
                <T tone={entrySurface.subtle} face="caption">
                  Saldo sesudahnya
                </T>
              )}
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
                <View style={[s.spread, { flexWrap: 'wrap', gap: space.md }]}>
                  <View style={{ gap: space.xs, maxWidth: '100%' }}>
                    <T face="caption" style={{ fontSize: 14 }} tone={colors.muted}>
                      Saldo awal
                    </T>
                    <T face="section">{money(review.body.accounts![0].balance)}</T>
                  </View>
                  {width / fontScale >= 375 && money(review.body.accounts![0].balance).length < 12 && (
                    <ArrowRight color={colors.muted} size={17} />
                  )}
                  <View style={{ gap: space.xs, maxWidth: '100%' }}>
                    <T face="caption" style={{ fontSize: 14 }} tone={colors.muted}>
                      {planning ? 'Proyeksi saldo' : 'Saldo sesudahnya'}
                    </T>
                    <T face="section" tone={reviewedBalance < 0 ? ink.expense : accent.signal}>
                      {money(reviewedBalance)}
                    </T>
                  </View>
                </View>
              )}
            </View>
          </View>
          <Notice message={submit.error?.message} />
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
                setPayment(undefined);
              }}
            />
          )}
          <View style={{ backgroundColor: entrySurface.group, borderRadius: 24, overflow: 'hidden' }}>
            <Fold panel kind={kind} beat={editBeat} pending={projected} wideValue={money(Number(value)).length > 10}>
              <RupiahInput
                value={value}
                change={(v) => {
                  setValue(digits(v));
                  beat((n) => n + 1);
                }}
              />
            </Fold>
            <DateControl
              zone={zone}
              value={planning ? date : past}
              change={planning ? setDate : setPast}
              planned={planning}
            />
          </View>
          <View
            style={{
              flexDirection: stacked ? 'column' : 'row',
              flexWrap: 'wrap',
              borderRadius: 20,
              overflow: 'hidden',
              backgroundColor: entrySurface.choice,
            }}
          >
            <Pick
              entry
              fullWidth={stacked}
              title={isTransfer ? 'Dari' : 'Rekening'}
              icon={Wallet}
              items={refund ? { [refund.accountId]: options[refund.accountId] } : options}
              value={sourceId}
              select={(v) => {
                setSource(v);
                setPayment(undefined);
                setDest('');
              }}
            />
            {!stacked && <View style={{ width: 1, marginVertical: 14, backgroundColor: '#FFFFFF19' }} />}
            {!loan &&
              !refund &&
              (isTransfer ? (
                <Pick
                  entry
                  fullWidth={stacked}
                  title="Ke"
                  icon={Wallet}
                  items={Object.fromEntries(accounts.filter((a) => a.id !== sourceId).map((a) => [a.id, a.name]))}
                  value={dest}
                  select={setDest}
                />
              ) : (
                <Pick
                  entry
                  fullWidth={stacked}
                  title="Kategori"
                  icon={Tags}
                  items={cats}
                  categoryKeys={hidden ? undefined : Object.fromEntries(categories.map((c) => [c.id, c.key]))}
                  value={selected}
                  select={setCategory}
                />
              ))}
          </View>
          {preview && (
            <View style={{ gap: space.sm, paddingHorizontal: space.sm }}>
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
          <View style={{ backgroundColor: colors.panel, borderRadius: 22, paddingHorizontal: space.sm }}>
            <Pick
              entry
              title="Pembayaran"
              icon={CreditCard}
              inline
              items={payments}
              value={payment}
              select={setPayment}
            />
            <View style={[s.line, { marginLeft: 41, marginRight: space.lg }]} />
            <NoteRow note={note} setNote={setNote} />
            {!isTransfer && !refund && !fromPlan && (
              <>
                <View style={[s.line, { marginLeft: 41, marginRight: space.lg }]} />
                <Tap
                  feedback
                  accessibilityRole="switch"
                  aria-checked={planning}
                  accessibilityLabel="Jadwalkan untuk nanti"
                  onPress={() => {
                    Keyboard.dismiss();
                    setPlanning(!planning);
                  }}
                  style={[s.row, { paddingHorizontal: space.sm, minHeight: 52, gap: space.sm }]}
                >
                  <CalendarClock size={17} color={entrySurface.subtle} />
                  <T style={s.grow}>Jadwalkan untuk nanti</T>
                  <View pointerEvents="none" aria-hidden importantForAccessibility="no-hide-descendants">
                    <Switch
                      value={planning}
                      thumbColor={planning ? accent.glyph : colors.paper}
                      trackColor={{ false: colors.border, true: accent.action }}
                    />
                  </View>
                </Tap>
              </>
            )}
          </View>
          <Notice message={preview?.error || error} />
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
