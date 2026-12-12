// @vitest-environment jsdom
import { Callout } from '@/components/lib/ui/callout';
import { StatCard } from '@/components/lib/ui/stat-card';
import moneyEn from '@/i18n/locales/chunks/en/pages/import-ms-money.json';
import type { MsMoneyImportProgress, MsMoneyImportSummary } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import DoneStep from './done-step.vue';

const progress = ref<MsMoneyImportProgress | null>(null);
const reset = vi.fn();

vi.mock('@/stores/import-ms-money', async () => {
  const { defineStore } = await import('pinia');
  return { useImportMsMoneyStore: defineStore('synthetic-ms-money-done', () => ({ progress, reset })) };
});
vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }));
vi.mock('@/routes', () => ({ ROUTES_NAMES: { transactions: 'transactions' } }));

function finish(overrides: Partial<MsMoneyImportSummary>) {
  progress.value = {
    jobId: 'synthetic-money-job',
    status: 'completed',
    totalCount: 2,
    processedCount: 2,
    summary: {
      accountsCreated: 1,
      accountsLinked: 2,
      accountsSkipped: 0,
      categoriesCreated: 3,
      payeesCreated: 4,
      transactionsImported: 0,
      transfersImported: 0,
      outOfWalletImported: 0,
      duplicatesSkipped: 0,
      errors: [],
      ...overrides,
    },
  };
}

function mountStep() {
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    messages: { en: moneyEn },
  });
  return mount(DoneStep, { global: { plugins: [createPinia(), i18n], stubs: { AccountBalanceChangesTable: true } } });
}

describe('MS Money done step', () => {
  beforeEach(() => {
    progress.value = null;
    reset.mockClear();
  });

  it('keeps retained completed results, empty banner, and the order of old and new row kinds', async () => {
    const wrapper = mountStep();
    const stats = () =>
      wrapper.findAllComponents(StatCard).map((card) => ({ label: card.props().label, value: card.props().value }));
    const title = () => wrapper.getComponent(Callout).props().title;

    expect(wrapper.findComponent(Callout).exists()).toBe(false);
    finish({ duplicatesSkipped: 7 });
    await nextTick();
    const labels = moneyEn.pages.importExport.msMoneyImport.done;
    expect(title()).toBe(labels.emptyTitle);
    expect(stats()).toEqual([
      { label: labels.accountsCreated, value: 1 },
      { label: labels.accountsLinked, value: 2 },
      { label: labels.categoriesCreated, value: 3 },
      { label: labels.payeesCreated, value: 4 },
      { label: labels.transactionsImported, value: 0 },
      { label: labels.transfersImported, value: 0 },
      { label: labels.duplicatesSkipped, value: 7 },
    ]);

    finish({ accountsSkipped: 8, outOfWalletImported: 1, voidedImported: 2, merged: 3, duplicatesSkipped: 7 });
    await nextTick();
    expect(title()).toBe(labels.successTitle);
    expect(stats()).toEqual([
      { label: labels.accountsCreated, value: 1 },
      { label: labels.accountsLinked, value: 2 },
      { label: labels.accountsSkipped, value: 8 },
      { label: labels.categoriesCreated, value: 3 },
      { label: labels.payeesCreated, value: 4 },
      { label: labels.transactionsImported, value: 0 },
      { label: labels.transfersImported, value: 0 },
      { label: labels.outOfWalletImported, value: 1 },
      { label: labels.voidedImported, value: 2 },
      { label: labels.mergedIntoPlanned, value: 3 },
      { label: labels.duplicatesSkipped, value: 7 },
    ]);
    expect(reset).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it('counts a merged-only result in the partial banner and balance warning', async () => {
    const error = { rowIndex: null, error: 'Synthetic balance failure', code: 'account-balance-desync' } as const;
    finish({ merged: 3, errors: [error] });
    const wrapper = mountStep();
    expect(wrapper.getComponent(Callout).props().variant).toBe('warning');
    expect(wrapper.getComponent(Callout).props().title).toBe('Imported with 1 issue(s)');
    expect(wrapper.text()).toContain(moneyEn.pages.importExport.msMoneyImport.done.balanceWarningTitle);
    expect(wrapper.text()).not.toContain('Synthetic balance failure');

    finish({ errors: [error] });
    await nextTick();
    expect(wrapper.getComponent(Callout).props().title).toBe(
      moneyEn.pages.importExport.msMoneyImport.done.allFailedTitle,
    );
    expect(reset).not.toHaveBeenCalled();
    wrapper.unmount();
  });
});
