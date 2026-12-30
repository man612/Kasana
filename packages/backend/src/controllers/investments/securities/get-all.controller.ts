import { createController } from '@controllers/helpers/controller-factory';
import { isIdrOnlyBetaEnabled } from '@services/currencies/idr-beta-policy';
import * as securitiesService from '@services/investments/securities/get-all';
import { z } from 'zod';

export default createController(z.object({}), async () => {
  const data = await securitiesService.getSecurities(isIdrOnlyBetaEnabled() ? { where: { currencyCode: 'IDR' } } : {});
  return { data };
});
