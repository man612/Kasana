import type { FormattedCategory } from '@/common/types';
import { useAccountCategories } from '@/composable/data-queries/categories';
import { useAccountAccess } from '@/composable/use-account-access';
import type { AccountModel, CategoryModel, TransactionModel } from '@bt/shared/types';
import { computed, type Ref } from 'vue';

import type { UI_FORM_STRUCT } from '../types';

interface TransactionEditorScopeOptions {
  transaction: Readonly<Ref<TransactionModel | undefined>>;
  form: Readonly<Ref<UI_FORM_STRUCT>>;
  accountsRecord: Readonly<Ref<Record<string, AccountModel>>>;
  formattedCategories: Readonly<Ref<FormattedCategory[]>>;
  categoriesMap: Readonly<Ref<Record<string, CategoryModel>>>;
  isFormCreation: Readonly<Ref<boolean>>;
  currentUser: Readonly<Ref<{ id: number } | null | undefined>>;
}

/** Resolves the edit/create account's local scope; the host still owns lazy permission and draft hydration. */
export function useTransactionEditorScope({
  transaction,
  form,
  accountsRecord,
  formattedCategories,
  categoriesMap,
  isFormCreation,
  currentUser,
}: TransactionEditorScopeOptions) {
  // Resolve the account whose share state drives auth + category routing. In edit mode
  // it's the tx's parent account (immutable in this dialog); in create mode it's whatever
  // the user has currently picked in the account-field.
  const resolvedAccountId = computed(() => {
    if (transaction.value) return transaction.value.accountId;
    return form.value.account?.id ?? null;
  });
  const resolvedAccount = computed(() =>
    resolvedAccountId.value != null ? accountsRecord.value[resolvedAccountId.value] : undefined,
  );
  const {
    share: accountShare,
    isSharedWithCaller: isAccountSharedWithCaller,
    canMutateTx,
  } = useAccountAccess(resolvedAccount);

  const sharedAccountCategories = useAccountCategories({
    accountId: () => resolvedAccountId.value ?? undefined,
    enabled: isAccountSharedWithCaller,
  });

  const effectiveFormattedCategories = computed(() =>
    isAccountSharedWithCaller.value ? sharedAccountCategories.formatted.value : formattedCategories.value,
  );
  const effectiveCategoriesMap = computed(() =>
    isAccountSharedWithCaller.value ? sharedAccountCategories.map.value : categoriesMap.value,
  );

  // Treat both success and error as terminal so a failed fetch unblocks the form (the
  // composable surfaces the error via toast). Without the `isError` branch, prepopulation
  // would hang and the dialog would render a permanently-blank edit form on transient
  // network failures.
  const isCategoriesReady = computed(
    () =>
      !isAccountSharedWithCaller.value ||
      sharedAccountCategories.isSuccess.value ||
      sharedAccountCategories.isError.value,
  );
  // Until a shared account's categories load, the selected category may belong to another owner.
  const isSubmitBlocked = computed(() => isFormCreation.value && !isCategoriesReady.value);
  const canMutateCurrentTx = computed(() => canMutateTx(transaction.value, currentUser.value?.id));

  return {
    resolvedAccountId,
    resolvedAccount,
    accountShare,
    isAccountSharedWithCaller,
    sharedAccountCategories,
    effectiveFormattedCategories,
    effectiveCategoriesMap,
    isCategoriesReady,
    isSubmitBlocked,
    canMutateCurrentTx,
  };
}
