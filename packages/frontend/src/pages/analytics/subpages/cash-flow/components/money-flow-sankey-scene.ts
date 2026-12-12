import type { getChartColors } from '@/composable/charts/chart-colors';
import * as d3 from 'd3';

import { formatShare, type MoneyFlowNode } from '../utils/build-money-flow';
import { spreadTops } from '../utils/spread-tops';
import type { MoneyFlowBox } from './money-flow-sankey-layout';

const LABEL_ROW_HEIGHT = 20;
const DETAIL_ROW_HEIGHT = 36;
const DETAIL_MIN_NODE_HEIGHT = 36;
const DETAIL_LINE_OFFSET = 16;
const PILL_PADDING = 6;
const PILL_OPACITY = 0.85;
const PILL_RADIUS = 5;
const PILL_EXTRA_HEIGHT = 2;
// Name baselines: below the top of a label row, and around the vertical center of a column node.
const NAME_BASELINE_OFFSET = 14;
export const getMoneyFlowNameBaseline = ({ top }: { top: number }) => top + NAME_BASELINE_OFFSET;
const CENTERED_BASELINE_OFFSET = 5;
const CENTERED_STACKED_BASELINE_OFFSET = -3;
const LINK_HIGHLIGHT_OPACITY = 0.45;
const LINK_DIM_OPACITY = 0.06;
const LABEL_FONT_SIZE = 14;
const DETAIL_FONT_SIZE = 13;
export const getMoneyFlowFonts = ({ fontFamily }: { fontFamily: string }) => ({
  nameFont: `600 ${LABEL_FONT_SIZE}px ${fontFamily}`,
  detailFont: `${DETAIL_FONT_SIZE}px ${fontFamily}`,
});

export const getMoneyFlowLabelHeight = ({ detailed }: { detailed: boolean }) =>
  detailed ? DETAIL_ROW_HEIGHT : LABEL_ROW_HEIGHT;

export interface MoneyFlowTooltipRow {
  label: string;
  value: string;
  color?: string;
}

export interface MoneyFlowTooltipContent {
  title: string;
  rows: MoneyFlowTooltipRow[];
  description?: string;
}

export interface MoneyFlowLabelRow {
  node: MoneyFlowNode;
  box: MoneyFlowBox;
  content: MoneyFlowTooltipContent;
  /** Highlight key of the node this row labels. */
  key: string;
  name: string;
  amount: string;
  share: string;
  detailed: boolean;
}
export const fitsTwoLines = ({ box }: { box: MoneyFlowBox }) => box.y1 - box.y0 >= DETAIL_MIN_NODE_HEIGHT;

export function createMoneyFlowLabelMetrics() {
  const measureCtx = document.createElement('canvas').getContext('2d');
  const textWidth = ({ text, font }: { text: string; font: string }) => {
    if (!measureCtx) return text.length * 8;
    measureCtx.font = font;
    return measureCtx.measureText(text).width;
  };

  const fitText = ({ text, font, max }: { text: string; font: string; max: number }) => {
    if (textWidth({ text, font }) <= max) return text;
    let end = text.length;
    while (end > 1 && textWidth({ text: `${text.slice(0, end).trimEnd()}…`, font }) > max) end--;
    return `${text.slice(0, end).trimEnd()}…`;
  };

  return { textWidth, fitText };
}

/**
 * Owns a Sankey SVG scene: drawing order, labels and tooltip/highlight listeners.
 * The chart supplies already laid-out ranges and retains graph and finance policy.
 */
