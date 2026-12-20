// Run outside Jest. Its integration preset substitutes the authentication module.
import '@root/bootstrap';
import { redisReady } from '@root/redis-client';
import { connection } from '@models/index';
import { authPool } from '@config/auth';
import { i18nextReady } from '@i18n/index';
import { setupMiddleware } from '@root/setup-middleware';
import { setupRoutes } from '@root/setup-routes';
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
  const users = await authPool.query('SELECT id FROM ba_user');
  const sessions = await authPool.query('SELECT id FROM ba_session WHERE "expiresAt" > NOW()');
  if (users.rowCount !== 2 || sessions.rowCount !== 0) throw Error('Session isolation check failed');
  listener.close();
}
main().then(() => process.exit(0), () => process.exit(1));
