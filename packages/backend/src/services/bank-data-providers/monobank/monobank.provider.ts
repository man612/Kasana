import type { RecordId } from '@bt/shared/types';
/* eslint-disable @typescript-eslint/no-explicit-any */
import { BANK_PROVIDER_TYPE, asCents } from '@bt/shared/types';
import { ExternalMonobankClientInfoResponse } from '@bt/shared/types/external-services';
import { Money } from '@common/types/money';
import { t } from '@i18n/index';
import { BadRequestError, ForbiddenError, NotFoundError, ValidationError } from '@js/errors';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import { findOneTransaction } from '@models/transactions-query';
import {
  BaseBankDataProvider,
  DateRange,
  ProviderAccount,
  ProviderBalance,
  ProviderMetadata,
  ProviderTransaction,
} from '@services/bank-data-providers';
import cc from 'currency-codes';
import { Op } from 'sequelize';

import { clampSyncStartToLink } from '../utils/clamp-sync-start-to-link';
import { encryptCredentials } from '../utils/credential-encryption';
import { writeBankBalanceWithHistory } from '../utils/write-bank-balance-with-history';
import { MonobankApiClient } from './api-client';
import { getJobGroupProgress, queueTransactionSync, syncPriorityForAccount } from './transaction-sync-queue';
import { MonobankCredentials, MonobankMetadata } from './types';

/**
 * Monobank provider implementation
 * Handles integration with Monobank API for account and transaction syncing
 */
export class MonobankProvider extends BaseBankDataProvider {
  readonly metadata: ProviderMetadata = {
    type: BANK_PROVIDER_TYPE.MONOBANK,
    name: 'Monobank',
    description: 'Ukrainian digital bank with API access for personal finance tracking',
    features: {
      supportsWebhooks: true,
      supportsRealtime: true,
      requiresReauth: false,
      supportsManualSync: true,
      supportsAutoSync: true,
      queuedSync: true,
      defaultSyncInterval: 4 * 60 * 60 * 1000, // 4 hours
      minSyncInterval: 60 * 1000, // 1 minute (Monobank API rate limit)
    },
  };

  // ============================================================================
  // Connection Management
  // ============================================================================

  async connect(userId: number, credentials: unknown): Promise<string> {
    // Validate credentials structure
    if (!this.isValidCredentials(credentials)) {
      throw new ValidationError({ message: t({ key: 'bankDataProviders.monobank.invalidCredentialsFormat' }) });
    }

    const { apiToken } = credentials;

    // The fresh client-info response validates the token AND identifies its owner.
    // A second bypass-cache request would violate the endpoint's 60s rate limit.
    const clientInfo = await this.fetchVerifiedClientInfo(apiToken);

    // Create connection in database
    const connection = await BankDataProviderConnections.create({
      userId,
      providerType: this.metadata.type,
      providerName: clientInfo.name || 'Monobank Account',
      isActive: true,
      credentials: encryptCredentials({ apiToken }),
      metadata: {
        clientId: clientInfo.clientId,
        webHookUrl: clientInfo.webHookUrl,
        userName: clientInfo.name,
      },
    } as any);

    return connection.id;
  }

  async disconnect(connectionId: string): Promise<void> {
    const connection = await this.getConnection(connectionId);
    this.validateProviderType(connection);

    // Delete the connection (CASCADE will handle related accounts via SET NULL)
    await connection.destroy();
  }

  async validateCredentials(credentials: unknown): Promise<boolean> {
    if (!this.isValidCredentials(credentials)) {
      return false;
    }

    const { apiToken } = credentials;
    const apiClient = new MonobankApiClient(apiToken);

    // testConnection returns false only for a genuine auth failure.
    // Network/5xx/429 errors propagate so callers can distinguish "invalid token"
    // from "provider is down".
    return await apiClient.testConnection();
  }

