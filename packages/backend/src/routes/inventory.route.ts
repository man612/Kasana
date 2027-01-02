import { inventoryCreate, inventoryDetail, inventoryList, inventoryValue } from '@controllers/inventory.controller';
import { authenticateSession } from '@middlewares/better-auth';
import { checkBaseCurrencyLock } from '@middlewares/check-base-currency-lock';
import { Router } from 'express';

const router = Router({});
router.use(authenticateSession);
router.get('/', inventoryList);
router.get('/:itemId', inventoryDetail);
router.post('/', checkBaseCurrencyLock, inventoryCreate);
router.patch('/:itemId/value', checkBaseCurrencyLock, inventoryValue);

export default router;
