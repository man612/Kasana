import { expect, test, type Page, type Response } from '@playwright/test';

import { completeOnboarding, createAccount, createCategory, extractId, signInViaApi } from '../../helpers/api-client';
import { loginViaUI } from '../../helpers/auth';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

const CSV_ROUTE = '/settings/data-management/import/csv';
const CSV_API = '/api/v1/import/csv/';
const HEADER = 'date,amount,account,category,currency,description';
const STEP = {
  upload: /^(Upload|Unggah)$/,
  map: /^(Map columns|Petakan Kolom)$/,
  accounts: /^(Accounts|Akun)$/,
  categories: /^(Categories|Kategori)$/,
  review: /^(Review|Tinjau)$/,
};
const IMPORT_BUTTON = /^(Import \d+ transactions|Impor \d+ Transaksi)$/;
const WIRE_MAPPING = {
  date: 'date',
  dateFieldOrder: 'month-first',
  amount: 'amount',
  account: { option: 'data-source-column', columnName: 'account' },
  category: { option: 'map-data-source-column', columnName: 'category' },
  currency: { option: 'data-source-column', columnName: 'currency' },
  description: 'description',
  transactionType: { option: 'amount-sign' },
};

interface CsvFixture {
  filename: string;
  account: string;
  category: string;
  rows: string[];
}

// Deliberately identical headers and different source values/counts. ISO dates
// auto-confirm the date order in DateFormatExpansion; no manual mapping needed.
const original: CsvFixture = {
  filename: 'lifecycle-original.csv',
  account: 'CSV Original Wallet',
  category: 'CSV Original Category',
  rows: [
    '2026-01-05,-12500,CSV Original Wallet,CSV Original Category,IDR,original one',
    '2026-01-06,-23000,CSV Original Wallet,CSV Original Category,IDR,original two',
  ],
};
const replacement: CsvFixture = {
  filename: 'lifecycle-replacement.csv',
  account: 'CSV Replacement Wallet',
  category: 'CSV Replacement Category',
  rows: [
    '2026-02-05,-31000,CSV Replacement Wallet,CSV Replacement Category,IDR,replacement one',
    '2026-02-06,-42000,CSV Replacement Wallet,CSV Replacement Category,IDR,replacement two',
    '2026-02-07,-53000,CSV Replacement Wallet,CSV Replacement Category,IDR,replacement three',
  ],
};

const csv = (fixture: CsvFixture) => [HEADER, ...fixture.rows].join('\n');
// The app sidebar also exposes an Accounts/Akun button. Limit wizard actions
// to the mounted route, preserving strict checks for steps and disabled state.
const wizardPage = (page: Page) => page.getByTestId('route-page');
const step = (page: Page, key: keyof typeof STEP) => wizardPage(page).getByRole('button', { name: STEP[key] });
const next = (page: Page) => wizardPage(page).getByRole('button', { name: /^(Next|Berikutnya)$/ });
const upload = (page: Page) =>
  wizardPage(page).getByRole('button', { name: /^(Continue to mapping|Lanjut ke Pemetaan)$/ });

async function expectStep(page: Page, key: keyof typeof STEP) {
  await expect(step(page, key)).toHaveAttribute('aria-current', 'step');
}

async function selectCsv(page: Page, name: string, content: string) {
  await page.locator('input[type="file"][accept=".csv,text/csv"]').setInputFiles({
    name,
    mimeType: 'text/csv',
    buffer: Buffer.from(content, 'utf-8'),
  });
  await expect(page.getByText(name, { exact: true })).toBeVisible();
}

function csvResponse(page: Page, endpoint: string) {
  return page.waitForResponse(
    (response) => new URL(response.url()).pathname === CSV_API + endpoint && response.request().method() === 'POST',
  );
}

function expectWireInput(response: Response, fixture: CsvFixture) {
  const payload = response.request().postDataJSON();
  // mergeCsvFiles canonicalizes the line endings before sending the input.
  expect(payload.fileContent.replace(/\r\n/g, '\n')).toBe(csv(fixture));
  expect(payload.delimiter).toBe(',');
  expect(payload.columnMapping).toEqual(WIRE_MAPPING);
}

async function expectMap(page: Page, fixture: CsvFixture) {
  await expectStep(page, 'map');
  const file = page.getByText(fixture.filename, { exact: true });
  await expect(file).toBeVisible();
  await expect(file.locator('..')).toContainText(
    new RegExp(`(?:Total rows|Total baris):\\s*${fixture.rows.length}\\b`, 'i'),
  );
  await expect(file.locator('..')).toContainText(/(?:Delimiter|Pemisah):\s*","/);
  await expect(next(page)).toBeEnabled();
}

