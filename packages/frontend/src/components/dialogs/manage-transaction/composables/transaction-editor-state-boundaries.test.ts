// @vitest-environment jsdom
import { VERBOSE_PAYMENT_TYPES } from '@/common/const';
import { ROUTES_NAMES } from '@/routes/constants';
import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_TYPES,
  PAYMENT_TYPES,
  type AccountModel,
  type RecordId,
  type TransactionModel,
} from '@bt/shared/types';
import { ACCOUNTS, USER_CATEGORIES, buildSystemExpenseTransaction, buildSystemIncomeTransaction } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { computed, defineComponent, effectScope, nextTick, ref } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import type { TransferDestinationType } from './transfer-form';
import { useTransactionAutoDefaults } from './use-transaction-auto-defaults';
import { useTransactionFormHydration } from './use-transaction-form-hydration';
import { useTransactionPlanning } from './use-transaction-planning';
import { useTransactionTransferTransitions } from './use-transaction-transfer-transitions';

const fixtures = vi.hoisted(() => ({ resolveDefaultAccount: vi.fn() }));
vi.mock('@/composable/use-account-dropdown-prefs', () => ({
  useAccountDropdownPrefs: () => ({ resolveDefaultAccount: fixtures.resolveDefaultAccount }),
}));

const current = ACCOUNTS[2]!;
const target = ACCOUNTS[3]!;
const account = { ...current, currencyCode: 'IDR', defaultPaymentType: PAYMENT_TYPES.cash };
const other = { ...target, currencyCode: 'IDR' };
const foreign = { ...target, currencyCode: 'USD' };
const loan = { ...target, accountCategory: ACCOUNT_CATEGORIES.loan };
const connected = { ...account, type: ACCOUNT_TYPES.monobank };
const category = USER_CATEGORIES[0]!;
const t0 = new Date('2030-01-02T03:04:05Z');
const t = ((key: string) => key) as Parameters<typeof useTransactionPlanning>[0]['t'];
const paymentType = VERBOSE_PAYMENT_TYPES.find((item) => item.value === PAYMENT_TYPES.creditCard)!;
const draft = (overrides: Partial<UI_FORM_STRUCT> = {}): UI_FORM_STRUCT => ({
  amount: null,
  account: null,
  category: null,
  time: t0,
  paymentType: null,
  type: FORM_TYPES.expense,
  refundedByTxs: undefined,
  refundsTx: undefined,
  ...overrides,
});
const cleanup: Array<() => void> = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});

const inScope = <T>(f: () => T) => {
  const scope = effectScope();
  cleanup.push(() => scope.stop());
  return scope.run(f)!;
};

function hydration(overrides: Partial<Parameters<typeof useTransactionFormHydration>[0]> = {}) {
  const state: Parameters<typeof useTransactionFormHydration>[0] = {
    form: ref(draft()),
    transaction: ref(undefined),
    oppositeTransaction: ref(undefined),
    hasPrepopulated: ref(false),
    isAccountsFetched: ref(false),
    isInitialRefundsDataLoaded: ref(false),
    isCategoriesReady: ref(false),
    txTargetableSourceAccountsActiveFirst: ref([other, account]),
    route: { name: ROUTES_NAMES.account, params: { id: account.id } },
    defaultPaymentType: ref(paymentType),
    applyCategoryTags: vi.fn(),
    accountsRecord: ref({ [account.id]: account, [other.id]: other }),
    effectiveCategoriesMap: ref({ [category.id]: category }),
    effectiveFormattedCategories: ref([category]),
    systemCurrencies: ref([]),
    initialRefundsFormSlice: ref({ refundsTx: undefined, refundedByTxs: undefined }),
    transferDestinationType: ref('account'),
    onHydratedTransferPair: vi.fn(),
    ...overrides,
  };
  fixtures.resolveDefaultAccount.mockReturnValue(other);
  const vm = mount(
    defineComponent({
      setup() {
        useTransactionFormHydration(state);
        return () => null;
      },
    }),
  );
  cleanup.push(() => vm.unmount());
  return state;
}

