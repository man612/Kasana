// @vitest-environment jsdom
import { getRefundsForTransaction } from '@/api/refunds';
import { loadTransactionById } from '@/api/transactions';
import type { FormattedCategory } from '@/common/types';
import {
  ACCESS_SOURCES,
  SHARE_PERMISSIONS,
  TRANSACTIONS_WRITE_SCOPES,
  type AccountModel,
  type RecordId,
  type TransactionModel,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import {
  ACCOUNTS,
  SYSTEM_CURRENCIES,
  USER,
  USER_BASE_CURRENCY,
  USER_CATEGORIES,
  buildSystemExpenseTransaction,
} from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, expect, it, vi } from 'vitest';
import { defineComponent, h, nextTick, ref, type Ref } from 'vue';
import { createI18n } from 'vue-i18n';

import TransactionEditor from './dialog-content.vue';

const ownAccount = ACCOUNTS[0]!;
const targetAccount = ACCOUNTS[1]!;
const localCategory = USER_CATEGORIES[0]!;
const ownCategory = { ...localCategory, id: 'synthetic-owner-category' as RecordId, name: 'Owner only' };
const accountMap = ref<Record<string, AccountModel>>({});
const accountsFetched = ref(false);
const sharedSuccess = ref(false);
const sharedError = ref(false);
const scopedLookup = vi.fn();
const { captureException, submit } = vi.hoisted(() => ({ captureException: vi.fn(), submit: vi.fn() }));
vi.mock('@/api/transactions', async (load) => ({
  ...(await load<typeof import('@/api/transactions')>()),
  loadTransactionById: vi.fn(),
}));
vi.mock('@/api/refunds', async (load) => ({
  ...(await load<typeof import('@/api/refunds')>()),
  getRefundsForTransaction: vi.fn(),
}));
vi.mock('@/lib/sentry', async (load) => ({
  ...(await load<typeof import('@/lib/sentry')>()),
  captureException,
}));
vi.mock('@/stores/accounts', async () => {
  const { defineStore } = await import('pinia');
  const { computed } = await import('vue');
  return {
    useAccountsStore: defineStore('editor-fixture-accounts', () => {
      const accounts = computed(() => Object.values(accountMap.value));
      return {
        accounts,
        accountsRecord: accountMap,
        isAccountsFetched: accountsFetched,
        txTargetableAccountsActiveFirst: accounts,
        txTargetableSourceAccountsActiveFirst: accounts,
        plannedTargetableAccountsActiveFirst: accounts,
      };
    }),
  };
});
vi.mock('@/stores/categories/categories', async () => {
  const { defineStore } = await import('pinia');
  return {
    useCategoriesStore: defineStore('editor-fixture-categories', () => ({
      formattedCategories: ref([localCategory]),
      categoriesMap: ref({ [localCategory.id]: localCategory }),
    })),
  };
});
vi.mock('@/stores/currencies', async () => {
  const { defineStore } = await import('pinia');
  return {
    useCurrenciesStore: defineStore('editor-fixture-currencies', () => ({
      baseCurrency: ref(USER_BASE_CURRENCY),
      currenciesMap: ref({}),
      systemCurrencies: ref(SYSTEM_CURRENCIES),
    })),
  };
});
vi.mock('@/stores/tags', async () => {
  const { defineStore } = await import('pinia');
  return {
    useTagsStore: defineStore('editor-fixture-tags', () => ({
      tags: ref([]),
      isFetched: ref(true),
      loadTags: vi.fn(),
    })),
  };
});
vi.mock('@/stores/user', async () => {
  const { defineStore } = await import('pinia');
  return { useUserStore: defineStore('editor-fixture-user', () => ({ user: ref(USER), isDemo: ref(false) })) };
});
vi.mock('@/composable/data-queries/categories', async (load) => ({
  ...(await load<typeof import('@/composable/data-queries/categories')>()),
  useAccountCategories: (input: unknown) => {
    scopedLookup(input);
    return {
      isSuccess: sharedSuccess,
      isError: sharedError,
      formatted: ref([ownCategory]),
      map: ref({ [ownCategory.id]: ownCategory }),
    };
  },
}));
vi.mock('@/composable/data-queries/user-settings', async (load) => ({
  ...(await load<typeof import('@/composable/data-queries/user-settings')>()),
  useUserSettings: () => ({ data: ref({}), isPatching: ref(false), patchAsync: vi.fn() }),
}));
vi.mock('@/composable/data-queries/portfolios', async (load) => ({
  ...(await load<typeof import('@/composable/data-queries/portfolios')>()),
  usePortfolios: () => ({ data: ref([]) }),
}));
vi.mock('@/composable/data-queries/loans', async (load) => ({
  ...(await load<typeof import('@/composable/data-queries/loans')>()),
  useLoans: () => ({ data: ref([]) }),
}));
vi.mock('@/composable/data-queries/currencies', async (load) => ({
  ...(await load<typeof import('@/composable/data-queries/currencies')>()),
  useExchangeRates: () => ({ data: ref(undefined), convert: ({ amount }: { amount: number }) => amount }),
}));
vi.mock('@/composable/use-account-dropdown-prefs', async (load) => ({
  ...(await load<typeof import('@/composable/use-account-dropdown-prefs')>()),
  useAccountDropdownPrefs: () => ({ resolveDefaultAccount: () => ownAccount }),
}));
vi.mock('@/components/notification-center', async (load) => ({
  ...(await load<typeof import('@/components/notification-center')>()),
  useNotificationCenter: () => ({
    addInfoNotification: vi.fn(),
    addErrorNotification: vi.fn(),
    addSuccessNotification: vi.fn(),
  }),
}));
vi.mock('vue-router', async (load) => ({
  ...(await load<typeof import('vue-router')>()),
  useRoute: () => ({ name: 'synthetic', path: '/fixture', params: {}, query: {} }),
}));
vi.mock('./composables/use-transaction-dialog-submission', () => ({
  useTransactionDialogSubmission: () => ({
    hasPersisted: ref(false),
    submitMutation: { isPending: ref(false) },
    submit,
    closeAfterCommit: vi.fn(),
    handOffToNextEntry: vi.fn(),
    hasHandedOffToNextEntry: () => false,
  }),
}));

