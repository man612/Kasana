import { updateSubscription } from '@/api/subscriptions';
import { ApiErrorResponseError } from '@/js/errors';
import { useMutation } from '@tanstack/vue-query';
import { computed, onScopeDispose, ref, watch, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

type UpdatePayload = Parameters<typeof updateSubscription>[0]['payload'];
type BeforeUpdate = (id: string) => Promise<unknown>;
interface SaveRequest {
  id: string;
  payload: UpdatePayload;
  session: number;
  beforeUpdate?: BeforeUpdate;
}

/** Shared save lifecycle; the four editors still own their own payload and validation. */
export function useSubscriptionEditorMutation({
  subscriptionId,
  open,
  formError,
  invalidateSubscriptionQueries,
  addSuccessNotification,
  t,
}: {
  subscriptionId: Readonly<Ref<string>>;
  open: Ref<boolean>;
  formError: Ref<string | null>;
  invalidateSubscriptionQueries: () => void;
  addSuccessNotification: (message: string) => void;
  t: ReturnType<typeof useI18n>['t'];
}) {
  let session = 0;
  const submitted = ref(false);
  const invalidateSession = () => {
    session += 1;
  };
  watch([subscriptionId, open], invalidateSession, { flush: 'sync' });
  onScopeDispose(invalidateSession);

  const { mutate: send, isPending: mutationPending } = useMutation({
    mutationFn: async ({ id, payload, beforeUpdate }: SaveRequest) => {
      // Basics may reset the logo first. Both requests must use the captured
      // subscription ID, never a prop that can change during the first request.
      if (beforeUpdate) await beforeUpdate(id);
      return updateSubscription({ id, payload });
    },
    onSuccess: (_, request) => {
      invalidateSubscriptionQueries();
      addSuccessNotification(t('planned.subscriptions.updateSuccess'));
      if (request.session === session && open.value) open.value = false;
    },
    onError: (err, request) => {
      if (request.session !== session || !open.value) return;
      formError.value =
        err instanceof ApiErrorResponseError
          ? (err.data.message ?? t('planned.subscriptions.updateError'))
          : t('planned.subscriptions.updateError');
    },
    onSettled: () => {
      submitted.value = false;
    },
  });

  const isPending = computed(() => submitted.value || mutationPending.value);
  const mutate = (payload: UpdatePayload, beforeUpdate?: BeforeUpdate) => {
    if (!open.value || isPending.value) return;
    submitted.value = true;
    formError.value = null;
    send({ id: subscriptionId.value, payload, session, beforeUpdate });
  };

  return { mutate, isPending };
}