describe('dialog hydration', () => {
  it('uses the route account and its payment default after both prerequisites, without rehydrating user edits', async () => {
    const isAccountsFetched = ref(false);
    const isInitialRefundsDataLoaded = ref(false);
    const v = hydration({ isAccountsFetched, isInitialRefundsDataLoaded });
    isInitialRefundsDataLoaded.value = true;
    await nextTick();
    expect(v.hasPrepopulated.value).toBe(false);
    isAccountsFetched.value = true;
    await nextTick();
    expect(v.form.value.account?.id).toBe(account.id);
    expect(v.form.value.paymentType?.value).toBe(PAYMENT_TYPES.cash);
    expect(v.form.value.paymentTypeUserTouched).toBe(false);
    expect(v.applyCategoryTags).toHaveBeenCalledExactlyOnceWith({ category: null });
    expect(fixtures.resolveDefaultAccount).not.toHaveBeenCalled();
    v.form.value.amount = 4200;
    isAccountsFetched.value = false;
    await nextTick();
    isAccountsFetched.value = true;
    await nextTick();
    expect(v.form.value.amount).toBe(4200);
    expect(v.applyCategoryTags).toHaveBeenCalledTimes(1);
  });
  it('honors prefill category, favorite fallback ordering and explicit payment choice', () => {
    const v = hydration({
      route: { name: undefined, params: {} },
      isAccountsFetched: ref(true),
      isInitialRefundsDataLoaded: ref(true),
      initialPrefill: {
        type: FORM_TYPES.expense,
        account,
        amount: 800,
        time: t0,
        paymentType,
        category,
        tagIds: ['saved-tag'],
      },
    });
    expect(fixtures.resolveDefaultAccount).toHaveBeenCalledWith({ accounts: [other, account] });
    expect(v.form.value.account?.id).toBe(account.id);
    expect(v.form.value.paymentType?.value).toBe(paymentType.value);
    expect(v.form.value.paymentTypeUserTouched).toBe(true);
    expect(v.form.value.categoryUserTouched).toBe(true);
    expect(v.form.value.tagIds).toEqual(['saved-tag']);
    expect(v.applyCategoryTags).not.toHaveBeenCalled();
  });
  it('waits for scoped categories and applies the saved refund slice before draft readiness', async () => {
    const isCategoriesReady = ref(false);
    const isInitialRefundsDataLoaded = ref(false);
    const saved = buildSystemExpenseTransaction({ accountId: account.id, categoryId: category.id, amount: 4100 });
    const refund = buildSystemIncomeTransaction();
    const v = hydration({
      transaction: ref(saved),
      isAccountsFetched: ref(true),
      isCategoriesReady,
      isInitialRefundsDataLoaded,
      initialRefundsFormSlice: ref({ refundsTx: undefined, refundedByTxs: [{ transaction: refund, amount: 1000 }] }),
    });
    isInitialRefundsDataLoaded.value = true;
    await nextTick();
    expect(v.hasPrepopulated.value).toBe(false);
    expect(v.form.value.refundedByTxs).toBeUndefined();
    isCategoriesReady.value = true;
    await nextTick();
    expect(v.hasPrepopulated.value).toBe(true);
    expect(v.form.value.amount).toBe(4100);
    expect(v.form.value.refundedByTxs?.map((x) => [x.transaction.id, x.amount])).toEqual([[refund.id, 1000]]);
    expect(v.onHydratedTransferPair).toHaveBeenCalledTimes(1);
  });
});

