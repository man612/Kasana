<script setup lang="ts">
import UiButton from '@/components/lib/ui/button/Button.vue';
import { Card, CardContent, CardHeader } from '@/components/lib/ui/card';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { SCROLL_AREA_IDS } from '@/components/lib/ui/scroll-area/types';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { isMobileSheetOpen } from '@/composable/global-state/mobile-sheet';
import { watch } from 'vue';
import { useRoute } from 'vue-router';
import { APP_BRAND } from '@/common/brand';
import { PanelLeftIcon } from '@lucide/vue';
import AccountsView from './accounts-view/index.vue';
import NavigationLinks from './navigation-links.vue';
import UserMenu from './user-menu.vue';
import { useSidebarNavCollapse } from './use-nav-collapse';
import { useSidebarCollapsed } from './use-sidebar-collapsed';

const props = defineProps<{ mobileView?: boolean; contextOnly?: boolean }>();
const nativeMobileScroll = ['native-lab', 'native-lab-production'].includes(import.meta.env.MODE)
  && import.meta.env.VITE_LAJUR_NATIVE_SCROLL !== '0';
const route = useRoute();
const { resetToActive } = useSidebarNavCollapse();
resetToActive({ section: route.meta.navSection });
watch(
  () => props.mobileView && isMobileSheetOpen.value,
  (open) => {
    if (open) resetToActive({ section: route.meta.navSection });
  },
  { flush: 'sync' },
);
const { isCollapsed } = useSidebarCollapsed();
</script>

<template>
  <component :is="mobileView ? 'div' : Card" class="lajur-editorial-sidebar flex h-full w-75 min-w-0 flex-col max-md:w-auto">
    <CardHeader class="h-16 shrink-0 px-4 py-3" :class="mobileView ? 'pr-16' : ''">
      <div class="flex h-full items-center">
        <div
          class="truncate tracking-tight"
          :class="mobileView ? 'text-2xl leading-tight font-bold' : 'text-[17px] leading-5 font-semibold'"
        >
          {{ APP_BRAND.name }}
        </div>
      </div>
    </CardHeader>
    <CardContent class="flex min-h-0 grow flex-col gap-3 px-3 pt-0 pb-3 sm:p-3 sm:pt-0">
      <slot v-if="mobileView" name="mobile-tools"/>
      <ScrollArea v-if="mobileView" :native="nativeMobileScroll" :scroll-area-id="SCROLL_AREA_IDS.sidebarAccounts" class="min-h-0 flex-1">
        <nav>
          <NavigationLinks />
        </nav>
        <div class="bg-border/50 mx-1 my-3 h-px" />
        <AccountsView single-scroll />
      </ScrollArea>
      <template v-else>
        <nav class="shrink-0">
          <NavigationLinks :context-only="contextOnly" />
        </nav>
        <div class="bg-border/50 mx-1 h-px" />
        <AccountsView />
        <div class="bg-border/50 mx-1 h-px" />
      </template>
      <UserMenu :elevated="mobileView">
        <template #trailing>
          <DesktopOnlyTooltip v-if="!mobileView" :content="$t('sidebar.collapse')">
            <UiButton variant="ghost" size="icon-sm" :aria-label="$t('sidebar.collapse')" @click="isCollapsed = true">
              <PanelLeftIcon class="size-4" />
            </UiButton>
          </DesktopOnlyTooltip>
        </template>
      </UserMenu>
    </CardContent>
  </component>
</template>
