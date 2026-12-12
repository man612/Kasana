import { numberFormatLocale } from '@/js/helpers/formatters';
import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_STATUSES,
  ACCOUNT_TYPES,
  TRANSACTION_TYPES,
  type AccountModel,
  type RecordId,
  type TransactionTemplateModel,
} from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { defineComponent, h, nextTick, reactive, shallowRef } from 'vue';
import { createI18n } from 'vue-i18n';

import type { TemplateFormSources } from '../../utils/template-to-form';
import TemplatePreview from './template-preview.vue';
import type { TemplateStaleReason } from './template-staleness';
import { type TemplateListProps, useTemplateList } from './use-template-list';

vi.mock('@/composable/data-queries/payees', async () => {
  const { shallowRef: refPayeeMap } = await import('vue');
  return { usePayeeLookup: () => ({ byId: refPayeeMap(new Map()) }) };
});
vi.mock('@/stores/tags', async () => {
  const { defineStore } = await import('pinia');
  const { ref } = await import('vue');
  return { useTagsStore: defineStore('tags', () => ({ tagsMap: ref({}) })) };
});
vi.mock('@/components/common/account-logo.vue', () => ({
  default: { props: ['account'], template: '<span :data-account="account.id" />' },
}));
vi.mock('@/components/common/brand-logo.vue', () => ({ default: { template: '<span />' } }));
vi.mock('@/components/common/category-circle.vue', () => ({ default: { template: '<span />' } }));
vi.mock('@/components/lib/ui/tooltip', () => ({
  DesktopOnlyTooltip: { template: '<span><slot /></span>' },
}));

const rid = (n: number): RecordId => `34000000-0000-4000-8000-${String(n).padStart(12, '0')}` as RecordId;
const account: AccountModel = {
  id: rid(1),
  name: 'Synthetic JPY Wallet',
  type: ACCOUNT_TYPES.system,
  accountCategory: ACCOUNT_CATEGORIES.general,
  status: ACCOUNT_STATUSES.active,
  currencyCode: 'JPY',
  initialBalance: 0,
  refInitialBalance: 0,
  currentBalance: 0,
  refCurrentBalance: 0,
  creditLimit: 0,
  refCreditLimit: 0,
  defaultPaymentType: null,
  userId: 7,
  excludeFromStats: false,
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
};
const time = new Date('2026-04-03T09:00:00Z');
const template: TransactionTemplateModel = {
  id: rid(2),
  userId: 7,
  name: 'Synthetic expense',
  transactionType: TRANSACTION_TYPES.expense,
  amount: 1234.5,
  accountId: account.id,
  categoryId: null,
  payeeId: null,
  paymentType: null,
  note: 'Keep this note',
  originalCurrencyCode: 'USD',
  tagIds: [],
  createdAt: time,
  updatedAt: time,
};

const cleanups: Array<() => void> = [];
const baseLocale = numberFormatLocale.value;
beforeEach(() => {
  numberFormatLocale.value = 'en-US';
});
afterEach(() => {
  cleanups.splice(0).forEach((dispose) => dispose());
  numberFormatLocale.value = baseLocale;
});

it('keeps the same pinned balance currency in both readouts while preserving blank and stale preview messages', async () => {
  const current = shallowRef(template);
  const staleReason = shallowRef<TemplateStaleReason | null>(null);
  const sources = reactive<TemplateFormSources>({
    sourceAccounts: [account],
    categoriesMap: {},
    knownTagIds: new Set<string>(),
    currencies: [],
  });
  const edit = vi.fn();
  const listEmit = vi.fn();
  const props: TemplateListProps = {
    templates: [],
    applied: null,
    disabled: false,
    canSaveCurrent: true,
    sources,
    open: false,
    isError: false,
    isLoading: false,
  };
  const Harness = defineComponent({
    setup() {
      const list = useTemplateList({ props, emit: listEmit });
      return () =>
        h('div', [
          h('span', { 'data-readout': 'list' }, list.amountLabelOf({ template: current.value })),
          h(TemplatePreview, { template: current.value, sources, staleReason: staleReason.value, onEdit: edit }),
        ]);
    },
  });
  const wrapper = mount(Harness, {
    global: {
      plugins: [createPinia(), createI18n({ legacy: false, locale: 'en-US', missingWarn: false, fallbackWarn: false })],
    },
  });
  cleanups.push(() => wrapper.unmount());
  const readout = () => wrapper.get('p.tabular-nums').text();
  const list = () => wrapper.get('[data-readout="list"]').text();

  expect(readout()).toBe(list());
  expect(readout()).toContain('1,235');
  expect(readout()).not.toContain('$');
  expect(wrapper.get('[data-account]').attributes('data-account')).toBe(account.id);
  expect(wrapper.text()).toContain('Synthetic JPY Wallet');
  expect(wrapper.text()).toContain('USD'); // Original FX currency is a separate metadata row.
  expect(wrapper.text()).toContain('Keep this note');
  expect(edit).not.toHaveBeenCalled();
  expect(listEmit).not.toHaveBeenCalled();

  sources.sourceAccounts = [{ ...account, id: rid(3), name: 'Unrelated account', currencyCode: 'USD' }];
  staleReason.value = 'accountUnavailable';
  await nextTick();
  expect(readout()).toBe('—');
  expect(list()).toBe('—');
  expect(wrapper.text()).toContain('dialogs.manageTransaction.templates.stale.accountUnavailable');
  expect(wrapper.text()).not.toContain('Unrelated account');

  current.value = { ...template, amount: null, accountId: null };
  staleReason.value = null;
  await nextTick();
  expect(readout()).toBe('dialogs.manageTransaction.templates.noAmount');
  expect(list()).toBe('—');
  expect(wrapper.text()).toContain('dialogs.manageTransaction.templates.keepsAccount');
  expect(edit).not.toHaveBeenCalled();
  expect(listEmit).not.toHaveBeenCalled();

  await wrapper.get('button[aria-label="dialogs.manageTransaction.templates.edit"]').trigger('click');
  expect(edit).toHaveBeenCalledExactlyOnceWith();
  expect(listEmit).not.toHaveBeenCalled();
});
