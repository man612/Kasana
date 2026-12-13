import type { AutomationAction, AutomationConditions, TransactionAutomationModel } from '@bt/shared/types';
import { computed, reactive, ref, watch, type Ref } from 'vue';

import { trimKeywords } from './components/automation-validation';
import { ACTION_DEFAULTS, type AutomationActionDraft, CONDITION_REGISTRY } from './components/condition-registry';

export const finalizeAutomationActions = ({ actions }: { actions: AutomationActionDraft[] }): AutomationAction[] =>
  actions.map((action): AutomationAction => {
    if (action.type === 'set_category') return { ...action, categoryId: action.categoryId! };
    if (action.type === 'set_payee') return { ...action, payeeId: action.payeeId! };
    return action;
  });

/** Owns the editable rule, one-time hydration and the canonical fields used by save and dirty detection. */
export function useAutomationEditorDraft({
  isCreate,
  isFetched,
  automation,
}: {
  isCreate: Readonly<Ref<boolean>>;
  isFetched: Readonly<Ref<boolean>>;
  automation: Readonly<Ref<TransactionAutomationModel | null>>;
}) {
  const form = reactive({
    name: '',
    isEnabled: true,
    conditions: { match: 'all', items: [CONDITION_REGISTRY.note.defaultValue()] } as AutomationConditions,
    actions: [ACTION_DEFAULTS.set_category()] as AutomationActionDraft[],
  });

  const clone = <T>(value: T): T => JSON.parse(JSON.stringify(value));

  const normalizedConditions = computed<AutomationConditions>(() => ({
    match: form.conditions.items.length === 1 ? 'all' : form.conditions.match,
    items: form.conditions.items.map((item) =>
      item.field === 'note' || item.field === 'merchant'
        ? { ...item, value: trimKeywords({ value: item.value }) }
        : item,
    ),
  }));

  const normalizedDraft = () => ({
    name: form.name.trim(),
    isEnabled: form.isEnabled,
    conditions: normalizedConditions.value,
    actions: form.actions,
  });
  const serializeDraft = () => JSON.stringify(normalizedDraft());
  const snapshot = ref('');
  const isLoaded = ref(false);
  const markClean = () => {
    snapshot.value = serializeDraft();
  };

  watch(
    [isFetched, automation],
    () => {
      if (isLoaded.value) return;
      const rule = automation.value;
      if (!isCreate.value) {
        if (!rule) return;
        form.name = rule.name;
        form.isEnabled = rule.isEnabled;
        form.conditions = clone(rule.conditions);
        form.actions = clone(rule.actions);
      }
      markClean();
      isLoaded.value = true;
    },
    { immediate: true },
  );

  const isDirty = computed(() => isLoaded.value && serializeDraft() !== snapshot.value);

  /** Call after editor validation has confirmed all action references. */
  const buildSavePayload = () => {
    const draft = normalizedDraft();
    return { ...draft, actions: finalizeAutomationActions({ actions: draft.actions }) };
  };

  return { form, normalizedConditions, isDirty, buildSavePayload, markClean };
}
