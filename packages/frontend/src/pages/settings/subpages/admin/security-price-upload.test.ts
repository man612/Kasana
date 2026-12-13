// @vitest-environment jsdom
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, shallowMount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import SecurityPriceUpload from './security-price-upload.vue';

const mocks = vi.hoisted(() => ({
  getPriceUploadInfo: vi.fn(),
  searchSecurities: vi.fn(),
  bulkUploadPrices: vi.fn(),
  addNotification: vi.fn(),
}));
vi.mock('@/api/securities', () => mocks);
vi.mock('@/components/notification-center', () => ({
  NotificationType: { error: 'error', success: 'success' },
  useNotificationCenter: () => ({ addNotification: mocks.addNotification }),
}));
vi.mock('@/composable', () => ({ useIsAdmin: () => ({ isAdmin: ref(true) }) }));

const Dialog = defineComponent({
  name: 'ResponsiveDialog',
  emits: ['update:open'],
  template: '<section><slot /></section>',
});
const Input = defineComponent({
  name: 'InputField',
  props: { modelValue: String },
  emits: ['update:modelValue'],
  template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />',
});
const Button = defineComponent({ name: 'Button', template: '<button><slot /></button>' });
const prefix = 'settings.admin.priceUpload.';
const asset = (currencyCode: string) => ({ symbol: currencyCode + '-SYNTH', currencyCode, name: 'Synthetic' });
const fx = (currencyCode: string) => ({
  currencyCode,
  oldestDate: '2024-01-01T00:00:00.000Z',
  newestDate: '2027-01-01T00:00:00.000Z',
});

function mountWizard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const view = shallowMount(SecurityPriceUpload, {
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missing: (_locale, key) => key,
          messages: {
            en: {
              settings: {
                admin: {
                  priceUpload: {
                    result: {
                      inserted: 'Inserted {count}',
                      duplicates: 'Duplicates {count}, {action}',
                      duplicatesUpdated: 'updated',
                      duplicatesSkipped: 'skipped',
                      filtered: 'Filtered {count}',
                    },
                  },
                },
              },
            },
          },
        }),
        [VueQueryPlugin, { queryClient: client }],
      ],
      stubs: {
        ResponsiveDialog: Dialog,
        InputField: Input,
        Button,
        Callout: { template: '<section><slot /></section>' },
        SecurityPriceUploadFinalization: false,
      },
    },
  });
  const button = (key: string) => view.findAll('button').find((b) => b.text() === prefix + key)!;
  const select = async (currency: string) => {
    await view.get('input').setValue(currency);
    await vi.waitFor(() => expect(view.get('li').text()).toContain(currency + '-SYNTH'));
    await view.get('li').trigger('click');
    await flushPromises();
  };
  const prepare = async (currency: string) => {
    await select(currency);
    view.getComponent({ name: 'FileUpload' }).vm.$emit('fileLoaded', {
      content: [{ price: '12.50', date: '2026-01-03' }],
      fileName: 'synthetic.csv',
      fileType: 'csv',
    });
    await flushPromises();
    view
      .getComponent({ name: 'FieldMapper' })
      .vm.$emit('mappingComplete', { price: 'price', date: 'date' }, 'yyyy-MM-dd');
    await flushPromises();
    await button('fieldMapper.continueButton').trigger('click');
    await button('preview.continueButton').trigger('click');
  };
  return {
    view,
    client,
    button,
    select,
    prepare,
    close: () => view.getComponent(Dialog).vm.$emit('update:open', false),
  };
}

afterEach(() => vi.resetAllMocks());

