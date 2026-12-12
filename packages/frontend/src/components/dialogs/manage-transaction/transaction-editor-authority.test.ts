// @vitest-environment jsdom
import { getRefundsForTransaction } from '@/api/refunds';
import { loadTransactionById } from '@/api/transactions';
import type { FormattedCategory } from '@/common/types';
import AccountSelectField from '@/components/fields/account-select-field.vue';
import TransactionDetailsModal from '@/components/transactions-list/transaction-details-modal.vue';
import {
  ACCESS_SOURCES,
  ACCOUNT_CATEGORIES,
  ACCOUNT_TYPES,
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
  buildSystemIncomeTransaction,
} from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { DialogContent, DialogDescription, DialogRoot } from 'reka-ui';
import { afterEach, expect, it, vi } from 'vitest';
import { defineComponent, h, nextTick, ref, shallowRef, type Ref } from 'vue';
import { createI18n } from 'vue-i18n';

import AccountField from './components/account-field.vue';
import LinkTransactionSection from './components/link-transaction-section.vue';
import TransactionDestinationAmount from './components/transaction-destination-amount.vue';
import TransferRecordsList from './components/transfer-records-list.vue';
import type { TransactionDialogSession } from './composables/transaction-dialog-close';
import TransactionEditor from './dialog-content.vue';
import { FORM_TYPES, type TransactionPrefill } from './types';

