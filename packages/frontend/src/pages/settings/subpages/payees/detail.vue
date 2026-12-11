<template>
  <div class="@container/detail space-y-4">
    <Card class="overflow-hidden">
      <PayeeDetailSummary
        :payee="payeeData"
        :locale="locale"
        :base-currency-code="baseCurrency?.currencyCode"
        :top-category-name="topCategoryName"
        @rename="openRename"
        @merge="openMerge"
        @delete="openDelete"
        @delete-and-ignore="openDeleteAndIgnore"
        @update-logo="logoPickerOpen = true"
        @view-transactions="openTransactionsDialog"
      />

      <div v-if="payeeData" class="border-border mt-6 border-t px-5 pt-5 pb-5 sm:px-6 sm:pt-6 sm:pb-6">
        <h3 class="mb-4 text-sm font-semibold">
          {{ $t('payees.detail.categorizationSection') }}
        </h3>
        <div class="grid gap-5 @[650px]/detail:grid-cols-2 @[650px]/detail:gap-6">
          <div class="flex flex-col gap-1.5">
            <label class="text-foreground text-sm font-medium">
              {{ $t('payees.columns.defaultCategory') }}
            </label>
            <CategorySelectField
              v-model="defaultCategoryProxy"
              :values="formattedCategories"
              label-key="name"
              :placeholder="$t('payees.detail.defaultCategoryPlaceholder')"
            />
          </div>
          <div class="flex flex-col gap-1.5">
            <div class="flex items-center gap-1.5">
              <label class="text-foreground text-sm font-medium">
                {{ $t('payees.form.categorizationMode.label') }}
              </label>
              <HintIcon :content="$t('payees.form.categorizationMode.fullExplanation')" />
            </div>
            <SelectField
              v-model="categorizationModeProxy"
              :values="categorizationModeOptions"
              label-key="label"
              value-key="value"
            />
            <p class="text-muted-foreground text-[13px] leading-snug">
              {{ categorizationModeProxy.hint }}
            </p>
          </div>

          <div class="flex flex-col gap-1.5">
            <label class="text-foreground text-sm font-medium">
              {{ $t('payees.detail.defaultTagsLabel') }}
            </label>
            <TagSelectField v-model="defaultTagsProxy" :placeholder="$t('payees.detail.defaultTagsPlaceholder')" />
            <p class="text-muted-foreground text-[13px] leading-snug">
              {{ $t('payees.detail.defaultTagsHint') }}
            </p>
            <div v-if="canApplyTagsToExisting" class="mt-1">
              <Button
                variant="outline"
                size="sm"
                :disabled="applyTagsMut.isPending.value"
                @click="handleApplyTagsToExisting"
              >
                {{ $t('payees.detail.applyTagsToExisting') }}
              </Button>
            </div>
          </div>

          <PayeeDefaultLocationField :payee-id="payeeData.id" :default-location="payeeData.defaultLocation" />
        </div>
      </div>
    </Card>

    <PayeeDetailAliases
      :is-loaded="!!payeeData"
      :aliases="payeeData?.aliases"
      @add="openAddAlias"
      @delete-alias="confirmDeleteAlias"
    />

    <PayeeLogoPicker
      v-if="payeeData"
      v-model:open="logoPickerOpen"
      :payee-id="payeeData.id"
      :payee-name="payeeData.name"
      :current-domain="payeeData.logoDomain ?? null"
      :current-initials="payeeData.logoInitials ?? null"
      :current-color="payeeData.logoColor ?? null"
    />

    <PayeeFormDialog v-model:open="renameOpen" :payee="payeeData ?? null" @saved="refetch()" />

    <ResponsiveAlertDialog
      v-model:open="deleteOpen"
      :confirm-label="$t('common.actions.delete')"
      confirm-variant="destructive"
      @confirm="handleDelete"
    >
      <template #title>{{ $t('payees.detail.deletePayeeTitle') }}</template>
      <template #description>{{ $t('payees.detail.deletePayeeDescription') }}</template>
    </ResponsiveAlertDialog>

    <ResponsiveAlertDialog
      v-model:open="deleteAndIgnoreOpen"
      :confirm-label="$t('payees.actions.deleteAndIgnore')"
      confirm-variant="destructive"
      @confirm="handleDeleteAndIgnore"
    >
      <template #title>{{ $t('payees.detail.deleteAndIgnoreTitle') }}</template>
      <template #description>{{ $t('payees.detail.deleteAndIgnoreDescription') }}</template>
    </ResponsiveAlertDialog>

    <PayeeTransactionsDialog
      v-model:open="transactionsDialogOpen"
      :payee-id="payeeData?.id ?? null"
      :payee-name="payeeData?.name ?? null"
    />

    <ResponsiveDialog v-model:open="addAliasOpen">
      <template #title>
        <span class="text-lg font-semibold">{{ $t('payees.detail.addAliasTitle') }}</span>
      </template>
      <template #description>{{ $t('payees.detail.addAliasDescription') }}</template>
      <template #default>
        <div class="flex flex-col gap-4">
          <div class="flex flex-col gap-1.5">
            <InputField
              v-model="aliasInput"
              :label="$t('payees.detail.addAliasInputLabel')"
              :placeholder="$t('payees.detail.addAliasPlaceholder')"
              @update:model-value="aliasError = null"
              @keydown.enter="handleAddAlias"
            />
            <p v-if="aliasError" class="text-destructive-text text-xs leading-snug">
              <template v-if="aliasError.conflictingPayee">
                <i18n-t keypath="payees.detail.aliasUsedByOtherPayee" tag="span">
                  <template #name>
                    <RouterLink
                      :to="{
                        name: ROUTES_NAMES.settingsPayeeDetail,
                        params: { id: aliasError.conflictingPayee.id },
                      }"
                      class="font-medium underline underline-offset-2"
                    >
                      {{ aliasError.conflictingPayee.name }}
                    </RouterLink>
                  </template>
                </i18n-t>
              </template>
              <template v-else>
                {{ aliasError.message }}
              </template>
            </p>
          </div>
          <div class="flex justify-end gap-2 pt-2">
            <Button variant="ghost" :disabled="createAliasMut.isPending.value" @click="addAliasOpen = false">
              {{ $t('common.actions.cancel') }}
            </Button>
            <Button
              variant="default"
              :disabled="!aliasInput.trim() || createAliasMut.isPending.value"
              @click="handleAddAlias"
            >
              {{ $t('common.actions.save') }}
            </Button>
          </div>
        </div>
      </template>
    </ResponsiveDialog>

    <ResponsiveDialog v-model:open="mergeOpen">
      <template #default>
        <div class="flex flex-col gap-4 p-4">
          <h3 class="text-lg font-semibold">{{ $t('payees.detail.mergeTitle') }}</h3>
          <p class="text-muted-foreground text-sm">{{ $t('payees.detail.mergeDescription') }}</p>
          <PayeeSelectField v-model="mergeTargetId" :label="$t('payees.actions.merge')" :exclude-id="payeeData?.id" />
          <div class="flex justify-end gap-2 pt-2">
            <Button variant="ghost" @click="mergeOpen = false">{{ $t('common.actions.cancel') }}</Button>
            <Button variant="default" :disabled="!mergeTargetId" @click="handleMerge">
              {{ $t('payees.detail.confirmMerge') }}
            </Button>
          </div>
        </div>
      </template>
    </ResponsiveDialog>
  </div>
