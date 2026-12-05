<template>
  <main class="bg-background">
    <router-view v-slot="{ Component }">
      <Transition name="kasana-shell" mode="out-in">
        <component :is="Component" />
      </Transition>
    </router-view>

    <base-currency-change-overlay />
    <restore-in-progress-overlay />
    <import-batch-delete-overlay />
    <notification-toaster />
    <ConnectionStatus />
    <update-available-banner />
  </main>
</template>

<script setup lang="ts">
import { closeContextualHelp } from '@/components/common/contextual-help.vue';
import ConnectionStatus from '@/components/banners/connection-status.vue';
import BaseCurrencyChangeOverlay from '@/components/common/base-currency-change-overlay.vue';
import ImportBatchDeleteOverlay from '@/components/common/import-batch-delete-overlay.vue';
import RestoreInProgressOverlay from '@/components/common/restore-in-progress-overlay.vue';
import UpdateAvailableBanner from '@/components/common/update-available-banner.vue';
import NotificationToaster from '@/components/notification-center/notification-toaster.vue';
import { useExchangeRates } from '@/composable/data-queries/currencies';
import { useUserSettings } from '@/composable/data-queries/user-settings';
import { useAiCategorizationEvents } from '@/composable/use-ai-categorization-events';
import { useSSE } from '@/composable/use-sse';
import { currencyDisplayPreference } from '@/js/helpers';
import { ROUTES_NAMES } from '@/routes';
import { useAuthStore } from '@/stores/auth';
import { useCurrenciesStore } from '@/stores/currencies';
import { useRootStore } from '@/stores/root';
import { useUserStore } from '@/stores/user';
import { identifyColorThemeForUser } from '@/common/utils/color-theme';
import { identifyAccentThemeForUser } from '@/common/utils/accent-theme';
import { storeToRefs } from 'pinia';
import { watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

const router = useRouter();
const route = useRoute();
watch(() => route.path, closeContextualHelp);
const authStore = useAuthStore();
const userStore = useUserStore();
const rootStore = useRootStore();
const userCurrenciesStore = useCurrenciesStore();

const { isAppInitialized } = storeToRefs(rootStore);
const { isLoggedIn } = storeToRefs(authStore);
const { isBaseCurrencyExists } = storeToRefs(userCurrenciesStore);

// Prefetch exchange rates for components that need them
useExchangeRates({ enabled: isLoggedIn });

const { data: userSettings } = useUserSettings({ enabled: isLoggedIn });
// Reconcile stored accent on login, account swap and server settings refresh.
watch(
  [() => userStore.user?.id, isLoggedIn, () => userSettings.value?.accentTheme],
  ([id, loggedIn, serverPreference]) => {
    identifyAccentThemeForUser({
      userId: loggedIn && id !== undefined ? id : null,
      serverPreference: loggedIn && id !== undefined ? serverPreference : undefined,
    });
  },
  { immediate: true },
);
watch(
  [() => userStore.user?.id, isLoggedIn, () => userSettings.value?.colorTheme],
  ([id, loggedIn, serverPreference], previous) => {
    if (loggedIn && id !== undefined) identifyColorThemeForUser({ userId: id, serverPreference });
    else if (previous?.[1]) identifyColorThemeForUser({ userId: null });
  },
  { immediate: true },
);
watch(
  () => userSettings.value?.currencyDisplay,
  (value) => {
    currencyDisplayPreference.value = value ?? 'symbol';
  },
  { immediate: true },
);

// SSE for real-time updates
const { disconnect: disconnectSSE } = useSSE();
const { initialize: initializeAiCategorizationEvents, cleanup: cleanupAiCategorizationEvents } =
  useAiCategorizationEvents();

watch(
  isLoggedIn,
  (value, prevValue) => {
    if (prevValue && !value) {
      // User logged out - cleanup SSE
      cleanupAiCategorizationEvents();
      disconnectSSE();
      router.push({ name: ROUTES_NAMES.signIn });
    }
  },
  { immediate: true },
);

watch(
  isLoggedIn,
  async (value) => {
    if (value) {
      await rootStore.fetchInitialData();
    }
  },
  { immediate: true },
);

watch(isAppInitialized, (value) => {
  if (value) initializeAiCategorizationEvents();
  if (value && !isBaseCurrencyExists.value) {
    router.push({ name: ROUTES_NAMES.welcome });
  }
});
</script>
