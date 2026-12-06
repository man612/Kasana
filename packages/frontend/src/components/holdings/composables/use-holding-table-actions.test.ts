import type { HoldingModel } from '@bt/shared/types/investments';
import { reactive, ref } from 'vue';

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

const makeHolding = (securityId: string, currencyCode = 'IDR'): HoldingModel => ({
  portfolioId: 'p1',
  securityId,
  quantity: '0.0000000001',
  costBasis: '1500000.0000000000',
  refCostBasis: '90.1234567890',
  currencyCode,
  excluded: false,
  security: { symbol: securityId, name: securityId } as HoldingModel['security'],
});

const setup = () => {
  const props = reactive({ portfolioId: 'p1' });
  const expansion = useHoldingRowExpansion();
  const actions = useHoldingTableActions({ props, collapseIfMatches: expansion.collapseIfMatches });
  return { props, expansion, actions };
};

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

  it('uses the current portfolio and collapses only the deleted row after success', async () => {
    const { actions, expansion, props } = setup();
    props.portfolioId = 'p2';
    expansion.toggleExpand('OTHER');
    actions.openDeleteConfirm(makeHolding('TARGET'));
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).toHaveBeenCalledExactlyOnceWith({
      portfolioId: 'p2',
      securityId: 'TARGET',
      force: true,
    });
    expect(mocks.success).toHaveBeenCalledExactlyOnceWith('portfolioDetail.holdingsTable.deleteHolding.success');
    expect(expansion.isExpanded('OTHER')).toBe(true);
    expect(actions.deleteConfirmOpen.value).toBe(false);
    expect(actions.holdingPendingDelete.value).toBeNull();
    expansion.toggleExpand('TARGET');
    actions.openDeleteConfirm(makeHolding('TARGET'));
    await actions.confirmDeleteHolding();
    expect(expansion.isExpanded('TARGET')).toBe(false);
  });

  it('reports the original error with the existing keys and context, keeps expansion and clears the dialog', async () => {
    const { actions, expansion } = setup();
    const failure = new Error('delete failed');
    mocks.mutateAsync.mockRejectedValueOnce(failure);
    expansion.toggleExpand('TARGET');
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
    expect(expansion.isExpanded('TARGET')).toBe(true);
    expect(actions.deleteConfirmOpen.value).toBe(false);
    expect(actions.holdingPendingDelete.value).toBeNull();
    actions.openDeleteConfirm(makeHolding('RETRY'));
    await actions.confirmDeleteHolding();
    expect(mocks.success).toHaveBeenCalledTimes(1);
  });

  it('blocks pending and same-tick duplicate confirmations without changing the captured target', async () => {
    const { actions, expansion } = setup();
    expansion.toggleExpand('TARGET');
    actions.openDeleteConfirm(makeHolding('TARGET'));
    isPending.value = true;
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).not.toHaveBeenCalled();
    isPending.value = false;

    let finish!: () => void;
    mocks.mutateAsync.mockReturnValueOnce(new Promise<void>((resolve) => { finish = resolve; }));
    const running = actions.confirmDeleteHolding();
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(1);
    expect(actions.holdingPendingDelete.value?.securityId).toBe('TARGET');
    expect(expansion.isExpanded('TARGET')).toBe(true);
    isPending.value = true;
    expect(actions.deleteHoldingMutation.isPending.value).toBe(true);
    await actions.confirmDeleteHolding();
    expect(mocks.mutateAsync).toHaveBeenCalledTimes(1);
    isPending.value = false;
    finish();
    await running;
    expect(mocks.success).toHaveBeenCalledTimes(1);
    expect(expansion.isExpanded('TARGET')).toBe(false);
    expect(actions.holdingPendingDelete.value).toBeNull();
  });
});
