import { API_ERROR_CODES, FEATURES, TRANSACTION_TYPES } from '@bt/shared/types';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { getRequestFeatureAccess } from '@middlewares/entitlements';
import type { Request } from 'express';

import { invoiceUploadSchema, readInvoiceUploadInput } from './invoice-upload-input';

jest.mock('@i18n/index', () => ({ t: ({ key }: { key: string }) => key }));
jest.mock('@middlewares/entitlements', () => ({ getRequestFeatureAccess: jest.fn() }));

const getAccess = jest.mocked(getRequestFeatureAccess);
const request = (body: unknown) => ({ body }) as Request;

describe('invoice upload input', () => {
  beforeEach(() => {
    getAccess.mockReset();
  });

  it('retains default expense and explicit income query validation', () => {
    expect(invoiceUploadSchema.parse({ query: {} }).query.transactionType).toBe(TRANSACTION_TYPES.expense);
    expect(
      invoiceUploadSchema.parse({ query: { transactionType: TRANSACTION_TYPES.income } }).query.transactionType,
    ).toBe(TRANSACTION_TYPES.income);
    expect(invoiceUploadSchema.safeParse({ query: { transactionType: 'invalid' } }).success).toBe(false);
  });

  it.each([undefined, 'not bytes', Buffer.alloc(0)])(
    'rejects invalid body before checking access: %p',
    async (body) => {
      await expect(readInvoiceUploadInput({ req: request(body) })).rejects.toMatchObject({
        httpCode: 422,
        message: 'invoiceMatching.noFileUploaded',
      });
      expect(getAccess).not.toHaveBeenCalled();
    },
  );

  it.each(['plan', 'trial'] as const)('passes the exact bytes and %s access through', async (access) => {
    const bytes = Buffer.from('synthetic');
    const req = request(bytes);
    getAccess.mockResolvedValue(access);
    const result = await readInvoiceUploadInput({ req });
    expect(result.bytes).toBe(bytes);
    expect(result.access).toBe(access);
    expect(getAccess).toHaveBeenCalledTimes(1);
    expect(getAccess).toHaveBeenCalledWith({ req, feature: FEATURES.invoice_matching });
  });

  it('rejects denied access with the existing error contract', async () => {
    getAccess.mockResolvedValue('denied');
    await expect(readInvoiceUploadInput({ req: request(Buffer.from('synthetic')) })).rejects.toMatchObject({
      httpCode: 403,
      code: API_ERROR_CODES.planRequired,
      message: 'This feature is not included in your current plan.',
    });
  });

  it('propagates entitlement resolution failures unchanged', async () => {
    const error = new Error('synthetic entitlement failure');
    getAccess.mockRejectedValue(error);
    await expect(readInvoiceUploadInput({ req: request(Buffer.from('synthetic')) })).rejects.toBe(error);
  });
});