async function acceptCsv(page: Page, fixture: CsvFixture) {
  await expectStep(page, 'upload');
  await selectCsv(page, fixture.filename, csv(fixture));
  const parsed = csvResponse(page, 'parse');
  await upload(page).click();
  const response = await parsed;
  expect(response.status()).toBe(200);
  expect(response.request().postDataJSON().fileContent.replace(/\r\n/g, '\n')).toBe(csv(fixture));
  expect((await response.json()).response).toMatchObject({
    headers: HEADER.split(','),
    detectedDelimiter: ',',
    totalRows: fixture.rows.length,
  });
  await expectMap(page, fixture);
}

function sourceRow(page: Page, name: string) {
  // MappingTable renders both grid and card layouts; role locators exclude the
  // hidden layout. Scope to a source cell, not substring matches or page text.
  return page.getByRole('row').filter({ has: page.getByRole('cell', { name, exact: true }) });
}

async function resolveCsv(page: Page, fixture: CsvFixture, absent: CsvFixture) {
  const extracted = csvResponse(page, 'extract-unique-values');
  await next(page).click();
  const response = await extracted;
  expect(response.status()).toBe(200);
  expectWireInput(response, fixture);
  expect((await response.json()).response).toMatchObject({
    sourceAccounts: [{ name: fixture.account, currency: 'IDR' }],
    sourceCategories: [fixture.category],
    sourceTags: [],
  });

  await expectStep(page, 'accounts');
  await expect(sourceRow(page, fixture.account)).toHaveCount(1);
  await expect(sourceRow(page, fixture.account).getByRole('cell', { name: 'IDR', exact: true })).toBeVisible();
  await expect(sourceRow(page, absent.account)).toHaveCount(0);
  await expect(page.getByText(/^1 \/ 1 (resolved|terselesaikan)$/)).toBeVisible();
  await expect(next(page)).toBeEnabled();
  await next(page).click();

  await expectStep(page, 'categories');
  await expect(sourceRow(page, fixture.category)).toHaveCount(1);
  await expect(sourceRow(page, absent.category)).toHaveCount(0);
  await expect(page.getByText(/^1 \/ 1 (resolved|terselesaikan)$/)).toBeVisible();
  await expect(next(page)).toBeEnabled();
}

async function expectReviewResponse(response: Response, fixture: CsvFixture, categoryId: string) {
  expect(response.status()).toBe(200);
  expectWireInput(response, fixture);
  const payload = response.request().postDataJSON();
  // Account names deliberately differ from the seeded account; categories are
  // exact-name matches against real seeded entities. No execute request needed.
  expect(payload.accountMapping).toEqual({ [fixture.account]: { action: 'create-new', currentBalance: null } });
  expect(payload.categoryMapping).toEqual({ [fixture.category]: { action: 'link-existing', categoryId } });
  expect(payload.tagMapping).toEqual({});
  const result = (await response.json()).response;
  expect(result.invalidRows).toEqual([]);
  expect(result.duplicates).toEqual([]);
  expect(result.unpriceableRows ?? []).toEqual([]);
  expect(result.validRows).toHaveLength(fixture.rows.length);
  for (const [index, line] of fixture.rows.entries()) {
    expect(result.validRows[index]).toMatchObject({
      rowIndex: index + 2,
      accountName: fixture.account,
      categoryName: fixture.category,
      currencyCode: 'IDR',
      transactionType: 'expense',
      amount: Math.abs(Number(line.split(',')[1])) * 100,
      description: line.split(',').at(-1),
    });
  }
}

async function expectReview(page: Page, fixture: CsvFixture) {
  await expectStep(page, 'review');
  // StatCard has one label paragraph followed by the value paragraph.
  for (const [label, value] of [
    [/^(Total rows|Total Baris)$/, fixture.rows.length],
    [/^(Valid rows|Baris Valid)$/, fixture.rows.length],
    [/^(Invalid rows|Baris Tidak Valid)$/, 0],
    [/^(Duplicates|Duplikat)$/, 0],
  ] as const) {
    const stat = page.getByText(label, { exact: true });
    await expect(stat.locator('xpath=following-sibling::p')).toHaveText(String(value));
  }
  const importButton = page.getByRole('button', {
    name: new RegExp(`^(Import ${fixture.rows.length} transactions|Impor ${fixture.rows.length} Transaksi)$`),
  });
  await expect(importButton).toBeEnabled();
}

async function reviewCsv(page: Page, fixture: CsvFixture, categoryId: string) {
  const detected = csvResponse(page, 'detect-duplicates');
  await next(page).click();
  await expectReviewResponse(await detected, fixture, categoryId);
  await expectReview(page, fixture);
}

