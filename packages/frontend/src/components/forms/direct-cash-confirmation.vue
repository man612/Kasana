<script setup lang="ts">
import * as AlertDialog from '@/components/lib/ui/alert-dialog';

import type { DirectCashConfirmationDetails } from './direct-cash-submission';

defineProps<{ details: DirectCashConfirmationDetails | null }>();
const open = defineModel<boolean>('open', { required: true });
const emit = defineEmits<{ confirm: [] }>();
</script>

<template>
  <AlertDialog.AlertDialog v-model:open="open">
    <AlertDialog.AlertDialogContent>
      <AlertDialog.AlertDialogHeader>
        <AlertDialog.AlertDialogTitle>
          {{ $t('forms.directCashTransaction.confirmDialog.title') }}
        </AlertDialog.AlertDialogTitle>
        <AlertDialog.AlertDialogDescription>
          <i18n-t keypath="forms.directCashTransaction.confirmDialog.description" tag="span">
            <template #amount>
              <strong>{{ details?.amount }}</strong>
            </template>
            <template #action>
              <span>{{ details?.action }}</span>
            </template>
            <template #from>
              <strong>{{ details?.from }}</strong>
            </template>
            <template #to>
              <strong>{{ details?.to }}</strong>
            </template>
          </i18n-t>
        </AlertDialog.AlertDialogDescription>
      </AlertDialog.AlertDialogHeader>
      <AlertDialog.AlertDialogFooter>
        <AlertDialog.AlertDialogCancel>
          {{ $t('forms.directCashTransaction.confirmDialog.cancelButton') }}
        </AlertDialog.AlertDialogCancel>
        <AlertDialog.AlertDialogAction variant="default" @click="emit('confirm')">
          {{ $t('forms.directCashTransaction.confirmDialog.confirmButton') }}
        </AlertDialog.AlertDialogAction>
      </AlertDialog.AlertDialogFooter>
    </AlertDialog.AlertDialogContent>
  </AlertDialog.AlertDialog>
</template>
