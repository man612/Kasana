import { useAccountDropdownPrefs } from '@/composable/use-account-dropdown-prefs';
import { ROUTES_NAMES } from '@/routes/constants';
import { ACCOUNT_CATEGORIES, type AccountModel, type TransactionModel } from '@bt/shared/types';
import { type Ref, onMounted, watch } from 'vue';
import type { RouteLocationNormalizedLoaded } from 'vue-router';

import type { TransactionPrefill, UI_FORM_STRUCT } from '../types';
import { captureHydratedTransferPair, type HydratedTransferPair } from '../utils/prepare-transfer-metadata-update';
import { prepopulateForm } from '../utils/prepopulate-transaction-form';
import { resolveAccountPaymentType } from '../utils/resolve-account-payment-type';
import type { TransferDestinationType } from './transfer-form';

type HydrationSources = Parameters<typeof prepopulateForm>[0];

export function useTransactionFormHydration({
  form,
  transaction,
  oppositeTransaction,
  hasPrepopulated,
  isAccountsFetched,
  isInitialRefundsDataLoaded,
  isCategoriesReady,
  txTargetableSourceAccountsActiveFirst,
  route,
  initialPrefill,
  defaultPaymentType,
  applyCategoryTags,
  accountsRecord,
  effectiveCategoriesMap,
  effectiveFormattedCategories,
  systemCurrencies,
  initialRefundsFormSlice,
  transferDestinationType,
  onHydratedTransferPair,
}: {
  form: Ref<UI_FORM_STRUCT>;
  transaction: Readonly<Ref<TransactionModel | undefined>>;
  oppositeTransaction: Readonly<Ref<TransactionModel | undefined>>;
  hasPrepopulated: Ref<boolean>;
  isAccountsFetched: Readonly<Ref<boolean>>;
  isInitialRefundsDataLoaded: Readonly<Ref<boolean>>;
  isCategoriesReady: Readonly<Ref<boolean>>;
  txTargetableSourceAccountsActiveFirst: Readonly<Ref<AccountModel[]>>;
  route: Pick<RouteLocationNormalizedLoaded, 'name' | 'params'>;
  initialPrefill?: TransactionPrefill;
  defaultPaymentType: Readonly<Ref<UI_FORM_STRUCT['paymentType']>>;
  applyCategoryTags: (args: { category: UI_FORM_STRUCT['category'] }) => void;
  accountsRecord: Readonly<Ref<HydrationSources['accounts']>>;
  effectiveCategoriesMap: Readonly<Ref<HydrationSources['categories']>>;
  effectiveFormattedCategories: Readonly<Ref<HydrationSources['formattedCategories']>>;
  systemCurrencies: Readonly<Ref<HydrationSources['systemCurrencies']>>;
  initialRefundsFormSlice: Readonly<Ref<Pick<UI_FORM_STRUCT, 'refundsTx' | 'refundedByTxs'>>>;
  transferDestinationType: Ref<TransferDestinationType>;
  onHydratedTransferPair: (pair: HydratedTransferPair | undefined) => void;
}) {
  // Hydrate the transaction and its saved refund links together. The draft takes its
  // baseline when prepopulation completes, so neither request may finish the draft alone.
  const { resolveDefaultAccount } = useAccountDropdownPrefs();
  const prepopulateIfReady = () => {
    if (hasPrepopulated.value) return;
    // Wait for the first accounts fetch: the query serves `placeholderData: []` until then, and
    // latching on that empty list leaves the account permanently unresolved.
    if (!isAccountsFetched.value || !isInitialRefundsDataLoaded.value) return;
    if (!transaction.value) {
      const accounts = txTargetableSourceAccountsActiveFirst.value;
      // On an account page the open account wins over the favorite one.
      const pageAccount =
        route.name === ROUTES_NAMES.account ? accounts.find((account) => account.id === route.params.id) : undefined;
      form.value.account = pageAccount ?? resolveDefaultAccount({ accounts });
      Object.assign(form.value, initialPrefill);
      form.value.paymentType =
        initialPrefill?.paymentType ??
        resolveAccountPaymentType({ account: form.value.account, fallback: defaultPaymentType.value });
      form.value.paymentTypeUserTouched = !!initialPrefill?.paymentType;
      // Keeps the payee auto-fill from replacing a prefilled category.
      form.value.categoryUserTouched = !!initialPrefill?.category;
      // A prefilled category arrives with the tag list its source already settled on.
      if (!initialPrefill?.category) applyCategoryTags({ category: form.value.category });
    } else {
      if (!isCategoriesReady.value) return;
      const data = prepopulateForm({
        transaction: transaction.value,
        oppositeTransaction: oppositeTransaction.value,
        accounts: accountsRecord.value,
        categories: effectiveCategoriesMap.value,
        formattedCategories: effectiveFormattedCategories.value,
        systemCurrencies: systemCurrencies.value,
      });
      if (data) {
        form.value = { ...data, ...initialRefundsFormSlice.value };
        onHydratedTransferPair(
          captureHydratedTransferPair({
            transaction: transaction.value,
            oppositeTransaction: oppositeTransaction.value,
            form: form.value,
          }),
        );
      }
    }
    // A loan destination switches the picker to the Loan pill so it matches the account.
    if (form.value.toAccount?.accountCategory === ACCOUNT_CATEGORIES.loan) {
      transferDestinationType.value = 'loan';
    }
    hasPrepopulated.value = true;
  };

  onMounted(prepopulateIfReady);
  watch([isCategoriesReady, isAccountsFetched, isInitialRefundsDataLoaded], prepopulateIfReady);
}
