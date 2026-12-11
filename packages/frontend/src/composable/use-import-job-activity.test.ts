import { describe, expect, it } from 'vitest';
import { ref } from 'vue';

import { useImportJobActivity } from './use-import-job-activity';

describe('useImportJobActivity', () => {
  it('distinguishes the enqueue gap, active progress, retained results and reset', () => {
    const progress = ref<{ status: string } | null>(null);
    const activity = useImportJobActivity({ progress });
    const state = () => [activity.isExecuting.value, activity.hasActiveJob.value];
    expect(state()).toEqual([false, false]);

    activity.isEnqueuing.value = true;
    expect(state()).toEqual([true, true]);
    activity.isEnqueuing.value = false;
    expect(state()).toEqual([false, false]);

    for (const status of ['queued', 'running']) {
      progress.value = { status };
      expect(state()).toEqual([true, true]);
    }
    for (const status of ['completed', 'failed']) {
      progress.value = { status };
      expect(state()).toEqual([false, true]);
    }
    progress.value = null;
    expect(state()).toEqual([false, false]);
  });

  it('does not share enqueue ownership or progress between independent stores', () => {
    const aProgress = ref<{ status: string } | null>(null);
    const bProgress = ref<{ status: string } | null>(null);
    const a = useImportJobActivity({ progress: aProgress });
    const b = useImportJobActivity({ progress: bProgress });
    a.isEnqueuing.value = true;
    expect(b.isExecuting.value).toBe(false);
    expect(b.hasActiveJob.value).toBe(false);
    bProgress.value = { status: 'completed' };
    expect(a.isExecuting.value).toBe(true);
    a.isEnqueuing.value = false;
    expect(a.hasActiveJob.value).toBe(false);
    expect(b.hasActiveJob.value).toBe(true);
  });
});
