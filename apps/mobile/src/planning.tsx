import { useInfiniteQuery, useMutation, useQuery } from '@tanstack/react-query';
import {
  CalendarPlus,
  Plus,
  CarFront,
  ChartNoAxesCombined,
  Landmark,
  PieChart,
  ReceiptText,
} from 'lucide-react-native';
import { useState } from 'react';
import { View } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  useReducedMotion,
  withSequence,
  withSpring,
  withTiming,
} from 'react-native-reanimated';

import { api } from './api';
import { BillReview, frequencies, type Bill } from './bills';
import { BudgetSheet } from './budget';
import { Calendar } from './calendar';
import { deviceBook } from './device-book';
import { forecast, manualBill, upcomingBills, type Projection } from './forecast';
import { amount, localTime, money, type Category, type Zone, type Account, type Entry } from './ledger';
import { motion } from './motion';
import { Positions } from './positions';
import {
  Tap,
  Loading,
  Empty,
  Amount,
  radius,
  space,
  Button,
  Card,
  Choices,
  Enter,
  Field,
  Notice,
  Sheet,
  T,
  s,
  colors,
} from './ui';

const symbols = {
  vehicles: CarFront,
  loans: Landmark,
  portfolios: ChartNoAxesCombined,
  budgets: PieChart,
  subscriptions: ReceiptText,
};
const names = {
  vehicles: 'Garasi',
  loans: 'Pinjaman',
  portfolios: 'Investasi',
  budgets: 'Anggaran',
  subscriptions: 'Tagihan',
};
type Family = keyof typeof names;
type Vehicle = {
  id: string;
  vehicleClass?: string;
  make: string;
  model: string;
  year: number;
  account: Account | null;
  userId: number;
  purchasePrice: number;
  purchaseDate: string;
  currentMileage: number | null;
};
type Loan = Account & { paymentsCount: number; loanDetails: { interestRate: number; termMonths: number | null } };
type Named = { name: string; id: string };
type ResourceRow = Named & { info: string; bill?: Bill; loan?: Loan; vehicle?: Vehicle };
const paths = {
  subscriptions: '/subscriptions',
  vehicles: '/vehicles',
  loans: '/loans',
  portfolios: '/investments/portfolios',
  budgets: '/budget-plans',
};
const currentDay = (zone: Zone) => localTime(new Date().toISOString(), zone).slice(0, 10);
export function Planning({
  initialKind,
  categories,
  owner,
  balancesReady,
  accounts,
  zone,
  hidden,
  plan,
  confirm,
  repay,
  refresh,
}: {
  initialKind: Family;
  categories: Category[];
  owner: number;
  balancesReady: boolean;
  accounts: Account[];
  zone: Zone;
  hidden: boolean;
  plan?: (day?: string) => void;
  repay?: (loan: Account) => void;
  confirm?: (row: Entry) => void;
  refresh: () => Promise<void>;
}) {
  const [kind, select] = useState<Family>(initialKind);
  const [portfolio, openPortfolio] = useState<Named>();
  const [payment, reviewBill] = useState<{ bill: Bill; source: Account }>();
  const [budget, openBudget] = useState('');
  const [vehicle, editVehicle] = useState<Vehicle>();
  const [adding, add] = useState(false);
  const [day, choose] = useState('');
  const schedule = useInfiniteQuery({
    queryKey: ['book', 'planned'],
    initialPageParam: 0,
    queryFn: async ({ pageParam }) =>
      deviceBook
        ? deviceBook.entries('isPlanned=true', 100, pageParam)
        : api<Entry[]>('/transactions?isPlanned=true&order=ASC&limit=100&offset=' + pageParam, undefined, {
            'X-Lajur-Review': '1',
          }),
    getNextPageParam: (last, pages) => (last.length === 100 ? pages.length * 100 : undefined),
  });
  const projections = useQuery({
    queryKey: ['book', 'projection'],
    queryFn: async () => (deviceBook ? deviceBook.projections() : api<Projection[]>('/transactions/planned-summary')),
  });
  const rows = schedule.data?.pages.flat() ?? [];
  const visible = day ? rows.filter((r) => localTime(r.time, zone).slice(0, 10) === day) : rows;
  const show = (n: number) => (hidden ? '••••••' : money(n));
  const subscriptions = useQuery({
    enabled: !deviceBook,
    queryKey: ['book', 'subscriptions', 'active'],
    queryFn: () => api<Bill[]>(paths.subscriptions + '?isActive=true&sortBy=dueDate'),
  });
  const due = upcomingBills(accounts, subscriptions.data ?? []);
  const visibleBills = day ? due.filter((row) => row.day === day) : due;
  // Refetches after a payment settle independently. Do not subtract an old bill
  // from a newly posted balance or publish a forecast missing an open charge.
  const ready =
    balancesReady &&
    projections.isSuccess &&
    !projections.isFetching &&
    (!!deviceBook || (subscriptions.isSuccess && !subscriptions.isFetching));
  const balances = ready ? forecast(accounts, projections.data ?? [], due) : [];
  const data = useQuery<ResourceRow[]>({
    enabled: !deviceBook && kind !== 'subscriptions',
    queryKey: ['book', 'family', kind, hidden],
    queryFn: async () => {
      const path = paths[kind];
      if (kind === 'vehicles')
        return (await api<Vehicle[]>(path)).map((v) => ({
          id: v.id,
          vehicle: v,
          name: v.make + ' ' + v.model + ' · ' + v.year,
          info: v.account ? show(v.account.currentBalance) : 'Belum dinilai',
        }));
      if (kind === 'loans')
        return (await api<Loan[]>(path)).map((l) => ({
          id: l.id,
          name: l.name,
          loan: l,
          info:
            (l.currentBalance === 0 ? 'Lunas' : show(Math.abs(l.currentBalance))) +
            ' · ' +
            l.loanDetails.interestRate +
            '% per tahun · ' +
            l.paymentsCount +
            ' pembayaran',
        }));
      if (kind === 'portfolios')
        return (await api<{ data: Named[] }>(path)).data.map((p) => ({ ...p, info: 'Portofolio · IDR' }));
      return (await api<(Named & { anchorDate: string; zone: Zone })[]>(path)).map((p) => ({
        ...p,
        info: 'Bulanan · mulai ' + p.anchorDate + ' · ' + (p.zone ?? 'WIB'),
      }));
    },
  });
  const resources: ResourceRow[] | undefined =
    kind === 'subscriptions'
      ? subscriptions.data?.map((bill) => ({
          id: bill.id,
          name: bill.name,
          bill,
          info: [
            frequencies[bill.frequency],
            bill.expectedAmount !== null && bill.expectedCurrencyCode === 'IDR'
              ? show(bill.expectedAmount)
              : 'Nominal belum diatur',
            bill.paidPeriodsCount + ' kali dibayar',
          ].join(' · '),
        }))
      : data.data;
  const [focus, focusFamily] = useState(false);
  const Symbol = symbols[kind];
  const directory = !deviceBook && (
    <View style={[s.row, { gap: space.xs }]}>
      {(Object.keys(names) as Family[]).map((key) => {
        const Icon = symbols[key],
          selected = focus && kind === key;
        return (
          <Tap
            feedback
            key={key}
            accessibilityRole="button"
            accessibilityLabel={names[key]}
            accessibilityState={{ selected }}
            onPress={() => {
              select(key);
              focusFamily(!selected);
            }}
            style={[s.grow, { alignItems: 'center', gap: space.sm }]}
          >
            <View
              style={[s.icon, { borderRadius: radius.round, backgroundColor: selected ? colors.accent : colors.panel }]}
            >
              <Icon color={selected ? colors.ink : colors.accent} size={21} />
            </View>
            <T
              face="caption"
              numberOfLines={1}
              adjustsFontSizeToFit
              style={{ fontSize: 12 }}
              tone={selected ? colors.accent : colors.text}
            >
              {names[key]}
            </T>
          </Tap>
        );
      })}
    </View>
  );
  const calendar = (
    <>
      <View style={s.spread}>
        <T face="section">Kalender</T>
        <Button
          title="Jadwalkan"
          variant="link"
          icon={CalendarPlus}
          disabled={!accounts.length || !plan || (!!day && day <= currentDay(zone))}
          onPress={() => {
            plan?.(day || undefined);
            choose('');
          }}
        />
      </View>
      <Calendar zone={zone} rows={rows} dueDates={due.map((item) => item.day)} day={day} choose={choose} />
      <Notice message={schedule.error?.message ?? projections.error?.message ?? subscriptions.error?.message} />
      {(subscriptions.isFetching || projections.isFetching) && (
        <T face="caption" tone={colors.muted}>
          Memperbarui proyeksi…
        </T>
      )}
      {balances.map(({ account, plans, bills, balance }) => (
        <Card key={account.id}>
          <T face="caption" tone={colors.muted}>
            Proyeksi · {account.name} · {plans} rencana{bills > 0 ? ' · ' + bills + ' tagihan' : ''}
          </T>
          {balance === null ? (
            <Notice message="Saldo proyeksi di luar batas." />
          ) : (
            <Amount tone={!hidden && balance < 0 ? colors.expense : colors.text} value={show(balance)} />
          )}
        </Card>
      ))}
      {ready && due.length > 0 && (
        <T face="caption" tone={colors.muted}>
          Proyeksi menghitung semua rencana dan jatuh tempo terdekat tiap tagihan manual. Pilihan tanggal hanya
          menyaring daftar.
        </T>
      )}
      {visibleBills.map(({ day: dueDate, source, bill }) => (
        <Tap
          feedback
          key={bill.id}
          accessibilityRole="button"
          accessibilityLabel={'Tinjau tagihan ' + bill.name}
          disabled={!repay}
          onPress={() => reviewBill({ bill, source })}
          style={s.spread}
        >
          <View style={s.grow}>
            <T>{bill.name}</T>
            <T tone={colors.muted} face="caption">
              {dueDate} · {source.name} · {dueDate < currentDay(zone) ? 'Terlambat' : 'Tagihan'}
            </T>
          </View>
          <T>{show(-bill.expectedAmount)}</T>
          <T tone={colors.accent}>›</T>
        </Tap>
      ))}
      {ready && schedule.data && !visibleBills.length && visible.length === 0 && !schedule.hasNextPage && (
        <T tone={colors.muted}>
          {day ? 'Tidak ada jadwal pada tanggal ini.' : 'Belum ada rencana. Saldo baru berubah saat transaksi dicatat.'}
        </T>
      )}
      {visible.map((r) => (
        <Tap
          feedback
          key={r.id}
          accessibilityRole="button"
          accessibilityLabel={'Periksa jadwal ' + (r.note || 'transaksi')}
          disabled={
            !confirm ||
            !r.reviewVersion ||
            r.transferNature !== 'not_transfer' ||
            !accounts.some((a) => a.id === r.accountId)
          }
          onPress={() => confirm?.(r)}
          style={s.spread}
        >
          <View style={s.grow}>
            <T>{r.note || accounts.find((a) => a.id === r.accountId)?.name || 'Rencana'}</T>
            <T tone={colors.muted} face="caption">
              {localTime(r.time, zone).slice(0, 10)} · {zone}
            </T>
          </View>
          <T>{show((r.transactionType === 'income' ? 1 : -1) * r.amount)}</T>
          <T tone={colors.accent}>›</T>
        </Tap>
      ))}
      {schedule.hasNextPage && (
        <Button
          title="Muat jadwal berikutnya"
          variant="soft"
          disabled={schedule.isFetchingNextPage}
          onPress={() => void schedule.fetchNextPage()}
        />
      )}
    </>
  );
  return (
    <Enter>
      {directory}
      {!focus && calendar}
      {!deviceBook && (
        <>
          <View style={s.line} />
          <View style={s.spread}>
            <T face="section">{names[kind]}</T>
            {focus && <Button title="Ke kalender" variant="link" onPress={() => focusFamily(false)} />}
          </View>

          {!resources && data.isFetching && <Loading />}
          {resources?.length === 0 && (
            <Empty
              icon={Symbol}
              title={
                {
                  budgets: 'Belum ada anggaran.',
                  vehicles: 'Belum ada kendaraan.',
                  subscriptions: 'Belum ada tagihan.',
                  loans: 'Belum ada pinjaman.',
                  portfolios: 'Belum ada portofolio.',
                }[kind]
              }
            />
          )}
          <Notice message={data.error?.message} />
          {resources?.map((d) => (
            <Card key={d.id}>
              {d.vehicle && <GarageLane vehicle={d.vehicle} />}
              <View style={s.row}>
                <Symbol color={colors.accent} size={21} />
                <T style={s.grow} face="section">
                  {d.name}
                </T>
              </View>
              <T tone={colors.muted}>{d.info}</T>
              {kind === 'portfolios' && <Button title="Lihat aset" variant="soft" onPress={() => openPortfolio(d)} />}
              {kind === 'budgets' && <Button variant="soft" title="Kelola anggaran" onPress={() => openBudget(d.id)} />}
              {d.vehicle && (
                <>
                  <Button title="Detail kendaraan" variant="soft" onPress={() => editVehicle(d.vehicle)} />
                </>
              )}
              {d.bill && (
                <>
                  <T>{d.bill.currentPeriod ? 'Jatuh tempo ' + d.bill.currentPeriod.dueDate : 'Tanpa jadwal aktif'}</T>
                  {d.bill.autoRecord ? (
                    <T>Pencatatan otomatis</T>
                  ) : (
                    manualBill(d.bill) && (
                      <Button
                        title="Tinjau tagihan"
                        variant="soft"
                        disabled={!repay || !accounts.some((a) => a.id === d.bill?.accountId)}
                        onPress={() => {
                          const source = accounts.find((a) => a.id === d.bill?.accountId);
                          if (source && d.bill) reviewBill({ bill: d.bill, source });
                        }}
                      />
                    )
                  )}
                </>
              )}
              {d.loan && d.loan.currentBalance < 0 && (
                <Button
                  variant="soft"
                  title="Bayar pokok"
                  disabled={!repay || !accounts.length}
                  onPress={() => d.loan && repay?.(d.loan)}
                />
              )}
            </Card>
          ))}
          {payment && (
            <BillReview
              {...payment}
              hidden={hidden}
              refresh={refresh}
              enabled={!!repay}
              close={() => reviewBill(undefined)}
            />
          )}
          {portfolio && (
            <Positions portfolio={portfolio} hidden={hidden} zone={zone} close={() => openPortfolio(undefined)} />
          )}
          {!!budget && <BudgetSheet id={budget} categories={categories} hidden={hidden} close={() => openBudget('')} />}
          {kind === 'budgets' && data.data?.length ? null : (kind === 'subscriptions' || kind === 'budgets') &&
            !accounts.length ? (
            <T>Tambahkan rekening terlebih dahulu.</T>
          ) : (
            <Button
              title={
                'Tambah ' +
                (kind === 'vehicles' ? 'kendaraan' : kind === 'portfolios' ? 'portofolio' : names[kind].toLowerCase())
              }
              icon={Plus}
              onPress={() => add(true)}
            />
          )}
          {vehicle && (
            <VehicleSheet
              vehicle={vehicle}
              hidden={hidden}
              editable={owner === vehicle.userId}
              close={() => editVehicle(undefined)}
              refresh={refresh}
            />
          )}
          {adding && (
            <ResourceForm
              hidden={hidden}
              kind={kind}
              zone={zone}
              accounts={accounts}
              close={() => add(false)}
              done={() => {
                add(false);
                void refresh();
              }}
            />
          )}
        </>
      )}
      {focus && calendar}
    </Enter>
  );
}
function ResourceForm({
  hidden,
  kind,
  zone,
  accounts,
  done,
  close,
}: {
  hidden: boolean;
  kind: Family;
  zone: Zone;
  accounts: Account[];
  done: () => void;
  close: () => void;
}) {
  const [name, setName] = useState('');
  const [accountId, setAccount] = useState(accounts[0]?.id ?? '');
  const [price, setPrice] = useState('');
  const [make, setMake] = useState('');
  const [model, setModel] = useState('');
  const [year, setYear] = useState(String(new Date().getFullYear()));
  const [vehicleClass, setClass] = useState('motorcycle');
  const [date, setDate] = useState(currentDay(zone));
  const [frequency, setFrequency] = useState('monthly');
  const [months, setMonths] = useState('12');
  const [interest, setInterest] = useState('0');
  const save = useMutation({
    mutationFn: async () => {
      const common = { name: name.trim(), currencyCode: 'IDR' };
      if (kind === 'portfolios') return api(paths[kind], { name: common.name, displayCurrencyCode: 'IDR' });
      if (kind === 'budgets')
        return api(paths[kind], {
          name: common.name,
          accountIds: [accountId],
          anchorDate: currentDay(zone).slice(0, 8) + '01',
          type: 'category_caps',
          zone,
          cadence: 'months',
          intervalN: 1,
        });
      const value = amount(price);
      if (
        !value ||
        !/^\d{4}-\d{2}-\d{2}$/.test(date) ||
        !Number.isFinite(Date.parse(date)) ||
        new Date(date).toISOString().slice(0, 10) !== date ||
        (kind !== 'subscriptions' && date > currentDay(zone))
      )
        throw new Error('Periksa tanggal dan nominal.');
      if (kind === 'subscriptions')
        return api(paths[kind], {
          name: common.name,
          expectedAmount: value,
          expectedCurrencyCode: 'IDR',
          frequency,
          accountId,
          startDate: date,
          dueDate: date,
          autoRecord: false,
          notifyEmail: false,
        });
      if (kind === 'vehicles')
        return api(paths[kind], {
          ...common,
          make,
          model,
          year: amount(year),
          vehicleClass,
          purchaseDate: date,
          purchasePrice: value,
        });
      if (!/^\d{1,2}([.,]\d{1,4})?$/.test(interest)) throw new Error('Masukkan suku bunga tahunan.');
      return api(paths[kind], {
        ...common,
        loanType: 'personal',
        originalPrincipal: value,
        initialBalance: value,
        interestRate: Number(interest.replace(',', '.')),
        startDate: date,
        termMonths: amount(months),
      });
    },
    onSuccess: done,
  });
  return (
    <Sheet
      concealed={hidden && (kind === 'loans' || kind === 'subscriptions' || kind === 'vehicles')}
      title={names[kind]}
      close={() => {
        if (!save.isPending) close();
      }}
    >
      <Field title="Nama" onChangeText={setName} value={name} maxLength={60} />
      {kind === 'subscriptions' && (
        <>
          <Choices title="Frekuensi" items={frequencies} value={frequency} select={setFrequency} />
          <Field title="Nominal tagihan (Rp)" keyboardType="number-pad" value={price} onChangeText={setPrice} />
          <Field title="Jatuh tempo pertama (YYYY-MM-DD)" value={date} onChangeText={setDate} />
          <T tone={colors.muted}>Saldo berubah saat kamu mencatat pembayaran.</T>
        </>
      )}
      {(kind === 'subscriptions' || kind === 'budgets') && (
        <Choices
          title={kind === 'subscriptions' ? 'Bayar dari' : 'Rekening anggaran bulanan'}
          items={Object.fromEntries(accounts.map((a) => [a.id, a.name]))}
          value={accountId}
          select={setAccount}
        />
      )}
      {kind === 'vehicles' && (
        <>
          <Choices
            title="Jenis"
            items={{ motorcycle: 'Motor', sedan: 'Sedan', suv: 'SUV', ev: 'Listrik', other: 'Lainnya' }}
            value={vehicleClass}
            select={setClass}
          />
          <Field title="Merek" value={make} onChangeText={setMake} />
          <Field title="Model" value={model} onChangeText={setModel} />
          <Field title="Tahun" value={year} onChangeText={setYear} keyboardType="number-pad" maxLength={4} />
        </>
      )}
      {(kind === 'vehicles' || kind === 'loans') && (
        <>
          <Field
            title={kind === 'vehicles' ? 'Harga beli (Rp)' : 'Pokok pinjaman baru (Rp)'}
            value={price}
            onChangeText={setPrice}
            keyboardType="number-pad"
          />
          <Field
            title={(kind === 'vehicles' ? 'Tanggal beli' : 'Tanggal mulai') + ' (YYYY-MM-DD)'}
            value={date}
            onChangeText={setDate}
          />
        </>
      )}
      {kind === 'loans' && (
        <>
          <Field title="Bunga per tahun (%)" keyboardType="decimal-pad" value={interest} onChangeText={setInterest} />
          <Field title="Jangka waktu (bulan)" keyboardType="number-pad" value={months} onChangeText={setMonths} />
        </>
      )}
      <Notice message={save.error?.message} />
      <Button title="Simpan" disabled={!name.trim() || save.isPending} onPress={() => save.mutate()} />
    </Sheet>
  );
}

