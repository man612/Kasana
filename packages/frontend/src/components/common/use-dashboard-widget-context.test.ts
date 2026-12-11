import type { DashboardWidgetConfig } from '@/api/user-settings';
import { useWidgetConfigFlag } from '@/components/widgets/use-include-planned-config';
import { mount } from '@vue/test-utils';
import { describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';

import { useCategoryExclusionsConfig } from './category-exclusions/use-category-exclusions-config';
import { useDashboardWidgetContext } from './use-dashboard-widget-context';

const { notifyError } = vi.hoisted(() => ({ notifyError: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addErrorNotification: notifyError }),
}));
vi.mock('@/i18n', () => ({ i18n: { global: { t: (key: string) => key } } }));

const setup = (widgetConfig: DashboardWidgetConfig | null) => {
  const widgetConfigRef = ref(widgetConfig);
  const save = vi.fn<(params: { widgetId: string; config: Record<string, unknown> }) => Promise<void>>();
  save.mockResolvedValue(undefined);
  let context!: ReturnType<typeof useDashboardWidgetContext>;
  let exclusions!: ReturnType<typeof useCategoryExclusionsConfig>;
  let flag!: ReturnType<typeof useWidgetConfigFlag>;
  const wrapper = mount(
    defineComponent({
      setup() {
        context = useDashboardWidgetContext();
        exclusions = useCategoryExclusionsConfig();
        flag = useWidgetConfigFlag({
          key: 'showReached',
          defaultValue: false,
          optimistic: true,
          saveErrorKey: 'test.error',
        });
        return () => null;
      },
    }),
    { global: { provide: { 'dashboard-widget-config': widgetConfigRef, 'dashboard-save-widget-config': save } } },
  );
  return { context, exclusions, flag, widgetConfigRef, save, dispose: () => wrapper.unmount() };
};

describe('dashboard widget config consumer ownership', () => {
  it('keeps provider refs and per-widget writes independent; never sends unrelated settings', async () => {
    const a = setup({ widgetId: 'cash-flow', colSpan: 1, config: { excludedCategoryIds: ['a', 5], untouched: 10 } });
    const b = setup({ widgetId: 'goals', colSpan: 1, config: { showReached: true, untouched: 20 } });
    try {
      expect(a.context.widgetConfigRef).toBe(a.widgetConfigRef);
      expect(b.context.widgetConfigRef).toBe(b.widgetConfigRef);
      expect(a.exclusions.excludedCategoryIds.value).toEqual(['a']);
      expect(b.flag.isOn.value).toBe(true);
      await a.exclusions.persistExcludedCategories({ categoryIds: ['x'] });
      await b.flag.setFlag({ value: false });
      expect(a.save).toHaveBeenCalledExactlyOnceWith({ widgetId: 'cash-flow', config: { excludedCategoryIds: ['x'] } });
      expect(b.save).toHaveBeenCalledExactlyOnceWith({ widgetId: 'goals', config: { showReached: false } });
      expect(a.widgetConfigRef.value?.config).toEqual({ excludedCategoryIds: ['a', 5], untouched: 10 });
      expect(b.widgetConfigRef.value?.config).toEqual({ showReached: true, untouched: 20 });
    } finally {
      a.dispose();
      b.dispose();
    }
  });

  it('preserves absent config guards and reactivity when the slot supplies a new config', async () => {
    const s = setup(null);
    try {
      expect(s.exclusions.excludedCategoryIds.value).toEqual([]);
      expect(s.flag.isOn.value).toBe(false);
      await s.exclusions.persistExcludedCategories({ categoryIds: ['x'] });
      await s.flag.setFlag({ value: true });
      expect(s.save).not.toHaveBeenCalled();
      s.widgetConfigRef.value = {
        widgetId: 'new-widget',
        colSpan: 1,
        config: { showReached: true, excludedCategoryIds: ['z'] },
      };
      expect(s.exclusions.excludedCategoryIds.value).toEqual(['z']);
      expect(s.flag.isOn.value).toBe(true);
      await s.exclusions.persistExcludedCategories({ categoryIds: [] });
      expect(s.save).toHaveBeenCalledExactlyOnceWith({ widgetId: 'new-widget', config: { excludedCategoryIds: [] } });
    } finally {
      s.dispose();
    }
  });

  it('keeps exclusion failures caller-owned and the optimistic flag rollback/retry unchanged', async () => {
    const s = setup({ widgetId: 'goals', colSpan: 1, config: { showReached: false } });
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => {});
    notifyError.mockClear();
    try {
      s.save.mockRejectedValueOnce(new Error('exclude rejected'));
      await expect(s.exclusions.persistExcludedCategories({ categoryIds: ['x'] })).rejects.toThrow('exclude rejected');
      expect(notifyError).not.toHaveBeenCalled();
      const pending = Promise.withResolvers<void>();
      s.save.mockReturnValueOnce(pending.promise);
      const update = s.flag.setFlag({ value: true });
      expect(s.flag.isOn.value).toBe(true);
      pending.reject(new Error('flag rejected'));
      await update;
      expect(s.flag.isOn.value).toBe(false);
      expect(notifyError).toHaveBeenCalledExactlyOnceWith('test.error');
      await s.flag.setFlag({ value: true });
      expect(s.save).toHaveBeenLastCalledWith({ widgetId: 'goals', config: { showReached: true } });
      expect(s.flag.isOn.value).toBe(false);
    } finally {
      consoleError.mockRestore();
      s.dispose();
    }
  });
});
