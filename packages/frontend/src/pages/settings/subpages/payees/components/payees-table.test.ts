// @vitest-environment jsdom
import type { PayeeSortBy, PayeeSortDir, PayeeWithStats } from '@/api/payees';
import commonMessages from '@/i18n/locales/chunks/en/common.json';
import payeeMessages from '@/i18n/locales/chunks/en/pages/payees.json';
import { ROUTES_NAMES } from '@/routes/constants';
import { CATEGORIZATION_MODE, type RecordId, type TagModel } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { computed, defineComponent, h, ref, type Ref, watchEffect } from 'vue';
import { createI18n } from 'vue-i18n';
import { createMemoryHistory, createRouter } from 'vue-router';

import PayeesTable from './payees-table.vue';

const { read, loadTags, measureElement, fetchNextPage } = vi.hoisted(() => ({
  read: vi.fn(),
  loadTags: vi.fn(),
  measureElement: vi.fn(),
  fetchNextPage: vi.fn(),
}));

const rows = ref<PayeeWithStats[]>([]);
const tagsMap = ref<Record<string, TagModel>>({});
const baseCurrency = ref<{ currencyCode: string }>();
const width = ref(800);
const missingTail = ref(false);

vi.mock('pinia', async (load) => ({
  ...(await load<typeof import('pinia')>()),
  storeToRefs: (store: Record<string, unknown>) => store,
}));
vi.mock('@/stores/tags', () => ({ useTagsStore: () => ({ tagsMap, loadTags }) }));
vi.mock('@/composable/data-queries/currencies', () => ({ useBaseCurrency: () => ({ data: baseCurrency }) }));
vi.mock('@vueuse/core', async (load) => ({
  ...(await load<typeof import('@vueuse/core')>()),
  useElementSize: () => ({ width, height: ref(200) }),
}));
vi.mock('@/composable/data-queries/payees', () => ({
  useInfinitePayees: ({
    q,
    sortBy,
    sortDir,
  }: {
    q: Ref<string | undefined>;
    sortBy: Ref<PayeeSortBy>;
    sortDir: Ref<PayeeSortDir>;
  }) => {
    watchEffect(() => read({ q: q.value, by: sortBy.value, dir: sortDir.value }));
    return {
      list: rows,
      isLoading: ref(false),
      hasNextPage: ref(false),
      isFetchingNextPage: ref(false),
      fetchNextPage,
    };
  },
}));
vi.mock('@/composable/scroll-area-container', () => ({ useScrollAreaContainer: () => ref(null) }));
vi.mock('@/composable/use-virtualizer-scroll-memory', () => ({ useVirtualizerScrollMemory: vi.fn() }));
vi.mock('@/composable/virtualized-infinite-scroll', () => ({
  useVirtualizedInfiniteScroll: ({
    estimateSize,
    scrollMargin,
  }: {
    estimateSize: () => number;
    scrollMargin: Ref<number>;
  }) => ({
    virtualizer: ref({ measureElement }),
    virtualRows: computed(() =>
      Array.from({ length: rows.value.length + Number(missingTail.value) }, (_, index) => ({
        index,
        start: index * estimateSize() + scrollMargin.value,
      })),
    ),
    totalSize: computed(() => (rows.value.length + Number(missingTail.value)) * estimateSize()),
  }),
}));

const id = (value: number) => `00000000-0000-4000-8000-${String(value).padStart(12, '0')}` as RecordId;
const date = new Date('2026-05-01T12:00:00.000Z');
const localCategory = id(20);
const historicCategory = id(21);
const amberTag: TagModel = {
  id: id(30),
  userId: 1,
  name: 'Amber synthetic',
  color: '#442200',
  icon: null,
  description: null,
  createdAt: date,
};
const mintTag: TagModel = { ...amberTag, id: id(31), name: 'Mint synthetic', color: '#224400' };
const missingTag = id(32);

