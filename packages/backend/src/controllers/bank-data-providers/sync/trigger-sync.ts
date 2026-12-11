import { createController } from '@controllers/helpers/controller-factory';
import { t } from '@i18n/index';
import { NotAllowedError } from '@js/errors';
import { z } from 'zod';

export default createController(z.object({}), async () => {
  throw new NotAllowedError({ message: t({ key: 'bankDataProviders.providerNotAvailable' }) });
});
