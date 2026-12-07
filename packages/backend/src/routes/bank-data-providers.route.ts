import { FEATURES } from '@bt/shared/types';
import connectProvider from '@controllers/bank-data-providers/connections/connect-provider';
import connectSelectedAccounts from '@controllers/bank-data-providers/connections/connect-selected-accounts';
import disconnectProvider from '@controllers/bank-data-providers/connections/disconnect-provider';
import getConnectionDetails from '@controllers/bank-data-providers/connections/get-connection-details';
import listExternalAccounts from '@controllers/bank-data-providers/connections/list-external-accounts';
import listUserConnections from '@controllers/bank-data-providers/connections/list-user-connections';
import loadTransactionsForPeriod from '@controllers/bank-data-providers/connections/load-transactions-for-period';
import syncConnection from '@controllers/bank-data-providers/connections/sync-connection';
import syncTransactionsForAccount from '@controllers/bank-data-providers/connections/sync-transactions-for-account';
import updateConnectionDetails from '@controllers/bank-data-providers/connections/update-connection-details';
import * as providersController from '@controllers/bank-data-providers/providers.controller';
import checkSync from '@controllers/bank-data-providers/sync/check-sync';
import getSyncStatus from '@controllers/bank-data-providers/sync/get-sync-status';
import triggerSync from '@controllers/bank-data-providers/sync/trigger-sync';
import { authenticateSession } from '@middlewares/better-auth';
import { blockDemoUsers } from '@middlewares/block-demo-users';
import { checkBaseCurrencyLock } from '@middlewares/check-base-currency-lock';
import { requireFeature } from '@middlewares/entitlements';
import express from 'express';

const router = express.Router();

router.use(authenticateSession);

// Provider discovery
router.get('/', providersController.listProviders);

// Connection management
router.get('/connections', listUserConnections);
router.get('/connections/:connectionId', getConnectionDetails);
router.post(
  '/:providerType/connect',
  requireFeature(FEATURES.bank_providers),
  blockDemoUsers,
  checkBaseCurrencyLock,
  connectProvider,
);
router.delete(
  '/connections/:connectionId',
  requireFeature(FEATURES.bank_providers),
  blockDemoUsers,
  checkBaseCurrencyLock,
  disconnectProvider,
);
router.patch(
  '/connections/:connectionId',
  requireFeature(FEATURES.bank_providers),
  blockDemoUsers,
  checkBaseCurrencyLock,
  updateConnectionDetails,
);

// Account sync flow
router.get(
  '/connections/:connectionId/available-accounts',
  requireFeature(FEATURES.bank_providers),
  blockDemoUsers,
  listExternalAccounts,
);
router.post(
  '/connections/:connectionId/sync-selected-accounts',
  requireFeature(FEATURES.bank_providers),
  blockDemoUsers,
  checkBaseCurrencyLock,
  connectSelectedAccounts,
);

// Transactions sync
router.post(
  '/connections/:connectionId/sync-transactions',
  requireFeature(FEATURES.bank_providers),
  blockDemoUsers,
  checkBaseCurrencyLock,
  syncTransactionsForAccount,
);
router.post(
  '/connections/:connectionId/sync',
  requireFeature(FEATURES.bank_providers),
  blockDemoUsers,
  checkBaseCurrencyLock,
  syncConnection,
);
router.post(
  '/connections/:connectionId/load-transactions-for-period',
  requireFeature(FEATURES.bank_providers),
  blockDemoUsers,
  checkBaseCurrencyLock,
  loadTransactionsForPeriod,
);

// Bulk account sync endpoints
router.get('/sync/check', requireFeature(FEATURES.bank_providers), blockDemoUsers, checkSync);
router.post(
  '/sync/trigger',
  requireFeature(FEATURES.bank_providers),
  blockDemoUsers,
  checkBaseCurrencyLock,
  triggerSync,
);
router.get('/sync/status', blockDemoUsers, getSyncStatus);

export default router;
