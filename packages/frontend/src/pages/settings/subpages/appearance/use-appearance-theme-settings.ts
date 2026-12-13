import { type AccentTheme, accentTheme, setAccentTheme } from '@/common/utils/accent-theme';
import { type ThemePreference, setThemePreference, themePreference } from '@/common/utils/color-theme';
import type { useUserSettings } from '@/composable/data-queries/user-settings';
import { useUserStore } from '@/stores/user';

type SettingsPatch = Pick<ReturnType<typeof useUserSettings>, 'isPatching' | 'patch'>;

export function useAppearanceThemeSettings({ isPatching, patch }: SettingsPatch) {
  const userStore = useUserStore();

  function updateAccentTheme(value: AccentTheme): void {
    if (isPatching.value || value === accentTheme.value) return;
    const accountId = userStore.user?.id;
    const previous = accentTheme.value;
    setAccentTheme(value);
    patch(
      { accentTheme: value },
      {
        onError: () => {
          if (accountId === userStore.user?.id) setAccentTheme(previous);
        },
      },
    );
  }

  function updateColorTheme(value: ThemePreference): void {
    // Keep the focused button in the tab order while saving; guard both keyboard and pointer activation.
    if (isPatching.value || value === themePreference.value) return;
    const accountId = userStore.user?.id;
    const previous = themePreference.value;
    setThemePreference(value);
    patch(
      { colorTheme: value },
      {
        onError: () => {
          if (accountId === userStore.user?.id) setThemePreference(previous);
        },
      },
    );
  }

  return { updateAccentTheme, updateColorTheme };
}
