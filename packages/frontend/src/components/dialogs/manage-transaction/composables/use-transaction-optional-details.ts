import type { Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

import type { UI_FORM_STRUCT } from '../types';
import { useDetailReveal } from './use-detail-reveal';
import { useFieldReveal } from './use-field-reveal';
import { useOptionalFieldRemoval } from './use-optional-field-removal';

type RevealInputs = Pick<
  Parameters<typeof useFieldReveal>[0],
  | 'isSavedTransaction'
  | 'isTransferTx'
  | 'isLoanDestination'
  | 'isAttachmentsAvailable'
  | 'isRefundAvailable'
  | 'isRefundLinked'
  | 'isOptionalFieldEnabled'
  | 'onLinkRefund'
>;

/** One registration order, owned by the active transaction entry (not any mobile/desktop mount). */
export function useTransactionOptionalDetails({
  form,
  pendingAttachments,
  isMobileView,
  isFormFieldsDisabled,
  t,
  isSavedTransaction,
  isTransferTx,
  isLoanDestination,
  isAttachmentsAvailable,
  isRefundAvailable,
  isRefundLinked,
  isOptionalFieldEnabled,
  onLinkRefund,
}: RevealInputs & {
  form: Ref<UI_FORM_STRUCT>;
  pendingAttachments: Ref<File[]>;
  isMobileView: Readonly<Ref<boolean>>;
  isFormFieldsDisabled: Readonly<Ref<boolean>>;
  t: ReturnType<typeof useI18n>['t'];
}) {
  const { isAddDetailOpen, selectDetail, restoreDetailFocus, onReveal, revealOptionalField, cancelPendingReveal } =
    useDetailReveal({ isMobileView });

  const {
    shown: shownFields,
    chips: addFieldChips,
    hide: hideOptionalField,
  } = useFieldReveal({
    form,
    hasPendingAttachments: () => pendingAttachments.value.length > 0,
    isMobileView,
    isSavedTransaction,
    isTransferTx,
    isLoanDestination,
    isAttachmentsAvailable,
    isRefundAvailable,
    isRefundLinked,
    isOptionalFieldEnabled,
    onLinkRefund,
    onReveal,
  });

  const {
    optionalFieldNames,
    pendingOptionalRemoval,
    isOptionalRemovalConfirmOpen,
    visibleExtraFields,
    requestedOptionalName,
    requestOptionalRemoval,
    confirmOptionalRemoval,
  } = useOptionalFieldRemoval({ form, pendingAttachments, shownFields, hideOptionalField, isFormFieldsDisabled, t });
  return {
    isAddDetailOpen,
    selectDetail,
    restoreDetailFocus,
    revealOptionalField,
    cancelPendingReveal,
    shownFields,
    addFieldChips,
    optionalFieldNames,
    pendingOptionalRemoval,
    isOptionalRemovalConfirmOpen,
    visibleExtraFields,
    requestedOptionalName,
    requestOptionalRemoval,
    confirmOptionalRemoval,
  };
}
