import { type SupportedLocale, getValidLocale } from '@bt/shared/i18n/locales';
import type { Locale } from 'date-fns';
import enUS from 'date-fns/locale/en-US';
import id from 'date-fns/locale/id';

// English fallback and Indonesia-first startup remain synchronous. Other date
// locales are prepared before publishing the corresponding i18n selection.
const loaded: Partial<Record<SupportedLocale, Locale>> = { en: enUS, id };
const loaders: Record<Exclude<SupportedLocale, 'en' | 'id'>, () => Promise<Locale>> = {
  de: () => import('date-fns/locale/de').then((m) => m.default),
  uk: () => import('date-fns/locale/uk').then((m) => m.default),
  es: () => import('date-fns/locale/es').then((m) => m.default),
  fr: () => import('date-fns/locale/fr').then((m) => m.default),
  sk: () => import('date-fns/locale/sk').then((m) => m.default),
  ru: () => import('date-fns/locale/ru').then((m) => m.default),
  'pt-BR': () => import('date-fns/locale/pt-BR').then((m) => m.default),
  it: () => import('date-fns/locale/it').then((m) => m.default),
};
const pending = new Map<SupportedLocale, Promise<Locale>>();

export function getPreparedDateFnsLocale(locale: string): Locale {
  return loaded[getValidLocale(locale)] ?? enUS;
}

export async function prepareDateFnsLocale(locale: SupportedLocale): Promise<Locale> {
  const existing = loaded[locale];
  if (existing) return existing;
  if (locale === 'en' || locale === 'id') throw new Error('Missing built-in date locale: ' + locale);
  let request = pending.get(locale);
  if (!request) {
    request = loaders[locale]()
      .then((value) => {
        loaded[locale] = value;
        return value;
      })
      .finally(() => pending.delete(locale));
    pending.set(locale, request);
  }
  return request;
}
