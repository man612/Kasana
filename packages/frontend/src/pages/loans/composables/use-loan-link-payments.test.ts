import { ApiErrorResponseError } from '@/js/errors';
import { API_ERROR_CODES } from '@bt/shared/types';
import { type EffectScope, effectScope, reactive, ref } from 'vue';

import { useLoanLinkPayments } from './use-loan-link-payments';

const mocks = vi.hoisted(() => ({ mutateAsync: vi.fn(), notify: vi.fn(), capture: vi.fn() }));
const isPending = ref(false);
vi.mock('@/composable/data-queries/loans', () => ({
  useLinkLoanPayments: () => ({ mutateAsync: mocks.mutateAsync, isPending }),
}));
vi.mock('@/components/notification-center', () => ({
  NotificationType: { success: 'success', error: 'error' },
  useNotificationCenter: () => ({ addNotification: mocks.notify }),
}));
vi.mock('@/lib/sentry', () => ({ captureException: mocks.capture }));
vi.mock('vue-i18n', async (importOriginal) => ({
  ...(await importOriginal<typeof import('vue-i18n')>()),
  useI18n: () => ({ t: (key: string) => key }),
}));

const overpay = (overpayBy = 0.37) =>
  new ApiErrorResponseError('overpay required', {
    code: API_ERROR_CODES.loanPaymentOverpayConfirmationRequired,
    message: 'Localized overpayment',
    details: { projectedBalance: overpayBy, maxLinkable: 100, overpayBy },
  });
const validationError = new ApiErrorResponseError('invalid selection', {
  code: API_ERROR_CODES.validationError,
  message: 'Localized invalid selection',
});
const deferred = () => {
  let resolve!: (value: { linkedCount: number }) => void;
  let reject!: (error: unknown) => void;
  const promise = new Promise<{ linkedCount: number }>((done, fail) => {
    resolve = done;
    reject = fail;
  });
  mocks.mutateAsync.mockReturnValueOnce(promise);
  return { resolve, reject };
};

const scopes: EffectScope[] = [];
const setup = () => {
  const scope = effectScope();
  scopes.push(scope);
  return scope.run(() => {
    const props = reactive({ open: true, loan: { id: 'A', currencyCode: 'USD' }, visit: 1 });
    const picked = reactive(new Set(['historical', 'current']));
    const close = vi.fn(() => {
      props.open = false;
    });
    const actions = useLoanLinkPayments({
      props,
      pickedTransactionsIds: picked,
      resetSelection: () => picked.clear(),
      close,
    });
    const reopen = (id = 'B', currencyCode = 'IDR') => {
      props.open = false;
      props.loan = { id, currencyCode };
      props.visit++;
      props.open = true;
      picked.add('new-row');
    };
    return { props, picked, actions, close, reopen, scope };
  })!;
};

beforeEach(() => {
  vi.resetAllMocks();
  isPending.value = false;
  mocks.mutateAsync.mockResolvedValue({ linkedCount: 2 });
});
afterEach(() => scopes.splice(0).forEach((scope) => scope.stop()));

