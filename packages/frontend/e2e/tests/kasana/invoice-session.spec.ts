import { expect, test, type APIRequestContext, type Page } from '@playwright/test';
import { randomUUID } from 'node:crypto';

import {
  API_BASE_URL,
  BASE_URL,
  apiGet,
  completeOnboarding,
  createAccount,
  createTransaction,
  extractId,
  getTransaction,
  signInViaApi,
} from '../../helpers/api-client';
import { loginViaUI } from '../../helpers/auth';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

const TX = '/api/v1/transactions';
const MATCH = `${TX}/match-invoice`;
const JOB = '/api/v1/background-jobs/';
const AI_STATUS = '/api/v1/user/settings/ai/features';
const INTAKE = /^(Attach invoice|Lampirkan nota atau tagihan)$/;
const RESULTS = /^(Pick the transaction|Pilih transaksi yang sesuai)$/;
const READING =
  /^\s*(?:Reading the invoice and searching your transactions\u2026|Membaca nota dan mencari transaksi\u2026)\s*$/;
const LINK = /^(Link invoice|Tautkan nota)$/;
const A_ERROR = 'Synthetic retired receipt A could not be read';
const B_ERROR = 'Synthetic current receipt B could not be read';

// Keep the full REST row in the candidate, rather than inventing a partial
// TransactionRecord fixture. This projection describes the fields we assert.
interface OwnerTransaction {
  id: string;
  userId: number;
  accountId: string;
  categoryId: string;
  amount: number;
  refAmount: number;
  transactionType: string;
  currencyCode: string;
  transferNature: string;
  note: string;
  time: string;
  externalReference: string | null;
}

interface Receipt {
  filename: string;
  bytes: Buffer;
  vendor: string;
  number: string;
  transaction: OwnerTransaction;
}

// REST representation of shared InvoiceMatchResult (decimal money).
interface MatchResult {
  invoice: {
    transactionType: 'expense';
    vendorName: string;
    customerName: null;
    totalAmount: number;
    currencyCode: 'IDR';
    issueDate: string;
    invoiceNumber: string;
    invoiceUrl: null;
  };
  candidates: {
    transaction: OwnerTransaction;
    score: number;
    signals: { amount: 'exact'; amountDiff: null; daysFromInvoice: 0; merchant: 'match' };
  }[];
}

type Outcome =
  | { status: 200; body: { status: 'success'; response: MatchResult } }
  | { status: 422; body: { status: 'error'; response: { code: 'VALIDATION_ERROR'; message: string } } };

function failure(message: string): Outcome {
  return { status: 422, body: { status: 'error', response: { code: 'VALIDATION_ERROR', message } } };
}

function success(receipt: Receipt): Outcome {
  return {
    status: 200,
    body: {
      status: 'success',
      response: {
        invoice: {
          transactionType: 'expense',
          vendorName: receipt.vendor,
          customerName: null,
          totalAmount: receipt.transaction.amount,
          currencyCode: 'IDR',
          issueDate: receipt.transaction.time.slice(0, 10),
          invoiceNumber: receipt.number,
          invoiceUrl: null,
        },
        candidates: [
          {
            transaction: receipt.transaction,
            score: 99,
            signals: { amount: 'exact', amountDiff: null, daysFromInvoice: 0, merchant: 'match' },
          },
        ],
      },
    },
  };
}

// A valid one-page PDF with only ASCII text, no scripts, URLs or external
// resources. PDFs bypass image compression; exact bytes can be checked later.
function receiptPdf(text: string): Buffer {
  const stream = `BT /F1 16 Tf 40 100 Td (${text}) Tj ET\n`;
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 150] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>',
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',
    `<< /Length ${Buffer.byteLength(stream)} >>\nstream\n${stream}endstream`,
  ];
  let pdf = '%PDF-1.4\n';
  const offsets = [0];
  for (const [index, object] of objects.entries()) {
    offsets.push(Buffer.byteLength(pdf));
    pdf += `${index + 1} 0 obj\n${object}\nendobj\n`;
  }
  const xref = Buffer.byteLength(pdf);
  pdf += `xref\n0 ${offsets.length}\n0000000000 65535 f \n`;
  for (const offset of offsets.slice(1)) pdf += `${String(offset).padStart(10, '0')} 00000 n \n`;
  pdf += `trailer\n<< /Size ${offsets.length} /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF\n`;
  return Buffer.from(pdf, 'ascii');
}

