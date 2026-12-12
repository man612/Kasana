import { onScopeDispose } from 'vue';

const SPIKE_TAP_MOVE_LIMIT = 10;
const TOUCH_TOOLTIP_LINGER_MS = 320;

type PointInspection = { event: PointerEvent; inspect: () => void };

// Navigate actual series indices, not interpolated dates or monetary values.
export function getMiniKeyboardIndex({ key, index, pointCount }: { key: string; index: number; pointCount: number }) {
  if (pointCount <= 0) return undefined;
  switch (key) {
    case 'Home':
      return 0;
    case 'End':
      return pointCount - 1;
    case 'ArrowLeft':
    case 'ArrowDown':
      return Math.max(0, index - 1);
    case 'ArrowRight':
    case 'ArrowUp':
      return Math.min(pointCount - 1, index + 1);
    default:
      return undefined;
  }
}

/** Pointer arbitration and frame/timer lifecycle. The caller owns geometry,
 * tooltip contents, selected point, D3 hover guides and rendering. */
export function useBalanceTrendInteraction({
  hidePoint,
  render,
}: {
  hidePoint: (options?: { preserveSelection?: boolean }) => void;
  render: () => void;
}) {
  let chartPointer: { id: number; x: number; y: number } | null = null;
  let ignoreChartClick = false;
  let chartTooltipTimer: ReturnType<typeof setTimeout> | undefined;
  let chartRenderFrame: number | undefined;
  let chartHoverFrame: number | undefined;
  let disposed = false;
  let miniKeyboardInspection = false;

  const stopTooltipTimer = () => {
    clearTimeout(chartTooltipTimer);
    chartTooltipTimer = undefined;
  };
  const cancelHover = () => {
    if (chartHoverFrame !== undefined) cancelAnimationFrame(chartHoverFrame);
    chartHoverFrame = undefined;
  };
  const finishTooltipPointer = (event: PointerEvent) => {
    if (!event.isPrimary || event.pointerType === 'mouse') return;
    stopTooltipTimer();
    chartTooltipTimer = setTimeout(() => hidePoint(), TOUCH_TOOLTIP_LINGER_MS);
  };
  const leaveChart = (event: PointerEvent) => {
    if (event.pointerType === 'mouse') {
      hidePoint({ preserveSelection: true });
    } else if (chartTooltipTimer === undefined) {
      finishTooltipPointer(event);
    }
  };
  const rememberChartPointer = (event: PointerEvent) => {
    if (!event.isPrimary || event.button !== 0) return;
    chartPointer = { id: event.pointerId, x: event.clientX, y: event.clientY };
    ignoreChartClick = false;
  };
  const finishChartPointer = (event: PointerEvent) => {
    if (chartPointer?.id !== event.pointerId) return;
    finishTooltipPointer(event);
    // A drag may start on an enlarged spike hit target. Only taps and clicks open it.
    ignoreChartClick =
      Math.hypot(event.clientX - chartPointer.x, event.clientY - chartPointer.y) >= SPIKE_TAP_MOVE_LIMIT;
    chartPointer = null;
  };
  const cancelChartPointer = () => {
    chartPointer = null;
    hidePoint();
  };
  const queuePointInspection = ({ event, inspect }: PointInspection) => {
    if (disposed || !event.isPrimary || (event.pointerType !== 'mouse' && !(event.buttons & 1))) return false;
    stopTooltipTimer();
    cancelHover();
    chartHoverFrame = requestAnimationFrame(() => {
      chartHoverFrame = undefined;
      if (!disposed) inspect();
    });
    return true;
  };
  const resetPointInspection = () => {
    stopTooltipTimer();
    cancelHover();
    miniKeyboardInspection = false;
  };

  // Mini input modality owns pointer linger and queued hover together.
  // Actual chart geometry and effectful tooltip rendering remain with the host.
  const miniInspection = {
    beginKeyboard() {
      resetPointInspection();
      miniKeyboardInspection = true;
    },
    queuePointer(intent: PointInspection) {
      if (queuePointInspection(intent)) miniKeyboardInspection = false;
    },
    finishPointer(event: PointerEvent) {
      if (!miniKeyboardInspection) finishTooltipPointer(event);
    },
    cancelPointer() {
      if (!miniKeyboardInspection) hidePoint();
    },
    leave(event: PointerEvent) {
      if (!miniKeyboardInspection) leaveChart(event);
    },
  };

  const protectChartPan = (event: MouseEvent) => {
    if (!ignoreChartClick) return;
    ignoreChartClick = false;
    event.stopPropagation();
  };
  const scheduleChartRender = () => {
    if (disposed || chartRenderFrame !== undefined) return;
    chartRenderFrame = requestAnimationFrame(() => {
      chartRenderFrame = undefined;
      if (!disposed) render();
    });
  };
  onScopeDispose(() => {
    disposed = true;
    stopTooltipTimer();
    cancelHover();
    if (chartRenderFrame !== undefined) cancelAnimationFrame(chartRenderFrame);
    chartRenderFrame = undefined;
  });

  return {
    resetPointInspection,
    miniInspection,
    cancelHover,
    leaveChart,
    rememberChartPointer,
    finishChartPointer,
    cancelChartPointer,
    queuePointInspection,
    protectChartPan,
    scheduleChartRender,
  };
}