  async refreshCredentials(connectionId: string, newCredentials: unknown): Promise<void> {
    if (!this.isValidCredentials(newCredentials)) {
      throw new ValidationError({ message: t({ key: 'bankDataProviders.monobank.invalidCredentialsFormat' }) });
    }

    const connection = await this.getConnection(connectionId);
    this.validateProviderType(connection);

    const clientInfo = await this.fetchVerifiedClientInfo(newCredentials.apiToken);
    const metadata: MonobankMetadata = { ...(connection.metadata as MonobankMetadata) };

    // A token can be valid but belong to another bank customer. Do not change
    // the existing connection's identity or guess ownership if old metadata
    // is missing. The user must establish a separate connection instead.
    if (!metadata.clientId || metadata.clientId !== clientInfo.clientId) {
      throw new ValidationError({ message: t({ key: 'bankDataProviders.monobank.accountReconnectRequired' }) });
    }

    connection.setEncryptedCredentials({ apiToken: newCredentials.apiToken });

    // Clear reauth only after verifying the original bank client.
    // Spread into a new object so Sequelize flags the JSONB column dirty.
    metadata.consecutiveAuthFailures = 0;
    metadata.deactivationReason = null;
    connection.metadata = metadata as any;
    connection.isActive = true;

    await connection.save();
  }

  // ============================================================================
  // Account Operations
  // ============================================================================

  async fetchAccounts(connectionId: string): Promise<ProviderAccount[]> {
    const { apiToken } = await this.getValidatedCredentials(connectionId);

    const apiClient = new MonobankApiClient(apiToken);
    const clientInfo = await apiClient.getClientInfo();

    return this.transformMonobankAccounts(clientInfo);
  }

  // ============================================================================
  // Transaction Operations
  // ============================================================================

  async fetchTransactions(
    connectionId: string,
    accountExternalId: string,
    dateRange?: DateRange,
  ): Promise<ProviderTransaction[]> {
    const { apiToken } = await this.getValidatedCredentials(connectionId);

    const apiClient = new MonobankApiClient(apiToken);

    // Default to last 31 days if no date range provided
    const to = dateRange?.to || new Date();
    const from = dateRange?.from || new Date(Date.now() - 31 * 24 * 60 * 60 * 1000);

    const fromTimestamp = Math.floor(from.getTime() / 1000);
    const toTimestamp = Math.floor(to.getTime() / 1000);

    const transactions = await apiClient.getStatement(accountExternalId, fromTimestamp, toTimestamp);

    return transactions.map((tx) => ({
      externalId: tx.id,
      amount: asCents(tx.amount),
      currency: this.getCurrencyCodeFromMonobank(tx.currencyCode),
      date: new Date(tx.time * 1000),
      description: tx.description,
      merchantName: tx.counterName,
      metadata: {
        mcc: tx.mcc,
        hold: tx.hold,
        cashbackAmount: tx.cashbackAmount,
        balance: tx.balance,
        commissionRate: tx.commissionRate,
        operationAmount: tx.operationAmount,
        receiptId: tx.receiptId,
      },
    }));
  }

  /**
   * Sync transactions (queue-based for Monobank)
   * Automatically determines date range from most recent transaction or last 31 days
   */
  async syncTransactions({
    connectionId,
    systemAccountId,
    userId,
  }: {
    connectionId: string;
    systemAccountId: RecordId;
    userId: number;
  }): Promise<{ jobGroupId: string; totalBatches: number; estimatedMinutes: number }> {
    // The worker (transaction-sync-queue) advances QUEUED → SYNCING → COMPLETED
    // once it picks up the job, so runQueuedSync only owns QUEUED and FAILED here.
    return this.runQueuedSync({
      systemAccountId,
      userId,
      enqueue: async () => {
        const account = await this.getSystemAccount(systemAccountId);

        // A future-dated planned row must not anchor the window: it would push
        // `from` past `to` and turn every sync into a no-op until that date
        // passes.
        const latestTransaction = await findOneTransaction({
          planned: 'exclude',
          access: 'unscoped-internal',
          balanceAdjustments: 'include',
          where: {
            accountId: account.id,
            time: { [Op.lte]: new Date() },
          },
          order: [['time', 'DESC']],
        });

        // Accounts with no rows at all backfill the provider's 31-day maximum:
        // there is nothing to collide with, and the deferred residual absorb
        // explains whatever the backfill doesn't.
        const from = latestTransaction
          ? clampSyncStartToLink({ account, from: new Date(latestTransaction.time) })
          : new Date(Date.now() - 31 * 24 * 60 * 60 * 1000);
        const to = new Date();

        return this.enqueueTransactionSync({
          connectionId,
          systemAccountId,
          userId,
          from,
          to,
          // Only an anchored (incremental) sync may consume plans: the anchorless
          // default window is a backfill, and old charges must not eat fresh plans.
          matchPlanned: Boolean(latestTransaction),
          priority: syncPriorityForAccount({
            latestTransactionTime: latestTransaction ? new Date(latestTransaction.time) : null,
          }),
        });
      },
    });
  }

