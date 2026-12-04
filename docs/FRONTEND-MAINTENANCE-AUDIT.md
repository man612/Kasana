# Frontend maintenance audit — 4 December 2026

Scope: maintenance and inventory only, not a new design or feature.
Reference main before the cache fix:
[bb15eba579f7b890317c0e57fd42dad60306703c](https://github.com/man612/Kasana/tree/bb15eba579f7b890317c0e57fd42dad60306703c).
Knip 5.88.1 and Vue compiler 3.5.43 from the committed lockfile.

## Evidence and reachability

[Frontend Knip job 145054864624](https://github.com/man612/Kasana/actions/runs/47336946109/job/145054864624)
passed with warnings: 32 unused files, 1 dependency (register-service-worker),
13 exports, 12 exported types, 2 enum members and 1 configuration hint.
The backend Knip job 145054864657 passed without unused-code output, but it
has exceptions for migrations, test entries and other known runtime paths.
Neither result proves absence of dead code.

| Candidate | Verified reason or next decision |
| --- | --- |
| src/lib/service-worker.js | Keep: vite.config.js reads it via fs.readFileSync and emits service-worker.js with a versioned cache identifier. Not a normal import. |
| scripts/profile-startup.mjs | Keep as an explicit maintenance entry; measures Chromium startup against a synthetic loopback fixture. Do not run on a real user installation. |
| scripts/seed-dashboard-audit.mjs | Keep as a maintenance entry; creates synthetic accounts/transactions. Do not run on any live server. |
| register-service-worker | Candidate dependency removal only; first check the whole source/build graph and verify registration, update and offline/cache tests using the custom worker. |
| Bank connector screens and helpers | Deferred retirement decision, not automatic deletion. Preserve existing connection, unlink, export and restore behavior. See issue 83. |
| Other warnings (currency dialogs, feedback, Safari detection, loan presentation, update checks) | Trace imports, routes, dynamic component references, tests and operator use individually. |

The old frontend Knip comments claimed no Vue import support and stale emitted
JS/TS mirrors. Knip has Vue support; the inspected tracked frontend src has
only one .js file, the active service worker, and no matching .ts sibling.
See [Knip Vue plugin](https://knip.dev/reference/plugins/vue),
[compilers](https://knip.dev/features/compilers) and
[entry files](https://knip.dev/explanations/entry-files).
The normal configuration retains existing warning levels and exclusions;
three proven standalone entry points are declared explicitly. A separate
report-only configuration includes the previously excluded UI primitives
and use-action-state. It runs only in the existing frontend Knip job, after
the normal gate; no required check is removed. Do not use --fix or delete
reported items without evidence.

## Shared UI inventory

957 Vue files under frontend src; 127 Vue files and 33 immediate family
directories under components/lib/ui in the audited tree. Counts are files,
not rendered components, variants or confirmed consumers.

| Area | Existing primitive families |
| --- | --- |
| Actions | action-button, button, toggle |
| Input / selection | checkbox, combobox, label, radio-group, select, slider, switch |
| Date | calendar, date-selector, range-calendar |
| Layout | card, collapsible, scroll-area, separator, side-panel |
| Overlays | alert-dialog, dialog, drawer, hover-card, popover, sheet, tooltip |
| Navigation | pill-tabs, router-tabs, tabs |
| Status / information | callout, stat-card, status-badge, status-indicator |
| Mapping | mapping-table |

Shared domain components also live in components/common (92 Vue files),
dialogs (67), fields (26), forms (12), sidebar (21), transactions-list (22),
transactions-table (4) and widgets (39). These categories are not mutually
exclusive interaction patterns. The remaining page-local components require
a route-by-route inventory.

## Concrete design-readiness findings

- [Button variants](../packages/frontend/src/components/lib/ui/button/index.ts)
  define 14 visual variants and five sizes. Button.vue passes classes through
  cn; ActionButton has its own async state and width transitions. Determine
  actual consumers before merging or deleting variants. Audit loading semantics:
  responsive-alert-dialog passes a loading attribute while Button.vue does not
  declare a loading prop; disabled behavior is present. Verify rendered output
  and screen-reader feedback before any change.
- [Input field](../packages/frontend/src/components/fields/input-field.vue)
  is a separate shared component, not part of lib/ui. It manages number
  editing, wheel behavior, slots, field errors and mobile/desktop size.
  Preserve money input and validation behavior in any future consolidation.
- [Responsive dialog](../packages/frontend/src/components/common/responsive-dialog.vue)
  chooses a mobile drawer or centered dialog. The
  [responsive alert](../packages/frontend/src/components/common/responsive-alert-dialog.vue)
  uses a centered AlertDialog. DialogContent and DrawerContent both use
  OverlayLayer, described-by handling, keyboard viewport and height motion,
  but intentionally differ in gesture/focus behavior. Do not replace one with
  the other just to reduce file count.
- The base Button sizes include h-10, h-9, h-11, size-10 and size-8.
  InputField uses h-11 on mobile and md:h-9 on desktop. Root density is 100%
  on mobile and 80% from 768px. Nominal rem sizes therefore differ from
  desktop CSS-pixel dimensions; measure actual hit boxes, keyboard focus
  and spacing at browser zoom and touch widths. WCAG 2.2 target minimum is
  24 CSS px subject to exceptions, with 44 CSS px enhanced target guidance.
  See [WCAG target minimum](https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum)
  and [modal dialog pattern](https://www.w3.org/WAI/ARIA/apg/patterns/dialog-modal/).
  No compliance claim is made.
- The blue runtime default and initial HTML theme-color (#2563eb) conflict
  with purple comments/docs. Preserve user settings and the owner decision
  about visual direction. No color, spacing or component behavior changes.

## Remaining acceptance gates

Inspect diagnostic output on the exact candidate, separate reachable but
inactive code from proven dead code, then remove in small test-backed batches.
Collect usage counts, render state matrices, localization and accessibility
evidence for shared controls and page patterns before choosing the design.
Retain the normal CI gate, required check names, backup compatibility and
financial logic. No production fixture data, generated mockups, new runtime
library, provider removal, or design system implementation in this change.
See [maintenance priorities](MAINTENANCE-PRIORITIES.md).

## First removal candidate

The [expanded diagnostic](https://github.com/man612/Kasana/actions/runs/47339151855/job/145062639827)
reported 34 unused files, 39 exports, 16 types, 2 enum members, 1 dependency and
1 configuration hint. The normal check reported 30 files, including its own
secondary configuration. The active service worker and both maintenance scripts
were no longer reported. Mark the secondary configuration as an entry too.

Remove the two unreachable primitive families action-button and toggle (four
files) and use-action-state (only ActionButton consumer), identified by the
expanded diagnostic. These are unconsumed implementations, not a decision about
future design-system capabilities. Other primitive exports are retained pending
consumer checks. Keep the ordinary Button, Switch and existing gesture controls.
No bank connector, currency feature, loan logic or stored data is removed.

Remove register-service-worker 1.7.2: main.ts imports registerServiceWorker.ts,
which calls navigator.serviceWorker.register directly in production. Vite emits
the custom worker as a versioned asset. The package was a leaf with no child
dependencies and exactly one declaration in the frontend workspace; the
version-3 lockfile candidate removes only that leaf and that declaration.
All other locked packages, versions and integrity hashes are identical. This
narrow edit is not a locally executed npm uninstall; clean npm ci and all
required builds/tests on GitHub must confirm the graph. The dependency count
changes from 1659 to 1658 lockfile entries, not a measured runtime speedup.

Add a production-only Chromium regression for registration, activated worker,
page control after reload and cached offline document. The existing disposable
production smoke command explicitly enables it; development-mode Vite does not
register a service worker. Existing 69 browser tests are unchanged, and the
additional test must pass (70 expected). This does not establish all offline
or physical-device behavior. Preserve all existing security floors.
