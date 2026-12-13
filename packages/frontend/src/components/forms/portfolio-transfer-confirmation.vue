<script setup lang="ts">
import * as AlertDialog from '@/components/lib/ui/alert-dialog';

import type { PortfolioTransferConfirmationDetails } from './portfolio-transfer-intent';

/** Displays the caller's completed preview without deciding how or whether to submit it. */
defineProps<{ preview: PortfolioTransferConfirmationDetails | null }>();
const open = defineModel<boolean>('open', { required: true });
const emit = defineEmits<{ confirm: [] }>();
</script>

<template>
  <AlertDialog.AlertDialog v-model:open="open">
    <AlertDialog.AlertDialogContent>
      <AlertDialog.AlertDialogHeader>
        <AlertDialog.AlertDialogTitle>{{
          $t('forms.portfolioTransfer.confirmDialog.title')
        }}</AlertDialog.AlertDialogTitle>
        <AlertDialog.AlertDialogDescription>
          <i18n-t keypath="forms.portfolioTransfer.confirmDialog.description" tag="span">
            <template #amount>
              <strong>{{ preview?.amount }}</strong>
            </template>
            <template #action>
              <span>{{ preview?.action }}</span>
            </template>
            <template #from>
              <strong>{{ preview?.from }}</strong>
            </template>
            <template #to>
              <strong>{{ preview?.to }}</strong>
            </template>
          </i18n-t>
        </AlertDialog.AlertDialogDescription>
      </AlertDialog.AlertDialogHeader>
      <AlertDialog.AlertDialogFooter>
        <AlertDialog.AlertDialogCancel>{{
          $t('forms.portfolioTransfer.confirmDialog.cancelButton')
        }}</AlertDialog.AlertDialogCancel>
        <AlertDialog.AlertDialogAction variant="default" @click="emit('confirm')">
          {{ $t('forms.portfolioTransfer.confirmDialog.confirmButton') }}
        </AlertDialog.AlertDialogAction>
      </AlertDialog.AlertDialogFooter>
    </AlertDialog.AlertDialogContent>
  </AlertDialog.AlertDialog>
</template>
