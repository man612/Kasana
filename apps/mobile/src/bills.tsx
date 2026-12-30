import { useMutation } from '@tanstack/react-query';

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
  const payment = useMutation({
    mutationFn: async () => {
      if (!bill.currentPeriod || !enabled) throw new Error('Periksa kembali jadwal.');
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
      title="Tinjau pembayaran"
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
        <T>Sisa saldo {show(source.currentBalance - (bill.expectedAmount ?? 0))}</T>
      </Card>
      <T tone={colors.muted}>Catat hanya jika sudah dibayar. Uang tidak dikirim ke penyedia tagihan.</T>
      <Notice message={payment.error?.message} />
      {payment.isError ? (
        <Button title="Kembali ke daftar" onPress={close} />
      ) : (
        <Button title="Catat pembayaran" disabled={!enabled || payment.isPending} onPress={() => payment.mutate()} />
      )}
    </Sheet>
  );
}