const cleanup: (() => void)[] = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  accountMap.value = {};
  accountsFetched.value = false;
  sharedSuccess.value = false;
  sharedError.value = false;
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});
const row = (overrides: Partial<TransactionModel> = {}) =>
  buildSystemExpenseTransaction({
    accountId: ownAccount.id,
    amount: 123.45,
    categoryId: localCategory.id,
    ...overrides,
  });
const refunds = vi.mocked(getRefundsForTransaction);
const read = vi.mocked(loadTransactionById);

function setup(transaction: TransactionModel) {
  vi.stubGlobal(
    'matchMedia',
    vi.fn((media: string) => Object.assign(new EventTarget(), { matches: false, media })),
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, enabled: false, gcTime: 0 } } });
  const view = mount(TransactionEditor, {
    props: { transaction },
    attachTo: document.body,
    global: {
      plugins: [
        createPinia(),
        [VueQueryPlugin, { queryClient: client }],
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: { dialogs: { manageTransaction: { detailsTitle: 'Read-only detail', editTitle: 'Edit expense' } } },
          },
        }),
      ],
      stubs: {
        DialogTitle: { template: '<h2><slot /></h2>' },
        TypeSelector: true,
        DateField: true,
        PayeeSelectField: true,
        PaymentMethodDialog: true,
        AccountField: true,
        TextareaField: true,
        ResponsiveAlertDialog: true,
        DesktopOnlyTooltip: { template: '<span><slot /></span>' },
        TransactionCategorySection: defineComponent({
          props: { category: Object, categories: Array, sharedOwnerUsername: String, isFormFieldsDisabled: Boolean },
          setup: (props) => () =>
            h('div', {
              'data-test': 'category-scope',
              'data-current': props.category?.name,
              'data-options': (props.categories as FormattedCategory[]).map((item) => item.name).join('|'),
              'data-owner': props.sharedOwnerUsername,
              'data-disabled': props.isFormFieldsDisabled,
            }),
        }),
        TransactionSourceAmount: defineComponent({
          props: { amount: Number, disabled: Boolean },
          setup: (props) => () => h('input', { 'data-test': 'amount', value: props.amount, disabled: props.disabled }),
        }),
      },
    },
  });
  cleanup.push(() => {
    view.unmount();
    client.clear();
  });
  const amount = () => view.get<HTMLInputElement>('input[data-test=amount]').element;
  return { view, amount };
}

it('hydrates a local owned row only once the accounts and refund sources complete without submitting', async () => {
  accountMap.value = { [ownAccount.id]: ownAccount };
  const pending = Promise.withResolvers<Awaited<ReturnType<typeof getRefundsForTransaction>>>();
  refunds.mockReturnValue(pending.promise);
  const tx = row();
  const { view, amount } = setup(tx);
  expect(read).not.toHaveBeenCalled();
  expect(refunds).toHaveBeenCalledExactlyOnceWith({ transactionId: tx.id });
  expect(amount().disabled).toBe(true);
  expect(amount().value).toBe('');
  accountsFetched.value = true;
  await nextTick();
  expect(amount().disabled).toBe(true);
  pending.resolve([]);
  await vi.waitFor(() => expect(amount().value).toBe('123.45'));
  expect(amount().disabled).toBe(false);
  expect(view.get('[data-test=category-scope]').attributes('data-current')).toBe(localCategory.name);
  expect(view.text()).toContain('Edit expense');
  expect(submit).not.toHaveBeenCalled();
});

