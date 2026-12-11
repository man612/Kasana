import { expect, test, type APIRequestContext, type Locator, type Page } from '@playwright/test';

import {
  API_BASE_URL,
  BASE_URL,
  addUserCurrencies,
  apiGet,
  apiPut,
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
  refAmount: number | string;
  currencyCode: string;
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

for (const direction of ['expense', 'income'] as const) {
  test('G1.2/G5.2 cross-currency standalone edit and discard: ' + direction, async ({ page, playwright }) => {
    const credentials = buildTestCredentials({ prefix: 'tx-fx-edit' });
    await signUpAndVerify({ creds: credentials });
    const api = await signInViaApi({ playwright, email: credentials.email, password: credentials.password });
    const note = 'Standalone FX ' + direction;
    const foreignName = 'Synthetic USD wallet';
    const baseName = 'Synthetic IDR wallet';
    const delta = direction === 'expense' ? -100 : 100;

    try {
      await completeOnboarding({ request: api, currencyCode: 'IDR' });
      await addUserCurrencies({ request: api, currencyCode: 'USD' });
      // Owner-specific synthetic rate: no live market values or shared DB mutation.
      await apiPut({ request: api, path: '/api/v1/user/currency', data: { currencyCode: 'USD', liveRateUpdate: false } });
      await apiPut({
        request: api,
        path: '/api/v1/user/currency/rates',
        data: { pairs: [
          { baseCode: 'USD', quoteCode: 'IDR', rate: 4 },
          { baseCode: 'IDR', quoteCode: 'USD', rate: 0.25 },
        ] },
      });
      const sourceId = extractId(
        await createAccount({ request: api, name: foreignName, currencyCode: 'USD', initialBalance: 1000 }),
      );
      const targetId = extractId(
        await createAccount({ request: api, name: baseName, currencyCode: 'IDR', initialBalance: 5000 }),
      );
      const id = extractId(
        await createTransaction({ request: api, accountId: sourceId, amount: 100, transactionType: direction, note }),
      );
      const snapshot = async () => {
        const tx = await getTransaction({ request: api, id });
        const accounts = await apiGet({ request: api, path: '/api/v1/accounts' });
        const rows = accounts.response ?? accounts;
        const balance = (accountId: string) => {
          const account = rows.find((row: { id: string }) => row.id === accountId);
          expect(account).toBeTruthy();
          return [Number(account.currentBalance), Number(account.refCurrentBalance)];
        };
        const row = (tx.response ?? tx) as SavedTransaction;
        return {
          row: {
            id: row.id, accountId: row.accountId, currencyCode: row.currencyCode,
            amount: Number(row.amount), refAmount: Number(row.refAmount),
            transactionType: row.transactionType, note: row.note, transferNature: row.transferNature,
          },
          source: balance(sourceId),
          target: balance(targetId),
        };
      };
      const before = await snapshot();
      expect(before).toEqual({
        row: { id, accountId: sourceId, currencyCode: 'USD', amount: 100, refAmount: 400,
          transactionType: direction, note, transferNature: 'not_transfer' },
        source: [1000 + delta, 4000 + delta * 4],
        target: [5000, 5000],
      });

      await page.context().addCookies((await api.storageState()).cookies);
      await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
      const writes: unknown[] = [];
      page.on('request', (request) => {
        if (request.method() === 'PUT' && new URL(request.url()).pathname.endsWith('/transactions/' + id)) {
          writes.push(request.postDataJSON());
        }
      });

      const form = await openEdit(page, note);
      const trigger = form.getByTestId('transaction-account-section').locator('[data-test="account-select-trigger"]');
      const submit = form.getByRole('button', { name: /^(Sunting transaksi|Edit transaction)$/i });
      const discard = page.getByRole('alertdialog').filter({ hasText: /Tutup tanpa menyimpan|Close without saving/i });
      await expect(trigger).toContainText(foreignName);
      await expect(amountInput(form)).toHaveValue('100');
      await expect(form.getByTestId('transaction-amount-date-stack')).toContainText('USD');
      await pickAccount(page, trigger, new RegExp(baseName));
      await expect(trigger).toContainText(baseName);
      await expect(amountInput(form)).toHaveValue('100');
      await expect(submit).toBeEnabled();

      // Cancel the confirmation, retaining the entire dirty cross-currency draft.
      await page.keyboard.press('Escape');
      await expect(discard).toBeVisible();
      await discard.getByRole('button', { name: /^(Batal|Cancel)$/i }).click();
      await expect(discard).toBeHidden();
      await expect(trigger).toContainText(baseName);
      await expect(amountInput(form)).toHaveValue('100');
      expect(writes).toEqual([]);
      expect(await snapshot()).toEqual(before);

      const saved = page.waitForResponse((response) =>
        new URL(response.url()).pathname.endsWith('/transactions/' + id) && response.request().method() === 'PUT',
      );
      await submit.click();
      expect((await saved).ok()).toBe(true);
      await expect(form).toBeHidden();
      await expect(discard).toBeHidden();
      expect(writes).toHaveLength(1);
      expect(writes[0]).toMatchObject({ accountId: targetId, amount: 100 });
      const after = {
        row: { ...before.row, accountId: targetId, currencyCode: 'IDR', refAmount: 100 },
        source: [1000, 4000],
        target: [5000 + delta, 5000 + delta],
      };
      expect(await snapshot()).toEqual(after);
      expect(await readAccountTransactions(api, sourceId)).toHaveLength(0);
      expect(await readAccountTransactions(api, targetId)).toHaveLength(1);

      await page.reload({ waitUntil: 'domcontentloaded' });
      const row = page.locator('[data-transaction-row]').filter({ hasText: note });
      await expect(row).toBeVisible();
      await row.tap({ noWaitAfter: true });
      const details = page.getByTestId('transaction-read-view');
      await expect(details.getByText(baseName, { exact: true })).toBeVisible();
      await expect(details.locator('p.text-2xl')).toHaveText(/^(?:Rp|IDR)\s*100$/);
      await details.getByRole('button', { name: /^(Sunting|Edit)$/i }).tap({ noWaitAfter: true });
      await expect(form).toBeVisible();
      await expect(trigger).toContainText(baseName);
      await expect(amountInput(form)).toHaveValue('100');
      await expect(submit).toBeDisabled();
      await page.keyboard.press('Escape');
      await expect(form).toBeHidden();
      await expect(discard).toBeHidden();
      expect(writes).toHaveLength(1);
      expect(await snapshot()).toEqual(after);
    } finally {
      await api.dispose();
    }
  });
}


test('saves a grouped regular-account transfer as its original standalone expense', async ({ page, playwright }) => {
  // This fixture must never create accounts or transactions on a hosted instance.
  for (const url of [BASE_URL, API_BASE_URL]) {
    expect(['localhost', '127.0.0.1', '[::1]']).toContain(new URL(url).hostname);
  }
  const credentials = buildTestCredentials({ prefix: 'tx-transfer-revert' });
  await signUpAndVerify({ creds: credentials });
  const api = await signInViaApi({ playwright, email: credentials.email, password: credentials.password });
  const fromNote = 'Original outgoing transfer leg';
  const toNote = 'Original incoming transfer leg';
  const originalCategory = 'Original outgoing category';
  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    const fromId = extractId(
      await createAccount({ request: api, name: SOURCE, currencyCode: 'IDR', initialBalance: 100_000 }),
    );
    const toId = extractId(
      await createAccount({ request: api, name: TARGET, currencyCode: 'IDR', initialBalance: 20_000 }),
    );
    const fromCategoryId = extractId(await createCategory({ request: api, name: originalCategory, color: '#5b8f34' }));
    const toCategoryId = extractId(
      await createCategory({ request: api, name: 'Original incoming category', color: '#5b8f34' }),
    );
    const categoryId = extractId(await createCategory({ request: api, name: CATEGORY, color: '#5b8f34' }));
    const time = new Date().toISOString();
    const expenseId = extractId(
      await createTransaction({
        request: api,
        accountId: fromId,
        amount: AMOUNT,
        categoryId: fromCategoryId,
        note: fromNote,
        time,
      }),
    );
    const incomeId = extractId(
      await createTransaction({
        request: api,
        accountId: toId,
        amount: AMOUNT,
        transactionType: 'income',
        categoryId: toCategoryId,
        note: toNote,
        time,
      }),
    );
    await apiPut({ request: api, path: '/api/v1/transactions/link', data: { ids: [[expenseId, incomeId]] } });

    const readLeg = async (id: string) => {
      const body = await getTransaction({ request: api, id });
      const row = (body.response ?? body) as SavedTransaction;
      return {
        id: row.id,
        accountId: row.accountId,
        transactionType: row.transactionType,
        categoryId: row.categoryId,
        amount: Number(row.amount),
        refAmount: Number(row.refAmount),
        currencyCode: row.currencyCode,
        transferId: row.transferId,
        transferNature: row.transferNature,
        paymentType: row.paymentType,
        note: row.note,
      };
    };
    const readBalances = async () => {
      const body = await apiGet({ request: api, path: '/api/v1/accounts' });
      const accounts = body.response ?? body;
      return [fromId, toId].map((id) => {
        const account = accounts.find((row: { id: string }) => row.id === id);
        expect(account).toBeTruthy();
        return [Number(account.currentBalance), Number(account.refCurrentBalance)];
      });
    };
    const beforeExpense = await readLeg(expenseId);
    const beforeIncome = await readLeg(incomeId);
    expect(beforeExpense.transferId).toBeTruthy();
    const linked = { transferId: beforeExpense.transferId, transferNature: 'transfer_between_user_accounts' };
    expect(beforeExpense).toMatchObject({
      ...linked,
      id: expenseId,
      accountId: fromId,
      transactionType: 'expense',
      categoryId: fromCategoryId,
      amount: AMOUNT,
      refAmount: AMOUNT,
      currencyCode: 'IDR',
      note: fromNote,
    });
    expect(beforeIncome).toMatchObject({
      ...linked,
      id: incomeId,
      accountId: toId,
      transactionType: 'income',
      categoryId: toCategoryId,
      amount: AMOUNT,
      refAmount: AMOUNT,
      currencyCode: 'IDR',
      note: toNote,
    });
    const beforeBalances = await readBalances();
    expect(beforeBalances).toEqual([
      [100_000 - AMOUNT, 100_000 - AMOUNT],
      [20_000 + AMOUNT, 20_000 + AMOUNT],
    ]);

    await page.context().addCookies((await api.storageState()).cookies);
    await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
    const writes: { method: string; path: string; body: unknown }[] = [];
    page.on('request', (request) => {
      const path = new URL(request.url()).pathname;
      const method = request.method();
      if (/^\/api\/v1\/transactions(?:\/|$)/.test(path) && ['POST', 'PUT', 'PATCH', 'DELETE'].includes(method)) {
        writes.push({ method, path, body: request.postDataJSON() });
      }
    });
    const grouped = page.locator('[data-transaction-row]').filter({ hasText: SOURCE }).filter({ hasText: TARGET });
    await expect(grouped).toHaveCount(1);
    await grouped.tap({ noWaitAfter: true });
    await page
      .getByTestId('transaction-read-view')
      .getByRole('button', { name: /^(Sunting|Edit)$/i })
      .tap({ noWaitAfter: true });
    const form = editDialog(page);
    await expect(form).toBeVisible();
    await expect(typeButton(form, 'transfer')).toHaveAttribute('aria-pressed', 'true');
    await expect(typeButton(form, 'expense')).toBeEnabled();
    const account = form.getByTestId('transaction-account-section').locator('[data-test="account-select-trigger"]');
    await expect(account).toContainText(SOURCE);
    await expect(form.getByRole('button', { name: /^(Ke akun|To account)$/i })).toContainText(TARGET);
    await expect(amountInput(form)).toHaveValue('12.500');

    // The normalized primary leg is the expense. Changing type is a draft
    // operation; only saving it should unlink the pair through the edit API.
    await typeButton(form, 'expense').click();
    await expect(typeButton(form, 'expense')).toHaveAttribute('aria-pressed', 'true');
    await expect(account).toContainText(SOURCE);
    await expect(amountInput(form)).toHaveValue('12.500');
    await expect(form.getByRole('button', { name: /^(Pilih kategori|Select category)$/i })).toContainText(
      originalCategory,
    );
    await pickCategory(page, form);
    expect(writes).toEqual([]);
    expect(await readLeg(expenseId)).toEqual(beforeExpense);
    expect(await readLeg(incomeId)).toEqual(beforeIncome);
    expect(await readBalances()).toEqual(beforeBalances);

    const submit = form.getByRole('button', { name: /^(Sunting transaksi|Edit transaction)$/i });
    await expect(submit).toBeEnabled();
    const path = '/api/v1/transactions/' + expenseId;
    const [saved] = await Promise.all([
      page.waitForResponse(
        (response) => new URL(response.url()).pathname === path && response.request().method() === 'PUT',
      ),
      submit.click(),
    ]);
    expect(saved.ok()).toBe(true);
    await expect(form).toBeHidden();
    expect(writes).toHaveLength(1);
    expect(writes[0]).toMatchObject({
      method: 'PUT',
      path,
      body: {
        accountId: fromId,
        transactionType: 'expense',
        amount: AMOUNT,
        categoryId,
        transferNature: 'not_transfer',
      },
    });
    expect(writes[0]!.body).not.toHaveProperty('destinationAccountId');
    expect(writes[0]!.body).not.toHaveProperty('destinationTransactionId');
    expect(writes[0]!.body).not.toHaveProperty('destinationAmount');

    const standalone = { transferId: null, transferNature: 'not_transfer' };
    expect(await readLeg(expenseId)).toEqual({ ...beforeExpense, ...standalone, categoryId });
    expect(await readLeg(incomeId)).toEqual({ ...beforeIncome, ...standalone });
    expect(await readBalances()).toEqual(beforeBalances);
    expect((await readAccountTransactions(api, fromId)).map((row) => row.id)).toEqual([expenseId]);
    expect((await readAccountTransactions(api, toId)).map((row) => row.id)).toEqual([incomeId]);
  } finally {
    await api.dispose();
  }
});

