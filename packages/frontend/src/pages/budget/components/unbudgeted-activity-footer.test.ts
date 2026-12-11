import { mount } from '@vue/test-utils';
import { createI18n } from 'vue-i18n';

import UnbudgetedActivityFooter from './unbudgeted-activity-footer.vue';

it('lists both signed activity sources as absolute IDR without losing category identity or changing selection', async () => {
  const view = mount(UnbudgetedActivityFooter, {
    props: {
      entries: [
        { categoryId: 'cat-food', activity: -150000 },
        { categoryId: 'cat-transport', activity: 25000 },
      ],
      categoriesMap: {
        'cat-food': { name: 'Makan', color: '#f04' },
        'cat-transport': { name: 'Transportasi', color: '#04f' },
      },
      isNarrow: false,
      formatBaseCurrency: (amount) => `Rp ${amount}`,
    },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'id',
          messages: {
            id: {
              budgetPlans: {
                grid: { addLine: 'Tambah baris' },
                unbudgeted: { summary: '{amount}, {count} kategori' },
              },
            },
          },
        }),
      ],
    },
  });

  const generic = view.findAll('button').find((button) => button.text() === 'Tambah baris')!;
  await generic.trigger('click');
  expect(view.emitted('addLine')).toEqual([[{}]]);
  const toggle = view.get('button[aria-expanded=false]');
  expect(toggle.text()).toBe('Rp 175000, 2 kategori');
  await toggle.trigger('click');
  expect(view.text()).toContain('Makan');
  expect(view.text()).toContain('Rp 150000');
  expect(view.text()).toContain('Rp 25000');
  const row = view.findAll('button').filter((button) => button.text() === 'Tambah baris')[2]!;
  await row.trigger('click');
  expect(view.emitted('addLine')).toEqual([[{}], [{ categoryIds: ['cat-transport'] }]]);
  await view.setProps({ isNarrow: true });
  expect(view.findAll('button').filter((button) => button.text() === 'Tambah baris')).toHaveLength(2);
  view.unmount();
});
