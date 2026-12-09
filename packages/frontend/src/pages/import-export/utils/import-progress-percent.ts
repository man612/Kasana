/** Display-only progress for jobs that can start before the worker reports a total. */
export function importProgressPercent(
  progress: { status: string; processedCount: number; totalCount: number } | null | undefined,
): number {
  if (!progress) return 0;
  if (!progress.totalCount) return progress.status === 'completed' ? 100 : 5;
  return Math.min(100, Math.round((progress.processedCount / progress.totalCount) * 100));
}
