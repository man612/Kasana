import { addSuggestedBudgetLines, archiveBudgetPlanLine, deleteBudgetLineGroup } from '@/api/budget-plans';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import type {
  BudgetPlanLineEntry,
  BudgetPlanPeriodView,
  BudgetPlanPeriodViewLine,
  BudgetSuggestionAnswers,
  RecordId,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { defineComponent, h } from 'vue';
import { createI18n } from 'vue-i18n';

import { groupLines } from '../helpers';
import BudgetLinesGrid from './budget-lines-grid.vue';
import SuggestionWizard from './suggestion-wizard.vue';

vi.mock('@/api/budget-plans', () => ({
  addSuggestedBudgetLines: vi.fn(),
  archiveBudgetPlanLine: vi.fn(),
  deleteBudgetLineGroup: vi.fn(),
}));
vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (amount: number) => `Rp ${amount}`,
    formatShortBaseCurrency: ({ amount }: { amount: number }) => `Rp ${amount}`,
  }),
}));
const { isReached } = vi.hoisted(() => ({ isReached: vi.fn<() => boolean>() }));
vi.mock('@/composable/use-ai-allowance', () => ({ useAiAllowance: () => ({ isReached }) }));
vi.mock('@/composable/use-date-locale', () => ({ useDateLocale: () => ({ format: vi.fn() }) }));

const groupId = '00000000-0000-4000-8000-000000000001' as RecordId;
const emptyGroupId = '00000000-0000-4000-8000-000000000002' as RecordId;
const line = ({
  id,
  group,
  sortOrder,
  assigned,
  activity,
}: {
  id: string;
  group: string | null;
  sortOrder: number;
  assigned: number;
  activity: number;
}): BudgetPlanPeriodViewLine => ({
  lineId: id,
  name: id,
  groupId: group,
  sortOrder,
  categoryIds: [],
  assigned,
  poolAssigned: assigned,
  assignedSource: 'override',
  activity,
  carriedIn: 0,
  available: assigned + activity,
  carryPolicy: 'floor',
  goal: null,
});
const view: BudgetPlanPeriodView = {
  period: { id: 'period-1', startDate: '2026-12-01', endDate: '2027-01-01', isCurrent: true },
  header: { totalAssigned: 750, totalActivity: -800, totalAvailable: -50, totalCarriedIn: 0 },
  groups: [
    { id: groupId, name: 'Tagihan', sortOrder: 0 },
    { id: emptyGroupId, name: 'Kosong', sortOrder: 1 },
  ],
  lines: [
    line({ id: 'listrik', group: groupId, sortOrder: 2, assigned: 200, activity: -300 }),
    line({ id: 'misc', group: null, sortOrder: 0, assigned: 50, activity: 0 }),
    line({ id: 'sewa', group: groupId, sortOrder: 1, assigned: 500, activity: -500 }),
  ],
  pool: null,
  unbudgeted: [],
  goals: null,
  coverage: null,
};
const archived: BudgetPlanLineEntry = {
  id: 'archived-1',
  name: 'Arsip',
  sortOrder: 0,
  groupId: null,
  categoryIds: [],
  activeFrom: '2026-01-01',
  activeUntil: '2026-02-01',
};

