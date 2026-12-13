import { TRANSACTION_TYPES } from '@bt/shared/types';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { type BalanceTrendPlotPointer, renderBalanceTrendDetailPlot } from './balance-trend-detail-plot';
import { buildBalanceProjection } from './balance-trend-projection';
import type { ChartPoint } from './balance-trend-series';

const date = (day: number) => new Date(2026, 0, day).getTime();
const samplePoint = ({ day, value }: { day: number; value: number }): ChartPoint => ({
  date: date(day),
  value,
  accountsBalance: value,
  portfoliosBalance: 0,
  venturesBalance: 0,
  vehiclesBalance: 0,
  loansBalance: 0,
  totalBalance: value,
});

const first = samplePoint({ day: 1, value: 1000.25 });
const second = samplePoint({ day: 2, value: 1700.25 });
const spike = { date: second.date, value: second.value, deltaAbsolute: 700, deltaPercent: 70, isPositive: true };

function makeFrame() {
  const host = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  document.body.append(host);
  return {
    host,
    width: 640,
    height: 250,
    series: {
      points: [first, second],
      projection: buildBalanceProjection({
        lastRealPoint: { date: second.date, value: second.value },
        plans: [
          {
            time: new Date(date(3)).toISOString(),
            refAmount: 100.5,
            transactionType: TRANSACTION_TYPES.income,
            note: 'Synthetic',
          },
        ],
        periodEnd: date(4),
        now: date(2),
      }),
      spikes: [spike],
      fromDate: new Date(first.date),
      toDate: new Date(date(4)),
      usesLoanBalance: false,
    },
    labels: {
      locale: 'en-US',
      formatAxisValue: (value: number) => `IDR ${value}`,
      formatSpikeLabel: (point: typeof spike) => `Balance, Jan sample, IDR ${point.deltaAbsolute}`,
      formatBaseCurrency: (value: number) => `IDR ${value}`,
    },
    colors: { grid: 'gray', text: 'black' },
    gradientId: 'balance-trend-test',
    interaction: {
      restoreDate: null as number | null,
      selectedSpikeDate: spike.date as number | undefined,
      inspectPointer: vi.fn<(_: BalanceTrendPlotPointer) => void>(),
      openSpikePanel: vi.fn(),
      rebindSpikeAnchor: vi.fn(),
    },
  };
}

afterEach(() => {
  document.body.replaceChildren();
  vi.unstubAllGlobals();
});

