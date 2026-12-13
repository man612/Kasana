import * as accountGroupsApi from '@/api/account-groups';
import * as bankProvidersApi from '@/api/bank-data-providers';
import * as payeesApi from '@/api/payees';
import * as automationsApi from '@/api/transaction-automations';
import CategorySelectField from '@/components/fields/category-select-field.vue';
import { ROUTES_NAMES } from '@/routes/constants';
import { useTagsStore } from '@/stores/tags';
import { TRANSACTION_TYPES, type AutomationPreviewResult, type TransactionAutomationModel } from '@bt/shared/types';
import { createTestingPinia } from '@pinia/testing';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import * as dataMocks from '@tests/mocks';
import { type VueWrapper, flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, h } from 'vue';
import { createI18n } from 'vue-i18n';
import { RouterView, createMemoryHistory, createRouter } from 'vue-router';

import ActionsBuilder from './components/actions-builder.vue';
import ApplyToHistoryDialog from './components/apply-to-history-dialog.vue';
import ConditionRow from './components/condition-row.vue';
import ConditionsBuilder from './components/conditions-builder.vue';
import PreviewPanel from './components/preview-panel.vue';
import Editor from './editor.vue';

vi.mock('@/api/transaction-automations', async (importOriginal) => ({
  ...(await importOriginal<typeof automationsApi>()),
  loadTransactionAutomations: vi.fn(),
  createTransactionAutomation: vi.fn(),
  updateTransactionAutomation: vi.fn(),
  previewTransactionAutomation: vi.fn(),
  applyAutomationToHistory: vi.fn(),
}));
vi.mock('@/api/account-groups', async (importOriginal) => ({
  ...(await importOriginal<typeof accountGroupsApi>()),
  loadAccountGroups: vi.fn().mockResolvedValue([]),
}));
vi.mock('@/api/bank-data-providers', async (importOriginal) => ({
  ...(await importOriginal<typeof bankProvidersApi>()),
  listConnections: vi.fn().mockResolvedValue([]),
}));
vi.mock('@/api/payees', async (importOriginal) => ({
  ...(await importOriginal<typeof payeesApi>()),
  loadPayeeLookup: vi.fn().mockResolvedValue([]),
}));

// jsdom ships neither; tooltips read hover capability and radix primitives observe sizes.
vi.stubGlobal(
  'matchMedia',
  vi.fn((query: string) => ({
    matches: false,
    media: query,
    onchange: null,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    addListener: vi.fn(),
    removeListener: vi.fn(),
    dispatchEvent: vi.fn(),
  })),
);
vi.stubGlobal(
  'ResizeObserver',
  class {
    observe() {}
    unobserve() {}
    disconnect() {}
  },
);

const loadMock = vi.mocked(automationsApi.loadTransactionAutomations);
const createMock = vi.mocked(automationsApi.createTransactionAutomation);
const updateMock = vi.mocked(automationsApi.updateTransactionAutomation);
const previewMock = vi.mocked(automationsApi.previewTransactionAutomation);
const applyMock = vi.mocked(automationsApi.applyAutomationToHistory);

const CATEGORY = dataMocks.USER_CATEGORIES[0]!;

const RULE: TransactionAutomationModel = {
  id: 'rule-1' as TransactionAutomationModel['id'],
  userId: dataMocks.USER.id,
  name: 'Salary',
  isEnabled: false,
  position: 0,
  conditions: {
    match: 'any',
    items: [
      {
        field: 'amount',
        operator: 'between',
        value: { min: 4500, max: 5500 },
        currency: { mode: 'specific', code: 'EUR' },
      },
      { field: 'transactionType', operator: 'equals', value: TRANSACTION_TYPES.expense },
    ],
  },
  actions: [
    { type: 'set_category', categoryId: CATEGORY.id },
    { type: 'set_note', mode: 'append', value: 'Payroll' },
  ],
  matchCount: 0,
  lastMatchedAt: null,
  pausedReason: null,
  createdAt: '2026-01-01T00:00:00.000Z',
  updatedAt: '2026-01-01T00:00:00.000Z',
};

