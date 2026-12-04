# Main integration — 4 December 2026

The consolidated Lajur. source was promoted by checked, non-force fast-forward from 38dd67b8d09da304b04a5f4a4da3ba9933a06ca4 to ac47d40c655918d746bc63d72cd99cd777a30b36. Main had no unique commits outside the candidate; 527 commits were integrated and the GitHub test-merge tree matched the candidate tree exactly. [PR 68](https://github.com/man612/Kasana/pull/68) is merged. Predecessor PRs 10, 55 and 57–66 were closed as superseded, not replayed separately.

## Reproducible baselines

- [Pre-integration main](https://github.com/man612/Kasana/tree/archive/main-before-lajur-20261204).
- [Deployed private trial source](https://github.com/man612/Kasana/tree/trial/instabox-20261204).
- [20/20 application CI](https://github.com/man612/Kasana/actions/runs/47294976291), with successful dependency and documentation checks.
- [Verified image packaging](https://github.com/man612/Kasana/actions/runs/47297199660).

On 4 December the frontend and backend were deployed after checksum and image-ID verification. All 175 migration files matched the previous backend and the database's applied migration list. The database backup was restored to isolated PostgreSQL and account/transaction counts matched. Backend health and frontend HTTP checks passed. The database, Redis and other applications were not restarted. The backend image measured 991,333,936 bytes versus the previous 1,853,344,313 bytes on the same host. Rollback images remain available.

## Maintenance workflow

Use short-lived feature or fix branches from main, focused pull requests and exact-revision CI. Do not replay old stacked branches or temporary deployment workflows. Archive historical refs before deleting redundant branch names, retaining any refs still required by operational or documentation links.

Ten outdated Dependabot proposals (1–3, 18–23 and 67) were closed because their target packages/workflows were retired or the requested versions were already present. The follow-up PR consolidates Docker action proposals (4–7), using the verified upstream v4.8.0 login and v4.4.0 QEMU commit pins in both composite actions. Optional registry login and foreign-architecture execution are not covered by the standard local amd64 image builds. No security alerts were dismissed. At the maintenance checkpoint the npm audit reported four moderate advisories and no high/critical matches; continue tracking [issue 25](https://github.com/man612/Kasana/issues/25).

Main integration is not public release approval. Continue real device acceptance, independent offsite backup/restore, privacy, infrastructure and staged signup checks in [issue 49](https://github.com/man612/Kasana/issues/49) and related issues. Keep registration closed until accepted. No DNS, real public release, or VPS changes were made during main promotion.
