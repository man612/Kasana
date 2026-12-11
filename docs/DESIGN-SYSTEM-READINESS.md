# Design-system readiness and maintenance handoff — 5 December 2026

This is an evidence-based handoff, not a visual specification, implementation
approval, complete accessibility audit, or release authorization.
Owner direction: finish repository maintenance before choosing Lajur.'s visual
and interaction style. No new product feature, framework or palette is selected.
The [canonical operational roadmap](MAINTENANCE-PRIORITIES.md) controls the
current execution order and G6 maintenance exit. The historical checkpoint
and earlier minimum-gate discussion below are evidence only, not a parallel
roadmap or permission to skip unresolved module-boundary or other gates.
See the [maintenance exit register](MAINTENANCE-EXIT-REGISTER.md) for evidence.

## Current scope override — 7 December 2026

Apply the [pre-release data policy](PRE-RELEASE-DATA-POLICY.md). Provider
retirement is approved, not yet verified complete. Product backup/restore
and legacy data-only recovery are OWNER_SCOPE_REMOVED, not accessibility or
runtime PASS. Retain import/export, normal financial workflows, auth,
current schema/security and required CI. Historical inventory below is
unchanged as evidence; refresh the active route/state matrix after source
retirement. G5.2 keyboard/focus is separately owned; this policy is not
visual direction approval.

## Baseline and maintenance exit

