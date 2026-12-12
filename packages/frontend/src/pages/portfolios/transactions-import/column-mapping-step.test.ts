// @vitest-environment jsdom
import importMessages from '@/i18n/locales/chunks/en/pages/investments-import.json';
import type { InvestmentColumnMapping, InvestmentImportExtractionResult } from '@bt/shared/types/investments';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { type PropType, defineComponent, h } from 'vue';
import { createI18n } from 'vue-i18n';

import MappingStep from './column-mapping-step.vue';
import type { InvestmentImportParseCsvResult } from './parse-csv-local';

const { extract } = vi.hoisted(() => ({ extract: vi.fn() }));
vi.mock('@/api/investment-transactions-import', () => ({ extractInvestmentTransactions: extract }));
vi.mock('@/components/notification-center', () => ({
  NotificationType: { error: 'error' },
  useNotificationCenter: () => ({ addNotification: vi.fn() }),
}));
vi.mock('@/composable/data-queries/prioritized-currencies', async () => {
  const { ref } = await import('vue');
  return { usePrioritizedCurrencies: () => ({ currencies: ref([{ code: 'IDR', currency: 'Indonesian Rupiah' }]) }) };
});

type Option = { label: string; value: string };
const SelectBoundary = defineComponent({
  props: {
    label: String,
    modelValue: Object as PropType<Option | null>,
    values: { type: Array as PropType<Option[]>, required: true },
  },
  emits: ['update:modelValue'],
  setup:
    (props, { emit }) =>
    () =>
      h(
        'select',
        {
          'aria-label': props.label,
          value: props.modelValue?.value ?? '',
          onChange: ({ target }: Event) => {
            if (!(target instanceof HTMLSelectElement)) return;
            emit('update:modelValue', props.values.find((option) => option.value === target.value) ?? null);
          },
        },
        [
          h('option', { value: '' }, 'Unmapped'),
          ...props.values.map(({ label, value }) => h('option', { value }, label)),
        ],
      ),
});

it('renders original column order, literal cells and one-based rows independently of a mapping edit and guard', async () => {
  const parseResult: InvestmentImportParseCsvResult = {
    headers: ['Unit Price', 'Ticker', 'Action', 'DATE', 'Qty', 'Name'],
    detectedDelimiter: ';',
    totalRows: 2,
    preview: [
      { 'Unit Price': '34.50', Ticker: 'ZZZ', Action: 'Buy', DATE: '2026-10-02', Qty: '1.25', Name: '<b>literal</b>' },
      { 'Unit Price': '0.00', Ticker: 'AAA', Action: 'Buy', DATE: '2026-10-03', Qty: '0' },
    ],
  };
  const initialMapping: InvestmentColumnMapping = {
    symbol: 'Ticker',
    date: 'DATE',
    side: 'Action',
    quantity: 'Qty',
    price: 'Unit Price',
    fees: null,
    currency: null,
    name: 'Name',
    defaultCurrency: 'IDR',
    defaultAssetClassHint: 'crypto',
    sideValueMapping: { Buy: 'sell' },
  };
  const parsedBefore = JSON.stringify(parseResult);
  const result: InvestmentImportExtractionResult = {
    holdings: [],
    warnings: [],
    fileType: 'csv',
    tokenCount: { input: 0, output: 0 },
  };
  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  const scrollIntoView = vi.fn();
  const nativeScroll = Object.getOwnPropertyDescriptor(Element.prototype, 'scrollIntoView');
  Object.defineProperty(Element.prototype, 'scrollIntoView', { configurable: true, value: scrollIntoView });
  extract.mockClear();
  const pending = Promise.withResolvers<InvestmentImportExtractionResult>();
  extract.mockReturnValue(pending.promise);
  const wrapper = mount(MappingStep, {
    attachTo: document.body,
    props: {
      parseResult,
      initialMapping,
      fileName: 'synthetic.csv',
      fileBase64: 'c3ludGhldGlj',
      portfolioId: 'synthetic-portfolio',
    },
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient }],
        createI18n({ legacy: false, locale: 'en', messages: { en: importMessages } }),
      ],
      stubs: { SelectField: SelectBoundary, HintIcon: true },
    },
  });
  try {
    const table = wrapper.get('table');
    const cells = () => table.findAll('tbody tr').map((row) => row.findAll('td').map((cell) => cell.text()));
    expect(table.findAll('th').map((header) => header.text())).toEqual(['#', ...parseResult.headers]);
    expect(table.get('thead th').attributes('scope')).toBe('col');
    expect(table.get('thead th').classes()).toEqual(expect.arrayContaining(['sticky', 'top-0', 'left-0', 'z-20']));
    expect(table.get('tbody td').classes()).toEqual(expect.arrayContaining(['sticky', 'left-0', 'tabular-nums']));
    expect(table.element.closest('[data-reka-scroll-area-viewport]')).not.toBeNull();
    expect(cells()).toEqual([
      ['1', '34.50', 'ZZZ', 'Buy', '2026-10-02', '1.25', '<b>literal</b>'],
      ['2', '0.00', 'AAA', 'Buy', '2026-10-03', '0', ''],
    ]);
    expect(table.find('tbody b').exists()).toBe(false);
    expect(extract).not.toHaveBeenCalled();
    const preserved = cells();

    const date = wrapper.get<HTMLSelectElement>('select[aria-label="Date"]');
    const proceed = () => wrapper.findAll('button').find((button) => button.text() === 'Continue to review')!;
    expect(date.element.value).toBe('DATE');
    await date.setValue('');
    await proceed().trigger('click');
    expect(date.attributes('data-mapping-invalid')).toBe('true');
    await vi.waitFor(() =>
      expect(scrollIntoView).toHaveBeenCalledExactlyOnceWith({ behavior: 'smooth', block: 'center' }),
    );
    expect(extract).not.toHaveBeenCalled();
    expect(cells()).toEqual(preserved);

    await date.setValue('DATE');
    expect(date.attributes('data-mapping-invalid')).toBeUndefined();
    await proceed().trigger('click');
    await vi.waitFor(() => expect(extract).toHaveBeenCalledOnce());
    const progressButton = wrapper.findAll('button').find((button) => button.text() === 'Extracting…');
    expect(progressButton?.attributes('disabled')).toBeDefined();
    expect(
      wrapper
        .findAll('button')
        .filter((button) => button.text() === 'Back')
        .map((button) => button.element.disabled),
    ).toEqual([true, true]);
    expect(wrapper.emitted('extracted')).toBeUndefined();
    expect(cells()).toEqual(preserved);
    pending.resolve(result);
    await vi.waitFor(() => expect(wrapper.emitted('extracted')).toHaveLength(1));
    expect(extract).toHaveBeenCalledExactlyOnceWith({
      source: 'csv',
      columnMapping: initialMapping,
      defaultPortfolioId: 'synthetic-portfolio',
      fileBase64: 'c3ludGhldGlj',
    });
    expect(wrapper.emitted('extracted')).toEqual([[{ holdings: [], warnings: [], mapping: initialMapping }]]);
    expect(cells()).toEqual(preserved);
    expect(JSON.stringify(parseResult)).toBe(parsedBefore);
  } finally {
    wrapper.unmount();
    queryClient.clear();
    if (nativeScroll) Object.defineProperty(Element.prototype, 'scrollIntoView', nativeScroll);
    else Reflect.deleteProperty(Element.prototype, 'scrollIntoView');
  }
});
