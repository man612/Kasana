// Run only via isolated-api.sh, inside the backend's standard test environment.
import { expect, it, jest } from '@jest/globals';
import { existsSync, renameSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';
import { serverInstance } from '@root/app';
import { API_PREFIX } from '@root/config';
import Tags from '@models/tags.model';
import Payees from '@models/payees.model';

jest.retryTimes(0);
global.BASE_CURRENCY_CODE = 'IDR';

it('persists Android writes and removes only the selected rows', async () => {
  const dir = process.env.LAJUR_EXCHANGE!;
  const path = (name: string) => join(dir, name);
  const stage = (step: string) => writeFileSync(path('stage'), step);
  stage('session');
  const address = serverInstance.address();
  if (!address || typeof address === 'string' || !global.APP_AUTH_COOKIES) throw Error('No test session');
  const session = { port: address.port, prefix: API_PREFIX, cookie: global.APP_AUTH_COOKIES };
  writeFileSync(path('pending'), JSON.stringify(session), { mode: 0o600 });
  renameSync(path('pending'), path('session'));
  const waitFor = async (name: string) => {
    while (!existsSync(path(name))) {
      if (existsSync(path('abort'))) throw Error('Client stopped');
      await delay(100);
    }
  };
  await waitFor('saved');
  stage('verify-saved');
  const tag = await Tags.findOne({ where: { name: 'Android Tag B' } });
  const payee = await Payees.findOne({ where: { name: 'Android Payee B' } });
  expect(tag).toBeTruthy();
  expect(payee).toBeTruthy();
  expect(tag!.userId).toBe(payee!.userId);
  writeFileSync(path('checked'), '');
  await waitFor('deleted');
  stage('verify-deleted');
  expect(await Tags.findByPk(tag!.id)).toBeNull();
  expect(await Payees.findByPk(payee!.id)).toBeNull();
}, 180000);