describe('transfer watcher order', () => {
  function setup(overrides: Partial<UI_FORM_STRUCT> = {}, source?: TransactionModel, opposite?: TransactionModel) {
    const form = ref(draft({ account, type: FORM_TYPES.transfer, amount: 3750, ...overrides }));
    const transferDestinationType = ref<TransferDestinationType>('account');
    const currentTxType = computed(() => form.value.type);
    const linkedTransaction = ref<TransactionModel | null>(null);
    inScope(() =>
      useTransactionTransferTransitions({
        form,
        transaction: ref(source),
        oppositeTransaction: ref(opposite),
        linkedTransaction,
        accountsRecord: ref({ [account.id]: account, [other.id]: other }),
        transferDestinationType,
        loanDestinationAccounts: ref([loan]),
        currentTxType,
        isTransferTx: computed(() => currentTxType.value === FORM_TYPES.transfer),
      }),
    );
    return { form, transferDestinationType, linkedTransaction };
  }

  it('auto-selects a loan and clears only the destination on return to account', async () => {
    const s = setup();
    s.transferDestinationType.value = 'loan';
    await nextTick();
    expect(s.form.value.toAccount?.id).toBe(loan.id);
    expect(s.form.value.amount).toBe(3750);
    s.transferDestinationType.value = 'account';
    await nextTick();
    expect(s.form.value.toAccount).toBeNull();
  });

  it('does not overwrite typed target or mirror cross-currency, and treats zero as populated', async () => {
    const s = setup({ amount: 0, targetAmount: null });
    s.form.value.toAccount = foreign;
    await nextTick();
    expect(s.form.value.targetAmount).toBeNull();
    s.form.value.toAccount = other;
    await nextTick();
    expect(s.form.value.targetAmount).toBe(0);
    s.form.value.targetAmount = 301;
    s.form.value.toAccount = foreign;
    await nextTick();
    s.form.value.toAccount = other;
    await nextTick();
    expect(s.form.value.targetAmount).toBe(301);
  });

  it('restores the exact opposite expense when the saved income returns to transfer mode', async () => {
    const primary = buildSystemIncomeTransaction({ accountId: other.id, amount: 5500 });
    const opposite = buildSystemExpenseTransaction({ accountId: account.id, amount: 4200 });
    const s = setup({ type: FORM_TYPES.income, account: other, amount: 5500 }, primary, opposite);
    s.form.value.type = FORM_TYPES.transfer;
    await nextTick();
    expect([
      s.form.value.account?.id,
      s.form.value.amount,
      s.form.value.toAccount?.id,
      s.form.value.targetAmount,
    ]).toEqual([account.id, 4200, other.id, 5500]);
    s.form.value.type = FORM_TYPES.income;
    await nextTick();
    expect([s.form.value.account?.id, s.form.value.amount, s.form.value.toAccount, s.form.value.targetAmount]).toEqual([
      other.id,
      5500,
      null,
      null,
    ]);
  });
});

