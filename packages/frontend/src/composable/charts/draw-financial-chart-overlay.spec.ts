// @vitest-environment jsdom
import * as d3 from 'd3';
import { describe, expect, it, vi } from 'vitest';

import { drawFinancialChartOverlay } from './draw-financial-chart-overlay';
import { createFinancialChartInput } from './financial-chart-input';

const touchEvent = (type: string, touches: { clientX: number; clientY: number }[] = []) => {
  const event = new Event(type, { cancelable: true });
  Object.defineProperty(event, 'touches', { value: touches });
  return event;
};

const setBounds = (node: SVGElement, left: number, top: number) => {
  Object.defineProperty(node, 'getBoundingClientRect', { value: () => new DOMRect(left, top, 300, 180) });
  // Use the DOM fallback of d3.pointer, not the browser-only SVG matrix API.
  Object.defineProperty(node, 'clientLeft', { value: 0 });
  Object.defineProperty(node, 'clientTop', { value: 0 });
};

const fixture = ({
  showAt = vi.fn(),
  pointerLeave = vi.fn(),
}: {
  showAt?: (position: { clientX: number; clientY: number; mouseX: number }) => void;
  pointerLeave?: () => void;
} = {}) => {
  const svg = d3.create('svg');
  const root = svg.node()!;
  Object.defineProperty(root, 'createSVGPoint', { value: undefined });
  setBounds(root, 100, 200);
  const svgRef = { value: root };
  const g = svg.append('g').attr('transform', 'translate(52,16)');
  const overlay = drawFinancialChartOverlay({
    g,
    innerWidth: 300,
    innerHeight: 180,
    marginLeft: 52,
    svgRef,
    showAt,
    pointerLeave,
  });
  const node = overlay.node()!;
  setBounds(node, 152, 216);
  return { g, overlay, node, svgRef, showAt, pointerLeave };
};

describe('drawFinancialChartOverlay', () => {
  it('returns the transparent plot rectangle with the existing cursor and mouse coordinates', () => {
    const { g, overlay, node, showAt } = fixture();
    expect(g.node()!.lastElementChild).toBe(node);
    expect(node.localName).toBe('rect');
    expect(overlay.attr('width')).toBe('300');
    expect(overlay.attr('height')).toBe('180');
    expect(overlay.attr('fill')).toBe('transparent');
    expect(overlay.style('cursor')).toBe('crosshair');
    const event = new MouseEvent('mousemove', { clientX: 190, clientY: 250, cancelable: true });
    node.dispatchEvent(event);
    expect(showAt).toHaveBeenCalledExactlyOnceWith({ clientX: 190, clientY: 250, mouseX: 38 });
    expect(event.defaultPrevented).toBe(false);
  });

  it.each(['touchstart', 'touchmove'])('uses SVG-relative coordinates and cancels single-contact %s', (type) => {
    const { node, showAt, pointerLeave } = fixture();
    const event = touchEvent(type, [{ clientX: 190, clientY: 250 }]);
    node.dispatchEvent(event);
    expect(event.defaultPrevented).toBe(true);
    expect(showAt).toHaveBeenCalledExactlyOnceWith({ clientX: 190, clientY: 250, mouseX: 38 });
    expect(pointerLeave).not.toHaveBeenCalled();
  });

  it.each(['touchstart', 'touchmove'])('does not intercept zero or multiple contacts on %s', (type) => {
    const { node, showAt, pointerLeave } = fixture();
    const empty = touchEvent(type);
    const multi = touchEvent(type, [
      { clientX: 190, clientY: 250 },
      { clientX: 210, clientY: 260 },
    ]);
    node.dispatchEvent(empty);
    node.dispatchEvent(multi);
    expect(empty.defaultPrevented).toBe(false);
    expect(multi.defaultPrevented).toBe(false);
    expect(showAt).not.toHaveBeenCalled();
    expect(pointerLeave).toHaveBeenCalledTimes(2);
  });

  it('delegates all three exit events and does not emit a new position', () => {
    const { node, showAt, pointerLeave } = fixture();
    for (const type of ['mouseleave', 'touchend', 'touchcancel']) node.dispatchEvent(new Event(type));
    expect(pointerLeave).toHaveBeenCalledTimes(3);
    expect(showAt).not.toHaveBeenCalled();
  });

  it('reads the current SVG reference at event time', () => {
    const { node, svgRef, showAt } = fixture();
    const replacement = d3.create('svg').node()!;
    Object.defineProperty(replacement, 'createSVGPoint', { value: undefined });
    setBounds(replacement, 110, 200);
    svgRef.value = replacement;
    node.dispatchEvent(touchEvent('touchmove', [{ clientX: 190, clientY: 250 }]));
    expect(showAt).toHaveBeenCalledExactlyOnceWith({ clientX: 190, clientY: 250, mouseX: 28 });
  });

  it('keeps the keyboard cursor visible until pointer ownership actually changes', () => {
    const active = vi.fn();
    const hide = vi.fn();
    const input = createFinancialChartInput(active);
    const target = Object.assign(new EventTarget(), { matches: () => true });
    const show = vi.fn();
    input.bind({ count: 3, focused: true, show, hide });
    input.onFocus({ target, currentTarget: target });
    const { node } = fixture({ showAt: vi.fn(() => input.pointer(1)), pointerLeave: vi.fn(input.pointerLeave) });
    hide.mockClear();
    node.dispatchEvent(new Event('mouseleave'));
    expect(hide).not.toHaveBeenCalled();
    expect(active).toHaveBeenLastCalledWith(true);
    node.dispatchEvent(new MouseEvent('mousemove', { clientX: 190, clientY: 250 }));
    expect(active).toHaveBeenLastCalledWith(false);
    node.dispatchEvent(new Event('touchcancel'));
    expect(hide).toHaveBeenCalledTimes(1);
    expect(show).toHaveBeenCalledExactlyOnceWith(0);
  });
});
