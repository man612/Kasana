import {
  BUDGET_SUGGESTION_DETAILS,
  BUDGET_SUGGESTION_EATS_OUT,
  BUDGET_SUGGESTION_HOUSING,
  BUDGET_SUGGESTION_PETS,
  BUDGET_SUGGESTION_SUBSCRIPTIONS,
  BUDGET_SUGGESTION_TRANSPORT,
} from '@bt/shared/types';
import {
  BikeIcon,
  BusIcon,
  CarIcon,
  CatIcon,
  CreditCardIcon,
  DogIcon,
  FishIcon,
  HouseIcon,
  KeyRoundIcon,
  LandmarkIcon,
  RouteIcon,
  UsersIcon,
  UtensilsIcon,
} from '@lucide/vue';
import { computed } from 'vue';
import type { useI18n } from 'vue-i18n';

const HOUSING_ICONS = { mortgage: LandmarkIcon, rent: KeyRoundIcon, family: UsersIcon, owned: HouseIcon };
const TRANSPORT_ICONS = { car: CarIcon, transit: BusIcon, bikeWalk: BikeIcon, multiple: RouteIcon };
const PET_ICONS = { dog: DogIcon, cat: CatIcon, other: FishIcon };

// The questionnaire uses shared answer values but owns its localized tile catalog.
export const useSuggestionOptionCatalog = ({ t }: { t: ReturnType<typeof useI18n>['t'] }) => {
  const housingItems = computed(() =>
    BUDGET_SUGGESTION_HOUSING.map((value) => ({
      value,
      label: t(`budgetPlans.suggest.housing.${value}`),
      icon: HOUSING_ICONS[value],
    })),
  );
  const transportItems = computed(() =>
    BUDGET_SUGGESTION_TRANSPORT.map((value) => ({
      value,
      label: t(`budgetPlans.suggest.transport.${value}`),
      icon: TRANSPORT_ICONS[value],
    })),
  );
  const petKindItems = computed(() =>
    BUDGET_SUGGESTION_PETS.flatMap((value) =>
      value === 'none' ? [] : [{ value, label: t(`budgetPlans.suggest.pets.${value}`), icon: PET_ICONS[value] }],
    ),
  );
  const eatsOutItems = computed(() =>
    BUDGET_SUGGESTION_EATS_OUT.map((value) => ({
      value,
      label: t(`budgetPlans.suggest.eatsOut.${value}`),
      icon: UtensilsIcon,
    })),
  );
  const subscriptionItems = computed(() =>
    BUDGET_SUGGESTION_SUBSCRIPTIONS.map((value) => ({
      value,
      label: t(`budgetPlans.suggest.subscriptions.${value}`),
      icon: CreditCardIcon,
    })),
  );
  const detailItems = computed(() =>
    BUDGET_SUGGESTION_DETAILS.map((value) => ({
      value,
      label: t(`budgetPlans.suggest.detail.${value}`),
      hint: t(`budgetPlans.suggest.detail.${value}Hint`),
    })),
  );

  return { housingItems, transportItems, petKindItems, eatsOutItems, subscriptionItems, detailItems };
};
