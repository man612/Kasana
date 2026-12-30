import { useMutation } from '@tanstack/react-query';
import { useState } from 'react';

import { api } from './api';
import { money, type Account } from './ledger';
import { Button, Card, Notice, Sheet, T, colors } from './ui';

export const frequencies = {
  weekly: 'Mingguan',
  biweekly: 'Dua mingguan',
  monthly: 'Bulanan',
  quarterly: 'Tiga bulanan',
  semi_annual: 'Enam bulanan',
  annual: 'Tahunan',
};
export type Bill = {
  id: string;
  name: string;
  expectedCurrencyCode: string | null;
  expectedAmount: number | null;
  accountId: string | null;
  paymentVersion: string;
  autoRecord: boolean;
  paidPeriodsCount: number;
  transactionType: string;
  frequency: keyof typeof frequencies;
  currentPeriod: { id: string; dueDate: string } | null;
};

export function BillReview({
  bill,
  source,
  hidden,
  refresh,
  close,
  enabled,
}: {
  bill: Bill;
  source: Account;
  hidden: boolean;
  refresh: () => Promise<void>;
  close: () => void;
  enabled: boolean;
}) {
  const [skip, setSkip] = useState(false);
  const payment = useMutation({
    mutationFn: async () => {
      if (!bill.currentPeriod || !enabled) throw new Error('Periksa kembali jadwal.');
      if (skip) {
        const result = await api<{ id: string; status: string }>(
          `/subscriptions/${bill.id}/periods/${bill.currentPeriod.id}/skip`,
          {
            review: { dueDate: bill.currentPeriod.dueDate, paymentVersion: bill.paymentVersion },
          },
        );
        if (result.id !== bill.currentPeriod.id || result.status !== 'skipped')
          throw Error('Periksa jadwal sebelum melanjutkan.');
        return;
      }
      const period = await api<{ id: string; status: string; transactionId: string }>(
        `/subscriptions/${bill.id}/periods/${bill.currentPeriod.id}/pay`,
        {
          createTransaction: true,
          review: {
            accountId: source.id,
            balance: source.currentBalance,
            amount: bill.expectedAmount,
            dueDate: bill.currentPeriod.dueDate,
            paymentVersion: bill.paymentVersion,
          },
        },
      );
      if (period.id !== bill.currentPeriod.id || period.status !== 'paid' || !period.transactionId)
        throw new Error('Periksa jurnal sebelum melanjutkan.');
    },
    retry: false,
    onSettled: async (_result, error) => {
      await refresh();
      if (!error) close();
    },
  });
  const show = (n: number) => (hidden ? '••••••' : money(n));
  return (
    <Sheet
      title={skip ? 'Lewati periode ini?' : 'Tinjau pembayaran'}
      close={() => {
        if (!payment.isPending) close();
      }}
    >
      <Card>
        <T face="button">{bill.name}</T>
        <T tone={colors.muted}>Jatuh tempo {bill.currentPeriod?.dueDate}</T>
        <T face="title" tone={colors.expense}>
          {show(-(bill.expectedAmount ?? 0))}
        </T>
        <T>
          {source.name} · {show(source.currentBalance)}
        </T>
        {!skip && <T>Sisa saldo {show(source.currentBalance - (bill.expectedAmount ?? 0))}</T>}
      </Card>
      <T tone={colors.muted}>
        {skip
          ? 'Jadwal maju ke periode berikutnya. Saldo tidak berubah dan tidak ada transaksi baru.'
          : 'Catat hanya jika sudah dibayar. Uang tidak dikirim ke penyedia tagihan.'}
      </T>
      <Notice message={payment.error?.message} />
      {payment.isError ? (
        <Button title="Kembali ke daftar" onPress={close} />
      ) : (
        <>
          <Button
            title={skip ? 'Ya, lewati periode' : 'Catat pembayaran'}
            disabled={!enabled || payment.isPending}
            onPress={() => payment.mutate()}
          />
          <Button
            title={skip ? 'Kembali' : 'Lewati periode'}
            variant="link"
            disabled={payment.isPending}
            onPress={() => setSkip(!skip)}
          />
        </>
      )}
    </Sheet>
  );
}