// Only interpolated messages need real text: `i18n-t` mounts its slots from the placeholders.
const i18n = createI18n({
  legacy: false,
  locale: 'en',
  missingWarn: false,
  fallbackWarn: false,
  messages: { en: { automations: { editor: { conditionsHeader: 'Match {match} of these conditions' } } } },
});

const Stub = { template: '<div />' };

// Rendered through RouterView so useRoute params and onBeforeRouteLeave behave as in the app.
const mountEditor = async ({
  path,
  attach = false,
  stubHistory = false,
}: {
  path: string;
  attach?: boolean;
  stubHistory?: boolean;
}) => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/transactions/automations', name: ROUTES_NAMES.automations, component: Stub },
      { path: '/mock-optimizations', name: ROUTES_NAMES.optimizations, component: Stub },
      { path: '/transactions/automations/new', name: ROUTES_NAMES.automationCreate, component: Editor },
      { path: '/transactions/automations/:id', name: ROUTES_NAMES.automationDetails, component: Editor, props: true },
    ],
  });
  await router.push(path);

  const pinia = createTestingPinia({
    createSpy: vi.fn,
    initialState: {
      user: { user: dataMocks.USER },
      currencies: {
        currencies: dataMocks.USER_CURRENCIES,
        systemCurrencies: dataMocks.SYSTEM_CURRENCIES,
        baseCurrency: { ...dataMocks.USER_BASE_CURRENCY, currencyCode: 'IDR' },
      },
      categories: { categories: dataMocks.USER_CATEGORIES },
    },
  });
  // Stubbed actions return undefined; the editor chains `.catch` on this one.
  vi.mocked(useTagsStore(pinia).loadTags).mockResolvedValue();

  const wrapper = mount(defineComponent({ render: () => h(RouterView) }), {
    attachTo: attach ? document.body : undefined,
    global: {
      stubs: stubHistory
        ? { ApplyToHistoryDialog: { props: ['open', 'rule'], template: '<div data-test="synthetic-history-mount" />' } }
        : {},
      plugins: [
        pinia,
        [VueQueryPlugin, { queryClient: new QueryClient({ defaultOptions: { queries: { retry: false } } }) }],
        router,
        i18n,
      ],
    },
  });
  await flushPromises();

  return { wrapper, router };
};

const nameInput = ({ wrapper }: { wrapper: VueWrapper }) =>
  wrapper.find<HTMLInputElement>('input[placeholder="automations.editor.namePlaceholder"]');

const clickButton = async ({ wrapper, text }: { wrapper: VueWrapper; text: string }) => {
  const button = wrapper.findAll('button').find((candidate) => candidate.text() === text);
  expect(button, `button "${text}"`).toBeDefined();
  await button!.trigger('click');
  await flushPromises();
};

const isActivePill = ({ wrapper, value }: { wrapper: VueWrapper; value: string }) =>
  wrapper.find(`button[data-value="${value}"]`).classes().includes('text-foreground');

