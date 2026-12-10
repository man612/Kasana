# syntax=docker/dockerfile:1.10
FROM node:24.22.1

WORKDIR /app

# Copy package.json and package-lock.json files. This allows Docker to cache the
# npm dependencies as long as these files don't change.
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
COPY post-install.sh ./
COPY docker ./docker
RUN chmod +x ./post-install.sh
RUN --mount=type=bind,source=patches/dev-jest-packages,target=/app/patches/dev-jest-packages,readonly \
    --mount=type=bind,source=packages/backend/vendor-public,target=/app/packages/backend/vendor-public,readonly \
    npm ci --include=dev --cache /tmp/lajur-npm-cache \
    && node scripts/check-provider-runtime.cjs && rm -rf /tmp/lajur-npm-cache

# Copy source codes
RUN --mount=type=bind,source=packages/backend,target=/tmp/lajur-backend-source,readonly \
    node -e 'const p="/tmp/lajur-backend-source";require("node:fs").cpSync(p,"./packages/backend",{recursive:true,verbatimSymlinks:true,filter:(source)=>source!==p+"/vendor-public"})'
COPY packages/shared ./packages/shared

# Run this command to keep container alive. Without it will be demounted right after deps installation
CMD ["tail", "-f", "/dev/null"]
