import { afterEach, beforeEach, describe, expect, it, jest } from '@jest/globals';
import { logger } from '@js/utils';
import { redisClient } from '@root/redis-client';

import { ApiKeyRateLimitService as service } from './api-key-rate-limit.service';

jest.mock('@js/utils', () => ({ logger: { info: jest.fn(), error: jest.fn() } }));
// Override the shared unit setup with only this service's Redis contract.
jest.mock('@root/redis-client', () => ({
  redisClient: { get: jest.fn(), setex: jest.fn(), ttl: jest.fn(), del: jest.fn() },
}));

const get = jest.mocked(redisClient.get);
const setex = jest.mocked(redisClient.setex);
const ttl = jest.mocked(redisClient.ttl);
const del = jest.mocked(redisClient.del);
const provider = 'synthetic-provider';
const apiKey = 'synthetic-key-123456';
const key = 'api_key_rate_limit:synthetic-provider:123456';

beforeEach(() => {
  jest.resetAllMocks();
  jest.useFakeTimers().setSystemTime(new Date('2026-02-28T23:59:49.000Z'));
  get.mockResolvedValue(null);
  setex.mockResolvedValue('OK');
  ttl.mockResolvedValue(-2);
  del.mockResolvedValue(0);
});
afterEach(() => {
  jest.useRealTimers();
});

describe('ApiKeyRateLimitService Redis boundary', () => {
  it('stores the supplied reason under the provider and last six characters', async () => {
    await service.markAsRateLimited(provider, apiKey, 'HTTP 429');
    expect(setex).toHaveBeenCalledWith(key, 10, 'HTTP 429');
    expect(setex).toHaveBeenCalledTimes(1);
    expect(JSON.stringify(jest.mocked(logger.info).mock.calls)).not.toContain(apiKey);
  });

  it('uses the default reason when omitted', async () => {
    await service.markAsRateLimited(provider, apiKey);
    expect(setex).toHaveBeenCalledWith(key, 10, 'Rate limit exceeded');
  });

  it('uses a deterministic UTC leap-year month end', async () => {
    jest.setSystemTime(new Date('2028-02-28T23:59:49.000Z'));
    await service.markAsRateLimited(provider, apiKey);
    expect(setex).toHaveBeenCalledWith(key, 86410, 'Rate limit exceeded');
  });

  it('documents the existing sub-second zero TTL behavior when Redis rejects it', async () => {
    jest.setSystemTime(new Date('2026-02-28T23:59:59.500Z'));
    setex.mockRejectedValueOnce(new Error('invalid expire time'));
    await expect(service.markAsRateLimited(provider, apiKey)).resolves.toBeUndefined();
    expect(setex).toHaveBeenCalledWith(key, 0, 'Rate limit exceeded');
    expect(logger.error).toHaveBeenCalledTimes(1);
  });

  it('returns false for a missing key', async () => {
    await expect(service.isRateLimited(provider, apiKey)).resolves.toBe(false);
    expect(get).toHaveBeenCalledWith(key);
  });

  it('returns true for a stored reason, including an empty string', async () => {
    get.mockResolvedValueOnce('HTTP 429').mockResolvedValueOnce('');
    await expect(service.isRateLimited(provider, apiKey)).resolves.toBe(true);
    await expect(service.isRateLimited(provider, apiKey)).resolves.toBe(true);
  });

  it('returns only false when the key is absent', async () => {
    await expect(service.getRateLimitInfo(provider, apiKey)).resolves.toEqual({ isLimited: false });
    expect(get).toHaveBeenCalledWith(key);
    expect(ttl).toHaveBeenCalledWith(key);
  });

  it('returns reason and expiry calculated from the Redis TTL', async () => {
    get.mockResolvedValueOnce('HTTP 429');
    ttl.mockResolvedValueOnce(10);
    await expect(service.getRateLimitInfo(provider, apiKey)).resolves.toEqual({
      isLimited: true,
      reason: 'HTTP 429',
      ttl: 10,
      expiresAt: new Date('2026-02-28T23:59:59.000Z'),
    });
  });

  it.each([-2, -1, 0])('does not manufacture an expiry for a nonpositive TTL (%s)', async (remaining) => {
    get.mockResolvedValueOnce('HTTP 429');
    ttl.mockResolvedValueOnce(remaining);
    await expect(service.getRateLimitInfo(provider, apiKey)).resolves.toEqual({
      isLimited: true,
      reason: 'HTTP 429',
      ttl: undefined,
      expiresAt: undefined,
    });
  });

  it.each([0, 1])('clears the selected key without error when Redis deletes %s rows', async (deleted) => {
    del.mockResolvedValueOnce(deleted);
    await expect(service.clearRateLimit(provider, apiKey)).resolves.toBeUndefined();
    expect(del).toHaveBeenCalledWith(key);
  });

  it('returns all available keys in original order', async () => {
    await expect(service.filterAvailableKeys(provider, ['one', 'two', 'three'])).resolves.toEqual([
      'one',
      'two',
      'three',
    ]);
    expect(get).toHaveBeenCalledTimes(3);
  });

  it('filters limited keys without reordering the remainder', async () => {
    get.mockResolvedValueOnce(null).mockResolvedValueOnce('limited').mockResolvedValueOnce(null);
    await expect(service.filterAvailableKeys(provider, ['one', 'two', 'three'])).resolves.toEqual(['one', 'three']);
    expect(get).toHaveBeenNthCalledWith(2, 'api_key_rate_limit:synthetic-provider:two');
  });

  it('returns an empty list when all keys are limited', async () => {
    get.mockResolvedValue('limited');
    await expect(service.filterAvailableKeys(provider, ['one', 'two'])).resolves.toEqual([]);
  });

  it('does not query Redis for empty input', async () => {
    await expect(service.filterAvailableKeys(provider, [])).resolves.toEqual([]);
    expect(get).not.toHaveBeenCalled();
  });

  it('uses separate identifiers for different suffixes and providers', async () => {
    await service.markAsRateLimited(provider, apiKey);
    await service.markAsRateLimited(provider, 'other-key-654321');
    await service.markAsRateLimited('other-provider', apiKey);
    expect(setex).toHaveBeenNthCalledWith(1, key, 10, 'Rate limit exceeded');
    expect(setex).toHaveBeenNthCalledWith(2, 'api_key_rate_limit:synthetic-provider:654321', 10, 'Rate limit exceeded');
    expect(setex).toHaveBeenNthCalledWith(3, 'api_key_rate_limit:other-provider:123456', 10, 'Rate limit exceeded');
    await service.clearRateLimit(provider, apiKey);
    expect(del).toHaveBeenCalledWith(key);
  });

  it('fails open on read errors and reports them', async () => {
    get.mockRejectedValueOnce(new Error('offline')).mockRejectedValueOnce(new Error('offline'));
    await expect(service.isRateLimited(provider, apiKey)).resolves.toBe(false);
    await expect(service.getRateLimitInfo(provider, apiKey)).resolves.toEqual({ isLimited: false });
    expect(logger.error).toHaveBeenCalledTimes(2);
  });

  it('reports write and delete errors without throwing', async () => {
    setex.mockRejectedValueOnce(new Error('offline'));
    del.mockRejectedValueOnce(new Error('offline'));
    await expect(service.markAsRateLimited(provider, apiKey)).resolves.toBeUndefined();
    await expect(service.clearRateLimit(provider, apiKey)).resolves.toBeUndefined();
    expect(logger.error).toHaveBeenCalledTimes(2);
  });
});
