import type { DashboardWidgetConfig } from '@/api/user-settings';
import { type Ref, inject } from 'vue';

/** The dashboard slot owns the config ref; the grid owns persistence. Consumers keep their own save policy. */
export const useDashboardWidgetContext = () => {
  const widgetConfigRef = inject<Ref<DashboardWidgetConfig> | null>('dashboard-widget-config', null);
  const saveWidgetConfig =
    inject<(params: { widgetId: string; config: Record<string, unknown> }) => Promise<void>>(
      'dashboard-save-widget-config',
    );

  return { widgetConfigRef, saveWidgetConfig };
};
