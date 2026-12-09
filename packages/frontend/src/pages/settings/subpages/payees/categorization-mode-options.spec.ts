import { CATEGORIZATION_MODE } from '@bt/shared/types';
import { describe, expect, it } from 'vitest';
import { computed } from 'vue';
import { createI18n } from 'vue-i18n';

import { buildCategorizationModeOptions } from './categorization-mode-options';

const messages = (prefix: string) => ({
  payees: {
    form: {
      categorizationMode: {
        enforce: { label: `${prefix} enforce`, hint: `${prefix} enforce hint` },
        hint: { label: `${prefix} hint`, hint: `${prefix} hint hint` },
        off: { label: `${prefix} off`, hint: `${prefix} off hint` },
      },
    },
  },
});

const expected = (prefix: string) => [
  { value: CATEGORIZATION_MODE.enforce, label: `${prefix} enforce`, hint: `${prefix} enforce hint` },
  { value: CATEGORIZATION_MODE.hint, label: `${prefix} hint`, hint: `${prefix} hint hint` },
  { value: CATEGORIZATION_MODE.off, label: `${prefix} off`, hint: `${prefix} off hint` },
];

describe('payee categorization mode options', () => {
  it('retains the enum order, exact translation keys and hint/label pairing', () => {
    const keys: string[] = [];
    const options = buildCategorizationModeOptions((key) => {
      keys.push(key);
      return key;
    });
    expect(options.map(({ value }) => value)).toEqual(['enforce', 'hint', 'off']);
    expect(keys).toEqual([
      'payees.form.categorizationMode.enforce.label',
      'payees.form.categorizationMode.enforce.hint',
      'payees.form.categorizationMode.hint.label',
      'payees.form.categorizationMode.hint.hint',
      'payees.form.categorizationMode.off.label',
      'payees.form.categorizationMode.off.hint',
    ]);
    expect(options.flatMap(({ label, hint }) => [label, hint])).toEqual(keys);
  });

  it('returns fresh option objects so callers never share selection snapshots', () => {
    const first = buildCategorizationModeOptions((key) => key);
    const second = buildCategorizationModeOptions((key) => key);
    expect(first).toEqual(second);
    expect(first).not.toBe(second);
    expect(first[0]).not.toBe(second[0]);
  });

  it('updates computed options after a global locale chunk merge and locale change', () => {
    const i18n = createI18n({ legacy: false, locale: 'en', messages: { en: messages('initial'), id: messages('id') } });
    const options = computed(() => buildCategorizationModeOptions(i18n.global.t));
    expect(options.value).toEqual(expected('initial'));
    const selected = options.value[1]!;
    i18n.global.mergeLocaleMessage('en', messages('loaded'));
    expect(options.value).toEqual(expected('loaded'));
    expect(options.value.find(({ value }) => value === selected.value)?.hint).toBe('loaded hint hint');
    expect(selected.hint).toBe('initial hint hint');
    i18n.global.locale.value = 'id';
    expect(options.value).toEqual(expected('id'));
  });
});
