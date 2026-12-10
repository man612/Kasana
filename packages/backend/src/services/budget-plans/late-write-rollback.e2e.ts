import { TRANSACTION_TYPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import Accounts from '@models/accounts.model';
import BudgetAssignments from '@models/budget-assignments.model';
import BudgetLines from '@models/budget-lines.model';
import BudgetPeriods from '@models/budget-periods.model';
import BudgetPlanAccounts from '@models/budget-plan-accounts.model';
import { withTransaction } from '@services/common/with-transaction';
import * as helpers from '@tests/helpers';

import { setAssignment } from './set-assignment';
import { setPlanAccounts } from './set-plan-accounts';

const setup = async () => {
  const owner = await helpers.getUserInfo({ raw: true });
  const source = await helpers.createAccount({
    payload: helpers.buildAccountPayload({ initialBalance: 1000 }),
    raw: true,
  });
  const destination = await helpers.createAccount({
    payload: helpers.buildAccountPayload({ initialBalance: 500 }),
    raw: true,
  });
  const category = await helpers.addCustomCategory({
    name: 'Rollback fixture',
    color: '#00AAFF',
    raw: true,
  });
  const created = await helpers.createBudgetPlan({
    payload: { accountIds: [source.id] },
    raw: true,
  });
  const planId = created.plan.id;
  const line = await helpers.createBudgetPlanLine({
    planId,
    payload: { name: 'Rollback allocation', categoryIds: [category.id] },
    raw: true,
  });
  const periods = await helpers.listBudgetPlanPeriods({ planId, raw: true });
  const current = periods.find((period) => period.startDate === helpers.budgetPeriodStart())!;
  const [storedPeriod, storedLine] = await Promise.all([
    BudgetPeriods.findOne({ where: { id: current.id, planId } }),
    BudgetLines.findOne({ where: { id: line.id, planId } }),
  ]);
  if (!storedPeriod || !storedLine) throw new Error('Budget rollback fixture rows not found in plan');
  const periodId = storedPeriod.id;
  const lineId = storedLine.id;
  const payload = { scope: 'from_here', amount: 200.37 } as const;
  expect((await helpers.setBudgetAssignment({ planId, periodId, lineId, payload })).statusCode).toBe(200);
  await helpers.createTransaction({
    payload: helpers.buildTransactionPayload({
      accountId: source.id,
      categoryId: category.id,
      amount: 120.25,
      transactionType: TRANSACTION_TYPES.expense,
    }),
    raw: true,
  });
  const membership = async () =>
    (await BudgetPlanAccounts.findAll({ where: { planId } })).map((row) => row.accountId).toSorted();
  const assignment = async () => {
    const row = (await BudgetAssignments.findOne({ where: { lineId, periodId } }))!;
    return {
      id: row.id,
      baseline: row.baselineAmount?.toCents() ?? null,
      override: row.overrideAmount?.toCents() ?? null,
      carryPolicy: row.carryPolicy,
      createdAt: row.createdAt,
      updatedAt: row.updatedAt,
    };
  };
  const ledger = async () =>
    Promise.all(
      [source.id, destination.id].map(async (id) => ({
        balance: (await Accounts.findByPk(id))!.currentBalance.toCents(),
        history: await helpers.getBalanceHistory({ accountId: id, raw: true }),
      })),
    );
  const view = () => helpers.getBudgetPlanPeriodView({ planId, periodId, raw: true });
  return {
    userId: owner.id,
    source,
    destination,
    planId,
    periodId,
    lineId,
    membership,
    assignment,
    ledger,
    view,
  };
};

describe('Budget late-write rollback', () => {
  it('rolls back a completed membership replacement when the outer operation fails', async () => {
    const f = await setup();
    const beforeAssignment = await f.assignment();
    const beforeLedger = await f.ledger();
    const beforeView = await f.view();
    expect(await f.membership()).toEqual([f.source.id]);
    expect(beforeAssignment.baseline).toBe(20037);
    expect(beforeLedger.map((row) => row.balance)).toEqual([87975, 50000]);
    expect(beforeView.lines.find((line) => line.lineId === f.lineId)).toMatchObject({
      assigned: 200.37,
      activity: -120.25,
      available: 80.12,
    });
    const failure = new Error('Controlled membership rollback');
    await expect(
      withTransaction(async () => {
        const result = await setPlanAccounts({
          userId: f.userId,
          planId: f.planId,
          accountIds: [f.destination.id],
        });
        expect(result.accountIds).toEqual([f.destination.id]);
        expect(await f.membership()).toEqual([f.destination.id]);
        throw failure;
      })(),
    ).rejects.toBe(failure);
    expect(await f.membership()).toEqual([f.source.id]);
    expect(await f.assignment()).toEqual(beforeAssignment);
    expect(await f.ledger()).toEqual(beforeLedger);
    expect(await f.view()).toEqual(beforeView);
    const accepted = await helpers.setBudgetPlanAccounts({
      planId: f.planId,
      accountIds: [f.destination.id],
    });
    expect(accepted.statusCode).toBe(200);
    expect(await f.membership()).toEqual([f.destination.id]);
    expect(await f.assignment()).toEqual(beforeAssignment);
    expect(await f.ledger()).toEqual(beforeLedger);
    expect((await f.view()).lines.find((line) => line.lineId === f.lineId)).toMatchObject({
      assigned: 200.37,
      activity: 0,
      available: 200.37,
    });
  });

  it('rolls back an updated assignment and permits a subsequent legitimate retry', async () => {
    const f = await setup();
    const beforeAssignment = await f.assignment();
    const beforeLedger = await f.ledger();
    const beforeView = await f.view();
    const payload = { scope: 'from_here', amount: 310.42 } as const;
    const failure = new Error('Controlled assignment rollback');
    await expect(
      withTransaction(async () => {
        await setAssignment({ userId: f.userId, planId: f.planId, periodId: f.periodId, lineId: f.lineId, ...payload });
        expect(await f.assignment()).toMatchObject({ id: beforeAssignment.id, baseline: 31042 });
        throw failure;
      })(),
    ).rejects.toBe(failure);
    expect(await f.assignment()).toEqual(beforeAssignment);
    expect(await f.membership()).toEqual([f.source.id]);
    expect(await f.ledger()).toEqual(beforeLedger);
    expect(await f.view()).toEqual(beforeView);
    expect(
      (await helpers.setBudgetAssignment({ planId: f.planId, periodId: f.periodId, lineId: f.lineId, payload }))
        .statusCode,
    ).toBe(200);
    expect(await f.assignment()).toMatchObject({ id: beforeAssignment.id, baseline: 31042 });
    expect(await f.ledger()).toEqual(beforeLedger);
    expect((await f.view()).lines.find((line) => line.lineId === f.lineId)).toMatchObject({
      assigned: 310.42,
      activity: -120.25,
      available: 190.17,
    });
  });
});
