import { deleteTransaction } from '@/api';
import { VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import { ApiErrorResponseError } from '@/js/errors';
import { API_ERROR_CODES } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';

import { useDeleteTransaction } from './use-delete-transaction';

const { addErrorNotification, notifyTrashed } = vi.hoisted(() => ({
  addErrorNotification: vi.fn(),
  notifyTrashed: vi.fn(),
}));

vi.mock('@/api', () => ({ deleteTransaction: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification }),
}));
vi.mock('@/composable/use-notify-trashed', () => ({ useNotifyTrashed: () => notifyTrashed }));
vi.mock('@/i18n', () => ({ i18n: { global: { t: (key: string) => key } } }));

const mockDelete = vi.mocked(deleteTransaction);
const cleanup: Array<() => void> = [];

const setup = () => {
  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  const onSuccess = vi.fn();
  const invalidate = vi.spyOn(queryClient, 'invalidateQueries');
  let result: ReturnType<typeof useDeleteTransaction> | undefined;
  const wrapper = mount(
    defineComponent({
      setup() {
        result = useDeleteTransaction({ onSuccess });
        return () => null;
      },
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  );
  cleanup.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  return { mutation: result!, invalidate, onSuccess };
};

describe('useDeleteTransaction', () => {
  beforeEach(() => {
    vi.resetAllMocks();
  });

  afterEach(() => {
    cleanup.splice(0).forEach((dispose) => dispose());
    vi.restoreAllMocks();
  });

  it('invalidates transaction data and announces Trash only after the API succeeds', async () => {
    const { mutation, invalidate, onSuccess } = setup();
    const pending = Promise.withResolvers<void>();
    mockDelete.mockReturnValueOnce(pending.promise);
    const submitted = mutation.mutateAsync({ transactionId: 'tx-1' });
    try {
      await vi.waitFor(() => expect(mockDelete).toHaveBeenCalledExactlyOnceWith('tx-1'));
      expect(invalidate).not.toHaveBeenCalled();
      expect(notifyTrashed).not.toHaveBeenCalled();
      expect(onSuccess).not.toHaveBeenCalled();
    } finally {
      pending.resolve();
      await submitted;
    }
    expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] });
    expect(notifyTrashed).toHaveBeenCalledExactlyOnceWith({
      text: 'common.transactions.delete.success',
      transactionIds: ['tx-1'],
    });
    expect(onSuccess).toHaveBeenCalledTimes(1);
    expect(addErrorNotification).not.toHaveBeenCalled();
  });

  it.each([
    ['server message', new ApiErrorResponseError('fallback', { code: API_ERROR_CODES.forbidden, message: 'Denied' }), 'Denied'],
    ['error message', new ApiErrorResponseError('fallback', { code: API_ERROR_CODES.forbidden }), 'fallback'],
    ['unexpected error', new Error('offline'), 'common.transactions.delete.error'],
  ] as const)('reports %s without announcing success or closing the form', async (_name, error, expected) => {
    const { mutation, invalidate, onSuccess } = setup();
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => {});
    mockDelete.mockRejectedValueOnce(error);
    await expect(mutation.mutateAsync({ transactionId: 'tx-2' })).rejects.toBe(error);
    expect(mockDelete).toHaveBeenCalledExactlyOnceWith('tx-2');
    expect(addErrorNotification).toHaveBeenCalledExactlyOnceWith(expected);
    expect(invalidate).not.toHaveBeenCalled();
    expect(notifyTrashed).not.toHaveBeenCalled();
    expect(onSuccess).not.toHaveBeenCalled();
    if (!(error instanceof ApiErrorResponseError)) expect(consoleError).toHaveBeenCalledWith(error);
  });
});
