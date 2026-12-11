import { describe, expect, it } from 'vitest';

import { createOptimizationSortHandler } from './optimization-table-sorting';

describe('optimization table sorting', () => {
  it('updates the caller sorting before scrolling the currently mounted table', () => {
    const events: string[] = [];
    const tableRef = { value: { scrollToTop: () => events.push('scroll') } };
    const sort = createOptimizationSortHandler({ setSorting: (value: string) => events.push(value), tableRef });
    sort('date:desc');
    expect(events).toEqual(['date:desc', 'scroll']);
  });

  it('still updates query sorting if the table is absent, then uses the new instance', () => {
    const events: string[] = [];
    const tableRef: { value: { scrollToTop: () => void } | null } = { value: null };
    const sort = createOptimizationSortHandler({ setSorting: (value: string) => events.push(value), tableRef });
    sort('amount:asc');
    tableRef.value = { scrollToTop: () => events.push('new-table') };
    sort('amount:desc');
    expect(events).toEqual(['amount:asc', 'amount:desc', 'new-table']);
  });

  it('keeps the sort handler bound to its own table and query setter', () => {
    const events: string[] = [];
    const left = createOptimizationSortHandler({
      setSorting: (value: string) => events.push(`left:${value}`),
      tableRef: { value: { scrollToTop: () => events.push('left-scroll') } },
    });
    const right = createOptimizationSortHandler({
      setSorting: (value: string) => events.push(`right:${value}`),
      tableRef: { value: { scrollToTop: () => events.push('right-scroll') } },
    });
    right('date:asc');
    left('amount:desc');
    expect(events).toEqual(['right:date:asc', 'right-scroll', 'left:amount:desc', 'left-scroll']);
  });
});