function loopbackUrl(value: string): URL {
  const url = new URL(value);
  if (
    !['http:', 'https:'].includes(url.protocol) ||
    !['localhost', '127.0.0.1', '[::1]'].includes(url.hostname) ||
    url.username ||
    url.password
  ) {
    throw new Error('Invoice browser acceptance requires credential-free loopback URLs');
  }
  return url;
}

// Check all origins before any fixture mutation. Discovery does not open services.
function disposableOrigin(baseURL: string | undefined): string {
  expect(process.env.LAJUR_PRODUCTION_BROWSER_SMOKE, 'Use only the disposable canonical browser stack').toBe('1');
  expect(baseURL).toBeTruthy();
  const urls = [BASE_URL, API_BASE_URL, baseURL!].map(loopbackUrl);
  for (const url of urls) {
    expect(url.origin, 'Canonical smoke uses one origin for app and API').toBe(urls[0]!.origin);
  }
  return urls[0]!.origin;
}

function responseAt(page: Page, origin: string, path: string, method: string) {
  return page.waitForResponse(
    (response) => {
      const url = new URL(response.url());
      return url.origin === origin && url.pathname === path && response.request().method() === method;
    },
    { timeout: 30_000 },
  );
}

function deferredAttempt(receipt: Receipt) {
  let release!: (outcome: Outcome) => void;
  const outcome = new Promise<Outcome>((resolve) => {
    release = resolve;
  });
  return { receipt, id: randomUUID(), outcome, release, posts: 0, polls: 0 };
}

type Attempt = ReturnType<typeof deferredAttempt>;

async function installRecognition(page: Page, origin: string, attempts: Attempt[]) {
  let next = 0;
  const violations: string[] = [];
  // Only recognition is stubbed. No auth, plan, transaction, attachment or
  // unrelated background-job responses are substituted.
  await page.route(
    (url) => url.pathname === MATCH || url.pathname === MATCH + '/candidates',
    async (route) => {
      const request = route.request();
      const url = new URL(request.url());
      const attempt = attempts[next];
      if (
        url.origin !== origin ||
        url.pathname !== MATCH ||
        request.method() !== 'POST' ||
        url.search !== '?transactionType=expense' ||
        request.headers()['content-type'] !== 'application/octet-stream' ||
        !attempt
      ) {
        violations.push(`Unexpected recognition request: ${request.method()} ${url.pathname}${url.search}`);
        await route.abort();
        return;
      }
      // Chromium may omit File bodies from DevTools postDataEntries. Validate
      // captured bytes when available, but never rely on them for persistence:
      // the independent authenticated download below proves exact file bytes.
      const observedBytes = request.postDataBuffer();
      if (observedBytes?.length && !observedBytes.equals(attempt.receipt.bytes)) {
        violations.push('Recognition request carried unexpected synthetic receipt bytes');
        await route.abort();
        return;
      }
      next++;
      attempt.posts++;
      // Match the real controller's 202 ACK and exact background-job read.
      await route.fulfill({ status: 202, json: { status: 'success', response: { backgroundJobId: attempt.id } } });
    },
  );
  await page.route(
    (url) => attempts.some((attempt) => url.pathname === JOB + attempt.id),
    async (route) => {
      const request = route.request();
      const url = new URL(request.url());
      const attempt = attempts.find((entry) => url.pathname === JOB + entry.id)!;
      if (
        url.origin !== origin ||
        url.search ||
        request.method() !== 'GET' ||
        attempt.posts !== 1 ||
        attempt.polls !== 0
      ) {
        violations.push(`Unexpected recognition poll: ${request.method()} ${url.pathname}`);
        await route.abort();
        return;
      }
      attempt.polls++;
      const outcome = await attempt.outcome;
      await route.fulfill({ status: outcome.status, json: outcome.body });
    },
  );
  return violations;
}

