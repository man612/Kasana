# Repository hygiene and provenance

Lajur. maintains a small, independent application workspace and an auditable development history. Cleanup must not trade away financial correctness, recoverability or legal attribution.

## Current policy

| Material | Action |
| --- | --- |
| Application source, tests and fixtures | Retain while used; remove obsolete code only with reference and regression evidence |
| Database migrations and compatibility identifiers | Preserve deployed history; use separately reviewed migrations for schema or identifier changes |
| Canonical branding assets | Maintain through the [branding guide](BRANDING.md); verify artwork permissions before public release |
| Build outputs, caches, temporary reports, exported mockups and assistant artifacts | Keep out of Git and production images |
| Development-assistant instructions | Use short, tool-independent [engineering conventions](ENGINEERING.md) instead of vendor-specific hooks, skills or transcripts |
| Upstream-only website and deployment tooling | Removed from the active application tree; preserve provenance in Git |
| Dated audit reports | Historical evidence, indexed in the [documentation guide](README.md); preserve paths referenced by PRs/issues |
| License, copyright, modification notices and archived CLA | Preserve under [licensing policy](../LICENSING.md) |
| Actual databases, backups, attachments and rollback images | Never treat as disposable repository/build artifacts |

## December 2026 maintenance candidate

The candidate removes inherited assistant tooling, upstream-only deployment/translation workflows, preview Compose, manual Crowdin tooling, and stale public copy. It retires the two inherited website packages and their standalone documentation lockfile; the root npm workspace now contains only frontend, backend and shared. Remaining dependency versions and integrity values were unchanged during website removal. Subsequent advisory updates are separately documented in the [dependency review](security/2026-12-04-dependency-maintenance.md).

The frontend had already excluded the old websites. Its configuration now retains legacy redirects, fails closed on retired assets and inherits the application's security headers. The production backend candidate installs native dependencies and applies patches before pruning development packages and removing compiler/cache layers. The fresh database migration CI check must pass before deployment.

The original trial backend image measured 1,853,344,313 bytes. A disposable, network-isolated prune experiment reduced installed modules from 681.5 MiB to 570.6 MiB and loaded all 175 migration modules; this does not measure the final candidate image or prove database migration success.

Original documentation, configurations and evidence remain accessible in the [25 November trial baseline](https://github.com/man612/Kasana/tree/107179c72e18214c75f20a7acf5c669d2b10ba99) and [pre-website-cleanup revision](https://github.com/man612/Kasana/tree/7cb6890d6e8c8e52f6caa7f9c8b3e0208c6e78aa). This is not an authorization to deploy, delete historical branches, or rewrite Git history.

## Verification

- Validate the exact revision, documentation links, public identity, Compose boundaries, lockfile advisory floors and relevant tests. Use the package scripts and existing CI; do not hide errors or weaken tests.
- Run the full application build, backend/frontend tests, production image smoke tests and synthetic database/attachment restore checks before promotion.
- Preserve migration tools and runtime patches until a fresh-install and upgrade path are proven. Do not force unsupported transitive package upgrades.
- Test IDR and multi-currency accounting, permissions, mobile browser/PWA behavior and actual device interactions when relevant.
- Keep the real VPS, user records and rollback files separate from disposable verification. See the [InstaBox guide](INSTABOX-TRIAL-ID.md).

The 4 December trial source was integrated into main by non-force fast-forward. See [main integration](MAIN-INTEGRATION-2026-12-04.md) for the exact baseline. Subsequent source changes and actual deployments must remain independently traceable. A green build alone is not public-release authorization. The removal of upstream-only backup workflows does not implement scheduled Lajur. backups. Review real backup/restore, artwork permissions, actual deployed source access, independent infrastructure, and the [public release gates](security/2026-11-17-public-clean-bootstrap-gates.md) before opening registration.

## Current technical debt

The earlier candidate's Knip checks passed for both application packages, but this does not prove that every feature, branch or component is necessary. Review dead-code and duplication findings with domain owners and behavior tests. Specific unresolved areas include transaction locking/validation, investment sync and multi-currency performance, old provider/billing integrations, and the migration-tool advisory chain. Do not remove legitimate integrations or rename database/storage identifiers simply because they originate upstream.

See [engineering conventions](ENGINEERING.md), [documentation index](README.md) and [licensing](../LICENSING.md).
