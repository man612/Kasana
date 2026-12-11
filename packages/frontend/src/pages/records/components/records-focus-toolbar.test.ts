import { DEFAULT_FILTERS } from '@/components/records-filters/const';
import FiltersDialog from '@/components/records-filters/filters-dialog.vue';
import FiltersPanel from '@/components/records-filters/index.vue';
import { mount } from '@vue/test-utils';
import { createI18n } from 'vue-i18n';

import FiltersToolbar from './filters-toolbar.vue';
import RecordsFocusToolbar from './records-focus-toolbar.vue';

function setup({ isMobileMode, isTouchPointer }: { isMobileMode: boolean; isTouchPointer: boolean }) {
  return mount(RecordsFocusToolbar, {
    props: {
      isMobileMode,
      isTouchPointer,
      filters: { ...DEFAULT_FILTERS },
      filtersDialogOpen: false,
      isResetButtonDisabled: false,
      isAnyFiltersApplied: true,
    },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          messages: {
            en: {
              transactions: { table: { fullscreen: { exit: 'Exit focus mode' } } },
              common: { ui: { close: 'Close' } },
            },
          },
        }),
      ],
      stubs: {
        FiltersToolbar: { template: '<div data-test-desktop-filters><slot name="actions" /></div>' },
        FiltersDialog: { template: '<div data-test-mobile-filters><slot /></div>' },
        FiltersPanel: true,
        DesktopOnlyTooltip: { inheritAttrs: false, template: '<slot />' },
      },
    },
    slots: { 'table-settings': '<button data-table-settings>Columns</button>' },
  });
}

it('preserves the desktop keyboard hint, table settings slot and filter-reset request', async () => {
  const view = setup({ isMobileMode: false, isTouchPointer: false });
  expect(view.get('kbd').text()).toBe('Esc');
  expect(view.get('[data-test-desktop-filters] [data-table-settings]').text()).toBe('Columns');
  expect(view.find('[data-test-mobile-filters]').exists()).toBe(false);
  view.getComponent(FiltersToolbar).vm.$emit('reset-filters');
  expect(view.emitted('resetFilters')).toEqual([[]]);
  await view.get('button[aria-label="Exit focus mode"]').trigger('click');
  expect(view.emitted('exit')).toEqual([[]]);

  await view.setProps({ isTouchPointer: true });
  expect(view.find('kbd').exists()).toBe(false);
  expect(view.find('button[aria-label="Exit focus mode"]').exists()).toBe(true);
  view.unmount();
});

it('relays mobile dialog and filter edits to the route without subscribing to the full toolbar', () => {
  const view = setup({ isMobileMode: true, isTouchPointer: true });
  expect(view.find('[data-test-desktop-filters]').exists()).toBe(false);
  expect(view.get('[data-table-settings]').text()).toBe('Columns');
  expect(view.find('kbd').exists()).toBe(false);
  const changed = { ...DEFAULT_FILTERS, noteIncludes: 'synthetic' };
  view.getComponent(FiltersDialog).vm.$emit('update:open', true);
  const panel = view.getComponent(FiltersPanel);
  panel.vm.$emit('update:filters', changed);
  expect(view.emitted('update:filtersDialogOpen')).toEqual([[true]]);
  expect(view.emitted('update:filters')).toEqual([[changed]]);
  expect(view.props().filters).toEqual(DEFAULT_FILTERS);
  view.unmount();
});
