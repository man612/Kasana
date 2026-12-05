import { describe, expect, it } from 'vitest';

import { buildLayoutPayload, groupLines, layoutStateFrom, sumLineTotals } from '../helpers';

describe('groupLines', () => {
  const groups = [
    { id: 'bills', name: 'Bills' },
    { id: 'fun', name: 'Fun' },
  ];

  it('splits lines into ungrouped and per-group sections in group order, keeping line order', () => {
    const lines = [
      { id: 'a', groupId: 'fun' },
      { id: 'b', groupId: null },
      { id: 'c', groupId: 'bills' },
      { id: 'd', groupId: 'fun' },
    ];
    const result = groupLines({ lines, groups });
    expect(result.ungrouped.map((line) => line.id)).toEqual(['b']);
    expect(
      result.groups.map(({ group, lines: sectionLines }) => [group.id, sectionLines.map((line) => line.id)]),
    ).toEqual([
      ['bills', ['c']],
      ['fun', ['a', 'd']],
    ]);
  });

  it('keeps empty groups and treats a line with an unknown group as ungrouped', () => {
    const result = groupLines({ lines: [{ id: 'a', groupId: 'gone' }], groups });
    expect(result.ungrouped.map((line) => line.id)).toEqual(['a']);
    expect(result.groups.map(({ lines: sectionLines }) => sectionLines.length)).toEqual([0, 0]);
  });
});

describe('sumLineTotals', () => {
  it('sums assigned, activity and available', () => {
    expect(
      sumLineTotals({
        lines: [
          { carriedIn: 10, assigned: 100, activity: -40, available: 60 },
          { carriedIn: 0, assigned: 50, activity: -80, available: -30 },
        ],
      }),
    ).toEqual({ carriedIn: 10, assigned: 150, activity: -120, available: 30 });
  });

  it('returns zeros for no lines', () => {
    expect(sumLineTotals({ lines: [] })).toEqual({ carriedIn: 0, assigned: 0, activity: 0, available: 0 });
  });

  it('rounds float residue to a positive zero', () => {
    const line = { carriedIn: 0, assigned: 0, activity: 0 };
    const { available } = sumLineTotals({
      lines: [
        { ...line, available: 10.1 },
        { ...line, available: 20.2 },
        { ...line, available: -30.3 },
      ],
    });
    expect(Object.is(available, 0)).toBe(true);
  });
});

describe('layoutStateFrom / buildLayoutPayload', () => {
  const line = ({
    id,
    sortOrder,
    groupId = null,
    activeUntil = null,
  }: {
    id: string;
    sortOrder: number;
    groupId?: string | null;
    activeUntil?: string | null;
  }) => ({ id, name: id.toUpperCase(), sortOrder, groupId, activeUntil });

  const groups = [
    { id: 'bills', name: 'Bills' },
    { id: 'fun', name: 'Fun' },
  ];

  it('orders live lines by sortOrder inside each section and leaves archived lines out', () => {
    const state = layoutStateFrom({
      lines: [
        line({ id: 'rent', sortOrder: 1, groupId: 'bills' }),
        line({ id: 'power', sortOrder: 0, groupId: 'bills' }),
        line({ id: 'old', sortOrder: 2, groupId: 'bills', activeUntil: '2026-01-01' }),
        line({ id: 'misc', sortOrder: 0 }),
      ],
      groups,
    });
    expect(state).toEqual({
      ungrouped: [{ id: 'misc', name: 'MISC' }],
      groups: [
        {
          id: 'bills',
          name: 'Bills',
          lines: [
            { id: 'power', name: 'POWER' },
            { id: 'rent', name: 'RENT' },
          ],
        },
        { id: 'fun', name: 'Fun', lines: [] },
      ],
    });
  });

  it('builds the payload from the edited state, listing every group even when empty', () => {
    expect(
      buildLayoutPayload({
        state: {
          ungrouped: [{ id: 'rent', name: 'Rent' }],
          groups: [
            { id: 'fun', name: 'Fun', lines: [{ id: 'movies', name: 'Movies' }] },
            { id: 'bills', name: 'Bills', lines: [] },
          ],
        },
      }),
    ).toEqual({
      groups: [
        { id: 'fun', lineIds: ['movies'] },
        { id: 'bills', lineIds: [] },
      ],
      ungroupedLineIds: ['rent'],
    });
  });
});
