import { prepareDateFnsLocale } from '@/lib/date-fns-locales';
import { captureException } from '@/lib/sentry';
import {
  DEFAULT_LOCALE,
  SUPPORTED_LOCALES as LOCALES,
  type SupportedLocale,
  isSupportedLocale,
} from '@bt/shared/i18n/locales';
import { compile } from '@intlify/core-base';
import { type I18n, type MessageCompiler, type MessageFunction, createI18n } from 'vue-i18n';
import type { RouteLocationNormalized } from 'vue-router';

// Import common chunk synchronously for initial load (en only)
import enCommon from './locales/chunks/en/common.json';
import type {
  I18nChunkName,
  LoadedChunksMap,
  LocaleChunkModule,
  LocaleChunkModules,
  LocaleChunkRegistry,
} from './types';

const SUPPORTED_LOCALES = Object.values(LOCALES);

export const FLAG_SRCS: Record<SupportedLocale, string> = {
  [LOCALES.ENGLISH]: '/img/flags/gb.svg',
  [LOCALES.UKRAINIAN]: '/img/flags/ua.svg',
  [LOCALES.SPANISH]: '/img/flags/es.png',
  [LOCALES.INDONESIAN]: '/img/flags/id.svg',
  [LOCALES.RUSSIAN]: '/img/flags/ru.svg',
  [LOCALES.SLOVAK]: '/img/flags/sk.svg',
  [LOCALES.GERMAN]: '/img/flags/de.svg',
  [LOCALES.FRENCH]: '/img/flags/fr.svg',
  [LOCALES.BRAZILIAN_PORTUGUESE]: '/img/flags/br.svg',
  [LOCALES.ITALIAN]: '/img/flags/it.svg',
};

// Track which chunks have been loaded per locale
const loadedChunks: LoadedChunksMap = new Map([['en', new Set<I18nChunkName>(['common'])]]);

function buildLocaleRegistry(modules: LocaleChunkModules, prefix: string): LocaleChunkRegistry {
  const registry: LocaleChunkRegistry = {};
  for (const [path, loader] of Object.entries(modules)) {
    const chunk = path.slice(prefix.length, -'.json'.length) as I18nChunkName;
    registry[chunk] = loader;
  }
  return registry;
}

// English is the fallback and Indonesian is the default on first visit. Keep only
// their lookup tables on the initial path; translation payloads are still lazy.
const eagerRegistries = {
  en: buildLocaleRegistry(
    import.meta.glob<LocaleChunkModule>(['./locales/chunks/en/**/*.json', '!./locales/chunks/en/common.json']),
    './locales/chunks/en/',
  ),
  id: buildLocaleRegistry(import.meta.glob<LocaleChunkModule>('./locales/chunks/id/**/*.json'), './locales/chunks/id/'),
};
const lazyRegistryModules = import.meta.glob<{ default: LocaleChunkModules }>('./locales/chunks/*/chunk-loaders.ts');
const pendingRegistries = new Map<string, Promise<LocaleChunkRegistry>>();

function loadSecondaryRegistry(locale: string): Promise<LocaleChunkRegistry> {
  const cached = pendingRegistries.get(locale);
  if (cached) return cached;
  const load = lazyRegistryModules[`./locales/chunks/${locale}/chunk-loaders.ts`];
  if (!load) return Promise.resolve({});
  const pending = load()
    .then(({ default: modules }) => buildLocaleRegistry(modules, './'))
    .catch((error) => {
      pendingRegistries.delete(locale);
      throw error;
    });
  pendingRegistries.set(locale, pending);
  return pending;
}

// A broken translation string (e.g. an unescaped "@", which vue-i18n reads as
// special syntax) throws while rendering and takes the whole page down. Catch
// that and show the raw text instead, so one bad string can't crash the app.
export const resilientMessageCompiler: MessageCompiler = (message, context) => {
  try {
    return compile(message, context);
  } catch (error) {
    const fallbackText = typeof message === 'string' ? message : context.key;

    console.warn(
      `[i18n] Failed to compile translation for key "${context.key}" (locale "${context.locale}"). ` +
        `Rendering its raw text as a fallback.`,
      error,
    );

    const renderRawText: MessageFunction = () => fallbackText;
    return renderRawText;
  }
};

const SLAVIC_PLURAL_INDEX: Record<string, number> = { one: 0, few: 1 };

