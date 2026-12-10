import { afterEach, describe, expect, it, vi } from 'vitest';
import { createMemoryHistory, createRouter } from 'vue-router';

import { identifyUser, initPostHog, resetUser, trackAnalyticsEvent, trackPageviews } from './posthog';

type StubEvent = { event: string; properties: Record<string, unknown>; $set_once?: Record<string, unknown> };

const { config, calls, loadSdk, isOptedOut, captureFixture, sdkInit } = vi.hoisted(() => ({
  config: { posthogKey: '', posthogHost: '' },
  calls: [] as string[],
  loadSdk: vi.fn(),
  sdkInit: vi.fn(),
  isOptedOut: vi.fn(() => false),
  captureFixture: { hook: undefined as ((event: StubEvent) => StubEvent) | undefined },
}));

vi.mock('@/common/config', () => ({ config }));
vi.mock('posthog-js', () => {
  loadSdk();
  return {
    default: {
      init: (_key: string, options: { before_send: typeof captureFixture.hook }) => {
        calls.push('init');
        sdkInit(options);
        captureFixture.hook = options.before_send;
      },
      identify: () => calls.push('identify'),
      capture: (event: string) => calls.push(event),
      reset: () => calls.push('reset'),
      has_opted_out_capturing: isOptedOut,
    },
  };
});

const createFixtureRouter = () =>
  createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/dashboard', component: {} },
      { path: '/account/:id', component: {} },
      { path: '/:pathMatch(.*)*', component: {} },
    ],
  });

afterEach(() => vi.unstubAllEnvs());

describe('optional PostHog SDK', () => {
  it('skips the SDK without a key and preserves event order while it loads', async () => {
    vi.stubEnv('PROD', true);
    expect(initPostHog()).toBeUndefined();
    trackAnalyticsEvent({ event: 'dashboard_edit_opened' });
    expect(loadSdk).not.toHaveBeenCalled();

    const router = createFixtureRouter();
    config.posthogKey = 'synthetic-key';
    const ready = initPostHog({ router });
    identifyUser({ userId: 1 });
    trackAnalyticsEvent({ event: 'dashboard_edit_opened' });
    resetUser();
    await ready;

    expect(loadSdk).toHaveBeenCalledOnce();
    expect(sdkInit).toHaveBeenCalledExactlyOnceWith(
      expect.objectContaining({ disable_session_recording: true, disable_surveys: false }),
    );
    expect(calls).toEqual(['init', 'identify', 'dashboard_edit_opened', 'reset']);

    isOptedOut.mockReturnValue(true);
    trackAnalyticsEvent({ event: 'transaction_creation_opened' });
    await initPostHog();
    expect(calls).not.toContain('transaction_creation_opened');
    trackPageviews({ router });
    await router.push('/dashboard');
    await initPostHog();
    expect(calls).not.toContain('$pageview');
    isOptedOut.mockReturnValue(false);
    await router.push('/account/example');
    await initPostHog();
    expect(calls.filter((entry) => entry === '$pageview')).toHaveLength(1);
  });

  it('uses the configured SDK hook and preserves previous-page attribution and event metadata', async () => {
    vi.stubEnv('PROD', true);
    config.posthogKey = 'synthetic-key';
    await initPostHog({ router: createFixtureRouter() });
    const origin = window.location.origin;
    const event: StubEvent = {
      event: '$pageleave',
      properties: {
        $current_url: origin + '/dashboard?period=fixture',
        $prev_pageview_pathname: '/account/fixture',
        $prev_pageview_duration: 17,
        $pageview_id: 'example-page',
        token: 'synthetic-transport-key',
        $set: { $initial_current_url: origin + '/account/fixture#sample', label: 'fixture-label' },
      },
      $set_once: {
        $session_entry_url: origin + '/account/fixture?view=fixture',
        $session_entry_referrer: 'https://example.invalid/docs?source=fixture',
        $session_entry_pathname: '/account/fixture',
      },
    };
    expect(captureFixture.hook?.(event)).toEqual({
      event: '$pageleave',
      properties: {
        $current_url: origin + '/dashboard',
        $prev_pageview_pathname: '/account/:id',
        $prev_pageview_duration: 17,
        $pageview_id: 'example-page',
        token: 'synthetic-transport-key',
        $set: { $initial_current_url: origin + '/account/:id', label: 'fixture-label' },
      },
      $set_once: {
        $session_entry_url: origin + '/account/:id',
        $session_entry_referrer: '/_external',
        $session_entry_pathname: '/account/:id',
      },
    });
    expect(
      captureFixture.hook?.({
        event: 'paywall_hit',
        properties: { path: '/account/example', feature: 'sample', $referrer: '$direct' },
      }).properties,
    ).toEqual({ path: '/account/:id', feature: 'sample', $referrer: '$direct' });
    expect(
      captureFixture.hook?.({
        event: '$pageview',
        properties: { $pathname: '/unknown/example', $current_url: origin + '/unknown/example' },
      }).properties,
    ).toEqual({ $pathname: '/_unmatched', $current_url: origin + '/_unmatched' });
    expect(event.properties.$prev_pageview_pathname).toBe('/account/fixture');
  });
});
