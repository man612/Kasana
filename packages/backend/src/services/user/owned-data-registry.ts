import { connection } from '@models/index';
import { Model, type ModelStatic } from 'sequelize';

type AnyModel = ModelStatic<Model>;
const models = connection.sequelize.models;

type OwnedDataScope =
  | { strategy: 'root' }
  | { strategy: 'userColumn'; column: 'userId' | 'ownerUserId' }
  | { strategy: 'viaParent'; fk: string; parent: string };

interface OwnedDataTable<Name extends string = string> {
  name: Name;
  model: AnyModel;
  tier: number;
  scope: OwnedDataScope;
}

/**
 * Explicit ownership/cascade classification. The order is the former verified
 * dependency order, not an archive schema. Wipe traverses it in reverse.
 * User identity is retained; shared and creator-scoped rows have separate
 * lifecycle handling. No archive parser, restore mode or secret metadata.
 */
const TABLE_DEFS = [
  { name: 'user', model: models.Users, tier: 1, scope: { strategy: 'root' } },
  { name: 'user-settings', model: models.UserSettings, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'users-currencies', model: models.UsersCurrencies, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'categories', model: models.Categories, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'tags', model: models.Tags, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'payees', model: models.Payees, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'tag-reminders', model: models.TagReminders, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'payee-ignored-names', model: models.PayeeIgnoredNames, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'notifications', model: models.Notifications, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'venture-platforms', model: models.VenturePlatforms, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'bank-data-provider-connections', model: models.BankDataProviderConnections, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'account-groups', model: models.AccountGroup, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'transaction-automations', model: models.TransactionAutomations, tier: 2, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'accounts', model: models.Accounts, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'account-groupings', model: models.AccountGrouping, tier: 3, scope: { strategy: 'viaParent', fk: 'accountId', parent: 'accounts' } },
  { name: 'subscriptions', model: models.Subscriptions, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'transaction-templates', model: models.TransactionTemplates, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'payee-aliases', model: models.PayeeAliases, tier: 3, scope: { strategy: 'viaParent', fk: 'payeeId', parent: 'payees' } },
  { name: 'payee-tags', model: models.PayeeTags, tier: 3, scope: { strategy: 'viaParent', fk: 'payeeId', parent: 'payees' } },
  { name: 'category-tags', model: models.CategoryTags, tier: 3, scope: { strategy: 'viaParent', fk: 'categoryId', parent: 'categories' } },
  { name: 'user-exchange-rates', model: models.UserExchangeRates, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'portfolios', model: models.Portfolios, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'venture-deals', model: models.VentureDeals, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'vehicles', model: models.Vehicles, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'loan-details', model: models.LoanDetails, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'transaction-groups', model: models.TransactionGroups, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'trackers', model: models.Trackers, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'import-batches', model: models.ImportBatches, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'budget-plans', model: models.BudgetPlans, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'goals', model: models.Goals, tier: 3, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'transactions', model: models.Transactions, tier: 4, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'balances', model: models.Balances, tier: 4, scope: { strategy: 'viaParent', fk: 'accountId', parent: 'accounts' } },
  { name: 'holdings', model: models.Holdings, tier: 4, scope: { strategy: 'viaParent', fk: 'portfolioId', parent: 'portfolios' } },
  { name: 'investment-transactions', model: models.InvestmentTransaction, tier: 4, scope: { strategy: 'viaParent', fk: 'portfolioId', parent: 'portfolios' } },
  { name: 'portfolio-balances', model: models.PortfolioBalances, tier: 4, scope: { strategy: 'viaParent', fk: 'portfolioId', parent: 'portfolios' } },
  { name: 'portfolio-transfers', model: models.PortfolioTransfers, tier: 4, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'venture-events', model: models.VentureEvents, tier: 4, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'subscription-candidates', model: models.SubscriptionCandidates, tier: 4, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'import-batch-account-effects', model: models.ImportBatchAccountEffects, tier: 4, scope: { strategy: 'viaParent', fk: 'importBatchId', parent: 'importBatches' } },
  { name: 'budget-line-groups', model: models.BudgetLineGroups, tier: 4, scope: { strategy: 'viaParent', fk: 'planId', parent: 'budgetPlans' } },
  { name: 'budget-periods', model: models.BudgetPeriods, tier: 4, scope: { strategy: 'viaParent', fk: 'planId', parent: 'budgetPlans' } },
  { name: 'budget-plan-accounts', model: models.BudgetPlanAccounts, tier: 4, scope: { strategy: 'viaParent', fk: 'planId', parent: 'budgetPlans' } },
  { name: 'goal-accounts', model: models.GoalAccounts, tier: 4, scope: { strategy: 'viaParent', fk: 'goalId', parent: 'goals' } },
  { name: 'tracker-lines', model: models.TrackerLines, tier: 4, scope: { strategy: 'viaParent', fk: 'trackerId', parent: 'trackers' } },
  { name: 'transaction-splits', model: models.TransactionSplits, tier: 5, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'transaction-tags', model: models.TransactionTags, tier: 5, scope: { strategy: 'viaParent', fk: 'transactionId', parent: 'transactions' } },
  { name: 'transaction-group-items', model: models.TransactionGroupItems, tier: 5, scope: { strategy: 'viaParent', fk: 'groupId', parent: 'transactionGroups' } },
  { name: 'tracker-transactions', model: models.TrackerTransactions, tier: 5, scope: { strategy: 'viaParent', fk: 'trackerId', parent: 'trackers' } },
  { name: 'tracker-categories', model: models.TrackerCategories, tier: 5, scope: { strategy: 'viaParent', fk: 'trackerId', parent: 'trackers' } },
  { name: 'tracker-tags', model: models.TrackerTags, tier: 5, scope: { strategy: 'viaParent', fk: 'trackerId', parent: 'trackers' } },
  { name: 'refund-transactions', model: models.RefundTransactions, tier: 5, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'subscription-transactions', model: models.SubscriptionTransactions, tier: 5, scope: { strategy: 'viaParent', fk: 'subscriptionId', parent: 'subscriptions' } },
  { name: 'subscription-tags', model: models.SubscriptionTags, tier: 5, scope: { strategy: 'viaParent', fk: 'subscriptionId', parent: 'subscriptions' } },
  { name: 'transaction-template-tags', model: models.TransactionTemplateTags, tier: 5, scope: { strategy: 'viaParent', fk: 'templateId', parent: 'transactionTemplates' } },
  { name: 'subscription-periods', model: models.SubscriptionPeriods, tier: 5, scope: { strategy: 'viaParent', fk: 'subscriptionId', parent: 'subscriptions' } },
  { name: 'transfer-suggestion-dismissals', model: models.TransferSuggestionDismissals, tier: 5, scope: { strategy: 'userColumn', column: 'userId' } },
  { name: 'venture-event-links', model: models.VentureEventLinks, tier: 5, scope: { strategy: 'viaParent', fk: 'ventureEventId', parent: 'ventureEvents' } },
  { name: 'budget-lines', model: models.BudgetLines, tier: 5, scope: { strategy: 'viaParent', fk: 'planId', parent: 'budgetPlans' } },
  { name: 'tracker-line-categories', model: models.TrackerLineCategories, tier: 5, scope: { strategy: 'viaParent', fk: 'lineId', parent: 'trackerLines' } },
  { name: 'tracker-suggestions', model: models.TrackerSuggestions, tier: 5, scope: { strategy: 'viaParent', fk: 'trackerId', parent: 'trackers' } },
  { name: 'subscription-period-notifications', model: models.SubscriptionPeriodNotifications, tier: 6, scope: { strategy: 'viaParent', fk: 'periodId', parent: 'subscriptionPeriods' } },
  { name: 'budget-line-categories', model: models.BudgetLineCategories, tier: 6, scope: { strategy: 'viaParent', fk: 'lineId', parent: 'budgetLines' } },
  { name: 'budget-line-goals', model: models.BudgetLineGoals, tier: 6, scope: { strategy: 'viaParent', fk: 'lineId', parent: 'budgetLines' } },
  { name: 'budget-assignments', model: models.BudgetAssignments, tier: 6, scope: { strategy: 'viaParent', fk: 'lineId', parent: 'budgetLines' } },
  { name: 'resource-shares', model: models.ResourceShares, tier: 2, scope: { strategy: 'userColumn', column: 'ownerUserId' } },
  { name: 'share-invitations', model: models.ShareInvitations, tier: 2, scope: { strategy: 'userColumn', column: 'ownerUserId' } },
] as const satisfies readonly OwnedDataTable[];

