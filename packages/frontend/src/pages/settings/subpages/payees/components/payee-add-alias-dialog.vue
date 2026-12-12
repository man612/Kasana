<template>
  <ResponsiveDialog v-model:open="open">
    <template #title>
      <span class="text-lg font-semibold">{{ $t('payees.detail.addAliasTitle') }}</span>
    </template>
    <template #description>{{ $t('payees.detail.addAliasDescription') }}</template>
    <template #default>
      <div class="flex flex-col gap-4">
        <div class="flex flex-col gap-1.5">
          <InputField
            :model-value="input"
            :label="$t('payees.detail.addAliasInputLabel')"
            :placeholder="$t('payees.detail.addAliasPlaceholder')"
            @update:model-value="updateInput"
            @keydown.enter="emit('submit')"
          />
          <p v-if="error" class="text-destructive-text text-xs leading-snug">
            <template v-if="error.conflictingPayee">
              <i18n-t keypath="payees.detail.aliasUsedByOtherPayee" tag="span">
                <template #name>
                  <RouterLink
                    :to="{
                      name: ROUTES_NAMES.settingsPayeeDetail,
                      params: { id: error.conflictingPayee.id },
                    }"
                    class="font-medium underline underline-offset-2"
                  >
                    {{ error.conflictingPayee.name }}
                  </RouterLink>
                </template>
              </i18n-t>
            </template>
            <template v-else>
              {{ error.message }}
            </template>
          </p>
        </div>
        <div class="flex justify-end gap-2 pt-2">
          <Button variant="ghost" :disabled="pending" @click="open = false">
            {{ $t('common.actions.cancel') }}
          </Button>
          <Button variant="default" :disabled="!input.trim() || pending" @click="emit('submit')">
            {{ $t('common.actions.save') }}
          </Button>
        </div>
      </div>
    </template>
  </ResponsiveDialog>
</template>

<script setup lang="ts">
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import InputField from '@/components/fields/input-field.vue';
import { Button } from '@/components/lib/ui/button';
import { ROUTES_NAMES } from '@/routes/constants';
import type { PayeeNameConflictDetails } from '@bt/shared/types';

defineProps<{
  pending: boolean;
  error: { message?: string; conflictingPayee?: PayeeNameConflictDetails['conflictingPayee'] } | null;
}>();

const open = defineModel<boolean>('open', { required: true });
const input = defineModel<string>('input', { required: true });
const emit = defineEmits<{ submit: [] }>();

const updateInput = (value: string | number | null) => {
  // This InputField is text-only; numeric conversion is not part of an alias.
  if (typeof value === 'string') input.value = value;
};
</script>
