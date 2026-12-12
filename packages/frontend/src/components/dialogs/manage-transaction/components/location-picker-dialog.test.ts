import type { PlaceResult } from '@/common/utils/nominatim';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import LocationPickerDialog from './location-picker-dialog.vue';

const mocks = vi.hoisted(() => ({
  search: vi.fn(),
  reverse: vi.fn(),
  setting: vi.fn(),
  tileLayer: vi.fn(),
  map: vi.fn(),
  marker: vi.fn(),
  icon: vi.fn(),
  notify: vi.fn(),
}));
vi.mock('@/common/utils/nominatim', () => ({ searchPlaces: mocks.search, reverseGeocode: mocks.reverse }));
vi.mock('../composables/use-map-picker-setting', () => ({ useMapPickerSetting: mocks.setting }));
vi.mock('leaflet', () => ({
  default: { map: mocks.map, marker: mocks.marker, divIcon: mocks.icon, tileLayer: mocks.tileLayer },
}));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: mocks.notify }),
}));
vi.mock('@/components/common/responsive-dialog.vue', () => ({
  default: {
    props: ['open'],
    emits: ['update:open'],
    template: '<div v-if="open" role="dialog"><slot name="title"/><slot/><slot name="footer"/></div>',
  },
}));
vi.mock('@/components/lib/ui/tooltip', () => ({
  DesktopOnlyTooltip: { template: '<span><slot /></span>' },
}));

const first: PlaceResult = {
  latitude: 11.123456789,
  longitude: -22.987654321,
  label: 'Synthetic North',
  secondary: 'Region One',
};
const second: PlaceResult = {
  latitude: -15.1000007,
  longitude: 25.4000002,
  label: 'Synthetic South',
  secondary: 'Region Two',
};
const targetText = 'dialogs.manageTransaction.form.location.picker.';
const cleanups: Array<() => void> = [];
beforeEach(() => {
  vi.resetAllMocks();
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
});
afterEach(() => {
  cleanups.splice(0).forEach((dispose) => dispose());
  vi.useRealTimers();
});

async function fixture({ hasConsent = true }: { hasConsent?: boolean } = {}) {
  const consent = ref(hasConsent);
  const isUpdating = ref(false);
  const setEnabled = vi.fn();
  mocks.setting.mockReturnValue({ enabled: consent, isUpdating, setEnabled });
  const map = {
    setView: vi.fn().mockReturnThis(),
    on: vi.fn().mockReturnThis(),
    remove: vi.fn(),
    invalidateSize: vi.fn(),
  };
  const marker = { addTo: vi.fn().mockReturnThis(), on: vi.fn(), setLatLng: vi.fn() };
  mocks.map.mockReturnValue(map);
  mocks.marker.mockReturnValue(marker);
  mocks.tileLayer.mockReturnValue({ addTo: vi.fn() });

  const host = document.createElement('div');
  document.body.append(host);
  const view = mount(LocationPickerDialog, {
    attachTo: host,
    props: { open: false },
    global: {
      plugins: [createI18n({ legacy: false, locale: 'en-US', missingWarn: false, fallbackWarn: false })],
    },
  });
  cleanups.push(() => {
    view.unmount();
    host.remove();
  });
  await view.setProps({ open: true });
  await vi.dynamicImportSettled();
  await flushPromises();
  const field = () => view.get<HTMLInputElement>(`input[placeholder="${targetText}searchPlaceholder"]`);
  const options = () => view.get('#location-search-results').findAll<HTMLButtonElement>('[role="option"]');
  const btn = (label: string) => {
    const result = view.findAll('button').find((b) => b.text() === label);
    if (!result) throw new Error(`Expected button ${label}`);
    return result;
  };
  return { view, field, options, btn, map, consent, isUpdating, setEnabled };
}

