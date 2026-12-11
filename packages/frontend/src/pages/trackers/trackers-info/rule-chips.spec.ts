import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import { defineComponent } from 'vue';

import RuleChips from './rule-chips.vue';

const items = [
  { id: 'a', name: 'Alpha', color: '#112233', icon: 'star' },
  { id: 'b', name: 'Beta', color: '#223344', icon: null },
  { id: 'c', name: 'Gamma', color: '#334455', icon: 'heart' },
  { id: 'd', name: 'Delta', color: '#445566', icon: '' },
];

const CountIcon = defineComponent({ template: '<svg />' });
const TooltipStub = defineComponent({
  template: '<div><slot /><div data-test="tooltip-content"><slot name="content" /></div></div>',
});
const TagIconStub = defineComponent({
  props: ['name'],
  template: '<i :data-icon="name" />',
});

const render = (initialItems = items) =>
  mount(RuleChips, {
    props: { items: initialItems, countLabel: 'Four rules', countIcon: CountIcon },
    global: { stubs: { ResponsiveTooltip: TooltipStub, TagIcon: TagIconStub, Button: true } },
  });

describe('rule chips tooltip lists', () => {
  it('preserves desktop overflow and compact full-list order, icons and color dots', () => {
    const wrapper = render();
    try {
      const lists = wrapper.findAll('[data-test="tooltip-content"] ul');
      expect(lists).toHaveLength(2);
      expect(lists[0]!.findAll('li').map((row) => row.text())).toEqual(['Gamma', 'Delta']);
      expect(lists[1]!.findAll('li').map((row) => row.text())).toEqual(['Alpha', 'Beta', 'Gamma', 'Delta']);
      expect(lists[0]!.findAll('li').map((row) => row.html())).toEqual(
        lists[1]!
          .findAll('li')
          .slice(2)
          .map((row) => row.html()),
      );
      const rows = lists[1]!.findAll('li');
      expect(rows[0]!.get('[data-icon="star"]').classes()).toContain('shrink-0');
      expect(rows[2]!.get('[data-icon="heart"]').attributes('style')).toContain('rgb(51, 68, 85)');
      expect(rows[1]!.get('span').classes()).toContain('rounded-full');
      expect(rows[3]!.get('span').attributes('style')).toContain('rgb(68, 85, 102)');
    } finally {
      wrapper.unmount();
    }
  });

  it('updates both collections and removes overflow and empty triggers at the existing boundaries', async () => {
    const wrapper = render();
    try {
      await wrapper.setProps({ items: [items[3]!, items[0]!, items[1]!] });
      const lists = () => wrapper.findAll('[data-test="tooltip-content"] ul');
      expect(
        lists()[0]!
          .findAll('li')
          .map((row) => row.text()),
      ).toEqual(['Beta']);
      expect(
        lists()[1]!
          .findAll('li')
          .map((row) => row.text()),
      ).toEqual(['Delta', 'Alpha', 'Beta']);
      await wrapper.setProps({ items: items.slice(0, 2) });
      expect(lists()).toHaveLength(1);
      expect(
        lists()[0]!
          .findAll('li')
          .map((row) => row.text()),
      ).toEqual(['Alpha', 'Beta']);
      await wrapper.setProps({ items: [] });
      expect(lists()).toHaveLength(0);
      expect(wrapper.findAll('button-stub')).toHaveLength(0);
    } finally {
      wrapper.unmount();
    }
  });
});
