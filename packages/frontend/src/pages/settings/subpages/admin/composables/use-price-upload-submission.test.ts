import { describe, expect, it, vi } from 'vitest';

import { usePriceUploadSubmission } from './use-price-upload-submission';

type Payload = { symbol: string; dates: string[] };
const usd = { symbol: 'SYNTH-USD', dates: ['2026-01-02'] };
const idr = { symbol: 'SYNTH-IDR', dates: ['2026-01-03'] };
const result = { inserted: 1, duplicates: 0, filtered: 0 };
const handlers = () => ({ success: vi.fn(), failure: vi.fn() });

describe('price upload submission ownership', () => {
  it.each(['resolves', 'rejects'] as const)('blocks a second write until the prior visit %s', async (outcome) => {
    let resolve!: (value: typeof result) => void;
    let reject!: (error: Error) => void;
    const delayed = new Promise<typeof result>((ok, fail) => {
      resolve = ok;
      reject = fail;
    });
    const write = vi
      .fn<(payload: Payload) => Promise<typeof result>>()
      .mockReturnValueOnce(delayed)
      .mockResolvedValueOnce(result);
    const upload = usePriceUploadSubmission(write);
    const oldVisit = handlers();
    const newVisit = handlers();
    const first = upload.submit(usd, oldVisit);
    expect(upload.pending.value).toBe(true);
    await upload.submit(usd, oldVisit);
    upload.invalidate();
    await upload.submit(idr, newVisit);
    expect(write.mock.calls).toEqual([[usd]]);
    expect(upload.pending.value).toBe(true);

    if (outcome === 'resolves') resolve(result);
    else reject(new Error('old write failed'));
    await first;
    expect(oldVisit.success).not.toHaveBeenCalled();
    expect(oldVisit.failure).not.toHaveBeenCalled();
    expect(upload.pending.value).toBe(false);
    await upload.submit(idr, newVisit);
    expect(write.mock.calls).toEqual([[usd], [idr]]);
    expect(newVisit.success).toHaveBeenCalledExactlyOnceWith(result);
    expect(newVisit.failure).not.toHaveBeenCalled();
  });

  it('reports an active visit failure and permits an explicit retry', async () => {
    const error = new Error('current write failed');
    const write = vi
      .fn<(payload: Payload) => Promise<typeof result>>()
      .mockRejectedValueOnce(error)
      .mockResolvedValueOnce(result);
    const upload = usePriceUploadSubmission(write);
    const active = handlers();
    await upload.submit(idr, active);
    expect(active.failure).toHaveBeenCalledExactlyOnceWith(error);
    expect(active.success).not.toHaveBeenCalled();
    expect(upload.pending.value).toBe(false);
    await upload.submit(idr, active);
    expect(active.success).toHaveBeenCalledExactlyOnceWith(result);
  });
});