const ownAccount = ACCOUNTS[0]!;
const targetAccount = ACCOUNTS[1]!;
const localCategory = USER_CATEGORIES[0]!;
const ownCategory = { ...localCategory, id: 'synthetic-owner-category' as RecordId, name: 'Owner only' };
const accountMap = ref<Record<string, AccountModel>>({});
const accountsFetched = ref(false);
const sharedSuccess = ref(false);
const sharedError = ref(false);
const scopedLookup = vi.fn();
const { captureException, submit, deleteTransaction, openDuplicate } = vi.hoisted(() => ({
  captureException: vi.fn(),
  submit: vi.fn(),
  deleteTransaction: vi.fn(),
  openDuplicate: vi.fn(),
}));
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
vi.mock('@/components/lib/ui/dialog', async (load) => {
  const { defineComponent: mockDefineComponent, h: mockH } = await import('vue');
  const part = () =>
    mockDefineComponent(
      (_, { slots }) =>
        () =>
          mockH('div', slots.default?.()),
    );
  return {
    ...(await load<typeof import('@/components/lib/ui/dialog')>()),
    __v_isRef: false,
    Dialog: mockDefineComponent({
      props: { open: Boolean },
      emits: ['update:open'],
      setup:
        (props, { slots }) =>
        () =>
          props.open ? mockH('div', { role: 'dialog' }, slots.default?.()) : null,
    }),
    DialogContent: part(),
    DialogTitle: part(),
    DialogDescription: part(),
  };
});
vi.mock('@/components/lib/ui/drawer', async (load) => {
  const { defineComponent: mockDefineComponent, h: mockH } = await import('vue');
  const part = () =>
    mockDefineComponent(
      (_, { slots }) =>
        () =>
          mockH('div', slots.default?.()),
    );
  return {
    ...(await load<typeof import('@/components/lib/ui/drawer')>()),
    __v_isRef: false,
    Drawer: mockDefineComponent({
      props: { open: Boolean },
      emits: ['update:open'],
      setup:
        (props, { slots }) =>
        () =>
          props.open ? mockH('div', { role: 'dialog' }, slots.default?.()) : null,
    }),
    DrawerContent: part(),
    DrawerTitle: part(),
    DrawerDescription: part(),
  };
});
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
  useExchangeRates: () => ({
    data: ref(undefined),
    ratesMap: ref({}),
    convert: ({ amount }: { amount: number }) => amount,
  }),
}));
vi.mock('@/composable/use-account-dropdown-prefs', async (load) => ({
  ...(await load<typeof import('@/composable/use-account-dropdown-prefs')>()),
  useAccountDropdownPrefs: () => ({
    resolveDefaultAccount: () => ownAccount,
    showArchivedInDropdowns: ref(false),
    defaultAccountId: ref(null),
  }),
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

vi.mock('./composables/use-delete-transaction', () => ({
  useDeleteTransaction: () => ({ isPending: ref(false), mutate: deleteTransaction }),
}));
vi.mock('@/composable/global-state/create-transaction-dialog', async (load) => ({
  ...(await load<typeof import('@/composable/global-state/create-transaction-dialog')>()),
  openCreateTransactionDialog: openDuplicate,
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

function setup(
  transaction: TransactionModel | undefined,
  {
    hosted = false,
    mobile = false,
    destination = false,
    prefill,
    nativeHeading = false,
    nativeConfirmations = false,
  }: {
    hosted?: boolean;
    mobile?: boolean;
    destination?: boolean;
    prefill?: TransactionPrefill;
    nativeHeading?: boolean;
    nativeConfirmations?: boolean;
  } = {},
) {
  if (mobile) vi.stubGlobal('innerWidth', 390);
  vi.stubGlobal(
    'matchMedia',
    vi.fn((media: string) => Object.assign(new EventTarget(), { matches: false, media })),
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, enabled: false, gcTime: 0 } } });
  const selected = ref(transaction);
  const requestClose = vi.fn();
  const open = ref(false);
  const session = shallowRef<(TransactionDialogSession & { focusAmount: () => void }) | null>(null);
  const shell = defineComponent(
    () => () =>
      hosted
        ? h(
            TransactionDetailsModal,
            {
              open: open.value,
              mobile,
              session: session.value,
              transaction: selected.value,
              'onUpdate:open': (value: boolean) => (open.value = value),
            },
            {
              default: (slot: {
                transaction?: TransactionModel;
                requestClose: () => void;
                committed: () => void;
                finish: () => Promise<void>;
                deleted: () => void;
              }) =>
                h(TransactionEditor, {
                  ref: session,
                  transaction: slot.transaction,
                  onRequestClose: slot.requestClose,
                  onCommitted: slot.committed,
                  onCloseModal: slot.finish,
                  onDeleted: slot.deleted,
                }),
            },
          )
        : nativeHeading
          ? h(DialogRoot, { open: true }, () =>
              h(DialogContent, { onOpenAutoFocus: (event: Event) => event.preventDefault() }, () => [
                h(DialogDescription, {}, () => 'Synthetic editor description'),
                h(TransactionEditor, {
                  transaction: selected.value,
                  prefill,
                  ref: session,
                  onRequestClose: requestClose,
                }),
              ]),
            )
          : h(TransactionEditor, { transaction: selected.value, prefill, ref: session, onRequestClose: requestClose }),
  );
  const templatePicker = (layout: string) =>
    defineComponent({
      props: { open: Boolean },
      setup: (props) => () =>
        h('button', { type: 'button', 'data-layout': layout, 'aria-expanded': props.open }, 'Apply template'),
    });
  const view = mount(shell, {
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
            en: {
              common: { actions: { cancel: 'Cancel' } },
              kasana: {
                optionalFields: {
                  remove: 'Remove detail',
                  removeNamed: 'Remove {name}',
                  confirmTitle: 'Discard {name}?',
                  confirmDescription: 'This only removes the draft detail.',
                },
              },
              dialogs: {
                manageTransaction: {
                  detailsTitle: 'Read-only detail',
                  editTitle: 'Edit expense',
                  addTitle: 'Add transaction',
                  templates: { trigger: 'Apply template' },
                  typeSelector: { selectTransfer: 'Switch to transfer' },
                  form: {
                    closeButton: 'Close editor',
                    deleteAriaLabel: 'Delete transaction',
                    deleteButton: 'Delete',
                    deleteConfirmTitle: 'Delete this transaction?',
                    deleteConfirmDescription: 'Confirm transaction deletion.',
                    duplicateButton: 'Duplicate transaction',
                    duplicateConfirmAction: 'Use copied details',
                    duplicateConfirmTitle: 'Copy this transaction?',
                    duplicateConfirmDescription: 'Create a new draft from the current editor.',
                    externalReferenceLabel: 'External reference',
                    paymentLegs: {
                      severalAccountsPill: 'Several accounts',
                      disableConfirmAction: 'Use one account',
                      disableConfirmTitle: 'Use one account instead?',
                      disableConfirmDescription: 'Combine the eligible payment parts.',
                    },
                    destinationTypeAccount: 'Account target',
                    destinationTypePortfolio: 'Portfolio target',
                    destinationTypeLoan: 'Loan target',
                  },
                  linkSection: { linkButton: 'Choose existing destination' },
                },
              },
            },
          },
        }),
      ],
      stubs: {
        ...(nativeHeading
          ? { TemplatesDrawer: templatePicker('mobile'), TemplatesPanel: templatePicker('desktop') }
          : { DialogTitle: { template: '<h2><slot /></h2>' } }),
        TypeSelector: !destination,
        DateField: true,
        PayeeSelectField: true,
        PaymentMethodDialog: true,
        AccountField: !destination,
        CreateAccountDialog: true,
        ...(destination
          ? {
              ResponsiveDialog: defineComponent({
                props: { open: Boolean },
                emits: ['update:open'],
                setup:
                  (props, { slots, emit }) =>
                  () =>
                    h('div', [
                      h('div', { onClick: () => emit('update:open', true) }, slots.trigger?.()),
                      props.open ? h('section', { 'data-test': 'picker' }, slots.default?.()) : null,
                    ]),
              }),
              TransferRecordsList: defineComponent({
                props: ['transactionType', 'originTransactionId', 'originAmount', 'originAccountId'],
                emits: ['select'],
                template: '<div data-test="transfer-options" />',
              }),
              LinkedTransactionRow: defineComponent({
                props: ['transaction', 'disabled'],
                emits: ['remove'],
                setup:
                  (props, { emit }) =>
                  () =>
                    h(
                      'button',
                      { type: 'button', disabled: props.disabled, onClick: () => emit('remove') },
                      props.transaction.note,
                    ),
              }),
            }
          : {}),
        AttachmentsSection: true,
        TextareaField: true,
        ResponsiveAlertDialog: !nativeConfirmations,
        TransactionReadView: defineComponent({
          props: { transaction: Object, editable: Boolean },
          emits: ['edit', 'close'],
          setup:
            (props, { emit }) =>
            () =>
              h('section', { 'data-test': 'host-read', 'data-id': props.transaction?.id }, [
                props.editable ? h('button', { 'data-test': 'host-edit', onClick: () => emit('edit') }, 'Edit') : null,
                h('button', { 'data-test': 'host-close', onClick: () => emit('close') }, 'Close'),
              ]),
        }),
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
          emits: ['update:amount'],
          setup:
            (props, { emit }) =>
            () =>
              h('input', {
                'data-test': 'amount',
                value: props.amount,
                disabled: props.disabled,
                onInput: (event: Event) => {
                  if (event.target instanceof HTMLInputElement) emit('update:amount', Number(event.target.value));
                },
              }),
        }),
      },
    },
  });
  cleanup.push(() => {
    view.unmount();
    client.clear();
  });
  const amount = () => view.get<HTMLInputElement>('input[data-test=amount]').element;
  return { view, amount, open, selected, session, requestClose };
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

