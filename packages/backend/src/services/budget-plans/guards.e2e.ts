import { ACCOUNT_CATEGORIES, ACCOUNT_TYPES, API_ERROR_CODES, TRANSACTION_TYPES } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES } from '@js/errors';
import Accounts from '@models/accounts.model';
import BudgetAssignments from '@models/budget-assignments.model';
import BudgetPlanAccounts from '@models/budget-plan-accounts.model';
import * as helpers from '@tests/helpers';
import type { ErrorResponse } from '@tests/helpers/common';
import { seedSyntheticBankConnection } from '@tests/helpers/synthetic-bank';

describe('Budget plan auto-attach of new accounts', () => {
  it('attaches an eligible account created after the plan', async () => {
    const created = await helpers.createBudgetPlan({ payload: { autoAttachAccounts: true }, raw: true });
    const added = await helpers.createAccount({ raw: true });

    const plan = await helpers.getBudgetPlan({ planId: created.plan.id, raw: true });
    expect(plan.accountIds.toSorted()).toEqual([...created.accountIds, added.id].toSorted());
  });

  it('leaves the set alone when auto-attach was not asked for', async () => {
    const created = await helpers.createBudgetPlan({ raw: true });
    await helpers.createAccount({ raw: true });

    const plan = await helpers.getBudgetPlan({ planId: created.plan.id, raw: true });
    expect(plan.accountIds).toEqual(created.accountIds);
  });

  it('attaches accounts created after auto-attach is switched on, but not the ones that already existed', async () => {
    const created = await helpers.createBudgetPlan({ raw: true });
    const existing = await helpers.createAccount({ raw: true });

    await helpers.updateBudgetPlan({ planId: created.plan.id, payload: { autoAttachAccounts: true }, raw: true });
    const added = await helpers.createAccount({ raw: true });

    const plan = await helpers.getBudgetPlan({ planId: created.plan.id, raw: true });
    expect(plan.accountIds.toSorted()).toEqual([...created.accountIds, added.id].toSorted());
    expect(plan.accountIds).not.toContain(existing.id);
  });

  it('ignores an account category outside the eligible set', async () => {
    const created = await helpers.createBudgetPlan({ payload: { autoAttachAccounts: true }, raw: true });
    await helpers.createAccount({
      payload: helpers.buildAccountPayload({ accountCategory: ACCOUNT_CATEGORIES.bonus }),
      raw: true,
    });

    const plan = await helpers.getBudgetPlan({ planId: created.plan.id, raw: true });
    expect(plan.accountIds).toEqual(created.accountIds);
  });

  it('ignores an eligible account created by another user', async () => {
    const created = await helpers.createBudgetPlan({ payload: { autoAttachAccounts: true }, raw: true });
    const other = await helpers.provisionSecondUserWithBaseCurrency();

    const otherAccount = await helpers.asUser({
      cookies: other.cookies,
      fn: () => helpers.createAccount({ raw: true }),
    });

    const plan = await helpers.getBudgetPlan({ planId: created.plan.id, raw: true });
    expect(plan.accountIds).not.toContain(otherAccount.id);
    expect(plan.accountIds).toHaveLength(created.accountIds.length);
  });

  it('attaches a normalized external account inserted through the model hook', async () => {
    const created = await helpers.createBudgetPlan({ payload: { autoAttachAccounts: true }, raw: true });

    const owner = await helpers.getUserInfo({ raw: true });
    const connection = await seedSyntheticBankConnection({ userId: owner.id });
    const account = await Accounts.create({
      userId: owner.id,
      name: 'Synthetic account',
      type: ACCOUNT_TYPES.monobank,
      accountCategory: ACCOUNT_CATEGORIES.general,
      currencyCode: global.BASE_CURRENCY.code,
      initialBalance: Money.zero(),
      refInitialBalance: Money.zero(),
      currentBalance: Money.zero(),
      refCurrentBalance: Money.zero(),
      creditLimit: Money.zero(),
      refCreditLimit: Money.zero(),
      externalId: 'synthetic-budget-account',
      bankDataProviderConnectionId: connection.id,
    });

    const plan = await helpers.getBudgetPlan({ planId: created.plan.id, raw: true });
    expect(plan.accountIds.toSorted()).toEqual([...created.accountIds, account.id].toSorted());
  });

  it('attaches a new account while the plan sits in the trash', async () => {
    const created = await helpers.createBudgetPlan({ payload: { autoAttachAccounts: true }, raw: true });
    await helpers.deleteBudgetPlan({ planId: created.plan.id });

    const added = await helpers.createAccount({ raw: true });

    expect(await BudgetPlanAccounts.count({ where: { planId: created.plan.id, accountId: added.id } })).toBe(1);
  });
});