function setup({ allowanceReached = false } = {}) {
  isReached.mockReturnValue(allowanceReached);
  const client = new QueryClient();
  const wrapper = mount(BudgetLinesGrid, {
    attachTo: document.body,
    props: {
      planId: 'plan-1',
      accountIds: [],
      view,
      groupedRows: groupLines({ lines: view.lines, groups: view.groups }),
      archivedLines: [archived],
      historyLineIds: new Set<string>(),
      liveGroupIds: new Set([groupId]),
      selectedIds: ['sewa'],
      selectionAvailable: -100,
      stateOf: ({ lineIds }) => (lineIds.includes('sewa') ? 'indeterminate' : false),
      unit: 'month',
      rowBars: 'none',
      narrow: false,
      selectMode: false,
    },
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient: client }],
        createI18n({
          legacy: false,
          locale: 'id',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            id: {
              budgetPlans: {
                archivedLines: { trigger: 'Arsip ({count})' },
                groups: {
                  collapse: 'Tutup {name}',
                  expand: 'Buka {name}',
                  selectLines: 'Pilih {name}',
                  addLine: 'Tambah ke {name}',
                  actions: 'Opsi grup',
                  delete: 'Hapus grup',
                  edit: 'Ubah nama',
                },
                grid: { assigned: 'Alokasi', activity: 'Aktivitas', available: 'Tersedia', addLine: 'Tambah baris' },
              },
            },
          },
        }),
      ],
      stubs: {
        ArchivedLinesDialog: { props: ['open', 'lines'], template: '<output data-archive :data-open="open" />' },
        ResponsiveAlertDialog: true,
        ResponsiveDialog: { props: ['open'], template: '<section v-if="open"><slot name="title" /><slot /></section>' },
        DesktopOnlyTooltip: { inheritAttrs: false, template: '<slot />' },
        ResponsiveMenu: {
          props: ['open'],
          template: '<span data-menu :data-open="open"><slot name="trigger" /><slot v-if="open" /></span>',
        },
        BudgetGridLine: defineComponent({
          props: { line: { type: Object, required: true } },
          setup: (props) => () => h('div', { 'data-row': props.line.lineId }),
        }),
        DeleteLineDialog: true,
        GroupNameDialog: true,
        GoalEditorDialog: true,
        SuggestionWizard: true,
        AiUsageBadge: true,
      },
    },
  });
  const rowOrder = () => wrapper.findAll('[data-row]').map((row) => row.attributes('data-row'));
  const checkGroup = () => wrapper.get('[aria-label="Pilih Tagihan"]');
  const groupRow = () => wrapper.get('button[aria-label="Tutup Tagihan"]').element.closest('div.border-t')!;
  return {
    wrapper,
    client,
    rowOrder,
    checkGroup,
    groupRow,
    dispose: () => {
      wrapper.unmount();
      client.clear();
    },
  };
}

beforeEach(() => {
  localStorage.clear();
  vi.clearAllMocks();
});

it('preserves native group cells, signed amounts, collapse and selection order in both layouts', async () => {
  const { wrapper, rowOrder, checkGroup, groupRow, dispose } = setup();
  try {
    expect(rowOrder()).toEqual(['misc', 'listrik', 'sewa']);
    expect(
      Array.from(groupRow().children)
        .slice(2, 5)
        .map((cell) => cell.textContent),
    ).toEqual(['Rp 700', 'Rp -800', 'Rp -100']);
    expect(checkGroup().attributes('aria-checked')).toBe('mixed');
    expect(wrapper.get('[aria-label="Pilih Kosong"]').attributes('disabled')).toBeDefined();

    const toggle = wrapper.get<HTMLButtonElement>('[aria-label="Tutup Tagihan"]');
    toggle.element.focus();
    toggle.element.dispatchEvent(new MouseEvent('click', { detail: 0, bubbles: true }));
    await wrapper.vm.$nextTick();
    expect(document.activeElement).toBe(toggle.element);
    expect(toggle.attributes('aria-expanded')).toBe('false');
    expect(rowOrder()).toEqual(['misc']);
    await checkGroup().trigger('click');
    expect(wrapper.emitted('toggleMany')).toEqual([[['listrik', 'sewa']]]);

    await wrapper.setProps({ narrow: true });
    expect(wrapper.find('[aria-label="Pilih Tagihan"]').exists()).toBe(false);
    expect(rowOrder()).toEqual(['misc']);
    expect(wrapper.text()).toContain('AlokasiRp 700');
    expect(wrapper.text()).toContain('TersediaRp -100');
    expect(wrapper.text()).not.toContain('Rp -800');
    await wrapper.setProps({ selectMode: true });
    await checkGroup().trigger('click');
    expect(wrapper.emitted('toggleMany')).toEqual([[['listrik', 'sewa']], [['listrik', 'sewa']]]);
    await wrapper.get('[aria-label="Buka Tagihan"]').trigger('click');
    expect(rowOrder()).toEqual(['misc', 'listrik', 'sewa']);
    expect(addSuggestedBudgetLines).not.toHaveBeenCalled();
    expect(archiveBudgetPlanLine).not.toHaveBeenCalled();
    expect(deleteBudgetLineGroup).not.toHaveBeenCalled();
  } finally {
    dispose();
  }
});

