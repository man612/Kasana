import { expect, test, type APIRequestContext, type Page } from '@playwright/test';

import {
  apiGet,
  apiPatch,
  completeOnboarding,
  createAccount,
  createAuthenticatedApiContext,
  createSubscription,
  extractId,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

const LIST = '/planned/recurring-payments';
const API = '/api/v1/subscriptions';
const ACCOUNT = 'B023 manual IDR account';
const AMOUNT = 12_500;

interface Period {
  id: string;
  status: string;
  transactionId: string | null;
}

const previewPath = (id: string) => `${API}/${id}/pay-preview`;
const payPath = (id: string, periodId: string) => `${API}/${id}/periods/${periodId}/pay`;
const payButton = (page: Page) => page.getByRole('button', { name: 'Mark paid', exact: true });
const paymentDialog = (page: Page) => page.getByRole('dialog', { name: 'Mark payment' });

async function readPeriods(api: APIRequestContext, id: string): Promise<Period[]> {
  const result = await apiGet({ request: api, path: `${API}/${id}` });
  return (result.response ?? result).periods;
}

async function seed(api: APIRequestContext, accountId: string, name: string, categoryId: string) {
  // A scheduled (not detection-only) subscription with an upcoming real period.
  const dueDate = new Date(Date.now() + 2 * 86_400_000).toISOString().slice(0, 10);
  const id = extractId(
    await createSubscription({
      request: api,
      payload: {
        name,
        frequency: 'monthly',
        type: 'subscription',
        transactionType: 'expense',
        expectedAmount: AMOUNT,
        expectedCurrencyCode: 'IDR',
        startDate: dueDate,
        dueDate,
        accountId,
        categoryId,
      },
    }),
  );
  const period = (await readPeriods(api, id)).find((item) => item.status === 'upcoming');
  expect(period).toBeDefined();
  return { id, name, periodId: period!.id };
}

async function openFromList(page: Page, subscription: { id: string; name: string }) {
  await page.getByRole('heading', { name: subscription.name, exact: true }).click();
  await expect(page).toHaveURL(new RegExp(`${LIST}/${subscription.id}$`));
  await expect(page.getByRole('heading', { name: subscription.name, exact: true, level: 1 })).toBeVisible();
  await expect(payButton(page)).toBeEnabled();
}

function observePayments(page: Page) {
  const posts: Array<{ path: string; body: unknown }> = [];
  page.on('request', (request) => {
    const path = new URL(request.url()).pathname;
    if (request.method() === 'POST' && /^\/api\/v1\/subscriptions\/[^/]+\/periods\/[^/]+\/pay$/.test(path)) {
      posts.push({ path, body: request.postDataJSON() });
    }
  });
  return posts;
}

test.describe('G2.1c subscription payment preview in the browser', () => {
  // Exercise the real desktop dialog keyboard behavior on the required disposable smoke stack.
  test.use({ viewport: { width: 1280, height: 900 }, timezoneId: 'Asia/Jakarta' });
  let api: APIRequestContext;
  let accountId: string;
  let categoryId: string;

  test.beforeEach(async ({ page, context, playwright }) => {
    api = await createAuthenticatedApiContext({
      playwright,
      ...buildTestCredentials({ prefix: 'b023-payment' }),
    });
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    accountId = extractId(
      await createAccount({
        request: api,
        name: ACCOUNT,
        currencyCode: 'IDR',
        initialBalance: 1_250_000,
        type: 'system',
      }),
    );
    const user = await apiGet({ request: api, path: '/api/v1/user' });
    categoryId = (user.response ?? user).defaultCategoryId;
    expect(categoryId).toBeTruthy();
    await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: 'en' } });
    await context.addCookies((await api.storageState()).cookies);
    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
  });

  test.afterEach(async () => api?.dispose());

  test('ignores a real preview released after SPA navigation and books the active period once', async ({ page }) => {
    const stale = await seed(api, accountId, 'B023 stale subscription', categoryId);
    const active = await seed(api, accountId, 'B023 active subscription', categoryId);
    const posts = observePayments(page);
    const gate = Promise.withResolvers<void>();
    const held = Promise.withResolvers<void>();
    let stalePreviewCount = 0;

    await page.route((url) => url.pathname === previewPath(stale.id), async (route) => {
      stalePreviewCount++;
      expect(route.request().method()).toBe('GET');
      expect(new URL(route.request().url()).searchParams.get('periodId')).toBe(stale.periodId);
      const response = await route.fetch();
      expect(response.ok()).toBe(true);
      const result = await response.json();
      expect((result.response ?? result).linkedPayments).toEqual([]);
      held.resolve();
      await gate.promise;
      await route.fulfill({ response });
    });

    try {
      await page.goto(LIST);
      await page.evaluate(() => {
        document.documentElement.dataset.b023Document = 'same-document';
      });
      await openFromList(page, stale);
      await payButton(page).click();
      await held.promise;
      await expect(payButton(page)).toBeDisabled();
      expect(posts).toEqual([]);

      // History traversal from a real router navigation, then another real row click.
      // The document marker detects a reload that could otherwise mask the race.
      await page.goBack();
      await expect(page).toHaveURL(new RegExp(`${LIST}$`));
      await openFromList(page, active);
      expect(await page.locator('html').getAttribute('data-b023-document')).toBe('same-document');

      const released = page.waitForResponse((response) => new URL(response.url()).pathname === previewPath(stale.id));
      gate.resolve();
      const response = await released;
      expect(response.ok()).toBe(true);
      expect(await response.finished()).toBeNull();
      await expect(paymentDialog(page)).toBeHidden();
      await expect(payButton(page)).toBeEnabled();

      const activePreview = page.waitForResponse(
        (response) => new URL(response.url()).pathname === previewPath(active.id),
      );
      const activePayment = page.waitForResponse(
        (response) =>
          response.request().method() === 'POST' &&
          new URL(response.url()).pathname === payPath(active.id, active.periodId),
      );
      await payButton(page).click();
      const preview = await activePreview;
      expect(preview.ok()).toBe(true);
      const result = await preview.json();
      expect((result.response ?? result).linkedPayments).toEqual([]);
      expect(new URL(preview.url()).searchParams.get('periodId')).toBe(active.periodId);
      expect((await activePayment).ok()).toBe(true);

      await expect
        .poll(async () => (await readPeriods(api, active.id)).find((p) => p.id === active.periodId)?.status)
        .toBe('paid');
      const activePeriod = (await readPeriods(api, active.id)).find((p) => p.id === active.periodId);
      const stalePeriod = (await readPeriods(api, stale.id)).find((p) => p.id === stale.periodId);
      expect(activePeriod?.transactionId).toBeTruthy();
      expect(stalePeriod).toMatchObject({ status: 'upcoming', transactionId: null });
      const tx = await apiGet({ request: api, path: `/api/v1/transactions?limit=50&accountIds=${accountId}` });
      const rows = tx.response ?? tx;
      expect(rows).toHaveLength(1);
      expect(rows[0]).toMatchObject({
        id: activePeriod!.transactionId,
        accountId,
        transactionType: 'expense',
      });
      expect(Number(rows[0].amount)).toBe(AMOUNT);
      await expect(paymentDialog(page)).toBeHidden();
      expect(stalePreviewCount).toBe(1);
      expect(posts).toEqual([
        { path: payPath(active.id, active.periodId), body: expect.objectContaining({ createTransaction: true }) },
      ]);
    } finally {
      gate.resolve();
    }
  });

  test('a current failed preview requires explicit confirmation and keeps keyboard dismissal usable', async ({ page }) => {
    const subscription = await seed(api, accountId, 'B023 fallback subscription', categoryId);
    const posts = observePayments(page);
    let failures = 0;
    await page.route((url) => url.pathname === previewPath(subscription.id), async (route) => {
      failures++;
      expect(route.request().method()).toBe('GET');
      expect(new URL(route.request().url()).searchParams.get('periodId')).toBe(subscription.periodId);
      // An HTTP failure of the read only; no mocked or suppressed payment write.
      await route.fulfill({ status: 422, json: {} });
    });

    await page.goto(LIST);
    await openFromList(page, subscription);
    const trigger = payButton(page);
    await trigger.focus();
    await expect(trigger).toBeFocused();
    await page.keyboard.press('Enter');

    const dialog = paymentDialog(page);
    await expect(dialog).toBeVisible();
    await expect(dialog.getByText(/Couldn't check for payments already recorded/)).toBeVisible();
    await expect(dialog.getByText(ACCOUNT, { exact: true })).toBeVisible();
    await expect(dialog.getByText('IDR', { exact: true })).toBeVisible();
    await expect(dialog.getByRole('spinbutton', { name: 'Amount' })).toHaveValue(String(AMOUNT));
    await expect(dialog.getByRole('button', { name: 'Confirm', exact: true })).toBeEnabled();
    await expect.poll(() => dialog.evaluate((element) => element.contains(document.activeElement))).toBe(true);
    await page.keyboard.press('Tab');
    await expect.poll(() => dialog.evaluate((element) => element.contains(document.activeElement))).toBe(true);
    expect(posts).toEqual([]);

    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(trigger).toBeEnabled();
    expect((await readPeriods(api, subscription.id)).find((p) => p.id === subscription.periodId)).toMatchObject({
      status: 'upcoming',
      transactionId: null,
    });
    expect(posts).toEqual([]);
    expect(failures).toBe(1);
  });
});

