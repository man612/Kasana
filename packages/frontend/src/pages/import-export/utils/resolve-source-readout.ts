import type { ResolveSource } from './resolve-mapping';

/** Read the current source rows through the owning format's mapping and resolution rules. */
export function createResolveSourceReadout<Entry>({
  getEntry,
  isResolved,
}: {
  getEntry: (name: string) => Entry | undefined;
  isResolved: (entry: Entry | undefined) => boolean;
}) {
  const isSourceResolved = ({ name }: ResolveSource) => isResolved(getEntry(name));

  return {
    // Count source rows, not mapping keys: one mapping may cover several rows.
    resolvedCount(sources: readonly ResolveSource[]): number {
      let count = 0;
      for (const source of sources) {
        if (isSourceResolved(source)) count += 1;
      }
      return count;
    },
    allResolved(sources: readonly ResolveSource[]): boolean {
      return sources.every(isSourceResolved);
    },
  };
}