async function openInvoice(page: Page) {
  await page
    .locator('.shadow-header')
    .getByRole('button', { name: /^(More ways to add data|Pilihan tambah data)$/ })
    .click();
  await page.getByRole('button', { name: /^(Attach invoice|Lampirkan invoice)/ }).click();
  const dialog = page.getByRole('dialog', { name: INTAKE });
  await expect(dialog).toBeVisible();
  await expect(dialog.locator('input[type="file"][accept*="application/pdf"]')).toBeEnabled();
  return dialog;
}

// Match the actual live region, not the raw text of an element containing an
// SVG and a whitespace-delimited Vue interpolation. Keep the exact localized
// message, named dialog, open state and visibility as independent assertions.
async function expectReading(page: Page) {
  const dialog = page.getByRole('dialog', { name: INTAKE });
  const progress = dialog.locator('[aria-live="polite"]');
  try {
    await expect(dialog).toBeVisible();
    await expect(dialog).toHaveAttribute('data-state', 'open');
    await expect(progress).toHaveCount(1);
    await expect(progress).toHaveText(READING);
    await expect(progress).toBeVisible();
    await expect(dialog.locator('input[type="file"][accept*="application/pdf"]')).toHaveCount(0);
  } catch (error) {
    // Failure-only, allowlisted structural evidence. No raw DOM text, URLs,
    // credentials, receipt contents, IDs or request/response payloads.
    const namedIntake = await dialog.count().catch(() => null);
    const state = await page
      .locator('[role="dialog"]')
      .evaluateAll(
        (dialogs, patterns) =>
          dialogs.map((element) => {
            const labelledBy = (element.getAttribute('aria-labelledby') ?? '')
              .split(/\s+/)
              .map((id) => document.getElementById(id)?.textContent ?? '')
              .join(' ')
              .trim();
            const label = labelledBy || element.getAttribute('aria-label') || '';
            const dialogText = element.textContent ?? '';
            const reading = new RegExp(patterns.reading);
            return {
              title: new RegExp(patterns.intake).test(label)
                ? 'intake'
                : new RegExp(patterns.results).test(label)
                  ? 'results'
                  : 'other',
              open: element.getAttribute('data-state') === 'open',
              ariaHidden: Boolean(element.closest('[aria-hidden="true"]')),
              inert: Boolean(element.closest('[inert]')),
              hasPdfInput: Boolean(element.querySelector('input[type="file"][accept*="application/pdf"]')),
              hasPlanNotice: /Included in the (Essential|Plus) plan/.test(dialogText),
              live: Array.from(element.querySelectorAll('[aria-live="polite"]'), (region) => {
                const value = region.textContent ?? '';
                return {
                  matchesReading: reading.test(value),
                  missingTranslation: value.trim() === 'dialogs.attachInvoice.analyzing',
                  hasBoundaryWhitespace: value !== value.trim(),
                  rendered: region.getClientRects().length > 0 && getComputedStyle(region).visibility === 'visible',
                };
              }),
            };
          }),
        { intake: INTAKE.source, results: RESULTS.source, reading: READING.source },
      )
      .catch(() => null);
    throw new Error(`Invoice reading assertion failed: ${JSON.stringify({ namedIntake, state })}`, { cause: error });
  }
}

async function submitReceipt(page: Page, attempt: Attempt, violations: string[]) {
  const dialog = page.getByRole('dialog', { name: INTAKE });
  const file = dialog.locator('input[type="file"][accept*="application/pdf"]');
  await expect(file).toBeEnabled();
  await file.setInputFiles({
    name: attempt.receipt.filename,
    mimeType: 'application/pdf',
    buffer: attempt.receipt.bytes,
  });
  // Read the routed boundary first so a denied request is not reported as
  // a generic spinner timeout. A held poll keeps the real progress UI open.
  await expect
    .poll(() => ({ posts: attempt.posts, violations }), {
      timeout: 10_000,
      message: `Recognition POST for ${attempt.receipt.filename} must use the expected local route`,
    })
    .toEqual({ posts: 1, violations: [] });
  await expect
    .poll(() => ({ polls: attempt.polls, violations }), {
      timeout: 10_000,
      message: `Recognition status for ${attempt.receipt.filename} must reach the held GET`,
    })
    .toEqual({ polls: 1, violations: [] });
  await expectReading(page);
}