describe('Budget allocation and account membership integrity', () => {
  it('preserves exact allocations and ledger balances across partial refunds and rejected membership replacement', async () => {
    const source = await helpers.createAccount({
      payload: helpers.buildAccountPayload({ initialBalance: 1000 }),
      raw: true,
    });
    const destination = await helpers.createAccount({
      payload: helpers.buildAccountPayload({ initialBalance: 500 }),
      raw: true,
    });
    const purchaseCategory = await helpers.addCustomCategory({
      name: 'Synthetic budget purchase',
      color: '#00AAFF',
      raw: true,
    });
    const refundCategory = await helpers.addCustomCategory({
      name: 'Synthetic budget refund',
      color: '#AA00FF',
      raw: true,
    });
    const created = await helpers.createBudgetPlan({
      payload: { accountIds: [source.id, destination.id] },
      raw: true,
    });
    const planId = created.plan.id;
    const purchaseLine = await helpers.createBudgetPlanLine({
      planId,
      payload: { name: 'Purchase', categoryIds: [purchaseCategory.id] },
      raw: true,
    });
    const refundLine = await helpers.createBudgetPlanLine({
      planId,
      payload: { name: 'Refund', categoryIds: [refundCategory.id] },
      raw: true,
    });
    const periods = await helpers.listBudgetPlanPeriods({ planId, raw: true });
    const periodId = periods.find((period) => period.startDate === helpers.budgetPeriodStart())!.id;
    const lineId = purchaseLine.id;
    expect(
      (
        await helpers.setBudgetAssignment({
          planId,
          periodId,
          lineId,
          payload: { scope: 'from_here', amount: 200.37 },
        })
      ).statusCode,
    ).toBe(200);

    const [purchase] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: source.id,
        categoryId: purchaseCategory.id,
        amount: 120.25,
        transactionType: TRANSACTION_TYPES.expense,
      }),
      raw: true,
    });
    const [refund] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: destination.id,
        categoryId: refundCategory.id,
        amount: 40.15,
        transactionType: TRANSACTION_TYPES.income,
      }),
      raw: true,
    });
    const linked = await helpers.createSingleRefund({
      originalTxId: purchase.id,
      refundTxId: refund.id,
      amount: 25.12,
    });
    expect(linked.statusCode).toBe(200);

    const view = () => helpers.getBudgetPlanPeriodView({ planId, periodId, raw: true });
    const balances = async () =>
      Promise.all(
        [source.id, destination.id].map(async (id) => (await Accounts.findByPk(id))!.currentBalance.toCents()),
      );
    const membership = async () =>
      (await BudgetPlanAccounts.findAll({ where: { planId } })).map((row) => row.accountId).sort();
    const assignment = async () => {
      const row = (await BudgetAssignments.findOne({ where: { lineId, periodId } }))!;
      return {
        id: row.id,
        baseline: row.baselineAmount?.toCents(),
        override: row.overrideAmount?.toCents() ?? null,
      };
    };
    const initial = await view();
    expect(initial.lines.find((line) => line.lineId === lineId)).toMatchObject({
      assigned: 200.37,
      activity: -95.13,
      available: 105.24,
    });
    expect(initial.lines.find((line) => line.lineId === refundLine.id)).toMatchObject({
      activity: 15.03,
    });
    expect(await balances()).toEqual([87975, 54015]);
    const storedAssignment = await assignment();
    expect(storedAssignment).toMatchObject({ baseline: 20037, override: null });

    const stranger = await helpers.provisionSecondUserWithBaseCurrency();
    const foreignAccount = await helpers.asUser({
      cookies: stranger.cookies,
      fn: () => helpers.createAccount({ raw: true }),
    });
    const beforeMembership = await membership();
    const rejected = await helpers.setBudgetPlanAccounts({
      planId,
      accountIds: [destination.id, foreignAccount.id],
    });
    expect(rejected.statusCode).toBe(ERROR_CODES.ValidationError);
    expect(await membership()).toEqual(beforeMembership);
    expect(await assignment()).toEqual(storedAssignment);
    expect(await balances()).toEqual([87975, 54015]);
    expect(await view()).toEqual(initial);

    const changed = await helpers.setBudgetPlanAccounts({
      planId,
      accountIds: [destination.id],
    });
    expect(changed.statusCode).toBe(200);
    expect(await membership()).toEqual([destination.id]);
    expect(await assignment()).toEqual(storedAssignment);
    const after = await view();
    expect(after.lines.find((line) => line.lineId === lineId)).toMatchObject({
      assigned: 200.37,
      activity: 0,
      available: 200.37,
    });
    expect(after.lines.find((line) => line.lineId === refundLine.id)).toMatchObject({ activity: 40.15 });
    expect(await balances()).toEqual([87975, 54015]);
  });
});

describe('Base currency change with a budget plan', () => {
  it('is blocked by an active plan and allowed once the plan is soft-deleted', async () => {
    await helpers.addUserCurrencies({ currencyCodes: ['USD'], raw: true });
    const created = await helpers.createBudgetPlan({ raw: true });

    const blocked = await helpers.changeBaseCurrency({ newCurrencyCode: 'USD' });
    expect(blocked.statusCode).toBe(ERROR_CODES.ConflictError);
    const error = blocked.body.response as unknown as ErrorResponse;
    expect(error.code).toBe(API_ERROR_CODES.baseCurrencyLockedByBudgetPlan);
    expect(error.details).toEqual({ blockers: [{ type: 'budget_plan', count: 1 }] });

    await helpers.deleteBudgetPlan({ planId: created.plan.id });

    const status = await helpers.changeBaseCurrencyAndWait({ newCurrencyCode: 'USD' });
    helpers.expectBaseCurrencyChangeCompleted(status);
  });
});
