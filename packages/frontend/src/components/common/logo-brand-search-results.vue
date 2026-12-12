<script setup lang="ts">
import type { BrandLogoSearchResult } from '@/api/brand-logos';
import AsyncLogo from '@/components/common/async-logo.vue';
import { Button } from '@/components/lib/ui/button';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { cn } from '@/lib/utils';
import { AlertCircleIcon, CheckIcon, SearchIcon } from '@lucide/vue';

defineProps<{
  status: 'short' | 'loading' | 'error' | 'empty' | 'results';
  results: readonly BrandLogoSearchResult[];
  selectedDomain: string | null;
}>();
const emit = defineEmits<{ pick: [domain: string]; 'use-letters': [] }>();
const SKELETON_ROW_COUNT = 4;
</script>

<template>
  <!-- Prompt: query still too short to search and not a domain. -->
  <div v-if="status === 'short'" class="text-muted-foreground flex flex-col items-center gap-1.5 px-4 py-6 text-center">
    <SearchIcon class="size-5" />
    <p class="text-sm">{{ $t('common.logo.searchHint') }}</p>
  </div>

  <!-- First-search skeletons. -->
  <div v-else-if="status === 'loading'" class="flex flex-col gap-1 p-1.5">
    <div v-for="row in SKELETON_ROW_COUNT" :key="row" class="flex items-center gap-3 px-3 py-2">
      <div class="bg-muted size-8 shrink-0 animate-pulse rounded-lg" />
      <div class="flex min-w-0 flex-1 flex-col gap-1.5">
        <div class="bg-muted h-3 w-2/5 animate-pulse rounded" />
        <div class="bg-muted h-2.5 w-3/5 animate-pulse rounded" />
      </div>
    </div>
  </div>

  <!-- Error state: distinct from no-results so the user knows to retry, not rephrase. -->
  <div
    v-else-if="status === 'error'"
    class="text-muted-foreground flex flex-col items-center gap-1.5 px-4 py-6 text-center"
  >
    <AlertCircleIcon class="text-destructive-text size-5" />
    <p class="text-sm">{{ $t('common.logo.searchError') }}</p>
  </div>

  <!-- No brand matched the search – point at the letters fallback. -->
  <div
    v-else-if="status === 'empty'"
    class="text-muted-foreground flex flex-col items-center gap-1.5 px-4 py-6 text-center"
  >
    <SearchIcon class="size-5" />
    <p class="text-sm">{{ $t('common.logo.noResults') }}</p>
    <Button type="button" variant="link" size="sm" data-test="logo-no-results-letters" @click="emit('use-letters')">
      {{ $t('common.logo.noResultsLettersHint') }}
    </Button>
  </div>

  <ScrollArea v-else class="max-h-72">
    <div class="flex flex-col gap-1 p-1.5" role="listbox">
      <Button
        v-for="result in results"
        :key="result.domain"
        variant="ghost"
        role="option"
        :aria-selected="result.domain === selectedDomain"
        :class="
          cn(
            'h-auto w-full justify-start gap-3 rounded-md px-3 py-2 text-left',
            result.domain === selectedDomain && 'bg-primary/10 hover:bg-primary/15',
          )
        "
        @click="emit('pick', result.domain)"
      >
        <AsyncLogo :url="result.logoUrl" :alt="result.name" class="size-8 shrink-0 rounded-lg" />
        <div class="min-w-0 flex-1">
          <p class="truncate text-sm font-medium">{{ result.name }}</p>
          <p class="text-muted-foreground truncate text-xs">{{ result.domain }}</p>
        </div>
        <CheckIcon v-if="result.domain === selectedDomain" class="text-primary-text size-4 shrink-0" />
      </Button>
    </div>
  </ScrollArea>
</template>