function VehicleSheet({
  vehicle,
  hidden,
  editable,
  close,
  refresh,
}: {
  vehicle: Vehicle;
  hidden: boolean;
  editable: boolean;
  close: () => void;
  refresh: () => Promise<void>;
}) {
  const [km, setKm] = useState(vehicle.currentMileage?.toString() ?? '');
  const update = useMutation({
    mutationFn: async () => {
      const currentMileage = amount(km);
      const saved = await api<Vehicle>('/vehicles/' + vehicle.id, { currentMileage }, {}, 'PATCH');
      if (saved.id !== vehicle.id || saved.currentMileage !== currentMileage)
        throw new Error('Kilometer belum terkonfirmasi.');
    },
    onSuccess: async () => {
      await refresh();
      close();
    },
  });
  const show = (n: number) => (hidden ? '••••••' : money(n));
  return (
    <Sheet
      title="Detail kendaraan"
      close={() => {
        if (!update.isPending) close();
      }}
    >
      <GarageLane vehicle={vehicle} />
      <T face="section">
        {vehicle.make} {vehicle.model} · {vehicle.year}
      </T>
      <Card>
        <T tone={colors.muted}>Harga beli · {vehicle.purchaseDate}</T>
        <T face="section">{show(vehicle.purchasePrice)}</T>
        {vehicle.account && (
          <>
            <View style={s.line} />
            <T tone={colors.muted}>Estimasi nilai saat ini</T>
            <T face="section">{show(vehicle.account.currentBalance)}</T>
            <T>Perubahan nilai · {show(vehicle.account.currentBalance - vehicle.purchasePrice)}</T>
          </>
        )}
      </Card>
      {editable && (
        <>
          <Field
            title="Odometer (km)"
            keyboardType="number-pad"
            maxLength={8}
            value={km}
            onChangeText={(v) => setKm(v.replace(/\D/g, ''))}
          />
          <Notice message={update.error?.message} />
          <Button
            title="Simpan kilometer"
            disabled={!km || update.isPending || Number(km) === vehicle.currentMileage}
            onPress={() => update.mutate()}
          />
        </>
      )}
    </Sheet>
  );
}