function payee(index: number, name: string, extra: Partial<PayeeWithStats> = {}): PayeeWithStats {
  return {
    id: id(index),
    userId: 1,
    name,
    normalizedName: name.toLowerCase(),
    defaultCategoryId: null,
    categorizationMode: CATEGORIZATION_MODE.enforce,
    defaultTagIds: [],
    defaultLocation: null,
    logoSource: null,
    logoDomain: null,
    logoInitials: name.slice(0, 2),
    logoColor: '#102030',
    logoIcon: null,
    logoImageId: null,
    createdAt: date,
    updatedAt: date,
    stats: null,
    ...extra,
  };
}

const positive = payee(1, 'Synthetic positive', {
  defaultCategoryId: localCategory,
  defaultTagIds: [mintTag.id, missingTag, amberTag.id],
  stats: {
    payeeId: id(1),
    transactionCount: 7,
    netFlowRef: 1234.56,
    topCategoryId: historicCategory,
    firstSeenAt: null,
    lastSeenAt: null,
  },
});
const negative = payee(2, 'Synthetic negative', {
  defaultTagIds: [missingTag],
  stats: {
    payeeId: id(2),
    transactionCount: 2,
    netFlowRef: -50.49,
    topCategoryId: historicCategory,
    firstSeenAt: null,
    lastSeenAt: null,
  },
});
const empty = payee(3, 'Synthetic empty');
const sortKeys = ['payees-table-sort-by', 'payees-table-sort-dir'];
const cleanup: (() => void)[] = [];

beforeEach(() => {
  vi.clearAllMocks();
  width.value = 800;
  missingTail.value = false;
  rows.value = [positive, negative, empty];
  tagsMap.value = { [amberTag.id]: amberTag, [mintTag.id]: mintTag };
  baseCurrency.value = undefined;
  sortKeys.forEach((key) => localStorage.removeItem(key));
});
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  sortKeys.forEach((key) => localStorage.removeItem(key));
});

async function render() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/mock-payees', component: { template: '<div />' } },
      { path: '/mock-payees/:id', name: ROUTES_NAMES.settingsPayeeDetail, component: { template: '<div />' } },
    ],
  });
  await router.push('/mock-payees');
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    fallbackLocale: 'en-US',
    missingWarn: false,
    fallbackWarn: false,
    messages: { 'en-US': { ...commonMessages, ...payeeMessages }, 'de-DE': {} },
  });
  const wrapper = mount(PayeesTable, {
    attachTo: document.body,
    global: {
      plugins: [router, i18n],
      stubs: {
        HintIcon: true,
        BrandLogo: {
          props: ['name', 'initials'],
          template: '<i :data-logo-name="name" :data-logo-initials="initials" />',
        },
        CategoryDisplay: { props: ['categoryId'], template: '<i :data-category="categoryId ?? \'none\'" />' },
        TagsIndicator: defineComponent({
          props: { tags: { type: Array, required: true } },
          setup: (props) => () =>
            h('i', { 'data-tag-chip-order': props.tags.map((entry) => (entry as TagModel).name).join('|') }),
        }),
        PayeesBulkActions: {
          props: ['selectedIds'],
          template: '<span :data-current-selection="selectedIds.join(\',\')" />',
        },
      },
    },
  });
  cleanup.push(() => wrapper.unmount());
  const row = (index: number) => wrapper.get<HTMLElement>(`[data-index="${index}"]`);
  const button = (text: string) => {
    const match = wrapper.findAll('button').find((item) => item.text() === text);
    expect(match).toBeDefined();
    return match!;
  };
  return { wrapper, row, button, router, i18n };
}

