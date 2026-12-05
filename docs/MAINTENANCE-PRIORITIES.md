# Maintenance priorities and design-system preparation

Owner direction, 4 December 2026: pause new product features. First make the
repository understandable, maintainable and visually organized. Prepare an
inventory for a future Lajur. design system, but do not implement a visual
redesign, install a component framework or add financial features without a
separate decision.

The owner subsequently requested a complete maintenance exit. Track actual dispositions and remaining gates in [the maintenance exit register](MAINTENANCE-EXIT-REGISTER.md).

## Current sequence

1. Verify the current main revision and required CI, review open PRs and record
   their disposition. Do not bulk merge dependency updates or unfinished work.
2. Review source, documentation, dependencies, scripts, assets and historical
   compatibility paths. Remove only proven obsolete material with tests.
3. Resolve existing defects and security risks within scope; maintain financial
   integrity and backup/restore compatibility.
4. Complete a read-only inventory of UI foundations, primitives, patterns and
   known inconsistencies. Agree on the design direction with the owner.
5. Only then implement a design system as a separate, staged effort, preserving
   functionality and user preferences.

The Indonesia-first banking/import research is a deferred backlog, not
authorization to build features now. See [issue #83](https://github.com/man612/Kasana/issues/83).
Do not activate new providers, create bank integrations or build new statement
parsers in the maintenance phase. Retirement of old integrations must be a
separately reviewed maintenance decision with safe data handling; do not
silently remove working behavior. Keep PR #81 on hold pending that decision.
PR #80 was closed in favor of smaller reviewed updates; #88, #89 and #91
are merged. PR #82 was merged normally. See [design-system readiness](DESIGN-SYSTEM-READINESS.md)
for the later source and CI checkpoint.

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

Preserve legal attribution, historical links, migrations, operational
identifiers, backup and rollback files. Keep the repository English and
the app Indonesia-first. Use synthetic data only. No deployment or public
registration changes. See [repository hygiene](REPOSITORY-HYGIENE.md),
[engineering conventions](ENGINEERING.md), [branding](BRANDING.md) and
[licensing](../LICENSING.md).
