import { RESOURCE_TYPES, SHARE_PERMISSIONS, TRANSACTIONS_WRITE_SCOPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES } from '@js/errors';
import * as helpers from '@tests/helpers';

const createTag = (name: string) => helpers.createTag({ payload: helpers.buildTagPayload({ name }), raw: true });

const tagIdsOf = async (id: string) =>
  (await helpers.getTransactionById({ id, raw: true }))!.tags!.map((tag) => tag.id);

describe('Tag transaction scope and payment targets', () => {
  it('hides foreign tags and rejects foreign creators even on an owned shared account, for both commands', async () => {
    const account = await helpers.createAccount({ raw: true });
    const category = await helpers.addCustomCategory({ name: 'Tag scope', color: '#123456', raw: true });
    const ownTag = await createTag('Scope owner');
    const [own] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({ accountId: account.id, categoryId: category.id }),
      raw: true,
    });
    const recipient = await helpers.provisionSecondUserWithBaseCurrency();
    const invitation = await helpers.createShareInvitation({
      inviteeEmail: recipient.email,
      resourceType: RESOURCE_TYPES.account,
      resourceId: account.id,
      permission: SHARE_PERMISSIONS.write,
      policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.all },
      raw: true,
    });
    const { foreign, foreignTag } = await helpers.asUser({
      cookies: recipient.cookies,
      fn: async () => {
        await helpers.acceptShareInvitation({ token: invitation.token, raw: true });
        const [foreign] = await helpers.createTransaction({
          payload: helpers.buildTransactionPayload({ accountId: account.id, categoryId: category.id }),
          raw: true,
        });
        return { foreign, foreignTag: await createTag('Scope recipient') };
      },
    });
    const before = await tagIdsOf(foreign.id);
    expect(await helpers.addTransactionsToTag({ tagId: ownTag.id, transactionIds: [own.id], raw: true })).toMatchObject(
      {
        addedCount: 1,
        skippedCount: 0,
      },
    );
    for (const command of [helpers.addTransactionsToTag, helpers.removeTransactionsFromTag]) {
      expect((await command({ tagId: foreignTag.id, transactionIds: [own.id], raw: false })).statusCode).toBe(
        ERROR_CODES.NotFoundError,
      );
      for (const transactionIds of [
        [own.id, foreign.id],
        [own.id, own.id],
      ]) {
        expect((await command({ tagId: ownTag.id, transactionIds, raw: false })).statusCode).toBe(
          ERROR_CODES.ValidationError,
        );
        expect(await tagIdsOf(own.id)).toContain(ownTag.id);
        expect(await tagIdsOf(foreign.id)).toEqual(before);
      }
      const foreignStatus = await helpers.asUser({
        cookies: recipient.cookies,
        fn: async () => (await command({ tagId: ownTag.id, transactionIds: [foreign.id], raw: false })).statusCode,
      });
      expect(foreignStatus).toBe(ERROR_CODES.NotFoundError);
    }
  });

  it('maps distinct main and leg IDs to one main, mirrors add and remove, and retains unrelated tags', async () => {
    const [card, cash, voucher] = await Promise.all([
      helpers.createAccount({ raw: true }),
      helpers.createAccount({ raw: true }),
      helpers.createAccount({ raw: true }),
    ]);
    const retained = await createTag('Retained');
    const changed = await createTag('Changed');
    const [linked] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({ accountId: cash.id, amount: 30 }),
      raw: true,
    });
    const [main] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: card.id,
        amount: 70,
        tagIds: [retained.id],
        paymentLegs: [{ transactionId: linked.id }, { accountId: voucher.id, amount: 20 }],
      }),
      raw: true,
    });
    const created = (await helpers.getTransactions({ accountIds: [voucher.id], raw: true }))!.find(
      (tx) => tx.paymentParentId === main.id,
    )!;
    expect(created).toBeDefined();
    const transactionIds = [main.id, linked.id, created.id];
    const before = await Promise.all(transactionIds.map(tagIdsOf));
    expect(before.every((ids) => ids.includes(retained.id))).toBe(true);
    expect(await helpers.addTransactionsToTag({ tagId: changed.id, transactionIds, raw: true })).toMatchObject({
      addedCount: 1,
      skippedCount: 0,
    });
    expect(await helpers.addTransactionsToTag({ tagId: changed.id, transactionIds, raw: true })).toMatchObject({
      addedCount: 0,
      skippedCount: 1,
    });
    for (const id of transactionIds)
      expect(await tagIdsOf(id)).toEqual(expect.arrayContaining([retained.id, changed.id]));
    expect(
      await helpers.removeTransactionsFromTag({
        tagId: changed.id,
        transactionIds: [linked.id, created.id],
        raw: true,
      }),
    ).toMatchObject({ removedCount: 1 });
    expect(await helpers.removeTransactionsFromTag({ tagId: changed.id, transactionIds, raw: true })).toMatchObject({
      removedCount: 0,
    });
    for (const id of transactionIds) {
      expect(await tagIdsOf(id)).toContain(retained.id);
      expect(await tagIdsOf(id)).not.toContain(changed.id);
    }
  });
});
