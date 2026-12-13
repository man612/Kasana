import { mount } from '@vue/test-utils';
import { createI18n } from 'vue-i18n';

import DateSelectorContent from './date-selector-content.vue';
import type { DateSelectorFilterMode } from './types';

vi.mock('@/i18n', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/i18n')>()),
  getCurrentLocale: () => 'id',
}));

const original = {
  from: new Date(2025, 0, 1),
  to: new Date(2025, 0, 31, 23, 59, 59, 999),
};

function fixture(allowedFilterModes?: DateSelectorFilterMode[]) {
  return mount(DateSelectorContent, {
    props: { period: original, allowedFilterModes },
    attachTo: document.body,
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'id',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            id: {
              common: {
                dateSelector: { advancedOptions: 'Perluas filter', manualDate: 'Tanggal manual', apply: 'Terapkan' },
              },
            },
          },
        }),
      ],
      stubs: {
        LayoutCollapse: { props: { open: Boolean }, template: '<div v-if="open"><slot /></div>' },
        DateSelectorDayPanel: { template: '<i data-day />' },
        DateSelectorPeriodGrid: { template: '<i data-period />' },
      },
    },
  });
}

it('uses Enter as a focused draft action and emits the precise local day only on Apply', async () => {
  const s = fixture();
  try {
    const advanced = s.findAll('button').find((button) => button.text() === 'Perluas filter');
    if (!advanced) throw new Error('Expected advanced filters to be available');
    await advanced.trigger('click');
    const input = s.get<HTMLInputElement>('input[aria-label="Tanggal manual"]');
    input.element.focus();

    for (const unsupported of ['W32 2024', 'Agustus 2024']) {
      await input.setValue(unsupported);
      await input.trigger('keydown.enter');
      expect(input.element.value).toBe(unsupported);
      expect(document.activeElement).toBe(input.element);
      expect(s.find('[data-period]').exists()).toBe(true);
      expect(s.emitted('apply')).toBeUndefined();
    }

    await input.setValue('07/08/2024');
    await input.trigger('keydown.enter');
    expect(input.element.value).toBe('');
    expect(document.activeElement).toBe(input.element);
    expect(s.find('[data-day]').exists()).toBe(true);
    expect(s.text()).toContain('07 Agt 2024');
    expect(s.emitted('apply')).toBeUndefined();

    const apply = s.findAll('button').find((button) => button.text() === 'Terapkan');
    if (!apply) throw new Error('Expected the explicit Apply button');
    await apply.trigger('click');
    expect(s.emitted('apply')).toEqual([[{ from: new Date(2024, 7, 7), to: new Date(2024, 7, 7, 23, 59, 59, 999) }]]);
    expect(original).toEqual({ from: new Date(2025, 0, 1), to: new Date(2025, 0, 31, 23, 59, 59, 999) });
  } finally {
    s.unmount();
  }
});

it('keeps the input and original range when the parsed single date is not an allowed filter', async () => {
  const s = fixture(['between']);
  try {
    const input = s.get<HTMLInputElement>('input[aria-label="Tanggal manual"]');
    input.element.focus();
    await input.setValue('07/08/2024');
    await input.trigger('keydown.enter');
    expect(input.element.value).toBe('07/08/2024');
    expect(document.activeElement).toBe(input.element);
    expect(s.find('[data-period]').exists()).toBe(true);
    expect(s.emitted('apply')).toBeUndefined();

    const apply = s.findAll('button').find((button) => button.text() === 'Terapkan');
    if (!apply) throw new Error('Expected the explicit Apply button');
    await apply.trigger('click');
    expect(s.emitted('apply')).toEqual([[original]]);
  } finally {
    s.unmount();
  }
});
