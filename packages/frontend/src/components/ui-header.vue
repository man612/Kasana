<template>
  <DefineHeaderMore>
          <Popover.Popover v-model:open="isAddMenuOpen" modal>
            <Popover.PopoverTrigger as-child>
              <Button :variant="isMobileView ? 'ghost' : 'default'" size="sm" :class="isMobileView ? 'rounded-lg px-2' : 'rounded-l-none px-2'" :aria-label="$t('header.moreActions')">
                <component :is="isMobileView ? EllipsisIcon : ChevronDownIcon"
class="size-4 transition-transform duration-200 motion-reduce:transition-none"
                  :class="!isMobileView && isAddMenuOpen && 'rotate-180'"
                />
              </Button>
            </Popover.PopoverTrigger>
            <Popover.PopoverContent
              dim-backdrop
              class="grid w-72 max-w-[calc(100vw-1.5rem)] gap-0.5 p-1.5"
              align="start"
              @close-auto-focus="isAttachInvoiceOpen && $event.preventDefault()"
            >
              <Button
                as-child
                variant="ghost"
                class="h-auto w-full justify-start gap-3 p-2 text-left whitespace-normal"
              >
                <RouterLink :to="{ name: ROUTES_NAMES.settingsDataManagement }" @click="isAddMenuOpen = false">
                  <span
                    class="bg-muted text-muted-foreground flex size-9 shrink-0 items-center justify-center rounded-md"
                  >
                    <ImportIcon class="size-4" />
                  </span>
                  <span class="grid">
                    <span class="text-sm font-semibold">{{ $t('header.importData') }}</span>
                    <span class="text-muted-foreground text-xs font-normal">{{ $t('header.importDataHint') }}</span>
                  </span>
                </RouterLink>
              </Button>

              <Button
                v-if="!userStore.isDemo"
                variant="ghost"
                class="h-auto w-full justify-start gap-3 p-2 text-left whitespace-normal"
                @click="openAttachInvoice"
              >
                <span
                  class="bg-primary/10 text-primary-text flex size-9 shrink-0 items-center justify-center rounded-md"
                >
                  <ReceiptTextIcon class="size-4" />
                </span>
                <span class="grid">
                  <span class="text-sm font-semibold">{{ $t('header.attachInvoice') }}</span>
                  <span class="text-muted-foreground text-xs font-normal">{{ $t('header.attachInvoiceHint') }}</span>
                </span>
              </Button>
            </Popover.PopoverContent>
          </Popover.Popover>

  </DefineHeaderMore>
  <DefineHeaderUtilities>
        <NotificationsPopover />

        <DesktopOnlyTooltip :content="isSettingsRoute ? t('kasana.settings.exit') : t('header.settings')">
          <Button
            :variant="isSettingsRoute ? 'ghost-primary' : 'secondary'"
            size="icon"
            :class="isSettingsRoute && 'bg-primary/15 text-primary-text ring-primary/50 ring-1'"
            :aria-label="isSettingsRoute ? t('kasana.settings.exit') : t('header.settings')"
            :aria-pressed="isSettingsRoute"
            @click="toggleSettings"
          >
            <SettingsIcon
              :class="[
                'size-4 origin-center transition-transform duration-300 ease-out motion-reduce:transition-none',
                isSettingsRoute && 'rotate-90',
              ]"
            />
          </Button>
        </DesktopOnlyTooltip>
  </DefineHeaderUtilities>
  <div ref="headerRef">
    <DemoBanner />
    <TrialBanner />
    <div
      class="nx-global-header lajur-editorial-header @container/header-bar flex items-center justify-between px-4 py-3 sm:px-6"
    >
      <div class="nx-header-leading flex items-center gap-4">
        <div
          class="lajur-header-back-slot -mr-4 grid shrink-0"
          :data-open="Boolean(backDestination)"
          :inert="!backDestination"
          :aria-hidden="!backDestination || undefined"
        >
          <div class="min-w-0 overflow-hidden">
            <div class="flex w-max pr-4">
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                class="shrink-0"
                :aria-label="$t('common.actions.back')"
                :title="$t('common.actions.back')"
                @click="goBack"
              >
                <ArrowLeftIcon class="size-4" />
              </Button>
            </div>
          </div>
        </div>
        <NavigationSectionTitle v-if="isMobileView && route.name===ROUTES_NAMES.accounts" section="accounts" :label="t('accounts.title')" class="nx-wordmark font-semibold tracking-tight"/>
        <span v-else-if="isMobileView" class="lajur-mobile-wordmark nx-wordmark ml-1 text-lg font-semibold tracking-tight">
          {{ primaryTitle || APP_BRAND.name }}
        </span>

        <div class="nx-header-add-menu flex items-center gap-px">
          <ManageTransactionDialog v-model:open="isCreateTransactionDialogOpen" :prefill="createTransactionPrefill" />
          <Button v-if="!isMobileView" variant="default" size="sm" class="rounded-r-none" @click="isCreateTransactionDialogOpen = true">
            <PlusIcon class="size-4" />
            {{ $t('header.newTransaction') }}
          </Button>

          <HeaderMore v-if="!isMobileView"/>

          <ContextualHelp v-if="!isMobileView" :title="$t('header.moreActionsHelpTitle')">
            <template #trigger>
              <Button
                variant="ghost"
                size="icon-sm"
                class="text-muted-foreground ml-1 shrink-0"
                :aria-label="$t('header.moreActionsHelpTitle')"
              >
                <CircleHelpIcon class="size-4" />
              </Button>
            </template>
            <div class="space-y-3">
              <p class="text-muted-foreground">{{ $t('header.moreActionsHelpIntro') }}</p>
              <div class="border-border bg-muted/25 space-y-1 rounded-lg border px-3 py-2.5">
                <p class="font-semibold">{{ $t('header.importData') }}</p>
                <p class="text-muted-foreground">{{ $t('header.moreActionsHelpImport') }}</p>
              </div>
              <div class="border-border bg-muted/25 space-y-1 rounded-lg border px-3 py-2.5">
                <p class="font-semibold">{{ $t('header.attachInvoice') }}</p>
                <p class="text-muted-foreground">{{ $t('header.moreActionsHelpInvoice') }}</p>
              </div>
            </div>
          </ContextualHelp>
        </div>

        <AttachInvoiceDialog v-if="isAttachInvoiceMounted" v-model:open="isAttachInvoiceOpen" />
      </div>

      <div class="nx-header-trailing ml-auto flex items-center gap-2">
        <div v-show="isMobileView" id="nx-mobile-page-tools" class="nx-mobile-page-tools"/>
        <HeaderUtilities v-if="!isMobileView"/>
        <template v-if="isMobileView">
          <Sheet.Sheet :open="isMobileSheetOpen" @update:open="isMobileSheetOpen = $event">
            <Sheet.SheetTrigger as-child>
              <Button size="icon-sm" variant="ghost" class="shrink-0 nx-sidebar-trigger" @pointerdown="sidebarPointerOpen = $event.pointerType === 'touch'" @keydown="sidebarPointerOpen = false" :aria-label="t('kasana.navigation.openMenu')">
                <LayoutGridIcon class="size-5 nx-directory-icon" />
              </Button>
            </Sheet.SheetTrigger>
            <Sheet.SheetContent
              data-mobile-sidebar
              compact-close
              side="left"
              :overlay-class="[
                'lajur-mobile-sidebar-overlay bg-black/60 data-[state=open]:duration-320 data-[state=closed]:duration-240 motion-reduce:animate-none!',
                sidebarGesture && 'animate-none!',
                skipSidebarOpenAnimation && 'data-[state=open]:animate-none!',
              ]"
              :class="[
                'w-[min(82vw,22rem)] max-w-none overflow-hidden px-[env(safe-area-inset-left)] pt-[env(safe-area-inset-top)] pb-[env(safe-area-inset-bottom)]',
                'data-[state=closed]:duration-240 data-[state=open]:duration-320 data-[state=open]:ease-[cubic-bezier(0.22,0.75,0.25,1)] data-[state=closed]:ease-[cubic-bezier(0.4,0,0.8,1)] motion-reduce:animate-none!',
                sidebarGesture && 'animate-none!',
                skipSidebarOpenAnimation && 'data-[state=open]:animate-none!',
              ]"
              @open-auto-focus="onSidebarAutoFocus"
            >
              <Sheet.SheetTitle class="sr-only">{{ $t('kasana.navigation.openMenu') }}</Sheet.SheetTitle>
              <Sheet.SheetDescription class="sr-only">{{ $t('kasana.navigation.openMenu') }}</Sheet.SheetDescription>
              <Sidebar mobile-view><template #mobile-tools><div class="nx-directory-tools"><HeaderUtilities/><HeaderMore/></div></template></Sidebar>
            </Sheet.SheetContent>
          </Sheet.Sheet>
        </template>

      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import NavigationSectionTitle from '@/components/sidebar/navigation-section-title.vue';
