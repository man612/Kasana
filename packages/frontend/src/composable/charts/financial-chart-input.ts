interface ReadoutRenderer {
  count: number;
  focused: boolean;
  show: (index: number) => void;
  hide: () => void;
}

type InputMode = 'keyboard' | 'pointer' | null;

type ChartFocusEvent = Pick<FocusEvent, 'target' | 'currentTarget'>;
type ChartKeyEvent = Pick<
  KeyboardEvent,
  | 'target'
  | 'currentTarget'
  | 'key'
  | 'defaultPrevented'
  | 'isComposing'
  | 'altKey'
  | 'ctrlKey'
  | 'metaKey'
  | 'shiftKey'
  | 'preventDefault'
  | 'stopPropagation'
>;

/** Owns the single inspection cursor, never the chart's data or its DOM focus.
 * A stable chart element receives keys; D3 replaces only the plot inside it.
 * Renderers keep their own point selection, drawing and tooltip positioning.
 * Single-point readouts opt in; existing multi-point consumers keep their default.
 */
export function createFinancialChartInput(
  onKeyboardActive: (active: boolean) => void,
  { allowSinglePoint = false }: { allowSinglePoint?: boolean } = {},
) {
  let renderer: ReadoutRenderer | undefined;
  let mode: InputMode = null;
  let index = 0;
  let pendingFocus = false;

  const setMode = (next: InputMode) => {
    const wasKeyboard = mode === 'keyboard';
    mode = next;
    if (wasKeyboard !== (mode === 'keyboard')) onKeyboardActive(mode === 'keyboard');
  };
  const hide = () => {
    setMode(null);
    renderer?.hide();
  };
  const clear = () => {
    hide();
    renderer = undefined;
    index = 0;
    pendingFocus = false;
  };
  const select = (next: number, force = false) => {
    if (!renderer) return;
    const clamped = Math.max(0, Math.min(next, renderer.count - 1));
    if (!force && mode === 'keyboard' && index === clamped) return;
    index = clamped;
    setMode('keyboard');
    renderer.show(index);
  };
  const bind = (next: ReadoutRenderer) => {
    if (next.count < (allowSinglePoint ? 1 : 2)) {
      clear();
      next.hide();
      return;
    }
    renderer = next;
    index = Math.min(index, next.count - 1);
    const restore = next.focused && (mode === 'keyboard' || pendingFocus);
    pendingFocus = false;
    if (restore) {
      select(index, true);
    } else {
      if (!next.focused) index = 0;
      // A pointer's old screen coordinates are invalid after a redraw.
      hide();
    }
  };
  const onFocus = (event: ChartFocusEvent) => {
    if (!event.currentTarget || event.target !== event.currentTarget) return;
    if (!(event.currentTarget as HTMLElement).matches(':focus-visible')) return;
    index = 0;
    if (renderer) select(index, true);
    else pendingFocus = true;
  };
  const onBlur = () => {
    pendingFocus = false;
    if (mode === 'keyboard') hide();
    index = 0;
  };
  const onKeydown = (event: ChartKeyEvent) => {
    if (
      !renderer ||
      !event.currentTarget ||
      event.target !== event.currentTarget ||
      event.defaultPrevented ||
      event.isComposing ||
      event.altKey ||
      event.ctrlKey ||
      event.metaKey ||
      event.shiftKey
    ) {
      return;
    }

    let next: number;
    switch (event.key) {
      case 'ArrowLeft':
        next = index - 1;
        break;
      case 'ArrowRight':
        next = index + 1;
        break;
      case 'Home':
        next = 0;
        break;
      case 'End':
        next = renderer.count - 1;
        break;
      case 'Escape':
        if (mode === null) return;
        event.preventDefault();
        event.stopPropagation();
        hide();
        return;
      default:
        // Tab, Enter, Space and all unrelated keys retain their native behavior.
        return;
    }
    event.preventDefault();
    event.stopPropagation();
    select(next);
  };
  const pointer = (next: number) => {
    if (!renderer) return;
    index = Math.max(0, Math.min(next, renderer.count - 1));
    setMode('pointer');
  };
  const pointerLeave = () => {
    if (mode === 'pointer') hide();
  };

  return { bind, clear, onFocus, onBlur, onKeydown, pointer, pointerLeave };
}
