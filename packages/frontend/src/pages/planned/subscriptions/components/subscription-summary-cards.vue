<script setup lang="ts">
import type { SubscriptionDetail } from '@/api/subscriptions';
import BrandLogo from '@/components/common/brand-logo.vue';
import { toEntityLogoDisplayProps } from '@/components/common/logo-selection';
import { getCurrencyIcon } from '@/js/helpers/currencyImage';
import type { PayeeLookupItem, TagModel } from '@bt/shared/types';
import { format, parseISO } from 'date-fns';
import { useI18n } from 'vue-i18n';

import { AUTOMATION_MODES, type AutomationMode } from '../automation-editor-state';
import { formatFrequency, getTransactionTypeStyles } from '../utils';
import SubscriptionEditorTrigger from './subscription-editor-trigger.vue';

// Each card is a read-only digest of the slice its editor owns.
import type { SubscriptionSummaryEditor } from '../use-subscription-summary-editors';

defineProps<{
  subscription: Pick<
    SubscriptionDetail,
    | 'transactionType'
    | 'expectedCurrencyCode'
    | 'frequency'
    | 'nextExpectedDate'
    | 'endDate'
    | 'notifyEmail'
    | 'matchingRules'
    | 'account'
    | 'category'
    | 'payeeId'
    | 'tagIds'
    | 'notes'
  >;
  kindLabelKey: string;
  formattedAmount: string | null;
  currencyFlagFailed: boolean;
  remindersSummary: string | null;
  automationMode: AutomationMode;
  automationModeLabelKey: string;
  resolvedPayee: PayeeLookupItem | null;
  hasResolvedTags: boolean;
  visibleTags: readonly Pick<TagModel, 'id' | 'name' | 'color'>[];
  hiddenTagsCount: number;
}>();

const emit = defineEmits<{
  edit: [section: SubscriptionSummaryEditor, trigger: HTMLButtonElement];
  'currency-flag-error': [];
}>();
const { t } = useI18n();
</script>

