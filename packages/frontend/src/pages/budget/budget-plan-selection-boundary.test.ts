import type { BudgetPlanPeriodView, BudgetPlanPeriodViewLine, RecordId } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import BudgetPlanPage from './budget-plan.vue';

const mocks = vi.hoisted(() => ({
  readModel: vi.fn(),
  measuredWidth: vi.fn(),
  selectPeriod: vi.fn(),
  openGridAction: vi.fn(),
  mutate: vi.fn(),
}));
vi.mock('./composables/use-budget-plan-data', () => ({ useBudgetPlanData: mocks.readModel }));
vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({ formatBaseCurrency: (value: number) => `IDR ${value}` }),
}));
vi.mock('@vueuse/core', async (original) => ({
  ...(await original<typeof import('@vueuse/core')>()),
  useElementSize: () => ({ width: mocks.measuredWidth(), height: { value: 0 } }),
}));
vi.mock('@/components/common/dropdown-menu', () => {
  const shell = { template: '<div><slot /></div>' };
  return {
    DropdownMenu: shell,
    DropdownMenuContent: shell,
    DropdownMenuItem: shell,
    DropdownMenuLabel: shell,
    DropdownMenuRadioGroup: shell,
    DropdownMenuRadioItem: shell,
    DropdownMenuSeparator: shell,
    DropdownMenuTrigger: shell,
  };
});
vi.mock('@/components/common/page-wrapper.vue', () => ({ default: { template: '<main><slot /></main>' } }));
vi.mock('@/components/lib/ui/tooltip', () => ({ DesktopOnlyTooltip: { template: '<div><slot /></div>' } }));
vi.mock('@/components/lib/ui/scroll-area', () => ({ ScrollArea: { template: '<div><slot /></div>' } }));
vi.mock('@/stores/categories/categories', async () => {
  const { reactive, ref: localRef } = await import('vue');
  return { useCategoriesStore: () => reactive({ categoriesMap: localRef({}) }) };
});
vi.mock('@/components/lib/ui/drawer', async () => {
  const { computed, defineComponent, h, inject, provide } = await import('vue');
  const key = Symbol('test-budget-drawer-open');
  const Drawer = defineComponent({
    name: 'SyntheticDrawer',
    props: { open: Boolean },
    emits: ['update:open'],
    setup(props, { slots }) {
      provide(
        key,
        computed(() => props.open),
      );
      return () => h('div', slots.default?.());
    },
  });
  const DrawerContent = defineComponent({
    name: 'SyntheticDrawerContent',
    emits: ['close-auto-focus'],
    setup(_, { slots }) {
      const open = inject(
        key,
        computed(() => false),
      );
      return () =>
        open.value ? h('section', { 'data-test': 'active-drawer', role: 'dialog' }, slots.default?.()) : null;
    },
  });
  return { Drawer, DrawerContent, DrawerTitle: { template: '<h2><slot /></h2>' } };
});
vi.mock('./components/assign-popover.vue', () => ({
  default: {
    name: 'SyntheticAssignment',
    props: ['planId', 'periodId', 'line'],
    data: () => ({ shown: false }),
    methods: { commit: mocks.mutate },
    template: `<article>
        <div @click="shown = true"><slot /></div>
        <div v-if="shown" role="dialog" data-test="nested-assignment">
          <input @keydown.esc="shown = false" />
          <button @click="commit">Write</button>
        </div>
      </article>`,
  },
}));
vi.mock('./components/budget-lines-grid.vue', () => ({
  default: {
    name: 'SyntheticGrid',
    props: ['view', 'groupedRows', 'selectedIds', 'selectionAvailable', 'narrow', 'selectMode'],
    emits: ['select', 'toggle', 'open-panel'],
    methods: { pickMenuAction: mocks.openGridAction },
    template: `<div data-test="synthetic-grid">
        <div v-for="line in view.lines" :key="line.lineId">
          <button :data-line="line.lineId" :aria-pressed="selectedIds.includes(line.lineId)"
            @click="$emit('select', line.lineId, $event)">{{ line.name }}</button>
          <button v-if="selectMode" :data-toggle="line.lineId" @click="$emit('toggle', { lineId: line.lineId })">Select line</button>
        </div>
        <button v-if="selectMode && selectedIds.length" data-test="breakdown" @click="$emit('open-panel', $event)">Breakdown</button>
      </div>`,
  },
}));
vi.mock('./components/budget-side-panel.vue', () => ({
  default: {
    name: 'SyntheticSidePanel',
    props: ['lines', 'view', 'drawer', 'unit', 'cadence', 'planId'],
    template: '<div><slot name="summary" /><slot name="actions" /></div>',
  },
}));
vi.mock('./components/budget-overview-stats.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/budget-plan-skeleton.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/budget-side-panel-skeleton.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/budget-summary-strip.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/budget-trial-notice.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/line-dialog.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/manage-layout-dialog.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/plan-settings-sheet.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/line-actions-menu.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/unbudgeted-activity-footer.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/period-picker.vue', () => ({
  default: {
    name: 'SyntheticPeriodPicker',
    props: ['selectedId', 'periods', 'compact'],
    emits: ['select'],
    template: '<i />',
  },
}));

