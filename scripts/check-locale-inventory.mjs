#!/usr/bin/env node
// Keep the translation inventory aligned with the shared supported-locale contract.
import assert from 'node:assert/strict';
import { existsSync, readdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { SUPPORTED_LOCALES } from '../packages/shared/src/i18n/locales.ts';

const supported = Object.values(SUPPORTED_LOCALES).sort();
const frontend = new URL('../packages/frontend/src/i18n/locales/chunks/', import.meta.url);
const backend = new URL('../packages/backend/src/i18n/locales/', import.meta.url);
const directories = readdirSync(frontend, { withFileTypes: true })
  .filter((entry) => entry.isDirectory())
  .map((entry) => entry.name)
  .sort();
const backendFiles = readdirSync(backend, { withFileTypes: true })
  .filter((entry) => entry.isFile() && entry.name.endsWith('.json') && !entry.name.endsWith('.missing.json'))
  .map((entry) => entry.name.slice(0, -5))
  .sort();

assert.deepEqual(directories, supported, 'Frontend locale directories must match shared supported locales');
assert.deepEqual(backendFiles, supported, 'Backend locale files must match shared supported locales');
for (const locale of supported) {
  assert.ok(existsSync(new URL(locale + '/common.json', frontend)), 'Missing common chunk for ' + locale);
}
console.log('PASS: ' + supported.length + ' supported locales in frontend and backend');