</template>

<script setup lang="ts">
import HintIcon from '@/components/common/hint-icon.vue';
import {
  useApplyPayeeTagsToExisting,
  useCreatePayeeAlias,
  useDeletePayee,
  useDeletePayeeAlias,
  useDeletePayeeAndIgnore,
  useMergePayees,
  usePayee,
  useUpdatePayee,
} from '@/composable/data-queries/payees';
import { useBaseCurrency } from '@/composable/data-queries/currencies';
import { useNotificationCenter } from '@/components/notification-center';
import { useCategoriesStore } from '@/stores/categories/categories';
import { useTagsStore } from '@/stores/tags';
import { findFormattedCategoryById } from '@/stores/categories/helpers';
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import CategorySelectField from '@/components/fields/category-select-field.vue';
import InputField from '@/components/fields/input-field.vue';
import PayeeSelectField from '@/components/fields/payee-select-field.vue';
import SelectField from '@/components/fields/select-field.vue';
import TagSelectField from '@/components/fields/tag-select-field.vue';
import { Button } from '@/components/lib/ui/button';
import { Card } from '@/components/lib/ui/card';
import { captureException } from '@/lib/sentry';
import { ROUTES_NAMES } from '@/routes/constants';
import { API_ERROR_CODES, CATEGORIZATION_MODE, type PayeeNameConflictDetails } from '@bt/shared/types';
import { ApiErrorResponseError, getPayeeNameConflict, isApiErrorWithCode } from '@/js/errors';
import { storeToRefs } from 'pinia';
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';