describe('manual security price upload wizard', () => {
  it('does not replace the FX range with the stored price dates or hand old results to a reopened wizard', async () => {
    mocks.searchSecurities.mockImplementation(async ({ query }: { query: string }) => [asset(query)]);
    mocks.getPriceUploadInfo.mockImplementation(async (currency: string) => fx(currency));
    let settle!: (value: unknown) => void;
    const oldWrite = new Promise((resolve) => (settle = resolve));
    const response = {
      summary: { inserted: 1, duplicates: 0, filtered: 0 },
      newOldestDate: '2026-01-03T00:00:00.000Z',
      newNewestDate: '2026-01-03T00:00:00.000Z',
    };
    mocks.bulkUploadPrices.mockReturnValueOnce(oldWrite).mockResolvedValueOnce(response);
    const { view, client, button, prepare, close } = mountWizard();
    await prepare('USD');
    await button('options.uploadButton').trigger('click');
    expect(mocks.bulkUploadPrices).toHaveBeenCalledExactlyOnceWith({
      searchResult: asset('USD'),
      prices: [{ price: 12.5, currency: 'USD', date: '2026-01-03' }],
      autoFilter: true,
      override: false,
    });
    close();
    await flushPromises();
    await prepare('IDR');
    expect(button('options.uploadingButton').attributes('disabled')).toBeDefined();
    settle(response);
    await flushPromises();
    expect(mocks.addNotification).not.toHaveBeenCalled();
    expect(button('options.uploadButton').attributes('disabled')).toBeUndefined();
    await button('options.uploadButton').trigger('click');
    await flushPromises();
    expect(mocks.bulkUploadPrices).toHaveBeenCalledTimes(2);
    expect(mocks.bulkUploadPrices.mock.lastCall?.[0]?.searchResult).toEqual(asset('IDR'));
    expect(mocks.addNotification).toHaveBeenCalledTimes(1);
    expect(client.getQueryData(['security-price-upload-info', 'USD'])).toEqual(fx('USD'));
    expect(client.getQueryData(['security-price-upload-info', 'IDR'])).toEqual(fx('IDR'));
    view.unmount();
  });
});

describe('manual price upload finalization controls', () => {
  it.each([false, true])(
    'retains native options during back and reports the chosen duplicate mode (override=%s)',
    async (override) => {
      mocks.searchSecurities.mockImplementation(async ({ query }: { query: string }) => [asset(query)]);
      mocks.getPriceUploadInfo.mockImplementation(async (currency: string) => fx(currency));
      const pending = Promise.withResolvers<unknown>();
      mocks.bulkUploadPrices.mockReturnValueOnce(pending.promise);
      const { view, button, client, prepare } = mountWizard();
      const checkboxes = () => view.findAll<HTMLInputElement>('input[type="checkbox"]');
      try {
        await prepare('USD');
        expect(checkboxes().map(({ element }) => element.checked)).toEqual([true, false]);
        await checkboxes()[0]!.setValue(false);
        await checkboxes()[1]!.setValue(override);
        await button('options.backButton').trigger('click');
        expect(checkboxes()).toHaveLength(0);
        expect(mocks.bulkUploadPrices).not.toHaveBeenCalled();
        await button('preview.continueButton').trigger('click');
        expect(checkboxes().map(({ element }) => element.checked)).toEqual([false, override]);
        await button('options.uploadButton').trigger('click');
        expect(button('options.uploadingButton').attributes('disabled')).toBeDefined();
        expect(button('options.backButton').attributes('disabled')).toBeDefined();
        expect(mocks.bulkUploadPrices).toHaveBeenCalledExactlyOnceWith({
          searchResult: asset('USD'),
          prices: [{ price: 12.5, currency: 'USD', date: '2026-01-03' }],
          autoFilter: false,
          override,
        });
        pending.resolve({ summary: { inserted: 3, duplicates: 2, filtered: 1 } });
        await flushPromises();
        expect(view.text()).toContain('Inserted 3');
        expect(view.text()).toContain(`Duplicates 2, ${override ? 'updated' : 'skipped'}`);
        expect(view.text()).toContain('Filtered 1');
        expect(checkboxes()).toHaveLength(0);
        await button('result.uploadMoreButton').trigger('click');
        expect(view.get<HTMLInputElement>('input').element.value).toBe('');
        expect(view.text()).not.toContain('Inserted 3');
        expect(mocks.bulkUploadPrices).toHaveBeenCalledTimes(1);
      } finally {
        view.unmount();
        client.clear();
      }
    },
  );
});
