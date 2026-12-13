# Developer setup

For development, use the setup below with a synthetic environment. For self-hosting rather than development, use the [Lajur. setup notes](LOCAL-VPS-ID.md). Never use development credentials or a test database for production.

## Table of Contents

- [Prerequisites](#prerequisites)
- [Project Architecture](#project-architecture)
- [Quick Start with Docker](#quick-start-with-docker)
- [Configuration](#configuration)
- [Running the Application](#running-the-application)
- [Database Migrations](#6-run-database-migrations)
- [Testing](#testing)
- [Troubleshooting](#troubleshooting)

## Prerequisites

### Required Software

- **Node.js and npm**: Use the repository version in [`.nvmrc`](../.nvmrc).
- **Bash, curl, Python 3 and GNU tar**: Stage pinned workspace dependencies.
- **Docker and Docker Compose v2**: For containerized development.

## Project Architecture

Lajur. is a monorepo with the following structure:

```
Kasana/
├── packages/
│   ├── backend/          # Node.js / Express.js / Sequelize / PostgreSQL / Redis backend
│   ├── frontend/         # Vue 3 + Vite frontend
│   └── shared/           # Shared API contracts and utilities
├── docker/
│   ├── dev/              # Development Docker configurations
│   ├── test/             # Test environment configurations
├── scripts/              # Utility scripts
└── .env.development      # Development environment variables
```

**Tech Stack:**

- **Backend**: Node.js, Express, TypeScript, Sequelize (ORM), PostgreSQL, Redis, BullMQ
- **Frontend**: Vue 3, TypeScript, Vite, Pinia, TailwindCSS, Reka UI
- **Infrastructure**: Docker, Docker Compose, pgAdmin

## Quick Start with Docker

### 1. Clone the Repository

```bash
git clone https://github.com/man612/Kasana.git
cd Kasana
```

### 2. Install Dependencies

Follow the [clean checkout instructions](../CONTRIBUTING.md#clean-checkout) from the repository root. The six verified inputs must be staged before the workspace install or a development container build.

### 3. Generate SSL Certificates

The development environment uses HTTPS. Generate self-signed SSL certificates:

```bash
npm run generate-ssl-certs
```

This creates certificates in `docker/dev/certs/`.

### 4. Configure Environment Variables

If the repository root does not already contain `.env.development`, copy [`.env.template`](../.env.template) to that name. Edit it locally for a synthetic development stack. See [Environment variables](#environment-variables).

### 5. Start Docker Services

On an engine already hosting a development stack, check [checkout isolation](#running-from-multiple-git-worktrees) before starting.

```bash
npm run docker:dev
```

The wrapper starts the development services and prints the frontend and backend URLs for the selected checkout. pgAdmin uses its configured port (default 8001).

### 6. Run Database Migrations

In a new terminal, run migrations to set up the database schema:

```bash
npm run docker:dev:migrate
```

### 7. Access the Application

- **Frontend and backend API**: use the URLs printed by the wrapper.
- **pgAdmin**: use the configured port (default http://localhost:8001).
  - Email: `PGADMIN_DEFAULT_EMAIL` (env variable)
  - Password: `PGADMIN_DEFAULT_PASSWORD` (env variable)

**Note**: Your browser will show a security warning due to self-signed certificates. This is expected in development - accept the certificate to proceed.

### Running From Multiple Git Worktrees

`npm run docker:dev` uses [the development wrapper](../scripts/docker-dev.sh). An ordinary clone uses the historical Compose project `dev`, so a second independent clone on the same engine can reuse the first clone’s containers and volumes. Changing ports alone does not change that namespace.

- Use a **linked worktree** with a unique directory basename for another stack on the same engine. Choose a distinct lowercase ASCII name after normalization, and verify that the wrapper’s `bt-…` project does not collide before starting.
- The wrapper assigns free ports on first run (in the 18000+ range) and saves them and the derived URLs in the gitignored `.env.development.local`. It prints the frontend and backend URLs on every run.
- To pick ports yourself: `FRONTEND_PORT=9100 BACKEND_PORT=9081 npm run docker:dev` (also supported: `DB_PORT`, `REDIS_PORT`, `CURRENCY_RATES_PORT`, `PGADMIN_PORT`). Explicit values regenerate `.env.development.local`.
- To re-roll auto-assigned ports, delete `.env.development.local` and run again.

Each worktree needs its own `.env.development` copy (the file is gitignored).

## Configuration

### Environment Variables

Key environment variables in `.env.development`:

- `NODE_ENV`: Environment (development/production/test)

**Backend Configuration:**

- `APPLICATION_HOST`: Backend host (default: 127.0.0.1)
- `APPLICATION_PORT`: Backend port (default: 8081)
- `APPLICATION_JWT_SECRET`: JWT secret for authentication

**Database Configuration:**

- `APPLICATION_DB_HOST`: PostgreSQL host. Default to `db`. Uses service name defined in the `/docker/dev/docker-compose.yml`.
- `APPLICATION_DB_PORT`: PostgreSQL port
- `APPLICATION_DB_USERNAME`: Database username (define yours)
- `APPLICATION_DB_PASSWORD`: Database password (define yours)
- `APPLICATION_DB_DATABASE`: Database name (define yours)
- `APPLICATION_DB_DIALECT`: Database dialect, default to `postgres`. Used by Sequelize. Details: https://sequelize.org/docs/v6/other-topics/dialect-specific-things/. If you wanna change it, keep in mind that different DBs support different functionality. This project is written with a full support for Postgres, other DBs support is not guaranteed
- `DB_QUERY_LOGGING`: Enable SQL query logging (true/false)

**Redis Configuration:**

- `APPLICATION_REDIS_HOST`: Redis host. Default to `redis`. Uses service name defined in the `/docker/dev/docker-compose.yml`.
- `MAP_REDIS_PORT_TO_OS_PORT`: Port mapping for local Redis access. Mostly needed for debugging, yet required to be set. Can be set to default `6379`, but to avoid conflicts with local Redis instsances, better define custom port.

**API Keys (Optional but recommended for full functionality):**

- `POLYGON_API_KEY`: Stock market data. Can be obtained at https://massive.com/ (previously polygon.io)
- `ALPHA_VANTAGE_API_KEY`: Financial data. Can be obtained at https://www.alphavantage.co/
- `FMP_API_KEY`: Financial Data API. Can be obtained at https://site.financialmodelingprep.com/
- `API_LAYER_API_KEYS`: Currency exchange rates (comma-separated for multiple keys). Can be obtained at https://marketplace.apilayer.com/fixer-api. Better define several keys
- `CURRENCY_RATES_API_URL`: Base URL for the self-hosted currency rates service (default `http://currency-rates-api:8080`). It supplies ECB + NBU rates for ~38 currencies, with `API_LAYER_API_KEYS` covering the exotic long tail.

**Bank connections:**

- Do not configure provider credentials or OAuth callbacks for Monobank, Enable Banking, SimpleFIN, Akahu, or Walutomat. The current backend rejects their provider registration; Lunch Flow is inactive.
- `ENABLE_BANKING_REDIRECT_URL` is not needed for a new installation. A reference in an older setup or helper script does not enable the integration.
- For financial records, create an account manually or open **Settings → Data management → Import** to choose a supported file format. Provider retirement is separate from the stock and exchange-rate settings above. See the [pre-release data policy](./PRE-RELEASE-DATA-POLICY.md) for scope and verification requirements.

**Frontend Configuration:**

- `HOST`: Frontend host domain (default: `localhost`)
- `PORT`: Frontend port (default: `8100`)
- `VITE_APP_API_HTTP`: Backend API URL (default: `http://127.0.0.1:8081`)
- `VITE_APP_API_VER`: API version prefix (default: `/api/v1`)

**Security:**

- `ALLOWED_ORIGINS`: CORS allowed origins (comma-separated)
- `APP_SESSION_ID_SECRET`: Session secret
- `ADMIN_USERS`: comma-separated usernames (not emails) of admins, e.g. `alice,bob`. The username is the handle shown in Settings → Household, without the `@`. Mostly a legacy setting that does very little – admins only get an extra Admin tab in Settings for uploading security prices manually. Safe to leave unset

### Database Configuration

Database configuration is managed by Sequelize. Connection settings are read from environment variables in the backend package.

## Running the Application

Most of the time the only command you will need is: `npm run docker:dev`. It will start all required services.

`npm run docker:dev:migrate` is required on the first run. Also it might be required if you decide to pull new code changes which might essentialy contain DB structure updates.

### Development Commands

```bash
npm run lint # Run linting (both packages)
npm run typecheck # Type-check both packages
```

#### Backend-Specific Commands

```bash
cd packages/backend

# Start development server
npm run dev

# Build for production
npm run build

# Run production server
npm run prod

# Database migrations
npm run migrate:dev           # Apply migrations to the isolated development DB
npm run migrate:generate      # Generate a migration for reviewed schema work
```

#### Frontend-Specific Commands

```bash
cd packages/frontend

# Start development server
npm run dev

# Build for production
npm run build
```

## Testing

Run these focused examples from the repository root after the [workspace install](../CONTRIBUTING.md#clean-checkout). Replace the sample paths with suites that cover your change:

```bash
npm -w packages/frontend run test:unit -- --run src/common/utils/category-tree.test.ts
npm -w packages/backend run test:unit -- --runTestsByPath src/tests/utils/close-e2e-server.unit.ts
```

For backend integration, first follow the [isolated E2E setup](../packages/backend/src/tests/README.md). The example below uses a container-relative path:

```bash
npm -w packages/backend run test:e2e -- --runTestsByPath packages/backend/src/controllers/accounts.controller.e2e.ts
```

Check that the intended suites ran and that a nonzero number of relevant tests passed. The backend scripts use Jest’s `--passWithNoTests`; a zero-match run can exit successfully but is **not** a pass. Report skips, including fixture-dependent skips, separately. Use [the CI workflow](../.github/workflows/check-source-code.yml) to identify the broader required checks.

## Troubleshooting

### SSL Certificate Issues

**Problem**: HTTPS not working

```bash
# Regenerate certificates
npm run generate-ssl-certs

# Restart Docker services
npm run docker:dev:down
npm run docker:dev
```

### API Key Issues

**Problem**: External API features not working

- Check that API keys are set in `.env.development`
- Verify API keys are valid and have not expired
- Some features (stock market data, currency rates) require valid API keys

### pgAdmin Connection

To connect to the database from pgAdmin:

1. Open http://localhost:8001
2. Login with credentials from `.env.development`
3. Add new server:
   - **Name**: `foo_bar`
   - **Host**: `APPLICATION_DB_HOST`
   - **Port**: `APPLICATION_DB_PORT`
   - **Database**: `APPLICATION_DB_DATABASE`
   - **Username**: `APPLICATION_DB_USERNAME`
   - **Password**: `APPLICATION_DB_PASSWORD`

## Additional Resources

- **Main README**: [../README.md](../README.md)
- **License**: [../LICENSE](../LICENSE)
- **Backend README**: [packages/backend/README.md](../packages/backend/README.md)
- **Docker Compose Files**: `docker/dev/docker-compose.yml`
- **Backend Package**: `packages/backend/`
- **Frontend Package**: `packages/frontend/`

## Getting Help

If you encounter issues not covered here:

1. Check existing GitHub issues
2. Review Docker logs: `npm run docker:dev:logs`
3. Verify environment variables in `.env.development`
4. Ensure all prerequisites are installed and up-to-date
