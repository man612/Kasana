import { readonly, ref } from 'vue';

// A dialog visit can end while the server is still writing. Release the write
// slot only on settlement, but never hand an old result to a new visit.
export function usePriceUploadSubmission<Payload, Result>(upload: (payload: Payload) => Promise<Result>) {
  const pending = ref(false);
  let visit = 0;

  function invalidate() {
    visit++;
  }

  async function submit(
    payload: Payload,
    handlers: { success: (result: Result) => void; failure: (error: unknown) => void },
  ) {
    if (pending.value) return;

    const submittedVisit = visit;
    pending.value = true;
    try {
      const result = await upload(payload);
      if (visit === submittedVisit) handlers.success(result);
    } catch (error) {
      if (visit === submittedVisit) handlers.failure(error);
    } finally {
      pending.value = false;
    }
  }

  return { pending: readonly(pending), invalidate, submit };
}
