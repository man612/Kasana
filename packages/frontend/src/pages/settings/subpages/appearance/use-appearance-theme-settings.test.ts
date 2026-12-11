// @vitest-environment jsdom
import { accentTheme, identifyAccentThemeForUser } from '@/common/utils/accent-theme';
import { identifyColorThemeForUser, themePreference, ThemePreference } from '@/common/utils/color-theme';
import type { useUserSettings } from '@/composable/data-queries/user-settings';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ref } from 'vue';

import { useAppearanceThemeSettings } from './use-appearance-theme-settings';

const { userStore } = vi.hoisted(() => ({ userStore: { user: { id: 1 } } }));

vi.mock('@/stores/user', () => ({ useUserStore: () => userStore }));

type Patch = ReturnType<typeof useUserSettings>['patch'];

const setup = () => {
  const patch = vi.fn<Patch>();
  const isPatching = ref(false);
  return { patch, isPatching, ...useAppearanceThemeSettings({ patch, isPatching }) };
};

beforeEach(() => {
  localStorage.clear();
  userStore.user = { id: 1 };
  identifyColorThemeForUser({ userId: 1, serverPreference: ThemePreference.system });
  identifyAccentThemeForUser({ userId: 1, serverPreference: 'blue' });
});

describe('appearance theme settings mutation ownership', () => {
  it('does not write when a settings patch is pending or the current option is reselected', () => {
    const { patch, isPatching, updateColorTheme, updateAccentTheme } = setup();

    updateColorTheme(ThemePreference.system);
    updateAccentTheme('blue');
    isPatching.value = true;
    updateColorTheme(ThemePreference.dark);
    updateAccentTheme('green');

    expect(patch).not.toHaveBeenCalled();
    expect(themePreference.value).toBe(ThemePreference.system);
    expect(accentTheme.value).toBe('blue');
  });

  it('updates mode and accent independently and patches only the selected setting', () => {
    const { patch, updateColorTheme, updateAccentTheme } = setup();

    updateColorTheme(ThemePreference.dark);
    expect(themePreference.value).toBe(ThemePreference.dark);
    expect(document.documentElement.classList.contains('dark')).toBe(true);
    expect(accentTheme.value).toBe('blue');
    expect(patch.mock.calls[0]?.[0]).toEqual({ colorTheme: ThemePreference.dark });

    updateAccentTheme('purple');
    expect(accentTheme.value).toBe('purple');
    expect(document.documentElement.dataset.kasanaAccent).toBe('purple');
    expect(themePreference.value).toBe(ThemePreference.dark);
    expect(patch.mock.calls[1]?.[0]).toEqual({ accentTheme: 'purple' });
  });

  it.each(['mode', 'accent'] as const)('rolls back failed %s only for the initiating account', (setting) => {
    const { patch, updateColorTheme, updateAccentTheme } = setup();

    if (setting === 'mode') updateColorTheme(ThemePreference.dark);
    else updateAccentTheme('purple');
    const onError = patch.mock.calls[0]?.[1]?.onError;
    expect(onError).toBeTypeOf('function');
    // Reproduce the installed mutation callback without sending a settings request.
    Reflect.apply(onError!, undefined, []);
    expect(themePreference.value).toBe(ThemePreference.system);
    expect(accentTheme.value).toBe('blue');

    // A second request is rejected after changing users and adopting their independent preferences.
    if (setting === 'mode') updateColorTheme(ThemePreference.dark);
    else updateAccentTheme('purple');
    const delayedError = patch.mock.calls[1]?.[1]?.onError;
    expect(delayedError).toBeTypeOf('function');
    userStore.user = { id: 2 };
    identifyColorThemeForUser({ userId: 2, serverPreference: ThemePreference.light });
    identifyAccentThemeForUser({ userId: 2, serverPreference: 'green' });
    Reflect.apply(delayedError!, undefined, []);

    expect(themePreference.value).toBe(ThemePreference.light);
    expect(accentTheme.value).toBe('green');
    expect(document.documentElement.classList.contains('light')).toBe(true);
    expect(document.documentElement.dataset.kasanaAccent).toBe('green');
  });
});