describe('loan link payment intent ownership', () => {
  it('discloses the exact immutable batch and permits one explicit confirmation only', async () => {
    const { actions, close } = setup();
    const request = deferred();
    const running = actions.performLink();
    await actions.performLink();
    expect(mocks.mutateAsync).toHaveBeenCalledExactlyOnceWith({
      id: 'A',
      transactionIds: ['historical', 'current'],
      confirmOverpay: false,
    });
    request.reject(overpay());
    await running;
    const disclosure = actions.overpayConfirmation.value!;
    expect(disclosure.intent.currencyCode).toBe('USD');
    expect(disclosure.details.overpayBy).toBe(0.37);
    expect(Object.isFrozen(disclosure.intent.transactionIds)).toBe(true);
    expect(close).not.toHaveBeenCalled();
    await actions.performLink(); // Not a second preflight while disclosure is open.
    const retry = deferred();
    const confirming = disclosure.confirm();
    await disclosure.confirm();
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(2);
    expect(mocks.mutateAsync).toHaveBeenLastCalledWith({
      id: 'A',
      transactionIds: ['historical', 'current'],
      confirmOverpay: true,
    });
    retry.resolve({ linkedCount: 2 });
    await confirming;
    await disclosure.confirm();
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(2);
    expect(close).toHaveBeenCalledTimes(1);
    expect(mocks.notify).toHaveBeenCalledExactlyOnceWith({ text: 'loans.linkPayments.success', type: 'success' });
  });

  it.each(['B', 'A'])('ignores a deferred preflight disclosure after close/reopen to %s', async (id) => {
    const { actions, reopen, picked, close } = setup();
    const request = deferred();
    const running = actions.performLink();
    reopen(id);
    request.reject(overpay());
    await running;
    expect(actions.overpayConfirmation.value).toBeNull();
    expect([...picked]).toEqual(['new-row']);
    expect(close).not.toHaveBeenCalled();
    expect(mocks.notify).not.toHaveBeenCalled();
    mocks.mutateAsync.mockRejectedValueOnce(overpay(1200.25));
    await actions.performLink();
    const next = actions.overpayConfirmation.value!;
    expect(next.intent.loanId).toBe(id);
    expect(next.intent.currencyCode).toBe('IDR');
    expect(next.details.overpayBy).toBe(1200.25);
    expect(next.intent.transactionIds).toEqual(['new-row']);
  });

  it('revokes old disclosures on selection change, even when restored, and ignores old events', async () => {
    const { actions, picked } = setup();
    mocks.mutateAsync.mockRejectedValueOnce(overpay());
    await actions.performLink();
    const old = actions.overpayConfirmation.value!;
    picked.add('extra');
    picked.delete('extra');
    expect(actions.overpayConfirmation.value).toBeNull();
    mocks.mutateAsync.mockRejectedValueOnce(overpay(0.75));
    await actions.performLink();
    const current = actions.overpayConfirmation.value!;
    old.setOpen(false);
    await old.confirm();
    expect(actions.overpayConfirmation.value).toBe(current);
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(2);
    current.cancel();
    await current.confirm();
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(2);
  });

  it('revokes a pending preflight when the selected rows change', async () => {
    const { actions, picked } = setup();
    const request = deferred();
    const running = actions.performLink();
    picked.clear();
    picked.add('replacement');
    request.reject(overpay());
    await running;
    expect(actions.overpayConfirmation.value).toBeNull();
    expect([...picked]).toEqual(['replacement']);
  });

  it.each(['success', 'error'] as const)('does not dismiss a newer visit on accepted retry %s', async (outcome) => {
    const { actions, reopen, picked, close } = setup();
    mocks.mutateAsync.mockRejectedValueOnce(overpay());
    await actions.performLink();
    const old = actions.overpayConfirmation.value!;
    const oldClose = actions.dialogSetOpen.value;
    const retry = deferred();
    const running = old.confirm();
    reopen();
    oldClose(false);
    old.setOpen(false);
    await old.confirm();
    await actions.performLink(); // The already accepted operation is still in flight.
    if (outcome === 'success') retry.resolve({ linkedCount: 2 });
    else retry.reject(validationError);
    await running;
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(2);
    expect(close).not.toHaveBeenCalled();
    expect([...picked]).toEqual(['new-row']);
    expect(actions.overpayConfirmation.value).toBeNull();
    expect(mocks.notify).toHaveBeenCalledExactlyOnceWith(
      outcome === 'success'
        ? { text: 'loans.linkPayments.success', type: 'success' }
        : { text: 'Localized invalid selection', type: 'error' },
    );
    await actions.performLink();
    expect(mocks.mutateAsync).toHaveBeenLastCalledWith({ id: 'B', transactionIds: ['new-row'], confirmOverpay: false });
  });

  it('isolates a disposed accepted request from a new component with its own disclosure', async () => {
    const a = setup();
    const request = deferred();
    const running = a.actions.performLink();
    a.scope.stop();
    const b = setup();
    b.reopen();
    mocks.mutateAsync.mockRejectedValueOnce(overpay(1.25));
    await b.actions.performLink();
    const disclosure = b.actions.overpayConfirmation.value!;
    request.resolve({ linkedCount: 2 });
    await running;
    expect(a.close).not.toHaveBeenCalled();
    expect(b.close).not.toHaveBeenCalled();
    expect(b.actions.overpayConfirmation.value).toBe(disclosure);
    expect(disclosure.intent.loanId).toBe('B');
    expect(mocks.notify).toHaveBeenCalledExactlyOnceWith({ text: 'loans.linkPayments.success', type: 'success' });
    await disclosure.confirm();
    expect(mocks.mutateAsync).toHaveBeenLastCalledWith({ id: 'B', transactionIds: ['new-row'], confirmOverpay: true });
  });

  it('preserves current validation errors and the pending guard', async () => {
    const { actions, picked, close } = setup();
    isPending.value = true;
    await actions.performLink();
    expect(mocks.mutateAsync).not.toHaveBeenCalled();
    isPending.value = false;
    mocks.mutateAsync.mockRejectedValueOnce(validationError);
    await actions.performLink();
    expect(actions.overpayConfirmation.value).toBeNull();
    expect(mocks.notify).toHaveBeenCalledExactlyOnceWith({ text: 'Localized invalid selection', type: 'error' });
    expect([...picked]).toEqual(['historical', 'current']);
    expect(close).not.toHaveBeenCalled();
  });

  it('reports current retry rejection and requires a new preflight before another confirmation', async () => {
    const { actions, picked, close } = setup();
    mocks.mutateAsync.mockRejectedValueOnce(overpay());
    await actions.performLink();
    const disclosure = actions.overpayConfirmation.value!;
    mocks.mutateAsync.mockRejectedValueOnce(validationError);
    await disclosure.confirm();
    expect(mocks.notify).toHaveBeenCalledExactlyOnceWith({ text: 'Localized invalid selection', type: 'error' });
    expect(mocks.capture).not.toHaveBeenCalled();
    expect(close).not.toHaveBeenCalled();
    expect([...picked]).toEqual(['historical', 'current']);
    expect(actions.overpayConfirmation.value).toBeNull();
    await disclosure.confirm();
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(2);
    await actions.performLink();
    expect(mocks.mutateAsync).toHaveBeenLastCalledWith({
      id: 'A',
      transactionIds: ['historical', 'current'],
      confirmOverpay: false,
    });
  });

  it('fails closed on malformed disclosure and reports unexpected current errors', async () => {
    const { actions, close } = setup();
    mocks.mutateAsync.mockRejectedValueOnce(overpay(NaN));
    await actions.performLink();
    expect(actions.overpayConfirmation.value).toBeNull();
    expect(mocks.notify).toHaveBeenCalledExactlyOnceWith({ text: 'Localized overpayment', type: 'error' });
    const failure = new Error('network failed');
    mocks.mutateAsync.mockRejectedValueOnce(failure);
    await actions.performLink();
    expect(mocks.notify).toHaveBeenLastCalledWith({ text: 'loans.linkPayments.error', type: 'error' });
    expect(mocks.capture).toHaveBeenCalledExactlyOnceWith({ error: failure, context: { source: 'loanLinkPayments' } });
    expect(close).not.toHaveBeenCalled();
  });

  it('revokes on close before props update, loan switch without close, and disposal', async () => {
    const { props, actions, picked, close, scope } = setup();
    mocks.mutateAsync.mockRejectedValueOnce(overpay());
    await actions.performLink();
    const old = actions.overpayConfirmation.value!;
    close.mockImplementationOnce(() => {}); // Parent render has not propagated the close yet.
    actions.dialogSetOpen.value(false);
    await old.confirm();
    await actions.performLink();
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(1);
    props.visit++;
    picked.add('same-loan');
    mocks.mutateAsync.mockRejectedValueOnce(overpay());
    await actions.performLink();
    const prior = actions.overpayConfirmation.value!;
    props.loan = { id: 'B', currencyCode: 'IDR' };
    await prior.confirm();
    expect(actions.overpayConfirmation.value).toBeNull();
    picked.add('B-row');
    mocks.mutateAsync.mockRejectedValueOnce(overpay());
    await actions.performLink();
    const last = actions.overpayConfirmation.value!;
    scope.stop();
    await last.confirm();
    await actions.performLink();
    expect(actions.overpayConfirmation.value).toBeNull();
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(3);
  });
});
