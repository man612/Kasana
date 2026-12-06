# Maintenance priorities and design-system preparation

Owner direction, 4 December 2026: pause new product features. First make the
repository understandable, maintainable and visually organized. Prepare an
inventory for a future Lajur. design system, but do not implement a visual
redesign, install a component framework or add financial features without a
separate decision.

## Current owner override — 7 December 2026

The [pre-release data policy](PRE-RELEASE-DATA-POLICY.md) supersedes only the
old-data preservation and provider-hold scope of the historical checkpoint
below. OWNER_SCOPE_REMOVED is not PASS. Active work: G4.3 provider retirement,
then package/lockfile advisory reconciliation (G4.1); G3.2/G4.2 retain current
financial/auth/isolation/undo contracts, not product backup/restore or legacy
queue recovery. G2.2c is a retirement task, not a provider refactor. G0/G6
still require exact cumulative CI, fresh empty schema and owner acceptance.
No new features, merge, deploy, P002 or required-check changes. G5.2
keyboard/focus is a disjoint writer scope.

## Operational roadmap — canonical work queue

The owner subsequently requested a complete maintenance exit before choosing
visual direction. This section is the authoritative execution order and
current work queue. The [maintenance exit register](MAINTENANCE-EXIT-REGISTER.md)
retains detailed evidence, including historical counts and individual decisions;
the [design-system readiness inventory](DESIGN-SYSTEM-READINESS.md) describes
the existing UI and future design validation, not authorization to start.
If an earlier report conflicts with this queue, reconcile the evidence and
record the discrepancy rather than silently dropping work.

