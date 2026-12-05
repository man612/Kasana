import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { prepare, capture } = vi.hoisted(() => ({
  prepare: vi.fn<(locale: string) => Promise<unknown>>(),
  capture: vi.fn(),
}));
vi.mock('@/lib/date-fns-locales', () => ({ prepareDateFnsLocale: prepare }));
vi.mock('@/lib/sentry', () => ({ captureException: capture }));

import { getCurrentLocale, i18n, setLocale } from './index';

beforeEach(() => {
  i18n.global.locale.value = 'en';
  localStorage.clear();
  prepare.mockReset().mockResolvedValue(undefined);
  capture.mockClear();
});
afterEach(() => vi.restoreAllMocks());

describe('locale publication boundary', () => {
  it('publishes and persists only after the date locale is prepared', async () => {
    const deferred = Promise.withResolvers<unknown>();
    prepare.mockReturnValueOnce(deferred.promise);
    const change = setLocale('de');
    expect(getCurrentLocale()).toBe('en');
    expect(localStorage.getItem('preferred-locale')).toBeNull();
    deferred.resolve(undefined);
    await expect(change).resolves.toBe(true);
    expect(getCurrentLocale()).toBe('de');
    expect(localStorage.getItem('preferred-locale')).toBe('de');
  });
  it('retains the previous locale if the date chunk fails', async () => {
    vi.spyOn(console, 'warn').mockImplementation(() => {});
    const failure = new Error('synthetic chunk failure');
    prepare.mockRejectedValueOnce(failure);
    await expect(setLocale('fr')).resolves.toBe(false);
    expect(getCurrentLocale()).toBe('en');
    expect(localStorage.getItem('preferred-locale')).toBeNull();
    expect(capture).toHaveBeenCalledWith({ error: failure, context: { locale: 'fr', stage: 'prepare-date-locale' } });
  });
  it('does not allow a slower earlier selection to overwrite the latest one', async () => {
    const earlier = Promise.withResolvers<unknown>();
    prepare.mockReturnValueOnce(earlier.promise);
    const old = setLocale('de');
    await expect(setLocale('id')).resolves.toBe(true);
    earlier.resolve(undefined);
    await expect(old).resolves.toBe(false);
    expect(getCurrentLocale()).toBe('id');
    expect(localStorage.getItem('preferred-locale')).toBe('id');
  });
  it('rejects an unsupported locale without loading or persisting it', async () => {
    vi.spyOn(console, 'warn').mockImplementation(() => {});
    await expect(setLocale('unsupported')).resolves.toBe(false);
    expect(prepare).not.toHaveBeenCalled();
    expect(getCurrentLocale()).toBe('en');
  });
});