async function readEditorSnapshot(api: APIRequestContext, id: string) {
  const result = await apiGet({ request: api, path: `${API}/${id}` });
  const subscription = result.response ?? result;
  return {
    name: subscription.name,
    type: subscription.type,
    transactionType: subscription.transactionType,
    expectedAmount: subscription.expectedAmount,
    expectedCurrencyCode: subscription.expectedCurrencyCode,
    frequency: subscription.frequency,
    startDate: subscription.startDate,
    endDate: subscription.endDate,
    dueDate: subscription.dueDate,
    maxOccurrences: subscription.maxOccurrences,
    remindBefore: subscription.remindBefore,
    notifyEmail: subscription.notifyEmail,
    autoRecord: subscription.autoRecord,
    matchingRules: subscription.matchingRules,
    accountId: subscription.accountId,
    categoryId: subscription.categoryId,
    payeeId: subscription.payeeId,
    tagIds: subscription.tagIds,
    notes: subscription.notes,
    isActive: subscription.isActive,
    showInWidget: subscription.showInWidget,
    periods: subscription.periods,
  };
}

const editorCases = [
  {
    locale: 'en',
    viewport: { width: 1280, height: 900 },
    editors: [
      { trigger: 'Edit basics', title: 'Basics' },
      { trigger: 'Edit schedule', title: 'Schedule' },
      { trigger: 'Edit automation', title: 'Automation' },
      { trigger: 'Edit organization', title: 'Organize' },
    ],
    cancel: 'Cancel',
    compactViewport: { width: 900, height: 900 },
    compactActions: { trigger: 'More actions', pause: 'Pause', remove: 'Delete' },
  },
  {
    locale: 'id',
    viewport: { width: 390, height: 844 },
    editors: [
      { trigger: 'Sunting dasar', title: 'Dasar' },
      { trigger: 'Sunting jadwal', title: 'Jadwal' },
      { trigger: 'Sunting otomatisasi', title: 'Otomatisasi' },
      { trigger: 'Sunting pengelompokan', title: 'Atur' },
    ],
    cancel: 'Batal',
    compactViewport: { width: 390, height: 844 },
    compactActions: { trigger: 'Tindakan lainnya', pause: 'Jeda langganan', remove: 'Hapus langganan' },
  },
] as const;

