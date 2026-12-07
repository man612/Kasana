// Source-only complement to the mandatory public identity audit.
export function checkBankIntegrationIdentity({ read, exists }) {
  const failures = [];
  const root = 'packages/frontend/src/';
  const integration = root + 'pages/accounts/integrations/';
  for (const file of [
    integration + 'components/enable-banking-connector.vue',
    integration + 'components/enable-banking/instructions-dialog.vue',
    integration + 'components/akahu-connector.vue',
    integration + 'components/monobank-connector.vue',
    integration + 'components/simplefin-connector.vue',
    integration + 'components/walutomat-connector.vue',
    integration + 'components/walutomat/instructions-dialog.vue',
    integration + 'components/lunchflow-connector.vue',
    integration + 'components/reconnect-confirmation-dialog.vue',
    root + 'pages/bank-callback.vue',
  ]) {
    if (exists(file)) failures.push(`${file}: retired integration setup source must not return`);
  }
  // Mandatory reads intentionally fail if retained source is missing.
  const catalog = read(root + 'common/const/bank-providers.ts');
  const dialog = read(integration + 'components/add-integration-dialog.vue');
  const details = read(integration + 'details.vue');
  const api = read(root + 'api/bank-data-providers.ts');
  const routes = read(root + 'routes/index.ts');
  const routeNames = read(root + 'routes/constants.ts');
  read(integration + 'components/shared/instructions-dialog.vue');
  const order = catalog.match(/export const PROVIDER_DISPLAY_ORDER:[^=]+=\s*\[([\s\S]*?)\];/)?.[1];
  if (order?.replace(/\s/g, '') !== '') {
    failures.push('No retired or inactive bank provider may be selectable');
  }
  if (!/export const isSelectableBankProvider = \(providerType: string\): boolean =>\s*PROVIDER_DISPLAY_ORDER\.includes\(providerType\);/.test(catalog)) {
    failures.push('Integration selection must fail closed against the setup allowlist');
  }
  if (/Connector|connectProvider|handleSelectProvider|connect-provider|PlanRestricted|credentials/.test(dialog) ||
      !dialog.includes('pages.integrations.addDialog.indonesiaNotice')) {
    failures.push('Bank setup must be a notice only, without credential or provider selection entrypoints');
  }
  if (/buildProviderCredentials|updateCredentialsMutation|syncNowMutation|syncAccountsMutation|getAvailableAccounts|ConnectAccountsDialog/.test(details)) {
    failures.push('Bank connection details must not offer provider sync or credential renewal');
  }
  for (const locale of ['en', 'id']) {
    const labelPath = root + `i18n/locales/chunks/${locale}/pages/account-integrations.json`;
    const notice = JSON.parse(read(labelPath)).pages.integrations.addDialog;
    if (!notice.indonesiaNoticeTitle?.trim() || !notice.indonesiaNotice?.trim()) {
      failures.push(`${labelPath}: missing unavailable-integration notice`);
    }
  }
  if (/completeEnableBankingOAuth|getEnableBankingCountries|getEnableBankingBanks|reauthorizeConnection/.test(api) ||
      /pendingEnableBankingConnectionId|ReconnectConfirmationDialog|handleReconnect/.test(details) ||
      /bank-callback|bankCallback/.test(routes + routeNames)) {
    failures.push('Retired Enable Banking browser OAuth/catalog entrypoint must not return');
  }
  return failures;
}
