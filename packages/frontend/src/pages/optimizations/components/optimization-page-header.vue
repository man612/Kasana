<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { ROUTES_NAMES } from '@/routes';
import { ArrowLeftIcon } from '@lucide/vue';

import OptimizationHelp from './optimization-help.vue';

defineProps<{ title: string; feature: 'aiCategorization' | 'reconciliation' }>();
</script>

<template>
  <div class="flex min-h-9 shrink-0 items-center gap-2">
    <DesktopOnlyTooltip :content="$t('optimizations.backToOptimizations')">
      <Button variant="ghost" size="icon-sm" class="text-muted-foreground -ml-1 shrink-0" as-child>
        <RouterLink :to="{ name: ROUTES_NAMES.optimizations }" :aria-label="$t('optimizations.backToOptimizations')">
          <ArrowLeftIcon class="size-4" />
        </RouterLink>
      </Button>
    </DesktopOnlyTooltip>

    <h1 class="min-w-0 flex-1 text-lg leading-tight font-semibold tracking-tight">{{ title }}</h1>
    <OptimizationHelp :feature="feature" />
  </div>
</template>