it.each([false, true])(
  'disposes the mounted editor when the host returns to read mode and opens another record (mobile=%s)',
  async (mobile) => {
    accountsFetched.value = true;
    refunds.mockResolvedValue([]);
    const first = row();
    const second = row({ accountId: targetAccount.id, amount: 78.9 });
    const firstProbe = Promise.withResolvers<TransactionModel | null>();
    const secondProbe = Promise.withResolvers<TransactionModel | null>();
    read
      .mockResolvedValueOnce({ ...first, canEdit: true })
      .mockReturnValueOnce(firstProbe.promise)
      .mockResolvedValueOnce({ ...second, canEdit: true })
      .mockReturnValueOnce(secondProbe.promise);
    const { view, amount, open, selected } = setup(first, { hosted: true, mobile });
    open.value = true;
    await nextTick();
    expect(view.get('[data-test=host-read]').attributes('data-id')).toBe(first.id);
    await view.get('[data-test=host-edit]').trigger('click');
    await vi.waitFor(() => expect(view.findComponent(TransactionEditor).exists()).toBe(true));
    await vi.waitFor(() => expect(read).toHaveBeenCalledTimes(2));
    expect(view.text()).toContain('Read-only detail');
    expect(amount().disabled).toBe(true);
    const firstEditor = view.getComponent(TransactionEditor).vm.$.uid;

    const closeEditor = view
      .findAll('button')
      .find((button) => button.text() === 'Close editor' || button.attributes('aria-label') === 'Close editor');
    expect(closeEditor).toBeDefined();
    await closeEditor!.trigger('click');
    expect(view.findComponent(TransactionEditor).exists()).toBe(false);
    expect(view.get('[data-test=host-read]').attributes('data-id')).toBe(first.id);
    await view.get('[data-test=host-close]').trigger('click');
    expect(open.value).toBe(false);

    selected.value = second;
    open.value = true;
    await nextTick();
    expect(view.get('[data-test=host-read]').attributes('data-id')).toBe(second.id);
    await view.get('[data-test=host-edit]').trigger('click');
    await vi.waitFor(() => expect(read).toHaveBeenCalledTimes(4));
    expect(view.getComponent(TransactionEditor).vm.$.uid).not.toBe(firstEditor);
    expect(view.text()).toContain('Read-only detail');
    expect(amount().disabled).toBe(true);

    secondProbe.resolve({ ...second, canEdit: true });
    await vi.waitFor(() => expect(view.text()).toContain('Edit expense'));
    expect(amount().value).toBe('78.9');
    expect(amount().disabled).toBe(false);
    firstProbe.resolve({ ...first, canEdit: false });
    await firstProbe.promise;
    await nextTick();
    expect(view.text()).toContain('Edit expense');
    expect(amount().disabled).toBe(false);
    expect(amount().value).toBe('78.9');
    expect(read.mock.calls.map(([request]) => request.id)).toEqual([first.id, first.id, second.id, second.id]);
    expect(submit).not.toHaveBeenCalled();
  },
);

