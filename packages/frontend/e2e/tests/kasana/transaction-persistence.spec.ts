import { expect, test, type APIRequestContext, type Locator, type Page } from '@playwright/test';

import {
  apiGet,
  completeOnboarding,
  createAccount,
  createCategory,
  createTransaction,
  extractId,
  getTransaction,
  signInViaApi,
} from '../../helpers/api-client';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

test.use({ viewport: { width: 360, height: 780 }, hasTouch: true });

const SOURCE = 'Persistence source';
const TARGET = 'Persistence target';
const CATEGORY = 'Persistence category';
const AMOUNT = 12_500;

interface SavedTransaction {
  id: string;
  amount: number | string;
  transactionType: 'expense' | 'income';
  accountId: string;
  categoryId: string | null;
  transferNature: string;
  transferId: string | null;
  paymentType: string | null;
  note: string | null;
}

const editDialog = (page: Page) =>
  page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
const amountInput = (form: Locator) =>
  form.getByTestId('transaction-amount-date-stack').locator('input[inputmode="decimal"]');
const typeButton = (form: Locator, kind: 'expense' | 'income' | 'transfer') =>
  form.getByTestId('transaction-type-switcher').getByRole('button', {
    name: { expense: /Pengeluaran|Expense/i, income: /Pemasukan|Income/i, transfer: /Transfer/i }[kind],
  });

async function readAccountTransactions(api: APIRequestContext, accountId: string): Promise<SavedTransaction[]> {
  const result = await apiGet({ request: api, path: '/api/v1/transactions?limit=50&accountIds=' + accountId });
  return result.response ?? result;
}

async function pickAccount(page: Page, trigger: Locator, name: string | RegExp) {
  await trigger.click();
  const picker = page.locator('[data-test="account-select-dialog"]');
  await expect(picker).toBeVisible();
  await picker.getByRole('button', { name }).click();
  await expect(picker).toBeHidden();
}

async function pickCategory(page: Page, form: Locator) {
  await form.getByRole('button', { name: /^(Pilih kategori|Select category)$/i }).click();
  await page
    .getByRole('textbox', { name: /Cari kategori|Search category/i })
    .or(page.getByRole('searchbox', { name: /Cari kategori|Search category/i }))
    .fill(CATEGORY);
  // The tree/search mode changes row keys to refresh Reka item attributes.
  // Wait for the old node to leave instead of choosing an arbitrary duplicate.
  const option = page.getByRole('option', { name: CATEGORY, exact: true });
  await expect(option).toHaveCount(1);
  await option.click();
  await expect(form.getByRole('button', { name: /^(Pilih kategori|Select category)$/i })).toContainText(CATEGORY);
}

async function pickCash(page: Page, form: Locator) {
  await form.getByTestId('payment-method-dialog-trigger').click();
  const picker = page.getByTestId('payment-method-dialog');
  await picker.getByRole('button', { name: /^(Tunai|Cash)$/i }).click();
  await expect(picker).toBeHidden();
}

async function openEdit(page: Page, note: string) {
  await page.locator('[data-transaction-row]').filter({ hasText: note }).tap({ noWaitAfter: true });
  const details = page.getByTestId('transaction-read-view');
  await expect(details.getByText(note, { exact: true })).toBeVisible();
  await details.getByRole('button', { name: /^(Sunting|Edit)$/i }).tap({ noWaitAfter: true });
  const form = editDialog(page);
  await expect(form).toBeVisible();
  return form;
}

