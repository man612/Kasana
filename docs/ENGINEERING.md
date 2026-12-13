# Engineering conventions

Lajur. is an Indonesia-first personal finance application. Keep product code independent of any development assistant, hosted vendor or inherited release process. Use the repository's tests and package scripts as the executable contract.

## Current maintenance scope

Use the [maintenance roadmap](MAINTENANCE-PRIORITIES.md) and [exit register](MAINTENANCE-EXIT-REGISTER.md) for approved scope and status. Keep existing behavior stable during structural changes. New product functionality and design-system implementation require a separate owner decision; a backlog item is not authorization.

The [7 December pre-release data policy](PRE-RELEASE-DATA-POLICY.md)
supersedes earlier old-data preservation requirements for this isolated
pre-release work only. Fresh empty schema and current-operation integrity
are mandatory. Do not reset shared or hosted instances, delete real data,
change required checks or treat removed scope as passing.

## Architecture and financial integrity

- Keep HTTP routes and controllers thin; validate inputs with the existing controller factory and put domain logic in services. Authorize every user-scoped query and write.
- Use Sequelize and transactions for multi-step mutations. Preserve correct fresh-install schema and migration ordering. Review removal of old-data-only migrations against the pre-release policy; never modify a deployed/shared instance or assume a schema bootstrap passes without executing it.
- Preserve the Money abstraction and model decorators. Database cent integers and investment decimal strings are not API units. Return decimal amounts from APIs and use decimals in the frontend. Do not bypass model money getters with raw queries without an explicit, tested conversion.
- Keep shared types grouped by domain in packages/shared. Use existing API envelopes and error types. Avoid duplicate services and speculative abstractions.

For example, to trace the totals in the Records saved-view menu, start at the [Records page](../packages/frontend/src/pages/records/root.vue) and its [saved-view menu](../packages/frontend/src/pages/records/components/saved-views-menu.vue). The menu uses `loadTransactionsSummary` from the [frontend API](../packages/frontend/src/api/transactions.ts) and receives the [shared `TransactionsSummaryResponse`](../packages/shared/src/types/transactions/transactions.ts). The [backend route](../packages/backend/src/routes/transactions.route.ts) dispatches to the [controller](../packages/backend/src/controllers/transactions.controller/get-transactions-summary.ts), which passes the authenticated user and validated filters to the [matching-transactions service](../packages/backend/src/services/transactions/matching-transactions.ts).

## Module placement

- **Trace the real call path.** Start with a route, API call, or other entry point and follow the callers to the code that owns the rule, state, write or lifecycle. Read the existing interface and focused tests before deciding placement. Search for equivalent rules in neighboring domains; a similar name or shape is not evidence of the same contract.
- **Extend the existing owner when responsibilities change together.** Keep a rule and its invariants in the module that already owns them. Extract only when a responsibility can change independently and a narrower interface lets callers avoid its details. Move the rule to one owner; do not leave a copy behind. A wrapper that only forwards flags, data or calls adds a hop without hiding complexity. Avoid generic helpers for rules with different units, authorities, fallbacks or lifecycles.
- **Keep dependencies and data boundaries explicit.** An entry point should call a domain owner rather than reproduce its decisions or reach into another feature's internals. Expose the operation and data callers need, not mutable internal state, raw storage models or credentials. Share a contract only when consumers agree on what it means, including units, optional fields and errors. Preserve money precision, sign and currency/date rules, authorization, tenant scope, atomic writes and data ownership. A structural refactor does not authorize a change to those contracts.

### Architecture review

Keep unrelated refactoring separate from feature changes and bug fixes. New control-flow branches or failure paths, ownership conflicts, changes in dependency direction, and suspected cycles are signals for closer review, not pass/fail gates.

For a change that adds or moves a responsibility, changes a dependency or data boundary, or materially grows production code, add a short architecture note to the PR:

1. **Placement:** Show one real caller path, name the owner, and explain why you extended it or extracted a separate module. Point to where a representative follow-up would be made.
2. **Growth and dependencies:** Compare against the intended PR base. Identify new or materially larger production modules, interfaces and dependencies; keep test and generated growth separate. Explain growth that earns its place. File size can prompt review, not dictate a split or impose a pass/fail limit.
3. **Preserved contracts and evidence:** Name the affected financial, security and data rules, and any state, request or lifecycle behavior that must stay the same. Run the smallest relevant checks through the affected entry point. Report what ran, what failed or was skipped, and any remaining uncertainty. Call out intentional behavior changes separately.

Omit the note for changes that leave these concerns untouched. The source inventory is optional. Set `PR_BASE` to the actual review base commit, then compare the two committed revisions:

```bash
node scripts/audit-source-inventory.mjs --compare "$PR_BASE" HEAD
```

The inventory reports resolved commits and source path metrics. It does not read uncommitted changes or judge source quality. Existing lint checks enforce targeted boundaries, including [direct frontend store imports](../packages/frontend/.oxlintrc.json) and [backend Transaction ORM/raw-SQL ownership](../packages/backend/.oxlintrc.json). Bundle cycle diagnostics cover emitted bundles, not the entire source graph. Treat Knip findings as reachability signals: confirm actual callers before removing anything. These checks support judgment; they do not replace the caller trace or focused tests.

## Frontend and localization

- Use Vue script setup with TypeScript, shared components and the API layer. Use route constants and existing design tokens rather than copying UI patterns or hard-coding colors.
- Prefer container queries for content that shares space with navigation. Test mobile and desktop, keyboard focus, reduced motion, loading/empty/error states and physical-device gestures.
- Maintain Indonesian and English keys together for new user-facing strings. Preserve other supported translations and check fallback behavior. Do not delegate correctness to any external translation service.
- Use the existing formatting, dates and currency helpers. Verify IDR, other currencies, negative balances, rounding and accessibility.

For Dashboard Balance Trend, the [widget registry](../packages/frontend/src/components/widgets/widget-registry.ts) loads the [widget](../packages/frontend/src/components/widgets/balance-trend.vue). For display-only headline changes, use the [headline component](../packages/frontend/src/components/widgets/balance-trend-headline.vue); change which balance a metric reads, or how selected debt is signed, in the [metric owner](../packages/frontend/src/components/widgets/balance-trend-metrics.ts). The headline still reads the last raw row, the chart filters invalid points, and the tooltip breakdown shows signed contributions. Use the [mounted widget test](../packages/frontend/src/components/widgets/balance-trend-planned-projection.test.ts) to verify a user-facing selection without changing query, gesture or drawing ownership.

## Verification and maintenance

- Reproduce defects with focused regression tests when feasible. Test backend endpoints through HTTP helpers and cover authorization, happy path, empty and error cases. Run existing unit, E2E, lint, typecheck, documentation and identity checks using package scripts. Do not weaken tests to pass CI.
- Use kebab-case filenames and existing module patterns; use object parameters when helpful. Keep comments about current behavior and non-obvious invariants, not development transcripts.
- Use oxfmt with the repository configuration. Measure performance before claiming improvements. Keep application source, generated output, fixtures and operational data separate.
- Never commit credentials, real financial records, build caches, assistant transcripts, scratch plans or exported mockups. Use synthetic examples and preserve required attribution.
- Keep runtime and schema changes separate from maintenance changes. Record evidence, exact revisions and remaining risks in pull requests. Do not merge or deploy without the appropriate release approval.

See [contributing](../CONTRIBUTING.md), [repository hygiene](REPOSITORY-HYGIENE.md) and [licensing](../LICENSING.md).
