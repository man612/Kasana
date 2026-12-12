import type { HoldingModel } from '@bt/shared/types/investments';
import { type EffectScope, effectScope, reactive, ref } from 'vue';

import { useHoldingRowExpansion } from './use-holding-row-expansion';
import { useHoldingTableActions } from './use-holding-table-actions';

const mocks = vi.hoisted(() => ({
  mutateAsync: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
  capture: vi.fn(),
  formatError: vi.fn(),
}));
const isPending = ref(false);

vi.mock('@/composable/data-queries/holdings', () => ({
  useDeleteHolding: () => ({ mutateAsync: mocks.mutateAsync, isPending }),
}));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({
    addSuccessNotification: mocks.success,
    addErrorNotification: mocks.error,
  }),
}));
vi.mock('@/js/errors', () => ({ getApiErrorMessage: mocks.formatError }));
vi.mock('@/lib/sentry', () => ({ captureException: mocks.capture }));
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key: string) => key }) }));

const makeHolding = (securityId: string, currencyCode = 'IDR', portfolioId = 'p1'): HoldingModel => ({
  portfolioId,
  securityId,
  quantity: '0.0000000001',
  costBasis: '1500000.0000000000',
  refCostBasis: '90.1234567890',
  currencyCode,
  excluded: false,
  security: { symbol: securityId, name: securityId } as HoldingModel['security'],
});

const scopes: EffectScope[] = [];
const setup = () => {
  const scope = effectScope();
  scopes.push(scope);
  return scope.run(() => {
    const props = reactive({ portfolioId: 'p1' });
    const expansion = useHoldingRowExpansion({ panelIdPrefix: 'synthetic-form' });
    const actions = useHoldingTableActions({ props, collapseIfMatches: expansion.collapseIfMatches });
    return { props, expansion, actions, scope };
  })!;
};

afterEach(() => {
  scopes.splice(0).forEach((scope) => scope.stop());
});

beforeEach(() => {
  vi.resetAllMocks();
  isPending.value = false;
  mocks.mutateAsync.mockResolvedValue(undefined);
  mocks.formatError.mockReturnValue('localized failure');
});

