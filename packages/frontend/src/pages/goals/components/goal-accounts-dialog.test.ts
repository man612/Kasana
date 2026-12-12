import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_STATUSES,
  ACCOUNT_TYPES,
  type AccountModel,
  type GoalAccountShare,
  type GoalModel,
  type RecordId,
} from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick, reactive, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import GoalAccountsDialog from './goal-accounts-dialog.vue';

const mocks = vi.hoisted(() => ({
  accountsStore: vi.fn(),
  goals: vi.fn(),
}));
vi.mock('@/stores/accounts', () => ({ useAccountsStore: mocks.accountsStore }));
vi.mock('@/stores/currencies', async () => {
  const { reactive: makeReactive, ref: makeRef } = await import('vue');
  return { useCurrenciesStore: () => makeReactive({ baseCurrency: makeRef({ currencyCode: 'IDR' }) }) };
});
vi.mock('@/composable/data-queries/goals', () => ({ useGoals: mocks.goals }));
vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (amount: number) => `IDR ${amount}`,
    formatAmountByCurrencyCode: (amount: number, code: string) => `${code} ${amount}`,
  }),
}));
vi.mock('@/components/common/account-logo.vue', () => ({ default: { template: '<i />' } }));
vi.mock('@/components/common/responsive-dialog.vue', () => ({
  default: {
    props: ['open'],
    emits: ['update:open'],
    template: '<div v-if="open"><slot name="title" /><slot name="description" /><slot /><slot name="footer" /></div>',
  },
}));
vi.mock('@/components/lib/ui/checkbox', () => ({
  Checkbox: {
    props: ['id', 'modelValue'],
    emits: ['update:modelValue'],
    template: `<input type="checkbox" :id="id" :checked="modelValue"
      @change="$emit('update:modelValue', $event.target.checked)" />`,
  },
}));
vi.mock('@/components/fields/input-field.vue', () => ({
  default: {
    props: ['modelValue', 'type', 'errorMessage'],
    emits: ['update:modelValue'],
    template: `<div>
      <input v-bind="$attrs" :type="type" :value="modelValue" @input="$emit('update:modelValue', $event.target.value)" />
      <span v-if="errorMessage" role="alert">{{ errorMessage }}</span><slot name="iconTrailing" />
    </div>`,
    inheritAttrs: false,
  },
}));
vi.mock('@/components/lib/ui/pill-tabs', () => ({
  PillTabs: {
    props: ['modelValue', 'items'],
    emits: ['update:modelValue'],
    template: `<div>
      <button v-for="item in items" :key="item.value" :aria-pressed="item.value === modelValue"
        @click="$emit('update:modelValue', item.value)">{{ item.label }}</button>
    </div>`,
  },
}));
vi.mock('vue-draggable-plus', () => ({
  VueDraggable: {
    name: 'SyntheticOrder',
    props: ['modelValue'],
    emits: ['update:modelValue'],
    template: '<div><slot /></div>',
  },
}));

