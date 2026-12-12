import type { BrandLogoSearchResult } from '@/api/brand-logos';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import LogoSearch from './logo-search.vue';
import type { LogoSelection } from './logo-selection';

const mocks = vi.hoisted(() => ({
  search: vi.fn(),
  config: { logoDevToken: 'synthetic-configured' },
}));

vi.mock('@/common/config', () => ({ config: mocks.config }));
vi.mock('@/common/utils/logo-url', () => ({
  getServiceLogoUrl: ({ domain }: { domain: string }) => `synthetic:${domain}`,
}));
vi.mock('@/api/brand-logos', () => ({ searchBrandLogo: mocks.search }));
vi.mock('./async-logo.vue', () => ({
  default: {
    props: ['url', 'alt'],
    template: '<span :data-image="url" :data-alt="alt" />',
  },
}));
vi.mock('./brand-logo.vue', () => ({
  default: { props: ['domain', 'name', 'initials', 'color'], template: '<span :data-initials="initials" />' },
}));
vi.mock('./logo-color-picker.vue', () => ({ default: { props: ['modelValue'], template: '<span />' } }));
vi.mock('./logo-icon-fields.vue', () => ({ default: { props: ['icon', 'color', 'name'], template: '<span />' } }));

const cleanups: Array<() => void> = [];
beforeEach(() => {
  vi.resetAllMocks();
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
  mocks.config.logoDevToken = 'synthetic-configured';
});
afterEach(() => {
  cleanups.splice(0).forEach((dispose) => dispose());
  vi.useRealTimers();
});

async function settle() {
  await flushPromises();
  await vi.advanceTimersByTimeAsync(1);
  await nextTick();
}

function fixture({ name = 'a', selection = null }: { name?: string; selection?: LogoSelection | null } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const host = document.createElement('div');
  document.body.append(host);
  const wrapper = mount(LogoSearch, {
    attachTo: host,
    props: { nameForSearch: name, selection, tabs: ['brand', 'letters'] },
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient: client }],
        createI18n({
          legacy: false,
          locale: 'en-US',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            'en-US': { common: { logo: { useDomainDirectly: 'Use {domain} directly' } } },
          },
        }),
      ],
    },
  });
  const input = () => wrapper.get<HTMLInputElement>('[data-test="logo-search-input"]');
  const options = () => wrapper.get('[role="listbox"]').findAll<HTMLButtonElement>('[role="option"]');
  cleanups.push(() => {
    wrapper.unmount();
    client.clear();
    host.remove();
  });
  return { client, wrapper, input, options };
}

const hit: BrandLogoSearchResult = {
  domain: 'mint.example.invalid',
  name: 'Synthetic Brand A',
  logoUrl: 'synthetic:a',
};
const other: BrandLogoSearchResult = {
  domain: 'other.example.invalid',
  name: 'Synthetic Brand B',
  logoUrl: 'synthetic:b',
};