it('keeps menu and archive ownership on the grid without promoting a read into a write', async () => {
  const { wrapper, groupRow, dispose } = setup();
  try {
    const menuEvent = new MouseEvent('contextmenu', { bubbles: true, cancelable: true });
    groupRow().dispatchEvent(menuEvent);
    await wrapper.vm.$nextTick();
    expect(menuEvent.defaultPrevented).toBe(true);
    expect(wrapper.findAll('[data-menu][data-open="true"]')).toHaveLength(1);
    expect(
      wrapper
        .get('[data-menu][data-open="true"]')
        .findAll('button')
        .find((button) => button.text() === 'Hapus grup')
        ?.attributes('disabled'),
    ).toBeDefined();

    await wrapper.setProps({ narrow: true });
    expect(wrapper.findAll('[data-menu][data-open="true"]')).toHaveLength(0);
    const mobileMenuEvent = new MouseEvent('contextmenu', { bubbles: true, cancelable: true });
    groupRow().dispatchEvent(mobileMenuEvent);
    await wrapper.vm.$nextTick();
    expect(mobileMenuEvent.defaultPrevented).toBe(true);
    expect(wrapper.findAll('[data-menu][data-open="true"]')).toHaveLength(1);
    const add = wrapper
      .get('[data-menu][data-open="true"]')
      .findAll('button')
      .find((button) => button.text() === 'Tambah baris');
    if (!add) throw new Error('Expected mobile group action');
    await add.trigger('click');
    expect(wrapper.emitted('addLine')).toEqual([[groupId]]);
    expect(wrapper.findAll('[data-menu][data-open="true"]')).toHaveLength(0);

    await wrapper.get('button[aria-haspopup="dialog"]').trigger('click');
    expect(wrapper.get('[data-archive]').attributes('data-open')).toBe('true');
    expect(addSuggestedBudgetLines).not.toHaveBeenCalled();
    expect(archiveBudgetPlanLine).not.toHaveBeenCalled();
    expect(deleteBudgetLineGroup).not.toHaveBeenCalled();
  } finally {
    dispose();
  }
});

it.each([false, true])(
  'keeps empty-grid period and suggestion intents separate from allowance and writes (reached=%s)',
  async (allowanceReached) => {
    const { wrapper, dispose } = setup({ allowanceReached });
    try {
      const historical = { ...view, period: { ...view.period, isCurrent: false }, groups: [], lines: [] };
      const current = { ...historical, period: view.period };
      const noRows = groupLines({ lines: [], groups: [] });
      const findSuggest = () =>
        wrapper
          .findAll<HTMLButtonElement>('button')
          .find((button) => button.text() === 'budgetPlans.grid.addSuggested');

      await wrapper.setProps({ view: historical, groupedRows: noRows });
      expect(wrapper.text()).toContain('budgetPlans.grid.noLines');
      expect(wrapper.get('a').attributes('href')).toBe('/panduan.html');
      expect(findSuggest()).toBeUndefined();
      expect(wrapper.find('ai-usage-badge-stub').exists()).toBe(false);
      await wrapper.get('button[aria-haspopup="dialog"]').trigger('click');
      expect(wrapper.get('[data-archive]').attributes('data-open')).toBe('true');
      expect(addSuggestedBudgetLines).not.toHaveBeenCalled();

      await wrapper.setProps({ view: current });
      expect(wrapper.find('ai-usage-badge-stub').exists()).toBe(true);
      expect(wrapper.text().includes('budgetPlans.create.askQuestionsNeedsAi')).toBe(allowanceReached);
      const suggest = findSuggest();
      if (!suggest) throw new Error('Expected a suggestion action for the current period');
      const pending = Promise.withResolvers<Awaited<ReturnType<typeof addSuggestedBudgetLines>>>();
      if (allowanceReached) vi.mocked(addSuggestedBudgetLines).mockReturnValueOnce(pending.promise);
      await suggest.trigger('click');
      await flushPromises();

      if (allowanceReached) {
        expect(addSuggestedBudgetLines).toHaveBeenCalledTimes(1);
        expect(vi.mocked(addSuggestedBudgetLines).mock.calls[0]?.[0]).toEqual({ planId: 'plan-1', answers: undefined });
        expect(suggest.element.disabled).toBe(true);
        expect(wrapper.find('suggestion-wizard-stub').exists()).toBe(false);
        pending.resolve({ created: 0 });
        await flushPromises();
        expect(suggest.element.disabled).toBe(false);
      } else {
        expect(addSuggestedBudgetLines).not.toHaveBeenCalled();
        expect(wrapper.find('suggestion-wizard-stub').exists()).toBe(true);
      }
      expect(archiveBudgetPlanLine).not.toHaveBeenCalled();
      expect(deleteBudgetLineGroup).not.toHaveBeenCalled();
    } finally {
      dispose();
    }
  },
);

