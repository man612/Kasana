import { OUT_OF_WALLET_ACCOUNT_MOCK } from '@/common/const';
import AccountSelectField from '@/components/fields/account-select-field.vue';
import {
  ACCESS_SOURCES,
  ACCOUNT_STATUSES,
  SHARE_PERMISSIONS,
  TRANSACTIONS_WRITE_SCOPES,
  TRANSACTION_TYPES,
  type AccountModel,
  type RecordId,
} from '@bt/shared/types';
import { ACCOUNTS } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import AccountField from './account-field.vue';

const viewport = vi.hoisted(() => ({ mobile: false }));
vi.mock('@/composable/window-breakpoints', async (load) => {
  const { computed } = await import('vue');
  return {
    ...(await load<typeof import('@/composable/window-breakpoints')>()),
    useWindowBreakpoints: () => computed(() => viewport.mobile),
  };
});
vi.mock('@/composable/use-account-dropdown-prefs', async (load) => {
  const { ref } = await import('vue');
  return {
    ...(await load<typeof import('@/composable/use-account-dropdown-prefs')>()),
    useAccountDropdownPrefs: () => ({ showArchivedInDropdowns: ref(false), defaultAccountId: ref(null) }),
  };
});

const fixtureAccount = (tail: string, name: string): AccountModel => ({
  ...ACCOUNTS[0]!,
  id: `10abcdef-1234-4abc-8000-${tail.padStart(12, '0')}` as RecordId,
  name,
  status: ACCOUNT_STATUSES.active,
  currencyCode: 'USD',
});
const source = fixtureAccount('11', 'Source wallet');
const ownedDestination = fixtureAccount('20', 'Allowed destination');
const disappearingDestination = fixtureAccount('21', 'Previous destination');
const sharedSource: AccountModel = {
  ...fixtureAccount('12', 'Shared wallet'),
  share: {
    owner: { id: 99, username: 'fixture-owner', avatar: null },
    isOwner: false,
    accessSource: ACCESS_SOURCES.share,
    permission: SHARE_PERMISSIONS.write,
    policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.own },
  },
};

const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup({
  mobile,
  transfer = true,
  linking = false,
  accounts = [source, sharedSource],
}: {
  mobile: boolean;
  transfer?: boolean;
  linking?: boolean;
  accounts?: AccountModel[];
}) {
  viewport.mobile = mobile;
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    missingWarn: false,
    fallbackWarn: false,
    messages: {
      en: {
        common: { outOfWallet: 'Outside wallet' },
        dialogs: {
          manageTransaction: {
            form: {
              accountLabel: 'Account',
              fromAccountLabel: 'Origin account',
              toAccountLabel: 'Target account',
              selectAccountPlaceholder: 'Choose account',
              destinationTypeAccount: 'Wallet',
              destinationTypePortfolio: 'Portfolio',
              destinationTypeLoan: 'Loan',
              toLoanLabel: 'Target loan',
              noLoansExist: 'No loans',
              noAccountExists: 'No source accounts',
              outOfWalletDocsLink: 'Outside-wallet help',
            },
          },
        },
        fields: { select: { searchPlaceholder: 'Search choices' }, accountSelect: { empty: 'No accounts to select' } },
      },
    },
  });
  const view = mount(AccountField, {
    attachTo: document.body,
    props: {
      isTransferTransaction: transfer,
      transactionType: TRANSACTION_TYPES.expense,
      isTransactionLinking: linking,
      account: accounts[0] ?? null,
      accounts,
      filteredAccounts: [ownedDestination],
      showTargetAmount: true,
    },
    slots: {
      'account-label-right': '<span data-test="label-allocation">Fallback planned control</span>',
      'account-field-right': '<span data-test="field-allocation">Inline planned control</span>',
      'account-target-amount': '<span data-test="target-amount">Parent amount</span>',
      'destination-bottom': '<span data-test="destination-bottom">Parent destination help</span>',
    },
    global: {
      plugins: [i18n],
      stubs: { CreateAccountDialog: { template: '<span><slot /></span>' } },
    },
  });
  cleanup.push(() => view.unmount());
  const picker = () => document.querySelector<HTMLElement>('[data-test="account-select-dialog"]');
  const trigger = (label: string) =>
    view.get<HTMLButtonElement>(`button[data-test="account-select-trigger"][aria-label="${label}"]`);
  const option = (name: string) =>
    [...(picker()?.querySelectorAll<HTMLButtonElement>('button[aria-pressed]') ?? [])].find((button) =>
      [...button.querySelectorAll('span')].some((part) => part.textContent?.trim() === name),
    );
  return { view, picker, trigger, option };
}

