export const NODE_WIDTH = 12;
export const HUB_WIDTH = 24;
const NODE_GAP = 12;
// Column positions as a share of the ribbon span. Hub→mid carries two fat ribbons and
// needs little room; the fan-out to categories on the right is where curves get crowded.
const COLUMNS = { hub: 0.34, mid: 0.56, group: 0 };
// The root-category column needs ribbon room on both sides, and its labels sit in the gap before it.
const GROUPED_COLUMNS = { hub: 0.3, mid: 0.48, group: 0.76 };
const ROW_HEIGHT = 48;
// Two expense levels multiply the terminal rows, so each one gets less height.
const GROUPED_ROW_HEIGHT = 30;
const MIN_HEIGHT = 400;
export const LABEL_OFFSET = 12;
// The right label column is reserved up front so the bars stay put when the period changes.
// Source labels need no column: they sit over their own ribbons.
const INSIDE_LABEL_MIN_WIDTH = 60;
const LABEL_COLUMN_MAX = 180;
const LABEL_COLUMN_MIN = 120;
const LABEL_COLUMN_SHARE = 0.2;
// Subcategory names run longer than root ones, so their column is wider.
const GROUPED_LABEL_COLUMN_MAX = 250;
const GROUPED_LABEL_COLUMN_SHARE = 0.26;

const stack = ({ values, scale, start = 0 }: { values: number[]; scale: number; start?: number }): MoneyFlowBox[] => {
  let cursor = start;
  return values.map((value) => {
    const box = { y0: cursor, y1: cursor + value * scale };
    cursor = box.y1 + NODE_GAP;
    return box;
  });
};

export const buildMoneyFlowRibbonPath = ({
  x0,
  x1,
  a,
  b,
}: {
  x0: number;
  x1: number;
  a: MoneyFlowBox;
  b: MoneyFlowBox;
}) => {
  const xm = (x0 + x1) / 2;
  return `M${x0} ${a.y0} C ${xm} ${a.y0}, ${xm} ${b.y0}, ${x1} ${b.y0} L ${x1} ${b.y1} C ${xm} ${b.y1}, ${xm} ${a.y1}, ${x0} ${a.y1} Z`;
};

export interface MoneyFlowBox {
  y0: number;
  y1: number;
}

interface MeasuredNode {
  readonly value: number;
}

interface MeasuredOutflow extends MeasuredNode {
  readonly items: readonly MeasuredNode[];
}

/** A chart-local layout of already ordered and already valued Sankey columns. */
export function layoutMoneyFlowSankey({
  width,
  grouped,
  hub,
  sources,
  outflows,
}: {
  width: number;
  grouped: boolean;
  hub: number;
  sources: readonly MeasuredNode[];
  outflows: readonly MeasuredOutflow[];
}) {
  const columns = grouped ? GROUPED_COLUMNS : COLUMNS;
  const rightNodes = outflows.flatMap((outflow) => outflow.items);
  const labelColumn = Math.round(Math.min(LABEL_COLUMN_MAX, Math.max(LABEL_COLUMN_MIN, width * LABEL_COLUMN_SHARE)));
  const rightLabelColumn = grouped
    ? Math.round(Math.min(GROUPED_LABEL_COLUMN_MAX, Math.max(LABEL_COLUMN_MIN, width * GROUPED_LABEL_COLUMN_SHARE)))
    : labelColumn;
  // The right column starts level with the first mid node that feeds it, below any terminal ones.
  const terminalMidNodes = Math.max(
    0,
    outflows.findIndex((outflow) => outflow.items.length > 0),
  );
  const rows = Math.max(sources.length, outflows.length, rightNodes.length + terminalMidNodes);
  const height = Math.max(MIN_HEIGHT, rows * (grouped ? GROUPED_ROW_HEIGHT : ROW_HEIGHT));
  const scale = (height - (rows - 1) * NODE_GAP) / hub;

  const leftBoxes = stack({ values: sources.map((n) => n.value), scale });
  const hubBox: MoneyFlowBox = { y0: 0, y1: hub * scale };
  const midBoxes = stack({ values: outflows.map((n) => n.value), scale });
  const rightBoxes = stack({
    values: rightNodes.map((n) => n.value),
    scale,
    start: midBoxes[terminalMidNodes]?.y0,
  });

  const xRight = width - rightLabelColumn - NODE_WIDTH;
  const span = xRight - NODE_WIDTH;
  const xHub = NODE_WIDTH + span * columns.hub - HUB_WIDTH / 2;
  const xMid = NODE_WIDTH + span * columns.mid - HUB_WIDTH / 2;
  const xGroup = NODE_WIDTH + span * columns.group - NODE_WIDTH / 2;

  const xInside = NODE_WIDTH + LABEL_OFFSET;
  const getInsideLabelMax = (hubLabelWidth: number) =>
    Math.max(INSIDE_LABEL_MIN_WIDTH, xHub + HUB_WIDTH / 2 - hubLabelWidth / 2 - LABEL_OFFSET - xInside);

  return {
    height,
    scale,
    leftBoxes,
    hubBox,
    midBoxes,
    rightBoxes,
    xHub,
    xMid,
    xGroup,
    xRight,
    xInside,
    rightLabelColumn,
    getInsideLabelMax,
  };
}

export function centerMoneyFlowGroupBox({
  first,
  last,
  groupHeight,
}: {
  first: MoneyFlowBox;
  last: MoneyFlowBox;
  groupHeight: number;
}): MoneyFlowBox {
  const y0 = (first.y0 + last.y1 - groupHeight) / 2;
  return { y0, y1: y0 + groupHeight };
}
