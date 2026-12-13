import { useNotificationCenter } from '@/components/notification-center';
import { useCreatePayeeAlias, useDeletePayeeAlias } from '@/composable/data-queries/payees';
import { ApiErrorResponseError, getPayeeNameConflict, isApiErrorWithCode } from '@/js/errors';
import { captureException } from '@/lib/sentry';
import { API_ERROR_CODES, type PayeeNameConflictDetails } from '@bt/shared/types';
import { computed, ref } from 'vue';
import { useI18n } from 'vue-i18n';

export type PayeeAliasError = { message: string } | { conflictingPayee: PayeeNameConflictDetails['conflictingPayee'] };

/** Alias interactions only; the caller keeps the loaded Payee and native dialog placement. */
export function usePayeeAliasInteractions({ getPayeeId }: { getPayeeId: () => string | undefined }) {
  const { t } = useI18n();
  const { addSuccessNotification, addErrorNotification } = useNotificationCenter();

  const addAliasOpen = ref(false);
  const draft = ref('');
  const aliasError = ref<PayeeAliasError | null>(null);
  const aliasInput = computed({
    get: () => draft.value,
    set(value: string) {
      draft.value = value;
      aliasError.value = null;
    },
  });
  const openAddAlias = () => {
    aliasInput.value = '';
    addAliasOpen.value = true;
  };

  const { mutateAsync: createAlias, isPending: isAliasPending } = useCreatePayeeAlias();
  const normalizedName = computed(() => draft.value.trim());
  const canAddAlias = computed(() => !!normalizedName.value && !isAliasPending.value);

  async function handleAddAlias() {
    const payeeId = getPayeeId();
    if (payeeId === undefined || !canAddAlias.value) return;
    const rawName = normalizedName.value;
    aliasError.value = null;
    try {
      await createAlias({ payeeId, rawName });
      addSuccessNotification(t('payees.toasts.aliasAdded'));
      addAliasOpen.value = false;
    } catch (error) {
      // Unlike same-Payee duplicate messages, a cross-Payee collision carries a link target.
      const conflictingPayee = getPayeeNameConflict(error);
      if (conflictingPayee) {
        aliasError.value = { conflictingPayee };
        return;
      }
      if (isApiErrorWithCode(error, API_ERROR_CODES.conflict)) {
        aliasError.value = { message: error.data.message ?? t('payees.detail.aliasDuplicate') };
        return;
      }
      if (error instanceof ApiErrorResponseError) {
        aliasError.value = { message: error.data.message ?? t('payees.errors.generic') };
        return;
      }
      captureException({ error, context: { flow: 'createPayeeAlias' } });
      addErrorNotification(t('payees.errors.generic'));
    }
  }

  const { mutateAsync: deleteAlias } = useDeletePayeeAlias();
  async function confirmDeleteAlias(aliasId: string) {
    const payeeId = getPayeeId();
    if (payeeId === undefined) return;
    try {
      await deleteAlias({ payeeId, aliasId });
      addSuccessNotification(t('payees.toasts.aliasDeleted'));
    } catch (error) {
      // The backend can still reject a stale UI's attempt to delete a canonical alias.
      if (isApiErrorWithCode(error, API_ERROR_CODES.validationError)) {
        addErrorNotification(t('payees.detail.cannotDeleteCanonicalAlias'));
      } else {
        addErrorNotification(t('payees.errors.generic'));
      }
    }
  }

  return {
    addAliasOpen,
    aliasInput,
    aliasError,
    isAliasPending,
    canAddAlias,
    openAddAlias,
    handleAddAlias,
    confirmDeleteAlias,
  };
}
