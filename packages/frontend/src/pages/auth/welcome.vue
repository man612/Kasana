<script lang="ts" setup>
import FormWrapper from '@/components/fields/form-wrapper.vue';
import SelectField from '@/components/fields/select-field.vue';
import Button from '@/components/lib/ui/button/Button.vue';
import { useCurrencyName } from '@/composable';
import { useLogout } from '@/composable/actions/logout';
import { useAllCurrencies, useBaseCurrency, useSetBaseCurrency } from '@/composable/data-queries/currencies';
import { trackAnalyticsEvent } from '@/lib/posthog';
import { ROUTES_NAMES } from '@/routes/constants';
import { useCurrenciesStore } from '@/stores/currencies';
import { CurrencyModel } from '@bt/shared/types';
import { computed, onMounted, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { useRouter } from 'vue-router';

onMounted(() => {
  trackAnalyticsEvent({ event: 'onboarding_visited' });
});

const router = useRouter();
const logoutHandler = useLogout();
const { t } = useI18n();
const { formatCurrencyLabel } = useCurrencyName();

const selectedCurrency = ref<CurrencyModel | null>(null);
const formError = ref<string | null>(null);
const currenciesStore = useCurrenciesStore();

const { data: allCurrencies, isLoading: isCurrenciesLoading, isError: isErrorLoadingCurrencies } = useAllCurrencies();
useBaseCurrency();
const { mutate: setBaseCurrency, isPending: isSubmitting, isSuccess: isSaved } = useSetBaseCurrency();

// Private Indonesian beta: new accounts begin with Rupiah only. Existing
// accounts retain their saved currency; do not rewrite persisted balances.
const currencies = computed(() => (allCurrencies.value ?? []).filter((currency) => currency.code === 'IDR'));

watch(selectedCurrency, () => (formError.value = null));
watch(currencies, () => (selectedCurrency.value = currencies.value[0] ?? null), { immediate: true });
watch(isErrorLoadingCurrencies, () => (formError.value = t('auth.welcome.errors.unableToLoadCurrencies')));

// Navigate from the same state the authenticated route guard reads, and only
// after the mutation callback (including analytics) has completed.
watch(
  () => currenciesStore.isBaseCurrencyExists && !isSubmitting.value,
  (ready) => {
    if (ready) void router.push({ name: ROUTES_NAMES.home });
  },
  { immediate: true },
);

const isFormDisabled = computed(
  () =>
    isCurrenciesLoading.value ||
    isSubmitting.value ||
    isSaved.value ||
    currenciesStore.isBaseCurrencyExists ||
    !selectedCurrency.value,
);

const submitBaseCurrency = () => {
  if (isFormDisabled.value || !selectedCurrency.value) return;

  formError.value = null;
  const code = selectedCurrency.value.code;
  setBaseCurrency(code, {
    onSuccess: () => {
      if (!currenciesStore.isBaseCurrencyExists) {
        // A successful POST with an unexpected response must not invite another write.
        formError.value = t('auth.welcome.errors.unableToLoadCurrencies');
        return;
      }
      trackAnalyticsEvent({
        event: 'onboarding_completed',
        properties: { base_currency: code },
      });
    },
    onError: () => {
      formError.value = t('auth.welcome.errors.unableToSetCurrency');
    },
  });
};
</script>

<template>
  <div class="flex min-h-screen flex-col px-4">
    <div class="flex justify-end px-6 pt-4 pr-40">
      <Button theme="primary" class="sidebar__logout" @click="logoutHandler"> {{ $t('auth.welcome.logout') }} </Button>
    </div>

    <div class="flex flex-auto items-center justify-center">
      <div class="max-w-112.5">
        <h1 class="text-center">{{ $t('auth.welcome.title') }}</h1>

        <form-wrapper :error="formError">
          <div class="my-6">
            <select-field
              :key="currencies.length"
              v-model="selectedCurrency"
              :values="currencies"
              value-key="code"
              :placeholder="$t('auth.welcome.placeholders.loading')"
              :label="$t('auth.welcome.labels.baseCurrency')"
              :disabled="isFormDisabled || currencies.length === 1"
              :label-key="
                (item: CurrencyModel) => formatCurrencyLabel({ code: item.code, fallbackName: item.currency })
              "
            />
          </div>
          <p class="text-muted-foreground mt-2 text-xs leading-relaxed">{{ $t('auth.welcome.idrNotice') }}</p>
          <p class="mt-3 mb-14 text-sm">
            {{ $t('auth.welcome.description') }}
          </p>
          <Button class="w-full" :disabled="isFormDisabled" @click="submitBaseCurrency">
            {{ $t('auth.welcome.submitButton') }}
          </Button>
        </form-wrapper>
      </div>
    </div>
  </div>
</template>