import PayeeDefaultLocationField from './components/payee-default-location-field.vue';
import PayeeDetailAliases from './components/payee-detail-aliases.vue';
import PayeeDetailSummary from './components/payee-detail-summary.vue';
import PayeeFormDialog from './components/payee-form-dialog.vue';
import PayeeLogoPicker from './components/payee-logo-picker.vue';
import PayeeTransactionsDialog from './components/payee-transactions-dialog.vue';
import { buildCategorizationModeOptions, type CategorizationModeOption } from './categorization-mode-options';

defineOptions({ name: 'settings-payee-detail' });

const route = useRoute();
const router = useRouter();
const { t, locale } = useI18n();
const { addSuccessNotification, addErrorNotification } = useNotificationCenter();

const payeeId = computed(() => String(route.params.id));

const { data: payeeData, refetch } = usePayee({ id: payeeId });

const { formattedCategories, categoriesMap } = storeToRefs(useCategoriesStore());

// TagSelectField renders pills from the tags store – make sure it's populated
// when the user lands on this page directly.
useTagsStore().loadTags();

const topCategoryName = computed(() => {
  const id = payeeData.value?.stats?.topCategoryId;
  return id ? (categoriesMap.value?.[id]?.name ?? '') : '';
});

const updateMut = useUpdatePayee();
const defaultCategoryProxy = computed({
  get: () =>
    payeeData.value?.defaultCategoryId
      ? findFormattedCategoryById(formattedCategories.value, payeeData.value.defaultCategoryId)
      : null,
  set: async (value) => {
    if (!payeeData.value) return;
    try {
      await updateMut.mutateAsync({
        id: payeeData.value.id,
        payload: { defaultCategoryId: value?.id ?? null },
      });
      addSuccessNotification(t('payees.toasts.updated'));
    } catch {
      addErrorNotification(t('payees.errors.generic'));
    }
  },
});

const categorizationModeOptions = computed(() => buildCategorizationModeOptions(t));

const categorizationModeProxy = computed<CategorizationModeOption>({
  get: () => {
    const current = payeeData.value?.categorizationMode ?? CATEGORIZATION_MODE.enforce;
    return categorizationModeOptions.value.find((opt) => opt.value === current) ?? categorizationModeOptions.value[0]!;
  },
  set: async (value) => {
    if (!payeeData.value || value.value === payeeData.value.categorizationMode) return;
    try {
      await updateMut.mutateAsync({
        id: payeeData.value.id,
        payload: { categorizationMode: value.value },
      });
      addSuccessNotification(t('payees.toasts.updated'));
    } catch {
      addErrorNotification(t('payees.errors.generic'));
    }
  },
});

const defaultTagsProxy = computed<string[]>({
  get: () => payeeData.value?.defaultTagIds ?? [],
  set: async (value) => {
    if (!payeeData.value) return;
    try {
      await updateMut.mutateAsync({
        id: payeeData.value.id,
        payload: { defaultTagIds: value },
      });
      addSuccessNotification(t('payees.toasts.updated'));
    } catch (error) {
      // The backend rejects with a specific message (e.g. tag not owned by
      // the user) – surface it instead of the generic fallback. The query
      // invalidation snaps the field back to the saved set.
      if (error instanceof ApiErrorResponseError) {
        addErrorNotification(error.data.message ?? t('payees.errors.generic'));
        return;
      }
      captureException({ error, context: { flow: 'updatePayeeDefaultTags' } });
      addErrorNotification(t('payees.errors.generic'));
    }
  },
});

const canApplyTagsToExisting = computed(
  () => (payeeData.value?.defaultTagIds?.length ?? 0) > 0 && (payeeData.value?.stats?.transactionCount ?? 0) > 0,
);

const applyTagsMut = useApplyPayeeTagsToExisting();
async function handleApplyTagsToExisting() {
  if (!payeeData.value) return;
  try {
    const { updatedTransactionsCount } = await applyTagsMut.mutateAsync({ id: payeeData.value.id });
    addSuccessNotification(t('payees.toasts.tagsAppliedToExisting', { count: updatedTransactionsCount }));
  } catch (error) {
    if (error instanceof ApiErrorResponseError) {
      addErrorNotification(error.data.message ?? t('payees.errors.generic'));
      return;
    }
    captureException({ error, context: { flow: 'applyPayeeTagsToExisting' } });
    addErrorNotification(t('payees.errors.generic'));
  }
}

const { data: baseCurrency } = useBaseCurrency();

const logoPickerOpen = ref(false);

const renameOpen = ref(false);
const openRename = () => (renameOpen.value = true);