import TrialBanner from '@/components/billing/trial-banner.vue';
import { APP_BRAND } from '@/common/brand';
import ContextualHelp from '@/components/common/contextual-help.vue';
import DemoBanner from '@/components/demo/demo-banner.vue';
import ManageTransactionDialog from '@/components/dialogs/manage-transaction/index.vue';
import Button from '@/components/lib/ui/button/Button.vue';
import * as Popover from '@/components/lib/ui/popover';
import * as Sheet from '@/components/lib/ui/sheet';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import NotificationsPopover from '@/components/notifications-popover/index.vue';
import Sidebar from '@/components/sidebar/index.vue';
import {
  createTransactionPrefill,
  isCreateTransactionDialogOpen,
} from '@/composable/global-state/create-transaction-dialog';
import { isMobileSheetOpen } from '@/composable/global-state/mobile-sheet';
import { useMobileSidebarGesture } from '@/components/sidebar/use-mobile-sidebar-gesture';
import { useCssVarFromElementSize } from '@/composable/use-css-var-from-element-size';
import { CUSTOM_BREAKPOINTS, useWindowBreakpoints } from '@/composable/window-breakpoints';
import { ROUTES_NAMES } from '@/routes/constants';
import { useUserStore } from '@/stores/user';
import {
  ArrowLeftIcon,
  ChevronDownIcon,
  EllipsisIcon,
  CircleHelpIcon,
  ImportIcon,
  LayoutGridIcon,
  PlusIcon,
  ReceiptTextIcon,
  SettingsIcon,
} from '@lucide/vue';
import { computed, defineAsyncComponent, ref, watch } from 'vue';
import {createReusableTemplate} from '@vueuse/core';
import { useI18n } from 'vue-i18n';
import { RouterLink, useRoute, useRouter } from 'vue-router';

