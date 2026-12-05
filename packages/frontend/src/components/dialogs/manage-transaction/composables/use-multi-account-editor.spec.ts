import type { AccountModel, TransactionModel } from '@bt/shared/types';
import { afterEach, describe, expect, it } from 'vitest';
import { effectScope, nextTick, ref } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { useMultiAccountEditor } from './use-multi-account-editor';

const scopes: ReturnType<typeof effectScope>[] = [];
afterEach(() => scopes.splice(0).forEach((scope) => scope.stop()));

function setup(overrides: Partial<UI_FORM_STRUCT> = {}) {
  const form = ref<UI_FORM_STRUCT>({
    amount: 100,
    account: { currencyCode: 'IDR' } as AccountModel,
    category: null,
    time: new Date(2026, 0, 1),
    paymentType: null,
    type: FORM_TYPES.expense,
    refundedByTxs: null,
    refundsTx: null,
    ...overrides,
  });
  const editable = ref(true);
  const transaction = ref<TransactionModel>();
  const scope = effectScope();
  scopes.push(scope);
  const editor = scope.run(() =>
    useMultiAccountEditor({ form, transaction, isEditableAsManual: () => editable.value }),
  )!;
  return { form, editable, transaction, ...editor };
}

describe('multi-account editor boundary', () => {
  it('opens with one empty leg and keeps its editor mounted for the exit animation', async () => {
    const s = setup();
    s.toggleMultiAccount();
    await nextTick();
    expect(s.form.value.paymentLegs).toEqual([{ account: null, amount: null }]);
    expect(s.hasUsedMultiAccount.value).toBe(true);
    s.toggleMultiAccount();
    expect(s.isMultiAccount.value).toBe(false);
    expect(s.lastPaymentLegs.value).toEqual([{ account: null, amount: null }]);
    expect(s.hasUsedMultiAccount.value).toBe(true);
  });
  it('requires confirmation before discarding filled legs', () => {
    const s = setup({ paymentLegs: [{ account: null, amount: 25 }] });
    s.toggleMultiAccount();
    expect(s.confirmDisableMultiAccountOpen.value).toBe(true);
    expect(s.isMultiAccount.value).toBe(true);
    expect(s.form.value.amount).toBe(100);
    expect(s.form.value.paymentLegs).toHaveLength(1);
  });
  it('merges created shares but not linked transactions when disabling', () => {
    const s = setup({
      paymentLegs: [
        { account: null, amount: 20 },
        { account: null, amount: 3, currencyCode: 'USD', paymentAmount: 45 },
        { account: null, amount: 70, isLinked: true },
      ],
    });
    expect(s.hasLinkedPaymentLegs.value).toBe(true);
    s.showLegErrors.value = true;
    s.disableMultiAccount();
    expect(s.form.value.amount).toBe(165);
    expect(s.form.value.paymentLegs).toBeUndefined();
    expect(s.showLegErrors.value).toBe(false);
  });
  it('does not modify the original amount of a noneditable bank transaction', () => {
    const s = setup({ paymentLegs: [{ account: null, amount: 25 }] });
    s.editable.value = false;
    s.disableMultiAccount();
    expect(s.form.value.amount).toBe(100);
  });
  it('ignores stale row updates after the editor closes', () => {
    const s = setup();
    s.setPaymentLegs([{ account: null, amount: 5 }]);
    expect(s.form.value.paymentLegs).toBeUndefined();
    s.toggleMultiAccount();
    s.setPaymentLegs([]);
    expect(s.form.value.paymentLegs).toBeUndefined();
  });
});