const rows = (available: number): BudgetPlanPeriodViewLine[] => [
  {
    lineId: 'rent',
    name: 'Synthetic rent',
    sortOrder: 0,
    groupId: null,
    categoryIds: [],
    assigned: available,
    poolAssigned: available,
    assignedSource: 'override',
    activity: 0,
    carriedIn: 0,
    available,
    carryPolicy: 'floor',
    goal: null,
  },
  {
    lineId: 'utility',
    name: 'Synthetic utility',
    sortOrder: 1,
    groupId: null,
    categoryIds: [],
    assigned: 5000,
    poolAssigned: 5000,
    assignedSource: 'override',
    activity: 0,
    carriedIn: 0,
    available: 5000,
    carryPolicy: 'floor',
    goal: null,
  },
];
const part = (id: string, available: number): BudgetPlanPeriodView => ({
  period: { id, startDate: '2026-12-01', endDate: '2027-01-01', isCurrent: id === 'current' },
  header: { totalAssigned: available + 5000, totalAvailable: available + 5000, totalActivity: 0, totalCarriedIn: 0 },
  lines: rows(available),
  groups: [],
  pool: null,
  unbudgeted: [],
  goals: null,
  coverage: null,
});
const cleanup: Array<() => void> = [];
const nativeInert = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'inert');
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  if (!nativeInert) Reflect.deleteProperty(HTMLElement.prototype, 'inert');
});
beforeEach(() => {
  vi.resetAllMocks();
  window.localStorage.clear();
  // jsdom does not implement the browser's reflected inert property. Match its DOM
  // attribute semantics; this is not a full inert/focus behavior polyfill.
  if (!nativeInert) {
    Object.defineProperty(HTMLElement.prototype, 'inert', {
      configurable: true,
      get(this: HTMLElement) {
        return this.hasAttribute('inert');
      },
      set(this: HTMLElement, value: boolean) {
        this.toggleAttribute('inert', value);
      },
    });
  }
});

function fixture() {
  const width = ref(360);
  const view = ref(part('current', 40000));
  const period = ref('current');
  const placeholder = ref(false);
  const progress = ref<{ day: number; totalDays: number; daysLeft: number }>();
  mocks.measuredWidth.mockReturnValue(width);
  mocks.selectPeriod.mockImplementation(({ periodId }: { periodId: string }) => {
    period.value = periodId;
    placeholder.value = true;
  });
  mocks.readModel.mockReturnValue({
    planId: ref('synthetic-budget'),
    plan: ref({ plan: { name: 'Synthetic plan', cadence: 'months', carryPolicy: 'none' }, lines: [], accountIds: [] }),
    periods: ref([part('current', 0).period, part('earlier', 0).period]),
    selectedPeriodId: period,
    previousPeriod: ref(undefined),
    view,
    isViewPlaceholder: placeholder,
    hasLoadError: ref(false),
    retryLoad: vi.fn(),
    selectPeriod: mocks.selectPeriod,
    progress,
    goalUnit: ref('month'),
    archivedLines: ref([]),
    liveGroupIds: ref(new Set()),
    historyLineIds: ref(new Set()),
    pastActiveFrom: ref(undefined),
  });
  const host = document.createElement('div');
  document.body.append(host);
  const wrapper = mount(BudgetPlanPage, {
    attachTo: host,
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              budgetPlans: {
                docs: { howItWorks: 'Budgeting guide' },
                period: { dayOf: 'Day {day}/{totalDays}' },
                panel: { daysLeft: '{n} days remaining' },
              },
            },
          },
        }),
      ],
      stubs: { RouterLink: { template: '<a><slot /></a>' } },
    },
  });
  cleanup.push(() => {
    wrapper.unmount();
    host.remove();
  });
  const keyboard = async (selector: string) => {
    const item = wrapper.get(selector).element;
    item.dispatchEvent(new MouseEvent('click', { bubbles: true, detail: 0 }));
    await nextTick();
    return item;
  };
  const shell = () => wrapper.findComponent({ name: 'SyntheticDrawer' });
  const grid = () => wrapper.findComponent({ name: 'SyntheticGrid' });
  const drawerContent = () => wrapper.findComponent({ name: 'SyntheticDrawerContent' });
  const closeDrawer = async () => {
    shell().vm.$emit('update:open', false);
    await nextTick();
    const event = new Event('close-auto-focus', { cancelable: true });
    drawerContent().vm.$emit('close-auto-focus', event);
    return event;
  };
  const visiblePanel = () => wrapper.findAllComponents({ name: 'SyntheticSidePanel' });
  return { wrapper, width, view, period, placeholder, progress, shell, grid, keyboard, closeDrawer, visiblePanel };
}

