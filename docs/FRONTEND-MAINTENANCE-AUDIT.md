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

## Post-cleanup checkpoint and repeatable reference inventory

At [3714afe](https://github.com/man612/Kasana/tree/3714afe689aa748154160ef5af204a99e68730b2),
PRs #90 and #91 are merged. Browser logs show 70/70 tests passed, including the
native service-worker regression. The [expanded Knip diagnostic](https://github.com/man612/Kasana/actions/runs/47394819653/job/145258035965)
reports 29 unused files, 39 exports, 16 types, two enum members and one
configuration hint (87 findings, versus 93 before removal). No unused
dependency is reported. This is not a release-security or performance claim.

The tracked tree contains 955 frontend source Vue files, with 125 Vue files
across 31 primitive families. Combobox (13 Vue files), hover-card (3) and
range-calendar (12) warrant reference review; their barrel exports alone
do not establish whether internal or direct imports are used.

Run from the repository root:
```sh
node --test packages/frontend/scripts/audit-ui-references.test.mjs
node packages/frontend/scripts/audit-ui-references.mjs
node packages/frontend/scripts/audit-ui-references.mjs --json
```

The inventory reads tracked frontend code only, reports distinct external
literal-path mentions per family (including comments and non-import strings),
separates tests/other paths, and flags recognizable glob/global-registration
patterns for review. It is not a parser, dependency graph, rendered instance
count, or proof of non-use. Indirect barrels, generated consumers, additional
aliases and computed paths require manual checks. Do not delete on a zero
count alone. The existing frontend Knip job runs the inventory and its
synthetic tests without adding a job, a dependency or a runtime feature.
No existing checks or warning levels are relaxed.

Design readiness: Button still exposes 14 variants and five sizes. Its
responsive-alert-dialog consumer passes a loading attribute although Button
does not declare a loading prop; disabled behavior is explicit. Test the
actual rendering and accessible busy state before changing this contract.
ResponsiveDialog already supports centered mobile presentation as well as
drawer mode; preserve its keyboard, focus and dismissal differences. Global
CSS defines semantic background/foreground/primary tokens, radius and layer
tokens plus reduced-motion rules. Inventory these rather than imposing
another palette or framework. No design decision is made in this candidate.

## Second removal candidate and verified primitive consumers

The [first inventory run](https://github.com/man612/Kasana/actions/runs/47397586079/job/145268512248)
passed both synthetic tests and reported literal references from 482 source
files to button, 152 to tooltip, 83 to scroll-area, 80 to callout and 77
to card. These counts are file mentions, not runtime instances or evidence
of correct design. Each of the following families has a concrete consumer:

- Combobox: records-filters/filters/tag-filter.vue imports the namespace and
  renders its trigger, input, list and items.
- HoverCard: common/responsive-hover-card.vue imports and renders the three
  wrappers on hover-capable devices.
- RangeCalendar: lib/ui/date-selector/date-selector-day-panel.vue imports
  the Vue component directly, bypassing the barrel. Retain all three families.

The expanded Knip job reported reddit-icon.vue, feedback-icon.vue and
use-feedback-attention.ts as unreachable. Source review shows two decorative
SVGs and an attention-pulse composable with local-storage cooldown and
analytics hover/click events. This candidate removes only those three files,
not the GitHub feedback dialog, submission helper/tests, other icons,
financial functions, Safari/PWA code, or bank connectors. GitHub indexed
search returned false negatives for known active files and is not proof
of non-use. The existing inventory step now requires a successful tracked
frontend source/test reference scan (git grep exit 1 means no matches;
other errors fail). Any reference requires review before merge. Fresh
build/typecheck, Knip and browser tests remain mandatory.

The candidate is based on the merged localization update b5e38fd.
No production behavior or visual change is intended. No new dependency,
workflow job or warning suppression is introduced. A green prior inventory
run is not validation of this new removal candidate.

## Verification checkpoint after authentication merge

The [second removal candidate](https://github.com/man612/Kasana/actions/runs/47400388960)
passed all 20 main jobs, 70 browser tests, both inventory tests, the source/test
reference guard and CodeQL. Expanded Knip reports 26 unused files (down from
34 originally), 39 exports, 16 types, two enum members and two configuration
hints. One hint identifies a redundant explicit entry for the inventory
test; remove that entry (not the test or its CI invocation) in this revision.
See [Knip configuration hints](https://knip.dev/reference/configuration-hints).
Remaining warnings require individual review, not blanket deletion.

The authentication update #89 is merged at e6e2f274. Its
[npm baseline log](https://github.com/man612/Kasana/actions/runs/47399986819/job/145275514609)
reports zero known npm advisory matches in both all-dependency and runtime
scopes at scan time. This is not an assertion that GitHub Security & Quality
has no open alerts, nor that containers, source or deployed hosts are secure.
Repository alert triage and real deployment/backup checks remain separate.
This candidate is realigned with the authentication merge; fresh combined
CI remains mandatory.
