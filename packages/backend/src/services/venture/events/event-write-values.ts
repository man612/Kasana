import { Money } from '@common/types/money';

import type { prepareEventValues } from './prepare-event-values';

/** Map prepared decimals to the full create/update write set, without touching metadata or links. */
export function toEventWriteValues(prepared: Awaited<ReturnType<typeof prepareEventValues>>) {
  return {
    grossAmount: prepared.grossAmount !== null ? Money.fromDecimal(prepared.grossAmount) : null,
    gpCarryAmount: prepared.gpCarryAmount !== null ? Money.fromDecimal(prepared.gpCarryAmount) : null,
    lpNetAmount: prepared.lpNetAmount !== null ? Money.fromDecimal(prepared.lpNetAmount) : null,
    refAmount: prepared.refAmount !== null ? Money.fromDecimal(prepared.refAmount) : null,
    navAfter: prepared.navAfter !== null ? Money.fromDecimal(prepared.navAfter) : null,
    quantityPct: prepared.quantityPct,
    lpNetAmountOverridden: prepared.lpNetAmountOverridden,
    gpCarryOverridden: prepared.gpCarryOverridden,
    principalReturnedThisEvent: prepared.principalReturnedThisEvent,
  };
}