// vue-i18n's default three-branch rule is [zero, one, many]; these locales are
// written [one, few, many]. Clamping covers keys with fewer branches than that,
// which would otherwise resolve to a branch vue-i18n throws on.
export const createSlavicPluralRule = ({ locale }: { locale: string }) => {
  const rules = new Intl.PluralRules(locale);
  return (choice: number, choicesLength: number) =>
    Math.min(SLAVIC_PLURAL_INDEX[rules.select(Math.abs(choice))] ?? 2, choicesLength - 1);
};

const SLAVIC_LOCALES = [LOCALES.UKRAINIAN, LOCALES.RUSSIAN, LOCALES.SLOVAK];

// Create i18n instance with common chunk pre-loaded
// eslint-disable-next-line @typescript-eslint/no-explicit-any
export const i18n: I18n<any, {}, {}, string, false> = createI18n<{}, string, false>({
  legacy: false,
  locale: DEFAULT_LOCALE,
  fallbackLocale: DEFAULT_LOCALE,
  messages: {
    en: enCommon,
  },
  messageCompiler: resilientMessageCompiler,
  pluralRules: Object.fromEntries(SLAVIC_LOCALES.map((locale) => [locale, createSlavicPluralRule({ locale })])),
  globalInjection: true,
  missingWarn: process.env.NODE_ENV === 'development',
  fallbackWarn: process.env.NODE_ENV === 'development',
});

/**
 * Load a specific chunk for a locale
 */
async function loadChunk({ locale, chunk }: { locale: string; chunk: I18nChunkName }): Promise<void> {
  // Create + store the per-locale Set synchronously (pre-await) so parallel
  // loadChunk calls share one reference; otherwise the last resolver overwrites
  // the others and the tracked Set loses chunks setLocale() then re-fetches.
  let localeChunks = loadedChunks.get(locale);
  if (!localeChunks) {
    localeChunks = new Set<I18nChunkName>();
    loadedChunks.set(locale, localeChunks);
  }

  // Skip if already loaded
  if (localeChunks.has(chunk)) {
    return;
  }

  // Validate locale
  if (!SUPPORTED_LOCALES.includes(locale as SupportedLocale)) {
    console.warn(`Locale "${locale}" is not supported.`);
    return;
  }

  try {
    const registry = locale === 'en' || locale === 'id' ? eagerRegistries[locale] : await loadSecondaryRegistry(locale);
    const loader = registry[chunk];
    if (!loader) {
      console.warn(`Chunk "${chunk}" not found for locale "${locale}".`);

      // Secondary translations can lag English; missing English is a source defect.
      if (locale === DEFAULT_LOCALE) {
        captureException({
          error: new Error(`i18n chunk "${chunk}" missing for locale "${locale}"`),
          context: { chunk, locale },
        });
      }
      return;
    }
    const messages = await loader();
    const payload = messages?.default;

    // A module that resolves without message content means the asset came back as
    // something other than the JSON chunk. Raised as an error so it takes the same
    // path as a failed fetch and the chunk stays retryable.
    if (!payload || typeof payload !== 'object') {
      throw new Error(`Chunk "${chunk}" for locale "${locale}" resolved without message content`);
    }

    // Merge into existing messages
    i18n.global.mergeLocaleMessage(locale as SupportedLocale, payload as Record<string, unknown>);

    // Track as loaded
    localeChunks.add(chunk);

    if (process.env.NODE_ENV === 'development') {
      console.log(`[i18n] Loaded chunk "${chunk}" for locale "${locale}"`);
    }
  } catch (error) {
    // Swallowed so one unreachable chunk can't break a route transition — the chunk stays
    // out of `localeChunks`, which is how callers (and `ensureChunkLoaded`) tell it failed.
    // Reported because the visible symptom is missing text on screen — raw dotted key
    // paths when it is the English copy that failed — which otherwise only ever shows
    // up in a console nobody is watching.
    console.error(`Failed to load chunk "${chunk}" for locale "${locale}":`, error);
    captureException({ error, context: { chunk, locale } });
  }
}

/**
 * Load multiple chunks for a locale in parallel
 */