it('keeps transfer linker arguments and the owning form stable when a pending target moves panels and clears', async () => {
  accountMap.value = { [ownAccount.id]: ownAccount, [targetAccount.id]: targetAccount };
  accountsFetched.value = true;
  refunds.mockResolvedValue([]);
  const original = row();
  const candidate = buildSystemIncomeTransaction({ accountId: targetAccount.id, note: 'Selected synthetic target' });
  const { view, amount } = setup(original, { destination: true });
  await vi.waitFor(() => expect(amount().disabled).toBe(false));
  await view.get('button[aria-label="Switch to transfer"]').trigger('click');

  const button = (text: string) => view.findAll('button').find((item) => item.text() === text)!;
  const editorUid = view.getComponent(TransactionEditor).vm.$.uid;
  const accounts = view.getComponent(AccountField).vm.$.uid;
  const initial = view.getComponent(LinkTransactionSection);
  const initialUid = initial.vm.$.uid;
  await button('Choose existing destination').trigger('click');
  expect(view.getComponent(TransferRecordsList).props()).toMatchObject({
    originTransactionId: original.id,
    originAmount: original.amount,
    originAccountId: ownAccount.id,
  });

  view.getComponent(TransferRecordsList).vm.$emit('select', candidate);
  await vi.waitFor(() => expect(view.findAllComponents(LinkTransactionSection)).toHaveLength(1));
  const pending = view.getComponent(LinkTransactionSection);
  expect(pending.vm.$.uid).not.toBe(initialUid);
  expect(pending.props('linkedTransaction')).toEqual(candidate);
  expect(pending.props()).toMatchObject({
    originTransactionId: original.id,
    originAmount: original.amount,
    originAccountId: ownAccount.id,
  });
  expect(view.getComponent(AccountField).vm.$.uid).toBe(accounts);
  expect(view.getComponent(AccountField).props('isTransactionLinking')).toBe(true);
  expect(view.getComponent(TransactionEditor).vm.$.uid).toBe(editorUid);
  expect(view.findComponent(TransactionDestinationAmount).exists()).toBe(false);
  expect(submit).not.toHaveBeenCalled();

  await button('Selected synthetic target').trigger('click');
  await vi.waitFor(() => expect(view.findAllComponents(LinkTransactionSection)).toHaveLength(1));
  const cleared = view.getComponent(LinkTransactionSection);
  expect(cleared.vm.$.uid).not.toBe(pending.vm.$.uid);
  expect(cleared.props('linkedTransaction')).toBeNull();
  expect(view.getComponent(AccountField).props('isTransactionLinking')).toBe(false);
  expect(view.findComponent(TransactionDestinationAmount).exists()).toBe(true);
  expect(button('Choose existing destination')).toBeDefined();
  expect(submit).not.toHaveBeenCalled();
});

