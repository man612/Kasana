import assert from 'node:assert/strict';
import { test } from 'node:test';
import { inventory, referencedFamily } from './audit-ui-references.mjs';

const src = 'packages/frontend/src/';
const ui = `${src}components/lib/ui/`;

test('resolves alias, relative, absolute src and direct file paths', () => {
  assert.equal(referencedFamily(`${src}page.vue`, '@/components/lib/ui/button'), 'button');
  assert.equal(referencedFamily(`${ui}card/Card.vue`, '../button/Button.vue'), 'button');
  assert.equal(referencedFamily(`${src}page.vue`, '/src/components/lib/ui/button/index.ts'), 'button');
  assert.equal(referencedFamily(`${src}page.vue`, `${ui}button/Button.vue`), 'button');
  assert.equal(referencedFamily(`${src}page.vue`, './not-ui/button'), null);
});

test('counts distinct external consumers, excludes family internals, preserves test and dynamic hints', () => {
  const files = new Map([
    [`${ui}button/Button.vue`, '<template />'],
    [`${ui}button/index.ts`, "export { default as Button } from './Button.vue'"],
    [`${ui}card/Card.vue`, "import Button from '../button/Button.vue'"],
    [`${ui}combobox/Combobox.vue`, '<template />'],
    [`${src}page.vue`, "import { Button } from '@/components/lib/ui/button';\nconst p = '@/components/lib/ui/button';"],
    [`${src}page.spec.ts`, "import Button from '@/components/lib/ui/button/Button.vue'"],
    [`${src}dynamic.ts`, "const modules = import.meta.glob('./components/**/*.vue')"],
    ['packages/frontend/e2e/browser.ts', "const path = '@/components/lib/ui/combobox'"],
  ]);
  const result = inventory([...files.keys()], (file) => files.get(file));
  assert.equal(result.vueFiles, 4);
  assert.deepEqual(result.families.find((row) => row.family === 'button'), {
    family: 'button', vueFiles: 1,
    sourcePaths: [`${ui}card/Card.vue`, `${src}page.vue`],
    otherPaths: [`${src}page.spec.ts`],
  });
  assert.deepEqual(result.families.find((row) => row.family === 'combobox').otherPaths, ['packages/frontend/e2e/browser.ts']);
  assert.deepEqual(result.dynamicReview, [`${src}dynamic.ts`]);
});
