import { format } from 'date-fns';
import { describe, expect, it } from 'vitest';

import { getPreparedDateFnsLocale, prepareDateFnsLocale } from './date-fns-locales';

describe('date locale loading', () => {
  it('keeps English and Indonesian available synchronously', () => {
    expect(getPreparedDateFnsLocale('en').code).toBe('en-US');
    expect(getPreparedDateFnsLocale('id').code).toBe('id');
    expect(getPreparedDateFnsLocale('invalid').code).toBe('en-US');
    expect(format(new Date(2025, 0, 1), 'MMMM', { locale: getPreparedDateFnsLocale('id') })).toBe('Januari');
  });
  it.each([
    ['de', 'de'],
    ['uk', 'uk'],
    ['es', 'es'],
    ['fr', 'fr'],
    ['sk', 'sk'],
    ['ru', 'ru'],
    ['pt-BR', 'pt-BR'],
    ['it', 'it'],
  ] as const)('prepares and caches the actual %s locale', async (locale, code) => {
    const [first, second] = await Promise.all([prepareDateFnsLocale(locale), prepareDateFnsLocale(locale)]);
    expect(first.code).toBe(code);
    expect(second).toBe(first);
    expect(getPreparedDateFnsLocale(locale)).toBe(first);
  });
});