it('keeps the exact destination amount model and focus owner in both account and cross-currency loan slots', async () => {
  const connected = { ...ownAccount, type: ACCOUNT_TYPES.monobank, currencyCode: 'USD' };
  const loan = { ...targetAccount, accountCategory: ACCOUNT_CATEGORIES.loan, currencyCode: 'EUR' };
  accountMap.value = { [ownAccount.id]: connected, [targetAccount.id]: loan };
  accountsFetched.value = true;
  refunds.mockResolvedValue([]);
  const { view, session } = setup(row(), { destination: true });
  const switcher = view.get('button[aria-label="Switch to transfer"]');
  await vi.waitFor(() => expect(switcher.attributes('disabled')).toBeUndefined());
  await switcher.trigger('click');

  const target = () => view.getComponent(TransactionDestinationAmount);
  const field = () => target().get<HTMLInputElement>('input').element;
  const accountAmount = target().vm.$.uid;
  expect(target().props('disabled')).toBe(false);
  session.value?.focusAmount();
  expect(document.activeElement).toBe(field());
  target().vm.$emit('update:amount', 72.5);
  await nextTick();
  expect(target().props('amount')).toBe(72.5);

  await view.get('button[data-value="loan"]').trigger('click');
  await vi.waitFor(() => expect(view.getComponent(AccountField).props('destinationType')).toBe('loan'));
  expect(view.findAllComponents(TransactionDestinationAmount)).toHaveLength(1);
  expect(target().vm.$.uid).not.toBe(accountAmount);
  expect(target().props('amount')).toBe(72.5);
  expect(view.getComponent(AccountField).props('loanAccounts')).toEqual([loan]);
  expect(view.getComponent(AccountField).props('toAccount')).toEqual(loan);
  session.value?.focusAmount();
  expect(document.activeElement).toBe(field());
  target().vm.$emit('update:amount', 31.5);
  await nextTick();

  await view.get('button[data-value="account"]').trigger('click');
  await vi.waitFor(() => expect(view.getComponent(AccountField).props('destinationType')).toBe('account'));
  expect(target().props('amount')).toBe(31.5);
  session.value?.focusAmount();
  expect(document.activeElement).toBe(field());
  expect(view.getComponent(AccountField).findAllComponents(AccountSelectField)).toHaveLength(2);
  expect(submit).not.toHaveBeenCalled();
});

it('keeps existing link controls absent for a writable shared-account recipient', async () => {
  const account: AccountModel = {
    ...ownAccount,
    share: {
      isOwner: false,
      owner: { id: 999, username: 'synthetic-owner', avatar: null },
      permission: SHARE_PERMISSIONS.write,
      policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.own },
      accessSource: ACCESS_SOURCES.share,
    },
  };
  accountMap.value = { [account.id]: account };
  accountsFetched.value = true;
  sharedSuccess.value = true;
  refunds.mockResolvedValue([]);
  const { view, amount } = setup(row({ userId: USER.id, categoryId: ownCategory.id }), { destination: true });
  await vi.waitFor(() => expect(amount().disabled).toBe(false));
  await view.get('button[aria-label="Switch to transfer"]').trigger('click');
  expect(view.findComponent(TransactionDestinationAmount).exists()).toBe(true);
  expect(view.findComponent(LinkTransactionSection).exists()).toBe(false);
  expect(submit).not.toHaveBeenCalled();
});

