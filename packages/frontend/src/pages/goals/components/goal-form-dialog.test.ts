import commonMessages from '@/i18n/locales/chunks/en/common.json';
import goalsMessages from '@/i18n/locales/chunks/en/pages/goals.json';
import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_STATUSES,
  ACCOUNT_TYPES,
  type AccountModel,
  type GoalAccountShare,
  type GoalModel,
  type RecordId,
} from '@bt/shared/types';
import { flushPromises, mount } from '@vue/test-utils';
import { nextTick, reactive, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import GoalAccountsDialog from './goal-accounts-dialog.vue';
import GoalFormDialog from './goal-form-dialog.vue';

const ids = (index: number) => `00000000-0000-4000-8000-${String(index).padStart(12, '0')}` as RecordId;
const emptyLogo = { logoDomain: null, logoInitials: null, logoColor: null, logoIcon: null, logoImageId: null };
const account = (id: RecordId, name: string, overrides: Partial<AccountModel> = {}): AccountModel => ({
  ...emptyLogo,
  id,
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
  ...overrides,
});
const usd = account(ids(1), 'Synthetic dollar account', {
  currencyCode: 'USD',
  currentBalance: 200,
  refCurrentBalance: 400,
});
const archived = account(ids(2), 'Synthetic retained archive', { status: ACCOUNT_STATUSES.archived });
const missingId = ids(3);
const percent = (accountId: RecordId, sharePercent: number): GoalAccountShare => ({
  accountId,
  sharePercent,
  fixedAmount: null,
  fixedPosition: null,
});
const fixed = (accountId: RecordId, fixedAmount: number): GoalAccountShare => ({
  accountId,
  sharePercent: null,
  fixedAmount,
  fixedPosition: 0,
});
const shares = [percent(usd.id, 50), fixed(archived.id, 30), percent(missingId, 25)];

const goal = (id: RecordId, accounts: GoalAccountShare[], overrides: Partial<GoalModel> = {}): GoalModel => ({
  ...emptyLogo,
  id,
  name: 'Synthetic goal',
  accounts,
  currencyCode: 'USD',
  targetAmount: 120,
  targetDate: null,
  plannedMonthly: null,
  status: 'active',
  achievedAt: null,
  achievedAmount: null,
  reachedHoldDays: 5,
  sortOrder: 0,
  insights: null,
  createdAt: '2026-01-01',
  updatedAt: '2026-01-01',
  ...overrides,
});
const editing = goal(ids(10), shares);
const other = goal(ids(11), [fixed(usd.id, 20)], { name: 'Synthetic holder' });
const state = {
  accounts: ref<Record<string, AccountModel>>({}),
  goals: ref<GoalModel[] | undefined>(),
  updatePending: ref(false),
  createPending: ref(false),
  update: vi.fn(),
  create: vi.fn(),
  refetch: vi.fn(),
  goalsReads: vi.fn(),
};
vi.mock('@/stores/accounts', () => ({
  useAccountsStore: () => reactive({ accountsRecord: state.accounts }),
}));
vi.mock('@/stores/currencies', () => ({
  useCurrenciesStore: () => reactive({ baseCurrency: ref({ currencyCode: 'IDR' }) }),
}));
vi.mock('@/composable/data-queries/goals', () => ({
  useCreateGoal: () => ({ mutateAsync: state.create, isPending: state.createPending }),
  useUpdateGoal: () => ({ mutateAsync: state.update, isPending: state.updatePending }),
  useGoals: () => {
    state.goalsReads();
    return { data: state.goals, refetch: state.refetch };
  },
}));
vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (amount: number) => `IDR ${amount.toFixed(2)}`,
    formatAmountByCurrencyCode: (amount: number, code: string) => `${code} ${amount.toFixed(2)}`,
  }),
}));

beforeEach(() => {
  vi.resetAllMocks();
  state.accounts.value = { [usd.id]: usd, [archived.id]: archived };
  state.goals.value = undefined;
  state.updatePending.value = false;
  state.createPending.value = false;
  state.update.mockResolvedValue(undefined);
});

