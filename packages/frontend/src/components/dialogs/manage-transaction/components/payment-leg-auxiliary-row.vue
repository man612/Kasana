<script setup lang="ts">
import CurrencyChip from '@/components/common/currency-chip.vue';
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import type { AccountModel } from '@bt/shared/types';
import { InfoIcon, Link2OffIcon, LinkIcon, XIcon } from '@lucide/vue';

import type { FormPaymentLeg } from '../types';
import PaymentLegRow from './payment-leg-row.vue';

defineProps<{
  leg: FormPaymentLeg;
  accounts: AccountModel[];
  accountPlaceholder: string;
  removeLabel: string;
  currencyCode?: string;
  errorMessage?: string;
  disabled?: boolean;
  rateInfo?: {
    hasMarketRate: boolean;
    conversion?: { text: string; rate: string };
    market?: string;
  };
}>();

const emit = defineEmits<{
  'update:account': [value: AccountModel | null];
  'update:amount': [value: string | number | null];
  'update:payment-amount': [value: string | number | null];
  remove: [];
}>();
</script>

<template>
  <div class="pb-2">
    <PaymentLegRow
      :account="leg.account"
      :accounts="accounts"
      :account-placeholder="accountPlaceholder"
      :amount="leg.amount"
      :currency-code="leg.currencyCode ?? currencyCode"
      :locked="leg.isLinked"
      :disabled="disabled"
      :require-account-before-amount="!leg.isLinked"
      :error-message="errorMessage"
      @update:account="emit('update:account', $event)"
      @update:amount="emit('update:amount', $event)"
    >
      <template v-if="leg.isLinked" #account-addon>
        <ResponsiveTooltip interaction="click" content-class-name="max-w-72">
          <template #content>
            <p class="mb-1 font-medium">
              {{ $t('dialogs.manageTransaction.form.paymentLegs.linkedChangesTitle') }}
            </p>
            <p>
              {{ $t('dialogs.manageTransaction.form.paymentLegs.linkedChangesTakes') }}
            </p>
            <p>
              {{ $t('dialogs.manageTransaction.form.paymentLegs.linkedChangesKeeps') }}
            </p>
            <p>
              {{ $t('dialogs.manageTransaction.form.paymentLegs.linkedChangesUnlink') }}
            </p>
          </template>
          <Button
            type="button"
            variant="ghost"
            size="icon-sm"
            class="text-primary-text hover:text-primary-text mr-1 size-6 shrink-0"
            :aria-label="$t('dialogs.manageTransaction.form.paymentLegs.linkedChangesTitle')"
          >
            <LinkIcon class="size-3.5" />
          </Button>
        </ResponsiveTooltip>
      </template>

      <template v-if="rateInfo" #converted>
        <span class="text-muted-foreground" aria-hidden="true">≈</span>
        <FormattedAmountField
          class="min-w-0 flex-1"
          :model-value="leg.paymentAmount ?? null"
          embedded
          :aria-label="
            $t('dialogs.manageTransaction.form.paymentLegs.convertedAmountLabel', {
              currency: currencyCode,
            })
          "
          :disabled="disabled"
          @update:model-value="emit('update:payment-amount', $event)"
        />
        <CurrencyChip v-if="currencyCode" class="hidden @sm:inline" :code="currencyCode" />
        <ResponsiveTooltip interaction="click" content-class-name="max-w-72">
          <template #content>
            <div class="grid gap-2">
              <div v-if="rateInfo.conversion">
                <p class="font-medium">
                  {{ $t('dialogs.manageTransaction.form.paymentLegs.rateFromAmounts') }}
                </p>
                <p class="tabular-nums">
                  {{ rateInfo.conversion!.text }}
                </p>
                <p class="tabular-nums">
                  {{ rateInfo.conversion!.rate }}
                </p>
              </div>
              <div v-if="rateInfo.market">
                <p class="font-medium">
                  {{ $t('dialogs.manageTransaction.form.paymentLegs.marketRate') }}
                </p>
                <p class="tabular-nums">
                  {{ rateInfo.market }}
                </p>
              </div>
              <p v-if="!leg.isPaymentAmountEdited" class="text-muted-foreground">
                {{ $t('dialogs.manageTransaction.form.paymentLegs.convertedHint', { currency: currencyCode }) }}
              </p>
            </div>
          </template>
          <Button
            type="button"
            variant="ghost"
            size="icon-sm"
            class="text-muted-foreground size-6 shrink-0"
            :aria-label="$t('dialogs.manageTransaction.form.paymentLegs.rateInfo')"
          >
            <InfoIcon class="size-3.5" />
          </Button>
        </ResponsiveTooltip>
      </template>

      <template #actions>
        <DesktopOnlyTooltip :content="removeLabel">
          <Button
            type="button"
            variant="soft-destructive"
            size="icon-sm"
            class="size-6"
            :disabled="disabled"
            :aria-label="removeLabel"
            @click="emit('remove')"
          >
            <Link2OffIcon v-if="leg.isLinked" class="size-3.5" />
            <XIcon v-else class="size-3.5" />
          </Button>
        </DesktopOnlyTooltip>
      </template>
    </PaymentLegRow>

    <p
      v-if="rateInfo && !rateInfo.hasMarketRate && !leg.isPaymentAmountEdited"
      class="text-muted-foreground mt-1 px-1 text-right text-xs"
    >
      {{
        $t('dialogs.manageTransaction.form.paymentLegs.noMarketRate', {
          currency: leg.currencyCode,
        })
      }}
    </p>
  </div>
</template>