describe('planned mode ownership', () => {
  function setup(creation: boolean, prefilledTime = false, mobile = false) {
    const form = ref(draft({ account, isPlanned: !creation }));
    const resolvedAccount = ref<AccountModel>(account);
    const isAccountSharedWithCaller = ref(false);
    const addInfoNotification = vi.fn();
    const touchField = vi.fn();
    const status = inScope(() =>
      useTransactionPlanning({
        form,
        transaction: ref(
          creation
            ? undefined
            : buildSystemExpenseTransaction({
                isPlanned: true,
                accountType: ACCOUNT_TYPES.system,
              }),
        ),
        isFormCreation: ref(creation),
        isTransferTx: ref(false),
        isAccountSharedWithCaller,
        allAccounts: ref([account, connected]),
        resolvedAccount,
        plannedTargetableAccountsActiveFirst: ref([account, connected]),
        txTargetableSourceAccountsActiveFirst: ref([account]),
        hasPrefilledTime: () => prefilledTime,
        isMobileView: ref(mobile),
        t,
        addInfoNotification,
        touchField,
      }),
    );
    return { form, resolvedAccount, isAccountSharedWithCaller, addInfoNotification, touchField, ...status };
  }

  it('unlocks a connected planned account, then clears a stranded account/future date whose edit opts into validation', async () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2029-01-01T00:00:00Z'));
    const s = setup(true);
    expect(s.usesLiveTransactionTime.value).toBe(true);
    s.resolvedAccount.value = connected;
    s.form.value.account = connected;
    await nextTick();
    expect(s.form.value.isPlanned).toBe(true);
    expect(s.nonTransferSourceAccounts.value).toEqual([account, connected]);
    s.setPlannedMode(false);
    await nextTick();
    expect(s.form.value.account).toBeNull();
    expect(s.form.value.time.toISOString()).toBe('2029-01-01T00:00:00.000Z');
    expect(s.isPastDateRequired.value).toBe(false);
    s.onDateUpdate(t0);
    expect(s.isPastDateRequired.value).toBe(true);
    expect(s.touchField).toHaveBeenCalledExactlyOnceWith('form.time');
  });

  it('keeps the current focus until the existing next frame clears only a mobile decimal input', async () => {
    const s = setup(true, false, true);
    const pending = vi.fn<(callback: FrameRequestCallback) => number>().mockReturnValue(1);
    vi.stubGlobal('requestAnimationFrame', pending);
    const input = document.createElement('input');
    input.inputMode = 'decimal';
    document.body.append(input);
    cleanup.push(() => input.remove());
    input.focus();
    s.setPlannedMode(false);
    expect(document.activeElement).toBe(input);
    await nextTick();
    await Promise.resolve();
    expect(pending).toHaveBeenCalledOnce();
    pending.mock.calls[0]![0](0);
    expect(document.activeElement).not.toBe(input);
  });

  it('never flips the saved flag when account access resolves and never treats provided prefill time as live', async () => {
    const s = setup(false, true);
    s.isAccountSharedWithCaller.value = true;
    s.resolvedAccount.value = connected;
    await nextTick();
    expect(s.form.value.isPlanned).toBe(true);
    expect(s.isPlannedToggleVisible.value).toBe(false);
    expect(s.isPlannedBadgeVisible.value).toBe(true);
    expect(s.addInfoNotification).not.toHaveBeenCalled();
    const creation = setup(true, true);
    expect(creation.usesLiveTransactionTime.value).toBe(false);
  });
});

it('applies payee defaults only from the effective categories without overwriting explicit category/location', async () => {
  const categoryTag = '00000000-0000-0000-0000-000000000010' as RecordId;
  const first = { ...category, defaultTagIds: [categoryTag] };
  const form = ref(draft({ tagIds: ['manual'], payeeId: 'payee-1' }));
  const effective = ref<(typeof first)[]>([]);
  const h = inScope(() =>
    useTransactionAutoDefaults({
      form,
      isLocationFilled: () => form.value.latitude != null || form.value.longitude != null,
      getEffectiveCategories: () => effective.value,
    }),
  );
  const payee = {
    payeeId: 'payee-1',
    defaultCategoryId: first.id,
    topCategoryId: null,
    defaultTagIds: ['payee-default'],
    defaultLocation: { latitude: 1, longitude: 2 },
  };
  h.handlePayeeSelected(payee);
  expect(form.value.category).toBeNull();
  expect([form.value.latitude, form.value.longitude]).toEqual([1, 2]);
  effective.value = [first];
  h.handlePayeeSelected(payee);
  expect(form.value.category?.id).toBe(first.id);
  await nextTick();
  expect(form.value.tagIds).toEqual(['manual', 'payee-default', categoryTag]);
  h.handleCategoryPicked(null);
  form.value.category = null;
  h.handlePayeeSelected({ ...payee, defaultLocation: { latitude: 3, longitude: 4 } });
  expect(form.value.category).toBeNull();
  expect([form.value.latitude, form.value.longitude]).toEqual([1, 2]);
});
