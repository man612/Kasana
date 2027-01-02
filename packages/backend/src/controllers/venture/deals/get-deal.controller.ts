import { booleanQuery, recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { serializeVentureDeal } from '@root/serializers';
import { getVentureDeal } from '@services/venture/deals/get.service';
import { ventureReviewVersion } from '@services/venture/events/reviewed-event';
import { computeDealMetrics } from '@services/venture/metrics/get-deal-metrics.service';
import { z } from 'zod';

export default createController(
  z.object({
    params: z.object({ id: recordId() }),
    query: z
      .object({
        includeEvents: booleanQuery().optional(),
        includeMetrics: booleanQuery().optional(),
      })
      .optional(),
  }),
  async ({ user, params, query }) => {
    const deal = await getVentureDeal({
      userId: user.id,
      dealId: params.id,
      includeEvents: query?.includeEvents || query?.includeMetrics,
    });
    const data = serializeVentureDeal(deal);
    if (!query?.includeMetrics) return { data };
    return {
      data: {
        ...data,
        events: query.includeEvents ? data.events : undefined,
        reviewVersion: ventureReviewVersion(deal, deal.events ?? []),
        metrics: computeDealMetrics({ deal, events: deal.events ?? [] }),
      },
    };
  },
);