it('uses the supplied mobile source and target universes; focus starts at the origin heading', async () => {
  const { view, picker, trigger, option } = setup({ mobile: true });
  const origin = trigger('Origin account');
  origin.element.focus();
  expect(document.activeElement).toBe(origin.element);
  await origin.trigger('click');
  await vi.waitFor(() => expect(picker()).not.toBeNull());
  const heading = picker()!.querySelector<HTMLElement>('[tabindex="-1"]:has(h2)')!;
  await vi.waitFor(() => expect(document.activeElement).toBe(heading));
  expect(heading.querySelector('h2')?.textContent).toBe('Origin account');
  expect(option(source.name)).toBeDefined();
  expect(option('Shared wallet (shared by @fixture-owne…)')).toBeDefined();
  expect(option(ownedDestination.name)).toBeUndefined();

  await view.setProps({ accounts: [source] });
  await vi.waitFor(() => expect(option('Shared wallet (shared by @fixture-owne…)')).toBeUndefined());
  expect(option(source.name)).toBeDefined();
  option(source.name)!.click();
  await vi.waitFor(() => expect(picker()).toBeNull());
  expect(view.emitted('update:account')).toEqual([[source]]);
  expect(view.emitted('update:to-account')).toBeUndefined();

  await view.setProps({
    account: OUT_OF_WALLET_ACCOUNT_MOCK,
    filteredAccounts: [ownedDestination, disappearingDestination],
  });
  const target = trigger('Target account');
  await target.trigger('click');
  await vi.waitFor(() => expect(picker()).not.toBeNull());
  expect(option(source.name)).toBeUndefined();
  expect(option('Outside wallet')).toBeUndefined();
  expect(option(disappearingDestination.name)).toBeDefined();

  const search = picker()!.querySelector<HTMLInputElement>('[data-test="account-select-search"]')!;
  search.value = 'destination';
  search.dispatchEvent(new Event('input', { bubbles: true }));
  await vi.waitFor(() => expect(option(ownedDestination.name)).toBeDefined());
  await view.setProps({ filteredAccounts: [ownedDestination] });
  await vi.waitFor(() => expect(option(disappearingDestination.name)).toBeUndefined());
  option(ownedDestination.name)!.click();
  await vi.waitFor(() => expect(picker()).toBeNull());
  expect(view.emitted('update:to-account')).toEqual([[ownedDestination]]);
  expect(view.emitted('update:account')).toHaveLength(1);
  await view.setProps({ fromAccountDisabled: true });
  expect(trigger('Origin account').element.disabled).toBe(true);
  expect(trigger('Target account').element.disabled).toBe(false);
});

it('keeps desktop destination-kind, origin, target and global locks independent', async () => {
  const { view } = setup({ mobile: false });
  const selectors = () => view.findAllComponents(AccountSelectField);
  const sourcePicker = () => selectors()[0]!;
  const targetPicker = () => selectors()[1]!;
  expect(sourcePicker().props('accounts')).toEqual([source, sharedSource]);
  expect(targetPicker().props('accounts')).toEqual([ownedDestination]);
  expect(sourcePicker().props('includeOutOfWallet')).toBe(true);
  expect(targetPicker().props('includeOutOfWallet')).toBe(true);
  expect(view.get('[data-test=target-amount]').text()).toBe('Parent amount');

  await view.setProps({ account: OUT_OF_WALLET_ACCOUNT_MOCK, destinationTypeDisabled: true });
  expect(sourcePicker().props('disabled')).toBe(false);
  expect(targetPicker().props('disabled')).toBe(false);
  expect(targetPicker().props('includeOutOfWallet')).toBe(false);
  expect(
    view
      .findAll('button')
      .filter((button) => ['Wallet', 'Portfolio', 'Loan'].includes(button.text()))
      .map((button) => button.attributes('disabled')),
  ).toEqual(['', '', '']);

  await view.setProps({ fromAccountDisabled: true, destinationTypeDisabled: false });
  expect(sourcePicker().props('disabled')).toBe(true);
  expect(targetPicker().props('disabled')).toBe(false);
  await view.setProps({ fromAccountDisabled: false, toAccountDisabled: true });
  expect(sourcePicker().props('disabled')).toBe(false);
  expect(targetPicker().props('disabled')).toBe(true);
  await view.setProps({ disabled: true, toAccountDisabled: false });
  expect(sourcePicker().props('disabled')).toBe(true);
  expect(targetPicker().props('disabled')).toBe(true);
  expect(view.emitted('update:account')).toBeUndefined();
  expect(view.emitted('update:to-account')).toBeUndefined();
  expect(view.emitted('update:destination-type')).toBeUndefined();
});

it('keeps the no-account desktop fallback and does not show destination choices on an already linked transfer', async () => {
  const { view } = setup({ mobile: false, linking: true });
  expect(view.findAllComponents(AccountSelectField)).toHaveLength(1);
  expect(view.findComponent(AccountSelectField).props('includeOutOfWallet')).toBe(false);
  expect(view.find('[data-test=target-amount]').exists()).toBe(false);
  expect(view.find('[data-test=destination-bottom]').exists()).toBe(false);
  expect(view.find('[data-test=field-allocation]').exists()).toBe(true);
  expect(view.find('[data-test=label-allocation]').exists()).toBe(false);

  await view.setProps({ accounts: [], account: null });
  expect(view.findComponent(AccountSelectField).exists()).toBe(false);
  expect(view.get<HTMLInputElement>('input').element.value).toBe('No source accounts');
  expect(view.get('input').attributes('readonly')).toBeDefined();
  expect(view.find('[data-test=field-allocation]').exists()).toBe(false);
  expect(view.get('[data-test=label-allocation]').text()).toBe('Fallback planned control');
  expect(view.emitted('update:account')).toBeUndefined();
});
