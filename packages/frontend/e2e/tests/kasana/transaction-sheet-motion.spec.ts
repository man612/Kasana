import { expect, test, type APIRequestContext } from '@playwright/test';
import { id } from 'date-fns/locale';

import { apiPatch, completeOnboarding, createAccount, createAuthenticatedApiContext } from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

// Browser timezone is Asia/Jakarta; use UTC getters on a +07:00 shifted
// instant so the independent expected label does not depend on runner TZ.
const wib = (timestamp: number) => new Date(timestamp + 7 * 60 * 60 * 1000);
const twoDigits = (value: number) => String(value).padStart(2, '0');
const wibTime = (timestamp: number) => {
  const date = wib(timestamp);
  return [date.getUTCHours(), date.getUTCMinutes(), date.getUTCSeconds()].map(twoDigits).join(':');
};
const monthName = (date: Date, width: 'wide' | 'abbreviated') =>
  id.localize.month(date.getUTCMonth() as Parameters<typeof id.localize.month>[0], { width });
const wibLabel = (timestamp: number) => {
  const date = wib(timestamp);
  return `${date.getUTCDate()} ${monthName(date, 'abbreviated')} ${date.getUTCFullYear()} · ${wibTime(timestamp)} WIB`;
};

test.describe('Lajur. transaction sheet and calendar on mobile', () => {
  test.use({ viewport: { width: 320, height: 568 }, timezoneId: 'Asia/Jakarta', isMobile: true, hasTouch: true });
  let api: APIRequestContext;

  test.beforeAll(async ({ playwright }) => {
    api = await createAuthenticatedApiContext({ playwright, ...buildTestCredentials({ prefix: 'lajur-sheet' }) });
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    await createAccount({ request: api, name: 'Dompet uji', currencyCode: 'IDR', initialBalance: 100_000 });
    await createAccount({ request: api, name: 'Tabungan uji', currencyCode: 'IDR', initialBalance: 50_000 });
    await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: 'id' } });
  });

  test.beforeEach(async ({ context }) => {
    await context.addCookies((await api.storageState()).cookies);
    await context.addInitScript(() => localStorage.setItem('preferred-locale', 'id'));
  });

  test.afterAll(async () => api?.dispose());

  test('keeps future-date help in the account section and the footer visible during changes', async ({ page }) => {
    await page.goto('/dashboard');
    await page.locator('.shadow-header').getByRole('button', { name: 'Tambah', exact: true }).first().tap();
    const typePicker = page.getByTestId('transaction-type-switcher');
    const sheet = page.getByRole('dialog').filter({ has: typePicker });
    const account = sheet.getByTestId('transaction-account-section');
    const help = account.getByTestId('transaction-account-planned-help');
    const planned = account.getByRole('switch');
    const category = sheet.getByText('Kategori', { exact: true }).first();
    await expect(planned).toBeVisible();
    await planned.tap();
    await expect(planned).toBeChecked();
    await expect(help).toContainText(/Tanggal mendatang/i);

    await expect
      .poll(async () => {
        const bounds = await help.boundingBox();
        const next = await category.boundingBox();
        return bounds && next ? next.y - bounds.y - bounds.height : -1;
      })
      .toBeGreaterThanOrEqual(4);
    await planned.tap();
    await expect(planned).not.toBeChecked();
    await expect(help.locator('xpath=../..')).toHaveAttribute('inert', '');

    // Rapid mode changes must only animate in-flow rows. The outer sheet keeps
    // its intrinsic height and its capped body leaves the footer reachable.
    const motion = await sheet.evaluate(async (element) => {
      const picker = element.querySelector('[data-testid="transaction-type-switcher"]')!;
      const transfers = [...picker.querySelectorAll('button')];
      const footer = [...element.querySelectorAll('button')].find((button) => button.textContent?.trim() === 'Buat')!;
      const frames: { heightAnimation: boolean; footerBottom: number; viewportBottom: number }[] = [];
      for (let frame = 0; frame < 24; frame++) {
        await new Promise(requestAnimationFrame);
        if (frame === 0) transfers[2]!.click();
        if (frame === 4) transfers[1]!.click();
        if (frame === 8) transfers[0]!.click();
        frames.push({
          heightAnimation: element
            .getAnimations()
            .some(
              (animation) =>
                animation.effect instanceof KeyframeEffect &&
                animation.effect.getKeyframes().some((keyframe) => 'height' in keyframe),
            ),
          footerBottom: footer.getBoundingClientRect().bottom,
          viewportBottom: window.innerHeight,
        });
      }
      return frames;
    });
    expect(motion.every((frame) => !frame.heightAnimation)).toBe(true);
    expect(motion.every((frame) => frame.footerBottom <= frame.viewportBottom + 1)).toBe(true);
    await expect(typePicker.getByText('Pengeluaran', { exact: true })).toHaveAttribute('aria-pressed', 'true');
    await expect(category).toBeVisible();
  });

  test('animates the year and month selections, saves month navigation separately, and opens the native time picker', async ({
    page,
  }) => {
    await page.addInitScript(() => {
      HTMLInputElement.prototype.showPicker = function () {
        this.dataset.pickerOpened = 'true';
        this.value = '17:45';
        this.dispatchEvent(new Event('input', { bubbles: true }));
      };
    });
    await page.clock.install({ time: new Date('2026-11-23T05:11:00.000Z') });
    await page.goto('/dashboard');
    await page.locator('.shadow-header').getByRole('button', { name: 'Tambah', exact: true }).first().tap();
    const sheet = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
    const dateTrigger = sheet.getByTestId('date-field-calendar-trigger');
    await dateTrigger.tap();
    const date = page.getByTestId('transaction-date-dialog');
    await expect(date).toBeVisible();
    const monthTrigger = date.getByTestId('calendar-month-trigger');
    await monthTrigger.tap();
    const picker = page.getByTestId('calendar-month-picker');
    const save = picker.getByRole('button', { name: 'Simpan', exact: true });
    await expect(save).toBeDisabled();
    await picker.getByRole('button', { name: 'Tahun', exact: true }).tap();
    const yearGrid = picker.getByTestId('calendar-year-grid');
    await expect(yearGrid.getByRole('button', { name: '2026', exact: true })).toHaveAttribute('aria-pressed', 'true');
    await yearGrid.getByRole('button', { name: '2025', exact: true }).tap();
    const selectedYear = yearGrid.getByRole('button', { name: '2025', exact: true });
    await expect(selectedYear).toHaveAttribute('aria-pressed', 'true');
    await expect
      .poll(async () => {
        const indicator = await yearGrid.locator('.calendar-picker-indicator').boundingBox();
        const option = await selectedYear.boundingBox();
        return indicator && option ? Math.abs(indicator.x - option.x) + Math.abs(indicator.y - option.y) : Infinity;
      })
      .toBeLessThanOrEqual(1);
    await expect(save).toBeEnabled();
    await yearGrid.getByRole('button', { name: '2026', exact: true }).tap();
    await expect(save).toBeDisabled();

    const months = picker.getByTestId('calendar-month-grid');
    await months.getByRole('button', { name: 'Februari', exact: true }).tap();
    await expect(months.getByRole('button', { name: 'Februari', exact: true })).toHaveAttribute('aria-pressed', 'true');
    await expect(save).toBeEnabled();
    await save.tap();
    await expect(picker).toBeHidden();
    await expect(monthTrigger).toContainText('Februari 2026');
    await expect(date.getByTestId('date-dialog-save')).toBeDisabled();

    const time = date.getByTestId('date-dialog-time-input');
    await expect(time).toHaveText('12:11');
    await expect(time.locator('svg')).toHaveCount(0);
    await time.tap();
    await expect(date.locator('input[type="time"]')).toHaveAttribute('data-picker-opened', 'true');
    await expect(time).toHaveText('17:45');
    await expect(date.getByText('Jam (WIB)')).toBeVisible();
    await date.getByTestId('date-dialog-save').tap();
    await expect(dateTrigger).toContainText('17:45:00');
  });

  test('falls back to native text entry after a rejected time picker and preserves only the confirmed draft', async ({
    page,
  }) => {
    await page.addInitScript(() => {
      // Emulate one embedded-browser failure, not a physical Safari/OS keyboard.
      HTMLInputElement.prototype.showPicker = function () {
        const html = document.documentElement;
        html.dataset.testShowPickerAttempts = String(Number(html.dataset.testShowPickerAttempts ?? 0) + 1);
        throw new DOMException('Synthetic browser time picker rejection', 'NotAllowedError');
      };
    });
    await page.clock.install({ time: new Date('2026-11-23T05:11:00.000Z') });
    await page.goto('/dashboard');
    expect(await page.evaluate(() => matchMedia('(pointer: coarse)').matches)).toBe(true);
    await page.locator('.shadow-header').getByRole('button', { name: 'Tambah', exact: true }).first().tap();
    const sheet = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
    const dateTrigger = sheet.getByTestId('date-field-calendar-trigger');
    const dialog = page.getByTestId('transaction-date-dialog');
    const save = dialog.getByTestId('date-dialog-save');
    const time = dialog.getByTestId('date-dialog-time-input');

    await dateTrigger.tap();
    await expect(dialog).toBeVisible();
    await dialog.locator('.vc-day.id-2026-11-22.in-month .vc-day-content').tap();
    await expect(time).toHaveAttribute('aria-haspopup', 'dialog');
    await expect(dialog.locator('input[type="time"]')).toHaveAttribute('tabindex', '-1');
    await time.tap();

    const attempts = page.locator('html');
    await expect(attempts).toHaveAttribute('data-test-show-picker-attempts', '1');
    await expect(dialog.locator('input[type="time"]')).toHaveCount(0);
    await expect(time).toBeFocused();
    await expect(time).toHaveAttribute('type', 'text');
    await expect(time).toHaveAttribute('inputmode', 'numeric');
    await time.fill('');
    await time.pressSequentially('2590');
    await expect(time).toHaveValue('25:90');
    await expect(dialog.getByRole('alert')).toBeVisible();
    await expect(save).toBeDisabled();
    await time.fill('');
    await time.pressSequentially('1745');
    await expect(time).toHaveValue('17:45');
    await expect(dialog.getByRole('alert')).toHaveCount(0);
    await expect(save).toBeEnabled();
    await save.tap();

    const confirmed = wibLabel(Date.parse('2026-11-22T10:45:00.000Z'));
    await expect(dialog).toBeHidden();
    await expect(dateTrigger).toBeFocused();
    await expect(dateTrigger).toHaveText(confirmed);

    await dateTrigger.tap();
    await expect(time).toHaveValue('17:45');
    await expect(save).toBeDisabled();
    await time.fill('');
    await time.pressSequentially('0115');
    await expect(time).toHaveValue('01:15');
    await expect(save).toBeEnabled();
    await dialog.getByRole('button', { name: 'Batal', exact: true }).tap();
    await expect(dialog).toBeHidden();
    await expect(dateTrigger).toBeFocused();
    await expect(dateTrigger).toHaveText(confirmed);

    await dateTrigger.tap();
    await expect(time).toHaveValue('17:45');
    await expect(save).toBeDisabled();
    await expect(attempts).toHaveAttribute('data-test-show-picker-attempts', '1');
  });

  for (const reducedMotion of ['no-preference', 'reduce'] as const) {
    test(`returns keyboard focus after cancelling and confirming discard at 320px (${reducedMotion})`, async ({
      page,
    }) => {
      await page.emulateMedia({ reducedMotion });
      await page.goto('/dashboard');

      const add = page.locator('.shadow-header').getByRole('button', { name: 'Tambah', exact: true }).first();
      await add.focus();
      await page.keyboard.press('Enter');

      const sheet = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
      const note = sheet.getByRole('textbox', { name: 'Catatan', exact: true });
      const close = sheet.getByRole('button', { name: 'Batal', exact: true });
      const discard = page.getByRole('alertdialog', { name: 'Tutup tanpa menyimpan?' });
      const keepEditing = discard.getByRole('button', { name: 'Batal', exact: true });
      const confirm = discard.getByRole('button', { name: 'Buang', exact: true });

      await note.fill('Draft transaksi P003F');
      await close.focus();
      await page.keyboard.press('Enter');
      await expect(keepEditing).toBeFocused();
      await page.keyboard.press('Shift+Tab');
      await expect(confirm).toBeFocused();
      await page.keyboard.press('Tab');
      await expect(keepEditing).toBeFocused();
      await page.keyboard.press('Enter');

      await expect(discard).toBeHidden();
      await expect(close).toBeFocused();
      await expect(note).toHaveValue('Draft transaksi P003F');
      await page.keyboard.press('Tab');
      await expect.poll(() => sheet.evaluate((el) => el.contains(document.activeElement))).toBe(true);
      await expect(close).not.toBeFocused();
      await page.keyboard.press('Shift+Tab');
      await expect(close).toBeFocused();

      await page.keyboard.press('Enter');
      await expect(keepEditing).toBeFocused();
      await page.keyboard.press('Tab');
      await expect(confirm).toBeFocused();
      await page.keyboard.press('Enter');

      await expect(discard).toBeHidden();
      await expect(sheet).toBeHidden();
      await expect(add).toBeFocused();
      await page.keyboard.press('Enter');
      await expect(note).toHaveValue('');
    });

    test(`keeps nested calendar focus, Escape and draft state at 320px (${reducedMotion})`, async ({ page }) => {
      await page.emulateMedia({ reducedMotion });
      // Keep the real browser clock: Vue's event invokers compare Date.now()
      // against attachment timestamps, so a global fixed Date can drop a tap.
      await page.goto('/dashboard');
      const add = page.locator('.shadow-header').getByRole('button', { name: 'Tambah', exact: true }).first();
      await add.tap();
      const sheet = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
      const dateTrigger = sheet.getByTestId('date-field-calendar-trigger');
      await expect(dateTrigger).toBeVisible();

      // Independently match the complete WIB label against the actual browser
      // instant (the visible clock ticks every second). Require forward progress,
      // not just a matching day or a string that changed for an unknown reason.
      const readLiveSecond = async () => {
        const sample = await dateTrigger.evaluate((el) => ({
          text: el.textContent?.trim(),
          now: Math.floor(Date.now() / 1000),
        }));
        return [sample.now, sample.now - 1, sample.now - 2].find(
          (second) => wibLabel(second * 1000) === sample.text,
        ) ?? -1;
      };
      let firstLiveSecond = -1;
      await expect.poll(async () => {
        firstLiveSecond = await readLiveSecond();
        return firstLiveSecond;
      }).toBeGreaterThan(0);
      await expect.poll(readLiveSecond).toBeGreaterThan(firstLiveSecond);

      // Commit a real past date through the calendar, not by overriding Date
      // or poking Vue state. The day changes; the dialog preserves its opening
      // HH:mm:ss. Bound the independent expected timestamp by the actual tap.
      const beforeOpen = await page.evaluate(() => Date.now());
      await dateTrigger.tap();
      const date = page.getByTestId('transaction-date-dialog');
      const monthTrigger = date.getByTestId('calendar-month-trigger');
      const dateSave = date.getByTestId('date-dialog-save');
      await expect(date).toBeVisible();
      const afterOpen = await page.evaluate(() => Date.now());
      await expect(dateSave).toBeDisabled();
      const openingSeconds = Array.from(
        { length: Math.floor(afterOpen / 1000) - Math.floor(beforeOpen / 1000) + 1 },
        (_, index) => (Math.floor(beforeOpen / 1000) + index) * 1000,
      );
      const openingMinute = await date.getByTestId('date-dialog-time-input').innerText();
      const openingInstants = openingSeconds.filter((instant) => wibTime(instant).slice(0, 5) === openingMinute);
      expect(openingInstants.length).toBeGreaterThan(0);
      const openingDay = wib(openingInstants[0]!);
      const pastDay = new Date(Date.UTC(openingDay.getUTCFullYear(), openingDay.getUTCMonth() - 1, 15));
      await expect(monthTrigger).toContainText(`${monthName(openingDay, 'wide')} ${openingDay.getUTCFullYear()}`);
      await date.getByTestId('calendar-month-header').getByRole('button').first().tap();
      const pastMonth = `${monthName(pastDay, 'wide')} ${pastDay.getUTCFullYear()}`;
      await expect(monthTrigger).toContainText(pastMonth);
      // v-calendar 3.1.2 renders a full date id and in-month marker per day.
      const dayId = pastDay.toISOString().slice(0, 10);
      await date.locator(`.vc-day.id-${dayId}.in-month .vc-day-content`).tap();
      await expect(dateSave).toBeEnabled();
      await expect(date.getByTestId('date-dialog-time-input')).toHaveText(openingMinute);
      await dateSave.tap();
      await expect(date).toBeHidden();

      const expectedExplicitLabels = openingInstants.map((instant) => {
        const opening = wib(instant);
        return wibLabel(
          pastDay.getTime() + opening.getUTCHours() * 3600000 +
          opening.getUTCMinutes() * 60000 + opening.getUTCSeconds() * 1000 - 7 * 3600000,
        );
      });
      // All allowed labels represent the same selected historical date and
      // minute; seconds are bounded by the opening tap, never ignored.
      await expect.poll(async () => expectedExplicitLabels.includes(await dateTrigger.innerText())).toBe(true);
      const originalDate = await dateTrigger.innerText();
      const note = sheet.getByRole('textbox', { name: 'Catatan', exact: true });
      await note.fill('Draft kalender B011');

      // Exercise the nested overlay on the explicit, dirty draft. The date
      // must not return to the live default or commit the abandoned month.
      await dateTrigger.tap();
      await expect(date).toBeVisible();
      await expect(monthTrigger).toContainText(pastMonth);
      await expect(dateSave).toBeDisabled();
      const originalMonth = await monthTrigger.getAttribute('aria-label');
      expect(originalMonth).toBeTruthy();
      await monthTrigger.tap();
      const picker = page.getByTestId('calendar-month-picker');
      const cancel = picker.getByRole('button', { name: 'Batal', exact: true });
      const save = picker.getByRole('button', { name: 'Simpan', exact: true });
      await expect(picker).toBeVisible();
      await expect(picker.locator('[data-calendar-picker-title]')).toBeFocused();
      await expect(save).toBeDisabled();

      // The last enabled action is Cancel; the disabled Save cannot capture Tab.
      // Check actual wrap in both directions, not just the focus of the first input.
      await cancel.focus();
      await page.keyboard.press('Tab');
      await expect
        .poll(() => picker.evaluate((el) => el.contains(document.activeElement)))
        .toBe(true);
      await expect(cancel).not.toBeFocused();
      await page.keyboard.press('Shift+Tab');
      await expect(cancel).toBeFocused();

      await expect
        .poll(() =>
          picker.evaluate((el) => {
            const rect = el.getBoundingClientRect();
            const footer = [...el.querySelectorAll('button')].at(-1)!.getBoundingClientRect();
            return (
              rect.left >= -1 && rect.right <= window.innerWidth + 1 &&
              rect.top >= -1 && rect.bottom <= window.innerHeight + 1 &&
              footer.right <= window.innerWidth + 1 && footer.bottom <= window.innerHeight + 1 &&
              el.scrollWidth <= el.clientWidth + 1
            );
          }),
        )
        .toBe(true);

      if (reducedMotion === 'reduce') {
        // Check the effective CSS on the real mounted overlays and selection indicator.
        // Global motion-core allows 0.01ms for transition/animation completion events.
        const motion = await picker.evaluate((el) => {
          const elements = [
            el,
            document.querySelector('[data-testid="transaction-date-dialog"]')!,
            el.querySelector('.calendar-picker-indicator')!,
          ];
          const milliseconds = (value: string) =>
            value.split(',').map((duration) => {
              const time = duration.trim();
              return parseFloat(time) * (time.endsWith('ms') ? 1 : 1000);
            });
          return {
            reduced: window.matchMedia('(prefers-reduced-motion: reduce)').matches,
            bounded: elements.every((element) => {
              const style = getComputedStyle(element);
              return [...milliseconds(style.animationDuration), ...milliseconds(style.transitionDuration)].every(
                (duration) => duration <= 0.02,
              );
            }),
          };
        });
        expect(motion).toEqual({ reduced: true, bounded: true });
      }

      // An unsaved month choice must not change the date dialog or the draft.
      const alternative = picker
        .getByTestId('calendar-month-grid')
        .locator('button[aria-pressed="false"]:not([disabled])')
        .first();
      await alternative.tap();
      await expect(save).toBeEnabled();
      await page.keyboard.press('Escape');
      await expect(picker).toBeHidden();
      await expect(date).toBeVisible();
      await expect(monthTrigger).toBeFocused();
      await expect(monthTrigger).toHaveAttribute('aria-label', originalMonth!);
      await expect(date.getByTestId('date-dialog-save')).toBeDisabled();

      // Reopening the child resets its abandoned month choice.
      await monthTrigger.tap();
      await expect(save).toBeDisabled();
      await page.keyboard.press('Escape');
      await expect(picker).toBeHidden();
      await expect(monthTrigger).toBeFocused();
      await page.keyboard.press('Escape');
      await expect(date).toBeHidden();
      await expect(sheet).toBeVisible();
      await expect(dateTrigger).toBeFocused();
      await expect(dateTrigger).toHaveText(originalDate);
      await expect(note).toHaveValue('Draft kalender B011');
      await expect(page.getByRole('alertdialog')).toHaveCount(0);
    });
  }
});
