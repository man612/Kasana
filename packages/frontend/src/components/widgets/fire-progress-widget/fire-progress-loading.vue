<script setup lang="ts">
import { cn } from '@/lib/utils';
import { createReusableTemplate } from '@vueuse/core';

defineProps<{ isNumbers: boolean; isWide: boolean }>();

const [DefineSkeletonRows, ReuseSkeletonRows] = createReusableTemplate();
const [DefineSkeletonDots, ReuseSkeletonDots] = createReusableTemplate();
</script>

<template>
  <DefineSkeletonRows>
    <div class="flex-col">
      <div v-for="i in 3" :key="i" class="border-t py-2">
        <div class="bg-muted h-3 w-full rounded" />
      </div>
    </div>
  </DefineSkeletonRows>

  <DefineSkeletonDots>
    <div class="flex justify-between">
      <div v-for="i in 5" :key="i" class="flex flex-col items-center gap-1.5">
        <span class="bg-muted size-2.5 rounded-full" />
        <div class="bg-muted h-3 w-8 rounded" />
        <div class="bg-muted h-2.5 w-10 rounded" />
      </div>
    </div>
  </DefineSkeletonDots>

  <div
    v-if="isNumbers"
    :class="
      cn(
        'flex h-full animate-pulse flex-col justify-center gap-4',
        isWide && '@2xl:grid @2xl:grid-cols-[18rem_minmax(0,1fr)] @2xl:gap-7',
      )
    "
    aria-busy="true"
  >
    <div class="flex flex-col justify-center gap-4">
      <div class="flex flex-col gap-1">
        <div class="bg-muted my-0.5 h-3 w-24 rounded" />
        <div class="bg-muted my-1 h-9 w-40 rounded @2xs:h-11" />
        <div class="bg-muted my-0.5 h-4 w-32 rounded" />
      </div>
      <div :class="cn('flex flex-col gap-3', isWide && '@2xl:hidden')">
        <ReuseSkeletonDots />
        <div class="border-t pt-2.5">
          <div class="bg-muted my-0.5 h-3 w-full rounded" />
        </div>
      </div>
      <ReuseSkeletonRows v-if="isWide" class="hidden @2xl:flex" />
    </div>
    <div v-if="isWide" class="bg-muted h-30 rounded @2xl:h-auto @2xl:min-h-24 @2xl:self-stretch" />
  </div>

  <div
    v-else
    :class="
      cn(
        'flex h-full animate-pulse flex-col justify-center gap-4',
        isWide && '@3xl:grid @3xl:grid-cols-[auto_minmax(0,1fr)_minmax(0,1.1fr)] @3xl:items-center @3xl:gap-8',
      )
    "
    aria-busy="true"
  >
    <div class="grid grid-cols-[auto_minmax(0,1fr)] items-center gap-4 @sm:gap-5 @3xl:contents">
      <div class="border-muted size-26 rounded-full border-10 @sm:size-36 @3xl:size-44" />
      <div class="flex min-w-0 flex-col gap-3">
        <div class="flex flex-col gap-1">
          <div class="bg-muted my-0.5 h-3 w-24 rounded" />
          <div class="bg-muted my-1 h-6 w-36 rounded @sm:h-7 @3xl:h-9" />
          <div class="bg-muted my-0.5 h-4 w-32 rounded" />
        </div>
        <ReuseSkeletonRows class="hidden @sm:flex" />
      </div>
    </div>
    <ReuseSkeletonRows class="flex @sm:hidden" />
    <div v-if="isWide" class="flex flex-col gap-3 @3xl:justify-center @3xl:self-stretch @3xl:border-l @3xl:pl-8">
      <div class="bg-muted my-0.5 h-3 w-28 rounded" />
      <ReuseSkeletonDots class="@3xl:hidden" />
      <div class="hidden flex-col gap-3 @3xl:flex">
        <div v-for="i in 5" :key="i" class="flex items-center gap-3">
          <span class="bg-muted size-2.5 rounded-full" />
          <div class="bg-muted h-3 w-40 rounded" />
        </div>
      </div>
    </div>
  </div>
</template>
