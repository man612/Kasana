import type { Router } from 'vue-router';

type SentryModule = typeof import('@sentry/vue');
type SentryOptions = NonNullable<Parameters<SentryModule['init']>[0]>;

type ErrorEvent = Parameters<NonNullable<SentryOptions['beforeSend']>>[0];
type TransactionEvent = Parameters<NonNullable<SentryOptions['beforeSendTransaction']>>[0];
type Breadcrumb = Parameters<NonNullable<SentryOptions['beforeBreadcrumb']>>[0];
type Span = Parameters<NonNullable<SentryOptions['beforeSendSpan']>>[0];

const UNKNOWN_ROUTE = '/_unmatched';
const EXTERNAL_ROUTE = '/_external';

export function createSentryUrlBoundary({ router, origin }: { router: Pick<Router, 'resolve'>; origin: string }) {
  function routePath(value: string): string {
    if (value === EXTERNAL_ROUTE) return EXTERNAL_ROUTE;

    try {
      // Only resolve absolute HTTP URLs and root-relative paths.
      // Never fall back to the original input.
      if (!value.startsWith('/') && !/^https?:\/\//i.test(value)) {
        return UNKNOWN_ROUTE;
      }

      const url = new URL(value, origin);

      if (url.origin !== origin) {
        return EXTERNAL_ROUTE;
      }

      const record = router.resolve(url.pathname).matched.at(-1);

      if (!record || record.path.includes(':pathMatch')) {
        return UNKNOWN_ROUTE;
      }

      return record.path;
    } catch {
      return UNKNOWN_ROUTE;
    }
  }

  function normalizedUrl(value: string): string {
    if (!value) return '';

    const path = routePath(value);

    return path === EXTERNAL_ROUTE ? EXTERNAL_ROUTE : `${origin}${path}`;
  }

  function normalizeRequest<T extends ErrorEvent | TransactionEvent>(event: T): T {
    if (!event.request) return event;

    const request = { ...event.request };

    if (typeof request.url === 'string') {
      request.url = normalizedUrl(request.url);
    }

    // Preserve the field's presence without retaining request values.
    if (request.query_string !== undefined) {
      request.query_string = '';
    }

    if (request.headers) {
      const headers = { ...request.headers };

      for (const key of Object.keys(headers)) {
        if (key.toLowerCase() === 'referer') {
          const value = headers[key];

          if (typeof value === 'string') {
            headers[key] = normalizedUrl(value);
          }
        }
      }

      request.headers = headers;
    }

    return { ...event, request };
  }

  function normalizeBreadcrumb(breadcrumb: Breadcrumb): Breadcrumb {
    if (breadcrumb.category !== 'navigation' || !breadcrumb.data) {
      return breadcrumb;
    }

    const data = { ...breadcrumb.data };

    for (const key of ['from', 'to'] as const) {
      const value = data[key];

      if (typeof value === 'string') {
        data[key] = value ? routePath(value) : '';
      }
    }

    return { ...breadcrumb, data };
  }

  function normalizeSpanData<T extends Record<string, unknown>>(data: T): T {
    const result: Record<string, unknown> = { ...data };

    for (const key of ['http.url', 'url.full', 'url', 'http.request.header.referer'] as const) {
      const value = result[key];

      if (typeof value === 'string') {
        result[key] = normalizedUrl(value);
      }
    }

    if (typeof result['url.path'] === 'string') {
      result['url.path'] = result['url.path'] ? routePath(result['url.path']) : '';
    }

    for (const key of ['url.query', 'http.query', 'http.fragment'] as const) {
      if (key in result) result[key] = '';
    }

    return result as T;
  }

  function normalizeSpan(span: Span): Span {
    // The SDK sends HTTP span descriptions separately from URL attributes.
    const httpLabel = span.op === 'http.client' && span.description?.match(/^([A-Z]+) ((?:https?:\/\/|\/).+)$/i);

    return {
      ...span,
      ...(httpLabel ? { description: `${httpLabel[1]} ${routePath(httpLabel[2]!)}` } : {}),
      ...(span.data ? { data: normalizeSpanData(span.data) } : {}),
    };
  }

  function normalizeError(event: ErrorEvent): ErrorEvent {
    const normalized = normalizeRequest(event);

    return {
      ...normalized,
      ...(normalized.breadcrumbs ? { breadcrumbs: normalized.breadcrumbs.map(normalizeBreadcrumb) } : {}),
    };
  }

  function normalizeTransaction(event: TransactionEvent): TransactionEvent {
    const normalized = normalizeRequest(event);

    return {
      ...normalized,
      ...(normalized.breadcrumbs ? { breadcrumbs: normalized.breadcrumbs.map(normalizeBreadcrumb) } : {}),
      ...(normalized.spans ? { spans: normalized.spans.map(normalizeSpan) } : {}),
      ...(normalized.contexts?.trace?.data
        ? {
            contexts: {
              ...normalized.contexts,
              trace: {
                ...normalized.contexts.trace,
                data: normalizeSpanData(normalized.contexts.trace.data),
              },
            },
          }
        : {}),
    };
  }

  return {
    normalizeBreadcrumb,
    normalizeError,
    normalizeTransaction,
    normalizeSpan,
  };
}
