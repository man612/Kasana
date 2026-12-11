import { expect, test } from '@playwright/test';

import {
  completeOnboarding,
  createAccount,
  createTransaction,
  createTransactionGroup,
  extractId,
  signInViaApi,
} from '../../helpers/api-client';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

test.use({ viewport: { width: 1024, height: 900 } });

const colorModes = [
  { name: 'normal colors', forcedColors: 'none' },
  { name: 'forced colors', forcedColors: 'active' },
] as const;

for (const { name, forcedColors } of colorModes) {
  test(`custom group color has visible keyboard focus styles in ${name}`, async ({ page, playwright }) => {
    await page.emulateMedia({ forcedColors });

    const creds = buildTestCredentials({ prefix: 'group-color' });
    const groupName = `Custom color ${creds.name}`;

    await signUpAndVerify({ creds });

    const api = await signInViaApi({
      playwright,
      email: creds.email,
      password: creds.password,
    });

    try {
      await completeOnboarding({
        request: api,
        currencyCode: 'IDR',
      });

      const accountId = extractId(
        await createAccount({
          request: api,
          name: 'Keyboard focus account',
          currencyCode: 'IDR',
          initialBalance: 100_000,
        }),
      );

      const firstTransactionId = extractId(
        await createTransaction({
          request: api,
          accountId,
          amount: 10_000,
        }),
      );

      const secondTransactionId = extractId(
        await createTransaction({
          request: api,
          accountId,
          amount: 20_000,
        }),
      );

      await createTransactionGroup({
        request: api,
        name: groupName,
        transactionIds: [firstTransactionId, secondTransactionId],
      });

      const { cookies } = await api.storageState();
      await page.context().addCookies(cookies);
    } finally {
      await api.dispose();
    }

    await page.goto('/transaction-groups');

    await page
      .getByRole('button', { name: new RegExp(`^(More actions for|Tindakan lain untuk) ${groupName}$`) })
      .click();
    await page.getByRole('button', { name: /^(Edit|Sunting)$/ }).click();
    const editDialog = page.getByRole('dialog', { name: /^(Edit group|Sunting grup)$/ });
    await editDialog.getByRole('button', { name: /^(Choose a group icon|Pilih ikon grup)$/ }).click();

    const presets = page.locator('[data-test="logo-color-swatch"]');
    const lastPreset = presets.last();
    const customInput = page.locator('[data-test="logo-color-custom"]');
    const wrapper = customInput.locator('xpath=..');

    await expect(lastPreset).toBeVisible();
    await expect(customInput).toHaveCount(1);
    await expect(customInput).toHaveAttribute('type', 'color');
    await expect(wrapper).toBeVisible();

    const isForcedColors = await page.evaluate(() => window.matchMedia('(forced-colors: active)').matches);
    expect(isForcedColors).toBe(forcedColors === 'active');

    const initialValue = await customInput.inputValue();

    await test.step('Establish the unfocused outline state', async () => {
      // Anchor focus without activating the preset or changing the color.
      await lastPreset.focus();

      await expect(lastPreset).toBeFocused();
      await expect(customInput).not.toBeFocused();
      await expect(wrapper).toHaveCSS('outline-style', 'none');
      await expect(customInput).toHaveValue(initialValue);
    });

    await test.step('Tab into the native custom color input', async () => {
      await page.keyboard.press('Tab');

      await expect(customInput).toBeFocused();
      await expect(wrapper).toHaveCSS('outline-style', 'solid');
      await expect(wrapper).toHaveCSS('outline-width', '2px');
      await expect(wrapper).toHaveCSS('outline-offset', '2px');
      await expect(customInput).toHaveValue(initialValue);
    });

    await test.step('Shift+Tab back to the last preset', async () => {
      await page.keyboard.press('Shift+Tab');

      await expect(lastPreset).toBeFocused();
      await expect(customInput).not.toBeFocused();
      await expect(wrapper).toHaveCSS('outline-style', 'none');
      await expect(customInput).toHaveValue(initialValue);
    });
  });
}