it('keeps compact and wide readouts identical in identity, category precedence, signed flow and tag-default absence', async () => {
  const { wrapper, row, router, i18n } = await render();
  expect(loadTags).toHaveBeenCalledTimes(1);
  const link = row(0).get<HTMLAnchorElement>('a');
  expect(link.attributes('href')).toBe(`/mock-payees/${positive.id}`);
  expect(link.findAll('[data-logo-name="Synthetic positive"][data-logo-initials="Sy"]')).toHaveLength(2);
  expect(link.findAll(`[data-category="${localCategory}"]`)).toHaveLength(2);
  expect(row(1).findAll(`[data-category="${historicCategory}"]`)).toHaveLength(2);
  expect(row(2).findAll('[data-category="none"]')).toHaveLength(2);
  expect(link.findAll('[data-tag-chip-order="Mint synthetic|Amber synthetic"]')).toHaveLength(2);
  expect(row(1).findAll('[data-tag-chip-order=""]')).toHaveLength(2);
  expect(row(1).text()).not.toContain('—');
  expect(row(2).text()).toContain('—');

  expect(link.findAll('.text-app-income-color').map((item) => item.text())).toEqual(['+$1,235', '+$1,235']);
  expect(
    row(1)
      .findAll('.text-app-expense-color')
      .map((item) => item.text()),
  ).toEqual(['-$50', '-$50']);
  expect(row(2).text()).toContain('+$0');
  expect(row(2).findAll('.text-app-income-color, .text-app-expense-color')).toHaveLength(0);
  expect(link.element.children[0]?.textContent).toContain('7 tx');
  expect(link.element.children[1]?.querySelectorAll('span')[1]?.textContent?.trim()).toBe('7');

  link.element.focus();
  baseCurrency.value = { currencyCode: 'EUR' };
  i18n.global.locale.value = 'de-DE';
  await vi.waitFor(() => {
    const formatted = new Intl.NumberFormat('de-DE', {
      style: 'currency',
      currency: 'EUR',
      signDisplay: 'always',
      maximumFractionDigits: 0,
    }).format(positive.stats!.netFlowRef);
    expect(
      row(0)
        .findAll('.text-app-income-color')
        .map((item) => item.text()),
    ).toEqual([formatted, formatted]);
  });
  expect(document.activeElement).toBe(link.element);
  expect(wrapper.get('[data-index="0"] a').element).toBe(link.element);
  await link.trigger('click');
  await vi.waitFor(() => expect(router.currentRoute.value.params.id).toBe(positive.id));
  expect(read).toHaveBeenCalledTimes(1);
  expect(fetchNextPage).not.toHaveBeenCalled();
});

it('leaves virtual measurement roots, compact Shift selection, query sort and selected-ID authority at table level', async () => {
  width.value = 400;
  missingTail.value = true;
  const { wrapper, row, button } = await render();
  expect(row(1).element.style.transform).toBe('translateY(64px)');
  expect(row(3).text()).toBe('Loading more…');
  expect(measureElement).toHaveBeenCalledWith(row(0).element);
  const firstMeasured = row(0).element;

  await button('Select').trigger('click');
  expect(row(0).find('a').exists()).toBe(false);
  const firstCheckbox = row(0).get<HTMLButtonElement>('[role="checkbox"]');
  await firstCheckbox.trigger('click');
  expect(firstCheckbox.attributes('aria-checked')).toBe('true');
  window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Shift' }));
  await row(2).get('[data-logo-name]').trigger('click');
  window.dispatchEvent(new KeyboardEvent('keyup', { key: 'Shift' }));
  expect(wrapper.get('[data-current-selection]').attributes('data-current-selection')?.split(',').sort()).toEqual(
    [positive.id, negative.id, empty.id].sort(),
  );

  rows.value = [negative, positive];
  await wrapper.setProps({ searchQuery: '  synthetic query  ' });
  expect(read).toHaveBeenLastCalledWith({ q: 'synthetic query', by: 'transactionCount', dir: 'desc' });
  expect(row(1).element).toBe(firstMeasured);
  expect(row(1).get('[role="checkbox"]').attributes('aria-checked')).toBe('true');
  expect(wrapper.get('[data-current-selection]').attributes('data-current-selection')?.split(',')).toHaveLength(3);

  width.value = 800;
  await vi.waitFor(() => expect(row(1).element.style.transform).toBe('translateY(48px)'));
  expect(row(1).element).toBe(firstMeasured);
  expect(row(1).get('a').attributes('href')).toBe(`/mock-payees/${positive.id}`);
  await button('Name').trigger('click');
  expect(read).toHaveBeenLastCalledWith({ q: 'synthetic query', by: 'name', dir: 'asc' });
  await button('Name').trigger('click');
  expect(read).toHaveBeenLastCalledWith({ q: 'synthetic query', by: 'name', dir: 'desc' });
  await button('Cancel').trigger('click');
  expect(wrapper.get('[data-current-selection]').attributes('data-current-selection')).toBe('');
  expect(loadTags).toHaveBeenCalledTimes(1);
});
