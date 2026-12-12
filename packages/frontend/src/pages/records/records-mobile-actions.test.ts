// @vitest-environment jsdom
import type { UserSettingsSchema } from '@/api/user-settings';
import { mount } from '@vue/test-utils';
import { defineComponent, h, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import Records from './root.vue';

const { patch, routerPush, notify } = vi.hoisted(() => ({ patch: vi.fn(), routerPush: vi.fn(), notify: vi.fn() }));
const width = ref(600);
const settings = ref<Partial<UserSettingsSchema>>({});
const isTrashFetched = ref(false);
const isTrashError = ref(false);
const trashEntries = ref<object[]>([]);
vi.mock('@vueuse/core', async (load) => ({
  ...(await load<typeof import('@vueuse/core')>()),
  useElementSize: () => ({ width }),
  useMediaQuery: () => ref(false),
}));
vi.mock('@/composable/data-queries/user-settings', () => ({ useUserSettings: () => ({ data: settings, patch }) }));
vi.mock('@/pages/transactions-trash/use-transactions-trash', () => ({
  useTransactionsTrash: () => ({ data: trashEntries, isFetched: isTrashFetched, isError: isTrashError }),
}));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addWarningNotification: notify }),
}));
vi.mock('vue-router', async (load) => ({
  ...(await load<typeof import('vue-router')>()),
  useRouter: () => ({ push: routerPush }),
}));
vi.mock('@/components/records-filters/transactions-with-filters', () => ({
  useTransactionsWithFilters: () => ({
    isResetButtonDisabled: ref(true),
    isAnyFiltersApplied: ref(false),
    filters: ref({}),
    appliedFilters: ref({}),
    isFetched: ref(true),
    transactionsListRef: ref(null),
  }),
}));
vi.mock('@/components/transactions-list/use-transaction-time-grouping', () => ({
  useTransactionTimeGrouping: () => ({ mode: ref('day'), showTime: ref(false), showCheckboxes: ref(false) }),
}));
vi.mock('./components/use-records-filter-session', () => ({
  useRecordsFilterSession: () => ({
    timeGroupRange: ref(undefined),
    contentFiltersActive: ref(false),
    selectionScopeKey: ref('fixture'),
  }),
}));
vi.mock('@/components/transactions-table/use-table-columns', () => ({
  useTableColumns: () => ({ visibleColumns: ref([]), configurableColumns: ref([]) }),
}));

const ColumnSettingsBoundary = defineComponent({
  props: { open: Boolean, anchor: HTMLElement },
  emits: ['update:open'],
  setup:
    (props, { emit }) =>
    () =>
      h('button', {
        type: 'button',
        'data-test': 'settings-boundary',
        'aria-expanded': props.open,
        'data-anchor-has-control': props.anchor?.querySelector('button')?.getAttribute('aria-label'),
        onClick: () => emit('update:open', false),
      }),
});

const cleanup: (() => void)[] = [];
afterEach(() => {
  cleanup.splice(0).forEach((unmount) => unmount());
  vi.restoreAllMocks();
  vi.clearAllMocks();
  width.value = 600;
  settings.value = {};
  isTrashFetched.value = false;
  isTrashError.value = false;
  trashEntries.value = [];
});