async function finishRecognition(page: Page, origin: string, attempt: Attempt, outcome: Outcome) {
  const terminal = responseAt(page, origin, JOB + attempt.id, 'GET');
  // The match mutation returns a real AI-status invalidation from onSettled.
  // Wait for its refetch, not only the held terminal network response.
  const refreshed = page.waitForRequest(
    (request) => {
      const url = new URL(request.url());
      return url.origin === origin && url.pathname === AI_STATUS && request.method() === 'GET';
    },
    { timeout: 30_000 },
  );
  attempt.release(outcome);
  const response = await terminal;
  expect(response.status()).toBe(outcome.status);
  expect(await response.json()).toEqual(outcome.body);
  expect(await response.finished()).toBeNull();
  const status = await (await refreshed).response();
  expect(status).not.toBeNull();
  expect(status!.ok()).toBe(true);
  expect(await status!.finished()).toBeNull();
  // Allow the mutation continuation and Vue render after the real refetch.
  await page.evaluate(
    () => new Promise<void>((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve()))),
  );
}

async function expectPreview(page: Page, receipt: Receipt, retired: Receipt) {
  const dialog = page.getByRole('dialog', { name: RESULTS });
  await expect(dialog).toBeVisible();
  await expect(dialog.getByText(receipt.filename, { exact: true })).toBeVisible();
  await expect(dialog.getByText(receipt.vendor, { exact: true })).toBeVisible();
  await expect(dialog.getByText(receipt.number, { exact: true })).toBeVisible();
  await expect(dialog.getByText(retired.filename, { exact: true })).toHaveCount(0);
  await expect(dialog.getByText(retired.vendor, { exact: true })).toHaveCount(0);
  const radio = dialog.getByRole('radio');
  await expect(radio).toHaveCount(1);
  await expect(radio).toHaveAttribute('aria-checked', 'true');
  await expect(radio).toContainText(receipt.transaction.note);
  await expect(radio).not.toContainText(retired.transaction.note);
  await expect(dialog.getByRole('button', { name: LINK })).toBeEnabled();
  return dialog;
}

async function readTransaction(api: APIRequestContext, id: string): Promise<OwnerTransaction> {
  const body = await getTransaction({ request: api, id });
  const tx = body.response as OwnerTransaction;
  expect(tx).toMatchObject({ id, currencyCode: 'IDR', transactionType: 'expense', transferNature: 'not_transfer' });
  return tx;
}

async function listAttachments(api: APIRequestContext, id: string) {
  const body = await apiGet({ request: api, path: `${TX}/${id}/attachments` });
  expect(Array.isArray(body.response)).toBe(true);
  return body.response as {
    id: string;
    transactionId: string;
    userId: number;
    filename: string;
    mimeType: string;
    size: number;
  }[];
}

function ledgerFields(tx: OwnerTransaction) {
  return {
    id: tx.id,
    userId: tx.userId,
    accountId: tx.accountId,
    categoryId: tx.categoryId,
    amount: tx.amount,
    refAmount: tx.refAmount,
    transactionType: tx.transactionType,
    currencyCode: tx.currencyCode,
    transferNature: tx.transferNature,
    note: tx.note,
    time: tx.time,
    externalReference: tx.externalReference,
  };
}