const AttachInvoiceDialog = defineAsyncComponent(() => import('@/components/dialogs/attach-invoice/index.vue'));

const [DefineHeaderMore,HeaderMore]=createReusableTemplate();
const [DefineHeaderUtilities,HeaderUtilities]=createReusableTemplate();
const userStore = useUserStore();
const isAddMenuOpen = ref(false);
const isAttachInvoiceMounted = ref(false);
const isAttachInvoiceOpen = ref(false);

const openAttachInvoice = () => {
  isAddMenuOpen.value = false;
  isMobileSheetOpen.value = false;
  isAttachInvoiceMounted.value = true;
  isAttachInvoiceOpen.value = true;
};

const { elementRef: headerRef } = useCssVarFromElementSize({
  cssVars: [{ cssVarName: '--header-height' }],
});

const { t } = useI18n();
const route = useRoute();
const primaryTitle=computed(()=>route.name===ROUTES_NAMES.home?t('navigation.dashboard'):route.name===ROUTES_NAMES.transactions?t('navigation.transactions'):route.name===ROUTES_NAMES.accounts?t('navigation.accounts'):route.name===ROUTES_NAMES.analytics?t('navigation.analytics'):'');
const router = useRouter();
const isSettingsRoute = computed(() => String(route.name ?? '').startsWith(ROUTES_NAMES.settings));