describe('balance trend detail plot', () => {
  it('produces one expanded plot with real and projected signed values and accessible hit areas', () => {
    const frame = makeFrame();
    renderBalanceTrendDetailPlot(frame);
    const { host, interaction } = frame;
    const marker = host.querySelector<SVGCircleElement>('.spike-hit-area')!;

    expect(host.querySelectorAll('.grid .tick')).toHaveLength(5);
    expect(host.querySelectorAll('.y-axis .tick')).toHaveLength(5);
    expect(host.querySelector('.x-axis')?.textContent).toContain('Jan');
    expect(host.querySelector('path.area')?.getAttribute('fill')).toBe('url(#balance-trend-test)');
    expect(host.querySelector('path.line')?.getAttribute('d')).toMatch(/^M.+/);
    expect(host.querySelector('.projection path')?.getAttribute('stroke-dasharray')).toBe('5,4');
    expect(host.querySelector('.projection-dot title')?.textContent).toBe('+IDR 100.5 · Synthetic');
    expect(marker.getAttribute('aria-label')).toBe('Balance, Jan sample, IDR 700');
    expect(marker.getAttribute('aria-haspopup')).toBe('dialog');
    expect(marker.getAttribute('aria-expanded')).toBe('false');
    expect(marker.getAttribute('role')).toBe('button');
    expect(marker.getAttribute('tabindex')).toBe('0');
    expect(host.querySelector('.spike-dot')?.getAttribute('fill')).toBe('var(--color-app-income-color)');
    expect(interaction.rebindSpikeAnchor).toHaveBeenCalledExactlyOnceWith(marker);
    expect(host.querySelector('.overlay')?.nextElementSibling?.classList.contains('spike-markers')).toBe(true);

    const click = new MouseEvent('click', { bubbles: true, cancelable: true });
    const arrow = new KeyboardEvent('keydown', { key: 'ArrowDown', bubbles: true, cancelable: true });
    const enter = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true });
    const space = new KeyboardEvent('keydown', { key: ' ', bubbles: true, cancelable: true });
    const parentClick = vi.fn();
    host.addEventListener('click', parentClick);
    marker.dispatchEvent(arrow);
    expect(interaction.openSpikePanel).not.toHaveBeenCalled();
    marker.dispatchEvent(enter);
    marker.dispatchEvent(space);
    marker.dispatchEvent(click);
    expect(enter.defaultPrevented).toBe(true);
    expect(space.defaultPrevented).toBe(true);
    expect(parentClick).not.toHaveBeenCalled();
    expect(interaction.openSpikePanel).toHaveBeenCalledTimes(3);
    expect(interaction.openSpikePanel).toHaveBeenLastCalledWith({ marker, spike });
  });

  it('rebuilds one frame and updates the marker anchor on resize; hides projection and old markers for a panned range', () => {
    const frame = makeFrame();
    renderBalanceTrendDetailPlot(frame);
    const oldMarker = frame.host.querySelector('.spike-hit-area')!;

    frame.width = 425;
    frame.series.usesLoanBalance = true;
    frame.series.projection = null;
    renderBalanceTrendDetailPlot(frame);
    const newMarker = frame.host.querySelector('.spike-hit-area')!;

    expect(oldMarker.isConnected).toBe(false);
    expect(newMarker.isConnected).toBe(true);
    expect(frame.host.querySelectorAll('.x-axis')).toHaveLength(1);
    expect(frame.host.querySelectorAll('#balance-trend-test')).toHaveLength(1);
    expect(frame.host.querySelector('.projection')).toBeNull();
    expect(frame.host.querySelector('.spike-dot')?.getAttribute('fill')).toBe('var(--color-app-expense-color)');
    expect(frame.interaction.rebindSpikeAnchor).toHaveBeenLastCalledWith(newMarker);

    frame.series.toDate = new Date(first.date);
    frame.series.points = [first];
    renderBalanceTrendDetailPlot(frame);
    expect(frame.host.querySelector('.spike-hit-area')).toBeNull();
    expect(frame.host.querySelector('path.area')).toBeNull();
    expect(frame.host.querySelector('path.line')).not.toBeNull();
    expect(frame.interaction.rebindSpikeAnchor).toHaveBeenLastCalledWith(undefined);
  });

  it('leaves pointer scheduling to the widget and supplies the real point, guide anchor and outside signal', () => {
    const frame = makeFrame();
    const { clearHover, showHover } = renderBalanceTrendDetailPlot(frame);
    const overlay = frame.host.querySelector('.overlay')!;
    const plot = overlay.parentElement!;

    overlay.dispatchEvent(new MouseEvent('pointermove', { bubbles: true, clientX: 1, clientY: 10 }));
    const input = frame.interaction.inspectPointer.mock.lastCall?.[0];
    expect(input?.event.type).toBe('pointermove');
    expect(input?.resolvePoint()).toBe(first);

    overlay.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true, clientX: 900, clientY: 10 }));
    expect(frame.interaction.inspectPointer.mock.lastCall?.[0].resolvePoint()).toBeNull();

    const getScreenCTM = vi.fn(() => ({ e: 100, f: 50 }));
    Object.defineProperty(plot, 'getScreenCTM', { value: getScreenCTM });
    vi.stubGlobal(
      'DOMPoint',
      class {
        constructor(
          readonly x: number,
          readonly y: number,
        ) {}

        matrixTransform(matrix: { e: number; f: number }) {
          return { x: this.x + matrix.e, y: this.y + matrix.f };
        }
      },
    );
    const dot = frame.host.querySelector('.hover-dot')!;
    const guide = dot.parentElement!;
    const anchor = showHover(second);
    expect(getScreenCTM).toHaveBeenCalledOnce();
    expect(Number(dot.getAttribute('cx'))).toBeGreaterThan(0);
    expect(anchor).toEqual({ x: Number(dot.getAttribute('cx')) + 100, y: Number(dot.getAttribute('cy')) + 50 });
    expect(guide.getAttribute('visibility')).toBe('visible');
    clearHover();
    expect(guide.getAttribute('visibility')).toBe('hidden');
  });

  it('restores the inspected point only when retained by the drawn range', () => {
    const frame = makeFrame();
    frame.interaction.restoreDate = second.date;
    const original = Object.getOwnPropertyDescriptor(SVGElement.prototype, 'getScreenCTM');
    Object.defineProperty(SVGElement.prototype, 'getScreenCTM', { configurable: true, value: () => null });

    try {
      renderBalanceTrendDetailPlot(frame);
      expect(frame.host.querySelector('.hover-dot')?.parentElement?.getAttribute('visibility')).toBe('visible');
      frame.series.points = [first];
      frame.series.toDate = new Date(first.date);
      renderBalanceTrendDetailPlot(frame);
      expect(frame.host.querySelector('.hover-dot')?.parentElement?.getAttribute('visibility')).toBe('hidden');
    } finally {
      if (original) Object.defineProperty(SVGElement.prototype, 'getScreenCTM', original);
      else Reflect.deleteProperty(SVGElement.prototype, 'getScreenCTM');
    }
  });
});