for (const scenario of [
  { kind: 'expense', direction: 'expense', nature: 'not_transfer' },
  { kind: 'income', direction: 'income', nature: 'not_transfer' },
  { kind: 'transfer', direction: 'expense', nature: 'transfer_between_user_accounts' },
  { kind: 'transfer', direction: 'expense', nature: 'transfer_out_wallet' },
] as const) {
  test(
    'persists a new ' + scenario.direction + ' / ' + scenario.nature + ' from the actual mobile form',
    async ({ page, playwright }) => {
      const credentials = buildTestCredentials({ prefix: 'tx-persistence' });
      await signUpAndVerify({ creds: credentials });
      const api = await signInViaApi({ playwright, email: credentials.email, password: credentials.password });
      const note = 'Created through mobile form';
      try {
        await completeOnboarding({ request: api, currencyCode: 'IDR' });
        const sourceId = extractId(
          await createAccount({ request: api, name: SOURCE, currencyCode: 'IDR', initialBalance: 100_000 }),
        );
        const targetId = extractId(
          await createAccount({ request: api, name: TARGET, currencyCode: 'IDR', initialBalance: 0 }),
        );
        const categoryId = extractId(await createCategory({ request: api, name: CATEGORY, color: '#5b8f34' }));
        await page.context().addCookies((await api.storageState()).cookies);
        await page.goto('/dashboard', { waitUntil: 'domcontentloaded' });
        await page
          .locator('.shadow-header')
          .getByRole('button', { name: /^(Tambah|Add|Transaksi Baru|New transaction)$/i })
          .first()
          .click();
        const form = editDialog(page);
        await expect(form).toBeVisible();
        await typeButton(form, scenario.kind).click();
        await expect(typeButton(form, scenario.kind)).toHaveAttribute('aria-pressed', 'true');
        await pickAccount(
          page,
          form.getByTestId('transaction-account-section').locator('[data-test="account-select-trigger"]'),
          new RegExp(SOURCE),
        );
        if (scenario.kind === 'transfer') {
          // The destination has its own label, independent of the account's current name.
          await pickAccount(
            page,
            form.getByRole('button', { name: /^(Ke akun|To account)$/i }),
            scenario.nature === 'transfer_out_wallet' ? /Di Luar Dompet|Out of wallet/i : new RegExp(TARGET),
          );
        } else {
          await pickCategory(page, form);
          await pickCash(page, form);
        }
        await amountInput(form).fill(String(AMOUNT));
        await form.getByRole('textbox', { name: /^(Catatan|Note)$/i }).fill(note);
        const saved = page.waitForResponse(
          (response) =>
            new URL(response.url()).pathname.endsWith('/transactions') && response.request().method() === 'POST',
        );
        await form.getByRole('button', { name: /^(Buat transaksi|Create transaction)$/i }).click();
        expect((await saved).ok()).toBe(true);
        await expect(form).toBeHidden();

        const sourceRows = await readAccountTransactions(api, sourceId);
        const source = sourceRows.find((row) => row.note === note);
        expect(source).toMatchObject({
          accountId: sourceId,
          transactionType: scenario.direction,
          transferNature: scenario.nature,
        });
        expect(Number(source!.amount)).toBe(AMOUNT);
        if (scenario.kind !== 'transfer') {
          expect(source).toMatchObject({ categoryId, paymentType: 'cash', transferId: null });
        }
        const targetRows = await readAccountTransactions(api, targetId);
        if (scenario.nature === 'transfer_between_user_accounts') {
          expect(source!.transferId).toBeTruthy();
          expect(targetRows).toHaveLength(1);
          expect(targetRows[0]).toMatchObject({
            accountId: targetId,
            transactionType: 'income',
            transferId: source!.transferId,
            transferNature: scenario.nature,
          });
          expect(Number(targetRows[0]!.amount)).toBe(AMOUNT);
          expect(targetRows[0]!.id).not.toBe(source!.id);
        } else {
          expect(targetRows).toHaveLength(0);
        }
      } finally {
        await api.dispose();
      }
    },
  );
}

for (const initial of ['expense', 'income'] as const) {
  test(
    'edits an existing ' + initial + ' into the opposite direction and persists the changed amount and category',
    async ({ page, playwright }) => {
      const credentials = buildTestCredentials({ prefix: 'tx-direction' });
      await signUpAndVerify({ creds: credentials });
      const api = await signInViaApi({ playwright, email: credentials.email, password: credentials.password });
      const note = 'Original direction fixture';
      const next = initial === 'expense' ? 'income' : 'expense';
      try {
        await completeOnboarding({ request: api, currencyCode: 'IDR' });
        const accountId = extractId(
          await createAccount({ request: api, name: SOURCE, currencyCode: 'IDR', initialBalance: 100_000 }),
        );
        const categoryId = extractId(await createCategory({ request: api, name: CATEGORY, color: '#5b8f34' }));
        const id = extractId(
          await createTransaction({ request: api, accountId, amount: 1000, transactionType: initial, note }),
        );
        await page.context().addCookies((await api.storageState()).cookies);
        await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
        const form = await openEdit(page, note);
        await expect(typeButton(form, initial)).toHaveAttribute('aria-pressed', 'true');
        await expect(amountInput(form)).toHaveValue('1.000');
        await typeButton(form, next).click();
        await expect(typeButton(form, next)).toHaveAttribute('aria-pressed', 'true');
        await amountInput(form).fill(String(AMOUNT));
        await pickCategory(page, form);
        await pickCash(page, form);
        const saved = page.waitForResponse(
          (response) =>
            new URL(response.url()).pathname.endsWith('/transactions/' + id) && response.request().method() === 'PUT',
        );
        await form.getByRole('button', { name: /^(Sunting transaksi|Edit transaction)$/i }).click();
        expect((await saved).ok()).toBe(true);
        await expect(form).toBeHidden();
        const body = await getTransaction({ request: api, id });
        const persisted = (body.response ?? body) as SavedTransaction;
        expect(persisted).toMatchObject({
          id,
          accountId,
          categoryId,
          transactionType: next,
          paymentType: 'cash',
          transferNature: 'not_transfer',
        });
        expect(Number(persisted.amount)).toBe(AMOUNT);
        expect(await readAccountTransactions(api, accountId)).toHaveLength(1);
      } finally {
        await api.dispose();
      }
    },
  );
}

