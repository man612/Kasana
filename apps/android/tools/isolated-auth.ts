// Run outside Jest. Its integration preset substitutes the authentication module.
import "reflect-metadata";
import '@root/bootstrap';
import { redisReady } from '@root/redis-client';
// Preserve the backend entry point's import order, including its models and decorators.
// Do not run background schedules or listen on non-loopback interfaces.
import '@root/background-jobs';
import '@root/services/ai-categorization';
import '@root/services/brand-logos';
import '@root/services/exchange-rates/providers';
import '@root/services/payees';
import '@root/services/subscriptions';
import '@root/services/tag-reminders';
import { setupMiddleware } from '@root/setup-middleware';
import { setupRoutes } from '@root/setup-routes';
import { connection } from '@models/index';
import Accounts from '@models/accounts.model';
import Transactions from '@models/transactions.model';
import Categories from '@models/categories.model';
import PayeeAliases from '@models/payee-aliases.model';
import Payees from '@models/payees.model';
import Tags from '@models/tags.model';
import TagReminders from '@models/tag-reminders.model';
import AccountGroup from '@models/accounts-groups/account-groups.model';
import TransactionTags from '@models/transaction-tags.model';
import Splits from '@models/transaction-splits.model';
import Refunds from '@models/refund-transactions.model';
import { authPool } from '@config/auth';
import { i18nextReady } from '@i18n/index';
import express from 'express';
import { existsSync, renameSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { once } from 'node:events';
import { setTimeout as delay } from 'node:timers/promises';

async function main() {
  const env = process.env;
  if (env.NODE_ENV !== 'test' || env.JEST_WORKER_ID !== '2' || env.APPLICATION_DB_DATABASE !== 'android_lab' ||
      env.APPLICATION_DB_HOST !== '127.0.0.1' || env.APPLICATION_REDIS_HOST !== '127.0.0.1' ||
      !env.LAJUR_EXCHANGE || env.GITHUB_ACTIONS !== 'true') throw Error('Requires disposable Android services');
  const path = (name: string) => join(env.LAJUR_EXCHANGE!, name);
  const stage = (step: string) => writeFileSync(path('stage'), step);
  stage('auth-init');
  await Promise.all([redisReady, i18nextReady, connection.sequelize.authenticate()]);
  const app = express();
  setupMiddleware(app);
  setupRoutes(app);
  const listener = app.listen(0, '127.0.0.1');
  await once(listener, 'listening');
  const address = listener.address();
  if (!address || typeof address === 'string') throw Error('Loopback listener unavailable');
  stage('auth-client');
  writeFileSync(path('auth-temp'), String(address.port), { mode: 0o600 });
  renameSync(path('auth-temp'), path('auth-port'));
  const deadline = Date.now() + 240_000;
  while (!existsSync(path('auth-finished'))) {
    if (existsSync(path('abort')) || Date.now() > deadline) throw Error('Client stopped');
    await delay(100);
  }
  stage('auth-database');
  const users = await authPool.query('SELECT email FROM ba_user');
  const addresses = users.rows.map((user) => user.email).sort();
  if (addresses.join(',') !== 'androidother@example.test,androidowner@example.test') throw Error('Wrong users');
  const sessions = await authPool.query('SELECT id FROM ba_session WHERE "expiresAt" > NOW()');
  if (users.rowCount !== 2 || sessions.rowCount !== 0) throw Error('Session isolation check failed');
  stage('manual-payment-proof');
  const primary = await Accounts.findOne({ where: { name: 'Jenis 1' } });
  const voucher = await Accounts.findOne({ where: { name: 'Jenis 2' } });
  if (!primary || !voucher || primary.userId !== voucher.userId ||
      primary.initialBalance.toNumber() !== 100 || voucher.initialBalance.toNumber() !== 101 ||
      primary.currentBalance.toNumber() !== 40 || voucher.currentBalance.toNumber() !== 56)
    throw Error('Manual balances differ');
  const payment = await Transactions.findAll({
    where: { accountId: [primary.id, voucher.id] }, paranoid: false,
  });
  const main = payment.find((row) => row.accountId === primary.id);
  const leg = payment.find((row) => row.accountId === voucher.id);
  if (payment.length !== 2 || !main || !leg || main.amount.toNumber() !== 60 || leg.amount.toNumber() !== 45 ||
      main.paymentParentId || leg.paymentParentId !== main.id ||
      payment.some((row) => row.userId !== primary.userId || row.isPlanned || row.deletedAt ||
        row.transactionType !== 'expense' || row.currencyCode !== 'IDR' || row.note !== 'Dua sumber'))
    throw Error('Manual payment differs');
  const proof = await connection.sequelize.query(
    'SELECT receipt FROM "BookCommands" WHERE actor = $actor AND receipt->>\'operation\' = \'edit\'',
    { bind: { actor: primary.userId } },
  );
  if (proof[0].length !== 1 || JSON.stringify((proof[0][0] as { receipt: { ids: string[] } }).receipt.ids) !==
      JSON.stringify([main.id, leg.id])) throw Error('Manual correction receipt differs');
  stage('connected-balances');
  const cash = await Accounts.findOne({ where: { name: 'Kas utama' } });
  const wallet = await Accounts.findOne({ where: { name: 'Dompet' } });
  if (!cash || !wallet || cash.userId === primary.userId || cash.userId !== wallet.userId || cash.currentBalance.toNumber() !== 28500 ||
      wallet.accountCategory !== 'digital-wallet' || wallet.defaultPaymentType !== 'qris' ||
      wallet.initialBalance.toNumber() !== 0 || wallet.currentBalance.toNumber() !== 5000) throw Error('Balance discrepancy');
  const allRows = await Transactions.findAll({ where: { accountId: [cash.id, wallet.id] }, paranoid: false });
  const plans = allRows.filter((row) => row.isPlanned);
  if (plans.length !== 1 || plans[0]!.amount.toNumber() !== 7500 || plans[0]!.deletedAt ||
      plans[0]!.accountId !== cash.id || plans[0]!.userId !== cash.userId) throw Error('Plan discrepancy');
  const adjustments = allRows.filter((row) => row.externalData?.balanceAdjustment === true);
  if (adjustments.length !== 2 || adjustments.some((row) => row.accountId !== wallet.id ||
      row.amount.toNumber() !== 2500 || row.userId !== cash.userId || row.deletedAt || row.isPlanned) ||
      !adjustments.some((row) => row.transactionType === 'income' && row.note === 'Hitung ulang') ||
      !adjustments.some((row) => row.transactionType === 'expense' && row.note === 'Koreksi hitungan'))
    throw Error('Adjustment discrepancy');
  const entries = allRows.filter((row) => !row.isPlanned && !row.externalData?.balanceAdjustment);
  if (entries.length !== 5 || entries.some((row) => row.deletedAt || row.userId !== cash.userId))
    throw Error('Unexpected rows');
  const legs = entries.filter((row) => row.transferId);
  if (legs.length !== 2 || legs[0]!.transferId !== legs[1]!.transferId ||
      legs.some((row) => row.amount.toNumber() !== 5000)) throw Error('Transfer discrepancy');
  stage('connected-links');
  const payee = await Payees.findOne({ where: { name: 'Warung Uji', userId: cash.userId } });
  const tag = await Tags.findOne({ where: { name: 'Belanja harian', userId: cash.userId } });
  const category = await Categories.findOne({ where: { name: 'Warung Android', userId: cash.userId } });
  if (!payee || !category || payee.defaultCategoryId !== category.id || payee.categorizationMode !== 'hint' ||
      tag?.icon !== 'star' || tag.description !== 'Kebutuhan sehari-hari' ||
      payee.defaultLocation?.latitude !== -7.25 || payee.defaultLocation?.longitude !== 110.5 ||
      await AccountGroup.count({ where: { userId: cash.userId, name: ['Harian', 'Belanja'] } }) !== 0 ||
      await Payees.count({ where: { userId: cash.userId, name: ['Kedai percobaan', 'Toko percobaan'] } }) !== 0 ||
      await TagReminders.count({ where: { userId: cash.userId, tagId: tag.id } }) !== 0 ||
      await Categories.count({ where: { name: 'Sarapan Android', userId: cash.userId } }) !== 0 ||
      await Payees.count({ where: { name: 'Kios lama', userId: cash.userId } }) !== 0 ||
      await PayeeAliases.count({ where: { payeeId: payee.id, rawName: 'Kios Sarapan' } }) !== 1)
    throw Error('Directory discrepancy');
  const expense = entries.find((row) => row.note === 'Sarapan pagi');
  const split = entries.find((row) => row.note === 'Gabungan');
  if (!payee || !tag || !expense || !split || expense.categoryId !== category.id || expense.payeeId !== payee.id || expense.amount.toNumber() !== 10000 ||
      await TransactionTags.count({ where: { transactionId: expense.id, tagId: tag.id } }) !== 1 ||
      await Splits.count({ where: { transactionId: split.id } }) !== 1 ||
      await Refunds.count() !== 1) throw Error('Link discrepancy');
  listener.close();
}
main().then(() => process.exit(0), () => process.exit(1));
