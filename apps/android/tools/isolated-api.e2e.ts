// Run only via isolated-api.sh, inside the backend's standard test environment.
import { expect, it, jest } from '@jest/globals';
import { existsSync, renameSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';
import { provisionSecondUserWithBaseCurrency } from '@tests/helpers/share';
import { serverInstance } from '@root/app';
import { API_PREFIX } from '@root/config';
import PayeeTags from '@models/payee-tags.model';
import CategoryTags from '@models/category-tags.model';
import Categories from '@models/categories.model';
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
  const ownerCookie = global.APP_AUTH_COOKIES;
  stage('second-user');
  const other = await provisionSecondUserWithBaseCurrency({ currencyCode: 'IDR' });
  expect(other.cookies).toBeTruthy();
  if (other.cookies === ownerCookie) throw Error('Distinct sessions required');
  const session = { port: address.port, prefix: API_PREFIX, cookie: ownerCookie, second: other.cookies };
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
  const category = await Categories.findOne({ where: { name: 'Android Category B' } });
  expect(category).toBeTruthy();
  expect(category!.color.toLowerCase()).toBe('#38a183');
  expect(tag).toBeTruthy();
  expect(tag!.color).toBe('#38a183');
  expect(category!.userId).toBe(tag!.userId);
  expect(payee).toBeTruthy();
  expect(tag!.userId).toBe(payee!.userId);
  const payeeLink = { payeeId: payee!.id, tagId: tag!.id };
  const categoryLink = { categoryId: category!.id, tagId: tag!.id };
  expect(await PayeeTags.count({ where: payeeLink })).toBe(1);
  expect(await CategoryTags.count({ where: categoryLink })).toBe(1);
  writeFileSync(path('checked'), '');
  await waitFor('deleted');
  stage('verify-deleted');
  expect(await PayeeTags.count({ where: payeeLink })).toBe(0);
  expect(await CategoryTags.count({ where: categoryLink })).toBe(0);
  expect(await Categories.findByPk(category!.id)).toBeNull();
  expect(await Tags.findByPk(tag!.id)).toBeNull();
  expect(await Payees.findByPk(payee!.id)).toBeNull();
}, 180000);
