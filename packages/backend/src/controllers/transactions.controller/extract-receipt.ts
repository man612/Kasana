import { createController } from '@controllers/helpers/controller-factory';
import { scanReceipt } from '@services/invoice-matching/scan-receipt.service';

import { invoiceUploadSchema, readInvoiceUploadInput } from './invoice-upload-input';

export default createController(
  invoiceUploadSchema,
  async ({ user, query, req }) => {
    const { bytes, access } = await readInvoiceUploadInput({ req });

    const data = await scanReceipt({ userId: user.id, bytes, transactionType: query.transactionType, access });

    return { data };
  },
  { inBackground: true },
);
