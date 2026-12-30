import type Subscriptions from '@models/subscriptions.model';
import { createHash } from 'node:crypto';

// A logo resolver can touch updatedAt between listing and payment. Compare the
// fields used for this payment and the next due date, independently of artwork.
export function paymentVersion(
  s: Pick<
    Subscriptions,
    | 'id'
    | 'name'
    | 'type'
    | 'frequency'
    | 'startDate'
    | 'endDate'
    | 'dueDate'
    | 'anchorDay'
    | 'maxOccurrences'
    | 'categoryId'
    | 'payeeId'
  >,
  tags: string[],
) {
  return createHash('sha256')
    .update(
      JSON.stringify([
        s.id,
        s.name,
        s.type,
        s.frequency,
        s.startDate,
        s.endDate,
        s.dueDate,
        s.anchorDay,
        s.maxOccurrences,
        s.categoryId,
        s.payeeId,
        [...tags].sort(),
      ]),
    )
    .digest('hex');
}