test.describe('CSV wizard input lifecycle', () => {
  // Routing the one delayed response must not be bypassed by a service worker.
  // The backend, cookies, registration and all response bodies remain real.
  test.use({ viewport: { width: 1440, height: 900 }, serviceWorkers: 'block' });

  test('recovers a rejected replacement and reviews only the newly accepted same-header CSV', async ({
    page,
    playwright,
  }) => {
    test.setTimeout(120_000);
    const creds = buildTestCredentials({ prefix: 'csv-lifecycle' });
    await signUpAndVerify({ creds });
    const api = await signInViaApi({ playwright, email: creds.email, password: creds.password });
    try {
      await completeOnboarding({ request: api, currencyCode: 'IDR' });
      await createAccount({ request: api, name: 'CSV Unrelated Seed Account', currencyCode: 'IDR', initialBalance: 0 });
      const originalCategoryId = extractId(
        await createCategory({ request: api, name: original.category, color: '#336699' }),
      );
      const replacementCategoryId = extractId(
        await createCategory({ request: api, name: replacement.category, color: '#996633' }),
      );
      await loginViaUI({ page, email: creds.email, password: creds.password });

      const posts: string[] = [];
      page.on('request', (request) => {
        const pathname = new URL(request.url()).pathname;
        if (request.method() === 'POST' && pathname.startsWith(CSV_API)) posts.push(pathname);
      });
      const count = (endpoint: string) => posts.filter((pathname) => pathname === CSV_API + endpoint).length;
      await page.goto(CSV_ROUTE);
      await expect(page).toHaveURL(new RegExp(`${CSV_ROUTE}$`));
      await acceptCsv(page, original);
      await resolveCsv(page, original, replacement);
      await reviewCsv(page, original, originalCategoryId);
      expect(count('extract-unique-values')).toBe(1);

      // The Upload panel owns an empty local selection on remount. A failed
      // replacement cannot navigate forward to the previously accepted Map;
      // prove the reachable recovery by clearing it and selecting the original.
      await step(page, 'upload').click();
      await expectStep(page, 'upload');
      await selectCsv(page, 'lifecycle-invalid.csv', HEADER);
      await upload(page).click();
      await expect(
        page.getByText(
          /^("lifecycle-invalid\.csv" has no data rows|"lifecycle-invalid\.csv" tidak memiliki baris data)$/,
        ),
      ).toBeVisible();
      await expectStep(page, 'upload');
      await expect(step(page, 'map')).toBeDisabled();
      await expect(step(page, 'review')).toBeDisabled();
      await expect(page.getByRole('button', { name: IMPORT_BUTTON })).toHaveCount(0);
      expect(count('parse')).toBe(1); // header-only merge failure never reaches parse
      expect(count('detect-duplicates')).toBe(1);
      await page.getByRole('button', { name: /^(Clear all|Bersihkan semua)$/ }).click();
      await acceptCsv(page, original);
      await resolveCsv(page, original, replacement);
      await reviewCsv(page, original, originalCategoryId);
      expect(count('extract-unique-values')).toBe(2);

      // Repeat Review for A but hold its real HTTP response until B is accepted.
      // The stepper permits navigation backward during duplicate detection.
      await step(page, 'categories').click();
      await expectStep(page, 'categories');
      let release!: () => void;
      const gate = new Promise<void>((resolve) => {
        release = resolve;
      });
      let upstreamStatus: number | undefined;
      await page.route(
        `**${CSV_API}detect-duplicates`,
        async (route) => {
          const upstream = await route.fetch();
          upstreamStatus = upstream.status();
          await gate;
          await route.fulfill({ response: upstream });
        },
        { times: 1 },
      );
      try {
        await next(page).click();
        await expect.poll(() => upstreamStatus, { timeout: 30_000 }).toBe(200);
        await expect(next(page)).toBeDisabled();
        await step(page, 'upload').click();
        await acceptCsv(page, replacement);
        const delayed = csvResponse(page, 'detect-duplicates');
        release();
        const oldResponse = await delayed;
        await expectReviewResponse(oldResponse, original, originalCategoryId);
        expect(await oldResponse.finished()).toBeNull();
        // Give the completed network response a browser render turn; the
        // subsequent B Resolve/Review assertions also fail on stale navigation.
        await page.evaluate(
          () => new Promise<void>((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve()))),
        );
        await expectMap(page, replacement);
        await expect(step(page, 'review')).toBeDisabled();
        await expect(page.getByRole('button', { name: IMPORT_BUTTON })).toHaveCount(0);
      } finally {
        release();
      }

      await resolveCsv(page, replacement, original);
      await expect(step(page, 'review')).toBeDisabled();
      await expect(page.getByRole('button', { name: IMPORT_BUTTON })).toHaveCount(0);
      await reviewCsv(page, replacement, replacementCategoryId);
      expect(count('parse')).toBe(3);
      expect(count('extract-unique-values')).toBe(3);
      expect(count('detect-duplicates')).toBe(4);
      expect(count('execute')).toBe(0);
    } finally {
      await api.dispose();
    }
  });
});
