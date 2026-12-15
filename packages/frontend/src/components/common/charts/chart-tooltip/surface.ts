/**
 * Surface classes shared by the chart tooltip and any popper-based tooltip that
 * shows chart-like data, so both stay on the same tokens.
 */
export const CHART_TOOLTIP_SURFACE_CLASS =
  'lajur-floating-surface nx-tooltip-surface relative bg-card-tooltip text-card-tooltip-foreground rounded-xl border px-3.5 py-2.5 text-sm';

/** Grow to fit content, never past the viewport. */
export const CHART_TOOLTIP_SIZING_CLASS = 'w-max max-w-[calc(100vw-16px)] min-w-44';
