#!/usr/bin/env node
/**
 * Protect the PUBLIC RUNTIME identity of the independent Lajur. application.
 * This is not a license-cleanup script: original copyright, provenance,
 * historical Git commits, upstream technical identifiers and billing IDs stay
 * untouched. Only public-facing names, outbound links, and email contacts
 * belonging to the runtime product are checked.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { checkBankIntegrationIdentity } from './check-bank-integration-identity.mjs';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const read = (file) => fs.readFileSync(path.join(ROOT, file), 'utf8');
const failures = [];
const files = [
  'packages/backend/src/config/auth.ts',
  'packages/backend/src/controllers/github.controller.ts',
  'packages/backend/src/setup-routes.ts',
  'packages/backend/src/services/email/index.ts',
  'packages/backend/src/services/billing/send-subscription-welcome-email.ts',
  'packages/backend/src/services/sharing/share-user-snapshot.ts',
  'packages/backend/src/services/data-export/export-data.service.ts',
  'packages/frontend/src/api/_api.ts',
  'packages/frontend/src/api/github-releases.ts',
  'packages/frontend/src/composable/use-support-button.ts',
  'packages/frontend/src/components/dialogs/feedback-dialog.vue',
  'packages/shared/src/const/external-urls.ts',
  'packages/frontend/public/.well-known/apple-app-site-association',
  'packages/frontend/public/.well-known/security.txt',
  'packages/frontend/public/llms.txt',
  'packages/frontend/public/llms-full.txt',
  'packages/frontend/public/skills/connect-kasana/SKILL.md',
  'packages/backend/src/scripts/generate-mcp-metadata.ts',
];

const forbiddenRuntime = /MoneyMatter|moneymatter\.app|moneymatter:\/\/|letehaha|Dmytro|donatr\.ee\/letehaha/gi;
const forbiddenPrivateFeedback = /trackAnalyticsEvent|user_feedback_submitted|posthog/gi;
const report = (file, text, regex) => {
  for (const match of text.matchAll(regex)) {
    const line = text.slice(0, match.index).split('\n').length;
    failures.push(`${file}:${line} must not expose upstream identity or send private feedback`);
  }
};
for (const file of files) {
  const source = read(file);
  report(file, source, forbiddenRuntime);
  if (file.endsWith('/feedback-dialog.vue')) report(file, source, forbiddenPrivateFeedback);
}

// Names may still appear in LICENSE, LICENSING, CLA and original-history
// references. Customer-facing translations and server errors must not
// redirect users to the original author's hosted service or support inbox.
const locales = ['packages/frontend/src/i18n/locales/chunks', 'packages/backend/src/i18n/locales'];
const walk = (folder, matches) => {
  for (const entry of fs.readdirSync(path.join(ROOT, folder), { withFileTypes: true })) {
    const child = path.posix.join(folder.replaceAll('\\', '/'), entry.name);
    if (entry.isDirectory()) walk(child, matches);
    else if (matches(child)) report(child, read(child), forbiddenRuntime);
  }
};
for (const localeDir of locales) walk(localeDir, (file) => file.endsWith('.json'));

// Retired setup paths must stay absent, but current integration source and
// translations must still meet the same public-identity contract.
walk('packages/frontend/src/pages/accounts/integrations', (file) => /\.(vue|ts)$/.test(file));
for (const file of [
  'packages/frontend/src/common/const/bank-providers.ts',
  'packages/frontend/src/api/bank-data-providers.ts',
  'packages/frontend/src/routes/index.ts',
  'packages/frontend/src/routes/constants.ts',
  'packages/frontend/src/components/common/bank-providers/bank-provider-logo.vue',
]) {
  report(file, read(file), forbiddenRuntime);
}
failures.push(...checkBankIntegrationIdentity({
  read,
  exists: (file) => fs.existsSync(path.join(ROOT, file)),
}));
// Do not ship a skill URL carrying the old project's name. The public catalog
// stays unadvertised until an operator configures a real HTTPS origin.
if (fs.existsSync(path.join(ROOT, 'packages/frontend/public/skills/connect-moneymatter/SKILL.md'))) {
  failures.push('The public agent skill must use the existing Lajur. connect-kasana path, not the upstream path');
}
// An unreferenced legacy social image is still publicly downloadable after a
// frontend build. Keep it out of the Lajur. runtime asset tree.
if (fs.existsSync(path.join(ROOT, 'packages/frontend/public/img/og-image.jpg'))) {
  failures.push('The inherited promotional image must not ship with Lajur.');
}
const appHtml = read('packages/frontend/index.html');
const manifest = JSON.parse(read('packages/frontend/public/site.webmanifest'));
if (!appHtml.includes(`name="theme-color" content="${manifest.theme_color}"`)) {
  failures.push('The frontend theme color must match Lajur. PWA branding');
}
if (!appHtml.includes('property="og:image" content="/web-app-manifest-512x512.png"')) {
  failures.push('Lajur. social previews must use the current branded artwork');
}
// The S-curve icon is generated from one canonical source. Ensure every
// inherited logo placement is updated together so former brand artwork
// cannot creep back into docs, landing, or the application's public assets.
const faviconPath = 'packages/frontend/public/favicon.svg';
const faviconBytes = fs.readFileSync(path.join(ROOT, faviconPath));
for (const asset of [
  'docs/brand/logo.svg',
  'packages/frontend/public/img/logo.svg',
]) {
  const target = path.join(ROOT, asset);
  if (!fs.existsSync(target) || !faviconBytes.equals(fs.readFileSync(target))) {
    failures.push(`${asset} differs from ${faviconPath}; regenerate icons from the canonical S-curve PNG`);
  }
}
for (const icon of manifest.icons ?? []) {
  const relativeIconPath = icon.src.startsWith('/') ? icon.src.slice(1) : icon.src;
  const assetPath = path.join(ROOT, 'packages/frontend/public', relativeIconPath);
  if (!fs.existsSync(assetPath)) failures.push(`PWA manifest icon ${icon.src} is missing`);
}
if (fs.existsSync(path.join(ROOT, 'docs/brand/generate-logo.py'))) {
  failures.push('Retired MoneyMatter logo generator must not be restored');
}
// These build boundaries are security-critical on public forks. Shipping the
// upstream marketing site or embedding Sentry credentials as ARG values can
// expose misleading content or build provenance despite green app tests.
const frontendDockerfile = read('self-hosting/frontend/Dockerfile');
if (/ARG\s+SENTRY_AUTH_TOKEN|ENV\s+SENTRY_AUTH_TOKEN/.test(frontendDockerfile)) {
  failures.push('Sentry credentials must be passed as BuildKit secrets, not Docker ARG/ENV');
}
if (/COPY\s+packages\/landing\s|COPY\s+--from=.*\/landing\/dist/.test(frontendDockerfile)) {
  failures.push('Inherited landing content must never be copied into the Lajur. production image');
}
if (!frontendDockerfile.includes('org.opencontainers.image.source="https://github.com/man612/Kasana"')) {
  failures.push('Production Docker image source label must identify the historical Kasana repository path');
}
// Require the vetted, patched NGINX stable release in production Dockerfiles.
for (const [dockerfile, expected] of [
  ['self-hosting/frontend/Dockerfile', 'FROM nginx:1.30.6-alpine AS production-stage'],
]) {
  if (!read(dockerfile).includes(expected)) failures.push(`${dockerfile} must use vetted NGINX stable 1.30.6`);
}
// Both production images must identify this independent repository in OCI
// metadata. A wrong label can misroute source and security reports.
if (
  !read('self-hosting/backend/Dockerfile').includes(
    'org.opencontainers.image.source="https://github.com/man612/Kasana"',
  )
) {
  failures.push('Backend production Docker image source label must identify the Lajur. repository');
}
// Never allow a plain docker compose up to run another product's money app.
const baseCompose = read('self-hosting/docker-compose.yml');
if (/image:\s*letehaha\/budget-tracker-(?:fe|be)/.test(baseCompose)) {
  failures.push('The base Compose file must never pull upstream finance frontend/backend images');
}
for (const image of ['kasana-build-required-frontend:local', 'kasana-build-required-backend:local']) {
  if (!baseCompose.includes(`image: ${image}`)) failures.push(`Missing fail-closed Compose placeholder: ${image}`);
}
const associatedApps = JSON.parse(read('packages/frontend/public/.well-known/apple-app-site-association'));
if (associatedApps.webcredentials?.apps?.length !== 0) {
  failures.push("Apple webcredentials may not advertise the original project's native app identifiers");
}
// Retired upstream deployment and translation tools must not return.
for (const retired of ['crowdin.yml', 'scripts/crowdin', 'docker/preview/docker-compose.preview.yml', 'packages/landing', 'packages/docs']) {
  if (fs.existsSync(path.join(ROOT, retired))) failures.push(`Retired upstream tooling: ${retired}`);
}
if (Object.keys(JSON.parse(read('package.json')).scripts).some((name) => name.startsWith('i18n:crowdin:'))) {
  failures.push('Retired Crowdin commands must not be exposed by the root package');
}
for (const locale of fs.readdirSync(path.join(ROOT, 'packages/frontend/src/i18n/locales/chunks'))) {
  const languagePath = `packages/frontend/src/i18n/locales/chunks/${locale}/settings/language.json`;
  if (fs.existsSync(path.join(ROOT, languagePath)) && /Crowdin/i.test(read(languagePath))) {
    failures.push(`${languagePath} advertises a retired translation service`);
  }
}
for (const file of [
  'packages/frontend/public/.well-known/ai-catalog.json',
  'packages/frontend/public/.well-known/mcp/server-card.json',
  'packages/frontend/public/skills/connect-kasana/SKILL.md',
  'packages/backend/src/services/mcp/server.ts',
  'packages/backend/src/services/mcp/prompts/financial-data-guide.ts',
]) {
  if (/\bKasana\b/.test(read(file).replaceAll('github.com/man612/Kasana', ''))) {
    failures.push(`${file} exposes the retired product display name`);
  }
}
if (read('scripts/regen-agent-skills-index.mjs').includes('https://moneymatter.app')) {
  failures.push('Skill index generation must not use the upstream service');
}
if (failures.length) {
  console.error(failures.join('\n'));
  console.error(`${failures.length} independent-product identity regression(s)`);
  process.exit(1);
}
console.log('Lajur. public identity and outbound destination audit OK');