  /**
   * Load transactions for a specific date period using queue system
   * Handles Monobank rate limits and splits into 31-day chunks
   */
  async loadTransactionsForPeriod({
    connectionId,
    systemAccountId,
    userId,
    from,
    to,
  }: {
    connectionId: string;
    systemAccountId: RecordId;
    userId: number;
    from: Date;
    to: Date;
  }): Promise<{ jobGroupId: string; totalBatches: number; estimatedMinutes: number }> {
    // No `matchPlanned`: a charge from an arbitrary past window must not consume a plan
    // the user made for something else.
    return this.enqueueTransactionSync({ connectionId, systemAccountId, userId, from, to });
  }

  private async enqueueTransactionSync({
    connectionId,
    systemAccountId,
    userId,
    from,
    to,
    matchPlanned = false,
    priority,
  }: {
    connectionId: string;
    systemAccountId: RecordId;
    userId: number;
    from: Date;
    to: Date;
    matchPlanned?: boolean;
    priority?: number;
  }): Promise<{ jobGroupId: string; totalBatches: number; estimatedMinutes: number }> {
    const account = await this.getSystemAccount(systemAccountId);
    const connection = await this.getConnection(connectionId);
    this.validateProviderType(connection);

    if (!account.externalId) {
      throw new BadRequestError({ message: t({ key: 'accounts.accountNoExternalIdMonobank' }) });
    }

    const { apiToken } = await this.getValidatedCredentials(connectionId);

    // Queue the transaction sync job
    const result = await queueTransactionSync({
      userId,
      accountId: account.id,
      connectionId,
      externalAccountId: account.externalId,
      apiToken,
      from,
      to,
      matchPlanned,
      priority,
    });

    return result;
  }

  /**
   * Get progress of a queued transaction sync job
   */
  async getTransactionSyncProgress({ jobGroupId, userId }: { jobGroupId: string; userId: number }): Promise<{
    totalBatches: number;
    completedBatches: number;
    failedBatches: number;
    activeBatches: number;
    waitingBatches: number;
    status: 'waiting' | 'active' | 'completed' | 'failed' | 'partial';
    progress?: unknown;
  }> {
    return getJobGroupProgress({ jobGroupId, userId });
  }

  // ============================================================================
  // Balance Operations
  // ============================================================================

  async fetchBalance(connectionId: string, accountExternalId: string): Promise<ProviderBalance> {
    const { apiToken } = await this.getValidatedCredentials(connectionId);
    const apiClient = new MonobankApiClient(apiToken);
    const clientInfo = await apiClient.getClientInfo();

    const account = clientInfo.accounts.find((acc) => acc.id === accountExternalId);
    if (!account) {
      throw new NotFoundError({
        message: t({ key: 'bankDataProviders.monobank.accountNotFound', variables: { accountExternalId } }),
      });
    }

    return {
      amount: asCents(account.balance),
      currency: this.getCurrencyCodeFromMonobank(account.currencyCode),
      asOf: new Date(),
    };
  }

  async refreshBalance(connectionId: string, systemAccountId: string): Promise<void> {
    const account = await this.getSystemAccount(systemAccountId);

    if (!account.externalId) {
      throw new BadRequestError({ message: t({ key: 'accounts.accountNoExternalId' }) });
    }

    const balance = await this.fetchBalance(connectionId, account.externalId);

    await writeBankBalanceWithHistory({ account, balance: Money.fromCents(balance.amount) });
  }

  // ============================================================================
  // Webhook Support
  // ============================================================================