// Use two already-persisted records, not a mocked link callback. Each case
// exercises the actual candidate picker, selected state, and persisted unlink.
for (const initial of ['expense', 'income'] as const) {
  test(
    'links from an existing ' + initial + ' and unlinks without changing the original amounts',
    async ({ page, playwright }) => {
      const credentials = buildTestCredentials({ prefix: 'tx-link-persistence' });
      await signUpAndVerify({ creds: credentials });
      const api = await signInViaApi({ playwright, email: credentials.email, password: credentials.password });
      const fromNote = 'Outgoing link fixture';
      const toNote = 'Incoming link fixture';
      try {
        await completeOnboarding({ request: api, currencyCode: 'IDR' });
        const fromId = extractId(
          await createAccount({ request: api, name: SOURCE, currencyCode: 'IDR', initialBalance: 100_000 }),
        );
        const toId = extractId(
          await createAccount({ request: api, name: TARGET, currencyCode: 'IDR', initialBalance: 0 }),
        );
        const time = new Date().toISOString();
        const expenseId = extractId(
          await createTransaction({ request: api, accountId: fromId, amount: AMOUNT, note: fromNote, time }),
        );
        const incomeId = extractId(
          await createTransaction({
            request: api,
            accountId: toId,
            amount: AMOUNT,
            transactionType: 'income',
            note: toNote,
            time,
          }),
        );
        await page.context().addCookies((await api.storageState()).cookies);
        await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
        const initialId = initial === 'expense' ? expenseId : incomeId;
        const oppositeId = initial === 'expense' ? incomeId : expenseId;
        const candidateNote = initial === 'expense' ? toNote : fromNote;
        const form = await openEdit(page, initial === 'expense' ? fromNote : toNote);
        await typeButton(form, 'transfer').click();
        const link = form.getByRole('button', { name: /^(Tautkan transaksi yang ada|Link the other side)$/i });
        const unlink = form.getByRole('button', { name: /^(Lepas tautan transaksi|Unlink transactions)$/i });
        await expect(unlink).toHaveCount(0);
        await link.click();
        const picker = page.getByRole('dialog', {
          name: /Tautkan transaksi yang ada|Find the other side of this transfer/i,
        });
        await expect(picker).toBeVisible();
        await picker.locator('[data-transaction-row]').filter({ hasText: candidateNote }).click();
        await expect(picker).toBeHidden();
        await expect(form.getByText(candidateNote, { exact: true })).toBeVisible();
        await expect(link).toHaveCount(0);
        await expect(unlink).toHaveCount(0);

        const submit = form.getByRole('button', { name: /^(Sunting transaksi|Edit transaction)$/i });
        await expect(submit).toBeEnabled();
        const linking = page.waitForResponse(
          (response) =>
            new URL(response.url()).pathname.endsWith('/transactions/link') && response.request().method() === 'PUT',
        );
        await form.getByRole('button', { name: /^(Sunting transaksi|Edit transaction)$/i }).click();
        const linked = await linking;
        expect(linked.ok()).toBe(true);
        expect(linked.request().postDataJSON()).toMatchObject({ ids: [[initialId, oppositeId]] });
        await expect(form).toBeHidden();

        const get = async (id: string): Promise<SavedTransaction> => {
          const body = await getTransaction({ request: api, id });
          return body.response ?? body;
        };
        const expense = await get(expenseId);
        const income = await get(incomeId);
        expect(expense.transferId).toBeTruthy();
        expect(income.transferId).toBe(expense.transferId);
        for (const row of [expense, income]) {
          expect(row.transferNature).toBe('transfer_between_user_accounts');
          expect(Number(row.amount)).toBe(AMOUNT);
        }
        // The grouped row represents the pair, so reopen by its account names,
        // rather than assuming that the selected income leg's note is displayed.
        await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
        await page
          .locator('[data-transaction-row]')
          .filter({ hasText: SOURCE })
          .filter({ hasText: TARGET })
          .tap({ noWaitAfter: true });
        await page
          .getByTestId('transaction-read-view')
          .getByRole('button', { name: /^(Sunting|Edit)$/i })
          .tap({ noWaitAfter: true });
        await expect(unlink).toBeVisible();
        await expect(link).toHaveCount(0);
        const unlinking = page.waitForResponse(
          (response) =>
            new URL(response.url()).pathname.endsWith('/transactions/unlink') && response.request().method() === 'PUT',
        );
        await unlink.click();
        const unlinked = await unlinking;
        expect(unlinked.ok()).toBe(true);
        expect(unlinked.request().postDataJSON()).toMatchObject({ transferIds: [expense.transferId] });
        await expect(form).toBeHidden();
        const afterExpense = await get(expenseId);
        const afterIncome = await get(incomeId);
        expect(afterExpense).toMatchObject({
          id: expenseId,
          accountId: fromId,
          transactionType: 'expense',
          transferId: null,
          transferNature: 'not_transfer',
        });
        expect(afterIncome).toMatchObject({
          id: incomeId,
          accountId: toId,
          transactionType: 'income',
          transferId: null,
          transferNature: 'not_transfer',
        });
        expect(Number(afterExpense.amount)).toBe(AMOUNT);
        expect(Number(afterIncome.amount)).toBe(AMOUNT);
      } finally {
        await api.dispose();
      }
    },
  );
}
