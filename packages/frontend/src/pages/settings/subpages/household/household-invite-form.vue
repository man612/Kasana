<script lang="ts">
import type { SharePermission, TransactionsWriteScope } from '@bt/shared/types';

export interface PermissionOption {
  label: string;
  value: SharePermission;
}
export interface WriteScopeOption {
  label: string;
  value: TransactionsWriteScope;
}
</script>

<script setup lang="ts">
import InputField from '@/components/fields/input-field.vue';
import SelectField from '@/components/fields/select-field.vue';
import { Button } from '@/components/lib/ui/button';
import { MailIcon } from '@lucide/vue';

defineProps<{
  permissionOptions: PermissionOption[];
  writeScopeOptions: WriteScopeOption[];
  showsWriteScope: boolean;
  submitDisabled: boolean;
}>();

const email = defineModel<string>('email', { required: true });
const permission = defineModel<PermissionOption>('permission', { required: true });
const writeScope = defineModel<WriteScopeOption>('writeScope', { required: true });
const emit = defineEmits<{ submit: [] }>();
</script>

<template>
  <form class="mb-6 grid gap-3 @sm/household:grid-cols-[1fr_auto_auto]" @submit.prevent="emit('submit')">
    <InputField
      v-model="email"
      type="email"
      :placeholder="$t('pages.household.invite.emailPlaceholder')"
      :label="$t('pages.household.invite.emailLabel')"
    />
    <SelectField
      v-model="permission"
      :values="permissionOptions"
      :label="$t('pages.household.invite.permissionLabel')"
      label-key="label"
      value-key="value"
    />
    <SelectField
      v-if="showsWriteScope"
      v-model="writeScope"
      :values="writeScopeOptions"
      :label="$t('pages.household.invite.writeScopeLabel')"
      label-key="label"
      value-key="value"
    />
    <Button type="submit" :disabled="submitDisabled" class="@sm/household:col-span-3">
      <MailIcon class="mr-2 size-4" />
      {{ $t('pages.household.invite.submit') }}
    </Button>
  </form>
</template>
