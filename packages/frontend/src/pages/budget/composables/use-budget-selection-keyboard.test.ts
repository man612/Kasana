import type { BudgetPlanPeriodViewLine } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { defineComponent, h, nextTick, ref } from 'vue';

import { useBudgetSelectionKeyboard } from './use-budget-selection-keyboard';

const setup = () => {
  const frameRef = ref<HTMLElement | null>(null);
  const isNarrow = ref(true);
  const isPanelSheetOpen = ref(false);
  const selectMode = ref(false);
  const selectedLine = ref<BudgetPlanPeriodViewLine | undefined>();
  const toggleLine = vi.fn(() => {
    isPanelSheetOpen.value = true;
  });
  const clearSelection = vi.fn();
  const onLineAction = vi.fn();
  const exitSelectMode = vi.fn(() => {
    selectMode.value = false;
    clearSelection();
  });
  let keyboard!: ReturnType<typeof useBudgetSelectionKeyboard>;
  const wrapper = mount(
    defineComponent({
      setup() {
        keyboard = useBudgetSelectionKeyboard({
          frameRef,
          isNarrow,
          isPanelSheetOpen,
          selectMode,
          selectedLine,
          toggleLine,
          clearSelection,
          onLineAction,
          exitSelectMode,
        });
        return () =>
          h('div', { ref: frameRef }, [
            h('button', {
              'data-approach': '',
              onClick: (event: MouseEvent) => keyboard.selectGridLine('line-1', event),
            }),
            h('input'),
            selectMode.value
              ? h('button', { 'data-budget-select-mode-cancel': '', onClick: keyboard.cancelSelectMode })
              : h('button', { 'data-budget-select-mode-entry': '', onClick: keyboard.enterSelectMode }),
          ]);
      },
    }),
    { attachTo: document.body },
  );
  return { keyboard, wrapper, isPanelSheetOpen, selectMode, selectedLine, toggleLine, clearSelection, onLineAction };
};

it('restores only the native keyboard opener for narrow drawer closure', async () => {
  const { keyboard, wrapper, isPanelSheetOpen } = setup();
  try {
    const opener = wrapper.get('[data-approach]');
    opener.element.dispatchEvent(new MouseEvent('click', { detail: 0, bubbles: true }));
    await nextTick();
    expect(isPanelSheetOpen.value).toBe(true);
    const stillOpen = new Event('close-auto-focus', { cancelable: true });
    keyboard.restoreDrawerKeyboardFocus(stillOpen);
    expect(stillOpen.defaultPrevented).toBe(false);
    isPanelSheetOpen.value = false;
    const closed = new Event('close-auto-focus', { cancelable: true });
    keyboard.restoreDrawerKeyboardFocus(closed);
    expect(closed.defaultPrevented).toBe(true);
    expect(document.activeElement).toBe(opener.element);

    opener.element.dispatchEvent(new MouseEvent('click', { detail: 1, bubbles: true }));
    await nextTick();
    isPanelSheetOpen.value = false;
    const touch = new Event('close-auto-focus', { cancelable: true });
    keyboard.restoreDrawerKeyboardFocus(touch);
    expect(touch.defaultPrevented).toBe(false);
  } finally {
    wrapper.unmount();
  }
});

it('moves keyboard focus after the replacement control mounts and lets nested inputs own Escape', async () => {
  const { wrapper, selectMode, clearSelection } = setup();
  try {
    wrapper
      .get('[data-budget-select-mode-entry]')
      .element.dispatchEvent(new MouseEvent('click', { detail: 0, bubbles: true }));
    await nextTick();
    const cancel = wrapper.get('[data-budget-select-mode-cancel]');
    expect(document.activeElement).toBe(cancel.element);
    await wrapper.get('input').trigger('keydown', { key: 'Escape' });
    expect(selectMode.value).toBe(true);
    expect(clearSelection).not.toHaveBeenCalled();
    await cancel.trigger('keydown', { key: 'Escape' });
    await nextTick();
    expect(clearSelection).toHaveBeenCalledTimes(1);
    expect(document.activeElement).toBe(wrapper.get('[data-budget-select-mode-entry]').element);
  } finally {
    wrapper.unmount();
  }
});

it('lets archive confirmation take focus without losing the initiating identity', async () => {
  const { keyboard, wrapper, isPanelSheetOpen, selectedLine, onLineAction } = setup();
  try {
    selectedLine.value = { lineId: 'line-1' } as BudgetPlanPeriodViewLine;
    wrapper.get('[data-approach]').element.dispatchEvent(new MouseEvent('click', { detail: 0, bubbles: true }));
    await nextTick();
    keyboard.pickDrawerLineAction({ action: 'edit' });
    expect(isPanelSheetOpen.value).toBe(true);
    keyboard.pickDrawerLineAction({ action: 'archive' });
    expect(isPanelSheetOpen.value).toBe(false);
    expect(onLineAction.mock.calls).toEqual([
      [{ line: selectedLine.value, action: 'edit' }],
      [{ line: selectedLine.value, action: 'archive' }],
    ]);
    const dismissed = new Event('close-auto-focus', { cancelable: true });
    keyboard.restoreDrawerKeyboardFocus(dismissed);
    expect(dismissed.defaultPrevented).toBe(false);
  } finally {
    wrapper.unmount();
  }
});
