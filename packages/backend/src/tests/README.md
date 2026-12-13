# Backend end-to-end tests

Run the Docker E2E harness only on an isolated, disposable Docker engine or in a checkout with a confirmed unused test namespace on your local engine. Never run against a shared or hosted instance, a development database or any real data. The harness derives its Compose project name, `bt-test-…`, from the **normalized checkout directory basename**, not its full path. Use a distinct lowercase ASCII basename, even across independent clones and linked worktrees, and do not run two E2E invocations from the same checkout at once.

Stage the [six pinned build inputs](../../../../patches/runtime-dependencies/README.md) before running the harness. Create a gitignored **`.env.test` at the repository root**. Do not copy `.env.development` or an existing installation’s configuration. Use plain `KEY=value` lines and synthetic values only:

```dotenv
APPLICATION_HOST=127.0.0.1
APPLICATION_PORT=8081
APPLICATION_JWT_SECRET=synthetic-e2e-secret
APPLICATION_DB_HOST=test-db
APPLICATION_DB_PORT=5432
APPLICATION_DB_USERNAME=test
APPLICATION_DB_PASSWORD=synthetic-test-only
APPLICATION_DB_DATABASE=lajur_test
APPLICATION_DB_DIALECT=postgres
APPLICATION_REDIS_HOST=test-redis
JEST_WORKERS_AMOUNT=2
SHOW_LOGS_IN_TESTS=false
POLYGON_API_KEY=test
ALPHA_VANTAGE_API_KEY=test
FMP_API_KEY=test
COINGECKO_API_KEY=test
API_LAYER_API_KEYS=test,test
LOGO_DEV_SECRET_KEY=test
ADMIN_USERS=test1
```

Keep the database and Redis hostnames set to the [test Compose services](../../../../docker/test/backend/docker-compose.yml); they are not host service addresses. Pick the worker count in `.env.test` according to available memory. Keep CI-only environment overrides such as `TEST_RUNNER_IMAGE` and `CI` unset locally.

From the repository root:

```bash
npm -w packages/backend run test:e2e -- --runTestsByPath packages/backend/src/controllers/accounts.controller.e2e.ts
```

Omit the path filter to run the full backend E2E suite in the same isolated environment. A successful exit with no tests is not a pass. Check the executed suite and test counts and report fixture-dependent skips separately; see the [CI workflow](../../../../.github/workflows/check-source-code.yml) for its environment and fixture setup.

The harness migrates a fresh template database, clones a database for each Jest worker, and scopes Redis keys per worker. Worker databases are created as `<APPLICATION_DB_DATABASE>-<worker ID>`. The local harness removes its own Compose volumes and image after the test runner exits, which makes namespace isolation essential. If startup fails before cleanup, inspect only the isolated project and do not delete volumes as a general troubleshooting step.