// A physical garage marker, not a picture of the user's exact vehicle.
function GarageLane({ vehicle }: { vehicle: Vehicle }) {
  const reduced = useReducedMotion();
  const offset = useSharedValue(0);
  const slide = useAnimatedStyle(() => ({
    transform: [{ translateX: offset.value }, { rotate: offset.value * 0.06 + 'deg' }],
  }));
  return (
    <Tap
      feedback
      accessibilityLabel="Gerakkan kendaraan"
      accessibilityRole="button"
      onPress={() => {
        if (!reduced) offset.value = withSequence(withTiming(54, { duration: 380 }), withSpring(0, motion.spring));
      }}
      style={{ borderRadius: radius.control, overflow: 'hidden', backgroundColor: colors.bg, padding: space.md }}
    >
      <View style={[s.spread, { minHeight: 68 }]}>
        <Animated.View style={slide}>
          <T style={{ fontSize: 46, lineHeight: 62 }}>
            {vehicle.vehicleClass === 'motorcycle' ? '🛵' : vehicle.vehicleClass === 'suv' ? '🚙' : '🚗'}
          </T>
        </Animated.View>
        <View style={s.compact}>
          <T face="label" tone={colors.accent}>
            ODOMETER
          </T>
          <T face="section">
            {vehicle.currentMileage === null ? '—' : vehicle.currentMileage.toLocaleString('id-ID') + ' km'}
          </T>
        </View>
      </View>
      <View style={{ borderColor: colors.muted, borderTopWidth: 1, borderStyle: 'dashed' }} />
    </Tap>
  );
}
