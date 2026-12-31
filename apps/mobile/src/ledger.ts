import type { AccountApiResponse } from '@bt/shared/types/accounts';
import type { TransactionModel, TransactionsSummaryResponse } from '@bt/shared/types/transactions/transactions';
export type Account = Pick<
  AccountApiResponse,
  | 'name'
  | 'id'
  | 'status'
  | 'currentBalance'
  | 'currencyCode'
  | 'accountCategory'
  | 'userId'
  | 'type'
  | 'excludeFromStats'
>;
export type Entry = Pick<
  TransactionModel,
  'id' | 'note' | 'amount' | 'transactionType' | 'accountId' | 'categoryId' | 'transferNature' | 'paymentType'
> & { time: string; reviewVersion: string; excludeFromStats?: boolean; refundLinked?: boolean };
export type MonthlyBalance = { opening: number; days: { day: string; delta: number; balance: number }[] };
export type Summary = TransactionsSummaryResponse;
export type Category = { id: string; key: string; name: string; parentId: string | null };
export const zones = { WIB: 7, WITA: 8, WIT: 9 };
export type Zone = keyof typeof zones;
export function localTime(iso: string, zone: Zone) {
  return new Date(Date.parse(iso) + zones[zone] * 3600000).toISOString();
}
export function period(iso: string, zone: Zone, offset = 0) {
  const local = new Date(localTime(iso, zone));
  const start = Date.UTC(local.getUTCFullYear(), local.getUTCMonth() + offset, 1, -zones[zone]);
  const end = Date.UTC(local.getUTCFullYear(), local.getUTCMonth() + offset + 1, 1, -zones[zone]) - 1;
  return { from: new Date(start).toISOString(), to: new Date(end).toISOString() };
}
// Weeks begin on Monday. Use local calendar values projected onto UTC to avoid the device timezone.
export function calendarDays(first: string) {
  const start = new Date(first);
  const pad = (start.getUTCDay() + 6) % 7;
  const count = new Date(Date.UTC(start.getUTCFullYear(), start.getUTCMonth() + 1, 0)).getUTCDate();
  return Array.from({ length: Math.ceil((pad + count) / 7) }, (_, week) =>
    Array.from({ length: 7 }, (_, i) => {
      const n = week * 7 + i + 1 - pad;
      return n < 1 || n > count ? '' : first.slice(0, 8) + String(n).padStart(2, '0');
    }),
  );
}
const fmt = new Intl.NumberFormat('id-ID', { maximumFractionDigits: 2 });
export const money = (n: number) => (n < 0 ? '−' : '') + 'Rp' + fmt.format(Math.abs(n));
export function amount(s: string) {
  const value = Number(s);
  if (!/^\d{1,12}$/.test(s) || !Number.isSafeInteger(value))
    throw new Error('Masukkan rupiah bulat, maksimal 12 digit.');
  return value;
}
export const payments = {
  qris: 'QRIS',
  cash: 'Tunai',
  eWallet: 'E-wallet',
  bankTransfer: 'Transfer bank',
  virtualAccount: 'Virtual account',
  emoneyCard: 'Kartu e-money',
  payLater: 'PayLater',
  debitCard: 'Debit',
  creditCard: 'Kredit',
  autoDebit: 'Autodebit',
};
export function suggestedPayment(kind: Draft['kind'], accountCategory?: string) {
  if (kind === 'transfer') return 'bankTransfer';
  if (accountCategory === 'cash') return 'cash';
  if (accountCategory === 'digital-wallet') return 'eWallet';
  return 'qris';
}
export const kinds = {
  cash: 'Tunai',
  'current-account': 'Bank',
  'digital-wallet': 'E-wallet',
  saving: 'Tabungan',
  'credit-card': 'Kartu kredit',
  general: 'Lainnya',
};
export const labels: Record<string, string> = {
  food: 'Makan & minum',
  shopping: 'Belanja',
  housing: 'Rumah',
  transportation: 'Transportasi',
  vehicle: 'Kendaraan',
  life: 'Gaya hidup',
  communication: 'Komunikasi',
  'financial-expenses': 'Biaya keuangan',
  investments: 'Investasi',
  income: 'Pendapatan',
  other: 'Lainnya',
};
export const categoryName = (c?: Category) => (c ? (labels[c.key] ?? c.name) : 'Lainnya');
export type Draft = {
  kind: 'expense' | 'income' | 'transfer';
  value: number;
  note: string;
  categoryId: string;
  payment: string;
  source: Account;
  destination?: Account;
  refund?: Entry;
  planned?: boolean;
  time: string;
};
// Simulated balances only. A plan or an outbox item never mutates the account here.
export function entryBalances({
  kind,
  value,
  source,
  destination,
}: Pick<Draft, 'kind' | 'value' | 'source' | 'destination'>) {
  const from = source.currentBalance + (kind === 'income' ? value : -value);
  const to = kind === 'transfer' && destination ? destination.currentBalance + value : undefined;
  let error = '';
  if (!Number.isSafeInteger(from) || (to !== undefined && !Number.isSafeInteger(to))) error = 'Saldo di luar batas.';
  else if (to !== undefined && destination?.accountCategory === 'loan' && to > 0)
    error = 'Pembayaran melebihi sisa pokok pinjaman.';
  return { source: from, destination: to, valid: !error, error };
}
export function command(d: Draft, key: string) {
  const { source, destination, value, kind, refund } = d;
  if (!Number.isSafeInteger(value) || value < 1 || value > 999999999999) throw new Error('Periksa nominal transaksi.');
  const preview = entryBalances(d);
  if (preview.error) throw new Error(preview.error);
  const payload = { accountId: source.id, amount: value, note: d.note.trim(), paymentType: d.payment, time: d.time };
  if (kind === 'transfer') {
    if (!destination || destination.id === source.id) throw new Error('Pilih dua rekening berbeda.');
    const loan = destination.accountCategory === 'loan';
    if (loan && d.planned) throw new Error('Pembayaran pokok tidak dapat dijadwalkan.');
    return {
      key,
      transfer: true,
      body: {
        review: { source: source.currentBalance, destination: destination.currentBalance },
        payload: {
          ...payload,
          transactionType: 'expense',
          transferNature: loan ? 'transfer_to_loan' : 'transfer_between_user_accounts',
          destinationAccountId: destination.id,
          destinationAmount: value,
        },
      },
    };
  }
  if (!d.categoryId) throw new Error('Pilih kategori.');
  return {
    key,
    transfer: false,
    body: {
      command: key,
      operation: 'post',
      accounts: [{ id: source.id, balance: source.currentBalance }],
      rows: refund ? [{ id: refund.id, version: refund.reviewVersion }] : [],
      payload: {
        ...payload,
        transactionType: kind,
        categoryId: d.categoryId,
        transferNature: 'not_transfer',
        isPlanned: d.planned ?? false,
        refundForTxId: refund?.id,
      },
    },
  };
}
export function revise(
  account: Account,
  row: Entry,
  key: string,
  correction?: { amount: number; note: string },
  exclude?: boolean,
) {
  if (!row.reviewVersion || row.accountId !== account.id || row.transferNature !== 'not_transfer')
    throw new Error('Transaksi berubah. Buka ulang dari jurnal.');
  const amount = correction?.amount ?? row.amount;
  if (!Number.isSafeInteger(amount) || amount < 1 || amount > 999999999999)
    throw new Error('Periksa nominal transaksi.');
  const operation = exclude !== undefined ? 'visibility' : correction ? 'edit' : 'confirm';
  return {
    change: true as const,
    key,
    transfer: false as const,
    body: {
      command: key,
      operation,
      accounts: [{ id: account.id, balance: account.currentBalance }],
      rows: [{ id: row.id, version: row.reviewVersion }],
      payload: {
        amount,
        ...(exclude === undefined ? {} : { exclude }),
        note: correction ? correction.note.trim() : (row.note ?? ''),
      },
    },
  };
}
export type Pending = ReturnType<typeof command> | ReturnType<typeof revise>;
export function journalQuery(search: string, account: string) {
  const q = new URLSearchParams({ isPlanned: 'false' });
  const text = search.trim();
  // Match the magnitude of a copied journal amount, including its displayed sign.
  const match = /^(?:[+−-]?Rp\s*)?(\d{1,12}|\d{1,3}(?:\.\d{3}){1,3})$/i.exec(text);
  const value = match && Number(match[1].replaceAll('.', ''));
  if (value) {
    q.set('amountGte', String(value));
    q.set('amountLte', String(value));
  } else if (text) q.set('noteSearch', text);
  if (account) q.set('accountIds', account);
  return q.toString();
}

