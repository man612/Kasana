import { createController } from '@controllers/helpers/controller-factory';
import { getTransferReceipt } from '@services/transactions/create-keyed-transfer';
import { z } from 'zod';

// Keep the command out of URLs, shared caches and browser history.
export default createController(z.object({}), async ({ user, req, res }) => {
  res.set('Cache-Control', 'private, no-store');
  return { data: await getTransferReceipt({ actor: user.id, key: req.get('Idempotency-Key') ?? '' }) };
});