const id = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}` as RecordId;
const account = (n: number, name: string, overrides: Partial<AccountModel> = {}): AccountModel => ({
  id: id(n),
  name,
  type: ACCOUNT_TYPES.system,
  initialBalance: 100,
  refInitialBalance: 100,
  currentBalance: 100,
  refCurrentBalance: 100,
  creditLimit: 0,
  refCreditLimit: 0,
  accountCategory: ACCOUNT_CATEGORIES.saving,
  defaultPaymentType: null,
  currencyCode: 'IDR',
  userId: 1,
  status: ACCOUNT_STATUSES.active,
  excludeFromStats: false,
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
  ...overrides,
});
const goal = (n: number, name: string, accounts: GoalAccountShare[]): GoalModel => ({
  id: id(n),
  name,
  accounts,
  currencyCode: 'IDR',
  targetAmount: 100,
  targetDate: null,
  plannedMonthly: null,
  status: 'active',
  achievedAt: null,
  achievedAmount: null,
  reachedHoldDays: 5,
  sortOrder: 0,
  insights: null,
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
  createdAt: '2026-01-01',
  updatedAt: '2026-01-01',
});
const pct = (accountId: RecordId, sharePercent: number): GoalAccountShare => ({
  accountId,
  sharePercent,
  fixedAmount: null,
  fixedPosition: null,
});
const fixed = (accountId: RecordId, fixedAmount: number, fixedPosition: number): GoalAccountShare => ({
  accountId,
  sharePercent: null,
  fixedAmount,
  fixedPosition,
});
const disposers: Array<() => void> = [];
beforeEach(() => vi.resetAllMocks());
afterEach(() => disposers.splice(0).forEach((dispose) => dispose()));

function fixture({
  accounts,
  goals,
  shares = [],
  editingGoalId,
  loading = false,
  attachTo,
}: {
  accounts: AccountModel[];
  goals: GoalModel[];
  shares?: GoalAccountShare[];
  editingGoalId?: RecordId;
  loading?: boolean;
  attachTo?: HTMLElement;
}) {
  const store = reactive({
    accounts: ref(accounts),
    accountsRecord: ref<Record<string, AccountModel>>(Object.fromEntries(accounts.map((a) => [a.id, a]))),
    isAccountsFetched: ref(!loading),
  });
  const goalData = ref<GoalModel[]>();
  goalData.value = loading ? undefined : goals;
  const refetch = vi.fn();
  mocks.accountsStore.mockReturnValue(store);
  mocks.goals.mockReturnValue({ data: goalData, isLoading: ref(false), refetch });
  const wrapper = mount(GoalAccountsDialog, {
    attachTo,
    props: { goalName: 'New goal', editingGoalId, modelValue: shares, open: true },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              goals: {
                accountsDialog: {
                  total: '{count} linked · {amount}',
                  free: '{free}% free',
                  holder: '{name} ({share}%)',
                  counts: 'Counts {amount}',
                  fixedOnly: 'No free percentage: {holders}',
                  errors: { overMaxUsedBy: 'Maximum {max}: {holders}' },
                },
              },
            },
          },
        }),
      ],
    },
  });
  disposers.push(() => wrapper.unmount());
  const checks = () => wrapper.findAll('input[type="checkbox"]').map((el) => el.attributes('id'));
  const checkId = (n: number) => `goal-account-${id(n)}`;
  const check = (n: number) => wrapper.get(`#${checkId(n)}`);
  const button = (label: string) => {
    const match = wrapper.findAll('button').find((el) => el.text() === label);
    expect(match).toBeDefined();
    return match!;
  };
  return { store, goalData, refetch, wrapper, checks, checkId, check, button };
}

describe('goal account chooser boundary', () => {
  it('preserves pending and retry states, linked fallback and stable eligibility ranking across search', async () => {
    const shares = [pct(id(99), 25), pct(id(2), 35)];
    const goals = [
      goal(41, 'Edited goal', [pct(id(2), 35)]),
      goal(42, 'Reserved elsewhere', [pct(id(5), 100), pct(id(2), 55)]),
    ];
    const s = fixture({
      accounts: [
        account(5, 'Exhausted'),
        account(4, 'Alpha cash', { accountCategory: ACCOUNT_CATEGORIES.cash }),
        account(3, 'Beta cash', { accountCategory: ACCOUNT_CATEGORIES.cash }),
        account(2, 'Linked archived', { status: ACCOUNT_STATUSES.archived }),
        account(6, 'Unlinked archived', { status: ACCOUNT_STATUSES.archived }),
        account(7, 'Wrong class', { accountCategory: ACCOUNT_CATEGORIES.vehicle }),
        account(8, 'Shared write is not ownership', {
          share: {
            isOwner: false,
            owner: { id: 2, username: 'synthetic owner', avatar: null },
            permission: 'write',
            accessSource: 'share',
            policy: { transactionsWriteScope: 'all' },
          },
        }),
      ],
      goals,
      shares,
      editingGoalId: id(41),
      loading: true,
    });
    const done = () => s.button('goals.accountsDialog.done');
    expect(s.wrapper.find('[aria-busy="true"]').exists()).toBe(true);
    expect(done().element).toHaveProperty('disabled', true);
    s.store.isAccountsFetched = true;
    await nextTick();
    expect(s.wrapper.get('[role="alert"]').text()).toContain('goals.list.loadError');
    await s.button('common.actions.retry').trigger('click');
    expect(s.refetch).toHaveBeenCalledTimes(1);

    s.goalData.value = goals;
    await nextTick();
    expect(s.checks()).toEqual([99, 2, 4, 3, 5].map(s.checkId));
    expect(s.wrapper.text()).toContain('No free percentage: Reserved elsewhere (100%)');
    expect(s.wrapper.text()).toContain('goals.accountsDialog.archived');
    await s.wrapper.get('input[type="search"]').setValue(' BETA ');
    expect(s.checks()).toEqual([99, 3].map(s.checkId));
    expect(s.wrapper.emitted('update:modelValue')).toBeUndefined();

    await done().trigger('click');
    expect(s.wrapper.emitted('update:modelValue')).toEqual([[shares]]);
    expect(s.wrapper.emitted('update:open')).toEqual([[false]]);
  });

  it('retains percent caps, account currency, fixed-amount fill order and validation before emitting exact draft', async () => {
    const unavailable = pct(id(99), 25);
    const shares = [unavailable, fixed(id(12), 30, 1), pct(id(11), 30)];
    const s = fixture({
      accounts: [
        account(11, 'Capped wallet'),
        account(12, 'USD reserve', { currencyCode: 'USD', refCurrentBalance: 1_500_000 }),
      ],
      goals: [goal(51, 'Other goal', [fixed(id(12), 80, 0), pct(id(11), 60)])],
      shares,
    });
    expect(s.wrapper.text()).toContain('USD 100');
    expect(s.wrapper.text()).toContain('IDR 300030');
    const done = () => s.button('goals.accountsDialog.done');
    const pctControl = s.wrapper.get('input[aria-label="goals.accountsDialog.shareAriaLabel"]');
    await pctControl.setValue('41');
    expect(done().element).toHaveProperty('disabled', true);
    expect(s.wrapper.text()).toContain('Maximum 40: Other goal (60%)');
    expect(s.wrapper.emitted('update:modelValue')).toBeUndefined();
    await pctControl.setValue('30');

    await s.wrapper.get('button[aria-label="goals.accountsDialog.order.moveUp"]').trigger('click');
    expect(s.wrapper.text()).toContain('IDR 450030');
    expect(s.wrapper.emitted('update:modelValue')).toBeUndefined();
    await done().trigger('click');
    expect(s.wrapper.emitted('update:modelValue')).toEqual([[[unavailable, pct(id(11), 30), fixed(id(12), 30, 0)]]]);
  });
});

