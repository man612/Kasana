<script setup lang="ts">
import { ScrollArea, ScrollBar } from '@/components/lib/ui/scroll-area';

defineProps<{
  headers: readonly string[];
  rows: readonly Readonly<Record<string, string>>[];
}>();
</script>

<template>
  <section>
    <h3 class="mb-2 text-sm font-semibold">{{ $t('investmentsImport.columnMapping.previewTitle') }}</h3>
    <ScrollArea class="border-border/60 h-96 rounded-md border">
      <table class="w-full min-w-max text-xs">
        <thead>
          <tr>
            <!-- Corner cell — sticky in both axes so it stays put while the
                 user scrolls the preview. Higher z-index than the regular
                 stickies underneath it. -->
            <th
              class="bg-muted border-border/60 text-muted-foreground sticky top-0 left-0 z-20 border-r border-b px-2 py-2 text-left font-medium whitespace-nowrap"
              scope="col"
            >
              #
            </th>
            <th
              v-for="header in headers"
              :key="header"
              class="bg-muted border-border/60 sticky top-0 z-10 border-b px-3 py-2 text-left font-medium whitespace-nowrap"
            >
              {{ header }}
            </th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(row, idx) in rows" :key="idx" class="hover:bg-muted/30">
            <!-- Row index matches the backend's 1-based data-row numbering,
                 so "row 89 invalid" maps to the cell labelled 89 here. -->
            <td
              class="bg-card border-border/60 text-muted-foreground sticky left-0 border-r border-b px-2 py-1.5 text-right whitespace-nowrap tabular-nums"
            >
              {{ idx + 1 }}
            </td>
            <td
              v-for="header in headers"
              :key="header"
              class="border-border/60 border-b px-3 py-1.5 whitespace-nowrap tabular-nums"
            >
              {{ row[header] ?? '' }}
            </td>
          </tr>
        </tbody>
      </table>
      <ScrollBar orientation="horizontal" />
    </ScrollArea>
  </section>
</template>