describe('Budget Plan composed selection surface and native intent boundary', () => {
  it('retains row identity through nested Escape and then restores the actual narrow keyboard opener', async () => {
    const { wrapper, keyboard, shell, grid, closeDrawer } = fixture();
    const opener = await keyboard('[data-line="rent"]');
    expect(shell().props('open')).toBe(true);
    expect(grid().props('selectedIds')).toEqual(['rent']);
    expect(wrapper.findComponent({ name: 'SyntheticSidePanel' }).props()).toMatchObject({
      planId: 'synthetic-budget',
      unit: 'month',
      cadence: 'months',
      drawer: '',
    });
    const assignment = wrapper.findComponent({ name: 'SyntheticAssignment' });
    expect(assignment.props('line').lineId).toBe('rent');
    expect(assignment.props('periodId')).toBe('current');
    await wrapper.get('[data-test="active-drawer"] button').trigger('click');
    const innerField = wrapper.get('[data-test="nested-assignment"] input');
    await innerField.trigger('keydown', { key: 'Escape' });
    expect(wrapper.find('[data-test="nested-assignment"]').exists()).toBe(false);
    expect(shell().props('open')).toBe(true);
    expect(grid().props('selectedIds')).toEqual(['rent']);

    const closing = await closeDrawer();
    expect(closing.defaultPrevented).toBe(true);
    expect(document.activeElement).toBe(opener);
    expect(grid().props('selectedIds')).toEqual([]);
    expect(mocks.openGridAction).not.toHaveBeenCalled();
    expect(mocks.mutate).not.toHaveBeenCalled();
  });

  it('uses group order for ranges but preserves period view order and signed amounts in the summary', async () => {
    const { grid, keyboard, view, visiblePanel, closeDrawer } = fixture();
    const bills = '00000000-0000-4000-8000-000000000001' as RecordId;
    const memberships = '00000000-0000-4000-8000-000000000002' as RecordId;
    const orphaned = '00000000-0000-4000-8000-000000000099' as RecordId;
    const [rent, utility] = rows(16000);
    const line = (lineId: string, groupId: string | null, available: number): BudgetPlanPeriodViewLine => ({
      ...rent!,
      lineId,
      name: lineId,
      groupId,
      assigned: available,
      available,
    });
    view.value = {
      ...view.value,
      groups: [
        { id: bills, name: 'Bills', sortOrder: 0 },
        { id: memberships, name: 'Memberships', sortOrder: 1 },
      ],
      lines: [
        { ...utility!, groupId: bills },
        line('misc', null, 12000),
        line('detached', orphaned, -2500),
        { ...rent!, groupId: memberships },
      ],
    };
    await nextTick();
    await keyboard('[data-budget-select-mode-entry]');
    grid().vm.$emit('toggle', { lineId: 'misc', range: false });
    grid().vm.$emit('toggle', { lineId: 'utility', range: true });
    await nextTick();
    // Visual range: ungrouped (including deleted groups), then groups in display order.
    expect(grid().props('selectedIds')).toEqual(['misc', 'detached', 'utility']);
    expect(grid().props('selectionAvailable')).toBe(14500);

    await keyboard('[data-test="breakdown"]');
    // The summary intentionally keeps view order, not the grid's grouping order.
    expect(
      visiblePanel()[0]
        ?.props('lines')
        .map(({ lineId }: BudgetPlanPeriodViewLine) => lineId),
    ).toEqual(['utility', 'misc', 'detached']);
    await closeDrawer();

    view.value = {
      ...view.value,
      lines: [line('misc', memberships, 17000), line('utility', bills, 4000), line('detached', orphaned, -4000)],
    };
    await nextTick();
    expect(grid().props('selectedIds')).toEqual(['detached', 'utility', 'misc']);
    expect(grid().props('selectionAvailable')).toBe(17000);
    await keyboard('[data-test="breakdown"]');
    expect(
      visiblePanel()[0]
        ?.props('lines')
        .map(({ lineId }: BudgetPlanPeriodViewLine) => lineId),
    ).toEqual(['misc', 'utility', 'detached']);
    expect(mocks.mutate).not.toHaveBeenCalled();
  });

  it('keeps one selection authority from narrow to desktop and shows old-period data inert before exact readback', async () => {
    const { wrapper, width, view, period, placeholder, grid, shell, keyboard, closeDrawer, visiblePanel } = fixture();
    await keyboard('[data-budget-select-mode-entry]');
    expect(document.activeElement).toBe(wrapper.get('[data-budget-select-mode-cancel]').element);
    await keyboard('[data-toggle="rent"]');
    const opener = await keyboard('[data-test="breakdown"]');
    expect(shell().props('open')).toBe(true);
    expect(grid().props('selectionAvailable')).toBe(40000);
    const closing = await closeDrawer();
    expect(closing.defaultPrevented).toBe(true);
    expect(document.activeElement).toBe(opener);
    expect(grid().props('selectedIds')).toEqual(['rent']);

    width.value = 1240;
    await nextTick();
    expect(grid().props()).toMatchObject({ narrow: false, selectMode: false, selectedIds: ['rent'] });
    expect(
      visiblePanel().map((panel) => panel.props('lines').map((line: BudgetPlanPeriodViewLine) => line.lineId)),
    ).toEqual([['rent']]);
    wrapper.findComponent({ name: 'SyntheticPeriodPicker' }).vm.$emit('select', 'earlier');
    await nextTick();
    expect(mocks.selectPeriod).toHaveBeenCalledExactlyOnceWith({ periodId: 'earlier' });
    expect(period.value).toBe('earlier');
    expect(grid().element.closest('[inert]')).not.toBeNull();
    expect(grid().props('view').period.id).toBe('current');
    expect(grid().props('selectionAvailable')).toBe(40000);

    view.value = part('earlier', 90000);
    placeholder.value = false;
    await nextTick();
    expect(grid().element.closest('[inert]')).toBeNull();
    expect(grid().props()).toMatchObject({
      selectedIds: ['rent'],
      view: { period: { id: 'earlier' } },
      selectionAvailable: 90000,
    });
    expect(view.value.lines[0]?.assigned).toBe(90000);
    width.value = 360;
    await nextTick();
    expect(grid().props()).toMatchObject({ narrow: true, selectMode: false, selectedIds: ['rent'] });
    expect(shell().props('open')).toBe(false);
    expect(wrapper.find('[data-budget-select-mode-entry]').exists()).toBe(true);
    expect(mocks.openGridAction).not.toHaveBeenCalled();
    expect(mocks.mutate).not.toHaveBeenCalled();
  });
});