it.each([
  [SHARE_PERMISSIONS.read, TRANSACTIONS_WRITE_SCOPES.all, USER.id, true],
  [SHARE_PERMISSIONS.write, TRANSACTIONS_WRITE_SCOPES.own, USER.id, false],
  [SHARE_PERMISSIONS.write, TRANSACTIONS_WRITE_SCOPES.own, USER.id + 12, true],
  [SHARE_PERMISSIONS.write, TRANSACTIONS_WRITE_SCOPES.all, USER.id + 12, false],
] as const)(
  'keeps recipient categories and write scope (%s %s caller=%s)',
  async (permission, policy, creator, disabled) => {
    const account: AccountModel = {
      ...targetAccount,
      share: {
        isOwner: false,
        owner: { id: 999, username: 'synthetic-owner', avatar: null },
        permission,
        policy: { transactionsWriteScope: policy },
        accessSource: ACCESS_SOURCES.share,
      },
    };
    accountMap.value = { [ownAccount.id]: ownAccount, [account.id]: account };
    accountsFetched.value = true;
    refunds.mockResolvedValue([]);
    const tx = row({ accountId: account.id, categoryId: ownCategory.id, userId: creator });
    const { view, amount } = setup(tx);
    const context = scopedLookup.mock.calls[0]![0] as { accountId: () => string; enabled: Ref<boolean> };
    expect(context.accountId()).toBe(account.id);
    expect(context.enabled.value).toBe(true);
    await nextTick();
    expect(amount().value).toBe('');
    expect(amount().disabled).toBe(true);
    sharedSuccess.value = true;
    await vi.waitFor(() => expect(amount().value).toBe('123.45'));
    expect(amount().disabled).toBe(disabled);
    expect(view.get('[data-test=category-scope]').attributes()).toMatchObject({
      'data-current': ownCategory.name,
      'data-options': ownCategory.name,
      'data-owner': 'synthetic-owner',
    });
    expect(read).not.toHaveBeenCalled();
    expect(submit).not.toHaveBeenCalled();
  },
);

it.each([true, false, null, undefined])(
  'requires explicit lazy authorization for a tracker-only row (%s)',
  async (allowed) => {
    accountsFetched.value = true;
    refunds.mockResolvedValue([]);
    const tx = row();
    const pending = Promise.withResolvers<TransactionModel | null>();
    read.mockReturnValue(pending.promise);
    const { view, amount } = setup(tx);
    expect(read).toHaveBeenCalledExactlyOnceWith({ id: tx.id });
    expect(view.text()).toContain('Read-only detail');
    expect(amount().disabled).toBe(true);
    pending.resolve(allowed === null ? null : allowed === undefined ? tx : { ...tx, canEdit: allowed });
    await pending.promise;
    await vi.waitFor(() => expect(view.text()).toContain(allowed ? 'Edit expense' : 'Read-only detail'));
    expect(view.get('[data-test=category-scope]').attributes('data-disabled')).toBe(String(!allowed));
    expect(amount().disabled).toBe(!allowed);
    expect(submit).not.toHaveBeenCalled();
  },
);

it('keeps an unrecognized tracker-only row read-only and reports detail failures once', async () => {
  accountsFetched.value = true;
  refunds.mockResolvedValue([]);
  const tx = row();
  const pending = Promise.withResolvers<TransactionModel | null>();
  read.mockReturnValue(pending.promise);
  const { view, amount } = setup(tx);
  expect(view.text()).toContain('Read-only detail');
  expect(amount().disabled).toBe(true);

  const error = new Error('Synthetic transaction detail unavailable');
  pending.reject(error);
  await vi.waitFor(() =>
    expect(captureException).toHaveBeenCalledExactlyOnceWith({
      error,
      context: { source: 'lazyCanEditProbe', transactionId: tx.id },
    }),
  );
  expect(read).toHaveBeenCalledExactlyOnceWith({ id: tx.id });
  expect(view.text()).toContain('Read-only detail');
  expect(amount().disabled).toBe(true);
  expect(submit).not.toHaveBeenCalled();
});

it('uses the newly available local account without reissuing or waiting for the tracker-only probe', async () => {
  accountsFetched.value = true;
  refunds.mockResolvedValue([]);
  const tx = row();
  const pending = Promise.withResolvers<TransactionModel | null>();
  read.mockReturnValue(pending.promise);
  const { view, amount } = setup(tx);
  expect(view.text()).toContain('Read-only detail');
  expect(amount().disabled).toBe(true);

  accountMap.value = { [ownAccount.id]: ownAccount };
  await vi.waitFor(() => expect(view.text()).toContain('Edit expense'));
  expect(amount().value).toBe('123.45');
  expect(amount().disabled).toBe(false);

  // Local account access already became authoritative; completion of the earlier
  // unknown-account probe cannot take priority over it.
  pending.resolve({ ...tx, canEdit: false });
  await pending.promise;
  await nextTick();
  expect(read).toHaveBeenCalledExactlyOnceWith({ id: tx.id });
  expect(view.text()).toContain('Edit expense');
  expect(amount().disabled).toBe(false);
  expect(submit).not.toHaveBeenCalled();
});