it('keeps ordered search results, native pointer/keyboard intent, and exact coordinates/known label until confirmation', async () => {
  mocks.search.mockResolvedValueOnce([first, second]);
  const { view, field, options, btn, map } = await fixture();
  expect(mocks.tileLayer).toHaveBeenCalledTimes(1); // Leaflet is fully synthetic.
  expect(btn(`${targetText}confirm`).attributes('disabled')).toBeDefined();
  const input = field().element;
  input.focus();
  expect(document.activeElement).toBe(input);

  await field().setValue('  sear  ');
  await vi.advanceTimersByTimeAsync(399);
  expect(mocks.search).not.toHaveBeenCalled();
  await vi.advanceTimersByTimeAsync(1);
  await flushPromises();
  expect(mocks.search).toHaveBeenCalledExactlyOnceWith({
    query: 'sear',
    signal: expect.any(AbortSignal),
    language: 'en-US',
  });
  expect(view.get('#location-search-results').attributes('role')).toBe('listbox');
  expect(
    options().map((option) => [
      option.attributes('id'),
      option.attributes('aria-selected'),
      ...option.findAll('span').map((span) => span.text()),
    ]),
  ).toEqual([
    ['location-search-option-0', 'true', first.label, first.secondary],
    ['location-search-option-1', 'false', second.label, second.secondary],
  ]);
  const option = options()[1]!;
  await field().trigger('keydown', { key: 'ArrowDown' });
  expect(options()[1]?.element).toBe(option.element);
  expect(options().map((row) => row.attributes('aria-selected'))).toEqual(['false', 'true']);
  await options()[0]?.trigger('mouseenter');
  expect(options().map((row) => row.attributes('aria-selected'))).toEqual(['true', 'false']);
  await field().trigger('keydown', { key: 'ArrowDown' });
  await field().trigger('keydown', { key: 'Enter' });
  expect(view.find('#location-search-results').exists()).toBe(false);
  expect(view.text()).toContain(second.label);
  expect(view.text()).toContain('-15.100001, 25.400000');
  expect(map.setView).toHaveBeenLastCalledWith([second.latitude, second.longitude], 16);
  expect(view.emitted('select')).toBeUndefined();
  expect(document.activeElement).toBe(input);
  await vi.advanceTimersByTimeAsync(600);
  expect(mocks.reverse).not.toHaveBeenCalled(); // Existing known-label adoption, no second lookup.

  input.blur();
  input.focus();
  await nextTick();
  await options()[0]?.trigger('click');
  expect(view.find('#location-search-results').exists()).toBe(false);
  expect(map.setView).toHaveBeenLastCalledWith([first.latitude, first.longitude], 16);
  expect(view.emitted('select')).toBeUndefined();

  await btn(`${targetText}confirm`).trigger('click');
  expect(view.emitted('select')).toEqual([
    [{ latitude: first.latitude, longitude: first.longitude, label: first.label }],
  ]);
  expect(view.emitted('update:open')).toEqual([[false]]);
});

it('keeps failed, empty and dismissed results distinct, restores focus on clear, and aborts late search on close', async () => {
  const late = Promise.withResolvers<PlaceResult[]>();
  mocks.search
    .mockRejectedValueOnce(new Error('synthetic failure'))
    .mockResolvedValueOnce([])
    .mockReturnValueOnce(late.promise);
  const { field, view } = await fixture();
  const query = async (value: string) => {
    await field().setValue(value);
    await vi.advanceTimersByTimeAsync(400);
    await flushPromises();
  };
  await query('failing place');
  expect(view.get('#location-search-results').text()).toBe(`${targetText}searchFailed`);
  await field().trigger('keydown', { key: 'Escape' });
  expect(view.find('#location-search-results').exists()).toBe(false);
  expect(view.find('[role="dialog"]').exists()).toBe(true);
  expect(view.emitted('update:open')).toBeUndefined();

  await query('empty place');
  expect(view.get('#location-search-results').text()).toBe(`${targetText}noResults`);
  const clear = view.get<HTMLButtonElement>('button[aria-label="common.actions.clear"]');
  clear.element.focus();
  await clear.trigger('click');
  await nextTick();
  expect(view.find('#location-search-results').exists()).toBe(false);
  expect(field().element.value).toBe('');
  expect(document.activeElement).toBe(field().element);

  await query('late place');
  const call = mocks.search.mock.lastCall?.[0] as { signal: AbortSignal } | undefined;
  expect(call?.signal.aborted).toBe(false);
  await view.setProps({ open: false });
  expect(call?.signal.aborted).toBe(true);
  late.resolve([first]);
  await flushPromises();
  expect(view.find('#location-search-results').exists()).toBe(false);
  expect(view.emitted('select')).toBeUndefined();
  expect(mocks.reverse).not.toHaveBeenCalled();
});

it('retains map consent and pending controls without map/provider requests while not enabled', async () => {
  const { view, btn, isUpdating, setEnabled } = await fixture({ hasConsent: false });
  expect(view.text()).toContain(`${targetText}consent.description`);
  expect(view.find('input').exists()).toBe(false);
  const enable = btn(`${targetText}consent.enable`);
  isUpdating.value = true;
  await nextTick();
  expect(enable.attributes('disabled')).toBeDefined();
  await enable.trigger('click');
  expect(setEnabled).not.toHaveBeenCalled();
  isUpdating.value = false;
  await nextTick();
  await enable.trigger('click');
  expect(setEnabled).toHaveBeenCalledExactlyOnceWith({ value: true });
  expect(mocks.map).not.toHaveBeenCalled();
  expect(mocks.tileLayer).not.toHaveBeenCalled();
  expect(mocks.search).not.toHaveBeenCalled();
  expect(mocks.reverse).not.toHaveBeenCalled();
});
