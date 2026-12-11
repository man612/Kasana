import { MultiFileDropzone } from '@/components/common/dropzone';
import walletEn from '@/i18n/locales/chunks/en/pages/import-budget-bakers-wallet.json';
import csvEn from '@/i18n/locales/chunks/en/pages/import-csv.json';
import moneyEn from '@/i18n/locales/chunks/en/pages/import-ms-money.json';
import ynabEn from '@/i18n/locales/chunks/en/pages/import-ynab.json';
import { captureException } from '@/lib/sentry';
import { BUDGET_BAKERS_WALLET_MAX_ROWS, MAX_CSV_ROWS } from '@bt/shared/types';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import WalletExecuteStep from '../budget-bakers-wallet-import/components/execute-step.vue';
import WalletUploadStep from '../budget-bakers-wallet-import/components/file-upload-step.vue';
import CsvUploadStep from '../components/file-upload-step/index.vue';
import CsvExecuteStep from '../components/import-execute-step/index.vue';
import MoneyExecuteStep from '../ms-money-import/components/execute-step.vue';
import YnabExecuteStep from '../ynab-import/components/execute-step.vue';
import { MergeCsvError } from './merge-csv-files';

const { mockImportStore } = vi.hoisted(() => ({
  async mockImportStore(id: string) {
    const { defineStore } = await import('pinia');
    return defineStore(id, () => ({ ...state }));
  },
}));

vi.mock('@/stores/import-export', async () => ({ useImportExportStore: await mockImportStore('csv') }));
vi.mock('@/stores/import-budget-bakers-wallet', async () => ({
  useImportBudgetBakersWalletStore: await mockImportStore('wallet'),
}));
vi.mock('@/stores/import-ms-money', async () => ({ useImportMsMoneyStore: await mockImportStore('money') }));
vi.mock('@/stores/import-ynab', async () => ({ useImportYnabStore: await mockImportStore('ynab') }));
vi.mock('@/lib/sentry', () => ({ captureException: vi.fn() }));

function fixture() {
  return {
    progress: ref<{ status: string; processedCount: number; totalCount: number; error?: string } | null>(null),
    executeError: ref<string | null>(null),
    canResumeProgress: ref(false),
    resumeProgress: vi.fn(),
    parseError: ref<string | null>(null),
    parseFiles: vi.fn(),
  };
}

let state: ReturnType<typeof fixture>;

function mountOptions() {
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    missingWarn: false,
    fallbackWarn: false,
    messages: {
      en: {
        common: { actions: { retry: 'Retry' } },
        pages: {
          importExport: {
            ...csvEn.pages.importExport,
            ...walletEn.pages.importExport,
            ...moneyEn.pages.importExport,
            ...ynabEn.pages.importExport,
          },
        },
      },
    },
  });
  return { plugins: [createPinia(), i18n] };
}

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.clearAllMocks();
  state = fixture();
});

const progressBar = 'div.transition-\\[width\\]';

describe('file import execute steps', () => {
  it.each([
    ['CSV', CsvExecuteStep, csvEn.pages.importExport.csvImport.execute],
    ['Wallet', WalletExecuteStep, walletEn.pages.importExport.budgetBakersWalletImport.execute],
    ['MS Money', MoneyExecuteStep, moneyEn.pages.importExport.msMoneyImport.execute],
    ['YNAB', YnabExecuteStep, ynabEn.pages.importExport.ynabImport.execute],
  ] as const)('%s renders kickoff, rounded, capped and terminal widths', async (_name, component, messages) => {
    const wrapper = mount(component, { global: mountOptions() });
    expect(wrapper.text()).toContain(messages.starting);
    expect(wrapper.find(progressBar).exists()).toBe(false);

    for (const [status, processedCount, totalCount, expectedWidth] of [
      ['queued', 0, 0, 5],
      ['running', 1, 3, 33],
      ['running', 4, 3, 100],
      ['completed', 0, 0, 100],
    ] as const) {
      state.progress.value = { status, processedCount, totalCount };
      await nextTick();
      expect(wrapper.get<HTMLElement>(progressBar).element.style.width).toBe(`${expectedWidth}%`);
      expect(wrapper.text()).toContain(
        messages.progressCount
          .replace('{processed}', String(processedCount))
          .replace('{total}', String(totalCount || '?')),
      );
    }
  });

  it('still retries monitoring the same accepted CSV job after lost contact', async () => {
    state.progress.value = { status: 'running', processedCount: 1, totalCount: 3 };
    state.executeError.value = 'Lost contact with this job';
    state.canResumeProgress.value = true;
    const wrapper = mount(CsvExecuteStep, { global: mountOptions() });

    expect(wrapper.get('[role="alert"]').text()).toContain('Lost contact with this job');
    expect(wrapper.get('button').text()).toBe('Retry');
    await wrapper.get('button').trigger('click');
    expect(state.resumeProgress).toHaveBeenCalledOnce();
  });
});