export function createMoneyFlowSankeyScene({
  host,
  width,
  height,
  colors,
  fonts: { nameFont, detailFont },
  textWidth,
  compactAmount,
  amountRow,
  tooltip: { showTooltip, moveTooltip, hideTooltip },
}: {
  host: SVGSVGElement;
  width: number;
  height: number;
  colors: ReturnType<typeof getChartColors>;
  fonts: ReturnType<typeof getMoneyFlowFonts>;
  textWidth: ReturnType<typeof createMoneyFlowLabelMetrics>['textWidth'];
  compactAmount: (value: number) => string;
  amountRow: (amount: { value: number; color: string }) => MoneyFlowTooltipRow;
  tooltip: {
    showTooltip: (target: { event: MouseEvent; content: MoneyFlowTooltipContent }) => void;
    moveTooltip: (event: MouseEvent) => void;
    hideTooltip: () => void;
  };
}) {
  const bindTooltip = <T extends d3.BaseType>({
    selection,
    content,
  }: {
    selection: d3.Selection<T, unknown, null, undefined>;
    content: MoneyFlowTooltipContent;
  }) =>
    selection
      .on('mouseenter', (event: MouseEvent) => {
        showTooltip({ event, content });
      })
      .on('mousemove', (event: MouseEvent) => moveTooltip(event))
      .on('mouseleave', () => hideTooltip());

  const svg = d3.select(host);
  svg.selectAll('*').remove();
  svg.attr('viewBox', `0 0 ${width} ${height}`).attr('height', height);

  const links = svg.append('g');
  const nodes = svg.append('g');
  const labels = svg.append('g').attr('font-size', LABEL_FONT_SIZE);

  const emphasize = ({ isActive }: { isActive?: (path: SVGPathElement) => boolean } = {}) =>
    links.selectAll<SVGPathElement, unknown>('path').attr('fill-opacity', function () {
      if (!isActive) return this.dataset.opacity!;
      return isActive(this) ? LINK_HIGHLIGHT_OPACITY : LINK_DIM_OPACITY;
    });
  const highlight = ({ key }: { key: string }) =>
    emphasize({ isActive: (path) => path.dataset.ends!.split(' ').includes(key) });
  // Every ribbon records the keys of the two nodes it joins, so hovering a node can pick its ribbons.
  // Hovering the ribbon itself singles it out.
  const drawLink = ({
    d,
    color,
    opacity,
    ends,
    names,
    value,
  }: {
    d: string;
    color: string;
    opacity: number;
    ends: [string, string];
    names: [string, string];
    value: number;
  }) =>
    bindTooltip({
      selection: links
        .append('path')
        .attr('d', d)
        .attr('fill', color)
        .attr('fill-opacity', opacity)
        .attr('data-opacity', opacity)
        .attr('data-ends', ends.join(' ')),
      content: { title: names.join(' → '), rows: [amountRow({ value, color })] },
    })
      .on('mouseenter.highlight', (event: MouseEvent) =>
        emphasize({ isActive: (path) => path === event.currentTarget }),
      )
      .on('mouseleave.highlight', () => emphasize());
  // Namespaced so it stacks with the tooltip handlers on the same element.
  const bindHighlight = <T extends d3.BaseType>({
    selection,
    key,
  }: {
    selection: d3.Selection<T, unknown, null, undefined>;
    key: string;
  }) => selection.on('mouseenter.highlight', () => highlight({ key })).on('mouseleave.highlight', () => emphasize());

  const drawNode = ({
    x,
    box,
    w,
    color,
    content,
    key,
  }: {
    x: number;
    box: MoneyFlowBox;
    w: number;
    color: string;
    content?: MoneyFlowTooltipContent;
    key?: string;
  }) => {
    const rect = nodes
      .append('rect')
      .attr('x', x)
      .attr('y', box.y0)
      .attr('width', w)
      .attr('height', Math.max(box.y1 - box.y0, 1))
      .attr('rx', 2)
      .attr('fill', color);
    if (content) bindTooltip({ selection: rect, content });
    if (key) bindHighlight({ selection: rect, key });
    return rect;
  };

  // Labels drawn over ribbons carry a card-colored outline to stay readable.
  // `y` is the name's baseline; a stacked amount takes the line below it, an inline one follows the name.
  const haloLabel = ({
    x,
    y,
    anchor,
    text,
    amount = '',
    stacked = false,
  }: {
    x: number;
    y: number;
    anchor: 'middle' | 'end';
    text: string;
    amount?: string;
    stacked?: boolean;
  }) => {
    const group = labels
      .append('g')
      .attr('text-anchor', anchor)
      .attr('fill', colors.foreground)
      .attr('paint-order', 'stroke')
      .attr('stroke', colors.card)
      .attr('stroke-width', 3)
      .attr('pointer-events', 'none');
    const name = group.append('text').attr('x', x).attr('y', y).attr('font-weight', 600).text(text);
    if (!amount) return;
    const detail = stacked
      ? group
          .append('text')
          .attr('x', x)
          .attr('y', y + DETAIL_LINE_OFFSET)
      : name.append('tspan');
    detail
      .attr('font-size', DETAIL_FONT_SIZE)
      .attr('font-weight', 400)
      .text(stacked ? amount : ` ${amount}`);
  };
  // A node too short for two lines keeps its name only.
  const columnLabel = ({
    x,
    width: nodeWidth,
    box,
    text,
    value,
  }: {
    x: number;
    width: number;
    box: MoneyFlowBox;
    text: string;
    value: number;
  }) => {
    const stacked = fitsTwoLines({ box });
    const amount = stacked ? compactAmount(value) : '';
    const center = { x: x + nodeWidth / 2, y: (box.y0 + box.y1) / 2 };
    const pillWidth =
      Math.max(textWidth({ text, font: nameFont }), textWidth({ text: amount, font: detailFont })) + PILL_PADDING * 2;
    const pillHeight = (stacked ? DETAIL_ROW_HEIGHT : LABEL_ROW_HEIGHT) + PILL_EXTRA_HEIGHT;
    // These labels straddle a saturated bar, where an outline alone leaves the text unreadable.
    labels
      .append('rect')
      .attr('x', center.x - pillWidth / 2)
      .attr('y', center.y - pillHeight / 2)
      .attr('width', pillWidth)
      .attr('height', pillHeight)
      .attr('rx', PILL_RADIUS)
      .attr('fill', colors.card)
      .attr('fill-opacity', PILL_OPACITY)
      .attr('pointer-events', 'none');
    haloLabel({
      x: center.x,
      y: center.y + (stacked ? CENTERED_STACKED_BASELINE_OFFSET : CENTERED_BASELINE_OFFSET),
      anchor: 'middle',
      text,
      amount,
      stacked,
    });
  };

  const drawSideLabels = ({ items, x, halo = false }: { items: MoneyFlowLabelRow[]; x: number; halo?: boolean }) => {
    const tops = spreadTops({
      boxes: items.map((row) => row.box),
      heights: items.map(({ detailed }) => getMoneyFlowLabelHeight({ detailed })),
      limit: height,
    });
    items.forEach((row, i) => {
      const top = tops[i]!;
      const group = bindHighlight({
        selection: bindTooltip({ selection: labels.append('g'), content: row.content }),
        key: row.key,
      });
      if (halo) group.attr('paint-order', 'stroke').attr('stroke', colors.card).attr('stroke-width', 3);
      const name = group
        .append('text')
        .attr('x', x)
        .attr('y', top + NAME_BASELINE_OFFSET)
        .attr('fill', colors.foreground)
        .attr('font-weight', 600)
        .text(row.name);
      const detail = row.detailed
        ? group
            .append('text')
            .attr('x', x)
            .attr('y', top + NAME_BASELINE_OFFSET + DETAIL_LINE_OFFSET)
        : name.append('tspan');
      detail.attr('font-size', DETAIL_FONT_SIZE).attr('font-weight', 400);
      detail
        .append('tspan')
        .attr('fill', colors.foreground)
        .text(`${row.detailed ? '' : ' '}${row.amount}`);
      detail.append('tspan').attr('fill', colors.text).text(` ${row.share}`);
    });
  };

  const drawTerminalLabel = ({
    x,
    box,
    name,
    value,
    income,
  }: {
    x: number;
    box: MoneyFlowBox;
    name: string;
    value: number;
    income: number;
  }) => {
    const label = labels
      .append('text')
      .attr('x', x)
      .attr('y', Math.max(LABEL_FONT_SIZE, (box.y0 + box.y1) / 2 + CENTERED_BASELINE_OFFSET))
      .attr('fill', colors.foreground)
      .attr('font-weight', 600)
      .attr('pointer-events', 'none')
      .text(name);
    const detail = label.append('tspan').attr('font-size', DETAIL_FONT_SIZE).attr('font-weight', 400);
    detail.append('tspan').text(` ${compactAmount(value)}`);
    if (income > 0) {
      detail
        .append('tspan')
        .attr('fill', colors.text)
        .text(` (${formatShare(value / income)})`);
    }
  };
  return { drawLink, drawNode, drawSideLabels, haloLabel, columnLabel, drawTerminalLabel };
}
