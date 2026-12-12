import type { StatementCostEstimate } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { defineComponent, nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import UploadStep from './upload-step.vue';

const mocks = vi.hoisted(() => ({
  estimate: vi.fn(),
  extract: vi.fn(),
  notify: vi.fn(),
  isReached: vi.fn(() => false),
}));

vi.mock('@/api/investment-transactions-import', () => ({
  estimateInvestmentImportCost: mocks.estimate,
  extractInvestmentTransactions: mocks.extract,
}));
vi.mock('@/components/notification-center', () => ({
  NotificationType: { error: 'error' },
  useNotificationCenter: () => ({ addNotification: mocks.notify }),
}));
vi.mock('@/composable/use-ai-allowance', () => ({ useAiAllowance: () => ({ isReached: mocks.isReached }) }));
vi.mock('@/components/common/ai-usage/ai-usage-badge.vue', () => ({ default: { template: '<span />' } }));

const csv = 'symbol,date,quantity\nZZZZ,2026-01-01,1.25';
const estimate: StatementCostEstimate = {
  estimatedInputTokens: 12,
  estimatedOutputTokens: 3,
  estimatedCostUsd: 0.0024,
  modelId: 'synthetic-model',
  modelName: 'Synthetic model',
  usingUserKey: false,
  textExtraction: { success: true, characterCount: 100, pageCount: 1 },
  fileType: 'txt',
};
const label = (key: string) => `investmentsImport.upload.${key}`;

function setup() {
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  const wrapper = mount(UploadStep, {
    attachTo: document.body,
    props: { portfolioId: 'synthetic-portfolio' },
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient: client }],
        createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false, messages: { en: {} } }),
      ],
      stubs: {
        FileDropzone: defineComponent({
          props: { accept: String, disabled: Boolean, modelValue: Object },
          emits: ['update:modelValue', 'error'],
          setup(_, { emit }) {
            return {
              choose: () => emit('update:modelValue', new File([csv], 'synthetic.csv', { type: 'text/csv' })),
            };
          },
          template: `<div data-dropzone :data-accept="accept">
            <button type="button" :disabled="disabled" @click="choose">Synthetic file</button>
            <slot name="hint" />
          </div>`,
        }),
      },
    },
  });
  const button = (key: string) => {
    const found = wrapper.findAll('button').find((item) => item.text() === label(key));
    if (!found) throw new Error(`Expected upload control: ${key}`);
    return found;
  };
  const chooseTab = async (key: string) => {
    const tab = button(key);
    // Reka tabs activate on a real primary mousedown (not the final click alone).
    tab.element.dispatchEvent(new MouseEvent('mousedown', { button: 0, bubbles: true }));
    await nextTick();
  };
  return {
    wrapper,
    button,
    chooseTab,
    dispose: () => {
      wrapper.unmount();
      client.clear();
    },
  };
}

beforeEach(() => {
  vi.clearAllMocks();
  mocks.isReached.mockReturnValue(false);
});

it('keeps the AI source, pending mode guards, estimate readout and exact explicit extraction request together', async () => {
  let releaseEstimate!: (value: StatementCostEstimate) => void;
  mocks.estimate.mockImplementationOnce(
    () =>
      new Promise<StatementCostEstimate>((resolve) => {
        releaseEstimate = resolve;
      }),
  );
  mocks.extract.mockImplementationOnce(() => new Promise<never>(() => {}));
  const s = setup();
  let signal: AbortSignal | undefined;
  try {
    expect(s.wrapper.get('[data-dropzone]').attributes('data-accept')).toBe(
      '.csv,.txt,.pdf,text/csv,text/plain,application/pdf',
    );
    expect(s.wrapper.text()).toContain(label('fileHintFormats'));
    await s.chooseTab('pasteTab');
    expect(s.wrapper.find('[data-dropzone]').exists()).toBe(false);
    const text = s.wrapper.get('textarea');
    expect(text.attributes('placeholder')).toBe(label('pastePlaceholder'));
    expect(s.button('estimateButton').attributes('disabled')).toBeDefined();
    expect(s.button('extractButton').attributes('disabled')).toBeDefined();
    await text.setValue('synthetic positions');
    expect(mocks.estimate).not.toHaveBeenCalled();
    expect(mocks.extract).not.toHaveBeenCalled();

    await s.button('estimateButton').trigger('click');
    await flushPromises();
    expect(mocks.estimate).toHaveBeenCalledExactlyOnceWith({ fileBase64: btoa('synthetic positions') });
    expect(s.button('modeCsv').attributes('disabled')).toBeDefined();
    expect(s.button('extractButton').attributes('disabled')).toBeUndefined();
    releaseEstimate(estimate);
    await flushPromises();
    expect(s.wrapper.text()).toContain('Synthetic model');
    expect(s.wrapper.text()).toContain('$0.0024');
    expect(mocks.extract).not.toHaveBeenCalled();

    await s.button('extractButton').trigger('click');
    await flushPromises();
    expect(mocks.extract).toHaveBeenCalledExactlyOnceWith(
      { fileBase64: btoa('synthetic positions'), defaultPortfolioId: 'synthetic-portfolio' },
      { signal: expect.any(AbortSignal) },
    );
    signal = mocks.extract.mock.calls[0]?.[1]?.signal;
    expect(signal?.aborted).toBe(false);
    expect(text.attributes('disabled')).toBeDefined();
    expect(s.button('fileTab').attributes('disabled')).toBeDefined();
    expect(s.wrapper.emitted('extracted')).toBeUndefined();
  } finally {
    s.dispose();
  }
  expect(signal?.aborted).toBe(true);
});

it('displays estimate errors in AI without making the local CSV continuation an API request', async () => {
  mocks.estimate.mockResolvedValueOnce({
    success: false,
    textExtraction: { success: true, characterCount: 10, pageCount: 1 },
    fileType: 'txt',
    suggestion: 'Synthetic estimate unavailable',
  });
  const s = setup();
  try {
    await s.chooseTab('pasteTab');
    await s.wrapper.get('textarea').setValue('synthetic data');
    await s.button('estimateButton').trigger('click');
    await flushPromises();
    expect(s.wrapper.text()).toContain('Synthetic estimate unavailable');

    await s.chooseTab('modeCsv');
    expect(s.wrapper.text()).not.toContain('Synthetic estimate unavailable');
    expect(s.wrapper.find('textarea').exists()).toBe(false);
    expect(s.wrapper.get('[data-dropzone]').attributes('data-accept')).toBe('.csv,text/csv');
    expect(s.button('continueToMapping').attributes('disabled')).toBeDefined();
    await s.wrapper.get('[data-dropzone] button').trigger('click');
    await vi.waitFor(() => expect(s.button('continueToMapping').attributes('disabled')).toBeUndefined());
    expect(s.wrapper.emitted('csvParsed')).toBeUndefined();
    await s.button('continueToMapping').trigger('click');
    await vi.waitFor(() =>
      expect(s.wrapper.emitted('csvParsed')).toEqual([
        [
          {
            fileBase64: btoa(csv),
            fileName: 'synthetic.csv',
            parseResult: {
              headers: ['symbol', 'date', 'quantity'],
              preview: [{ symbol: 'ZZZZ', date: '2026-01-01', quantity: '1.25' }],
              totalRows: 1,
              detectedDelimiter: ',',
            },
          },
        ],
      ]),
    );
    expect(mocks.estimate).toHaveBeenCalledTimes(1);
    expect(mocks.extract).not.toHaveBeenCalled();
    expect(s.wrapper.emitted('extracted')).toBeUndefined();
  } finally {
    s.dispose();
  }
});
