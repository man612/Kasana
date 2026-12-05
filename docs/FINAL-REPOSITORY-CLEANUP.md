# Final repository cleanup — supported locales and development hygiene

Audit baseline: [5d08154](https://github.com/man612/Kasana/tree/5d08154d54355f1faa502b32c1c027ff19e0cbad).
The baseline main check-runs reported 24 successes. This candidate is not a
public release or a visual redesign.

## Locale inventory

Shared supported locale codes: en, uk, es, de, fr, sk, id, ru, pt-BR, it.
The frontend locale registry uses a Vite glob over every locale directory
but rejects unsupported locale codes when loading or selecting a locale.
The backend i18next config uses the same shared supported list for supported
languages and preload, with English fallback. The seven retained-but-not-supported
locale codes were ar, da, nl, pl, vi, zh-CN, zh-TW.

Remove 383 frontend JSON chunks (3587442 raw bytes)
and 7 backend locale files (445041 raw bytes)
from those seven codes only. All ten supported locales and the English fallback
remain unchanged. Git history retains the removed translations. A new
inventory check compares directory/file names with the actual shared constants
after the existing Node setup; generated backend .missing.json files are excluded.
Build and full regression CI must pass before merge. Vite documentation
describes lazy glob matches being split into chunks; compare actual build output
before claiming bundle or runtime savings. Do not interpret raw bytes as Git
history, image size or RAM savings.

## Other targeted cleanup

- Remove the optional inherited Wallaby editor configuration and its Knip ignore.
  Vitest/Jest, existing test files and CI are retained.
- Remove only the retired feedback-pulse CSS declaration and keyframes;
  extend the existing source/test grep guard to include the CSS class name.
  Any surviving reference requires review before merge.
- Remove exact duplicate ignore patterns and obsolete commented Gatsby/Astro
  guidance; keep effective ignore rules and negations.
- Replace stale backend setup notes with current root commands, isolated
  development/test guidance and explicit warnings for destructive operations.
- Correct historical status notes in maintenance priorities and index this audit.

## Deliberately retained

Identical translation chunks in supported languages, generated branding copies,
MCP catalog and public skill document (used by metadata generation and identity
checks), Git blame history, tests, migrations, financial services, provider #81,
licenses and historical audit reports. Large transaction and chart components
need responsibility-based refactoring after behavioral coverage is established,
not line-count reduction. No UI appearance, provider behavior, financial logic,
dependencies, runtime configuration or deployment changes are intended.

## Sources and remaining verification

- [Shared locale contract](../packages/shared/src/i18n/locales.ts)
- [Frontend loader](../packages/frontend/src/i18n/index.ts)
- [Backend loader](../packages/backend/src/i18n/index.ts)
- [Vite glob import](https://vite.dev/guide/features.html#glob-import)
- [i18next configuration](https://www.i18next.com/overview/configuration-options)
- [Readiness handoff](DESIGN-SYSTEM-READINESS.md)

Repository-wide clone/build, full reference/duplication analysis and current
Security & Quality alerts are not independently verified by this audit.
CI must verify the candidate; do not dismiss security alerts or rewrite history.

## Verified cleanup and bounded modularity follow-up

PR #94 was merged at [de30086](https://github.com/man612/Kasana/tree/de30086d44d4d0e0008698cdc5b14a2420ed1059).
The [candidate CI](https://github.com/man612/Kasana/actions/runs/47454840171)
passed all 20 main jobs, 70 Chromium tests, the locale inventory (10/10),
documentation and CodeQL. The exact Git tree now contains 5,649 files and
36,506,696 raw bytes. The earlier [#93 frontend build](https://github.com/man612/Kasana/actions/runs/47405284345/job/145294347106)
transformed 8,390 modules; the [#94 frontend build](https://github.com/man612/Kasana/actions/runs/47454840171/job/145465757125)
transformed 8,007 (383 fewer, 4.56%). Vite reported 33.05s and 26.59s in
these individual runs; different runners and cache states prevent treating
this as a controlled speed benchmark. No measured browser bundle/RAM claim.

Source review found transaction dialog-content.vue (2,841 lines) already
uses dedicated payment-leg, split, refund, validation, template, submission
and optional-field modules. The remaining orchestration includes watchers,
shared-account prefill, permissions, unsaved-change fingerprinting, FX and
loan rules; do not move these together or change their evaluation order
without focused regression evidence. Balance-trend.vue (1,746 lines)
combines data fetch, chart calculations, D3 rendering and pointer/focus
interactions. Existing helpers already cover projection and comparison.
Seven other chart implementations were sampled for tick logic: their
granularities, axis scales and ranges differ; no identical date-tick
implementation was established. Do not unify them by appearance alone.

This candidate extracts only three existing pure chart-range calculations:
local-day endpoint ticks, selecting a visible subset of points, and advancing
the window index. The existing 31-point limit, clamp, direction behavior,
watchers, reset/focus calls and visual markup are unchanged. Seven focused
unit cases specify prior behavior, including same-day endpoints and a
shrinking data series. Fresh Vitest, typecheck/build and browser CI are
required; no independent local execution claimed. Do not infer lower
runtime memory or faster rendering from moving code.

Exact duplicate blob groups were reviewed earlier (51 translation groups
and one branding group above 1 KB). That is not source-code clone detection.
A full token/AST duplicate scan remains unexecuted because a full checkout
is unavailable; do not install another permanent dependency solely to
produce a score. Defer wider transaction/graph restructuring until the
owner's design direction and behavior-specific tests define the boundaries.
