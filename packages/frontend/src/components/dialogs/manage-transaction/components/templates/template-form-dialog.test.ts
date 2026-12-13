// @vitest-environment jsdom
import { createTransactionTemplate, updateTransactionTemplate } from '@/api/transaction-templates';
import AccountSelectField from '@/components/fields/account-select-field.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import {
  TRANSACTION_TYPES,
  type CreateTransactionTemplateBody,
  type RecordId,
  type TransactionTemplateModel,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { ACCOUNTS } from '@tests/mocks';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import type { TemplateFormMode } from '../../composables/use-transaction-templating';
import TemplateFormDialog from './template-form-dialog.vue';

vi.mock('@/api/transaction-templates', () => ({
  createTransactionTemplate: vi.fn(),
  updateTransactionTemplate: vi.fn(),
  deleteTransactionTemplate: vi.fn(),
  loadTransactionTemplates: vi.fn(),
}));
vi.mock('@/composable/data-queries/payees', async () => {
  const { ref } = await import('vue');
  return { usePayeeLookup: () => ({ nameById: ref({}) }) };
});
vi.mock('@/stores/categories/categories', async () => {
  const { defineStore } = await import('pinia');
  const { ref } = await import('vue');
  return { useCategoriesStore: defineStore('template-form-categories', () => ({ formattedCategories: ref([]) })) };
});
vi.mock('@/composable/window-breakpoints', async () => {
  const { ref } = await import('vue');
  return { CUSTOM_BREAKPOINTS: { uiMobile: 768 }, useWindowBreakpoints: () => ref(false) };
});
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: vi.fn(), addNotification: vi.fn() }),
}));

const id = (suffix: number) => `00000000-0000-0000-0000-${String(suffix).padStart(12, '0')}` as RecordId;
const account = ACCOUNTS[0]!;
const date = new Date('2030-01-15T10:00:00.000Z');
const template: TransactionTemplateModel = {
  id: id(50),
  name: 'Synthetic morning',
  userId: 1,
  transactionType: TRANSACTION_TYPES.expense,
  accountId: account.id,
  amount: 19.25,
  categoryId: null,
  payeeId: null,
  paymentType: null,
  note: 'Retained memo',
  originalCurrencyCode: 'JPY',
  tagIds: [id(52), id(51)],
  createdAt: date,
  updatedAt: date,
};
const cleanups: (() => void)[] = [];
afterEach(() => {
  cleanups.splice(0).forEach((dispose) => dispose());
  vi.resetAllMocks();
});
const formKey = 'dialogs.manageTransaction.templates.form';
const closeButtonLabel = 'common.actions.cancel';

async function open(
  overrides: {
    mode?: TemplateFormMode;
    template?: TransactionTemplateModel | null;
    initial?: Omit<CreateTransactionTemplateBody, 'name'> | null;
    existingNames?: string[];
  } = {},
) {
  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false, gcTime: 0 } } });
  const wrapper = mount(TemplateFormDialog, {
    attachTo: document.body,
    props: {
      open: false,
      mode: 'edit',
      template,
      existingNames: [template.name],
      sources: { sourceAccounts: [account], categoriesMap: {}, knownTagIds: new Set(template.tagIds), currencies: [] },
      ...overrides,
    },
    global: {
      plugins: [
        createPinia(),
        [VueQueryPlugin, { queryClient }],
        createI18n({ legacy: false, locale: 'en', missingWarn: false }),
      ],
      stubs: {
        ResponsiveDialog: {
          props: ['open'],
          emits: ['update:open'],
          template:
            '<section v-if="open"><slot name="title" /><slot /><slot name="footer" /><button data-dismiss @click="$emit(\'update:open\', false)">Dismiss</button></section>',
        },
        ResponsiveAlertDialog: {
          props: ['open'],
          emits: ['confirm'],
          template:
            '<section v-if="open"><slot name="title" /><button data-confirm @click="$emit(\'confirm\')">Confirm</button></section>',
        },
        AccountSelectField: true,
        CategorySelectField: true,
        FormattedAmountField: true,
        PayeeSelectField: true,
        TagSelectField: true,
        PaymentMethodDialog: true,
        TextareaField: true,
        TransactionTypeToggle: true,
      },
    },
  });
  cleanups.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  await wrapper.setProps({ open: true });
  await flushPromises();
  const name = wrapper.get<HTMLInputElement>(`input[placeholder="${formKey}.namePlaceholder"]`);
  const byText = (value: string) => {
    const button = wrapper.findAll<HTMLButtonElement>('button').find((candidate) => candidate.text() === value);
    if (!button) throw new Error(`Missing action ${value}`);
    return button;
  };
  return { wrapper, name, byText };
}

