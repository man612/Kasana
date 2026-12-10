# syntax=docker/dockerfile:1.10
FROM node:24.22.1

# Build arg to control offline mode
ARG OFFLINE_MODE=false

WORKDIR /app

# Copy package files first for better caching
COPY package*.json ./
COPY post-install.sh ./
COPY scripts/check-provider-runtime.cjs ./scripts/
COPY patches/query-string+7.1.3.patch ./patches/
COPY packages/backend/package*.json ./packages/backend/
COPY packages/shared/package*.json ./packages/shared/

# Copy TS configs
COPY tsconfig*.json ./
COPY packages/backend/tsconfig*.json ./packages/backend/
COPY packages/shared/tsconfig*.json ./packages/shared/

# Install dependencies
# In offline mode, skip installation (use cached layer from previous build)
RUN chmod +x ./post-install.sh
RUN --mount=type=bind,source=patches/dev-jest-packages,target=/app/patches/dev-jest-packages,readonly \
    --mount=type=bind,source=packages/backend/vendor-public,target=/app/packages/backend/vendor-public,readonly \
    if [ "$OFFLINE_MODE" = "false" ]; then \
      npm ci --cache /tmp/lajur-npm-cache && rm -rf /tmp/lajur-npm-cache; \
    else \
      echo "Offline mode: skipping npm ci, using cached dependencies"; \
    fi && node scripts/check-provider-runtime.cjs

# Copy source code
RUN --mount=type=bind,source=packages/backend,target=/tmp/lajur-backend-source,readonly \
    node -e 'const p="/tmp/lajur-backend-source";require("node:fs").cpSync(p,"./packages/backend",{recursive:true,verbatimSymlinks:true,filter:(source)=>source!==p+"/vendor-public"})'
COPY packages/shared ./packages/shared

ENV NODE_ENV=development

COPY docker/dev/backend/docker-entrypoint.sh /
RUN chmod +x /docker-entrypoint.sh
ENTRYPOINT ["/docker-entrypoint.sh"]

CMD ["npm", "run", "-w", "packages/backend", "dev"]