it('routes keyboard and sortable priority intents into the draft without committing until Done', async () => {
  const walletId = id(11);
  const shares = [fixed(walletId, 20, 1)];
  const goals = [goal(41, 'Rent', [fixed(walletId, 60, 0)]), goal(42, 'Trip', [fixed(walletId, 70, 1)])];
  const s = fixture({
    accounts: [account(11, 'Shared pool', { currencyCode: 'USD', refCurrentBalance: 200 })],
    goals,
    shares,
    attachTo: document.body,
  });
  const priority = () => s.wrapper.getComponent({ name: 'SyntheticOrder' });
  const list = () => priority().props('modelValue') as Array<{ id: string; name: string; fixedAmount: number }>;
  const up = () => s.wrapper.get<HTMLButtonElement>('button[aria-label="goals.accountsDialog.order.moveUp"]');
  const down = () => s.wrapper.get<HTMLButtonElement>('button[aria-label="goals.accountsDialog.order.moveDown"]');
  const order = () => list().map((item) => item.id);
  expect(order()).toEqual([id(41), 'own', id(42)]);
  expect(priority().text()).toContain('USD 20');
  expect(priority().text()).toContain('USD 60');
  expect(priority().text()).toContain('USD 70');

  up().element.focus();
  expect(document.activeElement).toBe(up().element);
  up().element.dispatchEvent(new MouseEvent('click', { detail: 0, bubbles: true }));
  await nextTick();
  expect(order()).toEqual(['own', id(41), id(42)]);
  expect(up().attributes('disabled')).toBeDefined();
  expect(s.wrapper.emitted('update:modelValue')).toBeUndefined();

  const [own, rent, trip] = list();
  // Synthetic drag handoff changes only this goal's position in the pending draft.
  priority().vm.$emit('update:modelValue', [rent, trip, own]);
  await nextTick();
  expect(order()).toEqual([id(41), id(42), 'own']);
  expect(down().attributes('disabled')).toBeDefined();
  expect(goals.map((item) => item.accounts[0]?.fixedPosition)).toEqual([0, 1]);
  expect(shares).toEqual([fixed(walletId, 20, 1)]);
  expect(s.wrapper.emitted('update:modelValue')).toBeUndefined();

  await s.button('goals.accountsDialog.done').trigger('click');
  expect(s.wrapper.emitted('update:modelValue')).toEqual([[[fixed(walletId, 20, 2)]]]);
  expect(s.wrapper.emitted('update:open')).toEqual([[false]]);
});