it('seeds scoped pinned values and selects the name, then compares normalized edits before discard', async () => {
  const { wrapper, name, byText } = await open();
  const selector = wrapper.getComponent(AccountSelectField);
  const amount = wrapper.getComponent(FormattedAmountField);
  expect(selector.props('accounts')).toEqual([account]);
  expect(selector.props('modelValue')).toEqual(account);
  expect(amount.props('modelValue')).toBe(19.25);
  expect(amount.props('currencyCode')).toBe(account.currencyCode);
  expect(document.activeElement).toBe(name.element);
  expect(name.element.selectionStart).toBe(0);
  expect(name.element.selectionEnd).toBe(template.name.length);

  await name.setValue(`  ${template.name}  `);
  await byText(closeButtonLabel).trigger('click');
  expect(wrapper.emitted('update:open')).toEqual([[false]]);
  expect(wrapper.find('[data-confirm]').exists()).toBe(false);

  await wrapper.setProps({ open: false });
  await wrapper.setProps({ open: true });
  await flushPromises();
  const reopenedName = wrapper.get<HTMLInputElement>(`input[placeholder="${formKey}.namePlaceholder"]`);
  await reopenedName.setValue('Different synthetic name');
  await wrapper.get('[data-dismiss]').trigger('click');
  expect(wrapper.find('[data-confirm]').exists()).toBe(true);
  expect(wrapper.emitted('update:open')).toEqual([[false]]);
  await wrapper.get('[data-confirm]').trigger('click');
  expect(wrapper.emitted('update:open')).toEqual([[false], [false]]);
  expect(updateTransactionTemplate).not.toHaveBeenCalled();
  expect(createTransactionTemplate).not.toHaveBeenCalled();
});

it('clears pinned amount with account opt-out, preserves payload, and prevents dismissal until save settles', async () => {
  const mutation = Promise.withResolvers<TransactionTemplateModel>();
  vi.mocked(updateTransactionTemplate).mockReturnValueOnce(mutation.promise);
  const { wrapper, name, byText } = await open();
  await name.setValue('  Renamed synthetic  ');
  const keepAccount = wrapper.findAll('[role="checkbox"]')[0]!;
  await keepAccount.trigger('click');
  expect(wrapper.getComponent(AccountSelectField).props('disabled')).toBe(true);
  expect(wrapper.getComponent(FormattedAmountField).props('modelValue')).toBeNull();
  const save = byText(`${formKey}.save`);
  await save.trigger('click');
  await flushPromises();
  expect(updateTransactionTemplate).toHaveBeenCalledExactlyOnceWith({
    id: template.id,
    payload: {
      name: 'Renamed synthetic',
      transactionType: template.transactionType,
      accountId: null,
      amount: null,
      categoryId: null,
      payeeId: null,
      paymentType: null,
      note: template.note,
      originalCurrencyCode: 'JPY',
      tagIds: [id(51), id(52)],
    },
  });
  expect(createTransactionTemplate).not.toHaveBeenCalled();
  expect(byText(closeButtonLabel).attributes('disabled')).toBeDefined();
  await wrapper.get('[data-dismiss]').trigger('click');
  expect(wrapper.emitted('update:open')).toBeUndefined();
  expect(wrapper.find('[data-confirm]').exists()).toBe(false);

  const saved = { ...template, name: 'Renamed synthetic', accountId: null, amount: null };
  mutation.resolve(saved);
  await flushPromises();
  expect(wrapper.emitted('saved')).toEqual([[{ template: saved, fromCurrentForm: false }]]);
  expect(wrapper.emitted('update:open')).toEqual([[false]]);
});

it.each(['save-current', 'update'] as const)(
  'keeps seeded name policy and the initial pinned zero in the %s mode',
  async (mode) => {
    const seed = 'a'.repeat(96);
    const source = {
      transactionType: TRANSACTION_TYPES.income,
      accountId: account.id,
      amount: 0,
      note: `  ${seed} extra characters  `,
      originalCurrencyCode: 'USD',
      tagIds: [id(54), id(53)],
    } satisfies Omit<CreateTransactionTemplateBody, 'name'>;
    const existingNames = [seed.toUpperCase(), `${seed} 2`];
    const expectedName = mode === 'update' ? template.name : `${seed} 3`;
    const { wrapper, name, byText } = await open({ mode, initial: source, existingNames });
    expect(name.element.value).toBe(expectedName);
    expect(name.attributes('maxlength')).toBe('100');
    expect(name.element.selectionEnd).toBe(expectedName.length);
    expect(wrapper.getComponent(FormattedAmountField).props('modelValue')).toBe(0);
    expect(wrapper.getComponent(FormattedAmountField).props('disabled')).toBe(false);
    expect(wrapper.emitted('update:open')).toBeUndefined();

    const saved = { ...template, name: expectedName };
    const mutate = mode === 'update' ? vi.mocked(updateTransactionTemplate) : vi.mocked(createTransactionTemplate);
    mutate.mockResolvedValueOnce(saved);
    await byText(`${formKey}.save`).trigger('click');
    await flushPromises();
    expect(mutate).toHaveBeenCalledTimes(1);
    expect(mutate.mock.calls[0]?.[0]).toEqual({
      ...(mode === 'update' ? { id: template.id } : {}),
      payload: {
        name: expectedName,
        transactionType: TRANSACTION_TYPES.income,
        accountId: account.id,
        amount: 0,
        note: source.note.trim(),
        originalCurrencyCode: 'USD',
        categoryId: null,
        payeeId: null,
        paymentType: null,
        tagIds: [id(53), id(54)],
      },
    });
    expect(wrapper.emitted('saved')).toEqual([[{ template: saved, fromCurrentForm: true }]]);
    expect(wrapper.emitted('update:open')).toEqual([[false]]);
  },
);
