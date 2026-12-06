import { type WatchSource, onScopeDispose, ref, watch } from 'vue';

/** Prevent a read from committing UI state or starting a payment after its context expires. */
export function useSubscriptionPaymentPreview({
  context,
  onContextChange,
}: {
  context: WatchSource;
  onContextChange: () => void;
}) {
  const isPreviewLoading = ref(false);
  let generation = 0;
  let disposed = false;

  watch(
    context,
    () => {
      generation += 1;
      isPreviewLoading.value = false;
      onContextChange();
    },
    { flush: 'sync' },
  );

  onScopeDispose(() => {
    disposed = true;
    generation += 1;
  });

  async function load<T>({ request, onError }: { request: () => Promise<T>; onError: (error: unknown) => void }) {
    if (disposed || isPreviewLoading.value) return null;
    const owner = ++generation;
    const isCurrent = () => owner === generation;
    isPreviewLoading.value = true;
    let preview: T | null = null;

    try {
      preview = await request();
    } catch (error) {
      if (isCurrent()) onError(error);
    } finally {
      if (isCurrent()) isPreviewLoading.value = false;
    }

    return isCurrent() ? { preview, isCurrent } : null;
  }

  return { isPreviewLoading, load };
}
