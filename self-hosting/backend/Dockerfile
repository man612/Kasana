# syntax=docker/dockerfile:1.10
# 🏗️ Stage 1️⃣: Build
FROM node:24.22.1-alpine@sha256:06d7adf3e0ef61a13f1d28682726366f97a15aa1888c934d3ecec86c33918b53 AS build-stage

WORKDIR /app

# Install build dependencies for native modules (node-gyp)
RUN apk add --no-cache python3 make g++

# Copy root-level package files
COPY package*.json ./
COPY post-install.sh ./
COPY scripts/check-provider-runtime.cjs ./scripts/
COPY patches/query-string+7.1.3.patch ./patches/
RUN chmod +x ./post-install.sh

# Copy backend package files
COPY packages/backend/package*.json ./packages/backend/

# Install all dependencies (including dev dependencies for build)
RUN --mount=type=bind,source=patches/dev-jest-packages,target=/app/patches/dev-jest-packages,readonly \
    --mount=type=bind,source=packages/backend/vendor-public,target=/app/packages/backend/vendor-public,readonly \
    npm ci --cache /tmp/lajur-npm-cache \
    && node scripts/check-provider-runtime.cjs && rm -rf /tmp/lajur-npm-cache

# Copy the rest of the code needed for build
COPY tsconfig.json ./
COPY packages/shared ./packages/shared
RUN --mount=type=bind,source=packages/backend,target=/tmp/lajur-backend-source,readonly \
    node -e 'const p="/tmp/lajur-backend-source";require("node:fs").cpSync(p,"./packages/backend",{recursive:true,verbatimSymlinks:true,filter:(source)=>source!==p+"/vendor-public"})'
COPY self-hosting ./self-hosting

# Build the backend
WORKDIR /app/packages/backend
RUN npm run build

# 🚀 Stage 2️⃣: Production
FROM node:24.22.1-alpine@sha256:06d7adf3e0ef61a13f1d28682726366f97a15aa1888c934d3ecec86c33918b53 AS production

LABEL org.opencontainers.image.source="https://github.com/man612/Kasana"

WORKDIR /app

# Create non-root user for security
RUN addgroup -g 1001 nodejs && adduser -u 1001 -G nodejs -s /bin/sh -D nodejs

# COPY --chown sets ownership during the copy itself, avoiding a slow
# `chown -R /app` over the ~50k-file node_modules tree at the end.
# node_modules created by `npm ci` below stays root-owned but world-readable,
# which is all the nodejs runtime needs.
COPY --chown=nodejs:nodejs package*.json ./
COPY --chown=nodejs:nodejs post-install.sh ./
COPY --chown=nodejs:nodejs scripts/check-provider-runtime.cjs ./scripts/
COPY --chown=nodejs:nodejs patches/query-string+7.1.3.patch ./patches/
RUN chmod +x ./post-install.sh

COPY --chown=nodejs:nodejs packages/backend/package*.json ./packages/backend/
# Install with lifecycle scripts so native modules and the provider patch are
# built correctly. Prune only after patching; never ship compiler/cache layers.
# Sequelize CLI, ts-node and its TypeScript peer must remain for migrations.
RUN --mount=type=bind,source=patches/dev-jest-packages,target=/app/patches/dev-jest-packages,readonly \
    --mount=type=bind,source=packages/backend/vendor-public,target=/app/packages/backend/vendor-public,readonly \
    apk add --no-cache --virtual .lajur-build-deps python3 make g++ \
    && npm ci --include=dev --no-audit --no-fund \
    && npm prune --omit=dev --ignore-scripts --offline --no-audit --no-fund \
    && node scripts/check-provider-runtime.cjs \
    && test -x node_modules/.bin/sequelize-cli \
    && node -e "require.resolve('typescript'); require.resolve('ts-node'); require.resolve('cross-env')" \
    && npm cache clean --force \
    && apk del .lajur-build-deps

# Refresh only the affected installed Alpine packages; require the fixed floors.
# npm is needed during installation, not by the final application or migrations.
RUN apk upgrade --no-cache busybox busybox-binsh ssl_client libcrypto3 libssl3 \
    && for spec in busybox:1.37.0-r32 busybox-binsh:1.37.0-r32 ssl_client:1.37.0-r32 libcrypto3:3.5.10-r0 libssl3:3.5.10-r0; do \
      pkg="${spec%%:*}"; floor="${spec#*:}"; \
      manifest="$(apk --no-network list --installed --manifest "$pkg")" || exit 1; \
      installed="$(printf '%s\n' "$manifest" | awk -v pkg="$pkg" '$1 == pkg && NF == 2 { version=$2; count++ } END { if (count != 1) exit 1; print version }')" \
        || { printf 'Missing or ambiguous installed Alpine package: %s\n' "$pkg" >&2; exit 1; }; \
      comparison="$(apk version -t "$installed" "$floor")" || exit 1; \
      case "$comparison" in "="|">") ;; *) printf '%s: installed %s is below %s\n' "$pkg" "$installed" "$floor" >&2; exit 1 ;; esac; \
    done \
    && rm -rf /usr/local/lib/node_modules/npm /usr/local/bin/npm /usr/local/bin/npx \
    && test ! -e /usr/local/lib/node_modules/npm \
    && ! command -v npm && ! command -v npx

COPY --from=build-stage --chown=nodejs:nodejs /app/tsconfig.json ./

# Copy built backend code and shared files
COPY --from=build-stage --chown=nodejs:nodejs /app/packages/backend/dist ./packages/backend/dist
COPY --from=build-stage --chown=nodejs:nodejs /app/packages/backend/package.json ./packages/backend/package.json

# Copy .sequelizerc and config folder
COPY --from=build-stage --chown=nodejs:nodejs /app/packages/backend/.sequelizerc ./packages/backend/.sequelizerc
COPY --from=build-stage --chown=nodejs:nodejs /app/packages/backend/tsconfig.json ./packages/backend/tsconfig.json
COPY --from=build-stage --chown=nodejs:nodejs /app/packages/backend/config ./packages/backend/config
COPY --from=build-stage --chown=nodejs:nodejs /app/packages/backend/src/migrations ./packages/backend/src/migrations
COPY --from=build-stage --chown=nodejs:nodejs /app/packages/backend/src/resources ./packages/backend/src/resources

# Copy and prepare entrypoint script
COPY self-hosting/backend/docker-entrypoint.sh /
RUN chmod +x /docker-entrypoint.sh

# Set working directory to backend
WORKDIR /app/packages/backend

# A named volume inherits the ownership of the image directory it is mounted
# over; without this the mountpoint is created root-owned and uploads fail.
RUN mkdir -p data/attachments && chown -R nodejs:nodejs data

# Switch to non-root user
USER nodejs

# Set environment to production
ENV NODE_ENV=production

# Sentry release tracking (passed as build arg)
ARG SENTRY_RELEASE
ENV SENTRY_RELEASE=$SENTRY_RELEASE

ENTRYPOINT ["/docker-entrypoint.sh"]

# Run the compiled app
CMD ["node", "--enable-source-maps", "dist/app.js"]
