import { ACCOUNT_CATEGORIES, PAYMENT_TYPES, SUBSCRIPTION_FREQUENCIES } from '@bt/shared/types';
import { dateBound } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { ValidationError } from '@js/errors';
import { loanNoteEventSchema } from '@services/loans/zod-schemas';
import { createKeyedTransfer, settleTransfer } from '@services/transactions/create-keyed-transfer';
import { listIncoming } from '@services/transactions/incoming';
import { readBookReceipt, runBookCommand, settleBookCommand } from '@services/transactions/reviewed-command';
import { listReviewedImports, reviewedImportEntries } from '@services/transactions/reviewed-imports';
import { listInstallments } from '@services/transactions/reviewed-installments';
import { z } from 'zod';

import { createTransactionBodySchema } from './schemas';

const uuid = z.string().uuid();
const rupiah = z.number().int().min(-999_999_999_999).max(999_999_999_999);

export const reviewedImports = createController(
  z.object({ query: z.object({ offset: z.coerce.number().int().min(0).max(2_147_483_647).default(0) }) }),
  async ({ user, query, res }) => {
    res.set('Cache-Control', 'private, no-store');
    return { data: await listReviewedImports(user.id, query.offset) };
  },
);

export const reviewedImport = createController(
  z.object({ params: z.object({ batch: uuid }) }),
  async ({ user, params, res }) => {
    res.set('Cache-Control', 'private, no-store');
    return { data: await reviewedImportEntries(user.id, params.batch) };
  },
);
const scheduleTarget = {
  bill: uuid,
  version: z.string().regex(/^[a-f0-9]{64}$/),
  updatedAt: z.string().datetime(),
  period: uuid.nullable(),
  due: dateBound().nullable(),
};
const ventureTarget = {
  deal: uuid,
  version: z.string().regex(/^[a-f0-9]{64}$/),
};
const ventureSource = {
  sourceName: z.string().min(1).max(255),
  zone: z.enum(['WIB', 'WITA', 'WIT']),
};
const review = {
  command: uuid,
  accounts: z
    .array(z.strictObject({ id: uuid, balance: z.number().int() }))
    .min(1)
    .max(1000),
  rows: z.array(z.strictObject({ id: uuid, version: uuid })).max(1000),
};
const settings = z.strictObject({
  opening: rupiah,
  credit: rupiah.nonnegative(),
  kind: z.enum(ACCOUNT_CATEGORIES),
  payment: z.enum(PAYMENT_TYPES).nullable(),
});
const commandSchema = z.discriminatedUnion('operation', [
  z.strictObject({
    ...review,
    operation: z.enum(['linkBill', 'reopenBill']),
    accounts: review.accounts.length(1),
    rows: review.rows.max(1),
    payload: z.strictObject({
      bill: uuid,
      version: z.string().regex(/^[a-f0-9]{64}$/),
      sourceName: z.string().min(1).max(255),
      period: uuid,
      due: dateBound(),
      changedAt: z.string().datetime(),
      status: z.enum(['upcoming', 'overdue', 'paid', 'skipped']),
      auto: z.boolean(),
      next: z
        .strictObject({
          id: uuid,
          due: dateBound(),
          changedAt: z.string().datetime(),
        })
        .nullable(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('createBill'),
    accounts: review.accounts.length(1),
    rows: review.rows.length(0),
    payload: z.strictObject({
      name: z.string().trim().min(1).max(200),
      amount: rupiah.positive(),
      frequency: z.enum(SUBSCRIPTION_FREQUENCIES),
      due: dateBound(),
      maxOccurrences: z.number().int().positive().max(2_147_483_647).optional(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.enum(['stopBill', 'resumeBill']),
    accounts: z.tuple([]),
    rows: review.rows.length(0),
    payload: z.strictObject(scheduleTarget),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('setBillAuto'),
    accounts: z.tuple([]),
    rows: review.rows.length(0),
    payload: z.strictObject({
      ...scheduleTarget,
      enabled: z.boolean(),
      zone: z.enum(['WIB', 'WITA', 'WIT']),
      sourceName: z.string().min(1).max(255).nullable(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('editBill'),
    accounts: z.tuple([]),
    rows: review.rows.length(0),
    payload: z.strictObject({
      ...scheduleTarget,
      name: z.string().trim().min(1).max(200),
      amount: rupiah.positive(),
      frequency: z.enum(SUBSCRIPTION_FREQUENCIES),
      newDue: dateBound(),
      zone: z.enum(['WIB', 'WITA', 'WIT']),
      occurrences: z
        .strictObject({
          total: z.number().int().positive().max(2_147_483_647),
          used: z.number().int().nonnegative().max(2_147_483_647),
        })
        .optional(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('extendBill'),
    accounts: z.tuple([]),
    rows: review.rows.length(0),
    payload: z.strictObject({
      ...scheduleTarget,
      total: z.number().int().positive().max(2_147_483_647),
      used: z.number().int().positive().max(2_147_483_647),
      nextDue: dateBound(),
      zone: z.enum(['WIB', 'WITA', 'WIT']),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('configure'),
    payload: z.strictObject({ before: settings, after: settings }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('tags'),
    payload: z.strictObject({
      tag: uuid,
      name: z.string().min(1).max(255),
      add: z.boolean(),
      prior: z.array(z.array(uuid).max(20)).min(1).max(20),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('visibility'),
    payload: z.strictObject({
      amount: rupiah.positive(),
      note: z.string().max(1000),
      exclude: z.boolean(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('confirm'),
    payload: z.strictObject({
      amount: rupiah.positive(),
      note: z.string().max(1000),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('import'),
    payload: z
      .array(
        z.strictObject({
          reference: z
            .string()
            .trim()
            .toUpperCase()
            .regex(/^[A-Z0-9_.-]{1,64}$/),
          time: z
            .string()
            .datetime()
            .refine((value) => Number.isFinite(Date.parse(value)) && Date.parse(value) <= Date.now()),
          note: z.string().trim().min(1).max(160),
          categoryId: uuid,
          delta: rupiah.refine((n) => n !== 0),
        }),
      )
      .min(1)
      .max(20),
  }),
  ...(['linkPrincipal', 'unlinkPrincipal'] as const).map((operation) =>
    z.strictObject({
      ...review,
      operation: z.literal(operation),
      accounts: review.accounts.length(2),
      rows: operation === 'linkPrincipal' ? review.rows.length(1) : review.rows.min(2).max(3),
      payload: z.strictObject({
        principal: rupiah.positive(),
        interest: rupiah.positive().optional(),
        categoryId: uuid.optional(),
        sourceName: z.string().min(1).max(255),
        loanName: z.string().min(1).max(255),
        anchor: dateBound(),
        original: uuid.nullable(),
      }),
    }),
  ),
  z.strictObject({
    ...review,
    operation: z.literal('loanPlan'),
    payload: z.strictObject({
      before: rupiah.nonnegative().nullable(),
      after: rupiah.positive().nullable(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('loanNote'),
    accounts: review.accounts.length(1),
    rows: review.rows.length(0),
    payload: z.strictObject({
      name: z.string().min(1).max(255),
      ...loanNoteEventSchema.shape,
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('ventureInitial'),
    accounts: z.tuple([]),
    rows: review.rows.length(0),
    payload: z.strictObject({
      deal: uuid,
      version: z.string().regex(/^[a-f0-9]{64}$/),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('ventureValuation'),
    accounts: z.tuple([]),
    rows: review.rows.length(0),
    payload: z.strictObject({
      deal: uuid,
      version: z.string().regex(/^[a-f0-9]{64}$/),
      date: dateBound(),
      amount: rupiah.nonnegative(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('ventureCash'),
    accounts: review.accounts.min(0).max(1),
    rows: review.rows.max(1),
    payload: z.strictObject({
      ...ventureTarget,
      date: dateBound(),
      kind: z.enum(['capital_call', 'capital_refund', 'distribution', 'exit', 'fee_payment']),
      gross: rupiah.positive(),
      net: rupiah.positive(),
      value: rupiah.nonnegative().optional(),
      source: z.strictObject(ventureSource).optional(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.enum(['ventureLink', 'ventureUnlink']),
    accounts: review.accounts.length(1),
    rows: review.rows.length(1),
    payload: z.strictObject({
      ...ventureTarget,
      ...ventureSource,
      event: uuid,
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('installment'),
    payload: z.strictObject({
      principal: rupiah.positive(),
      interest: rupiah.positive(),
      categoryId: uuid,
      note: z.string().trim().min(1).max(990),
      time: z.string().datetime(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.enum(['voidInstallment', 'restoreInstallment']),
    payload: z.strictObject({ original: uuid }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('post'),
    payload: createTransactionBodySchema,
    approval: z
      .strictObject({
        accountName: z.string().min(1).max(255),
        categoryName: z.string().min(1).max(255),
        categoryKey: z.enum(['food', 'transportation', 'shopping', 'income']),
        // Legacy commands may still be replayed to read a committed receipt.
        comparison: z
          .strictObject({
            since: z.string().datetime(),
            zone: z.enum(['WIB', 'WITA', 'WIT']),
            linked: z.array(z.strictObject({ id: uuid, version: uuid })).max(256),
          })
          .optional(),
      })
      .optional(),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('adjust'),
    payload: z.strictObject({
      targetBalance: rupiah,
      note: z.string().max(1000).optional(),
      time: z.string().datetime().optional(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('edit'),
    payload: z.strictObject({
      note: z.string().max(1000),
      amount: rupiah.positive().optional(),
      secondAmount: rupiah.positive().optional(),
    }),
  }),
  z.strictObject({
    ...review,
    operation: z.enum(['trash', 'restore', 'purge']),
  }),
  z.strictObject({
    ...review,
    operation: z.literal('trashDuplicate'),
    accounts: review.accounts.length(1),
    rows: review.rows.length(2),
    payload: z.strictObject({ keep: uuid, zone: z.enum(['WIB', 'WITA', 'WIT']) }),
  }),
]);

export const reviewed = createController(z.object({ body: commandSchema }), async ({ user, body }) => ({
  data: await runBookCommand(user.id, body),
}));

export const installments = createController(
  z.object({
    query: z.strictObject({
      loanId: uuid,
      offset: z.coerce.number().int().min(0).max(1000000).default(0),
    }),
  }),
  async ({ user, query, res }) => {
    res.set('Cache-Control', 'private, no-store');
    return {
      data: await listInstallments(user.id, query.loanId, query.offset),
    };
  },
);

export const receipt = createController(z.object({}), async ({ user, req, res }) => {
  res.set('Cache-Control', 'private, no-store');
  const key = uuid.safeParse(req.get('Idempotency-Key'));
  if (!key.success) throw new ValidationError({ message: 'Expected a command UUID.' });
  return { data: await readBookReceipt(user.id, key.data) };
});

export const settle = createController(
  z.object({
    body: z.strictObject({
      command: uuid,
      source: uuid,
      destination: uuid.optional(),
      schedule: z.literal(true).optional(),
    }),
  }),
  async ({ user, body, res }) => {
    res.set('Cache-Control', 'private, no-store');
    if (body.schedule && body.destination) throw new ValidationError({ message: 'Invalid schedule.' });
    if (body.destination)
      return {
        data: await settleTransfer({
          actor: user.id,
          key: body.command,
          source: body.source,
          destination: body.destination,
        }),
      };
    return {
      data: await settleBookCommand(user.id, body.command, body.source, body.schedule),
    };
  },
);

const safeBalance = z.number().int().min(Number.MIN_SAFE_INTEGER).max(Number.MAX_SAFE_INTEGER);
export const reviewedTransfer = createController(
  z.object({
    body: z.strictObject({
      review: z.strictObject({ source: safeBalance, destination: safeBalance }),
      payload: createTransactionBodySchema,
    }),
  }),
  async ({ user, body, req }) => ({
    data: await createKeyedTransfer({
      actor: user.id,
      key: req.get('Idempotency-Key') ?? '',
      body: body.payload,
      review: body.review,
    }),
  }),
);

export const incoming = createController(
  z.object({
    query: z
      .strictObject({
        accountId: uuid,
        since: z.string().datetime().optional(),
        after: uuid.optional(),
      })
      .refine((q) => !q.after || !!q.since),
  }),
  async ({ user, query, res }) => {
    res.set('Cache-Control', 'private, no-store');
    return { data: await listIncoming(user.id, query) };
  },
);
