// @vitest-environment jsdom
import type { DashboardWidgetConfig } from '@/api/user-settings';
import commonMessages from '@/i18n/locales/chunks/en/common.json';
import dashboardMessages from '@/i18n/locales/chunks/en/pages/dashboard.json';
import { mount } from '@vue/test-utils';
import { nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import SettingsPopover from './balance-trend-settings-popover.vue';

vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: vi.fn() }),
}));
vi.mock('@/composable/formatters', () => ({ useFormatCurrency: () => ({ getCurrencySymbol: () => 'Rp' }) }));

function render() {
  const config = ref<DashboardWidgetConfig>({
    widgetId: 'synthetic-balance-trend',
    colSpan: 2,
    config: {
      fitToLatestData: true,
      includeVehiclesInTotal: false,
      includeVenturesInTotal: true,
      includeLoansInTotal: false,
      spikesEnabled: true,
      spikePercentThreshold: 12,
      spikeAbsoluteThreshold: 500,
      spikeMaxCount: 6,
    },
  });
  const save = vi
    .fn<(params: { widgetId: string; config: Record<string, unknown> }) => Promise<void>>()
    .mockResolvedValue(undefined);
  const wrapper = mount(SettingsPopover, {
    props: { isProjectionActive: true },
    attachTo: document.body,
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en-US',
          messages: { 'en-US': { ...commonMessages, ...dashboardMessages } },
        }),
      ],
      provide: { 'dashboard-widget-config': config, 'dashboard-save-widget-config': save },
      stubs: { HintIcon: { props: ['content'], template: '<span :data-tip="content" />' } },
    },
  });
  const dialog = () => document.querySelector<HTMLElement>('[role="dialog"][data-state="open"]');
  const activePanel = () => dialog()?.querySelector<HTMLElement>('div.self-start:not([aria-hidden="true"])');
  const action = (label: string) => {
    const element = [...(activePanel()?.querySelectorAll<HTMLButtonElement>('button') ?? [])].find((button) =>
      button.textContent?.trim().startsWith(label),
    );
    if (!element) throw new Error(`Missing button ${label} in the active native panel`);
    return element;
  };
  const tickClick = async (button: HTMLButtonElement) => {
    button.click();
    await nextTick();
  };
  const opener = wrapper.get<HTMLButtonElement>('button[aria-label="Settings"]').element;
  return { wrapper, opener, dialog, activePanel, action, tickClick, config, save };
}

beforeEach(() => {
  vi.stubGlobal(
    'ResizeObserver',
    class {
      observe() {}
      unobserve() {}
      disconnect() {}
    },
  );
});
afterEach(() => {
  document.body.replaceChildren();
  vi.unstubAllGlobals();
});

describe('Balance Trend settings native panel and persistence boundaries', () => {
  it('displays persisted exclusions in switch order and writes only the exact changed setting', async () => {
    const w = render();
    try {
      w.opener.focus();
      await w.tickClick(w.opener);
      await vi.waitFor(() => expect(w.dialog()?.contains(document.activeElement)).toBe(true));
      expect(w.action('Include in total').textContent).toContain('Excluding Vehicles, Loans');
      const fit = w.activePanel()?.querySelector<HTMLButtonElement>('button[role="switch"]');
      expect(fit?.disabled).toBe(true);
      fit?.click();
      expect(w.save).not.toHaveBeenCalled();

      await w.tickClick(w.action('Include in total'));
      expect(w.activePanel()?.querySelector('header')?.textContent).toContain('Include in total');
      const toggles = Array.from(w.activePanel()!.querySelectorAll<HTMLButtonElement>('button[role="switch"]'));
      expect(toggles.map((toggle) => toggle.parentElement?.textContent?.trim())).toEqual([
        'Vehicles',
        'Ventures',
        'Loans',
      ]);
      expect(toggles.map((toggle) => toggle.getAttribute('aria-checked'))).toEqual(['false', 'true', 'false']);
      expect(toggles[2]?.parentElement?.querySelector('[data-tip]')?.getAttribute('data-tip')).toContain(
        'your outstanding loan balances are subtracted',
      );
      expect(w.dialog()?.querySelector('[aria-hidden="true"][inert]')?.textContent).toContain('Spike markers');

      await w.tickClick(toggles[1]!);
      await w.tickClick(toggles[2]!);
      expect(w.save.mock.calls).toStrictEqual([
        [{ widgetId: 'synthetic-balance-trend', config: { includeVenturesInTotal: false } }],
        [{ widgetId: 'synthetic-balance-trend', config: { includeLoansInTotal: true } }],
      ]);
      expect(toggles.map((toggle) => toggle.getAttribute('aria-checked'))).toEqual(['false', 'true', 'false']);
      w.config.value = {
        ...w.config.value,
        config: { ...w.config.value.config, includeVenturesInTotal: false, includeLoansInTotal: true },
      };
      await nextTick();
      expect(toggles.map((toggle) => toggle.getAttribute('aria-checked'))).toEqual(['false', 'false', 'true']);
      expect(w.activePanel()?.querySelectorAll('button[role="switch"]')[1]).toBe(toggles[1]);

      await w.tickClick(w.activePanel()!.querySelector('header button')!);
      expect(w.action('Include in total').textContent).toContain('Excluding Vehicles, Ventures');
      expect(w.save).toHaveBeenCalledTimes(2);

      w.config.value.config!.includeVehiclesInTotal = null;
      await nextTick();
      expect(w.action('Include in total').textContent).toContain('Excluding Ventures');
      await w.tickClick(w.action('Include in total'));
      expect(toggles.map((toggle) => toggle.getAttribute('aria-checked'))).toEqual(['true', 'false', 'true']);
      expect(w.save).toHaveBeenCalledTimes(2);
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
      await vi.waitFor(() => expect(w.dialog()).toBeNull());
      await vi.waitFor(() => expect(document.activeElement).toBe(w.opener));
    } finally {
      w.wrapper.unmount();
    }
  });

  it('keeps spike draft validation separate from navigation and sends only numeric spike fields on accept', async () => {
    const w = render();
    try {
      await w.tickClick(w.opener);
      await w.tickClick(w.action('Spike markers'));
      const form = w.activePanel()!.querySelector<HTMLFormElement>('form')!;
      const [percent, absolute, max] = form.querySelectorAll<HTMLInputElement>('input[type="number"]');
      expect([percent?.value, absolute?.value, max?.value]).toEqual(['12', '500', '6']);
      const input = async (field: HTMLInputElement, value: string) => {
        field.value = value;
        field.dispatchEvent(new Event('input', { bubbles: true }));
        await nextTick();
      };
      await input(percent!, '51');
      percent!.dispatchEvent(new FocusEvent('blur'));
      await nextTick();
      await w.tickClick(w.action('Accept'));
      expect(w.save).not.toHaveBeenCalled();

      await input(percent!, '17');
      await input(absolute!, '650');
      await input(max!, '8');
      await w.tickClick(w.activePanel()!.querySelector('header button')!);
      await w.tickClick(w.action('Spike markers'));
      expect([percent?.value, absolute?.value, max?.value]).toEqual(['17', '650', '8']);
      expect(w.save).not.toHaveBeenCalled();
      await w.tickClick(w.action('Accept'));
      expect(w.save).toHaveBeenCalledExactlyOnceWith({
        widgetId: 'synthetic-balance-trend',
        config: { spikesEnabled: true, spikePercentThreshold: 17, spikeAbsoluteThreshold: 650, spikeMaxCount: 8 },
      });
    } finally {
      w.wrapper.unmount();
    }
  });
});