function render() {
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': { ...commonMessages, ...goalsMessages } },
    missingWarn: false,
    fallbackWarn: false,
  });
  return mount(GoalFormDialog, {
    attachTo: document.body,
    props: { goal: editing, open: true },
    global: {
      plugins: [i18n],
      stubs: {
        ResponsiveDialog: {
          props: ['open'],
          emits: ['update:open'],
          template:
            '<section v-if="open"><slot name="title" /><slot name="description" /><slot /><slot name="footer" /></section>',
        },
        GoalAccountsDialog: true,
        AccountLogo: true,
        LogoSquareField: true,
        GoalLogo: true,
        DateField: true,
      },
    },
  });
}

describe('Goal authoring linked account readout', () => {
  it('keeps unavailable links and order, distinguishes unknown counts, and leaves write authority in the form', async () => {
    const f = render();
    try {
      const open = f.get<HTMLButtonElement>('form button[aria-haspopup="dialog"]');
      const dialog = f.getComponent(GoalAccountsDialog);
      expect(f.text()).toContain('Reach USD 120.00, no deadline.');
      expect(f.text()).not.toContain('Your accounts already cover it.');
      expect(f.text()).toContain('Counts — now');
      expect(f.text()).toContain("1 account is unavailable and isn't counted");
      expect(f.text()).toContain('Synthetic dollar account50%');
      expect(f.text()).toContain('Synthetic retained archiveIDR 30.00');
      expect(f.text()).toContain('Unavailable account25%');
      expect(f.text().indexOf('Synthetic dollar account')).toBeLessThan(f.text().indexOf('Synthetic retained archive'));
      expect(f.text().indexOf('Synthetic retained archive')).toBeLessThan(f.text().indexOf('Unavailable account'));
      expect(dialog.props('modelValue')).toEqual(shares);
      await f.get('form').trigger('submit');
      expect(state.update).not.toHaveBeenCalled();

      open.element.focus();
      state.goals.value = [editing, other];
      await nextTick();
      expect(f.text()).toContain('Counts IDR 210.00 now');
      expect(document.activeElement).toBe(open.element);
      state.accounts.value = { ...state.accounts.value, [usd.id]: { ...usd, refCurrentBalance: 0 } };
      await nextTick();
      expect(f.text()).toContain('Counts — now');
      expect(f.text()).not.toContain('Counts IDR 0.00');
      state.accounts.value = { ...state.accounts.value, [usd.id]: usd };

      state.updatePending.value = true;
      await nextTick();
      expect(open.element.disabled).toBe(true);
      state.updatePending.value = false;
      await nextTick();
      expect(f.get('form button[aria-haspopup="dialog"]').element).toBe(open.element);
      await open.trigger('click');
      expect(dialog.props('open')).toBe(true);
      expect(dialog.props('editingGoalId')).toBe(editing.id);
      expect(dialog.props('goalName')).toBe(editing.name);
      dialog.vm.$emit('update:modelValue', []);
      await nextTick();
      expect(f.text()).toContain('No accounts yet');
      expect(f.text()).not.toContain('Counts');
      expect(open.text()).toBe('Add accounts');
      expect(f.get<HTMLButtonElement>('button[type="submit"]').element.disabled).toBe(true);
      await f.get('form').trigger('submit');
      expect(f.text()).toContain('Add at least one account');
      expect(state.update).not.toHaveBeenCalled();

      const updated = [percent(usd.id, 60), shares[1]!, shares[2]!];
      dialog.vm.$emit('update:modelValue', updated);
      await nextTick();
      expect(f.text()).toContain('Counts IDR 246.00 now');
      expect(f.text()).not.toContain('Add at least one account');
      expect(dialog.props('modelValue')).toEqual(updated);
      await f.get('form').trigger('submit');
      await flushPromises();
      expect(state.update).toHaveBeenCalledExactlyOnceWith({
        goalId: editing.id,
        payload: {
          name: editing.name,
          currencyCode: 'USD',
          targetAmount: 120,
          targetDate: null,
          plannedMonthly: null,
          accounts: updated,
          reachedHoldDays: 5,
        },
      });
      expect(f.emitted('update:open')).toEqual([[false]]);
      expect(state.create).not.toHaveBeenCalled();
      expect(state.goalsReads).toHaveBeenCalledTimes(1);
      expect(state.refetch).not.toHaveBeenCalled();
    } finally {
      f.unmount();
    }
  });
});
