import type { DashboardWidgetConfig } from '@/api/user-settings';
import { DEFAULT_DASHBOARD_LAYOUT } from '@/components/widgets/widget-registry';
import { useUserStore } from '@/stores/user';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ref } from 'vue';

const settings = ref<{ dashboard?: { widgets: DashboardWidgetConfig[] } } | null>(null);
const patchAsync = vi.fn();

vi.mock('@/composable/data-queries/user-settings', () => ({
  useUserSettings: () => ({ data: settings, isPending: ref(false), patchAsync }),
}));

vi.mock('@/lib/posthog', () => ({ trackAnalyticsEvent: vi.fn() }));

import { useDashboardLayout } from './use-dashboard-layout';

describe('useDashboardLayout.saveWidgetConfigDirect', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    useUserStore().$patch({ user: { id: 42 } });
    patchAsync.mockReset();
  });

  it('saves config on top of the default layout when no layout is saved yet', async () => {
    settings.value = {};
    const widgetId = DEFAULT_DASHBOARD_LAYOUT[0]!.widgetId;

    await useDashboardLayout().saveWidgetConfigDirect({ widgetId, config: { spikesEnabled: false } });

    expect(patchAsync).toHaveBeenCalledTimes(1);
    const { widgets } = patchAsync.mock.calls[0]![0].dashboard;
    expect(widgets).toHaveLength(DEFAULT_DASHBOARD_LAYOUT.length);
    expect(widgets.find((w: DashboardWidgetConfig) => w.widgetId === widgetId).config).toMatchObject({
      spikesEnabled: false,
    });
  });

  it('keeps an explicitly empty layout, including while settings reload', async () => {
    settings.value = { dashboard: { widgets: [] } };
    const layout = useDashboardLayout();
    expect(layout.activeWidgets.value).toEqual([]);
    await layout.saveWidgetConfigDirect({
      widgetId: DEFAULT_DASHBOARD_LAYOUT[0]!.widgetId,
      config: { spikesEnabled: false },
    });
    expect(patchAsync).not.toHaveBeenCalled();

    settings.value = null;
    expect(layout.activeWidgets.value).toEqual([]);
  });

  it('accepts reorder only in edit mode and saves the captured draft order', async () => {
    const initial = DEFAULT_DASHBOARD_LAYOUT.slice(0, 2).map((widget) => ({
      ...widget,
      config: { marker: 'initial' },
    }));
    settings.value = { dashboard: { widgets: initial } };
    const layout = useDashboardLayout();
    const ids = initial.map((widget) => widget.widgetId);
    const reversed = [...ids].reverse();
    const order = () => layout.displayWidgets.value.map((widget) => widget.widgetId);

    expect(ids).toHaveLength(2);
    layout.reorderWidgets([...initial].reverse());
    expect(order()).toEqual(ids);
    layout.enterEditMode();
    const firstDraftWidget = layout.displayWidgets.value[0]!;
    layout.reorderWidgets([...layout.displayWidgets.value].reverse());
    expect(order()).toEqual(reversed);
    expect(layout.displayWidgets.value[1]).toBe(firstDraftWidget);
    layout.updateWidgetConfig({ widgetId: ids[0]!, key: 'marker', value: 'edited' });
    expect(initial[0]!.config.marker).toBe('initial');
    expect(layout.activeWidgets.value.map((widget) => widget.widgetId)).toEqual(ids);
    expect(patchAsync).not.toHaveBeenCalled();

    const save = layout.saveLayout();
    layout.reorderWidgets([...layout.displayWidgets.value].reverse());
    await save;
    expect(patchAsync).toHaveBeenCalledExactlyOnceWith({
      dashboard: { widgets: [{ ...initial[1] }, { ...initial[0], config: { marker: 'edited' } }] },
    });
  });

  it('restores the published order on cancel and ignores a late reorder', () => {
    const initial = DEFAULT_DASHBOARD_LAYOUT.slice(0, 2);
    settings.value = { dashboard: { widgets: initial } };
    const layout = useDashboardLayout();
    layout.enterEditMode();
    const reordered = [...layout.displayWidgets.value].reverse();
    layout.reorderWidgets(reordered);
    layout.cancelEdit();
    layout.reorderWidgets(reordered);
    expect(layout.displayWidgets.value).toEqual(initial);
    expect(patchAsync).not.toHaveBeenCalled();
    layout.enterEditMode();
    expect(layout.displayWidgets.value).toEqual(initial);
  });
});