Source inspected at [ba6828c](https://github.com/man612/Kasana/tree/ba6828c7415dae3711ba21541516bd1d8c1bf574).
PRs #85, #90, #91, #88, #89 and #92 are integrated. #81 is the only open PR
at inspection and is intentionally held for provider/data compatibility.
The [final #92 candidate run](https://github.com/man612/Kasana/actions/runs/47402527588)
passed 20 main jobs, 70 Chromium browser tests, both inventory tests,
documentation and CodeQL. Its exact head was 1e89e4cd2a6827e645f76088592b6d28aada47df;
the main merge has its own CI, which was still running at the initial inspection.
The [#89 npm audit](https://github.com/man612/Kasana/actions/runs/47399986819/job/145275514609)
reported zero known advisory matches in full and runtime npm scopes at scan time.
This is not evidence of zero GitHub alerts, container findings or deployed risk.

The tracked main tree contains 6,037 files (no truncation), including 953 frontend
source Vue files and 125 Vue files across 31 primitive families. The latest
expanded Knip output has 26 unused-file warnings, 39 exports, 16 types, two enum
members and one configuration hint (84 findings; initial diagnostic 93).
See [frontend maintenance audit](FRONTEND-MAINTENANCE-AUDIT.md).
No further blanket deletion is a prerequisite to visual direction. Keep
remaining warnings as reviewed/deferred maintenance, not as zero-risk claims.
The current generator's Tailwind config field is empty, appropriate for the
existing Tailwind 4 setup; the earlier missing-config observation in
maintenance priorities is historical. Do not run a generator over customized UI.

## Foundation inventory (existing values, not proposed design)

| Foundation | Current source / observation | Decision or constraint |
| --- | --- | --- |
| Color | theme-bridge.css and theme-tokens.css (via global.css) map semantic background, foreground, card, dialog, primary, muted, status, account and transaction tokens | Owner chooses appearance; preserve distinct financial meanings |
| Accent | purple #7355be, green #1b5b4a, blue #2563eb; runtime default blue | Owner decides default and available accents; retain per-account preference semantics |
| Light/dark | color-theme.ts supports light, dark and system; accent state separate | Verify every supported theme, avoid cross-account preference regression |
| Font | Manrope variable font installed; root density 1 below 768px, 0.8 from 768px | Owner chooses typography/density; do not accidentally scale touch targets |
| Radius | base 0.75rem; derived md -2px, sm -4px; component overrides exist | Choose consistent radius roles; audit exceptions |
| Motion | shared 140/210/320ms, cubic-bezier(0.22,1,0.36,1); other CSS durations exist | Choose motion vocabulary after owner input; preserve reduced motion |
| Layering | navbar 10, dialog 50, notifications/over-dialog 51, app-lock 100; OverlayLayer maintains stack | Preserve focus restoration, backdrop isolation and nested closing order |
| Responsive | CSS 390/550px custom breakpoints, 768px density threshold; JS mobile <=767 and desktop threshold 1024 | Align behavior to content and touch/keyboard needs; test boundary widths |
| Libraries | Vue 3, Tailwind 4, Reka UI, Vaul, Vue Sonner, existing Playwright/Vitest | Retain unless demonstrated gap justifies replacement |

Primary source: [global.css](../packages/frontend/src/styles/global.css),
[accent](../packages/frontend/src/common/utils/accent-theme.ts),
[color theme](../packages/frontend/src/common/utils/color-theme.ts),
[breakpoints](../packages/frontend/src/composable/window-breakpoints.ts),
[overlay stack](../packages/frontend/src/components/common/overlay-layer.vue),
[generator config](../packages/frontend/components.json).

Calculated white-on-solid-accent contrast ratios using WCAG relative luminance:
purple 5.57:1, green 7.95:1, blue 5.17:1. These three nominal pairs meet
4.5:1 for normal text; hover opacity, gradients, muted/disabled text, charts,
focus rings, actual backgrounds and component states remain unmeasured.
This is not a WCAG conformance claim.

## Component inventory and priority

The [reference inventory CI](https://github.com/man612/Kasana/actions/runs/47402527588/job/145284810881)
counts distinct literal-path mentions, not rendered instances or reachability
proof. A reference can originate in an inactive source path. Use the inventory
script for repeatable updates rather than maintaining a second copy of counts.

| Group | Existing families | Migration priority / behavioral invariants |
| --- | --- | --- |
| Actions | button, switch, checkbox, radio-group | First: focus, disabled/loading, keyboard and accessible names; no double submission |
| Fields and choice | label, select, combobox, slider | First: validation, option navigation, numeric precision, labels |
| Dates | calendar, date-selector, range-calendar | First: timezone/day semantics, range selection, reset |
| Overlays | dialog, alert-dialog, drawer, sheet, popover, hover-card, tooltip | First: modal vs nonmodal, keyboard, gestures, anchoring, nested escape/dismissal |
| Layout | card, collapsible, scroll-area, separator, side-panel | Second: surface hierarchy, sticky/fixed content, overflow and scroll memory |
| Navigation | pill-tabs, router-tabs, tabs | Second: selected state, keyboard, route history, bottom nav/sidebar gestures |
| Status | callout, stat-card, status-badge, status-indicator | Second: text/icon plus color, loading/error/empty/success |
| Data mapping | mapping-table | Third: keyboard, long labels, mappings, preserve import validation |

Button is the highest-leverage family (482 source file mentions in the first
inventory), then tooltip 152, scroll-area 83, callout 80 and card 77. It
has 14 variants and five sizes. Do not confuse visual variants with semantic
actions. InputField is outside lib/ui and has wheel protection, error slots
and mobile 16px text. ResponsiveDialog selects drawer or centered dialog;
ResponsiveAlertDialog uses a centered confirmation. DialogContent and
DrawerContent share layering and keyboard mechanisms but differ intentionally
in focus and swipe behavior. Combobox, HoverCard and RangeCalendar have
verified concrete consumers; retain them.

Known follow-up items: PR #103 replaced the inert confirmation loading attribute with aria-busy and tested duplicate activation; visible busy feedback remains a design decision. Nominal
icon-small size is 32px mobile/25.6px desktop at default root size, not a
rendered measurement; CSS retains feedback-pulse after retired attention
composable; check actual references before removal. At the initial audit global.css was 1,418 lines; it now imports ordered modules. See the maintenance exit register for the equivalence evidence.
Do not treat any of these as proof of a runtime defect or mandatory redesign.

## Page-pattern inventory

routes/index.ts has 96 path declarations and 89 lazy page-import expressions;
these are not 96 distinct visible screens (redirects, nested routes, detail
routes, guards and hidden flows exist). Start from [router](../packages/frontend/src/routes/index.ts)
and [dashboard shell](../packages/frontend/src/layouts/dashboard.vue).
Map representative screens first, then expand by route and state.

| Pattern | Representative areas | Required scenarios |
| --- | --- | --- |
| Authentication / onboarding | sign in, sign up, recovery, onboarding | errors, password manager, short screen, verification, app lock |
| Overview | dashboard, widgets | empty, loading, balances, customization, offline |
| Transaction workflows | records, add/edit, split, transfer, filters, trash | dirty dismissal, refund, confirmation, category/date/account selection, financial amount precision |
| Accounts & assets | accounts, account detail, inventory, vehicles | balance adjustment, archived/empty state, nested actions |
| Loans | list/detail/payment | owed vs owing, dates, principal/interest, errors |
| Investment / venture | portfolio, trade, import, deal details | long tables, charts, decimals, unsupported/failed import |
| Planning | budget, recurring payments, trackers, goals | status, edit/create, date controls, empty/over-budget |
| Analytics | cash flow, net worth, reports, calculator | labels, legends, negative values, no data, touch chart interaction |
| Settings | appearance, currencies, categories, security, import/export | light/dark/system, account preference, permission, destructive confirmation |
| Cross-cutting | notifications, sidebar, bottom nav, dialogs, PWA | focus, safe areas, scrolling, gestures, offline/reconnect |

## Validation matrix for the future design-system work

Use existing test infrastructure first. Component tests verify contracts;
browser interaction tests verify flows; reviewed visual snapshots verify
appearance. Screenshots alone cannot establish correct financial behavior.

- Widths: 320, 390, 550, 767/768, 1024 and 1440 CSS px; short height and
  virtual keyboard; 200% text resize and 320 CSS px reflow with documented
  exceptions for genuinely two-dimensional content.
- Themes: light/dark/system with every retained accent, hover/touch, reduced
  motion, long Indonesian labels, negative/zero/large amounts and decimal
  values. Keep transaction meaning independent of color alone.
- States: default, hover, focus-visible, pressed, selected, disabled, loading,
  invalid, empty, success, error, offline; inspect busy states and prevent
  repeat financial submissions.
- Accessibility: WCAG 2.2 AA as a proposed verification target, not a current
  claim. Normal text contrast 4.5:1 (large text 3:1), meaningful control
  boundaries/graphics 3:1 subject to applicable criteria, minimum target
  24 CSS px subject to exceptions; aim for 44px where practical. Focus must
  not be fully obscured. Keyboard use without relying solely on gestures;
  use APG patterns for modal dialog, combobox and tabs. Include manual
  screen-reader and physical device checks.
- Regression: preserve existing synthetic browser coverage in
  mobile-density, modal-backdrop, transaction-sheet-motion,
  transaction-edit-dismissal, ui-regressions, ux25-mobile-regressions
  and native-service-worker suites. The density suite actually measures
  root size and mobile login field dimensions, but is not an all-page audit.
  The backdrop suite verifies top-layer dismissal and focus restoration.
- Do not add screenshot baselines before agreeing the intended visual
  direction; otherwise the existing inconsistencies become golden references.
  Consider a component gallery/Storybook only if existing tools cannot
  efficiently support the approved design; no installation in this phase.

## Decision worksheet — owner chooses, implementation remains separate

Record the owner-approved intent in the next design specification:
1. Overall visual character, density, typography and icon language.
2. Brand/accent, surfaces, semantic status and financial color roles;
   light/dark/system and personalization.
3. Shape, borders, elevation and spacing; sizing rules for touch vs desktop.
4. Navigation hierarchy, cards, transaction lists and data visualization.
5. Motion tempo, modal/drawer/confirmation style, feedback and gesture rules.
6. Representative reference screens and unacceptable examples.

Then implement by layers: tokens and shared contracts, highest-leverage
primitives, cross-cutting patterns, representative page pilots, remaining
pages. Compare before/after with synthetic data and retain regression
checks. Do not replace all components or all pages in one PR.

## Deferred items and exit decision

Maintenance exit for **starting visual direction**, not public release:
repository hygiene, dependency grouping, the two removal batches and
repeatable UI inventory are integrated; no known failing candidate is
being promoted. Remaining code warnings and provider #81 are recorded,
not dismissed. Full main CI must be checked after merges. All Security &
Quality alert dispositions, code duplication measurements, complete
route/state-level UI audit, physical iOS/Android/desktop verification,
screen-reader review, live backup/restore, public signup, and operator
legal/hosting checks remain unverified or separate. No production data,
deployment, default theme change, new feature or framework approval.
See [maintenance priorities](MAINTENANCE-PRIORITIES.md),
[repository hygiene](REPOSITORY-HYGIENE.md), and
[public release gates](security/2026-11-17-public-clean-bootstrap-gates.md).
The source inventory is enough to discuss and choose design direction;
it is not a claim that every component is ready for migration.

## References

- [WCAG 2.2](https://www.w3.org/TR/WCAG22/)
- [Target size minimum](https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum)
- [Reflow](https://www.w3.org/WAI/WCAG22/Understanding/reflow)
- [Modal dialog pattern](https://www.w3.org/WAI/ARIA/apg/patterns/dialog-modal/)
- [Combobox pattern](https://www.w3.org/WAI/ARIA/apg/patterns/combobox/)
- [Keyboard interface](https://www.w3.org/WAI/ARIA/apg/practices/keyboard-interface/)
- [Storybook testing approaches](https://storybook.js.org/docs/writing-tests/)