describe('holdings table action ownership', () => {
  it('starts closed with no target, selects the current row on each open and supports no preselection', () => {
    const { actions } = setup();
    expect(actions.isTransactionModalOpen.value).toBe(false);
    expect(actions.selectedHolding.value).toBeNull();
    expect(actions.deleteConfirmOpen.value).toBe(false);
    expect(actions.holdingPendingDelete.value).toBeNull();
    const idr = makeHolding('BBCA');
    const usd = makeHolding('USD', 'USD');
    const before = JSON.stringify([idr, usd]);
    actions.openTransactionModal(idr);
    expect(actions.isTransactionModalOpen.value).toBe(true);
    expect(actions.selectedHolding.value).toEqual(idr);
    actions.isTransactionModalOpen.value = false;
    actions.openTransactionModal(usd);
    expect(actions.selectedHolding.value).toEqual(usd);
    actions.openTransactionModal();
    expect(actions.selectedHolding.value).toBeNull();
    expect(JSON.stringify([idr, usd])).toBe(before);
  });

  it('does nothing without a pending deletion and replaces a dismissed target on the next open', async () => {
    const { actions } = setup();
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).not.toHaveBeenCalled();
    actions.openDeleteConfirm(makeHolding('FIRST'));
    actions.deleteConfirmOpen.value = false;
    actions.openDeleteConfirm(makeHolding('SECOND'));
    expect(actions.holdingPendingDelete.value?.securityId).toBe('SECOND');
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).toHaveBeenCalledExactlyOnceWith({
      portfolioId: 'p1',
      securityId: 'SECOND',
      force: true,
    });
  });

  it('uses the opened portfolio and collapses only the deleted row after success', async () => {
    const { actions, expansion, props } = setup();
    props.portfolioId = 'p2';
    expansion.togglePanel('OTHER');
    actions.openDeleteConfirm(makeHolding('TARGET', 'IDR', 'p2'));
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).toHaveBeenCalledExactlyOnceWith({
      portfolioId: 'p2',
      securityId: 'TARGET',
      force: true,
    });
    expect(mocks.success).toHaveBeenCalledExactlyOnceWith('portfolioDetail.holdingsTable.deleteHolding.success');
    expect(expansion.panelFor('OTHER').expanded).toBe(true);
    expect(actions.deleteConfirmOpen.value).toBe(false);
    expect(actions.holdingPendingDelete.value).toBeNull();
    expansion.togglePanel('TARGET');
    actions.openDeleteConfirm(makeHolding('TARGET', 'IDR', 'p2'));
    await actions.confirmDeleteHolding();
    expect(expansion.panelFor('TARGET').expanded).toBe(false);
  });

  it('reports the original error with the existing keys and context, keeps expansion and clears the dialog', async () => {
    const { actions, expansion } = setup();
    const failure = new Error('delete failed');
    mocks.mutateAsync.mockRejectedValueOnce(failure);
    expansion.togglePanel('TARGET');
    actions.openDeleteConfirm(makeHolding('TARGET'));
    await actions.confirmDeleteHolding();
    expect(mocks.formatError).toHaveBeenCalledExactlyOnceWith({
      e: failure,
      t: expect.any(Function),
      conflictKey: 'portfolioDetail.holdingsTable.deleteHolding.error',
      fallbackKey: 'portfolioDetail.holdingsTable.deleteHolding.error',
    });
    expect(mocks.error).toHaveBeenCalledExactlyOnceWith('localized failure');
    expect(mocks.capture).toHaveBeenCalledExactlyOnceWith({
      error: failure,
      context: { source: 'confirmDeleteHolding', portfolioId: 'p1', securityId: 'TARGET' },
    });
    expect(mocks.success).not.toHaveBeenCalled();
    expect(expansion.panelFor('TARGET').expanded).toBe(true);
    expect(actions.deleteConfirmOpen.value).toBe(false);
    expect(actions.holdingPendingDelete.value).toBeNull();
    actions.openDeleteConfirm(makeHolding('RETRY'));
    await actions.confirmDeleteHolding();
    expect(mocks.success).toHaveBeenCalledTimes(1);
  });

  it('blocks pending and same-tick duplicate confirmations without changing the captured target', async () => {
    const { actions, expansion } = setup();
    expansion.togglePanel('TARGET');
    actions.openDeleteConfirm(makeHolding('TARGET'));
    isPending.value = true;
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).not.toHaveBeenCalled();
    isPending.value = false;

    let finish!: () => void;
    mocks.mutateAsync.mockReturnValueOnce(
      new Promise<void>((resolve) => {
        finish = resolve;
      }),
    );
    const running = actions.confirmDeleteHolding();
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(1);
    expect(actions.holdingPendingDelete.value?.securityId).toBe('TARGET');
    expect(expansion.panelFor('TARGET').expanded).toBe(true);
    isPending.value = true;
    expect(actions.deleteHoldingMutation.isPending.value).toBe(true);
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(1);
    isPending.value = false;
    finish();
    await running;
    expect(mocks.success).toHaveBeenCalledTimes(1);
    expect(expansion.panelFor('TARGET').expanded).toBe(false);
    expect(actions.holdingPendingDelete.value).toBeNull();
  });

  it('revokes a dismissed or route-stale delete intent, even with a shared security ID', async () => {
    const { actions, props } = setup();
    const a = makeHolding('SHARED');
    const b = makeHolding('SHARED', 'IDR', 'p2');
    actions.openDeleteConfirm(a);
    const dismissed = actions.deleteIntent.value!;
    dismissed.setOpen(false);
    await dismissed.confirm();
    expect(mocks.mutateAsync).not.toHaveBeenCalled();

    actions.openDeleteConfirm(a);
    const old = actions.deleteIntent.value!;
    props.portfolioId = 'p2';
    expect(actions.deleteConfirmOpen.value).toBe(false);
    expect(actions.holdingPendingDelete.value).toBeNull();
    await actions.confirmDeleteHolding();
    actions.openDeleteConfirm(a); // A retained/stale row must not acquire B's portfolio.
    expect(actions.deleteIntent.value).toBeNull();
    actions.openDeleteConfirm(b);
    old.setOpen(false);
    await old.confirm();
    expect(mocks.mutateAsync).not.toHaveBeenCalled();
    expect(actions.deleteConfirmOpen.value).toBe(true);
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).toHaveBeenCalledExactlyOnceWith({ portfolioId: 'p2', securityId: 'SHARED', force: true });
  });

  it.each(['success', 'error'] as const)(
    'isolates an accepted delete after a portfolio change (%s)',
    async (outcome) => {
      const { actions, props, expansion } = setup();
      const a = makeHolding('SHARED');
      const b = makeHolding('SHARED', 'IDR', 'p2');
      const failure = new Error('old request failed');
      let finish!: () => void;
      let reject!: (error: Error) => void;
      mocks.mutateAsync.mockReturnValueOnce(
        new Promise<void>((resolve, fail) => {
          finish = resolve;
          reject = fail;
        }),
      );
      actions.openDeleteConfirm(a);
      const running = actions.confirmDeleteHolding();
      props.portfolioId = 'p2';
      expansion.togglePanel('SHARED');
      actions.openDeleteConfirm(b);
      actions.openTransactionModal(b);
      const newerDelete = actions.deleteIntent.value;
      const newerTransaction = actions.transactionIntent.value;
      await actions.confirmDeleteHolding(); // Existing single-flight guard still applies.
      expect(mocks.mutateAsync).toHaveBeenCalledExactlyOnceWith({
        portfolioId: 'p1',
        securityId: 'SHARED',
        force: true,
      });
      if (outcome === 'success') {
        finish();
      } else {
        reject(failure);
      }
      await running;
      expect(actions.deleteIntent.value).toBe(newerDelete);
      expect(actions.deleteConfirmOpen.value).toBe(true);
      expect(actions.transactionIntent.value).toBe(newerTransaction);
      expect(actions.isTransactionModalOpen.value).toBe(true);
      expect(expansion.panelFor('SHARED').expanded).toBe(true);
      if (outcome === 'error') {
        expect(mocks.error).toHaveBeenCalledExactlyOnceWith('localized failure');
        expect(mocks.capture).toHaveBeenCalledExactlyOnceWith({
          error: failure,
          context: { source: 'confirmDeleteHolding', portfolioId: 'p1', securityId: 'SHARED' },
        });
      } else {
        expect(mocks.success).toHaveBeenCalledExactlyOnceWith('portfolioDetail.holdingsTable.deleteHolding.success');
      }
      await actions.confirmDeleteHolding();
      expect(mocks.mutateAsync).toHaveBeenLastCalledWith({ portfolioId: 'p2', securityId: 'SHARED', force: true });
      expect(expansion.panelFor('SHARED').expanded).toBe(false);
    },
  );

  it('does not collapse a new visit to the original portfolio after an accepted delete', async () => {
    const { actions, props, expansion } = setup();
    let finish!: () => void;
    mocks.mutateAsync.mockReturnValueOnce(
      new Promise<void>((resolve) => {
        finish = resolve;
      }),
    );
    actions.openDeleteConfirm(makeHolding('SHARED'));
    const running = actions.confirmDeleteHolding();
    props.portfolioId = 'p2';
    props.portfolioId = 'p1';
    expansion.togglePanel('SHARED');
    actions.openDeleteConfirm(makeHolding('SHARED'));
    finish();
    await running;
    expect(expansion.panelFor('SHARED').expanded).toBe(true);
    expect(actions.deleteConfirmOpen.value).toBe(true);
  });

  it('binds a transaction form to its opened portfolio and security, including nullable selection', () => {
    const { actions, props } = setup();
    const a = makeHolding('SHARED');
    const b = makeHolding('SHARED', 'IDR', 'p2');
    actions.openTransactionModal(a);
    const old = actions.transactionIntent.value!;
    const oldKey = actions.transactionDialogKey.value;
    expect(old).toMatchObject({ portfolioId: 'p1', securityId: 'SHARED', holding: a });
    props.portfolioId = 'p2';
    expect(actions.transactionIntent.value).toBeNull();
    expect(actions.selectedHolding.value).toBeNull();
    expect(actions.isTransactionModalOpen.value).toBe(false);
    actions.openTransactionModal(a);
    expect(actions.transactionIntent.value).toBeNull();
    actions.openTransactionModal(b);
    const current = actions.transactionIntent.value!;
    expect(current).toMatchObject({ portfolioId: 'p2', securityId: 'SHARED', holding: b });
    expect(actions.transactionDialogKey.value).not.toBe(oldKey);
    expect(old.portfolioId).toBe('p1');
    old.close(); // The old form's asynchronous success/cancel handler.
    old.setOpen(false); // The old dialog's delayed update:open handler.
    expect(actions.transactionIntent.value).toBe(current);
    expect(actions.isTransactionModalOpen.value).toBe(true);
    current.close();
    expect(actions.isTransactionModalOpen.value).toBe(false);
    actions.openTransactionModal();
    expect(actions.transactionIntent.value).toMatchObject({ portfolioId: 'p2', securityId: undefined, holding: null });
    current.close();
    expect(actions.isTransactionModalOpen.value).toBe(true);
  });

  it('revokes intents on disposal and never collapses after an accepted mutation outlives the scope', async () => {
    const { actions, expansion, scope } = setup();
    let finish!: () => void;
    mocks.mutateAsync.mockReturnValueOnce(
      new Promise<void>((resolve) => {
        finish = resolve;
      }),
    );
    actions.openTransactionModal(makeHolding('SHARED'));
    const oldForm = actions.transactionIntent.value!;
    actions.openDeleteConfirm(makeHolding('SHARED'));
    const oldDelete = actions.deleteIntent.value!;
    expansion.togglePanel('SHARED');
    const running = actions.confirmDeleteHolding();
    scope.stop();
    expect(actions.transactionIntent.value).toBeNull();
    expect(actions.deleteIntent.value).toBeNull();
    expect(actions.isTransactionModalOpen.value).toBe(false);
    expect(actions.deleteConfirmOpen.value).toBe(false);
    oldForm.setOpen(true);
    oldDelete.setOpen(true);
    await oldDelete.confirm();
    actions.openDeleteConfirm(makeHolding('SHARED'));
    actions.openTransactionModal();
    finish();
    await running;
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(1);
    expect(mocks.success).toHaveBeenCalledTimes(1);
    expect(expansion.panelFor('SHARED').expanded).toBe(true);
    expect(actions.deleteIntent.value).toBeNull();
    expect(actions.transactionIntent.value).toBeNull();
  });

  it('revokes an unsubmitted confirmation on disposal without accepting any mutation', async () => {
    const { actions, scope } = setup();
    actions.openDeleteConfirm(makeHolding('SHARED'));
    const old = actions.deleteIntent.value!;
    scope.stop();
    await old.confirm();
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).not.toHaveBeenCalled();
    expect(actions.deleteIntent.value).toBeNull();
    expect(actions.deleteConfirmOpen.value).toBe(false);
  });
});