describe('automation editor', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    loadMock.mockResolvedValue([]);
    createMock.mockResolvedValue(RULE);
    updateMock.mockResolvedValue(RULE);
    previewMock.mockResolvedValue({ matchedCount: 0, scannedCount: 0, settledCount: 0, matches: [] });
  });

  it('create: sends the assembled payload and returns to the list', async () => {
    const { wrapper, router } = await mountEditor({ path: '/transactions/automations/new' });

    await nameInput({ wrapper }).setValue('  Groceries  ');
    await wrapper.find('[role="switch"]').trigger('click');

    const keyword = wrapper.find('input[placeholder="automations.editor.keywordPlaceholder"]');
    await keyword.setValue('biedronka');
    await keyword.trigger('keydown', { key: 'Enter' });

    await clickButton({ wrapper, text: 'automations.editor.addCondition' });
    await clickButton({ wrapper, text: 'automations.editor.matchAny' });
    wrapper.findAllComponents(ConditionRow)[1]!.vm.$emit('update:field', 'amount');
    await flushPromises();
    await wrapper.get('input[inputmode="decimal"]').setValue('50');

    wrapper.findComponent(CategorySelectField).vm.$emit('update:modelValue', CATEGORY);
    await flushPromises();

    await wrapper.get('form').trigger('submit');
    await flushPromises();

    expect(updateMock).not.toHaveBeenCalled();
    expect(createMock).toHaveBeenCalledTimes(1);
    expect(createMock.mock.calls[0]![0]).toEqual({
      payload: {
        name: 'Groceries',
        isEnabled: false,
        conditions: {
          match: 'any',
          items: [
            { field: 'note', operator: 'contains_any', value: ['biedronka'] },
            { field: 'amount', operator: 'gte', value: { min: 50 }, currency: { mode: 'base' } },
          ],
        },
        actions: [{ type: 'set_category', categoryId: CATEGORY.id }],
      },
    });
    expect(router.currentRoute.value.name).toBe(ROUTES_NAMES.automations);
  });

  it('edit: loads the existing rule and requires a meaningful change before saving', async () => {
    loadMock.mockResolvedValue([RULE]);
    const { wrapper } = await mountEditor({ path: `/transactions/automations/${RULE.id}` });

    expect(nameInput({ wrapper }).element.value).toBe('Salary');
    expect(wrapper.find('[role="switch"]').attributes('aria-checked')).toBe('false');
    expect(isActivePill({ wrapper, value: 'any' })).toBe(true);

    const rows = wrapper.findAllComponents(ConditionRow);
    expect(rows).toHaveLength(2);
    expect(rows[0]!.props('modelValue')).toEqual(RULE.conditions.items[0]);
    expect(rows[1]!.props('modelValue')).toEqual(RULE.conditions.items[1]);
    expect(wrapper.findAll<HTMLInputElement>('input[inputmode="decimal"]').map((input) => input.element.value)).toEqual(
      ['4.500', '5.500'],
    );
    expect(isActivePill({ wrapper, value: TRANSACTION_TYPES.expense })).toBe(true);

    expect(wrapper.findComponent(CategorySelectField).props('modelValue')).toMatchObject({ id: CATEGORY.id });
    expect(wrapper.text()).toContain(CATEGORY.name);
    expect(isActivePill({ wrapper, value: 'append' })).toBe(true);
    expect(
      wrapper.find<HTMLInputElement>('input[placeholder="automations.editor.notePlaceholder"]').element.value,
    ).toBe('Payroll');

    const save = wrapper.findAll('button').find((button) => button.text() === 'common.actions.save')!;
    expect(save.attributes()).toHaveProperty('disabled');
    await wrapper.get('form').trigger('submit');
    expect(updateMock).not.toHaveBeenCalled();
    await nameInput({ wrapper }).setValue('Salary deposits');
    expect(save.attributes()).not.toHaveProperty('disabled');
    await wrapper.get('form').trigger('submit');
    await flushPromises();

    expect(createMock).not.toHaveBeenCalled();
    expect(updateMock).toHaveBeenCalledTimes(1);
    expect(updateMock.mock.calls[0]![0]).toEqual({
      id: RULE.id,
      payload: {
        name: 'Salary deposits',
        isEnabled: RULE.isEnabled,
        conditions: RULE.conditions,
        actions: RULE.actions,
      },
    });
  });

  it('shares one canonical interpretation between a clean hydrated rule and the next persisted edit', async () => {
    const condition = { field: 'note', operator: 'contains_any', value: ['  payroll  '] } as const;
    const saved: TransactionAutomationModel = {
      ...RULE,
      conditions: { match: 'any', items: [{ ...condition, value: [...condition.value] }] },
    };
    const sourceBefore = JSON.stringify(saved);
    loadMock.mockResolvedValue([saved]);
    const { wrapper, router } = await mountEditor({ path: `/transactions/automations/${saved.id}` });

    try {
      const save = () => wrapper.get<HTMLButtonElement>('button[type="submit"]');
      const history = () => wrapper.get<HTMLButtonElement>('button[aria-label="automations.applyToHistory.trigger"]');

      expect(save().element.disabled).toBe(true);
      expect(history().element.disabled).toBe(false);
      await nameInput({ wrapper }).setValue('  Salary  ');
      wrapper.getComponent(ConditionsBuilder).vm.$emit('update:modelValue', {
        match: 'all',
        items: [{ ...condition, value: ['payroll'] }],
      });
      await flushPromises();
      expect(save().element.disabled).toBe(true);
      expect(history().element.disabled).toBe(false);
      await wrapper.get('form').trigger('submit');
      expect(updateMock).not.toHaveBeenCalled();

      await nameInput({ wrapper }).setValue('  Updated salary  ');
      expect(save().element.disabled).toBe(false);
      expect(history().element.disabled).toBe(true);
      await wrapper.get('form').trigger('submit');
      await flushPromises();
      expect(updateMock).toHaveBeenCalledTimes(1);
      expect(updateMock.mock.calls[0]?.[0]).toEqual({
        id: saved.id,
        payload: {
          name: 'Updated salary',
          isEnabled: saved.isEnabled,
          conditions: { match: 'all', items: [{ ...condition, value: ['payroll'] }] },
          actions: saved.actions,
        },
      });
      expect(router.currentRoute.value.name).toBe(ROUTES_NAMES.automations);
      expect(JSON.stringify(saved)).toBe(sourceBefore);
      expect(createMock).not.toHaveBeenCalled();
      expect(previewMock).not.toHaveBeenCalled();
      expect(applyMock).not.toHaveBeenCalled();
    } finally {
      wrapper.unmount();
    }
  });

  it('create: an invalid form shows errors and never calls the API', async () => {
    const { wrapper } = await mountEditor({ path: '/transactions/automations/new' });

    const save = wrapper.findAll('button').find((button) => button.text() === 'common.actions.save')!;
    expect(save.attributes()).toHaveProperty('disabled');
    await wrapper.get('form').trigger('focusout');
    await wrapper.get('form').trigger('submit');
    expect(createMock).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('automations.editor.errors.nameRequired');
  });

  it('inspects only valid draft chips and gates conditions-only preview without saving', async () => {
    const { wrapper, router } = await mountEditor({ path: '/transactions/automations/new' });
    try {
      const button = (label: string) => wrapper.findAll('button').find((candidate) => candidate.text() === label)!;
      const toggle = button('automations.editor.steps.preview');
      const run = button('automations.editor.preview.run');
      const id = toggle.attributes('aria-controls');
      const panel = () => wrapper.get(`[id="${id}"]`);
      const summary = () =>
        wrapper.findAll('h2').find((heading) => heading.text() === 'automations.guide.summaryTitle')!.element
          .parentElement!;
      expect(id).toBeTruthy();
      expect(toggle.attributes('aria-expanded')).toBe('false');
      expect(panel().classes()).toContain('grid-rows-[0fr]');
      expect(run.attributes('disabled')).toBeDefined();
      expect(summary().parentElement?.parentElement?.classList.contains('grid-rows-[0fr]')).toBe(true);
      await clickButton({ wrapper, text: 'automations.editor.steps.preview' });
      expect(toggle.attributes('aria-expanded')).toBe('true');
      expect(panel().classes()).toContain('grid-rows-[1fr]');
      expect(previewMock).not.toHaveBeenCalled();

      wrapper.findComponent(ConditionsBuilder).vm.$emit('update:modelValue', {
        match: 'any',
        items: [{ field: 'note', operator: 'contains_any', value: ['  coffee  ', '  ', 'market'] }],
      });
      await flushPromises();
      expect(run.attributes('disabled')).toBeUndefined();
      // Preview requires valid conditions, not valid actions; recap needs both sides.
      expect(summary().parentElement?.parentElement?.classList.contains('grid-rows-[0fr]')).toBe(true);
      wrapper.findComponent(ActionsBuilder).vm.$emit('update:modelValue', [
        { type: 'set_category', categoryId: null },
        { type: 'set_note', mode: 'append', value: 'Visible action' },
      ]);
      await flushPromises();
      expect(summary().parentElement?.parentElement?.classList.contains('grid-rows-[1fr]')).toBe(true);
      expect(summary().textContent).toContain('coffee');
      expect(summary().textContent).toContain('Visible action');
      expect(summary().textContent).not.toContain('automations.editor.errors.categoryRequired');
      expect(previewMock).not.toHaveBeenCalled();

      await clickButton({ wrapper, text: 'automations.editor.preview.run' });
      expect(previewMock).toHaveBeenCalledTimes(1);
      expect(previewMock.mock.calls[0]![0]).toEqual({
        conditions: {
          match: 'all',
          items: [{ field: 'note', operator: 'contains_any', value: ['coffee', 'market'] }],
        },
      });
      expect(createMock).not.toHaveBeenCalled();
      expect(updateMock).not.toHaveBeenCalled();
      expect(applyMock).not.toHaveBeenCalled();
      expect(router.currentRoute.value.name).toBe(ROUTES_NAMES.automationCreate);
    } finally {
      wrapper.unmount();
    }
  });

  it('retains current preview across collapse and flags stale results with no automatic request', async () => {
    loadMock.mockResolvedValue([RULE]);
    const pending = Promise.withResolvers<AutomationPreviewResult>();
    previewMock.mockReturnValueOnce(pending.promise);
    const { wrapper } = await mountEditor({ path: `/transactions/automations/${RULE.id}` });
    try {
      await clickButton({ wrapper, text: 'automations.editor.steps.preview' });
      const panel = wrapper.getComponent(PreviewPanel).vm.$.uid;
      await clickButton({ wrapper, text: 'automations.editor.preview.run' });
      const run = wrapper.findAll('button').find((candidate) => candidate.text() === 'automations.editor.preview.run')!;
      await vi.waitFor(() => expect(run.attributes('disabled')).toBeDefined());
      expect(previewMock).toHaveBeenCalledTimes(1);

      await clickButton({ wrapper, text: 'automations.editor.steps.preview' });
      expect(wrapper.getComponent(PreviewPanel).vm.$.uid).toBe(panel);
      pending.resolve({
        matchedCount: 1,
        scannedCount: 4,
        settledCount: 0,
        matches: [dataMocks.buildSystemExpenseTransaction({ note: 'Synthetic preview result' })],
      });
      await vi.waitFor(() => expect(wrapper.text()).toContain('automations.editor.preview.notApplied'));
      await clickButton({ wrapper, text: 'automations.editor.steps.preview' });
      expect(wrapper.getComponent(PreviewPanel).vm.$.uid).toBe(panel);
      expect(wrapper.text()).toContain('Payroll');
      expect(wrapper.text()).not.toContain('automations.editor.preview.stale');

      wrapper
        .findComponent(ActionsBuilder)
        .vm.$emit('update:modelValue', [{ type: 'set_note', mode: 'append', value: 'Updated local action' }]);
      await vi.waitFor(() => expect(wrapper.text()).toContain('automations.editor.preview.stale'));
      expect(wrapper.getComponent(PreviewPanel).text()).toContain('Payroll');
      expect(wrapper.getComponent(PreviewPanel).text()).not.toContain('Updated local action');
      expect(previewMock).toHaveBeenCalledTimes(1);
      expect(createMock).not.toHaveBeenCalled();
      expect(updateMock).not.toHaveBeenCalled();
      expect(applyMock).not.toHaveBeenCalled();
    } finally {
      wrapper.unmount();
    }
  });

  it('keeps the create header accessible and replaces the route only for the optimizations roundtrip', async () => {
    const { wrapper, router } = await mountEditor({
      path: '/transactions/automations/new?from=optimizations',
      attach: true,
      stubHistory: true,
    });
    try {
      const header = wrapper.get('header');
      const heading = header.get('h1');
      const link = header.get<HTMLAnchorElement>('a[aria-label="automations.editor.backToOptimizations"]');
      const roleStatus = header.get('[role="status"]');
      expect(heading.text()).toBe('automations.editor.titleNew');
      expect(roleStatus.attributes('aria-atomic')).toBe('true');
      expect(roleStatus.text()).toBe('');
      expect(link.attributes('href')).toBe('/mock-optimizations?applyRules=1');
      expect(header.find('button[aria-label="automations.applyToHistory.trigger"]').exists()).toBe(false);
      expect(header.get('button[aria-label="automations.guide.title"]').element.tagName).toBe('BUTTON');
      link.element.focus();
      expect(document.activeElement).toBe(link.element);

      const replace = vi.spyOn(router, 'replace');
      await link.trigger('click');
      await vi.waitFor(() => expect(router.currentRoute.value.name).toBe(ROUTES_NAMES.optimizations));
      expect(replace).toHaveBeenCalledExactlyOnceWith({
        name: ROUTES_NAMES.optimizations,
        query: { applyRules: '1' },
      });
      expect(router.currentRoute.value.query.applyRules).toBe('1');
      expect(createMock).not.toHaveBeenCalled();
      expect(updateMock).not.toHaveBeenCalled();
      expect(previewMock).not.toHaveBeenCalled();
      expect(applyMock).not.toHaveBeenCalled();
    } finally {
      wrapper.unmount();
    }
  });

  it('keeps the edit-header history mount clean-only, announces a dirty draft and preserves the leave guard', async () => {
    loadMock.mockResolvedValue([RULE]);
    const { wrapper, router } = await mountEditor({
      path: `/transactions/automations/${RULE.id}`,
      attach: true,
      stubHistory: true,
    });
    try {
      const header = wrapper.get('header');
      const back = header.get<HTMLAnchorElement>('a[aria-label="automations.editor.back"]');
      const history = header.get<HTMLButtonElement>('button[aria-label="automations.applyToHistory.trigger"]');
      const status = header.get('[role="status"]');
      const draft = nameInput({ wrapper });
      expect(header.get('h1').text()).toBe('automations.editor.titleEdit');
      expect(back.attributes('href')).toBe('/transactions/automations');
      expect(history.element.disabled).toBe(false);
      expect(wrapper.findComponent(ApplyToHistoryDialog).exists()).toBe(false);
      history.element.focus();
      expect(document.activeElement).toBe(history.element);
      await history.trigger('click');
      const opened = wrapper.getComponent(ApplyToHistoryDialog);
      expect(opened.props()).toMatchObject({ open: true, rule: { id: RULE.id, name: RULE.name } });
      expect(previewMock).not.toHaveBeenCalled();
      opened.vm.$emit('update:open', false);
      await flushPromises();
      expect(opened.props()).toMatchObject({ open: false });
      opened.vm.$emit('closed');
      await flushPromises();
      expect(wrapper.findComponent(ApplyToHistoryDialog).exists()).toBe(false);

      draft.element.focus();
      await draft.setValue('Synthetic unsaved title');
      expect(document.activeElement).toBe(draft.element);
      expect(header.get<HTMLButtonElement>('button[aria-label="automations.applyToHistory.trigger"]').element).toBe(
        history.element,
      );
      expect(history.element.disabled).toBe(true);
      expect(status.text()).toBe('automations.editor.dirtyStatus');
      expect(header.get('[aria-hidden="true"].grid').classes()).toContain('grid-rows-[1fr]');
      await history.trigger('click');
      expect(wrapper.findComponent(ApplyToHistoryDialog).exists()).toBe(false);

      await back.trigger('click');
      const alert = () => document.body.querySelector<HTMLElement>('[role="alertdialog"][data-state="open"]');
      await vi.waitFor(() => expect(alert()).not.toBeNull());
      expect(router.currentRoute.value.params.id).toBe(RULE.id);
      expect(alert()?.textContent).toContain('automations.editor.unsaved.title');
      const cancel = [...alert()!.querySelectorAll('button')].find(
        (button) => button.textContent?.trim() === 'common.actions.cancel',
      );
      expect(cancel).toBeDefined();
      cancel!.click();
      await vi.waitFor(() => expect(alert()).toBeNull());
      expect(draft.element.value).toBe('Synthetic unsaved title');
      await draft.setValue(RULE.name);
      expect(history.element.disabled).toBe(false);
      expect(status.text()).toBe('');

      await back.trigger('click');
      await vi.waitFor(() => expect(router.currentRoute.value.name).toBe(ROUTES_NAMES.automations));
      expect(createMock).not.toHaveBeenCalled();
      expect(updateMock).not.toHaveBeenCalled();
      expect(previewMock).not.toHaveBeenCalled();
      expect(applyMock).not.toHaveBeenCalled();
    } finally {
      wrapper.unmount();
    }
  });
});
