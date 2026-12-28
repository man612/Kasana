# Repository invariants

For Android motion, use [lajur-motion-engineering](.agents/skills/lajur-motion-engineering/SKILL.md), reuse `Motion.kt` and run `python3 -B scripts/design-system/motion.py`. Keep financial updates immediate.

> For Lajur. vehicle design and motion studies, start with the [Garasi handoff](docs/lab/garasi/README.md) and its two project skills. Treat prototype measurements as candidates under Living Ledger.

> For Android UI start with the [active design system](docs/design-system/README.md). Follow [Android agent guidance](apps/android/AGENTS.md) for native work. The web maintenance roadmap does not define Android component appearance. Living Ledger [decision register](docs/design-system/decisions.md) and [governance](docs/design-system/governance.md) define the current Android design authority; old visual defaults are historical.

- Owner decision 7 December 2026: [pre-release data policy](docs/PRE-RELEASE-DATA-POLICY.md) controls current maintenance scope. Validate fresh installs on isolated empty databases; do not preserve disposable old data at the expense of maintenance. Classify removed scope as OWNER_SCOPE_REMOVED, never PASS. No hosted/shared resets.
- Retire product backup/restore and old-data-only compatibility/recovery, and all five named inherited bank providers; Lunch Flow must remain inactive. Preserve normal import/export, undo/refunds, atomicity, tenant/auth, current schema/security and required CI. Retirement is incomplete until source graph and fresh-install verification pass. Do not remove tests of retained contracts or change required checks.

- Product display name: **Lajur.**, including the period. Repository: `man612/Kasana`. Keep repository URLs, historical records and internal compatibility identifiers stable.
- For maintenance, read the [canonical operational roadmap](docs/MAINTENANCE-PRIORITIES.md), [exit register](docs/MAINTENANCE-EXIT-REGISTER.md) and current GitHub PR/CI state before selecting work. Use stable task IDs in PRs and handoffs, update status on material changes, and reconcile all gates before declaring design readiness. The owner must approve design direction separately; a prior chat summary is not a roadmap.
- Read [engineering conventions](docs/ENGINEERING.md) and the relevant package conventions before application changes. User instructions take precedence; do not infer permission to deploy, merge, reset data or publish unrelated work.
- Preserve `LICENSE`, AGPL-3.0-only attribution/modification notices and `docs/upstream/CLA.md`. Preserve the canonical S-curve PNG; see `docs/BRANDING.md` for unresolved artwork provenance and display-name synchronization.
- Never rename Compose project `moneymatter-private`, network `moneymatter-private-net`, image tags or volumes without a separately reviewed migration. Podman and Docker storage are separate. Never delete volumes, reset databases or overwrite secrets during hygiene work.
- Product documentation lives in docs/ and self-hosting/. The retired upstream websites remain in Git history only.
- Use synthetic data and isolated environments. Never inspect or modify a real local installation or VPS for cloud verification.
- Verify with `git diff --check`, `node scripts/check-public-identity.mjs`, `node scripts/check-compose-boundaries.mjs`, `node scripts/check-doc-links.mjs`, targeted `npx oxfmt --check <files>`, `npm run lint`, and `npm run typecheck`. Local PowerShell checks: `pwsh -NoProfile -File scripts/tests/local-container-engine.tests.ps1`.
- Use package npm scripts for tests; report executed results separately from skips. Read-only Compose validation uses all three source/private files with a synthetic env. Never print resolved secret-bearing Compose configuration.

## Continuous execution

- Complete the assigned outcome, not merely its first patch. Continue through implementation, relevant tests, failure recovery, and remaining in-scope requirements.
- Do not stop for routine next-step confirmation. Use existing acceptance criteria and preserve required checks, product invariants, and authorized write boundaries.
- Leave one durable, resumable result tied to the exact source, with executed checks, unverified requirements, and the next action. If genuinely blocked, identify the precise dependency and continue independent authorized work.
