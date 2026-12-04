import { afterEach, describe, expect, it } from '@jest/globals';

import { monobankTokenFingerprint } from './token-fingerprint';

const originalSecret = process.env.APPLICATION_JWT_SECRET;

afterEach(() => {
  if (originalSecret === undefined) delete process.env.APPLICATION_JWT_SECRET;
  else process.env.APPLICATION_JWT_SECRET = originalSecret;
});

describe('Monobank token fingerprints', () => {
  it('is deterministic, full length, and domain-separated', () => {
    process.env.APPLICATION_JWT_SECRET = 'synthetic-test-secret';
    const token = 'synthetic-token';
    const cache = monobankTokenFingerprint(token, 'client-info-cache');
    expect(cache).toMatch(/^[a-f0-9]{64}$/);
    expect(monobankTokenFingerprint(token, 'client-info-cache')).toBe(cache);
    expect(monobankTokenFingerprint(token, 'sync-job')).not.toBe(cache);
    expect(monobankTokenFingerprint('another-token', 'client-info-cache')).not.toBe(cache);
    process.env.APPLICATION_JWT_SECRET = 'another-synthetic-secret';
    expect(monobankTokenFingerprint(token, 'client-info-cache')).not.toBe(cache);
  });

  it('fails closed without a secret', () => {
    delete process.env.APPLICATION_JWT_SECRET;
    expect(() => monobankTokenFingerprint('synthetic-token', 'sync-job')).toThrow('APPLICATION_JWT_SECRET');
  });
});