test('saves only metadata for a verified transfer and sends no write if the pair can no longer be verified', async ({
  page,
  playwright,
}) => {
  for (const url of [BASE_URL, API_BASE_URL]) {
    expect(['localhost', '127.0.0.1', '[::1]']).toContain(new URL(url).hostname);
  }
  const credentials = buildTestCredentials({ prefix: 'tx-transfer-metadata' });
  await signUpAndVerify({ creds: credentials });
  const api = await signInViaApi({ playwright, email: credentials.email, password: credentials.password });
  const sourceName = 'Metadata transfer source';
  const targetName = 'Metadata transfer target';
  const original = 'Synthetic transfer metadata original';
  const savedNote = 'Synthetic transfer metadata saved';
  const unsavedNote = 'Synthetic transfer metadata remains in draft';
  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    const sourceId = extractId(
      await createAccount({ request: api, name: sourceName, currencyCode: 'IDR', initialBalance: 100_000 }),
    );
    const targetId = extractId(
      await createAccount({ request: api, name: targetName, currencyCode: 'IDR', initialBalance: 20_000 }),
    );
    const categoryId = extractId(
      await createCategory({ request: api, name: 'Synthetic transfer metadata category', color: '#5b8f34' }),
    );
    const time = new Date().toISOString();
    const source = extractId(
      await createTransaction({ request: api, accountId: sourceId, amount: AMOUNT, categoryId, note: original, time }),
    );
    const target = extractId(
      await createTransaction({
        request: api,
        accountId: targetId,
        amount: AMOUNT,
        categoryId,
        transactionType: 'income',
        note: original,
        time,
      }),
    );
    await apiPut({ request: api, path: '/api/v1/transactions/link', data: { ids: [[source, target]] } });

    const read = async (id: string) => {
      const body = await getTransaction({ request: api, id });
      const row = (body.response ?? body) as SavedTransaction & { refCurrencyCode: string; time: string };
      return {
        id: row.id,
        accountId: row.accountId,
        amount: Number(row.amount),
        refAmount: Number(row.refAmount),
        currencyCode: row.currencyCode,
        refCurrencyCode: row.refCurrencyCode,
        transferId: row.transferId,
        transferNature: row.transferNature,
        time: row.time,
        paymentType: row.paymentType,
        categoryId: row.categoryId,
        transactionType: row.transactionType,
        note: row.note,
      };
    };
    const balances = async () => {
      const body = await apiGet({ request: api, path: '/api/v1/accounts' });
      return [sourceId, targetId].map((id) => {
        const row = (body.response ?? body).find((account: { id: string }) => account.id === id);
        expect(row).toBeTruthy();
        return [Number(row.currentBalance), Number(row.refCurrentBalance)];
      });
    };
    const beforeSource = await read(source);
    const beforeTarget = await read(target);
    const beforeBalances = await balances();
    expect(beforeSource).toMatchObject({ amount: AMOUNT, refAmount: AMOUNT, refCurrencyCode: 'IDR', note: original });
    expect(beforeTarget).toMatchObject({ amount: AMOUNT, refAmount: AMOUNT, refCurrencyCode: 'IDR', note: original });
    expect(beforeSource.transferId).toBeTruthy();
    expect(beforeTarget.transferId).toBe(beforeSource.transferId);
    expect(beforeBalances).toEqual([
      [100_000 - AMOUNT, 100_000 - AMOUNT],
      [20_000 + AMOUNT, 20_000 + AMOUNT],
    ]);

    await page.context().addCookies((await api.storageState()).cookies);
    await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
    const writes: { method: string; path: string; body: Record<string, unknown> }[] = [];
    page.on('request', (request) => {
      const path = new URL(request.url()).pathname;
      if (path.startsWith('/api/v1/transactions') && ['POST', 'PUT', 'PATCH', 'DELETE'].includes(request.method())) {
        writes.push({ method: request.method(), path, body: request.postDataJSON() });
      }
    });
    const openPair = async () => {
      const row = page
        .locator('[data-transaction-row]')
        .filter({ hasText: sourceName })
        .filter({ hasText: targetName });
      await expect(row).toHaveCount(1);
      await row.tap({ noWaitAfter: true });
      await page
        .getByTestId('transaction-read-view')
        .getByRole('button', { name: /^(Sunting|Edit)$/i })
        .tap({ noWaitAfter: true });
      const form = editDialog(page);
      await expect(typeButton(form, 'transfer')).toHaveAttribute('aria-pressed', 'true');
      await expect(form.getByRole('button', { name: /^(Ke akun|To account)$/i })).toContainText(targetName);
      return form;
    };
    const submit = (form: Locator) => form.getByRole('button', { name: /^(Sunting transaksi|Edit transaction)$/i });
    const note = (form: Locator) => form.getByRole('textbox', { name: /^(Catatan|Note)$/i });
    const form = await openPair();
    await note(form).fill(savedNote);
    await expect(submit(form)).toBeEnabled();
    const path = '/api/v1/transactions/' + source;
    const [accepted] = await Promise.all([
      page.waitForResponse((res) => res.request().method() === 'PUT' && new URL(res.url()).pathname === path),
      submit(form).click(),
    ]);
    expect(accepted.ok()).toBe(true);
    await expect(form).toBeHidden();
    expect(writes).toHaveLength(1);
    expect(writes[0]).toMatchObject({ method: 'PUT', path, body: { note: savedNote } });
    expect(
      Object.keys(writes[0]!.body).every((key) =>
        ['note', 'externalUrl', 'externalReference', 'location'].includes(key),
      ),
    ).toBe(true);
    expect(await read(source)).toEqual({ ...beforeSource, note: savedNote });
    expect(await read(target)).toEqual({ ...beforeTarget, note: savedNote });
    expect(await balances()).toEqual(beforeBalances);

    await page.reload({ waitUntil: 'domcontentloaded' });
    const reopened = await openPair();
    await expect(note(reopened)).toHaveValue(savedNote);
    await note(reopened).fill(unsavedNote);
    // Only intercept the read issued during Save, after the normal full pair
    // already populated the real editor. The persisted rows remain untouched.
    const readPath = '/api/v1/transactions/transfer/' + beforeSource.transferId;
    await page.route(
      (url) => url.pathname === readPath,
      (route) => route.fulfill({ status: 503, json: { status: 'error' } }),
      { times: 1 },
    );
    await submit(reopened).click();
    await expect(page.getByText(/Transfer tidak dapat diverifikasi|The transfer could not be verified/i)).toBeVisible();
    await expect(reopened).toBeVisible();
    await expect(note(reopened)).toHaveValue(unsavedNote);
    expect(writes).toHaveLength(1);
    expect(await read(source)).toEqual({ ...beforeSource, note: savedNote });
    expect(await read(target)).toEqual({ ...beforeTarget, note: savedNote });
    expect(await balances()).toEqual(beforeBalances);
  } finally {
    await api.dispose();
  }
});
