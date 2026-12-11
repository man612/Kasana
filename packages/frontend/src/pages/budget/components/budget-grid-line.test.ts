import type { BudgetPlanPeriodViewLine } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { defineComponent, nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import BudgetGridLine from './budget-grid-line.vue';

vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({ formatShortBaseCurrency: ({ amount }: { amount: number }) => `Rp ${amount}` }),
}));

const line: BudgetPlanPeriodViewLine = {
  lineId: 'line-groceries',
  name: 'Belanja',
  groupId: 'group-household',
  sortOrder: 1,
  categoryIds: ['category-groceries'],
  assigned: 250000,
  poolAssigned: 250000,
  assignedSource: 'override',
  activity: -280000,
  carriedIn: 0,
  available: -30000,
  carryPolicy: 'signed',
  goal: null,
};

const setup = ({
  narrow,
  selectMode = false,
  archived = false,
}: {
  narrow: boolean;
  selectMode?: boolean;
  archived?: boolean;
}) => {
  const onSelect = vi.fn((_id: string, event: MouseEvent) => {
    // currentTarget is non-null only during native dispatch, so store it synchronously.
    currentTarget = event.currentTarget;
  });
  let currentTarget: EventTarget | null = null;
  const view = mount(BudgetGridLine, {
    props: {
      line,
      planId: 'plan-1',
      periodId: 'period-1',
      planCarryPolicy: 'floor',
      hasPool: false,
      archived,
      selected: true,
      narrow,
      selectMode,
      unit: 'month',
      rowBars: 'none',
      formatBaseCurrency: (amount) => `Rp ${amount}`,
      formatShortBaseCurrency: ({ amount }) => `Rp ${amount}`,
      goalText: ({ part }) => part.key,
      onSelect,
    },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'id',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            id: {
              budgetPlans: {
                grid: {
                  selectLine: 'Pilih {name}',
                  assignAmountFor: 'Alokasi {name}: {amount}',
                  overrideBadge: 'Alokasi manual',
                  carryBadge: { signed: 'Saldo bertanda' },
                  archivedBadge: 'Terarsip',
                },
              },
            },
          },
        }),
      ],
      stubs: {
        AssignPopover: defineComponent({
          name: 'AssignmentBoundary',
          props: ['planId', 'periodId', 'line'],
          template: '<div data-test-assign><slot /></div>',
        }),
        GoalPeekPopover: true,
        LineActionsMenu: true,
        DesktopOnlyTooltip: { inheritAttrs: false, template: '<slot />' },
      },
    },
  });
  return { view, onSelect, getCurrentTarget: () => currentTarget };
};

it('keeps the desktop grid cells, signed amounts, assignment identity and shift-selection separate', async () => {
  const { view, onSelect, getCurrentTarget } = setup({ narrow: false });
  const root = view.element;
  if (!(root instanceof HTMLElement)) throw new Error('Expected the row root to be a native element');
  expect(root.children).toHaveLength(6);
  expect(
    Array.from(root.children)
      .slice(2, 5)
      .map((el) => el.textContent),
  ).toEqual(['Rp 250000', 'Rp -280000', 'Rp -30000']);
  expect(view.getComponent({ name: 'AssignmentBoundary' }).props()).toMatchObject({
    planId: 'plan-1',
    periodId: 'period-1',
    line,
  });
  const checkbox = view.get('[role="checkbox"]');
  expect(checkbox.attributes('aria-label')).toBe('Pilih Belanja');
  await checkbox.trigger('click', { shiftKey: true });
  expect(view.emitted('toggle')).toEqual([[{ lineId: line.lineId, range: true }]]);
  expect(onSelect).not.toHaveBeenCalled();

  const opener = view.get('button[aria-pressed=true]');
  opener.element.dispatchEvent(new MouseEvent('click', { detail: 0, bubbles: true }));
  await nextTick();
  expect(getCurrentTarget()).toBe(opener.element);
  expect(onSelect).toHaveBeenCalledExactlyOnceWith(line.lineId, expect.any(MouseEvent));
  expect(view.text()).toContain('Alokasi manual');
  expect(view.text()).toContain('Saldo bertanda');
  view.unmount();
});

it('keeps the mobile row read-only in drawer selection and selection-only in explicit mode', async () => {
  const { view, onSelect, getCurrentTarget } = setup({ narrow: true, archived: true });
  expect(view.text()).toContain('Rp -30000');
  expect(view.text()).toContain('Terarsip');
  expect(view.find('[role="checkbox"]').exists()).toBe(false);
  expect(view.find('[data-test-assign]').exists()).toBe(false);
  const opener = view.get('button[aria-pressed=true]');
  opener.element.dispatchEvent(new MouseEvent('click', { detail: 0, bubbles: true }));
  await nextTick();
  expect(getCurrentTarget()).toBe(opener.element);
  await view.setProps({ selectMode: true });
  expect(view.find('[role="checkbox"]').exists()).toBe(true);
  expect(view.get('button[aria-pressed=true]').element).toBe(opener.element);
  await opener.trigger('click');
  await view.get('[role="checkbox"]').trigger('click', { shiftKey: true });
  expect(view.emitted('toggle')).toEqual([
    [{ lineId: line.lineId, range: false }],
    [{ lineId: line.lineId, range: false }],
  ]);
  expect(onSelect).toHaveBeenCalledTimes(1);
  expect(view.emitted('lineAction')).toBeUndefined();
  view.unmount();
});