const mergeOpen = ref(false);
const mergeTargetId = ref<string | null>(null);
const openMerge = () => {
  mergeTargetId.value = null;
  mergeOpen.value = true;
};
const mergeMut = useMergePayees();
async function handleMerge() {
  if (!payeeData.value || !mergeTargetId.value) return;
  try {
    await mergeMut.mutateAsync({
      sourceId: payeeData.value.id,
      targetPayeeId: mergeTargetId.value,
    });
    addSuccessNotification(t('payees.toasts.merged'));
    router.push({ name: ROUTES_NAMES.settingsPayees });
  } catch {
    addErrorNotification(t('payees.errors.generic'));
  }
}

const deleteOpen = ref(false);
const openDelete = () => (deleteOpen.value = true);
const deleteMut = useDeletePayee();
async function handleDelete() {
  if (!payeeData.value) return;
  try {
    await deleteMut.mutateAsync({ id: payeeData.value.id });
    addSuccessNotification(t('payees.toasts.deleted'));
    router.push({ name: ROUTES_NAMES.settingsPayees });
  } catch {
    addErrorNotification(t('payees.errors.generic'));
  }
}

const deleteAndIgnoreOpen = ref(false);
const openDeleteAndIgnore = () => (deleteAndIgnoreOpen.value = true);

const transactionsDialogOpen = ref(false);
const openTransactionsDialog = (event?: MouseEvent) => {
  // The mobile drawer sets `aria-hidden` on `#app` once it opens. If this
  // trigger still owns focus, that hides a focused descendant from AT and the
  // browser warns. Blur first so the drawer's focus trap takes over cleanly.
  if (event?.currentTarget instanceof HTMLElement) {
    event.currentTarget.blur();
  }
  if (payeeData.value?.stats && payeeData.value.stats.transactionCount > 0) {
    transactionsDialogOpen.value = true;
  }
};
const deleteAndIgnoreMut = useDeletePayeeAndIgnore();
async function handleDeleteAndIgnore() {
  if (!payeeData.value) return;
  try {
    await deleteAndIgnoreMut.mutateAsync({ id: payeeData.value.id });
    addSuccessNotification(t('payees.toasts.deletedAndIgnored'));
    router.push({ name: ROUTES_NAMES.settingsPayees });
  } catch {
    addErrorNotification(t('payees.errors.generic'));
  }
}

interface AliasError {
  message?: string;
  conflictingPayee?: PayeeNameConflictDetails['conflictingPayee'];
}

const addAliasOpen = ref(false);
const aliasInput = ref('');
const aliasError = ref<AliasError | null>(null);
const openAddAlias = () => {
  aliasInput.value = '';
  aliasError.value = null;
  addAliasOpen.value = true;
};

const createAliasMut = useCreatePayeeAlias();
async function handleAddAlias() {
  if (!payeeData.value) return;
  const rawName = aliasInput.value.trim();
  if (!rawName || createAliasMut.isPending.value) return;
  aliasError.value = null;
  try {
    await createAliasMut.mutateAsync({ payeeId: payeeData.value.id, rawName });
    addSuccessNotification(t('payees.toasts.aliasAdded'));
    addAliasOpen.value = false;
  } catch (error) {
    // Cross-payee collisions carry the other Payee in `details` so the UI
    // can render a link instead of a name string. Same-payee duplicates
    // don't include `details` – fall back to the message the server sent.
    const conflicting = getPayeeNameConflict(error);
    if (conflicting) {
      aliasError.value = { conflictingPayee: conflicting };
      return;
    }
    if (isApiErrorWithCode(error, API_ERROR_CODES.conflict)) {
      aliasError.value = { message: error.data.message ?? t('payees.detail.aliasDuplicate') };
      return;
    }
    if (error instanceof ApiErrorResponseError) {
      aliasError.value = { message: error.data.message ?? t('payees.errors.generic') };
      return;
    }
    // Non-API failure (network layer, client-side bug) – report it so the
    // generic toast isn't the only trace.
    captureException({ error, context: { flow: 'createPayeeAlias' } });
    addErrorNotification(t('payees.errors.generic'));
  }
}

const deleteAliasMut = useDeletePayeeAlias();
async function confirmDeleteAlias(aliasId: string) {
  if (!payeeData.value) return;
  try {
    await deleteAliasMut.mutateAsync({ payeeId: payeeData.value.id, aliasId });
    addSuccessNotification(t('payees.toasts.aliasDeleted'));
  } catch (error) {
    // The button is disabled for the canonical-name alias under normal
    // conditions, but the backend validation still fires on race or stale UI
    // state. Surface the specific reason instead of a generic message.
    if (isApiErrorWithCode(error, API_ERROR_CODES.validationError)) {
      addErrorNotification(t('payees.detail.cannotDeleteCanonicalAlias'));
    } else {
      addErrorNotification(t('payees.errors.generic'));
    }
  }
}
</script>
