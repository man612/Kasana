import { Money } from '@common/types/money';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { isBaseCurrencyChangeLocked } from '@services/currencies/base-currency-lock';
import { createTrackerLine } from '@services/trackers/lines/create-line';
import { updateTrackerLine } from '@services/trackers/lines/update-line';
import { captureTools, makeExtra, parseToolResult } from '@tests/helpers/mcp-tools';

import { createTrackerLineTool } from './create-tracker-line';
import { updateTrackerLineTool } from './update-tracker-line';

jest.mock('@services/trackers/lines/create-line', () => ({ createTrackerLine: jest.fn() }));
jest.mock('@services/trackers/lines/update-line', () => ({ updateTrackerLine: jest.fn() }));
jest.mock('@services/currencies/base-currency-lock', () => ({ isBaseCurrencyChangeLocked: jest.fn() }));

const trackerId = '00000000-0000-4000-8000-000000000001';
const lineId = '00000000-0000-4000-8000-000000000002';
const categoryId = '00000000-0000-4000-8000-000000000003';
const create = jest.mocked(createTrackerLine);
const update = jest.mocked(updateTrackerLine);
const lockCheck = jest.mocked(isBaseCurrencyChangeLocked);
const createTool = captureTools({ register: createTrackerLineTool })[0]!;
const updateTool = captureTools({ register: updateTrackerLineTool })[0]!;
const createInput = createTool.config.inputSchema!;
const updateInput = updateTool.config.inputSchema!;
const extra = makeExtra({ userId: 42, scopes: ['finance:write'] });
const createArgs = { trackerId, name: ' Food ', categoryIds: [categoryId], limitAmount: 12.34, position: 0 };
const line = {
  id: lineId,
  trackerId,
  name: 'Food',
  limitAmount: Money.fromDecimal(12.34),
  position: 0,
  categories: [],
};

beforeEach(() => {
  jest.resetAllMocks();
  lockCheck.mockResolvedValue(false);
  create.mockResolvedValue(line as never);
  update.mockResolvedValue(line as never);
});

describe('tracker line MCP boundary remains raw', () => {
  it('registers distinct strict shapes and keeps raw decimal numbers and descriptions', () => {
    expect(createTool.name).toBe('create_tracker_line');
    expect(updateTool.name).toBe('update_tracker_line');
    expect(createTool.config.description).toContain('Requires finance:write scope.');
    expect(updateTool.config.description).toContain('Requires finance:write scope.');
    expect(Object.keys(createInput.shape)).toEqual(['trackerId', 'name', 'categoryIds', 'limitAmount', 'position']);
    expect(Object.keys(updateInput.shape)).toEqual([
      'trackerId',
      'lineId',
      'name',
      'categoryIds',
      'limitAmount',
      'position',
    ]);
    expect(createTrackerLineTool.input!.limitAmount.description).toContain('Omit or null for no limit');
    expect(updateTrackerLineTool.input!.limitAmount.description).toContain('Pass null to remove the limit');
    expect(createInput.parse(createArgs)).toEqual({ ...createArgs, name: 'Food' });
    expect(updateInput.parse({ trackerId, lineId })).toStrictEqual({ trackerId, lineId });
    expect(updateInput.parse({ trackerId, lineId, limitAmount: null })).toStrictEqual({
      trackerId,
      lineId,
      limitAmount: null,
    });
    expect(createInput.safeParse({ trackerId }).success).toBe(false);
    expect(updateInput.safeParse({ trackerId }).success).toBe(false);
    expect(createInput.safeParse({ ...createArgs, lineId }).success).toBe(false);
    for (const [schema, args] of [
      [createInput, createArgs],
      [updateInput, { ...createArgs, lineId }],
    ] as const) {
      for (const patch of [
        { userId: 99 },
        { name: ' ' },
        { categoryIds: [] },
        { limitAmount: 0 },
        { limitAmount: '1' },
        { position: -1 },
      ]) {
        expect(schema.safeParse({ ...args, ...patch }).success).toBe(false);
      }
    }
  });

  it('converts only at the service boundary, retaining distinct create/update arguments', async () => {
    const created = parseToolResult({ result: await createTool.handler(createArgs, extra) });
    expect(created).toEqual({ ...line, limitAmount: 12.34 });
    expect(create).toHaveBeenCalledWith({
      userId: 42,
      trackerId,
      name: 'Food',
      categoryIds: [categoryId],
      limitAmount: Money.fromDecimal(12.34),
      position: 0,
    });
    expect(create.mock.calls[0]![0].limitAmount?.toCents()).toBe(1234);
    expect(update).not.toHaveBeenCalled();
    await updateTool.handler({ trackerId, lineId, limitAmount: null }, extra);
    expect(update).toHaveBeenCalledWith({
      userId: 42,
      trackerId,
      lineId,
      name: undefined,
      categoryIds: undefined,
      limitAmount: null,
      position: undefined,
    });
    await updateTool.handler({ trackerId, lineId }, extra);
    expect(update.mock.calls[1]![0].limitAmount).toBeUndefined();
  });

  it('does not call either service when write scope, currency lock, or validation blocks the request', async () => {
    for (const [tool, args] of [
      [createTool, createArgs],
      [updateTool, { trackerId, lineId }],
    ] as const) {
      await expect(tool.handler(args, makeExtra({ scopes: ['finance:read'] }))).rejects.toThrow(
        /Missing required scope/,
      );
      lockCheck.mockResolvedValue(true);
      await expect(tool.handler(args, extra)).rejects.toThrow(/currencies.baseCurrencyChangeInProgress/);
      lockCheck.mockResolvedValue(false);
      await expect(tool.handler({ ...args, userId: 99 }, extra)).rejects.toThrow();
    }
    expect(create).not.toHaveBeenCalled();
    expect(update).not.toHaveBeenCalled();
  });
});
