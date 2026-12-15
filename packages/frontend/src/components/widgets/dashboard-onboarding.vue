<template>
  <section class="lajur-editorial-onboarding py-8 md:py-14">
    <header class="max-w-xl space-y-3">
      <p class="text-muted-foreground text-sm font-medium">Lajur.</p>
      <h1>{{ $t('dashboard.onboarding.title') }}</h1>
      <p class="text-muted-foreground max-w-lg text-base leading-relaxed">{{ $t('dashboard.onboarding.subtitle') }}</p>
    </header>
    <kProvider theme="ios" dark>
      <div class="grid gap-3 md:grid-cols-2">
        <kCard :content-wrap="false" class="lajur-material-surface flex flex-col gap-5 p-6">
          <div class="flex size-16 items-center justify-center rounded-3xl bg-primary/10 text-primary-text">
            <WalletIcon class="size-8" :stroke-width="1.15" aria-hidden="true" />
          </div>
          <div class="flex-1">
            <h2 class="text-xl font-semibold">{{ $t('dashboard.onboarding.createManualAccount.title') }}</h2>
            <p class="text-muted-foreground mt-2 text-sm leading-relaxed">{{ $t('dashboard.onboarding.createManualAccount.description') }}</p>
          </div>
          <CreateAccountDialog>
            <button type="button" class="lajur-pure-action flex min-h-12 items-center justify-between gap-3 rounded-full px-5 text-sm font-semibold focus-visible:ring-2 focus-visible:ring-ring">
              {{ $t('dashboard.onboarding.createManualAccount.title') }} <ArrowRightIcon class="size-5 shrink-0" />
            </button>
          </CreateAccountDialog>
        </kCard>
        <kCard :content-wrap="false" class="lajur-material-surface flex flex-col gap-5 p-6">
          <div class="bg-muted text-foreground flex size-16 items-center justify-center rounded-3xl">
            <FileUpIcon class="size-8" :stroke-width="1.15" aria-hidden="true" />
          </div>
          <div class="flex-1">
            <h2 class="text-xl font-semibold">{{ $t('dashboard.onboarding.importFile.title') }}</h2>
            <p class="text-muted-foreground mt-2 text-sm leading-relaxed">{{ $t('dashboard.onboarding.importFile.description') }}</p>
          </div>
          <button type="button" class="bg-secondary text-secondary-foreground flex min-h-12 items-center justify-between gap-3 rounded-full px-5 text-sm font-semibold focus-visible:ring-2 focus-visible:ring-ring" @click="navigateToImport">
            {{ $t('dashboard.onboarding.importFile.title') }} <ArrowRightIcon class="size-5 shrink-0" />
          </button>
        </kCard>
      </div>
    </kProvider>
  </section>
</template>
<script setup lang="ts">
import CreateAccountDialog from '@/components/dialogs/create-account-dialog.vue';
import { ROUTES_NAMES } from '@/routes';
import { ArrowRightIcon, FileUpIcon, WalletIcon } from '@lucide/vue';
import { kCard, kProvider } from 'konsta/vue';
import { useRouter } from 'vue-router';
const router = useRouter();
const navigateToImport = () => router.push({ name: ROUTES_NAMES.settingsDataManagement });
</script>