test.describe('G2.1c subscription editor keyboard interaction', () => {
  test.use({ timezoneId: 'Asia/Jakarta' });

  for (const scenario of editorCases) {
    test.describe(scenario.locale, () => {
      test.use({
        viewport: scenario.viewport,
        hasTouch: scenario.locale === 'id',
        isMobile: scenario.locale === 'id',
      });

      test('opens and dismisses editors and compact actions without writes', async ({ page, context, playwright }) => {
        const api = await createAuthenticatedApiContext({
          playwright,
          ...buildTestCredentials({ prefix: 'g21c-editors' }),
        });
        try {
          await completeOnboarding({ request: api, currencyCode: 'IDR' });
          const accountId = extractId(
            await createAccount({
              request: api,
              name: ACCOUNT,
              currencyCode: 'IDR',
              initialBalance: 1_250_000,
              type: 'system',
            }),
          );
          const user = await apiGet({ request: api, path: '/api/v1/user' });
          const categoryId = (user.response ?? user).defaultCategoryId;
          expect(categoryId).toBeTruthy();
          await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: scenario.locale } });
          const subscription = await seed(api, accountId, 'G2.1c editor fixture', categoryId);
          const before = await readEditorSnapshot(api, subscription.id);
          const writes: string[] = [];
          page.on('request', (request) => {
            const path = new URL(request.url()).pathname;
            if (
              /^\/api\/v1\/(?:subscriptions|transactions)(?:\/|$)/.test(path) &&
              /^(POST|PUT|PATCH|DELETE)$/.test(request.method())
            ) {
              writes.push(`${request.method()} ${path}`);
            }
          });

          await context.addCookies((await api.storageState()).cookies);
          await page.addInitScript((locale) => localStorage.setItem('preferred-locale', locale), scenario.locale);
          await page.goto(`${LIST}/${subscription.id}`);
          await expect(page.getByRole('heading', { name: subscription.name, level: 1, exact: true })).toBeVisible();
          await expect
            .poll(() => page.evaluate(() => matchMedia('(hover: hover)').matches))
            .toBe(scenario.locale === 'en');
          await page.keyboard.press('Tab');

          for (const editor of scenario.editors) {
            const trigger = page.getByRole('button', { name: editor.trigger, exact: true });
            const dialog = page.getByRole('dialog', { name: editor.title, exact: true });
            await expect(trigger).toBeVisible();
            await expect(trigger).toHaveAttribute('type', 'button');
            await expect(trigger).toHaveAttribute('aria-haspopup', 'dialog');
            await expect(trigger.locator('svg')).toHaveAttribute('aria-hidden', 'true');
            await trigger.focus();
            await expect(trigger).toBeFocused();
            await expect.poll(() => trigger.evaluate((element) => element.matches(':focus-visible'))).toBe(true);

            // Cancel via a native keyboard activation, then reopen and dismiss with Escape.
            for (const [key, dismiss] of [
              ['Enter', 'Space'],
              ['Space', 'Escape'],
            ] as const) {
              await page.keyboard.press(key);
              await expect(dialog).toBeVisible();
              await expect
                .poll(() => dialog.evaluate((element) => element.contains(document.activeElement)))
                .toBe(true);
              const cancel = dialog.getByRole('button', { name: scenario.cancel, exact: true });
              await cancel.focus();
              await expect(cancel).toBeFocused();
              await page.keyboard.press(dismiss);
              await expect(dialog).toBeHidden();
              await expect(trigger).toBeFocused();
              expect(writes).toEqual([]);
            }
          }

          await page.setViewportSize(scenario.compactViewport);
          const labels = scenario.compactActions;
          const actions = page.getByRole('button', { name: labels.trigger, exact: true });
          const menu = page
            .getByRole('dialog')
            .filter({ has: page.getByRole('button', { name: labels.pause, exact: true }) });
          await expect(actions).toBeVisible();
          await expect(actions.locator('svg')).toHaveAttribute('aria-hidden', 'true');
          await actions.focus();
          for (const [key, action] of [
            ['Enter', labels.pause],
            ['Space', labels.remove],
          ] as const) {
            await expect(actions).toBeFocused();
            await page.keyboard.press(key);
            await expect(menu).toBeVisible();
            await expect.poll(() => menu.evaluate((element) => element.contains(document.activeElement))).toBe(true);
            const item = menu.getByRole('button', { name: action, exact: true });
            await item.focus();
            await expect(item).toBeFocused();
            // Dismiss without selecting Pause or Delete.
            await page.keyboard.press('Escape');
            await expect(menu).toBeHidden();
            await expect(actions).toBeFocused();
            await expect(actions).toHaveAttribute('aria-expanded', 'false');
          }

          expect(await readEditorSnapshot(api, subscription.id)).toEqual(before);
          expect(writes).toEqual([]);
        } finally {
          await api.dispose();
        }
      });
    });
  }
});
