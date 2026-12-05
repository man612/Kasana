# Lajur. backend

The Node.js backend handles authentication, financial operations, persistence,
imports, integrations and API access. It is adapted from MoneyMatter; the
internal workspace identifier `budget-tracker-be` remains for compatibility.

## Development setup

Use the Node.js version in [the root .nvmrc](../../.nvmrc). Start with the
[root README](../../README.md), [development Compose guide](../../docker/dev/README.md)
and [engineering conventions](../../docs/ENGINEERING.md). The development
harness uses Docker Engine and Compose; the separate [self-hosting guide](../../self-hosting/README.md)
describes private source builds, including supported Windows/Podman workflows.

From the repository root, install dependencies and prepare a **synthetic-only**
development environment:

```sh
npm ci
cp .env.template .env.development
```

Edit the copied configuration locally before starting. Use separate database
names, credentials and storage for development and tests. Never copy production
credentials, real financial data or backups into either environment. The
Docker end-to-end harness requires its own root `.env.test` and creates and
removes isolated test databases and volumes.

```sh
npm run docker:dev
# Or run the same development stack detached:
npm run docker:dev -- -d
```

The wrapper prints the configured frontend and backend URLs; it can allocate
separate ports for linked worktrees. Use these rather than assuming a fixed port.

## Development commands

Run from the repository root:

| Command | Purpose |
| --- | --- |
| `npm run docker:dev:logs` | Follow development logs |
| `npm run docker:dev:down` | Stop development containers without requesting volume removal |
| `npm run docker:dev:build` | Rebuild/start the development stack |
| `npm run docker:dev:migrate` | Apply development database migrations |
| `npm -w packages/backend run lint` | Backend lint |
| `npm -w packages/backend run typecheck` | Backend type checking |
| `npm -w packages/backend run test:unit` | Unit tests (follow fixture instructions when needed) |
| `npm -w packages/backend run test:lint-rules` | Transaction boundary rule tests |
| `npm -w packages/backend run test:e2e` | Docker-backed isolated integration tests |

The existing `docker:dev:clean` script removes Compose volumes. It is not
a routine cleanup command: do not run it on any stack containing data that
must be kept. Migration undo is not a substitute for a verified backup.
Investigate migration failures and verify the target before any corrective action.
Do not drop schemas or grant a database user superuser privileges as a
troubleshooting shortcut.

For the detailed test setup see [backend test guide](src/tests/README.md).
For exchange-rate architecture see [exchange rates](docs/exchange-rates.md).
For operational recovery and public-release requirements see the
[self-hosting guide](../../self-hosting/README.md) and
[public release gates](../../docs/security/2026-11-17-public-clean-bootstrap-gates.md).

Do not assume a passing local development stack establishes production
readiness. Keep public registration closed until separately approved.
