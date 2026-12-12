import { ref } from 'vue';

/** Owns the native disclosure identity, current panel and visited transition rows. */
export const useHoldingRowExpansion = ({ panelIdPrefix }: { panelIdPrefix: string }) => {
  const expandedSecurityId = ref<string | undefined>(undefined);
  const visitedHoldings = ref(new Set<string>());

  const isExpanded = (securityId: string) => expandedSecurityId.value === securityId;
  const panelFor = (securityId: string) => ({
    expanded: isExpanded(securityId),
    visited: visitedHoldings.value.has(securityId),
    panelId: `${panelIdPrefix}-holding-${securityId}`,
  });

  const togglePanel = (securityId: string) => {
    // Keep the transition row after the first visit; only the expanded panel mounts its query.
    visitedHoldings.value.add(securityId);
    expandedSecurityId.value = isExpanded(securityId) ? undefined : securityId;
  };

  const collapseIfMatches = (securityId: string) => {
    if (isExpanded(securityId)) {
      expandedSecurityId.value = undefined;
    }
  };

  return { panelFor, togglePanel, collapseIfMatches };
};
