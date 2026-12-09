import type { OnboardingCategory, OnboardingTask } from '@/stores/onboarding';
import { mount } from '@vue/test-utils';
import { describe, expect, it, vi } from 'vitest';
import { ref } from 'vue';

import QuickStartCategoryList from './quick-start-category-list.vue';
import QuickStartCategory from './quick-start-category.vue';

const { toggleCategory, isTaskCompleted } = vi.hoisted(() => ({
  toggleCategory: vi.fn(),
  isTaskCompleted: vi.fn((id: string) => id === 'done'),
}));
const task: OnboardingTask = { id: 'done', title: 'Synthetic task', route: 'synthetic' };
const categories = ref<OnboardingCategory[]>([
  { id: 'first', title: 'First', icon: 'rocket', tasks: [task] },
  { id: 'second', title: 'Second', icon: 'folder', tasks: [] },
]);
const expanded = ref('first');
vi.mock('@/stores/onboarding', () => ({
  useOnboardingStore: () => ({
    categories,
    toggleCategory,
    isTaskCompleted,
    isCategoryExpanded: (id: string) => expanded.value === id,
    getCategoryProgress: (id: string) => ({ completed: id === 'first' ? 1 : 0, total: id === 'first' ? 1 : 0 }),
  }),
}));

describe('quick start shared category list', () => {
  it('renders store ordering, expansion and progress and forwards the exact task', async () => {
    const wrapper = mount(QuickStartCategoryList, { global: { stubs: { QuickStartCategory: true } } });
    try {
      const rows = () => wrapper.findAllComponents(QuickStartCategory);
      expect(rows().map((row) => row.props('category').id)).toEqual(['first', 'second']);
      expect(rows().map((row) => row.props('isExpanded'))).toEqual([true, false]);
      expect(rows().map((row) => row.props('completedCount'))).toEqual([1, 0]);
      expect(rows()[0]!.props('isTaskCompleted')('done')).toBe(true);
      rows()[1]!.vm.$emit('toggle');
      expect(toggleCategory).toHaveBeenCalledExactlyOnceWith('second');
      rows()[0]!.vm.$emit('taskClick', task);
      expect(wrapper.emitted('taskClick')).toEqual([[task]]);
      expanded.value = 'second';
      await wrapper.vm.$nextTick();
      expect(rows().map((row) => row.props('isExpanded'))).toEqual([false, true]);
    } finally {
      wrapper.unmount();
    }
  });
});