describe('file import upload steps', () => {
  it.each([
    ['CSV', CsvUploadStep, csvEn.pages.importExport.csvImport.fileUpload.errors, MAX_CSV_ROWS],
    [
      'Wallet',
      WalletUploadStep,
      walletEn.pages.importExport.budgetBakersWalletImport.fileUpload.errors,
      BUDGET_BAKERS_WALLET_MAX_ROWS,
    ],
  ] as const)(
    '%s renders the named merge error and the correct row limit',
    async (_name, component, errors, fallback) => {
      const wrapper = mount(component, { global: mountOptions() });
      const files = [new File(['Date,Amount'], 'synthetic.csv', { type: 'text/csv' })];
      wrapper.getComponent(MultiFileDropzone).vm.$emit('update:modelValue', files);
      await nextTick();

      state.parseFiles.mockRejectedValueOnce(new MergeCsvError('internal details', 'HEADER_MISMATCH', files[0]!.name));
      await wrapper.findAll('button').at(-1)!.trigger('click');
      await flushPromises();
      expect(state.parseFiles).toHaveBeenCalledWith({ files });
      expect(wrapper.text()).toContain(errors.merge.headerMismatch.replace('{file}', 'synthetic.csv'));

      for (const [meta, max] of [
        [{ max: 17 }, 17],
        [undefined, fallback],
      ] as const) {
        state.parseFiles.mockRejectedValueOnce(new MergeCsvError('internal details', 'TOO_MANY_ROWS', undefined, meta));
        await wrapper.findAll('button').at(-1)!.trigger('click');
        await flushPromises();
        expect(wrapper.text()).toContain(errors.merge.tooManyRows.replace('{max}', String(max)));
      }
      expect(wrapper.text()).not.toContain('internal details');
      expect(captureException).not.toHaveBeenCalled();
    },
  );

  it.each([
    ['CSV', CsvUploadStep, csvEn.pages.importExport.csvImport.fileUpload.errors.parseFailed],
    ['Wallet', WalletUploadStep, 'Localized Wallet parser failure'],
  ] as const)('%s keeps its own backend parse-error path', async (name, component, message) => {
    const wrapper = mount(component, { global: mountOptions() });
    wrapper.getComponent(MultiFileDropzone).vm.$emit('update:modelValue', [new File(['Date,Amount'], 'synthetic.csv')]);
    await nextTick();
    const error = new Error('Backend body should stay private');
    state.parseFiles.mockImplementationOnce(async () => {
      if (name === 'Wallet') state.parseError.value = message;
      throw error;
    });
    await wrapper.findAll('button').at(-1)!.trigger('click');
    await flushPromises();

    expect(wrapper.text()).toContain(message);
    expect(wrapper.text()).not.toContain(error.message);
    if (name === 'CSV') {
      expect(captureException).toHaveBeenCalledExactlyOnceWith({ error, context: { scope: 'import-csv:parse-files' } });
    } else {
      expect(captureException).not.toHaveBeenCalled();
    }
  });
});
