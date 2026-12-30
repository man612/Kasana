import type { Bill } from './bills';
import type { Account } from './ledger';

export type Projection = { accountId: string; count: number; plannedDelta: number };
type OpenBill = Bill & {
  expectedAmount: number;
  currentPeriod: NonNullable<Bill['currentPeriod']>;
};

// currentPeriod is the earliest open period, already a local calendar date.
// Never expand a recurrence or guess a missing amount or source account.
export function manualBill(bill: Bill): bill is OpenBill {
  return (
    !bill.autoRecord &&
    !!bill.currentPeriod &&
    bill.transactionType === 'expense' &&
    bill.expectedCurrencyCode === 'IDR' &&
    Number.isSafeInteger(bill.expectedAmount) &&
    (bill.expectedAmount ?? 0) > 0
  );
}

export function upcomingBills(accounts: Account[], bills: Bill[]) {
  const sources = new Map(accounts.map((a) => [a.id, a]));
  const seen = new Set<string>();
  return bills.flatMap((bill) => {
    if (!manualBill(bill) || seen.has(bill.id) || !bill.accountId) return [];
    const source = sources.get(bill.accountId);
    if (!source || source.currencyCode !== 'IDR') return [];
    seen.add(bill.id);
    return [{ source, bill, day: bill.currentPeriod.dueDate }];
  });
}

export function forecast(accounts: Account[], plans: Projection[], due: ReturnType<typeof upcomingBills>) {
  const planned = new Map(plans.map((p) => [p.accountId, p]));
  const charges = new Map<string, { count: number; amount: number }>();
  for (const { source, bill } of due) {
    const entry = charges.get(source.id) ?? { count: 0, amount: 0 };
    entry.count++;
    entry.amount += bill.expectedAmount;
    charges.set(source.id, entry);
  }
  return accounts.flatMap((account) => {
    const plan = planned.get(account.id);
    const charge = charges.get(account.id);
    if (!plan && !charge) return [];
    const change = plan?.plannedDelta ?? 0;
    const debit = charge?.amount ?? 0;
    const afterPlans = account.currentBalance + change;
    const balance = afterPlans - debit;
    const safe = [account.currentBalance, change, debit, afterPlans, balance].every(Number.isSafeInteger);
    return [{ account, plans: plan?.count ?? 0, bills: charge?.count ?? 0, balance: safe ? balance : null }];
  });
}