// Paste only the four columns needed for review. No file or clipboard access.
export function parseStatement(text: string, zone: Zone, now = Date.now()) {
  const rows = text.trim().split(/\r?\n/);
  if (!text.trim() || rows.length > 20 || text.length > 5500) throw Error('Tempel 1 hingga 20 baris sekaligus.');
  const refs = new Set<string>();
  return rows.map((row, i) => {
    const fields = row.split(/[;\t]/).map((s) => s.trim());
    const [ref, stamp, value, note] = fields;
    const reference = ref?.toUpperCase();
    const bad = () => Error('Periksa format baris ' + (i + 1) + '.');
    if (
      fields.length !== 4 ||
      !reference ||
      !/^[A-Z0-9_.-]{1,64}$/.test(reference) ||
      !note ||
      note.length > 160 ||
      !/^[+-]?\d{1,12}$/.test(value) ||
      !Number(value) ||
      !/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$/.test(stamp)
    )
      throw bad();
    if (refs.has(reference)) throw Error('Referensi ganda pada baris ' + (i + 1) + '.');
    refs.add(reference);
    const date = stamp.replace(' ', 'T');
    const ms = Date.parse(date + ':00+0' + zones[zone] + ':00');
    if (!Number.isFinite(ms) || ms > now || localTime(new Date(ms).toISOString(), zone).slice(0, 16) !== date)
      throw bad();
    return { reference, time: new Date(ms).toISOString(), delta: Number(value), note };
  });
}
