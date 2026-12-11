import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

type ColorTheme = typeof import('./color-theme');

let theme: ColorTheme;
let deviceDark: boolean;
let onChange: EventTarget;

const setDevice = (dark: boolean) => {
  deviceDark = dark;
  onChange.dispatchEvent(new Event('change'));
};

const expectScheme = (expected: 'light' | 'dark') => {
  expect(theme.currentTheme.value).toBe(expected);
  expect(document.documentElement.classList.contains(expected)).toBe(true);
  expect(document.documentElement.classList.contains(expected === 'light' ? 'dark' : 'light')).toBe(false);
};

beforeEach(async () => {
  vi.resetModules();
  localStorage.clear();
  deviceDark = false;
  onChange = new EventTarget();
  vi.stubGlobal(
    'matchMedia',
    vi.fn((media: string) => {
      expect(media).toBe('(prefers-color-scheme: dark)');
      return {
        get matches() {
          return deviceDark;
        },
        addEventListener: onChange.addEventListener.bind(onChange),
      };
    }),
  );
  theme = await import('./color-theme');
});

afterEach(() => {
  vi.unstubAllGlobals();
  document.documentElement.classList.remove('light', 'dark');
});

describe('Color theme preference', () => {
  it('follows operating system only when the saved preference is System', () => {
    const { identifyCurrentTheme, setThemePreference, themePreference, ThemePreference } = theme;
    identifyCurrentTheme();
    expect(themePreference.value).toBe(ThemePreference.system);
    expectScheme('light');
    setDevice(true);
    expectScheme('dark');

    setThemePreference(ThemePreference.dark);
    setDevice(false);
    expectScheme('dark');
    expect(themePreference.value).toBe(ThemePreference.dark);
    setThemePreference(ThemePreference.light);
    setDevice(true);
    expectScheme('light');

    setThemePreference(ThemePreference.system);
    expectScheme('dark');
    setDevice(false);
    expectScheme('light');
  });

  it('prefers server and per-account cache without carrying a theme to a different account', () => {
    const { identifyColorThemeForUser, setThemePreference, themePreference, ThemePreference } = theme;
    identifyColorThemeForUser({ userId: 42, serverPreference: 'dark' });
    expectScheme('dark');
    expect(localStorage.getItem('preferred-theme:user:42')).toBe('dark');

    identifyColorThemeForUser({ userId: 77 });
    expect(themePreference.value).toBe(ThemePreference.system);
    expectScheme('light');
    setThemePreference(ThemePreference.light);

    identifyColorThemeForUser({ userId: 42 });
    expectScheme('dark');
    identifyColorThemeForUser({ userId: 42, serverPreference: 'system' });
    expectScheme('light');
    expect(localStorage.getItem('preferred-theme:user:42')).toBe('system');
    expect(localStorage.getItem('preferred-theme:user:77')).toBe('light');

    identifyColorThemeForUser({ userId: null });
    expect(themePreference.value).toBe(ThemePreference.system);
    expectScheme('light');
    expect(localStorage.getItem('preferred-theme:user:77')).toBe('light');
  });
});
