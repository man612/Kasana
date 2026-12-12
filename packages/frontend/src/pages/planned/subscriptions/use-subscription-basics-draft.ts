import type { SubscriptionDetail } from '@/api/subscriptions';
import {
  logoSelectionKey,
  type LogoSelection,
  toLogoPayload,
  toLogoSelection,
} from '@/components/common/logo-selection';
import { SUBSCRIPTION_TYPES } from '@bt/shared/types';
import { parseISO } from 'date-fns';
import { computed, ref, type Ref } from 'vue';

import { resetSubscriptionEditorOnOpen } from './reset-subscription-editor-on-open';

type BasicsSource = Pick<
  SubscriptionDetail,
  | 'name'
  | 'type'
  | 'expectedAmount'
  | 'expectedCurrencyCode'
  | 'dueDate'
  | 'maxOccurrences'
  | 'logoDomain'
  | 'logoInitials'
  | 'logoColor'
>;

interface BasicsForm {
  name: string;
  type: SUBSCRIPTION_TYPES;
  expectedAmount: number | null;
  expectedCurrencyCode: string;
  dueDate: Date | null;
  maxOccurrences: number | null;
  logo: LogoSelection | null;
}

/** Owns the draft, its source comparison, and logo intent. It never mutates the subscription. */
export function useSubscriptionBasicsDraft({ open, source }: { open: Ref<boolean>; source: () => BasicsSource }) {
  const readLogo = ({ logoDomain, logoInitials, logoColor }: BasicsSource) =>
    toLogoSelection({ logoDomain, logoInitials, logoColor });

  const buildFormState = (): BasicsForm => {
    const stored = source();
    return {
      name: stored.name,
      type: stored.type,
      expectedAmount: stored.expectedAmount ?? null,
      expectedCurrencyCode: stored.expectedCurrencyCode ?? 'IDR',
      // parseISO preserves date-only local calendar days; a UTC parse can shift the schedule.
      dueDate: stored.dueDate ? parseISO(stored.dueDate) : null,
      maxOccurrences: stored.maxOccurrences ?? null,
      logo: readLogo(stored),
    };
  };

  const openingLogo = ref(readLogo(source()));
  const form = ref(buildFormState());
  const formError = ref<string | null>(null);

  resetSubscriptionEditorOnOpen({
    open,
    form,
    formError,
    buildFormState,
    beforeReset: () => (openingLogo.value = readLogo(source())),
  });

  const isInstallment = computed(() => form.value.type === SUBSCRIPTION_TYPES.installment);
  // Basic type changes may have to show missing schedule fields alongside the type choice.
  const needsInstallmentSchedule = computed(() => {
    const stored = source();
    return isInstallment.value && (!stored.dueDate || stored.maxOccurrences == null);
  });
  const hasChanges = computed(() => JSON.stringify(form.value) !== JSON.stringify(buildFormState()));

  const resolveLogoIntent = () => {
    // Compare with the opening snapshot, not a refetch that may arrive while editing.
    const picked = form.value.logo;
    if (logoSelectionKey({ selection: picked }) === logoSelectionKey({ selection: openingLogo.value })) {
      return { type: 'untouched' } as const;
    }
    // Null update fields would stamp a manual logo override; reset restores automatic policy.
    return picked
      ? ({ type: 'replace', payload: toLogoPayload({ selection: picked }) } as const)
      : ({ type: 'reset' } as const);
  };

  return { form, formError, isInstallment, needsInstallmentSchedule, hasChanges, resolveLogoIntent };
}