<template>
  <div class="@container mb-6">
    <div class="grid grid-cols-1 gap-4 @2xl:grid-cols-2">
      <div class="bg-card rounded-lg border p-4">
        <div class="mb-2 flex items-center justify-between gap-2">
          <p class="text-muted-foreground text-xs font-medium uppercase">
            {{ $t('planned.subscriptions.editors.basics.title') }}
          </p>
          <SubscriptionEditorTrigger
            :label="$t('planned.subscriptions.editors.basics.edit')"
            @activate="emit('edit', 'basics', $event)"
          />
        </div>
        <dl class="grid gap-1.5 text-sm">
          <div class="flex items-baseline justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.amount') }}</dt>
            <dd class="text-right font-medium" :class="getTransactionTypeStyles(subscription.transactionType, '')">
              {{ formattedAmount ?? '–' }}
            </dd>
          </div>
          <div class="flex items-baseline justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.form.typeLabel') }}</dt>
            <dd class="text-right font-medium">{{ $t(kindLabelKey) }}</dd>
          </div>
          <div class="flex items-center justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.form.currencyLabel') }}</dt>
            <dd class="flex items-center gap-1.5 text-right font-medium">
              <template v-if="subscription.expectedCurrencyCode">
                <img
                  v-if="!currencyFlagFailed"
                  :src="getCurrencyIcon(subscription.expectedCurrencyCode)"
                  :alt="subscription.expectedCurrencyCode"
                  class="size-3.5 shrink-0 rounded-[2px]"
                  loading="lazy"
                  @error="emit('currency-flag-error')"
                />
                {{ subscription.expectedCurrencyCode }}
              </template>
              <template v-else>–</template>
            </dd>
          </div>
        </dl>
      </div>

      <div class="bg-card rounded-lg border p-4">
        <div class="mb-2 flex items-center justify-between gap-2">
          <p class="text-muted-foreground text-xs font-medium uppercase">
            {{ $t('planned.subscriptions.editors.schedule.title') }}
          </p>
          <SubscriptionEditorTrigger
            :label="$t('planned.subscriptions.editors.schedule.edit')"
            @activate="emit('edit', 'schedule', $event)"
          />
        </div>
        <dl class="grid gap-1.5 text-sm">
          <div class="flex items-baseline justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.frequencyLabel') }}</dt>
            <dd class="text-right font-medium">{{ formatFrequency({ frequency: subscription.frequency, t }) }}</dd>
          </div>
          <div class="flex items-baseline justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.nextExpected') }}</dt>
            <dd class="text-right font-medium">
              {{ subscription.nextExpectedDate ? format(parseISO(subscription.nextExpectedDate), 'MMM d, yyyy') : '–' }}
            </dd>
          </div>
          <div v-if="subscription.endDate" class="flex items-baseline justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.form.endDateLabel') }}</dt>
            <dd class="text-right font-medium">{{ format(parseISO(subscription.endDate), 'MMM d, yyyy') }}</dd>
          </div>
          <div class="flex items-baseline justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.form.remindBeforeLabel') }}</dt>
            <dd class="text-right font-medium">{{ remindersSummary ?? '–' }}</dd>
          </div>
          <div class="flex items-baseline justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.form.notifyEmailLabel') }}</dt>
            <dd class="text-right font-medium">
              {{
                subscription.notifyEmail
                  ? $t('planned.subscriptions.editors.schedule.emailOn')
                  : $t('planned.subscriptions.editors.schedule.emailOff')
              }}
            </dd>
          </div>
        </dl>
      </div>

      <div class="bg-card rounded-lg border p-4">
        <div class="mb-2 flex items-center justify-between gap-2">
          <p class="text-muted-foreground text-xs font-medium uppercase">
            {{ $t('planned.subscriptions.editors.automation.title') }}
          </p>
          <SubscriptionEditorTrigger
            :label="$t('planned.subscriptions.editors.automation.edit')"
            @activate="emit('edit', 'automation', $event)"
          />
        </div>
        <p class="text-sm font-medium">{{ $t(automationModeLabelKey) }}</p>
        <p class="text-muted-foreground mt-0.5 text-sm">
          <template v-if="automationMode === AUTOMATION_MODES.match">
            {{ $t('planned.subscriptions.form.rulesCount', { count: subscription.matchingRules.rules.length }) }}
          </template>
          <template v-else-if="automationMode === AUTOMATION_MODES.record">
            {{
              subscription.account
                ? $t('planned.subscriptions.editors.automation.summaryRecord', { account: subscription.account.name })
                : $t('planned.subscriptions.editors.automation.summaryRecordNoAccount')
            }}
          </template>
          <template v-else>
            {{ $t('planned.subscriptions.editors.automation.summaryManual') }}
          </template>
        </p>
        <p v-if="subscription.account" class="text-muted-foreground mt-1.5 text-sm">
          {{ $t('planned.subscriptions.form.accountLabel') }}:
          <span class="text-foreground font-medium">
            {{ subscription.account.name }} ({{ subscription.account.currencyCode }})
          </span>
        </p>
      </div>

      <div class="bg-card rounded-lg border p-4">
        <div class="mb-2 flex items-center justify-between gap-2">
          <p class="text-muted-foreground text-xs font-medium uppercase">
            {{ $t('planned.subscriptions.editors.organize.title') }}
          </p>
          <SubscriptionEditorTrigger
            :label="$t('planned.subscriptions.editors.organize.edit')"
            @activate="emit('edit', 'organize', $event)"
          />
        </div>
        <dl class="grid gap-1.5 text-sm">
          <div class="flex items-baseline justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.form.categoryLabel') }}</dt>
            <dd class="flex items-center gap-1.5 text-right font-medium">
              <template v-if="subscription.category">
                <span
                  class="inline-block size-2.5 shrink-0 rounded-full"
                  :style="{ backgroundColor: subscription.category.color }"
                />
                {{ subscription.category.name }}
              </template>
              <template v-else>–</template>
            </dd>
          </div>
          <div v-if="subscription.payeeId" class="flex items-center justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.form.payeeLabel') }}</dt>
            <dd class="flex items-center gap-1.5 text-right font-medium">
              <template v-if="resolvedPayee">
                <BrandLogo
                  v-bind="toEntityLogoDisplayProps(resolvedPayee)"
                  :name="resolvedPayee.name"
                  class="size-5 shrink-0"
                />
                {{ resolvedPayee.name }}
              </template>
              <template v-else>–</template>
            </dd>
          </div>
          <div class="flex items-baseline justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.form.tagsLabel') }}</dt>
            <dd class="flex flex-wrap justify-end gap-1 text-right font-medium">
              <template v-if="hasResolvedTags">
                <span
                  v-for="tag in visibleTags"
                  :key="tag.id"
                  class="inline-flex items-center rounded-full px-2 py-0.5 text-xs font-medium text-white/90"
                  :style="{ backgroundColor: tag.color }"
                >
                  {{ tag.name }}
                </span>
                <span
                  v-if="hiddenTagsCount > 0"
                  class="bg-muted text-muted-foreground inline-flex items-center rounded-full px-2 py-0.5 text-xs font-medium"
                >
                  {{ $t('planned.subscriptions.editors.organize.tagsMore', { count: hiddenTagsCount }) }}
                </span>
              </template>
              <template v-else-if="subscription.tagIds?.length">
                {{ subscription.tagIds.length }}
              </template>
              <template v-else>–</template>
            </dd>
          </div>
          <div v-if="subscription.notes" class="flex items-baseline justify-between gap-3">
            <dt class="text-muted-foreground">{{ $t('planned.subscriptions.form.notesLabel') }}</dt>
            <dd class="text-right font-medium">
              {{ $t('planned.subscriptions.editors.organize.notesAdded') }}
            </dd>
          </div>
        </dl>
      </div>
    </div>
  </div>
</template>
