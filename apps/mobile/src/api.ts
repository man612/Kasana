import { expoClient } from '@better-auth/expo/client';
import { createAuthClient } from 'better-auth/react';
import * as SecureStore from 'expo-secure-store';
import { Platform } from 'react-native';

import { deviceBook } from './device-book';
import type { Pending } from './ledger';

const web = Platform.OS === 'web';
export const origin = process.env.EXPO_PUBLIC_API_ORIGIN ?? 'http://127.0.0.1:8090';
if (!deviceBook && !/^https:\/\/[a-z0-9.-]+(:\d+)?$/i.test(origin) && !(__DEV__ && origin === 'http://127.0.0.1:8090'))
  throw new Error('Server Lajur memerlukan HTTPS.');
const url = origin + '/api/v1';
function makeClient() {
  return createAuthClient({
    baseURL: url + '/auth',
    basePath: '/api/v1/auth',
    plugins: [
      expoClient({
        scheme: 'lajur-dev',
        storagePrefix: 'lajur.dev.' + encodeURIComponent(origin).replace(/%/g, '_'),
        cookiePrefix: 'bt_auth',
        storage: SecureStore,
        disableCache: true,
      }),
    ],
  });
}
let sessionClient: ReturnType<typeof makeClient> | undefined;
export function authClient() {
  if (deviceBook) throw new Error('Buku uji tidak terhubung ke server.');
  return (sessionClient ??= makeClient());
}
export class ApiError extends Error {
  status: number;
  constructor(status: number) {
    super(
      status === 401
        ? 'Sesi berakhir. Masuk kembali.'
        : status === 409
          ? 'Saldo atau transaksi berubah. Periksa jurnal sebelum mencatat kembali.'
          : status === 403
            ? 'Tidak ada akses.'
            : status === 429
              ? 'Coba lagi beberapa saat lagi.'
              : status >= 500
                ? 'Server belum siap. Coba lagi.'
                : 'Permintaan gagal. Periksa isian dan saldo.',
    );
    this.status = status;
  }
}
export async function api<T>(
  path: string,
  body?: unknown,
  headers: Record<string, string> = {},
  method?: 'PATCH' | 'PUT',
): Promise<T> {
  if (deviceBook) throw new Error('Buku uji hanya tersimpan di perangkat ini.');
  const cookie = web ? '' : await authClient().getCookie();
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 20000);
  try {
    const res = await fetch(url + path, {
      signal: controller.signal,
      method: method ?? (body ? 'POST' : 'GET'),
      credentials: web ? 'include' : 'omit',
      headers: {
        ...(cookie ? { Cookie: cookie } : {}),
        ...(body ? { 'Content-Type': 'application/json' } : {}),
        ...headers,
      },
      body: body ? JSON.stringify(body) : undefined,
    });
    if (!res.ok) throw new ApiError(res.status);
    const result = await res.json();
    if (result.status !== 'success') throw new ApiError(502);
    return result.response;
  } catch (e) {
    if (e instanceof ApiError) throw e;
    throw new Error('Tidak terhubung ke server Lajur.');
  } finally {
    clearTimeout(timer);
  }
}
export async function bootstrap() {
  const base = await api<{ currencyCode: string } | null>('/user/currencies/base');
  if (!base) await api('/user/currencies/base', { currencyCode: 'IDR' });
  else if (base.currencyCode !== 'IDR') throw new Error('Lajur hanya mendukung rekening rupiah.');
  return api<{ id: number }>('/user');
}
export async function submit(p: Pending) {
  const headers = { 'Idempotency-Key': p.key };
  if (p.transfer) {
    await api('/transactions/reviewed/transfer', p.body, headers);
    const receipt = await api<{ command: string; legs: { signedRupiah: number; account: string }[] }>(
      '/transactions/transfer-receipt',
      undefined,
      headers,
    );
    const [from, to] = receipt.legs;
    const tx = p.body.payload;
    if (
      receipt.command !== p.key ||
      from?.account !== tx.accountId ||
      !('destinationAccountId' in tx) ||
      to?.account !== tx.destinationAccountId ||
      from.signedRupiah !== -tx.amount ||
      to.signedRupiah !== tx.amount
    )
      throw new Error('Bukti transfer belum cocok.');
    return;
  }
  const result = await api<{ command: string }>('/transactions/reviewed', p.body, headers);
  if (result.command !== p.key) throw new Error('Bukti transaksi belum cocok.');
}
// Cancelling is a server operation. A committed entry remains in the journal,
// while a cancelled command is fenced against a delayed retry.
export async function resolvePending(p: Pending) {
  const tx = p.body.payload;
  const source = 'accountId' in tx ? tx.accountId : p.body.accounts?.[0].id;
  const destination = 'destinationAccountId' in tx ? tx.destinationAccountId : undefined;
  if (!source || Boolean(destination) !== p.transfer) throw Error('Rekening tidak sesuai.');
  const result = await api<{ command: string; operation: string; legs?: { signedRupiah: number }[] }>(
    '/transactions/reviewed/settle',
    { command: p.key, source, destination },
  );
  if (
    result.command !== p.key ||
    (result.operation !== 'cancelled' &&
      (p.transfer
        ? result.operation !== 'transfer' ||
          result.legs?.[0]?.signedRupiah !== -tx.amount ||
          result.legs?.[1]?.signedRupiah !== tx.amount
        : result.operation !== p.body.operation))
  )
    throw Error('Bukti transaksi belum cocok.');
  return result.operation === 'cancelled';
}
const ephemeral = new Map<string, string>();
export const storage = {
  read: async (key: string) => (web ? (ephemeral.get(key) ?? null) : SecureStore.getItemAsync(key)),
  write: async (key: string, value: string | null) => {
    if (web) {
      if (value === null) ephemeral.delete(key);
      else ephemeral.set(key, value);
      return;
    }
    if (value === null) await SecureStore.deleteItemAsync(key);
    else await SecureStore.setItemAsync(key, value, { keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY });
  },
};