it.each([false, true])(
  'addresses the real dialog title and keeps add actions scoped to its layout (mobile=%s)',
  async (mobile) => {
    accountMap.value = { [ownAccount.id]: ownAccount, [targetAccount.id]: targetAccount };
    accountsFetched.value = true;
    const { view, amount, requestClose } = setup(undefined, {
      mobile,
      nativeHeading: true,
      destination: true,
      prefill: { type: FORM_TYPES.expense, account: ownAccount, amount: 23.45, time: new Date('2026-10-05T15:00:00Z') },
    });
    await vi.waitFor(() => expect(amount().value).toBe('23.45'));

    const dialog = view.get('[role="dialog"]');
    const heading = dialog.get<HTMLElement>('[data-transaction-heading]');
    expect(heading.element.tagName).toBe('H2');
    expect(heading.text()).toBe('Add transaction');
    expect(heading.attributes('id')).not.toBe('');
    expect(dialog.attributes('aria-labelledby')).toBe(heading.attributes('id'));
    expect(heading.attributes('tabindex')).toBe('-1');
    heading.element.focus();
    expect(document.activeElement).toBe(heading.element);

    const templates = '[data-testid=transaction-templates-control]';
    const control = dialog.get(templates);
    expect(control.get('button').text()).toBe('Apply template');
    expect(control.get('button').attributes('data-layout')).toBe(mobile ? 'mobile' : 'desktop');
    expect(control.get('button').attributes('aria-expanded')).toBe('false');
    expect(control.attributes('inert')).toBe('false');
    expect(control.attributes('aria-hidden')).toBeUndefined();

    const header = heading.element.parentElement!.parentElement!;
    const close = [...header.querySelectorAll('button')].find(
      (button) => button.textContent?.trim() === 'Close editor',
    );
    expect(Boolean(close)).toBe(!mobile);
    if (close) {
      close.click();
      expect(requestClose).toHaveBeenCalledTimes(1);
      expect(view.getComponent(TransactionEditor).emitted('close-modal')).toBeUndefined();
    }

    await heading.trigger('keydown', { altKey: true, code: 'KeyT' });
    expect(control.get('button').attributes('aria-expanded')).toBe('true');
    await dialog.get('button[aria-label="Switch to transfer"]').trigger('click');
    await nextTick();
    expect(dialog.get(templates).element).toBe(control.element);
    expect(control.attributes('inert')).toBe('true');
    expect(control.get('button').attributes('aria-expanded')).toBe('false');
    expect(control.attributes('aria-hidden')).toBe('true');
    expect(heading.text()).toBe('Add transaction');
    expect(submit).not.toHaveBeenCalled();
  },
);

it.each([false, true])(
  'keeps a read-only title accessible and routes header close to the owning host (mobile=%s)',
  async (mobile) => {
    accountMap.value = {};
    accountsFetched.value = true;
    const pending = Promise.withResolvers<TransactionModel>();
    read.mockReturnValue(pending.promise);
    refunds.mockResolvedValue([]);
    const { view, requestClose } = setup(row(), { mobile, nativeHeading: true });
    await vi.waitFor(() => expect(read).toHaveBeenCalledTimes(1));

    const dialog = view.get('[role="dialog"]');
    const heading = dialog.get<HTMLElement>('[data-transaction-heading]');
    expect(dialog.attributes('aria-labelledby')).toBe(heading.attributes('id'));
    expect(heading.text()).toBe('Read-only detail');
    expect(dialog.find('[data-testid=transaction-templates-control]').exists()).toBe(false);

    const header = heading.element.parentElement!.parentElement!;
    const close = header.querySelector('button')!;
    expect(close.type).toBe('button');
    if (mobile) expect(close.getAttribute('aria-label')).toBe('Close editor');
    else expect(close.textContent?.trim()).toBe('Close editor');
    close.focus();
    expect(document.activeElement).toBe(close);
    close.click();
    expect(requestClose).toHaveBeenCalledTimes(1);
    expect(view.getComponent(TransactionEditor).emitted('close-modal')).toBeUndefined();
    expect(submit).not.toHaveBeenCalled();
  },
);

function visibleConfirmation() {
  const matches = document.body.querySelectorAll<HTMLElement>('[role="alertdialog"][data-state="open"]');
  expect(matches).toHaveLength(1);
  return matches[0]!;
}

