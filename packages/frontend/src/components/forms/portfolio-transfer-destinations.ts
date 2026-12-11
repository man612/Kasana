import type { TransferContext, TransferType } from '@/composable/data-queries/portfolio-transfers';
import type { AccountModel, PortfolioModel, UserCurrencyModel } from '@bt/shared/types';
import { type Ref, computed } from 'vue';

export interface PortfolioTransferDraft {
  fromPortfolio: PortfolioModel | null;
  toPortfolio: PortfolioModel | null;
  fromAccount: AccountModel | null;
  toAccount: AccountModel | null;
  transferTypeOption: { value: TransferType; label: string } | null;
  amount: string;
  selectedCurrency: UserCurrencyModel | null;
  date: Date;
  description: string;
}

type SelectedEndpoints = Pick<PortfolioTransferDraft, 'fromPortfolio' | 'toPortfolio' | 'fromAccount' | 'toAccount'>;

/** Projects choices from the authoritative form; does not set a source, destination or transfer type. */
export function usePortfolioTransferDestinations({
  getContext,
  transferType,
  form,
  portfolios,
  txTargetableAccountsActiveFirst,
}: {
  getContext: () => TransferContext;
  transferType: Readonly<Ref<TransferType>>;
  form: Readonly<SelectedEndpoints>;
  portfolios: Readonly<Ref<readonly PortfolioModel[] | undefined>>;
  txTargetableAccountsActiveFirst: Readonly<Ref<readonly AccountModel[]>>;
}) {
  // Available options based on transfer type and selections
  const availableFromPortfolios = computed(() => {
    if (getContext() === 'account') return [];
    return portfolios.value?.filter((p) => p.id !== form.toPortfolio?.id) || [];
  });

  const availableToPortfolios = computed(() => {
    if (transferType.value === 'portfolio-to-account') return [];
    return portfolios.value?.filter((p) => p.id !== form.fromPortfolio?.id) || [];
  });

  const availableFromAccounts = computed(() => {
    if (getContext() === 'portfolio') return [];
    if (transferType.value !== 'account-to-portfolio') return [];
    return txTargetableAccountsActiveFirst.value.filter((a) => a.id !== form.toAccount?.id);
  });

  const availableToAccounts = computed(() => {
    if (transferType.value === 'portfolio-to-portfolio' || transferType.value === 'account-to-portfolio') return [];
    return txTargetableAccountsActiveFirst.value.filter((a) => a.id !== form.fromAccount?.id);
  });

  // Field visibility based on context and transfer type
  const showFromPortfolio = computed(
    () =>
      getContext() === 'portfolio' &&
      (transferType.value === 'portfolio-to-portfolio' || transferType.value === 'portfolio-to-account'),
  );

  const showToPortfolio = computed(
    () => transferType.value === 'portfolio-to-portfolio' || transferType.value === 'account-to-portfolio',
  );

  const showFromAccount = computed(() => getContext() === 'account' && transferType.value === 'account-to-portfolio');

  const showToAccount = computed(() => transferType.value === 'portfolio-to-account');
  return {
    availableFromPortfolios,
    availableToPortfolios,
    availableFromAccounts,
    availableToAccounts,
    showFromPortfolio,
    showToPortfolio,
    showFromAccount,
    showToAccount,
  };
}
