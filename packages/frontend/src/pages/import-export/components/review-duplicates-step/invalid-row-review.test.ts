// @vitest-environment jsdom
import csvEn from '@/i18n/locales/chunks/en/pages/import-csv.json';
import type { InvalidRow } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { nextTick, reactive } from 'vue';
import { createI18n } from 'vue-i18n';

import ReviewStep from './index.vue';

vi.mock('@/stores/import-export', () => ({ useImportExportStore: () => state }));

const rows: InvalidRow[] = [
  {
    rowIndex: 7,
    errors: ['Synthetic first error', 'Synthetic second error'],
    rawData: { other: 'Hidden raw fallback', date: '2026-10-01', amount: '1700', description: 'Synthetic row' },
  },
  {
    rowIndex: 19,
    errors: ['Synthetic fallback error'],
    rawData: { one: '', two: 'Fallback A', three: 'Fallback B', four: 'Fallback C', five: 'Fallback D' },
  },
  { rowIndex: 25, errors: ['Synthetic blank error'], rawData: { one: '' } },
];
const createState = () =>
  reactive({
    hasCurrentReview: true,
    currentStepKey: 'review',
    isDetectingDuplicates: false,
    detectError: null,
    recalculateBalance: false,
    invalidRows: rows,
    duplicates: [],
    unpriceableRows: [],
    importSummary: { totalRows: 3, validRows: 0, invalidRows: 3, duplicates: 0, willImport: 0 },
    detectDuplicates: vi.fn(),
    executeImport: vi.fn(),
    goBack: vi.fn(),
  });
let state: ReturnType<typeof createState>;

it('renders read-only invalid row diagnostics and retains controlled expansion through the review branch', async () => {
  state = createState();
  const view = mount(ReviewStep, {
    attachTo: document.body,
    global: {
      plugins: [createI18n({ legacy: false, locale: 'en', messages: { en: csvEn } })],
      stubs: { RecalculateBalanceToggle: true },
    },
  });
  const section = () => view.get('section[aria-labelledby="invalid-rows-heading"]');
  const tables = () => section().findAll('[role="table"]');
  const buttons = (table: number) => tables()[table]!.findAll<HTMLButtonElement>('button');
  try {
    expect(section().get('#invalid-rows-heading').text()).toBe('Invalid rows');
    expect(
      tables()[0]!
        .findAll('[role="columnheader"]')
        .map((header) => header.text()),
    ).toEqual(['Row #', 'Errors', 'Raw data']);
    expect(tables()).toHaveLength(2);
    for (const table of tables()) {
      expect(table.text()).toContain('#7');
      expect(table.text()).toContain('#19');
      expect(table.text()).toContain('#25');
      expect(table.text()).toContain('Synthetic first error');
      expect(table.text()).toContain('Synthetic second error');
      expect(table.text()).toContain('Synthetic row · 1700 · 2026-10-01');
      expect(table.text()).toContain('Fallback A · Fallback B · Fallback C');
      expect(table.text()).toContain('—');
      expect(table.text()).not.toContain('Hidden raw fallback');
      expect(table.text()).not.toContain('Fallback D');
    }
    expect(section().findAll('pre')).toHaveLength(0);

    const native = buttons(0)[0]!.element;
    expect(native.type).toBe('button');
    native.focus();
    await buttons(0)[0]!.trigger('click');
    expect(buttons(0)[0]!.element).toBe(native);
    expect(document.activeElement).toBe(native);
    expect(buttons(0)[0]!.text()).toBe('Hide full data');
    expect(buttons(1)[0]!.text()).toBe('Hide full data');
    for (const table of tables()) {
      expect(table.findAll('pre')).toHaveLength(1);
      expect(table.get('pre').element.textContent?.trim()).toBe(JSON.stringify(rows[0]?.rawData, null, 2));
      expect(table.get('pre').text()).not.toContain('Fallback D');
    }

    state.isDetectingDuplicates = true;
    await nextTick();
    expect(view.find('[aria-labelledby="invalid-rows-heading"]').exists()).toBe(false);
    state.isDetectingDuplicates = false;
    await nextTick();
    expect(section().findAll('pre')).toHaveLength(2);
    await buttons(1)[0]!.trigger('click');
    expect(section().findAll('pre')).toHaveLength(0);
    expect(buttons(0)[0]!.text()).toBe('Show full data');
    expect(state.detectDuplicates).not.toHaveBeenCalled();
    expect(state.executeImport).not.toHaveBeenCalled();
    expect(state.goBack).not.toHaveBeenCalled();
  } finally {
    view.unmount();
  }
});