export type OwnedDataName = (typeof TABLE_DEFS)[number]['name'];
export const OWNED_DATA_TABLES: readonly OwnedDataTable<OwnedDataName>[] = TABLE_DEFS;

export const OWNED_DATA_EXCLUDED = [
  { model: models.Currencies, reason: 'Global ISO catalog' },
  { model: models.ExchangeRates, reason: 'Global exchange-rate catalog' },
  { model: models.BrandLogos, reason: 'Global logo cache' },
  { model: models.SecurityCurrencyCache, reason: 'Global symbol currency cache' },
  { model: models.SecurityPricing, reason: 'Global market price history' },
  { model: models.BillingSubscriptions, reason: 'Billing identity and subscription lifecycle; not financial workspace data' },
  { model: models.BillingWebhookEvents, reason: 'Provider webhook deduplication' },
  { model: models.SignupLedger, reason: 'Signup and trial ledger' },
  { model: models.FeatureUsages, reason: 'Trial counters retained across a wipe' },
  { model: models.TransactionAttachments, reason: 'Handled by user-destroy attachment lifecycle and account/transaction cascade' },
  { model: models.Securities, reason: 'Global referenced security catalog' },
] as const;

const unresolved = [...OWNED_DATA_TABLES, ...OWNED_DATA_EXCLUDED].filter((entry) => !entry.model);
if (unresolved.length) {
  throw new Error(`Ownership registry has ${unresolved.length} unresolved model entries`);
}
