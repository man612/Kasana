import { useMutation, useQueryClient } from '@tanstack/react-query';
import { CloudUpload, RefreshCw } from 'lucide-react-native';
import { useEffect, useMemo, useRef, useState } from 'react';
import { AppState, Platform, View } from 'react-native';

import { api, ApiError, origin, resolvePending, storage, submit } from './api';
import { deviceBook } from './device-book';
import { money, type Account, type Pending } from './ledger';
import { Outbox, impacts, queueLimit } from './outbox';
import { Button, Card, Notice, Sheet, T, colors, s } from './ui';

type Action = { add: Pending } | { retry: true } | { cancel: string };
export function useBookSync(id: string, actor: number | undefined, close: () => void) {
  const cache = useQueryClient();
  const box = useMemo(
    () => new Outbox(storage, 'lajur.' + encodeURIComponent(origin).replace(/%/g, '_') + '.' + id + '.outbox'),
    [id],
  );
  const [queue, setQueue] = useState<Pending[]>([]);
  const [ready, setReady] = useState(!!deviceBook);
  const [cancelling, cancelKey] = useState<string | null>(null);
  const [problem, report] = useState('');
  const [posted, celebrate] = useState(0);
  const [result, message] = useState('');
  const alive = useRef(true);
  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
    };
  }, []);
  async function initialize() {
    if (deviceBook) return;
    await box.exclusive(async () => {
      // Version 1 saved one unresolved command on the development loopback.
      if (origin === 'http://127.0.0.1:8090') {
        const old = 'lajur.' + id + '.pending';
        const previous = await storage.read(old);
        if (previous) {
          await box.append(JSON.parse(previous));
          await storage.write(old, null);
        }
      }
      const saved = await box.read();
      const cancel = await box.cancellation();
      if (alive.current) {
        cancelKey(cancel);
        setQueue(saved);
        setReady(true);
      }
    });
  }
  async function refreshBook() {
    if (!alive.current) return;
    // A pending first GET can predate a recovered payment. Invalidation
    // alone reuses that promise when there is no cached data yet.
    await cache.cancelQueries({ queryKey: ['book'] });
    if (alive.current) await cache.invalidateQueries({ queryKey: ['book'] });
  }
  const sync = useMutation({
    networkMode: 'always',
    mutationFn: (action: Action) =>
      box.exclusive(async () => {
        message('');
        report('');
        if ('add' in action) {
          if (deviceBook) {
            deviceBook.post(action.add);
            celebrate((n) => n + 1);
            close();
            return;
          }
          if (!ready || !actor) throw Error('Buku belum siap.');
          setQueue(await box.append(action.add));
          close();
        }
        if (deviceBook || !ready || !actor) return;
        if ('cancel' in action) {
          await box.requestCancellation(action.cancel);
          cancelKey(action.cancel);
        }
        // Keep track of confirmed receipts separately from the result of the
        // last delivery. A later timeout must not hide earlier payments.
        let acknowledged = false;
        try {
          // Always bind the drain to the authenticated profile that owns this queue.
          if ((await api<{ id: number }>('/user')).id !== actor)
            throw Error('Sesi berubah. Masuk ulang ke akun semula.');
          await box.drain(
            async (item, cancel) => {
              if (!alive.current) throw Error('Buku sudah ditutup.');
              if (cancel) {
                const cancelled = await resolvePending(item);
                message(cancelled ? 'Permintaan dibatalkan.' : 'Sudah tercatat di server. Periksa jurnal.');
              } else {
                await submit(item);
              }
              acknowledged = true;
            },
            (rows, posted) => {
              if (!alive.current) return;
              setQueue(rows);
              if (posted) celebrate((n) => n + 1);
            },
            'cancel' in action,
          );
        } catch (error) {
          if (acknowledged && !(error instanceof ApiError)) await refreshBook();
          throw error;
        }
      }),
    onSuccess: refreshBook,
    onError: (error) => {
      if (error instanceof ApiError && error.status === 401) void cache.invalidateQueries({ queryKey: ['user', id] });
      report(error.message);
      if (error instanceof ApiError || deviceBook) return refreshBook();
    },
  });
  const head = queue[0];
  const run = sync.mutate;
  const manual = sync.error instanceof ApiError && sync.error.status < 500 && sync.error.status !== 429;
  const retrying = sync.isPending;
  useEffect(() => {
    if (!ready || !head || !actor || retrying || manual) return;
    const retry = () => {
      if (AppState.currentState === 'active') run({ retry: true });
    };
    const foreground = AppState.addEventListener('change', (state) => {
      if (state === 'active') run({ retry: true });
    });
    const timer = setTimeout(retry, sync.failureCount ? 30000 : 500);
    return () => {
      clearTimeout(timer);
      foreground.remove();
    };
  }, [head, actor, ready, retrying, manual, run, sync.failureCount]);
  return {
    initialize,
    queue,
    head,
    problem,
    result,
    posted,
    busy: sync.isPending,
    cancelling: !!head && head.key === cancelling,
    blocked:
      !ready ||
      (!!head && head.key === cancelling) ||
      sync.isPending ||
      manual ||
      queue.length >= queueLimit ||
      !!(head && 'change' in head),
    save: (p: Pending) => sync.mutateAsync({ add: p }),
    retry: () => run({ retry: true }),
    cancel: (key: string) => run({ cancel: key }),
  };
}

