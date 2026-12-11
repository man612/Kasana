import type { Router } from 'vue-router';

type RouteOptions = { router: Pick<Router, 'resolve'> | undefined; origin: string };
type Properties = Record<string, unknown>;

const UNKNOWN_ROUTE = '/_unmatched';
const EXTERNAL_ROUTE = '/_external';
const URL_KEYS = [
  '$current_url',
  '$initial_current_url',
  '$referrer',
  '$initial_referrer',
  '$session_entry_url',
  '$session_entry_referrer',
] as const;
const PATH_KEYS = ['$pathname', '$initial_pathname', '$session_entry_pathname', '$prev_pageview_pathname'] as const;

function routeIdentity(value: unknown, { router, origin }: RouteOptions): string {
  if (typeof value !== 'string' || !value || !router) return UNKNOWN_ROUTE;
  if (!value.startsWith('/') && !/^https?:\/\//i.test(value)) return UNKNOWN_ROUTE;

  try {
    const url = new URL(value, origin);
    if (url.origin !== origin) return EXTERNAL_ROUTE;
    const record = router.resolve(url.pathname).matched.at(-1);
    if (!record || record.path.includes(':pathMatch')) return UNKNOWN_ROUTE;
    return record.path;
  } catch {
    return UNKNOWN_ROUTE;
  }
}

function scrubRouteFields(properties: Properties, options: RouteOptions, includeFunnelPath = false): Properties {
  const output = { ...properties };
  for (const key of URL_KEYS) {
    if (!(key in output) || output[key] === '$direct' || output[key] === '') continue;
    const path = routeIdentity(output[key], options);
    output[key] = path === EXTERNAL_ROUTE ? path : `${options.origin}${path}`;
  }
  for (const key of PATH_KEYS) {
    if (key in output) output[key] = routeIdentity(output[key], options);
  }
  if (includeFunnelPath && 'path' in output) output.path = routeIdentity(output.path, options);
  return output;
}

/** Minimize known navigation fields, preserving event, funnel and correlation metadata. */
export function minimizePostHogRouting({
  properties,
  includeFunnelPath,
  ...options
}: RouteOptions & { properties: Properties; includeFunnelPath?: boolean }): Properties {
  const output = scrubRouteFields(properties, options, includeFunnelPath);
  // The SDK can also attach first/session URLs within identified-person properties.
  for (const key of ['$set', '$set_once']) {
    const value = output[key];
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      output[key] = scrubRouteFields(value as Properties, options);
    }
  }
  return output;
}
