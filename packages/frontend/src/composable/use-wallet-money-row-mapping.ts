import type { BudgetBakersWalletAccountMapping, CategoryMappingConfig, MsMoneyAccountMapping } from '@bt/shared/types';
import { computed, type Ref } from 'vue';

/**
 * Wallet and MS Money share this editable account shape, but not the import
 * lifecycle. An unselected link has an explicit undefined target; the wire
 * contracts require a string. Balances are decimals, with null meaning no
 * explicit post-import balance.
 */
export type WalletMoneyAccountFormValue =
  | { action: 'create-new'; currencyCode: string; currentBalance: number | null }
  | { action: 'link-existing'; accountId: string | undefined }
  | { action: 'skip' };

/** Keyed by the source account's verbatim originalName. */
export type WalletMoneyAccountFormMapping = Record<string, WalletMoneyAccountFormValue>;

/**
 * Bind the common row actions to caller-owned refs, including after a parse or
 * reset replaces their values. The caller owns currency derivation, resolve
 * validity, category keys/serialization and all import lifecycle policy.
 */
export function useWalletMoneyRowMapping({
  accountMapping,
  categoryMapping,
  toCreateAccount,
}: {
  accountMapping: Ref<WalletMoneyAccountFormMapping>;
  categoryMapping: Ref<CategoryMappingConfig>;
  toCreateAccount: (name: string) => WalletMoneyAccountFormValue;
}) {
  const skippedAccountNames = computed(() =>
    Object.entries(accountMapping.value)
      .filter(([, value]) => value.action === 'skip')
      .map(([name]) => name),
  );

  function setAccountAction({ name, action }: { name: string; action: 'create-new' | 'link-existing' | 'skip' }): void {
    if (action === 'create-new') {
      accountMapping.value[name] = toCreateAccount(name);
    } else if (action === 'link-existing') {
      accountMapping.value[name] = { action: 'link-existing', accountId: undefined };
    } else {
      accountMapping.value[name] = { action: 'skip' };
    }
  }

  /** Clearing the picker returns to the unselected link state. */
  function setAccountTarget({ name, accountId }: { name: string; accountId: string }): void {
    accountMapping.value[name] = { action: 'link-existing', accountId: accountId || undefined };
  }

  /** Keep the existing create-new row live; do not touch other actions. */
  function setAccountCurrentBalance({ name, currentBalance }: { name: string; currentBalance: number | null }): void {
    const existing = accountMapping.value[name];
    if (existing?.action === 'create-new') {
      existing.currentBalance = currentBalance;
    }
  }

  function setCategoryAction({ name, action }: { name: string; action: 'create-new' | 'link-existing' }): void {
    if (action === 'create-new') {
      categoryMapping.value[name] = { action: 'create-new' };
    } else {
      categoryMapping.value[name] = { action: 'link-existing', categoryId: '' };
    }
  }

  function setCategoryTarget({ name, categoryId }: { name: string; categoryId: string }): void {
    categoryMapping.value[name] = { action: 'link-existing', categoryId };
  }

  /** Both format-specific wire contracts have the same account shape. */
  function toWireAccountMapping(): BudgetBakersWalletAccountMapping & MsMoneyAccountMapping {
    const wire: BudgetBakersWalletAccountMapping & MsMoneyAccountMapping = {};
    for (const [name, value] of Object.entries(accountMapping.value)) {
      if (value.action === 'link-existing') {
        if (value.accountId === undefined) {
          throw new Error(`Account "${name}" is set to link to an existing account but no target was selected.`);
        }
        wire[name] = { action: 'link-existing', accountId: value.accountId };
      } else {
        wire[name] = value;
      }
    }
    return wire;
  }

  return {
    skippedAccountNames,
    setAccountAction,
    setAccountTarget,
    setAccountCurrentBalance,
    setCategoryAction,
    setCategoryTarget,
    toWireAccountMapping,
  };
}
