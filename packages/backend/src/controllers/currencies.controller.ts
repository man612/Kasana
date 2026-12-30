import { createController } from '@controllers/helpers/controller-factory';
import { isIdrOnlyBetaEnabled } from '@services/currencies/idr-beta-policy';
import { getAllSystemCurrencies } from '@services/system-currencies';
import { z } from 'zod';

const schema = z.object({});

export default createController(schema, async () => {
  const data = await getAllSystemCurrencies();

  return { data: isIdrOnlyBetaEnabled() ? data.filter((item) => item.code === 'IDR') : data };
});