export function SyncPanel({
  sync,
  accounts,
  hidden,
}: {
  sync: ReturnType<typeof useBookSync>;
  accounts: Account[];
  hidden: boolean;
}) {
  const [review, select] = useState('');
  const { head, queue, busy, problem, result } = sync;
  if (!head)
    return (
      <>
        <Notice message={problem} />
        {!!result && <T tone={colors.mint}>{result}</T>}
      </>
    );
  const show = (n: number) => (hidden ? '••••••' : money(n));
  const name = (id: string) => accounts.find((a) => a.id === id)?.name ?? 'Rekening';
  return (
    <Card>
      <View style={s.row}>
        <CloudUpload color={colors.accent} size={24} />
        <T face="button" style={s.grow}>
          {busy
            ? 'Menyinkronkan…'
            : sync.cancelling
              ? 'Pembatalan menunggu server'
              : queue.length + ' transaksi menunggu'}
        </T>
      </View>
      <T tone={colors.muted}>
        Saldo utama mengikuti server.{' '}
        {Platform.OS === 'web'
          ? 'Jangan muat ulang atau tutup tab selama menunggu.'
          : 'Antrean tersimpan di perangkat ini.'}
      </T>
      <Notice message={problem} />
      <Button title="Lihat antrean" variant="soft" onPress={() => select(head.key)} />
      {!busy && <Button icon={RefreshCw} title="Kirim ulang" onPress={sync.retry} />}
      {!!review && (
        <Sheet title="Antrean transaksi" close={() => select('')}>
          {queue.map((item, i) => (
            <View key={item.key} style={s.compact}>
              <T face="button">
                {i + 1}. {item.body.payload.note || (item.transfer ? 'Transfer' : 'Transaksi')} ·{' '}
                {show(item.body.payload.amount)}
              </T>
              {impacts(item).map(({ id, before, delta }) => (
                <T key={id} tone={colors.muted}>
                  {name(id)} · {show(before)} → {show(before + delta)}
                </T>
              ))}
            </View>
          ))}
          <Notice message={problem} />
          <T tone={colors.muted}>
            Pembatalan hanya berlaku untuk permintaan pertama yang belum tercatat. Jika sudah diterima server, transaksi
            tetap ada di jurnal.
          </T>
          <Button
            title="Batalkan permintaan pertama"
            disabled={busy || review !== head.key}
            variant="soft"
            onPress={() => {
              select('');
              sync.cancel(review);
            }}
          />
        </Sheet>
      )}
    </Card>
  );
}
