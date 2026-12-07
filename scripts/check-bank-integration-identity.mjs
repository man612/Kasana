// Source-only complement to the mandatory public identity audit.
export function checkBankIntegrationIdentity({ read, exists }) {
  const failures = [];
  const root = 'packages/frontend/src/';
  const integration = root + 'pages/accounts/integrations/';
  const active = [
    ['LUNCHFLOW', 'lunchflow', 'Lunch Flow', 'lunchflow-connector.vue', 'LunchFlowConnector'],
    ['SIMPLEFIN', 'simplefin', 'SimpleFIN', 'simplefin-connector.vue', 'SimplefinConnector'],
    ['MONOBANK', 'monobank', 'Monobank', 'monobank-connector.vue', 'MonobankConnector'],
    ['WALUTOMAT', 'walutomat', 'Walutomat', 'walutomat-connector.vue', 'WalutomatConnector'],
  ];
  for (const file of [
    integration + 'components/enable-banking-connector.vue',
    integration + 'components/enable-banking/instructions-dialog.vue',
    integration + 'components/akahu-connector.vue',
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
  read(integration + 'components/walutomat/instructions-dialog.vue');
  const order = catalog.match(/export const PROVIDER_DISPLAY_ORDER:[^=]+=\s*\[([\s\S]*?)\];/)?.[1];
  const expectedOrder = active.map(([type]) => `BANK_PROVIDER_TYPE.${type},`).join('');
  if (order?.replace(/\s/g, '') !== expectedOrder) {
    failures.push('Integration setup allowlist changed: review retirement and retained entries explicitly');
  }
  if (!/export const isSelectableBankProvider = \(providerType: string\): boolean =>\s*PROVIDER_DISPLAY_ORDER\.includes\(providerType\);/.test(catalog)) {
    failures.push('Integration selection must fail closed against the setup allowlist');
  }
  if (!dialog.includes('.filter((provider) => isSelectableBankProvider(provider.type))') ||
      !dialog.includes('if (!isSelectableBankProvider(providerType)) return;')) {
    failures.push('Integration discovery and selection must both enforce the setup allowlist');
  }
  for (const [type, key, , file, component] of active) {
    read(integration + 'components/' + file);
    if (!dialog.includes(`<${component}`) ||
        !dialog.includes(`selectedProviderType === BANK_PROVIDER_TYPE.${type}`) ||
        !catalog.includes(`nameKey: 'pages.integrations.providers.${key}.name'`) ||
        !catalog.includes(`descriptionKey: 'pages.integrations.providers.${key}.description'`)) {
      failures.push(`Missing retained integration setup or labels: ${type}`);
    }
  }
  for (const locale of ['en', 'id']) {
    const labelPath = root + `i18n/locales/chunks/${locale}/pages/account-integrations.json`;
    const labels = JSON.parse(read(labelPath)).pages.integrations.providers;
    for (const [, key, name] of active) {
      if (labels?.[key]?.name !== name || typeof labels[key].description !== 'string' || !labels[key].description.trim()) {
        failures.push(`${labelPath}: missing or changed retained integration label ${key}`);
      }
    }
  }
  if (/EnableBankingConnector|AkahuConnector|BANK_PROVIDER_TYPE\.(ENABLE_BANKING|AKAHU)/.test(dialog)) {
    failures.push('Retired providers must not surface in the setup dialog');
  }
  if (/completeEnableBankingOAuth|getEnableBankingCountries|getEnableBankingBanks|reauthorizeConnection/.test(api) ||
      /pendingEnableBankingConnectionId|ReconnectConfirmationDialog|handleReconnect/.test(details) ||
      /bank-callback|bankCallback/.test(routes + routeNames)) {
    failures.push('Retired Enable Banking browser OAuth/catalog entrypoint must not return');
  }
  return failures;
}
