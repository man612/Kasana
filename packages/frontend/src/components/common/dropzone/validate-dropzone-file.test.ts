import { describe, expect, it, vi } from 'vitest';

import { validateDropzoneFile } from './validate-dropzone-file';

describe('dropzone file validation', () => {
  it('uses the caller oversized message before calling the custom validator, including size zero', () => {
    const runValidator = vi.fn(() => 'bad file');
    const oversizedMessage = vi.fn((size: number) => `limit-${size}`);
    expect(validateDropzoneFile({ file: { size: 1 }, maxSize: 0, runValidator, oversizedMessage })).toBe('limit-0');
    expect(runValidator).not.toHaveBeenCalled();
    expect(oversizedMessage).toHaveBeenCalledWith(0);
  });

  it.each([null, undefined, '', ' ', 'rejected'])(
    'preserves exactly the validator outcome %j at the edge',
    (result) => {
      const oversizedMessage = vi.fn();
      expect(
        validateDropzoneFile({
          file: { size: 4 },
          maxSize: 4,
          runValidator: () => result,
          oversizedMessage,
        }),
      ).toBe(result || null);
      expect(oversizedMessage).not.toHaveBeenCalled();
    },
  );
});