it('keeps the active suggestion session through a populated view refresh and retries only on explicit submit', async () => {
  const { wrapper, client, dispose } = setup();
  const invalidate = vi.spyOn(client, 'invalidateQueries');
  const answers = { focusCategoryIds: ['synthetic-category'], subscriptions: 'few' } satisfies BudgetSuggestionAnswers;
  const failed = Promise.withResolvers<Awaited<ReturnType<typeof addSuggestedBudgetLines>>>();
  const recovered = Promise.withResolvers<Awaited<ReturnType<typeof addSuggestedBudgetLines>>>();
  const mutate = vi.mocked(addSuggestedBudgetLines);
  mutate.mockReturnValueOnce(failed.promise).mockReturnValueOnce(recovered.promise);
  try {
    const empty = { ...view, groups: [], lines: [] };
    await wrapper.setProps({
      view: empty,
      groupedRows: groupLines({ lines: [], groups: [] }),
      accountIds: ['synthetic-account'],
    });
    const suggest = wrapper.findAll('button').find((button) => button.text() === 'budgetPlans.grid.addSuggested');
    if (!suggest) throw new Error('Expected a suggestion action on the current empty period');
    await suggest.trigger('click');
    const wizard = () => wrapper.getComponent(SuggestionWizard);
    const session = wizard().vm;
    expect(wizard().props('accountIds')).toEqual(['synthetic-account']);
    expect(mutate).not.toHaveBeenCalled();

    session.$emit('submit', answers);
    await flushPromises();
    expect(wizard().props('isSubmitting')).toBe(true);
    const payload = { planId: 'plan-1', answers };
    expect(mutate.mock.calls.map(([variables]) => variables)).toEqual([payload]);
    expect(invalidate).not.toHaveBeenCalled();

    await wrapper.setProps({ view, groupedRows: groupLines({ lines: view.lines, groups: view.groups }) });
    expect(wizard().vm).toBe(session);
    expect(wizard().props('isSubmitting')).toBe(true);
    session.$emit('submit', answers);
    await flushPromises();
    expect(mutate).toHaveBeenCalledTimes(1);

    failed.reject(new Error('synthetic failed response'));
    await flushPromises();
    expect(wizard().vm).toBe(session);
    expect(wizard().props('isSubmitting')).toBe(false);
    expect(invalidate.mock.calls).toEqual([[{ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus }]]);

    session.$emit('submit', answers);
    await flushPromises();
    expect(mutate.mock.calls.map(([variables]) => variables)).toEqual([payload, payload]);
    recovered.resolve({ created: 1 });
    await flushPromises();
    expect(wrapper.findComponent(SuggestionWizard).exists()).toBe(false);
    expect(invalidate.mock.calls).toEqual([
      [{ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus }],
      [{ queryKey: VUE_QUERY_CACHE_KEYS.budgetPlans }],
      [{ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus }],
    ]);
    expect(archiveBudgetPlanLine).not.toHaveBeenCalled();
    expect(deleteBudgetLineGroup).not.toHaveBeenCalled();
  } finally {
    dispose();
  }
});
