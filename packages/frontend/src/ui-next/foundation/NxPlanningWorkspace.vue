<script setup lang="ts">
import { kProvider } from 'konsta/vue';
import { SIDEBAR_NAV_CHILDREN } from '@/components/sidebar/nav-items';
import { useSidebarNavRoutes } from '@/components/sidebar/use-nav-routes';
import { useRoute } from 'vue-router';
import './theme.css';
defineProps<{title:string;description?:string}>();
const route=useRoute();
const {isChildActive}=useSidebarNavRoutes();
const destinations=SIDEBAR_NAV_CHILDREN.planned;
</script>
<template>
  <kProvider theme="ios" dark>
    <section class="ui-next nx-workspace" data-ui-next="planning">
      <header class="nx-heading">
        <div class="nx-heading-main">
          <p class="nx-eyebrow">{{ $t('navigation.planned.planned') }}</p>
          <div class="nx-title-row"><h1>{{ title }}</h1><slot name="help" /></div>
          <p v-if="description" class="nx-description">{{ description }}</p>
        </div>
        <div class="nx-actions"><slot name="actions" /></div>
      </header>
      <nav class="nx-destinations" :aria-label="title">
        <RouterLink v-for="entry in destinations" :key="entry.routeName" :to="{name:entry.routeName}"
          :aria-current="isChildActive({child:entry,isActive:route.matched.some(r=>r.name===entry.routeName)})?'page':undefined">
          <component :is="entry.icon" :size="21" :stroke-width="1.15" aria-hidden="true"/>
          <span>{{ $t(entry.labelKey) }}</span>
        </RouterLink>
      </nav>
      <slot />
    </section>
  </kProvider>
</template>
<style scoped>
.nx-workspace{container-type:inline-size;display:grid;align-content:start;gap:22px;max-width:1320px;margin-inline:auto;padding:24px clamp(16px,3vw,36px) 28px;}
.nx-heading{display:flex;align-items:flex-end;justify-content:space-between;gap:16px;flex-wrap:wrap;}
.nx-heading-main{min-width:0;}
.nx-eyebrow{font-size:12px;font-weight:500;color:var(--nx-muted);letter-spacing:.08em;text-transform:uppercase;margin:0 0 5px;}
.nx-title-row{display:flex;align-items:center;gap:10px;}
h1{font-size:var(--nx-type-title);line-height:1.25;font-weight:600;letter-spacing:-.045em;margin:0;}
.nx-description{font-size:var(--nx-type-body);color:var(--nx-muted);margin:8px 0 0;line-height:1.6;max-width:58ch;}
.nx-actions{display:flex;align-items:center;gap:8px;}
.nx-destinations{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:8px;}
.nx-destinations a{min-width:0;min-height:54px;display:flex;align-items:center;justify-content:center;gap:9px;padding:10px;border-radius:16px;background:var(--nx-surface);color:var(--nx-muted);font-weight:500;font-size:13px;line-height:1.35;text-decoration:none;transition:color 180ms,background 180ms,transform 180ms;}
.nx-destinations a[aria-current="page"]{background:var(--lajur-action);color:var(--lajur-action-text);}
.nx-destinations a:active{transform:scale(.97);}
.nx-destinations svg{flex:none;}
@container(max-width:600px){
 .nx-destinations{grid-template-columns:repeat(2,minmax(0,1fr));}
 .nx-destinations a{justify-content:flex-start;}
}
@media(max-width:767px){.nx-workspace{padding:8px 12px 22px;gap:12px}.nx-eyebrow{display:none}.nx-heading{gap:8px;align-items:center}.nx-heading-main{flex:1}.nx-description{margin:4px 0 0;font-size:var(--nx-type-caption);line-height:1.5}.nx-title-row{gap:4px}.nx-title-row h1{font-size:var(--nx-type-title)}.nx-actions{flex:none}.nx-destinations{display:flex;overflow-x:auto;scrollbar-width:none;gap:6px;padding:2px 0}.nx-destinations a{flex:0 0 auto;min-height:44px;border-radius:var(--nx-pill);font-size:var(--nx-type-control);padding:8px 12px;gap:6px}.nx-destinations svg{width:17px;height:17px}}
</style>