function confirmationButton(dialog: HTMLElement, label: string) {
  const button = [...dialog.querySelectorAll('button')].find((candidate) => candidate.textContent?.trim() === label);
  expect(button).toBeDefined();
  return button!;
}

function expectConfirmationCopy(dialog: HTMLElement, title: string, description: string) {
  const titleId = dialog.getAttribute('aria-labelledby');
  const descriptionId = dialog.getAttribute('aria-describedby');
  expect(titleId).toBeTruthy();
  expect(descriptionId).toBeTruthy();
  expect(document.getElementById(titleId!)?.textContent?.trim()).toBe(title);
  expect(document.getElementById(descriptionId!)?.textContent?.trim()).toBe(description);
}

it('keeps actual delete and duplicate confirmation distinct through cancel, keyboard and exact command intents', async () => {
  accountMap.value = { [ownAccount.id]: ownAccount };
  accountsFetched.value = true;
  refunds.mockResolvedValue([]);
  const transaction = row({ note: 'Refactor fixture only' });
  const { view, amount } = setup(transaction, { nativeHeading: true, nativeConfirmations: true });
  await vi.waitFor(() => expect(amount().value).toBe('123.45'));
  const deleteOpener = view.get<HTMLButtonElement>('button[aria-label="Delete transaction"]');
  deleteOpener.element.focus();
  await deleteOpener.trigger('click');
  const deleteDialog = visibleConfirmation();
  expectConfirmationCopy(deleteDialog, 'Delete this transaction?', 'Confirm transaction deletion.');
  const cancel = confirmationButton(deleteDialog, 'Cancel');
  await vi.waitFor(() => expect(document.activeElement).toBe(cancel));
  cancel.click();
  await vi.waitFor(() => expect(document.body.querySelector('[role="alertdialog"][data-state="open"]')).toBeNull());
  expect(deleteTransaction).not.toHaveBeenCalled();

  const duplicateKey = new KeyboardEvent('keydown', { code: 'KeyD', ctrlKey: true, bubbles: true, cancelable: true });
  document.dispatchEvent(duplicateKey);
  await nextTick();
  const duplicateDialog = visibleConfirmation();
  expect(duplicateKey.defaultPrevented).toBe(true);
  expectConfirmationCopy(duplicateDialog, 'Copy this transaction?', 'Create a new draft from the current editor.');
  confirmationButton(duplicateDialog, 'Cancel').click();
  await vi.waitFor(() => expect(document.body.querySelector('[role="alertdialog"][data-state="open"]')).toBeNull());
  expect(openDuplicate).not.toHaveBeenCalled();

  await view.get('button[aria-label="Duplicate transaction"]').trigger('click');
  confirmationButton(visibleConfirmation(), 'Use copied details').click();
  await vi.waitFor(() =>
    expect(openDuplicate).toHaveBeenCalledExactlyOnceWith({
      prefill: expect.objectContaining({ note: 'Refactor fixture only', amount: 123.45 }),
    }),
  );
  expect(deleteTransaction).not.toHaveBeenCalled();
  expect(submit).not.toHaveBeenCalled();

  await deleteOpener.trigger('click');
  confirmationButton(visibleConfirmation(), 'Delete').click();
  await vi.waitFor(() => expect(deleteTransaction).toHaveBeenCalledExactlyOnceWith({ transactionId: transaction.id }));
  expect(openDuplicate).toHaveBeenCalledTimes(1);
});

it('cancels optional value removal without data loss and clears it only after explicit confirmation', async () => {
  accountMap.value = { [ownAccount.id]: ownAccount };
  accountsFetched.value = true;
  refunds.mockResolvedValue([]);
  const { view, amount } = setup(row({ externalReference: 'Preserve exact draft' }), {
    nativeHeading: true,
    nativeConfirmations: true,
  });
  await vi.waitFor(() => expect(amount().value).toBe('123.45'));
  const rowSelector = '[data-optional-field="externalReference"]';
  const getReference = () => view.get<HTMLInputElement>(`${rowSelector} input`);
  const getRemove = () => view.get<HTMLButtonElement>(`${rowSelector} button[aria-label="Remove External reference"]`);
  expect(getReference().element.value).toBe('Preserve exact draft');
  await getRemove().trigger('click');
  const dialog = visibleConfirmation();
  expectConfirmationCopy(dialog, 'Discard External reference?', 'This only removes the draft detail.');
  confirmationButton(dialog, 'Cancel').click();
  await vi.waitFor(() => expect(document.body.querySelector('[role="alertdialog"][data-state="open"]')).toBeNull());
  expect(getReference().element.value).toBe('Preserve exact draft');
  await getRemove().trigger('click');
  confirmationButton(visibleConfirmation(), 'Remove detail').click();
  await vi.waitFor(() => expect(view.find(rowSelector).exists()).toBe(false));
  expect(deleteTransaction).not.toHaveBeenCalled();
  expect(openDuplicate).not.toHaveBeenCalled();
  expect(submit).not.toHaveBeenCalled();
});