describe('logo brand results preserve request identity and controlled selections', () => {
  it('keeps the raw search focus, debounce/skeleton and existing results selection/data semantics exact', async () => {
    const first = Promise.withResolvers<{ results: BrandLogoSearchResult[] }>();
    const domain = Promise.withResolvers<{ results: BrandLogoSearchResult[] }>();
    mocks.search.mockReturnValueOnce(first.promise).mockReturnValueOnce(domain.promise);
    const { input, options, wrapper, client } = fixture({ selection: { kind: 'brand', domain: hit.domain } });
    await nextTick();
    expect(wrapper.text()).toContain('common.logo.searchHint');
    expect(mocks.search).not.toHaveBeenCalled();
    const field = input().element;
    expect(field.getAttribute('placeholder')).toBe('common.logo.searchPlaceholder');
    field.focus();
    expect(document.activeElement).toBe(field);
    expect([field.selectionStart, field.selectionEnd]).toEqual([0, 1]);

    await input().setValue('  syn  ');
    expect(wrapper.findAll('.animate-pulse')).toHaveLength(12);
    await vi.advanceTimersByTimeAsync(299);
    expect(mocks.search).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(1);
    expect(mocks.search).toHaveBeenCalledExactlyOnceWith({ q: 'syn' });
    first.resolve({ results: [hit, other] });
    await settle();
    expect(options().map((row) => row.get('[data-image]').attributes('data-alt'))).toEqual([hit.name, other.name]);
    expect(options().map((row) => row.attributes('aria-selected'))).toEqual(['true', 'false']);
    expect(options()[0]?.get('[data-image]').attributes('data-image')).toBe(hit.logoUrl);
    expect(wrapper.emitted('select')).toBeUndefined();

    await input().setValue(` ${hit.domain} `);
    const promoted = options()[0]!;
    expect(promoted.text()).toBe(`Use ${hit.domain} directly${hit.domain}`);
    expect(promoted.get('[data-image]').attributes('data-image')).toBe(`synthetic:${hit.domain}`);
    expect(promoted.attributes('aria-selected')).toBe('true');
    // The old non-synthetic query result may leave while the new query loads,
    // but the immediate synthetic result keeps the same keyed native option.
    await vi.advanceTimersByTimeAsync(300);
    expect(mocks.search.mock.calls).toEqual([[{ q: 'syn' }], [{ q: hit.domain }]]);
    expect(wrapper.findAll('.animate-pulse')).toHaveLength(0);
    expect(options()[0]?.element).toBe(promoted.element);
    promoted.element.focus();
    expect(document.activeElement).toBe(promoted.element);
    domain.resolve({ results: [hit, other] });
    await settle();
    expect(options()).toHaveLength(2);
    expect(options()[0]?.element).toBe(promoted.element);
    expect(document.activeElement).toBe(promoted.element);
    expect(options()[1]?.text()).toContain(other.name);
    expect(client.getQueryData(['brand-logo-search', 'syn'])).toEqual({ results: [hit, other] });
    expect(client.getQueryData(['brand-logo-search', hit.domain])).toEqual({ results: [hit, other] });
    expect(wrapper.emitted('select')).toBeUndefined();

    await wrapper.setProps({ selection: { kind: 'brand', domain: other.domain } });
    expect(options().map((row) => row.attributes('aria-selected'))).toEqual(['false', 'true']);
    await options()[0]?.trigger('click');
    expect(wrapper.emitted('select')).toEqual([[{ kind: 'brand', domain: hit.domain }]]);
  });

  it('keeps zero-result and failure distinct, and exposes the existing Letters fallback without selection', async () => {
    mocks.search.mockResolvedValueOnce({ results: [] }).mockRejectedValueOnce(new Error('synthetic failure'));
    const { input, wrapper } = fixture({ name: 'initial name' });
    await settle();
    expect(wrapper.text()).toContain('common.logo.noResults');
    expect(wrapper.find('[data-test="logo-no-results-letters"]').exists()).toBe(true);
    expect(wrapper.text()).not.toContain('common.logo.searchError');

    await input().setValue('another search');
    expect(wrapper.find('[data-test="logo-no-results-letters"]').exists()).toBe(false);
    await vi.advanceTimersByTimeAsync(300);
    await settle();
    expect(wrapper.text()).toContain('common.logo.searchError');
    expect(wrapper.find('[data-test="logo-no-results-letters"]').exists()).toBe(false);
    expect(wrapper.find('[role="listbox"]').exists()).toBe(false);
    expect(wrapper.emitted('select')).toBeUndefined();

    await input().setValue('initial name');
    await vi.advanceTimersByTimeAsync(300);
    await settle();
    expect(mocks.search).toHaveBeenCalledTimes(2); // Original query was fresh in cache.
    await wrapper.get('[data-test="logo-no-results-letters"]').trigger('click');
    expect(wrapper.get('[data-test="logo-tab-letters"]').attributes('data-state')).toBe('active');
    expect(wrapper.get<HTMLInputElement>('[data-test="logo-letters-input"]').element.value).toBe('IN');
    expect(wrapper.emitted('select')).toBeUndefined();
  });

  it('does not query an unavailable brand provider and leaves the explicit Letters fallback unchanged', async () => {
    mocks.config.logoDevToken = '';
    const { wrapper } = fixture({ name: 'Unavailable', selection: { kind: 'brand', domain: hit.domain } });
    await settle();
    expect(wrapper.find('[data-test="logo-brand-unavailable"]').exists()).toBe(true);
    expect(wrapper.find('[data-test="logo-search-input"]').exists()).toBe(false);
    expect(mocks.search).not.toHaveBeenCalled();
    await wrapper.get('[data-test="logo-brand-unavailable-letters"]').trigger('click');
    expect(wrapper.get('[data-test="logo-tab-letters"]').attributes('data-state')).toBe('active');
    expect(wrapper.emitted('select')).toBeUndefined();
  });
});
