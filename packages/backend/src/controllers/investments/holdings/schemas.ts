import { recordId } from '@common/lib/zod/custom-types';
import { z } from 'zod';

import { SecuritySearchResultSchema } from '../security-search-result.schema';

export { SecuritySearchResultSchema } from '../security-search-result.schema';

/** Body of `POST /investments/holding`: a portfolio plus exactly one of an existing security and a search hit. */
export const createHoldingBodySchema = z
  .object({
    portfolioId: recordId(),
  })
  .and(
    z.union([
      z.object({ securityId: recordId(), searchResult: z.undefined().optional() }),
      z.object({ securityId: z.undefined().optional(), searchResult: SecuritySearchResultSchema }),
    ]),
  );

/** Body of `DELETE /investments/holding`; the MCP `delete_holding` tool reads its shape. */
export const deleteHoldingBodySchema = z.object({
  portfolioId: recordId(),
  securityId: recordId(),
  force: z.boolean().optional(),
});
