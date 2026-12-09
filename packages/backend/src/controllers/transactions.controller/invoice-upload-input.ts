import { API_ERROR_CODES, FEATURES, TRANSACTION_TYPES } from '@bt/shared/types';
import { t } from '@i18n/index';
import { ForbiddenError, ValidationError } from '@js/errors';
import { getRequestFeatureAccess } from '@middlewares/entitlements';
import type { Request } from 'express';
import { z } from 'zod';

export const invoiceUploadSchema = z.object({
  query: z.object({ transactionType: z.nativeEnum(TRANSACTION_TYPES).default(TRANSACTION_TYPES.expense) }),
});

/** Validate the raw upload before checking feature access, within the background handler. */
export const readInvoiceUploadInput = async ({ req }: { req: Request }) => {
  const body: unknown = req.body;
  if (!Buffer.isBuffer(body) || body.length === 0) {
    throw new ValidationError({ message: t({ key: 'invoiceMatching.noFileUploaded' }) });
  }

  const access = await getRequestFeatureAccess({ req, feature: FEATURES.invoice_matching });
  if (access === 'denied') {
    throw new ForbiddenError({
      code: API_ERROR_CODES.planRequired,
      message: 'This feature is not included in your current plan.',
    });
  }

  return { bytes: body, access };
};