  async setupWebhook(connectionId: string, webhookUrl: string): Promise<void> {
    const { apiToken } = await this.getValidatedCredentials(connectionId);
    const apiClient = new MonobankApiClient(apiToken);
    await apiClient.setWebhook(webhookUrl);

    // Update metadata with webhook URL
    const connection = await this.getConnection(connectionId);
    const metadata = (connection.metadata as MonobankMetadata) || {};
    metadata.webHookUrl = webhookUrl;
    connection.metadata = metadata as any;
    await connection.save();
  }

  async handleWebhook(): Promise<void> {
    // TODO: Implement webhook handling
    // This would involve:
    // 1. Validate webhook signature (if Monobank provides one)
    // 2. Extract transaction data from payload
    // 3. Find the corresponding account
    // 4. Create the transaction in database
    throw new Error(t({ key: 'bankDataProviders.monobank.webhookNotImplemented' }));
  }

  // ============================================================================
  // Helper Methods
  // ============================================================================

  /**
   * Type guard for Monobank credentials
   */
  private isValidCredentials(credentials: unknown): credentials is MonobankCredentials {
    return (
      typeof credentials === 'object' &&
      credentials !== null &&
      'apiToken' in credentials &&
      typeof (credentials as any).apiToken === 'string' &&
      (credentials as any).apiToken.length > 0
    );
  }

  private async fetchVerifiedClientInfo(apiToken: string): Promise<ExternalMonobankClientInfoResponse> {
    const clientInfo = await new MonobankApiClient(apiToken).getClientInfo({ bypassCache: true });
    if (typeof clientInfo.clientId !== 'string' || !clientInfo.clientId) {
      throw new ValidationError({ message: t({ key: 'bankDataProviders.monobank.invalidCredentialsFormat' }) });
    }
    return clientInfo;
  }

  private async getValidatedCredentials(connectionId: string): Promise<MonobankCredentials> {
    const credentials = await this.getDecryptedCredentials(connectionId);
    if (!this.isValidCredentials(credentials)) {
      throw new ValidationError({ message: t({ key: 'bankDataProviders.monobank.invalidCredentialsFormat' }) });
    }
    return credentials;
  }

  /**
   * Transform Monobank API response to ProviderAccount format
   */
  private transformMonobankAccounts(clientInfo: ExternalMonobankClientInfoResponse): ProviderAccount[] {
    return clientInfo.accounts.map((account) => ({
      externalId: account.id,
      name: this.getAccountName(account),
      type: account.type,
      balance: account.balance,
      currency: this.getCurrencyCodeFromMonobank(account.currencyCode),
      metadata: {
        creditLimit: account.creditLimit,
        currencyCode: account.currencyCode,
        cashbackType: account.cashbackType,
        maskedPan: account.maskedPan,
        iban: account.iban,
        sendId: account.sendId,
      },
    }));
  }

  /**
   * Generate a user-friendly account name
   */
  private getAccountName(account: ExternalMonobankClientInfoResponse['accounts'][0]): string {
    const cardType = this.formatCardType(account.type);
    const lastFourDigits = account.maskedPan[0]?.slice(-4) || '';

    if (lastFourDigits) {
      return `${cardType} ****${lastFourDigits}`;
    }

    return cardType;
  }

  /**
   * Format Monobank card type to user-friendly name
   */
  private formatCardType(type: string): string {
    const typeMap: Record<string, string> = {
      black: 'Black Card',
      white: 'White Card',
      platinum: 'Platinum Card',
      iron: 'Iron Card',
      fop: 'FOP Card',
      yellow: 'Yellow Card',
      eAid: 'eAid Card',
    };

    return typeMap[type] || type;
  }

  /**
   * Convert Monobank currency code (ISO 4217 numeric) to string code
   * @param numericCode - Numeric currency code from Monobank
   * @returns Currency code string (e.g., 'UAH', 'USD')
   */
  private getCurrencyCodeFromMonobank(numericCode: number): string {
    const currency = cc.number(String(numericCode));
    if (!currency) {
      throw new ValidationError({
        message: t({ key: 'bankDataProviders.monobank.unknownCurrencyCode', variables: { numericCode } }),
      });
    }
    return currency.code;
  }
}
