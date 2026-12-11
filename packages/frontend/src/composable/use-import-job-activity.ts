import { type Ref, computed, ref } from 'vue';

/**
 * Per-store activity state. The caller still owns enqueue requests, reset and
 * navigation; the watchdog still owns progress. Terminal results remain active
 * until the caller clears progress, so a remount cannot discard the result.
 */
export function useImportJobActivity({ progress }: { progress: Readonly<Ref<{ status: string } | null>> }) {
  // Covers the gap between submitting the execute POST and arming the watchdog.
  const isEnqueuing = ref(false);
  const isExecuting = computed(
    () => isEnqueuing.value || progress.value?.status === 'queued' || progress.value?.status === 'running',
  );
  const hasActiveJob = computed(() => isExecuting.value || progress.value !== null);

  return { isEnqueuing, isExecuting, hasActiveJob };
}
