// @vitest-environment jsdom
import { ACCOUNTS, USER_CATEGORIES, buildSystemExpenseTransaction } from '@tests/mocks';
import { afterEach, expect, it, vi } from 'vitest';
import { ref } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import type { useSubmitTransaction } from './use-submit-transaction';
import { useTransactionDialogSubmission } from './use-transaction-dialog-submission';

const mock = vi.hoisted(() => ({ mutate: vi.fn(), setup: vi.fn() }));
vi.mock('./use-submit-transaction', () => ({
  useSubmitTransaction: (options: Parameters<typeof useSubmitTransaction>[0]) => {
    mock.setup(options);
    return { mutate: mock.mutate };
  },
}));
afterEach(() => {
  vi.useRealTimers();
  vi.resetAllMocks();
});

const source = ACCOUNTS[2]!;
const target = ACCOUNTS[0]!;
const date = new Date('2027-01-15T00:00:00Z');
const creationTime = new Date('2027-01-17T00:00:00Z');
const submitted = buildSystemExpenseTransaction({ accountId: source.id, amount: 13500 });

function setup(overrides: Partial<Parameters<typeof useTransactionDialogSubmission>[0]> = {}) {
  const form = ref<UI_FORM_STRUCT>({
    amount: 13500,
    account: source,
    category: USER_CATEGORIES[0]!,
    time: date,
    paymentType: null,
    type: FORM_TYPES.expense,
    refundedByTxs: undefined,
    refundsTx: undefined,
  });
  type Options = Parameters<typeof useTransactionDialogSubmission>[0];
  const events: unknown[] = [];
  const options: Options = {
    form,
    isLoading: vi.fn(() => false),
    isSubmitBlocked: vi.fn(() => false),
    touchField: vi.fn(),
    isFormValid: vi.fn(() => true),
    showPaymentLegErrors: vi.fn(),
    isRefundSharesOverAssigned: vi.fn(() => false),
    isCreateMoreAvailable: vi.fn(() => false),
    shouldCreateMoreByDefault: vi.fn(() => false),
    usesLiveTransactionTime: vi.fn(() => false),
    isFormCreation: vi.fn(() => true),
    readSubmitContext: vi.fn(() => ({
      isTransferTx: false,
      isCurrenciesDifferent: false,
      isOriginalRefundsOverriden: false,
      isRecordExternal: false,
      linkedTransaction: null,
      pendingAttachments: [],
    })),
    onCreated: (result) => events.push(['created', result]),
    onCommitted: () => events.push(['committed']),
    notifyCreated: () => events.push(['toast']),
    onKeepOpen: ({ prefill }) => events.push(['keep-open', prefill]),
    closeModal: () => events.push(['close']),
    ...overrides,
  };
  const h = useTransactionDialogSubmission(options);
  const success = mock.setup.mock.calls[0]?.[0].onSuccess as Parameters<typeof useSubmitTransaction>[0]['onSuccess'];
  return { ...h, form, options, events, success };
}

it('blocks pending/category-locked/committed submits before touching form or reading permission-sensitive context', () => {
  const gate = { pending: true, blocked: false };
  const s = setup({ isLoading: () => gate.pending, isSubmitBlocked: () => gate.blocked });
  s.submit();
  gate.pending = false;
  gate.blocked = true;
  s.submit();
  s.hasPersisted.value = true;
  gate.blocked = false;
  s.submit();
  expect(s.options.touchField).not.toHaveBeenCalled();
  expect(s.options.readSubmitContext).not.toHaveBeenCalled();
  expect(mock.mutate).not.toHaveBeenCalled();
});

it('touches the exact fields in order and blocks invalid, incomplete-leg, then over-assigned refund attempts', () => {
  const s = setup({ isFormValid: vi.fn().mockReturnValueOnce(false).mockReturnValue(true) });
  s.submit();
  expect(vi.mocked(s.options.touchField).mock.calls.map(([name]) => name)).toEqual([
    'form.amount',
    'form.targetAmount',
    'form.time',
    'form.category',
    'form.paymentType',
    'form.note',
    'form.externalUrl',
    'form.externalReference',
  ]);
  s.form.value.paymentLegs = [{ account: target, amount: null }];
  s.submit();
  expect(s.options.showPaymentLegErrors).toHaveBeenCalledOnce();
  expect(s.options.isRefundSharesOverAssigned).not.toHaveBeenCalled();
  s.form.value.paymentLegs = undefined;
  vi.mocked(s.options.isRefundSharesOverAssigned).mockReturnValueOnce(true);
  s.submit();
  expect(s.options.readSubmitContext).not.toHaveBeenCalled();
  expect(mock.mutate).not.toHaveBeenCalled();
});

it('stamps only a live original creation with the submit clock and preserves identity and attachment sequence', () => {
  vi.useFakeTimers();
  vi.setSystemTime(creationTime);
  const files = [new File(['a'], 'receipt-a.txt'), new File(['b'], 'receipt-b.txt')];
  const s = setup({
    usesLiveTransactionTime: () => true,
    readSubmitContext: () => ({
      isTransferTx: false,
      isCurrenciesDifferent: false,
      isOriginalRefundsOverriden: false,
      isRecordExternal: true,
      transaction: submitted,
      pendingAttachments: files,
    }),
  });
  s.submit();
  const [args] = mock.mutate.mock.calls[0]!;
  expect(args.form).not.toBe(s.form.value);
  expect(args.form.time).toEqual(creationTime);
  expect(s.form.value.time).toEqual(date);
  expect(args.pendingAttachments).toBe(files);
  expect(args.transaction).toBe(submitted);
  s.success({ created: submitted, attachmentsFailed: true });
  expect(s.events).toEqual([
    ['created', { transaction: submitted, attachmentsFailed: true }],
    ['committed'],
    ['close'],
  ]);
  expect(s.hasPersisted.value).toBe(true);
});

it('retains create-more order/current prefill/dismissal distinction and leaves the next opener owning focus', () => {
  vi.useFakeTimers();
  vi.setSystemTime(creationTime);
  const s = setup({ isCreateMoreAvailable: () => true });
  s.submit({ keepOpen: true });
  expect(mock.mutate.mock.calls[0]?.[0].form).toBe(s.form.value);
  s.success({ created: submitted });
  expect(s.events.map((x) => (x as unknown[])[0])).toEqual(['created', 'committed', 'toast', 'keep-open']);
  expect(s.events[3]).toEqual([
    'keep-open',
    {
      account: source,
      amount: null,
      paymentType: null,
      time: date,
      toAccount: null,
      type: FORM_TYPES.expense,
    },
  ]);
  expect(s.hasHandedOffToNextEntry()).toBe(true);
  expect(s.hasPersisted.value).toBe(true);
});

it('emits only committed and close for an edit/non-submit confirmation; manually handed-off focus stays excluded', () => {
  const edit = setup({ isFormCreation: () => false });
  edit.submit();
  edit.success({});
  expect(edit.events).toEqual([['committed'], ['close']]);
  const confirmation = setup();
  confirmation.closeAfterCommit();
  expect(confirmation.events).toEqual([['committed'], ['close']]);
  expect(confirmation.hasHandedOffToNextEntry()).toBe(false);
  confirmation.handOffToNextEntry();
  expect(confirmation.hasHandedOffToNextEntry()).toBe(true);
});