// Detail pages need a visible way back even after a deep link or direct refresh.
// Keep the fallback deterministic and safe when browser history has no prior app route.
const detailParents: Record<string, string> = {
  [ROUTES_NAMES.account]: ROUTES_NAMES.accounts,
  [ROUTES_NAMES.accountsVehicleDetails]: ROUTES_NAMES.accounts,
  [ROUTES_NAMES.loanDetail]: ROUTES_NAMES.loans,
  [ROUTES_NAMES.investmentAccount]: ROUTES_NAMES.investments,
  [ROUTES_NAMES.portfolioDetail]: ROUTES_NAMES.investments,
  [ROUTES_NAMES.analyticsInvestmentContributions]: ROUTES_NAMES.investments,
  [ROUTES_NAMES.budgetPlan]: ROUTES_NAMES.budget,
  [ROUTES_NAMES.plannedSubscriptionDetails]: ROUTES_NAMES.plannedSubscriptions,
  [ROUTES_NAMES.plannedTrackerDetails]: ROUTES_NAMES.plannedTrackers,
};
const backDestination = computed(() => detailParents[String(route.name ?? '')] ?? null);
const goBack = () => {
  // A previous browser entry may be /sign-in or another auth page, not an app
  // screen. Only navigate back when the previous URL resolves inside the
  // dashboard layout; direct links safely fall back to their parent list.
  const previous = router.options.history.state.back;
  const previousIsAppPage =
    typeof previous === 'string' &&
    previous.startsWith('/') &&
    previous !== route.fullPath &&
    router.resolve(previous).matched.some((record) => record.name === ROUTES_NAMES.dashboard);
  const requiresInvestmentParent = route.name === ROUTES_NAMES.analyticsInvestmentContributions;
  const isFromInvestments = typeof previous === 'string' && router.resolve(previous).name === ROUTES_NAMES.investments;
  if (previousIsAppPage && (!requiresInvestmentParent || isFromInvestments)) {
    router.back();
  } else if (backDestination.value) {
    void router.push({ name: backDestination.value });
  }
};
const previousAppRoute = ref<string | null>(null);
watch(
  () => route.fullPath,
  () => {
    if (!isSettingsRoute.value) previousAppRoute.value = route.fullPath;
  },
  { immediate: true },
);
const toggleSettings = () => {
  isMobileSheetOpen.value = false;
  if (isSettingsRoute.value) {
    void router.push(previousAppRoute.value ?? { name: ROUTES_NAMES.home });
  } else {
    void router.push({ name: ROUTES_NAMES.settings });
  }
};
const isMobileView = useWindowBreakpoints(CUSTOM_BREAKPOINTS.uiMobile);
const { gesture: sidebarGesture, skipOpenAnimation: skipSidebarOpenAnimation } = useMobileSidebarGesture({
  enabled: isMobileView,
  open: isMobileSheetOpen,
});
let sidebarPointerOpen = false;
const onSidebarAutoFocus = (event: Event) => {
  if (sidebarGesture.value) {
    event.preventDefault();
    sidebarPointerOpen = false;
    return;
  }
  if (!sidebarPointerOpen) return;
  sidebarPointerOpen = false;
  const panel = document.querySelector<HTMLElement>('[data-mobile-sidebar]');
  if (!panel) return;
  event.preventDefault();
  panel.focus({ preventScroll: true });
};
watch(route, () => {
  isMobileSheetOpen.value = false;
});
</script>

<style scoped>
.nx-sidebar-trigger {
  touch-action: manipulation;
  transition: transform 230ms cubic-bezier(0.2, 0.7, 0.3, 1);
}
.nx-sidebar-trigger:active {
  transform: scale(0.9);
  transition-duration: 85ms;
}
@media (prefers-reduced-motion: reduce) {
  .nx-sidebar-trigger { transition: none; }
}
</style>