Checkpoint: 5 December 2026, main
[06725ea](https://github.com/man612/Kasana/tree/06725ea9133180610cc54ee7b85719c202b4f99a).
PRs #115, #116, #117, #118 and #120 are merged. PR #119 passed all
required checks on 8a99c24, was aligned with main, and now includes the
next G2.1c extraction; fresh CI required. #81 remains held. This
checkpoint is historical until refreshed against GitHub.

Status vocabulary: OPEN (work remains), ACTIVE (candidate in progress),
VERIFY (implementation exists but evidence must be refreshed), BLOCKED
(explicit prerequisite or owner decision required), CLOSED (acceptance
verified with evidence). A reviewed deferral is a disposition, not proof of
a fix; record the remaining risk and who approved it. Do not estimate progress
as a percentage from an unweighted checklist.

### Ordered maintenance gates

Work in this order by default. Independent items may run in parallel if
their changes do not conflict. An urgent security or financial defect may
take priority, but the displaced task keeps its ID, status and place in
the queue. Every gate must be reconciled before G6; a newly discovered defect
gets an ID under the relevant gate, not an unbounded new roadmap.

| ID | Workstream | Status at checkpoint | Prerequisite / acceptance evidence |
| --- | --- | --- | --- |
| G0.1 | Integrate and reconcile open PRs | ACTIVE | #119: check exact head, all required checks, reviews and base; merge only verified candidates; record post-merge main CI. #81 remains held under G4.3. |
| G1.1 | Upload financial contracts | ACTIVE | #116/#117/#120 merged; storage bounds, counters, existing-security concurrent inserts and UTC write anchor tests passed. Review historical FX date semantics, tiny-price rounding, concurrent new-security creation and partial writes. Test actual database persistence, counts, boundaries and failure behavior; record any product-policy decision rather than silently changing it. |
| G1.2 | Other financial integrity | OPEN | Reconcile prior refund, transfer, FX/history, payment, loan, budget, import, investment and ownership tests with the exit register. Prioritize confirmed correctness gaps, verify independent expected values and rollback/concurrency where applicable; no new features. |
| G2.1 | Large UI modules | ACTIVE | Complete the module-boundary review below. Extract cohesive responsibilities where evidence supports it; preserve rendered markup/style and interaction unless a separately approved defect fix requires a change. Test affected component contracts and browser flows. |
| G2.2 | Large backend/shared modules | ACTIVE | Inspect highest-priority business modules, model hooks and transactions; extract pure or independently testable responsibilities without changing financial semantics, API or persisted data. Held provider work follows G4.3. |
| G2.3 | Duplicate code and boundaries | OPEN | Review the existing 745-pair clone map by semantics; distinguish accidental duplication from deliberate isolation, wrappers and schemas. Consolidate only matching contracts with regression coverage. Recheck cycles/import ownership. |
| G2.4 | Dead code, repository hygiene and legal identity | VERIFY | Re-run source inventory, Knip, locale, docs, attribution and asset checks. Disposition remaining warnings by reachability and operator use; no zero-warning target via suppressions or blind deletion. |
| G3.1 | Runtime and CI performance | OPEN | Re-measure build/startup, bundle static entry closure, CI critical path and representative data queries with comparable baselines. Preserve required tests and cache/install correctness. Record measured improvement or reason to retain. |
| G3.2 | Test inventory and skipped contracts | OPEN | Refresh exact frontend/backend/unit/E2E/browser counts; map every active skip/TODO to behavior, evidence, repair or explicit deferral. Prioritize demo lifecycle and core financial cases. Product restore-only cases are OWNER_SCOPE_REMOVED; mixed coverage must retain current contracts. Provider-only cases follow G4.3. Never count a skip as a pass. |
| G4.1 | Security dependencies | BLOCKED | Legacy glob advisory GHSA-c6wh-w8c3-cv3g remains unresolved despite #115 runtime evidence; #65 was an inaccurate label. Recheck current advisory graph; distinguish patched, unreachable-in-reviewed-paths and unresolved. No force upgrades/dismissals; compatible migration or explicit owner-reviewed deferral required. |
| G4.2 | Auth, isolation, privacy and recovery | OPEN | Review permissions, tenant boundaries, sessions, outbound data, current-operation atomicity and CodeQL/security alerts. Product backup/restore and old-data-only recovery are OWNER_SCOPE_REMOVED, not verified. Resolve actionable critical/high and financial-data risks; document remaining limitations. |
| G4.3 | Inherited bank providers | ACTIVE | #83 retirement approved 7 December; remove active Monobank, Enable Banking, SimpleFIN, Akahu and Walutomat graph; Lunch Flow inactive. #81 transition-only scope obsolete, pending source/test reconciliation. Prove empty-install schema, normal operations and no active provider paths; do not activate new providers. |
| G5.1 | UI foundation inventory | ACTIVE | Reconcile existing semantic tokens, CSS ownership/cascade, primitives, density/breakpoints, navigation, overlays, motion, page patterns, states and actual consumers. Document remaining inconsistencies and migration seams, without choosing new visual values. |
| G5.2 | Accessibility and interaction baseline | OPEN | Record keyboard/focus/escape, nested overlay, reduced-motion, touch, responsive/reflow and supported theme behavior. Use existing synthetic tests and identify physical-device/screen-reader work that cannot be verified in repository-only mode; do not claim compliance. |
| G6.1 | Final maintenance exit | OPEN | Refresh every gate against main; verify current required CI, docs, inventory, unresolved alerts, retained/held work and independent evidence. All remaining blockers must be repaired or explicitly dispositioned by the owner before design authorization. |
| G7.1 | Owner design direction | BLOCKED | G6.1 accepted by owner. Elicit visual/interaction choices and reference screens; document a specification. No inferred approval of palette, framework or styling. |
| G7.2 | Implement design system | BLOCKED | G7.1 approved. Migrate tokens/shared contracts, primitives, cross-cutting patterns, page pilots then remaining pages in reviewed batches; preserve functionality and preference semantics. |
| G8.1 | Public release readiness | BLOCKED | Separate release gates: deployment, infrastructure/privacy, registration policy, backups/recovery, operator/legal and real-device validation. Design approval is not release approval. |

### G2 module-boundary backlog (must not disappear)

The latest repository-only tree inspection found 3,520 source candidates
using the same filter as [source inventory](../scripts/audit-source-inventory.mjs):
production Vue/JS/TS/CSS under the three packages, excluding named tests,
translations, migrations, fixtures and mocks. The following are measured
physical line counts (trimmed trailing whitespace) for a sample of the
12 largest candidates by blob bytes, not a complete line-count ranking.
Historical before/after counts and extraction evidence live in the exit
register. Refresh the inventory at G2 completion.

| Task | Parent / sampled lines | Next review and acceptance |
| --- | --- | --- |
| G2.1a | Transaction dialog / 2470 | Review remaining form sections, state orchestration, DOM/transition ownership. Preserve add/edit, split, transfer, refund, attachments, dirty dismissal, nested overlays and mobile behavior. |
| G2.1b | Balance trend / 1550 | Review D3 rendering, data preparation, tooltip/gesture ownership and animation cleanup. Preserve date/FX/loan semantics, chart geometry, resize and reduced motion. |
| G2.1c | Subscription detail / 1015 | ACTIVE: suggestion and period-action lifecycle extracted (1015 → 919 parent lines); verify latest CI. Remaining editing/presentation sections require review; preserve schedule and financial state. |
| G2.1d | Budget grid / 889; budget plan / 814 | ACTIVE: sections/collapse and line-editor input seams verified on c252d78; group/line actions and selection-panel state extracted in next candidate. Retain coupled row/card templates pending browser/focus evidence. Verify new head before integration. |
| G2.1e | Holdings table / 724 | Review row presentation, sorting, action and value boundaries; preserve decimals, holdings and currency semantics. |
| G2.2a | Transactions model / 1504 | Inspect hooks, associations and SQL/amount helpers; retain transactional ordering and data invariants. Extract only tested seams. |
| G2.2b | Import/export store / 859; transaction update service / 854 | Review import mapping/orchestration and mutation boundaries; preserve import rollback, permissions, protected fields and paired transfers. |
| G2.2c | Enable Banking / 2260; SimpleFIN / 1045; Monobank sync queue / 987 | Retire active inherited provider graph under G4.3; preserve shared financial contracts with neutral fixtures. Do not refactor for aesthetics alone. |
| G2.1f / G2.2d | Remaining source candidates | Re-run largest-source inventory; review other files (including CSS, charts, currency migration and create-transaction) by responsibilities and coupling, not only length. Record extract, retain with reason, or approved deferral. |

There is no universal maximum line count. A short file with hidden coupling
may be worse than a cohesive long module. Generated files, lockfiles,
translations, migrations and test suites have different responsibilities.
The gate requires reviewed boundaries, safe extractions and explicit
dispositions, not arbitrary splitting or reduction in total source lines.
Do not count the already completed budget helper split as remaining work.

### Continuity and change control

- At the beginning of every maintenance session, read this queue, the exit
  register, relevant domain docs and current GitHub main/PR/CI state. State
  the active task IDs and why they are next. Reconcile prior session status;
  a chat summary or green badge is not an authoritative source.
- Keep stable task IDs. Update this queue when a task changes status,
  becomes blocked, is deferred or gains a material subtask. Put detailed
  evidence and historical measurements in the exit register or linked
  domain record, not a second competing roadmap. A PR should name the
  task IDs it addresses and explain its acceptance evidence.
- Before handing off, record exact baseline and candidate SHAs, PR links,
  required check results, actual tests/skips, remaining task IDs, next safe
  action, constraints and owner decisions. Recheck the entire queue before
  reporting readiness; do not say a stage is finished based on one PR.
- If a candidate changes base, verify the integrated head again. Use
  scoped PRs, normal merges, no direct main pushes/force-pushes, no
  weakening checks to obtain green. Keep repository-only work within
  available tools; never invent a local test/deployment result.
- Stop maintenance expansion when G6.1 is accepted; newly proposed
  enhancements belong to the deferred backlog. Do not start G7 without
  owner approval or confuse it with G8.

The Indonesia-first banking/import research is a deferred backlog, not
authorization to build features now. See [issue #83](https://github.com/man612/Kasana/issues/83).
Do not activate providers or build statement parsers in maintenance.
PR #80 was closed in favor of smaller reviewed updates; #88, #89 and #91
are merged. PR #82 was merged normally. These are historical dispositions.

## Repository snapshot

Inspected source tree at
[36079509eb9df29a449d3ae6807d068fa5c3ac08](https://github.com/man612/Kasana/tree/36079509eb9df29a449d3ae6807d068fa5c3ac08).
This is Git tree inventory, not checkout size, Git history size or runtime RAM.

| Area | Tracked files | Raw blob bytes |
| --- | ---: | ---: |
| Backend | 2777 | 16329547 |
| Frontend | 2998 | 21089754 |
| Shared | 80 | 337981 |
| Documentation | 73 | 1535486 |

No tracked files under the scanned node_modules, coverage, test-results,
playwright-report, tmp, scratch, debug, .claude, .cursor, .agents or .worktrees
paths; no individual tracked blob exceeded 1,000,000 bytes in this snapshot.
These checks do not establish the absence of secrets, obsolete code or large
historical objects. Avoid rewriting history or deleting evidence for aesthetics.

## Design-system inventory, not a new visual specification

- Frontend uses Vue 3, Tailwind CSS 4, Reka UI, Vaul, Vue Sonner and existing
  shadcn-vue-derived primitives. Preserve these foundations until measured
  gaps justify a change. The earlier snapshot had 957 Vue files and 33
  primitive directories; use the later readiness inventory for current counts.
- Main stylesheet: [global.css](../packages/frontend/src/styles/global.css)
  (41,990 bytes at the snapshot); contains semantic colors, radius, layering,
  density, animation and compatibility rules. Manrope is already installed.
- Appearance state: [accent theme](../packages/frontend/src/common/utils/accent-theme.ts)
  and [color theme](../packages/frontend/src/common/utils/color-theme.ts).
  Account-specific settings and reduced motion must be preserved.
- [components.json](../packages/frontend/components.json) now has an empty
  Tailwind config field for Tailwind 4. Do not run a generator over customized
  components without a separately reviewed migration.
- [Motion architecture](KASANA-MOTION-SYSTEM.md) is historical evidence. Validate
  current source and behavior rather than copy obsolete timing or release claims.
- Existing density policy uses 100% mobile and 80% desktop via root font scaling.
  Treat this as a compatibility constraint to audit, not a new design choice.
- Default accent documentation is inconsistent: global.css comments and
  [presentation guide](GITHUB-PRESENTATION.md) mention purple; accent-theme.ts
  and its [unit tests](../packages/frontend/src/common/utils/accent-theme.spec.ts)
  explicitly default to blue. Audit the server default, initial HTML and saved
  preference flow before deciding. Do not change the default in this phase.

## Future design-system acceptance criteria

First document actual use, accessibility and visual behavior. Separate primitive
tokens (raw values), semantic tokens (purpose), component variants (size,
interaction state), and page patterns. One authoritative source per token;
avoid independent hard-coded palettes in design tools and source code.

Cover typography, spacing, radii, elevation, icons, focus, contrast, touch
targets, responsive layout, financial number formatting, chart semantics,
forms, buttons, tabs, sheets, dialogs, tables, navigation and feedback.
Test light/dark/system, accents, keyboard navigation, mobile gestures,
reduced motion, loading/empty/error/disabled states, long Indonesian strings
and financial amounts. Preserve existing interactions and per-user settings.
No Figma library, Storybook install, new runtime dependency or UI migration
has been approved by this document.

## Boundaries

Preserve legal attribution, historical links, current empty-install schema and operational identifiers. Old-data-only compatibility and product backup/restore retirement follow the 7 December policy; no hosted/shared resets. Keep the repository English and
the app Indonesia-first. Use synthetic data only. No deployment or public
registration changes. See [repository hygiene](REPOSITORY-HYGIENE.md),
[engineering conventions](ENGINEERING.md), [branding](BRANDING.md) and
[licensing](../LICENSING.md).
