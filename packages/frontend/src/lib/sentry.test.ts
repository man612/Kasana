import { afterEach, describe, expect, it, vi } from 'vitest';
import { createApp } from 'vue';
import { createMemoryHistory, createRouter } from 'vue-router';

import { clearSentryUser, initSentry, setSentryUser } from './sentry';

type SentryModule = typeof import('@sentry/vue');
type SentryOptions = NonNullable<Parameters<SentryModule['init']>[0]>;

const fixture = vi.hoisted(() => ({
  config: {
    sentryDsn: '',
    sentryRelease: 'synthetic-release',
  },
  loadSdk: vi.fn(),
  init: vi.fn(),
  tracing: vi.fn(),
  replay: vi.fn(),
  setUser: vi.fn(),
}));

vi.mock('@/common/config', () => ({
  config: fixture.config,
}));

vi.mock('@sentry/vue', () => {
  fixture.loadSdk();

  return {
    init: fixture.init,
    browserTracingIntegration: fixture.tracing,
    replayIntegration: fixture.replay,
    setUser: fixture.setUser,
  };
});

afterEach(() => {
  vi.unstubAllEnvs();
});

describe('optional Sentry URL boundary', () => {
  it('minimizes verified URL fields while preserving diagnostics and disabled behavior', async () => {
    const origin = window.location.origin;

    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/dashboard', component: {} },
        { path: '/account/:id', component: {} },
        { path: '/:pathMatch(.*)*', component: {} },
      ],
    });

    const app = createApp({});

    vi.stubEnv('PROD', true);
    vi.stubEnv('DEV', false);

    // Disabled by absent DSN.
    await initSentry({ app, router });
    expect(fixture.loadSdk).not.toHaveBeenCalled();
    expect(fixture.init).not.toHaveBeenCalled();

    // Disabled outside production.
    fixture.config.sentryDsn = 'synthetic-dsn';
    vi.stubEnv('PROD', false);

    await initSentry({ app, router });
    expect(fixture.loadSdk).not.toHaveBeenCalled();

    vi.stubEnv('PROD', true);

    await initSentry({ app, router });

    expect(fixture.loadSdk).toHaveBeenCalledOnce();
    expect(fixture.init).toHaveBeenCalledOnce();

    const options = fixture.init.mock.calls[0]![0] as SentryOptions;

    expect(options.tracesSampleRate).toBe(0.01);
    expect(options.replaysSessionSampleRate).toBe(0);
    expect(options.replaysOnErrorSampleRate).toBe(0);

    expect(fixture.replay).not.toHaveBeenCalled();

    expect(fixture.tracing).toHaveBeenCalledWith({
      router,
      ignoreResourceSpans: ['resource.script', 'resource.link', 'resource.css', 'resource.other'],
    });

    expect(options.beforeSend).toBeTypeOf('function');
    expect(options.beforeBreadcrumb).toBeTypeOf('function');
    expect(options.beforeSendSpan).toBeTypeOf('function');
    expect(options.beforeSendTransaction).toBeTypeOf('function');

    // Current route must not overwrite historical attribution.
    await router.push('/dashboard');

    const breadcrumb = {
      category: 'navigation',
      level: 'info' as const,
      timestamp: 10,
      data: {
        from: '/account/synthetic-account?period=fixture#section',
        to: '/dashboard?view=fixture',
        marker: 'preserved',
      },
    };

    const expectedBreadcrumb = {
      ...breadcrumb,
      data: {
        from: '/account/:id',
        to: '/dashboard',
        marker: 'preserved',
      },
    };

    expect(options.beforeBreadcrumb!(breadcrumb, {})).toEqual(expectedBreadcrumb);

    const unrelatedBreadcrumb = {
      category: 'ui.click',
      message: 'synthetic button',
      timestamp: 11,
    };

    expect(options.beforeBreadcrumb!(unrelatedBreadcrumb, {})).toEqual(unrelatedBreadcrumb);

    const error = {
      type: undefined,
      event_id: 'fixture-error',
      timestamp: 20,
      message: 'synthetic diagnostic error',
      user: { id: 'synthetic-user' },
      exception: {
        values: [{ type: 'Error', value: 'fixture' }],
      },
      request: {
        url: `${origin}/account/synthetic-account?period=fixture#section`,
        query_string: 'period=fixture',
        headers: {
          Referer: `${origin}/account/previous-account?view=fixture`,
          'Content-Type': 'application/json',
        },
      },
      breadcrumbs: [breadcrumb, unrelatedBreadcrumb],
    };

    const expectedError = {
      ...error,
      request: {
        url: `${origin}/account/:id`,
        query_string: '',
        headers: {
          Referer: `${origin}/account/:id`,
          'Content-Type': 'application/json',
        },
      },
      breadcrumbs: [expectedBreadcrumb, unrelatedBreadcrumb],
    };

    expect(await options.beforeSend!(error, {})).toEqual(expectedError);

    // Input event is not mutated.
    expect(error.request.query_string).toBe('period=fixture');
    expect(error.breadcrumbs[0]).toEqual(breadcrumb);

    const traceId = '11111111111111111111111111111111';
    const rootId = '2222222222222222';
    const childId = '3333333333333333';

    const span = {
      trace_id: traceId,
      span_id: childId,
      parent_span_id: rootId,
      op: 'http.client',
      description: 'GET /account/synthetic-account',
      start_timestamp: 21,
      timestamp: 23,
      data: {
        'http.url': `${origin}/account/synthetic-account?period=fixture`,
        'url.full': `${origin}/account/synthetic-account?period=fixture`,
        'url.path': '/account/synthetic-account',
        'url.query': 'period=fixture',
        url: 'https://external.example/synthetic?view=fixture#section',
        'http.query': 'view=fixture',
        'http.fragment': '#section',
        'http.request.header.referer': `${origin}/account/synthetic-account?period=fixture`,
        'http.response.status_code': 200,
      },
    };

    const expectedSpan = {
      ...span,
      description: 'GET /account/:id',
      data: {
        'http.url': `${origin}/account/:id`,
        'url.full': `${origin}/account/:id`,
        'url.path': '/account/:id',
        'url.query': '',
        url: '/_external',
        'http.query': '',
        'http.fragment': '',
        'http.request.header.referer': `${origin}/account/:id`,
        'http.response.status_code': 200,
      },
    };

    expect(options.beforeSendSpan!(span)).toEqual(expectedSpan);

    const safeNonHttpSpan = { ...span, op: 'app.fixture', description: 'Stable diagnostic label', data: undefined };
    expect(options.beforeSendSpan!(safeNonHttpSpan)).toEqual(safeNonHttpSpan);

    const transaction = {
      type: 'transaction' as const,
      event_id: 'fixture-transaction',
      transaction: 'dashboard',
      start_timestamp: 20,
      timestamp: 24,
      contexts: {
        trace: {
          trace_id: traceId,
          span_id: rootId,
          op: 'navigation',
          data: {
            'url.full': `${origin}/dashboard?view=fixture`,
            'url.path': '/dashboard',
            'url.query': 'view=fixture',
          },
        },
      },
      request: {
        url: `${origin}/dashboard?view=fixture`,
      },
      spans: [span],
      breadcrumbs: [breadcrumb],
    };

    const expectedTransaction = {
      ...transaction,
      contexts: {
        trace: {
          ...transaction.contexts.trace,
          data: {
            'url.full': `${origin}/dashboard`,
            'url.path': '/dashboard',
            'url.query': '',
          },
        },
      },
      request: {
        url: `${origin}/dashboard`,
      },
      spans: [expectedSpan],
      breadcrumbs: [expectedBreadcrumb],
    };

    expect(await options.beforeSendTransaction!(transaction, {})).toEqual(expectedTransaction);

    // Already-normalized child spans remain normalized.
    expect(await options.beforeSendTransaction!({ ...transaction, spans: [expectedSpan] }, {})).toEqual(
      expectedTransaction,
    );

    expect(
      await options.beforeSend!(
        {
          type: undefined,
          request: {
            url: `${origin}/unregistered/synthetic-value`,
            headers: {
              referer: 'https://external.example/fixture?value=fixture',
            },
          },
        },
        {},
      ),
    ).toEqual({
      request: {
        url: `${origin}/_unmatched`,
        headers: { referer: '/_external' },
      },
    });

    expect(await options.beforeSend!({ type: undefined, message: 'no request context' }, {})).toEqual({
      type: undefined,
      message: 'no request context',
    });

    // Identity contract is explicitly unchanged.
    setSentryUser({
      userId: 42,
      email: 'synthetic@example.invalid',
      username: 'fixture',
    });

    expect(fixture.setUser).toHaveBeenLastCalledWith({
      id: '42',
      email: 'synthetic@example.invalid',
      username: 'fixture',
    });

    clearSentryUser();
    expect(fixture.setUser).toHaveBeenLastCalledWith(null);
  });
});
