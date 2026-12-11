import { VENTURE_DEAL_STATUS, VENTURE_EVENT_TYPE } from '@bt/shared/types/venture';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';
import type VentureEvents from '@models/venture/venture-events.model';

import { compareVentureEventChronology } from './event-chronology';
import { computeCumulativePrincipalReturnedBefore } from './events/event-helpers';
import { computeCurrentValue } from './metrics/compute-current-value';

const event = ({
  id,
  date,
  created,
  type = VENTURE_EVENT_TYPE.distribution,
  nav = null,
  principal = null,
}: {
  id: string;
  date: string;
  created: string;
  type?: VENTURE_EVENT_TYPE;
  nav?: string | null;
  principal?: string | null;
}): VentureEvents =>
  ({
    id,
    eventDate: date,
    createdAt: new Date(created),
    type,
    navAfter: nav === null ? null : Money.fromDecimal(nav),
    principalReturnedThisEvent: principal,
  }) as unknown as VentureEvents;

const early = event({ id: 'early', date: '2026-01-01', created: '2026-02-01T00:00:00Z', nav: '9' });
const first = event({
  id: 'first',
  date: '2026-01-02',
  created: '2026-01-02T00:00:00Z',
  nav: '10',
  principal: '1.0000000001',
});
const second = event({
  id: 'second',
  date: '2026-01-02',
  created: '2026-01-02T00:00:01Z',
  nav: '0',
  principal: '2.0000000002',
});
const equal = event({
  id: 'equal',
  date: '2026-01-02',
  created: '2026-01-02T00:00:01Z',
  nav: '12.0000000001',
  principal: '3.0000000003',
});
const nonNav = event({
  id: 'non-nav',
  date: '2026-01-03',
  created: '2026-01-03T00:00:00Z',
  type: VENTURE_EVENT_TYPE.capital_call,
  nav: '100',
  principal: '100',
});
const missing = event({ id: 'missing', date: '2026-01-03', created: '2026-01-03T00:00:00Z' });

describe('venture event chronology and caller boundaries', () => {
  it('orders by event date before creation time, with stable equal keys', () => {
    expect(compareVentureEventChronology(second, equal)).toBe(0);
    expect([second, equal, first, early].toSorted(compareVentureEventChronology).map((row) => row.id)).toEqual([
      'early',
      'first',
      'second',
      'equal',
    ]);
  });

  it('preserves current NAV eligibility, zero and tie order without mutating input', () => {
    const events = [nonNav, second, first, early, missing];
    const input = { status: VENTURE_DEAL_STATUS.outstanding, costBasis: '100', cumulativeDistributions: '25' };
    expect(computeCurrentValue({ ...input, events })).toBe('0.0000000000');
    expect(computeCurrentValue({ ...input, events: [...events, equal] })).toBe('12.0000000001');
    expect(events).toEqual([nonNav, second, first, early, missing]);
    expect(computeCurrentValue({ ...input, events: [nonNav, missing] })).toBe('75.0000000000');
    expect(computeCurrentValue({ ...input, status: VENTURE_DEAL_STATUS.fully_exited, events })).toBe('0');
    expect(computeCurrentValue({ ...input, status: VENTURE_DEAL_STATUS.written_off, events })).toBe('0');
  });

  it('retains the existing inclusive same-day principal snapshot rule and self exclusion', () => {
    const events = [second, equal, first, nonNav, missing, early];
    expect(
      computeCumulativePrincipalReturnedBefore({ events, beforeEvent: { eventDate: '2026-01-02', id: 'first' } }),
    ).toBe('5.0000000005');
    expect(
      computeCumulativePrincipalReturnedBefore({ events, beforeEvent: { eventDate: '2026-01-01', id: null } }),
    ).toBe('0.0000000000');
    expect(events).toEqual([second, equal, first, nonNav, missing, early]);
  });
});