it('keeps period progress next to the heading on desktop and below it on compact layouts', async () => {
  const { wrapper, width, progress } = fixture();
  progress.value = { day: 9, totalDays: 30, daysLeft: 21 };
  await nextTick();
  const title = wrapper.get('h1');
  const sticky = () => title.element.parentElement!;
  const docs = () => wrapper.get('a[aria-label="Budgeting guide"]');
  const picker = () => wrapper.getComponent({ name: 'SyntheticPeriodPicker' });
  const progressText = 'Day 9/30 · 21 days remaining';
  expect(title.text()).toBe('Synthetic plan');
  expect(sticky().classList.contains('sticky')).toBe(true);
  expect(sticky().textContent).not.toContain(progressText);
  expect(sticky().nextElementSibling?.textContent?.trim()).toBe(progressText);
  expect(docs().text()).toBe('');
  expect(docs().attributes('href')).toMatch(/\/budgeting\/start-budgeting\/$/);
  expect(docs().attributes('target')).toBe('_blank');
  expect(docs().attributes('rel')).toBe('noopener noreferrer');
  expect(picker().props('compact')).toBe(true);
  expect(picker().props('selectedId')).toBe('current');

  width.value = 1240;
  await nextTick();
  expect(sticky().textContent).toContain(progressText);
  expect(wrapper.text().split(progressText)).toHaveLength(2);
  expect(picker().props('compact')).toBe(false);
  expect(picker().props('selectedId')).toBe('current');
  expect(docs().text()).toBe('Budgeting guide');
  progress.value = undefined;
  await nextTick();
  expect(wrapper.text()).not.toContain(progressText);
  expect(mocks.selectPeriod).not.toHaveBeenCalled();
  expect(mocks.mutate).not.toHaveBeenCalled();
});
