// @vitest-environment jsdom
import { mount } from '@vue/test-utils';
import { expect, it } from 'vitest';
import { createI18n } from 'vue-i18n';

import { FORM_TYPES } from '../types';
import TransactionModeHelp from './transaction-mode-help.vue';

it('renders the keyed mode help in the same note position as modes change', async () => {
  const view = mount(TransactionModeHelp, {
    props: { transactionType: FORM_TYPES.expense },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          messages: {
            en: {
              dialogs: {
                manageTransaction: {
                  typeSelector: {
                    expenseHint: 'Money out',
                    incomeHint: 'Money in',
                    transferHint: 'Between accounts',
                  },
                },
              },
            },
          },
        }),
      ],
    },
  });

  const selector = '[data-testid="transaction-mode-help"][role="note"]';
  expect(view.get(selector).text()).toBe('Money out');
  const first = view.get(selector).element;
  await view.setProps({ transactionType: FORM_TYPES.income });
  expect(view.get(selector).text()).toBe('Money in');
  expect(view.get(selector).element).not.toBe(first);
  await view.setProps({ transactionType: FORM_TYPES.transfer });
  expect(view.findAll(selector)).toHaveLength(1);
  expect(view.get(selector).text()).toBe('Between accounts');
  view.unmount();
});
