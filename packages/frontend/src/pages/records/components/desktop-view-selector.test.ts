// @vitest-environment jsdom
import { mount } from '@vue/test-utils';
import { expect, it } from 'vitest';
import { createI18n } from 'vue-i18n';

import DesktopViewSelector from './desktop-view-selector.vue';

it.each([false, true])(
  'presents the desktop branches in the same order while the page owns view selection (sidebar=%s)',
  async (sidebar) => {
    const view = mount(DesktopViewSelector, {
      props: { sidebar, view: 'list' },
      global: {
        plugins: [
          createI18n({
            legacy: false,
            locale: 'en',
            messages: {
              en: { transactions: { table: { viewToggle: { list: 'List', table: 'Table' } } } },
            },
          }),
        ],
      },
    });

    const buttons = view.findAll('button');
    expect(buttons.map((b) => b.attributes('aria-label'))).toEqual(['List', 'Table']);
    expect(view.classes()).toContain(sidebar ? 'shrink-0' : 'h-10');
    const appearance = () => buttons.map((b) => b.classes());
    const listSelected = appearance();
    expect(listSelected[0]).not.toEqual(listSelected[1]);
    expect(view.emitted()).toEqual({});
    await buttons[1]!.trigger('click');
    expect(view.emitted('select')).toEqual([['table']]);
    expect(appearance()).toEqual(listSelected);

    await view.setProps({ view: 'table' });
    expect(appearance()).toEqual([...listSelected].reverse());
    await buttons[0]!.trigger('click');
    expect(view.emitted('select')).toEqual([['table'], ['list']]);
    view.unmount();
  },
);
