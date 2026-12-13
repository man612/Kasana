import { ROUTES_NAMES } from '@/routes/constants';

export interface OnboardingTask {
  id: string;
  title: string;
  description?: string;
  route?: string;
}

export interface OnboardingCategory {
  id: string;
  title: string;
  icon: string;
  tasks: OnboardingTask[];
}

// Raw category/task structure (without translations)
interface RawTask {
  id: string;
  route?: string;
  /** If true, this task is hidden for demo users */
  demoHidden?: boolean;
  /** i18n key segment under `tasks.*` when it differs from `id` */
  i18nKey?: string;
}

interface RawCategory {
  id: string;
  icon: string;
  tasks: RawTask[];
}

// Define all onboarding categories and tasks (IDs and routes only)
export const RAW_CATEGORIES: RawCategory[] = [
  {
    id: 'getting-started',
    icon: 'rocket',
    tasks: [
      { id: 'create-account', route: ROUTES_NAMES.accounts },
      { id: 'add-transaction', route: ROUTES_NAMES.transactions },
    ],
  },
  {
    id: 'advanced-transactions',
    icon: 'layers',
    tasks: [
      { id: 'create-transfer', route: ROUTES_NAMES.transactions },
      { id: 'link-refund', route: ROUTES_NAMES.transactions },
      { id: 'link-transactions', route: ROUTES_NAMES.transactions },
      { id: 'split-transaction', route: ROUTES_NAMES.transactions },
      { id: 'mark-transfer-out', route: ROUTES_NAMES.transactions },
    ],
  },
  {
    id: 'organization',
    icon: 'folder',
    tasks: [
      { id: 'create-category', route: ROUTES_NAMES.settingsCategories },
      { id: 'create-tag', route: ROUTES_NAMES.settingsTags },
      { id: 'create-tracker', route: ROUTES_NAMES.plannedTrackers, i18nKey: 'create-budget' },
      { id: 'create-account-group', route: ROUTES_NAMES.settingsAccounts },
      { id: 'setup-tag-reminder', route: ROUTES_NAMES.settingsTags },
      { id: 'create-subscription', route: ROUTES_NAMES.plannedSubscriptions },
    ],
  },
  {
    id: 'bank-import',
    icon: 'link',
    tasks: [{ id: 'import-csv', route: ROUTES_NAMES.settingsDataManagement }],
  },
  {
    id: 'analytics',
    icon: 'chart',
    tasks: [
      { id: 'view-annual-overview', route: ROUTES_NAMES.analytics },
      { id: 'view-cash-flow', route: ROUTES_NAMES.analyticsCashFlow },
    ],
  },
  {
    id: 'ai-settings',
    icon: 'sparkles',
    tasks: [
      { id: 'review-ai-features', route: ROUTES_NAMES.settingsAiFeatures },
      { id: 'configure-ai', route: ROUTES_NAMES.settingsAiModels },
    ],
  },
  {
    id: 'sharing',
    icon: 'users',
    tasks: [
      { id: 'invite-household-member', route: ROUTES_NAMES.settingsHousehold },
      { id: 'share-account', route: ROUTES_NAMES.accounts },
    ],
  },
];

// Helper to get translated category (with optional demo filtering)
type CatalogTranslator = (key: string) => string;

const translateCategory = ({
  raw,
  isDemo,
  t,
}: {
  raw: RawCategory;
  isDemo: boolean;
  t: CatalogTranslator;
}): OnboardingCategory => {
  const prefix = 'dashboard.onboarding.quickStart';

  // Filter out demo-hidden tasks when in demo mode
  const filteredTasks = isDemo ? raw.tasks.filter((task) => !task.demoHidden) : raw.tasks;

  return {
    id: raw.id,
    icon: raw.icon,
    title: t(`${prefix}.categories.${raw.id}.title`),
    tasks: filteredTasks.map((task) => ({
      id: task.id,
      route: task.route,
      title: t(`${prefix}.tasks.${task.i18nKey ?? task.id}.title`),
      description: t(`${prefix}.tasks.${task.i18nKey ?? task.id}.description`),
    })),
  };
};

export const getOnboardingCategories = ({ isDemo, t }: { isDemo: boolean; t: CatalogTranslator }) =>
  RAW_CATEGORIES.map((raw) => translateCategory({ raw, isDemo, t })).filter((category) => category.tasks.length > 0);

export const getOnboardingCatalogTasks = ({ isDemo }: { isDemo: boolean }) => {
  const tasks = RAW_CATEGORIES.flatMap((category) => category.tasks);
  return isDemo ? tasks.filter((task) => !task.demoHidden) : tasks;
};