function setup() {
  const view = mount(Records, {
    attachTo: document.body,
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              common: { actions: { more: 'More' } },
              navigation: { transactions: 'Records', trash: 'Trash' },
              transactions: {
                table: {
                  viewToggle: { list: 'List', table: 'Table' },
                  columnConfig: { title: 'Table settings' },
                  fullscreen: { enter: 'Focus table' },
                },
                trashPage: { emptyTitle: 'Trash is empty' },
              },
            },
          },
        }),
      ],
      stubs: {
        PageWrapper: { template: '<main><slot /></main>' },
        DesktopOnlyTooltip: { template: '<slot />' },
        NavigationSectionTitle: true,
        FiltersDialog: true,
        FiltersToolbar: { template: '<div><slot name="actions" /></div>' },
        SavedViewsMenu: true,
        UpcomingSection: true,
        RecordsListSurface: true,
        RecordsTableSurface: {
          props: { isFullscreen: Boolean },
          template: '<div><slot v-if="isFullscreen" name="focus-tools" /></div>',
        },
        RecordsFocusToolbar: { template: '<div><slot name="table-settings" /></div>' },
        ColumnConfigPopover: ColumnSettingsBoundary,
      },
    },
  });
  cleanup.push(() => view.unmount());
  const more = () => view.get<HTMLButtonElement>('button[aria-label="More"]');
  const menuItems = (role: string) => Array.from(document.querySelectorAll<HTMLElement>(`[role="${role}"]`));
  const menuItem = (role: string, name: string) => {
    const item = menuItems(role).find((node) => node.textContent?.trim() === name);
    expect(item, name).toBeDefined();
    return item!;
  };
  const openMenu = async () => {
    more().element.focus();
    await more().trigger('keydown', { key: 'ArrowDown' });
    await vi.waitFor(() => expect(document.querySelector('[role="menu"]')).not.toBeNull());
  };
  return { view, more, menuItems, menuItem, openMenu };
}

it('opens the settings for the chosen compact table only after the menu closes and keeps its anchor', async () => {
  const { view, more, menuItems, menuItem, openMenu } = setup();
  const settingsSelector = '[data-test=settings-boundary]';

  expect(view.find(settingsSelector).exists()).toBe(false);
  await openMenu();
  expect(menuItems('menuitemradio').map((node) => node.textContent?.trim())).toEqual(['List', 'Table']);
  expect(menuItem('menuitemradio', 'List').getAttribute('aria-checked')).toBe('true');
  expect(menuItems('menuitem').some((node) => node.textContent?.trim() === 'Table settings')).toBe(false);
  menuItem('menuitemradio', 'Table').click();
  await vi.waitFor(() => expect(view.get(settingsSelector).attributes('data-anchor-has-control')).toBe('More'));
  expect(patch).toHaveBeenCalledExactlyOnceWith({ ui: { transactionsTable: { mobileView: 'table' } } });
  expect(document.querySelector('[role="menu"]')).toBeNull();
  expect(view.get(settingsSelector).attributes('aria-expanded')).toBe('false');

  const focusReturn = vi.spyOn(more().element.parentElement!, 'focus');
  await openMenu();
  expect(menuItem('menuitemradio', 'Table').getAttribute('aria-checked')).toBe('true');
  expect(view.get(settingsSelector).attributes('aria-expanded')).toBe('false');
  menuItem('menuitem', 'Table settings').click();
  await vi.waitFor(() => expect(view.get(settingsSelector).attributes('aria-expanded')).toBe('true'));
  expect(document.querySelector('[role="menu"]')).toBeNull();
  // The real Reka layer schedules trigger focus on ordinary dismissals; the
  // settings handoff cancels that return before opening the anchored popover.
  expect(focusReturn).not.toHaveBeenCalled();
  expect(view.findAll(settingsSelector)).toHaveLength(1);
  await view.get(settingsSelector).trigger('click');
  expect(view.get(settingsSelector).attributes('aria-expanded')).toBe('false');

  await openMenu();
  menuItem('menuitem', 'Table settings').dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
  await vi.waitFor(() => expect(document.querySelector('[role="menu"]')).toBeNull());
  await vi.waitFor(() => expect(focusReturn).toHaveBeenCalledTimes(1));
  expect(view.get(settingsSelector).attributes('aria-expanded')).toBe('false');
  await openMenu();
  menuItem('menuitem', 'Focus table').click();
  await vi.waitFor(() => expect(view.find('button[aria-label="More"]').exists()).toBe(false));
  expect(view.findAll(settingsSelector)).toHaveLength(1);
  expect(view.get(settingsSelector).attributes('data-anchor-has-control')).toBeUndefined();
  expect(view.get(settingsSelector).attributes('aria-expanded')).toBe('false');
  expect(patch).toHaveBeenCalledTimes(1);
  expect(routerPush).not.toHaveBeenCalled();
  expect(notify).not.toHaveBeenCalled();
});