it('keeps the multi-account editor intact on cancel and combines eligible amounts only after confirm', async () => {
  const sameCurrencyAccount = { ...targetAccount, currencyCode: ownAccount.currencyCode };
  accountMap.value = { [ownAccount.id]: ownAccount, [sameCurrencyAccount.id]: sameCurrencyAccount };
  accountsFetched.value = true;
  const { view, amount } = setup(undefined, {
    nativeHeading: true,
    nativeConfirmations: true,
    prefill: {
      type: FORM_TYPES.expense,
      account: ownAccount,
      amount: 3.4,
      time: new Date('2026-10-05T15:00:00Z'),
      paymentLegs: [{ account: sameCurrencyAccount, amount: 2.05 }],
    },
  });
  const pill = () => view.get('button[data-test="multi-account-toggle"]');
  await vi.waitFor(() => expect(pill().attributes('aria-pressed')).toBe('true'));
  expect(amount().value).toBe('5.45');
  await pill().trigger('click');
  const dialog = visibleConfirmation();
  expectConfirmationCopy(dialog, 'Use one account instead?', 'Combine the eligible payment parts.');
  confirmationButton(dialog, 'Cancel').click();
  await vi.waitFor(() => expect(document.body.querySelector('[role="alertdialog"][data-state="open"]')).toBeNull());
  expect(pill().attributes('aria-pressed')).toBe('true');

  await pill().trigger('click');
  confirmationButton(visibleConfirmation(), 'Use one account').click();
  await vi.waitFor(() => expect(pill().attributes('aria-pressed')).toBe('false'));
  expect(amount().value).toBe('5.45');
  expect(openDuplicate).not.toHaveBeenCalled();
  expect(deleteTransaction).not.toHaveBeenCalled();
  expect(submit).not.toHaveBeenCalled();
});

it('starts a clean creation draft after hydration and keeps a user change dirty across a type switch', async () => {
  accountMap.value = { [ownAccount.id]: ownAccount };
  const { view, amount, session } = setup(undefined, { destination: true });
  const expense = () =>
    view.get<HTMLButtonElement>('button[aria-label="dialogs.manageTransaction.typeSelector.selectExpense"]');
  const income = () =>
    view.get<HTMLButtonElement>('button[aria-label="dialogs.manageTransaction.typeSelector.selectIncome"]');
  expect(expense().attributes('aria-pressed')).toBe('true');
  expect(income().element.disabled).toBe(true);
  expect(session.value?.hasUnsavedChanges()).toBe(false);

  accountsFetched.value = true;
  await vi.waitFor(() => expect(income().element.disabled).toBe(false));
  expect(amount().disabled).toBe(false);
  expect(session.value?.hasUnsavedChanges()).toBe(false);
  await income().trigger('click');
  await nextTick();
  expect(income().attributes('aria-pressed')).toBe('true');
  expect(session.value?.hasUnsavedChanges()).toBe(false);

  await view.get<HTMLInputElement>('input[data-test=amount]').setValue('0');
  expect(session.value?.hasUnsavedChanges()).toBe(true);
  await expense().trigger('click');
  await nextTick();
  expect(expense().attributes('aria-pressed')).toBe('true');
  expect(amount().value).toBe('0');
  expect(session.value?.hasUnsavedChanges()).toBe(true);
  expect(submit).not.toHaveBeenCalled();
  expect(read).not.toHaveBeenCalled();
});