export async function loadChunks({ locale, chunks }: { locale: string; chunks: I18nChunkName[] }): Promise<void> {
  // Every non-en chunk is paired with its English copy. Community translations can lag new
  // source keys, so a translated chunk is routinely missing some (and a brand-new
  // chunk file may not exist for the locale at all). `fallbackLocale` can only
  // resolve those keys if the English messages for that same chunk are in the
  // store, and nothing else ever loads them — only `en/common` is preloaded.
  const locales = locale === DEFAULT_LOCALE ? [locale] : [locale, DEFAULT_LOCALE];

  await Promise.all(locales.flatMap((each) => chunks.map((chunk) => loadChunk({ locale: each, chunk }))));
}

// Per-chunk load promises keyed by chunk name. Used by components that can
// appear outside their owning route (e.g. dialogs opened from a global field)
// to dedupe concurrent ensure-calls across component instances. The locale
// dimension is intentionally omitted: setLocale() reloads every chunk already
// tracked in loadedChunks, so a resolved promise from a prior locale still
// reflects messages-present in the new locale.
const ensureChunkPromises = new Map<I18nChunkName, Promise<void>>();

/**
 * Ensure a chunk is loaded for the current locale. Subsequent calls reuse the
 * in-flight or resolved promise, so callers can invoke this on every mount
 * without worrying about duplicate network requests.
 */
export function ensureChunkLoaded(chunk: I18nChunkName): Promise<void> {
  let promise = ensureChunkPromises.get(chunk);
  if (!promise) {
    const locale = getCurrentLocale();
    // `loadChunk` reports failure by leaving the chunk out of `loadedChunks` rather than
    // rejecting. Dropping the cached promise in that case lets the next caller retry —
    // otherwise one flaky fetch leaves the tab rendering raw key paths for that chunk
    // until a full reload.
    promise = loadChunks({ locale, chunks: [chunk] }).then(() => {
      if (!loadedChunks.get(locale)?.has(chunk)) ensureChunkPromises.delete(chunk);
    });
    ensureChunkPromises.set(chunk, promise);
  }
  return promise;
}

/**
 * Load chunks required for a route (collects from route and all parent routes)
 */
export async function loadChunksForRoute({
  route,
}: {
  route: Pick<RouteLocationNormalized, 'matched'>;
}): Promise<void> {
  const locale = i18n.global.locale.value;
  const requiredChunks = new Set<I18nChunkName>();

  // Collect chunks from route and all matched (parent) routes
  for (const matched of route.matched) {
    const chunks = matched.meta?.i18nChunks;
    if (chunks) {
      chunks.forEach((chunk) => requiredChunks.add(chunk));
    }
  }

  if (requiredChunks.size > 0) {
    await loadChunks({ locale, chunks: Array.from(requiredChunks) });
  }
}

/**
 * Reload all loaded chunks when locale changes
 */
async function reloadChunksForLocale({ locale }: { locale: string }): Promise<void> {
  const currentLocale = i18n.global.locale.value;
  const currentChunks = loadedChunks.get(currentLocale);

  if (!currentChunks || currentChunks.size === 0) {
    // At minimum, load the common chunk
    await loadChunks({ locale, chunks: ['common'] });
    return;
  }

  // Load all previously loaded chunks for the new locale
  await loadChunks({ locale, chunks: Array.from(currentChunks) });
}

/**
 * Get current locale
 */
export function getCurrentLocale(): string {
  return i18n.global.locale.value;
}

let localeSelection = 0;

/** Prepare the selected language before publishing and persisting it. */
export async function setLocale(locale: string): Promise<boolean> {
  if (!isSupportedLocale(locale)) {
    console.warn('Unsupported locale:', locale);
    return false;
  }
  const selection = ++localeSelection;
  try {
    await Promise.all([reloadChunksForLocale({ locale }), prepareDateFnsLocale(locale)]);
  } catch (error) {
    captureException({ error, context: { locale, stage: 'prepare-date-locale' } });
    console.warn('Could not prepare locale:', error);
    return false;
  }
  // A slower previous selection must not overwrite the latest selection.
  if (selection !== localeSelection) return false;
  i18n.global.locale.value = locale;
  localStorage.setItem('preferred-locale', locale);
  return true;
}

/**
 * Private Indonesian deployment: default to Bahasa Indonesia on first visit.
 * A language explicitly selected in Settings remains authoritative.
 * English stays the translation fallback for missing community translations.
 */
export function initializeLocale(): string {
  const storedLocale = localStorage.getItem('preferred-locale');
  if (storedLocale && isSupportedLocale(storedLocale)) return storedLocale;

  return LOCALES.INDONESIAN;
}