test.describe('Invoice dialog session ownership', () => {
  test.use({ viewport: { width: 1440, height: 900 }, serviceWorkers: 'block' });

  for (const lateA of ['success', 'failure'] as const) {
    test(`late A ${lateA} cannot replace B; only the current B attachment is committed`, async ({
      page,
      playwright,
      baseURL,
    }) => {
      test.setTimeout(120_000);
      const origin = disposableOrigin(baseURL);
      const creds = buildTestCredentials({ prefix: `invoice-session-${lateA}` });
      await signUpAndVerify({ creds });
      const api = await signInViaApi({ playwright, email: creds.email, password: creds.password });
      const attempts: Attempt[] = [];
      try {
        await completeOnboarding({ request: api, currencyCode: 'IDR' });
        const user = (await apiGet({ request: api, path: '/api/v1/user' })).response;
        expect(user.id).toEqual(expect.any(Number));
        expect(user.role).toEqual(expect.any(String));
        expect(user.role).not.toBe('demo');
        expect(user.entitlements.features).toEqual(expect.arrayContaining(['attachments', 'invoice_matching']));
        const time = new Date().toISOString();
        const seed = async (label: 'A' | 'B', amount: number): Promise<Receipt> => {
          const accountId = extractId(
            await createAccount({
              request: api,
              name: `Invoice ${label} Wallet`,
              currencyCode: 'IDR',
              initialBalance: 100_000,
            }),
          );
          const note = `Synthetic invoice target ${label}`;
          const id = extractId(await createTransaction({ request: api, accountId, amount, note, time }));
          const transaction = await readTransaction(api, id);
          expect(transaction).toMatchObject({
            userId: user.id,
            accountId,
            amount,
            refAmount: amount,
            note,
            externalReference: null,
          });
          return {
            filename: `receipt-${label}.pdf`,
            bytes: receiptPdf(`Synthetic receipt ${label} IDR ${amount}`),
            vendor: `Synthetic merchant ${label}`,
            number: `TEST-${label}-001`,
            transaction,
          };
        };
        const a = await seed('A', 12_500);
        const b = await seed('B', 23_000);
        expect(a.transaction.id).not.toBe(b.transaction.id);
        expect(a.transaction.accountId).not.toBe(b.transaction.accountId);
        expect(a.bytes.equals(b.bytes)).toBe(false);
        const aAttempt = deferredAttempt(a);
        const bAttempt = deferredAttempt(b);
        attempts.push(aAttempt, bAttempt);
        const retry = lateA === 'success' ? deferredAttempt(b) : undefined;
        if (retry) attempts.push(retry);
        const violations = await installRecognition(page, origin, attempts);
        const writes: { method: string; path: string; body: Buffer | null; filename?: string }[] = [];
        page.on('request', (request) => {
          const url = new URL(request.url());
          const method = request.method();
          if (
            (url.pathname === TX || url.pathname.startsWith(`${TX}/`)) &&
            url.pathname !== MATCH &&
            ['POST', 'PUT', 'PATCH', 'DELETE'].includes(method)
          ) {
            writes.push({
              method,
              path: url.pathname,
              body: request.postDataBuffer(),
              filename: request.headers()['x-filename'],
            });
          }
        });
        const assertUntouched = async () => {
          expect(writes).toEqual([]);
          expect(await listAttachments(api, a.transaction.id)).toEqual([]);
          expect(await listAttachments(api, b.transaction.id)).toEqual([]);
          expect(ledgerFields(await readTransaction(api, a.transaction.id))).toEqual(ledgerFields(a.transaction));
          expect(ledgerFields(await readTransaction(api, b.transaction.id))).toEqual(ledgerFields(b.transaction));
        };
        await assertUntouched();
        // Drain the initial feature read before using subsequent real refetches
        // as settlement evidence. The observer may mount during dashboard load.
        const initialFeatures = responseAt(page, origin, AI_STATUS, 'GET');
        await loginViaUI({ page, email: creds.email, password: creds.password });
        await expect(page).toHaveURL(/\/dashboard(?:[?#]|$)/);
        expect(new URL(page.url()).origin).toBe(origin);
        const first = await openInvoice(page);
        const features = await initialFeatures;
        expect(features.ok()).toBe(true);
        expect(await features.finished()).toBeNull();
        await submitReceipt(page, aAttempt, violations);
        // A has a recognition ACK and a live, deliberately held status read.
        await page.keyboard.press('Escape');
        await expect(first).toBeHidden();
        await openInvoice(page);
        await submitReceipt(page, bAttempt, violations);

        if (lateA === 'success') {
          await finishRecognition(page, origin, aAttempt, success(a));
          const current = page.getByRole('dialog', { name: INTAKE });
          await expectReading(page);
          await expect(page.getByRole('dialog', { name: RESULTS })).toHaveCount(0);
          expect(writes).toEqual([]);
          // The current failure must be visible and release intake for a real
          // same-file retry. A stale failure must not do either.
          await finishRecognition(page, origin, bAttempt, failure(B_ERROR));
          await expect(page.getByText(B_ERROR, { exact: true })).toBeVisible();
          await expect(current).toBeVisible();
          await expect(current.locator('[aria-live="polite"]').filter({ hasText: READING })).toHaveCount(0);
          await submitReceipt(page, retry!, violations);
          await finishRecognition(page, origin, retry!, success(b));
          await expect(page.getByText(B_ERROR, { exact: true })).toBeHidden();
        } else {
          await finishRecognition(page, origin, bAttempt, success(b));
          await expectPreview(page, b, a);
          await finishRecognition(page, origin, aAttempt, failure(A_ERROR));
          await expect(page.getByText(A_ERROR, { exact: true })).toHaveCount(0);
        }
        const preview = await expectPreview(page, b, a);
        await assertUntouched();
        await preview.getByRole('button', { name: LINK }).click();
        const confirm = page.getByRole('alertdialog', {
          name: /^(Link invoice to this transaction\?|Tautkan nota ke transaksi ini\?)$/,
        });
        await expect(confirm).toBeVisible();
        await expect(confirm.getByText(b.filename, { exact: true })).toBeVisible();
        await assertUntouched();

        const attachmentPath = `${TX}/${b.transaction.id}/attachments`;
        const updatePath = `${TX}/${b.transaction.id}`;
        const uploaded = responseAt(page, origin, attachmentPath, 'POST');
        const patched = responseAt(page, origin, updatePath, 'PUT');
        await confirm.getByRole('button', { name: LINK }).click();
        const response = await uploaded;
        expect(response.status()).toBe(201);
        const attachmentId = extractId(await response.json());
        expect((await patched).ok()).toBe(true);
        await expect(preview).toBeHidden();
        await expect(
          page.getByText(/^(Invoice linked to the transaction|Nota berhasil ditautkan ke transaksi)$/),
        ).toBeVisible();
        expect(writes.map(({ method, path }) => ({ method, path }))).toEqual([
          { method: 'POST', path: attachmentPath },
          { method: 'PUT', path: updatePath },
        ]);
        expect(writes[0]!.filename).toBe(encodeURIComponent(b.filename));
        if (writes[0]!.body?.length) expect(writes[0]!.body.equals(b.bytes)).toBe(true);
        expect(JSON.parse(writes[1]!.body!.toString('utf8'))).toMatchObject({ externalReference: b.number });
        expect(await listAttachments(api, a.transaction.id)).toEqual([]);
        const saved = await listAttachments(api, b.transaction.id);
        expect(saved).toHaveLength(1);
        expect(saved[0]).toMatchObject({
          id: attachmentId,
          transactionId: b.transaction.id,
          userId: user.id,
          filename: b.filename,
          mimeType: 'application/pdf',
          size: b.bytes.length,
        });
        const download = await api.get(`${origin}/api/v1/attachments/${attachmentId}/file`);
        expect(download.status()).toBe(200);
        expect(download.headers()['content-type']).toContain('application/pdf');
        expect((await download.body()).equals(b.bytes)).toBe(true);
        expect(ledgerFields(await readTransaction(api, a.transaction.id))).toEqual(ledgerFields(a.transaction));
        expect(ledgerFields(await readTransaction(api, b.transaction.id))).toEqual({
          ...ledgerFields(b.transaction),
          externalReference: b.number,
        });
        expect(violations).toEqual([]);
        expect(attempts.map(({ posts, polls }) => [posts, polls])).toEqual(attempts.map(() => [1, 1]));
        expect(writes).toHaveLength(2);
      } finally {
        // Release test-held responses on failure; never send them to recognition.
        for (const attempt of attempts) attempt.release(failure('Synthetic test cleanup'));
        await api.dispose();
      }
    });
  }
});
