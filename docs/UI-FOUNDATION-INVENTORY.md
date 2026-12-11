# G5.1 UI foundation inventory — 9 December 2026

Source baseline: [Kasana 1fe08705](https://github.com/man612/Kasana/tree/1fe08705cbbd8a67b1dead566d61dde1a70ad622), tree `2ed6224722cad407869d79797596f4de15da641a`. This inventory answers [G5.1](MAINTENANCE-PRIORITIES.md#operational-roadmap--canonical-work-queue): what owns the current UI, where it is consumed, and what can be migrated without redesign. It replaces the historical **source inventory** in [design readiness](DESIGN-SYSTEM-READINESS.md), not its proposed visual direction or the maintenance-exit gate. No new values, frameworks, replacement components, product policy or visual baselines.

## Evidence and scope

- 941 tracked frontend source Vue files; 125 primitive Vue files in 31 families. The table below checks every family for at least one literal import along a chain from a router component or app startup. These are source edges, not component instance counts, browser-rendered coverage, or proof that every conditional action is available.
- 96 route records, including two one-line AI aliases, and 89 literal lazy imports. Count actual router AST records, not only lines beginning with `path:`. Resolve relative children against their parent path; preserve absolute children, the reset-password constant, redirects, and missing-component records. All 89 imported files exist on this tree. A route record is not necessarily a visible or authorized page.
- Linked regression specifications are existing verification entry points, not
  assertions that every scenario was executed. Physical iOS/Android, desktop
  screen reader and 200% zoom are not certified here; they remain G5.2 or later
  visual validation.
- [Retained data scope](PRE-RELEASE-DATA-POLICY.md): ordinary CSV and other retained imports, export, wipe, and historical account representation remain; product archive backup/restore is OWNER_SCOPE_REMOVED, not PASS. The old provider catalog URL redirects to Accounts. The connection detail component is still routed and contains edit/disconnect controls; this inventory does not assert those requests are accepted, that the catalog has been reactivated, or that G4.3 is complete. Retain historical labels, status and disconnect/readback contracts until G4.3 dispositions are verified.

## CSS and semantic ownership

[Global CSS](../packages/frontend/src/styles/global.css) imports Manrope → Tailwind → Calendar → tw-animate → theme bridge → base/density → motion core → scrollbars → overlay motion → theme tokens → focus utilities → component motion. Cascade order is part of the contract. Do not flatten it or run a primitive generator over customized components.

| Owner | Actual contract and consumer | Migration seam / constraint |
| --- | --- | --- |
| [Semantic tokens](../packages/frontend/src/styles/theme-tokens.css) and [Tailwind bridge](../packages/frontend/src/styles/theme-bridge.css) | Variables are mapped to surface, foreground, status, focus/ring and financial roles. [Button](../packages/frontend/src/components/lib/ui/button/Button.vue), [Callout](../packages/frontend/src/components/lib/ui/callout/callout.vue), and [appearance](../packages/frontend/src/pages/settings/subpages/appearance/index.vue) consume these roles and modes. Radius roles derive from `--radius`; CSS declares 390/550px layout additions. | Keep bridge names and role distinction; changing a palette is separate from alias cleanup. Do not conflate manual theme selection with account/money semantics. |
| [Color mode](../packages/frontend/src/common/utils/color-theme.ts) and [accent](../packages/frontend/src/common/utils/accent-theme.ts) | Light/dark/system and accent are separate. Accent values already exist, including the blue default; they are not selected by this inventory. Appearance regression exercises system and persisted success in EN, and pending/failure/rollback/retry in ID. | Keep per-user preference, system subscription, write/retry and focus restoration before touching presentation. No contrast claim beyond historical nominal pairs; verify actual composite backgrounds, chart and disabled states separately. |
| [Base density](../packages/frontend/src/styles/base-density.css) and [JS breakpoints](../packages/frontend/src/composable/window-breakpoints.ts) | CSS changes root scale from 1 to 0.8 at 768 CSS px; JS mobile uses <=767 and desktop threshold 1024 with directional comparison and default 300ms debounce. [Dashboard](../packages/frontend/src/layouts/dashboard.vue), [responsive dialog](../packages/frontend/src/components/common/responsive-dialog.vue), [bottom navigation](../packages/frontend/src/components/bottom-navbar.vue) and [mobile density](../packages/frontend/e2e/tests/kasana/mobile-density.spec.ts) cover different behavior layers. | Do not normalize CSS pixel thresholds and debounced viewport decisions into one token without boundary and resize tests. Verify 320/390/550/767/768/1024/1440, short viewport, virtual keyboard and zoom; nominal rem size is not a physical target measurement. |
| [Focus/utilities](../packages/frontend/src/styles/utilities-focus.css), [calendar](../packages/frontend/src/styles/calendar.css), [scrollbars](../packages/frontend/src/styles/scrollbars.css) | Focus ring, selection/surface utilities, calendar styling, scrollbar customization and third-party survey CSS live centrally; date field, transaction filters and scroll-area have concrete consumers. | Isolate third-party bridge selectors from product component overrides; calendar/scroll styling must not alter timezone, focus visibility, or logical scroll ownership. |
| [Core motion](../packages/frontend/src/styles/motion-core.css), [overlay motion](../packages/frontend/src/styles/overlay-motion.css) and [component motion](../packages/frontend/src/styles/motion-components.css) | Shared 140/210/320ms tokens with common ease; several deliberate local timing literals remain (overlay transition 200ms, feedback 160/120ms, shell 300ms). CSS reduced motion, Vue transitions and gesture-driven drawer motion are distinct. | Inventory inconsistency, not permission to retime: map enter/exit, interruption/reversal, gesture and reduced-motion ownership before unification. Keep [transaction sheet](../packages/frontend/e2e/tests/kasana/transaction-sheet-motion.spec.ts) and [backdrop](../packages/frontend/e2e/tests/kasana/modal-backdrop.spec.ts) as behavioral controls. |
| [Overlay stack](../packages/frontend/src/components/common/overlay-layer.vue), [dialog](../packages/frontend/src/components/common/responsive-dialog.vue) and [centered alert](../packages/frontend/src/components/common/responsive-alert-dialog.vue) | Responsive normal dialog can become drawer; confirmation remains centered; stack derives nested z-index from shared layer tokens and tracks open order. Navbar, dialog, over-dialog/notification and app-lock roles are separate. Desktop focus, mobile swipe and backdrop are not interchangeable. | Preserve portal ownership, one top-layer Escape/outside-close action, dirty/single-submit confirmation, return focus, and keyboard parity with gestures. Keep nested panels and date popovers independent of app shell. |
| [Navigation shell](../packages/frontend/src/layouts/dashboard.vue), [sidebar](../packages/frontend/src/components/sidebar/index.vue), [bottom navigation](../packages/frontend/src/components/bottom-navbar.vue) and [app root](../packages/frontend/src/app.vue) | Desktop expanded/rail and mobile navigation are distinct; Settings owns a nested navigator; skeletons, sidebar gesture, route history, and auth/session layers cross views. | Separate shell indicators from in-page tabs; preserve active/current semantics, Back behavior, safe areas, keyboard and scroll position. Test disconnected/offline and app-lock at root; do not infer coverage from static route count. |

## Retained page patterns and state inventory

The following anchors are real component consumers, not a screenshot checklist. States listed as **review** are migration obligations, not observations of completed verification. Existing tests named in the evidence column are illustrative, not full group closure.

| Pattern | Exact consumer | State or interaction and test boundary |
| --- | --- | --- |
| Auth and onboarding | [Sign in](../packages/frontend/src/pages/auth/login.vue), [Welcome](../packages/frontend/src/pages/auth/welcome.vue) | Field loading/error, short-screen layout, primary action and redirect. Existing [mobile density](../packages/frontend/e2e/tests/kasana/mobile-density.spec.ts) and [IDR first login](../packages/frontend/e2e/tests/kasana/first-login-idr.spec.ts); review recovery, password manager and real soft keyboard. |
| Dashboard and shared shell | [Dashboard](../packages/frontend/src/pages/dashboard/dashboard.vue), [shell](../packages/frontend/src/layouts/dashboard.vue) | Skeleton to content, widget emptiness, sidebar/touch, network transitions. Review startup/cached data separate from G3.1 performance. |
| Financial records and edit | [Records](../packages/frontend/src/pages/records/root.vue), [drawer body](../packages/frontend/src/components/dialogs/manage-transaction/dialog-content.vue) | Loading/empty/filter results, untouched/dirty/failure/save/discard, transaction money not inferred by color. [Edit dismissal](../packages/frontend/e2e/tests/kasana/transaction-edit-dismissal.spec.ts), [persistence](../packages/frontend/e2e/tests/kasana/transaction-persistence.spec.ts), and [refund lifecycle](../packages/frontend/e2e/tests/kasana/refund-lifecycle.spec.ts). Preserve split/transfer relationships and focus after overlays. |
| Accounts, vehicles and historical integration | [Accounts](../packages/frontend/src/pages/accounts/accounts.vue), [account details](../packages/frontend/src/pages/account/account.vue), [vehicles](../packages/frontend/src/pages/accounts/vehicle-details.vue), [historical connection](../packages/frontend/src/pages/accounts/integrations/details.vue) | Empty, archived/loading, details/actions, unavailable provider status, protected ownership. [Shared account](../packages/frontend/e2e/tests/kasana/shared-account-create.spec.ts) and [vehicle amount](../packages/frontend/e2e/tests/kasana/vehicle-amount.spec.ts); historical endpoint and no-outbound scope stay in G4.3. |
| Loans, investments and venture | [Loan detail](../packages/frontend/src/pages/loans/detail.vue), [Portfolio](../packages/frontend/src/pages/portfolios/portfolio-detail.vue), [Venture deal](../packages/frontend/src/pages/venture/deal-detail.vue) | Distinct loan confirmation and payment state, long/empty holdings tables, unsupported or failed input, chart and multi-currency values. [Overpay confirmation](../packages/frontend/e2e/tests/kasana/loan-overpay-ownership.spec.ts) and [holdings actions](../packages/frontend/e2e/tests/kasana/holdings-row-actions.spec.ts); review long amounts, horizontal overflow and independent persisted values. |
| Budget, recurring, trackers and goals | [Budget plan](../packages/frontend/src/pages/budget/budget-plan.vue), [Recurring detail](../packages/frontend/src/pages/planned/subscriptions/subscription-details.vue), [Tracker detail](../packages/frontend/src/pages/trackers/trackers-info/index.vue), [Goal detail](../packages/frontend/src/pages/goals/goal-details.vue) | Drawer selection, failed pending edits, no data/single period, chart readouts, over-budget states. [Budget selection](../packages/frontend/e2e/tests/kasana/budget-selection-drawer.spec.ts), [payment preview](../packages/frontend/e2e/tests/kasana/subscription-payment-preview.spec.ts), [planning timelines](../packages/frontend/e2e/tests/kasana/planning-timelines-input.spec.ts). |
| Analytics | [Analytics shell](../packages/frontend/src/pages/analytics/index.vue), [annual overview](../packages/frontend/src/pages/analytics/subpages/annual-overview/index.vue), [cash flow](../packages/frontend/src/pages/analytics/subpages/cash-flow/index.vue) | Default and active period, empty/zero, hover/focus/pressed, label/legend, negative and monetary values. [Period keyboard](../packages/frontend/e2e/tests/kasana/trends-period-keyboard.spec.ts) and [cumulative readout](../packages/frontend/e2e/tests/kasana/trends-cumulative-readout.spec.ts); review color-independent readout and physical touch. |
| Settings, security and data | [Settings shell](../packages/frontend/src/pages/settings/settings.vue), [Security](../packages/frontend/src/pages/settings/subpages/security/index.vue), [CSV wizard](../packages/frontend/src/pages/import-export/csv-import.vue), [Export](../packages/frontend/src/pages/settings/subpages/data-management/pages/export.vue) | Router tabs and nested navigation, loading/error state, file replacement, role-limited actions, destructive confirmation and recoverable output. [Appearance](../packages/frontend/e2e/tests/kasana/appearance-theme.spec.ts), [security retained](../packages/frontend/e2e/tests/kasana/security-retained.spec.ts), [CSV lifecycle](../packages/frontend/e2e/tests/kasana/csv-lifecycle.spec.ts). Runtime capacity is G4.1; locale and actual focus are not established by route declarations. |
| Shared dialogs, mobile, PWA | [App root](../packages/frontend/src/app.vue), [responsive menu](../packages/frontend/src/components/common/responsive-menu.vue), [notification module](../packages/frontend/src/components/notification-center/index.ts), [SW registration](../packages/frontend/src/registerServiceWorker.ts) | Loading/disabled/invalid/empty/success/error/offline; focus-visible and selected states must remain actionable across input types. [Canonical service worker](../packages/frontend/e2e/tests/kasana/native-service-worker.spec.ts) only in its enabled environment, plus [mobile regressions](../packages/frontend/e2e/tests/kasana/ux25-mobile-regressions.spec.ts). Review screen-reader ordering, touch targets, safe areas and keyboard once with real devices under G5.2. |

## Migration order, with exit boundaries

1. Preserve public primitive wrappers and CSS cascade, then verify tokens/accents on retained semantic roles. The direct select/combobox versus responsive menu split is intentional by interaction contract, not a reason to flatten them.
2. Prioritize cross-family focus/busy and anchor behavior before modifying surface styling. Raw inputs/legacy buttons and local duration utilities remain in source; map role, units, and attached focus behavior before migrating, not by blanket replacements.
3. Pilot one retained screen from the auth/settings and records/data patterns before a design rollout. Validate default, hover, focus-visible, selected/pressed, disabled/loading, invalid, empty, success, error and offline as applicable. Keep route/layout history, modal ownership, numeric precision and access checks unchanged.
4. The G5.1 artifact is a source/ownership inventory. Do not count G5.2 device or assistive-technology acceptance, provider retirement, a design decision, or G6 exit from it. Absence of a physical-device result is not an inventory gap; it is an explicitly retained downstream requirement.

## Primitive families: checked active-source imports

| Family | Tracked Vue files | Examples reached by literal import from routed or startup source |
| --- | ---: | --- |
| alert-dialog | 9 | [pages/settings/subpages/categories/index.vue](../packages/frontend/src/pages/settings/subpages/categories/index.vue); [pages/accounts/integrations/components/disconnect-integration-dialog.vue](../packages/frontend/src/pages/accounts/integrations/components/disconnect-integration-dialog.vue) |
| button | 1 | [pages/auth/login.vue](../packages/frontend/src/pages/auth/login.vue); [pages/goals/goals.vue](../packages/frontend/src/pages/goals/goals.vue) |
| calendar | 1 | [components/fields/date-field.vue](../packages/frontend/src/components/fields/date-field.vue) |
| callout | 1 | [pages/auth/login.vue](../packages/frontend/src/pages/auth/login.vue); [pages/budget/budget.vue](../packages/frontend/src/pages/budget/budget.vue) |
| card | 6 | [pages/auth/login.vue](../packages/frontend/src/pages/auth/login.vue); [pages/loans/index.vue](../packages/frontend/src/pages/loans/index.vue) |
| checkbox | 1 | [pages/auth/oauth-authorize.vue](../packages/frontend/src/pages/auth/oauth-authorize.vue); [pages/analytics/subpages/fire/index.vue](../packages/frontend/src/pages/analytics/subpages/fire/index.vue) |
| collapsible | 3 | [pages/loans/index.vue](../packages/frontend/src/pages/loans/index.vue); [pages/accounts/accounts.vue](../packages/frontend/src/pages/accounts/accounts.vue) |
| combobox | 13 | [components/records-filters/filters/tag-filter.vue](../packages/frontend/src/components/records-filters/filters/tag-filter.vue) |
| date-selector | 8 | [pages/dashboard/components/period-selector.vue](../packages/frontend/src/pages/dashboard/components/period-selector.vue); [pages/account/types/bank-connection/load-transactions.vue](../packages/frontend/src/pages/account/types/bank-connection/load-transactions.vue) |
| dialog | 9 | [pages/optimizations/transfers/index.vue](../packages/frontend/src/pages/optimizations/transfers/index.vue); [pages/accounts/integrations/components/edit-connection-name-dialog.vue](../packages/frontend/src/pages/accounts/integrations/components/edit-connection-name-dialog.vue) |
| drawer | 8 | [pages/budget/budget-plan.vue](../packages/frontend/src/pages/budget/budget-plan.vue); [components/common/responsive-menu.vue](../packages/frontend/src/components/common/responsive-menu.vue) |
| hover-card | 3 | [components/common/responsive-hover-card.vue](../packages/frontend/src/components/common/responsive-hover-card.vue) |
| label | 1 | [pages/budget/components/assign-popover.vue](../packages/frontend/src/pages/budget/components/assign-popover.vue); [pages/goals/components/goal-form-dialog.vue](../packages/frontend/src/pages/goals/components/goal-form-dialog.vue) |
| mapping-table | 1 | [pages/import-export/components/column-mapping-step/index.vue](../packages/frontend/src/pages/import-export/components/column-mapping-step/index.vue); [pages/import-export/components/import-results-step/index.vue](../packages/frontend/src/pages/import-export/components/import-results-step/index.vue) |
| pill-tabs | 1 | [pages/automations/index.vue](../packages/frontend/src/pages/automations/index.vue); [pages/automations/editor.vue](../packages/frontend/src/pages/automations/editor.vue) |
| popover | 3 | [pages/account/account.vue](../packages/frontend/src/pages/account/account.vue); [pages/accounts/accounts.vue](../packages/frontend/src/pages/accounts/accounts.vue) |
| radio-group | 2 | [pages/budget/components/goal-editor-dialog.vue](../packages/frontend/src/pages/budget/components/goal-editor-dialog.vue); [pages/budget/components/plan-settings-sheet.vue](../packages/frontend/src/pages/budget/components/plan-settings-sheet.vue) |
| range-calendar | 12 | [components/lib/ui/date-selector/date-selector-day-panel.vue](../packages/frontend/src/components/lib/ui/date-selector/date-selector-day-panel.vue) |
| router-tabs | 1 | [pages/settings/subpages/ai/index.vue](../packages/frontend/src/pages/settings/subpages/ai/index.vue); [pages/settings/subpages/payees/index.vue](../packages/frontend/src/pages/settings/subpages/payees/index.vue) |
| scroll-area | 2 | [pages/records/root.vue](../packages/frontend/src/pages/records/root.vue); [pages/account/account.vue](../packages/frontend/src/pages/account/account.vue) |
| select | 11 | [pages/analytics/components/granularity-selector.vue](../packages/frontend/src/pages/analytics/components/granularity-selector.vue); [pages/analytics/subpages/cash-flow/components/money-flow-section.vue](../packages/frontend/src/pages/analytics/subpages/cash-flow/components/money-flow-section.vue) |
| separator | 1 | [pages/account/types/system/system.vue](../packages/frontend/src/pages/account/types/system/system.vue); [pages/settings/subpages/general/index.vue](../packages/frontend/src/pages/settings/subpages/general/index.vue) |
| sheet | 8 | [components/ui-header.vue](../packages/frontend/src/components/ui-header.vue); [components/quick-start/quick-start-panel.vue](../packages/frontend/src/components/quick-start/quick-start-panel.vue) |
| side-panel | 5 | [pages/analytics/subpages/fire/index.vue](../packages/frontend/src/pages/analytics/subpages/fire/index.vue); [pages/budget/components/budget-side-panel.vue](../packages/frontend/src/pages/budget/components/budget-side-panel.vue) |
| slider | 1 | [pages/goals/components/goal-what-if-tab.vue](../packages/frontend/src/pages/goals/components/goal-what-if-tab.vue); [pages/analytics/subpages/fire/components/fire-assumptions.vue](../packages/frontend/src/pages/analytics/subpages/fire/components/fire-assumptions.vue) |
| stat-card | 1 | [pages/import-export/ofx-import/components/done-step.vue](../packages/frontend/src/pages/import-export/ofx-import/components/done-step.vue); [pages/import-export/ofx-import/components/review-step.vue](../packages/frontend/src/pages/import-export/ofx-import/components/review-step.vue) |
| status-badge | 1 | [pages/accounts/integrations/details.vue](../packages/frontend/src/pages/accounts/integrations/details.vue); [pages/budget/components/period-picker.vue](../packages/frontend/src/pages/budget/components/period-picker.vue) |
| status-indicator | 1 | [pages/import-export/components/column-mapping-step/index.vue](../packages/frontend/src/pages/import-export/components/column-mapping-step/index.vue); [pages/import-export/components/import-results-step/index.vue](../packages/frontend/src/pages/import-export/components/import-results-step/index.vue) |
| switch | 1 | [pages/records/root.vue](../packages/frontend/src/pages/records/root.vue); [pages/automations/editor.vue](../packages/frontend/src/pages/automations/editor.vue) |
| tabs | 4 | [pages/loans/detail.vue](../packages/frontend/src/pages/loans/detail.vue); [pages/accounts/vehicle-details.vue](../packages/frontend/src/pages/accounts/vehicle-details.vue) |
| tooltip | 5 | [pages/records/root.vue](../packages/frontend/src/pages/records/root.vue); [pages/analytics/index.vue](../packages/frontend/src/pages/analytics/index.vue) |

## Route source appendix

| Route record | Literal source component | Disposition |
| --- | --- | --- |
| `/app` | [layouts/dashboard.vue](../packages/frontend/src/layouts/dashboard.vue) | redirect, layout, guarded |
| `/dashboard` | [pages/dashboard/dashboard.vue](../packages/frontend/src/pages/dashboard/dashboard.vue) | screen |
| `/accounts` | [pages/accounts/accounts.vue](../packages/frontend/src/pages/accounts/accounts.vue) | screen |
| `/account/:id` | [pages/account/account.vue](../packages/frontend/src/pages/account/account.vue) | screen |
| `/accounts/inventory` | [pages/accounts/inventory.vue](../packages/frontend/src/pages/accounts/inventory.vue) | screen |
| `/accounts/vehicles/:id` | [pages/accounts/vehicle-details.vue](../packages/frontend/src/pages/accounts/vehicle-details.vue) | screen |
| `/accounts/integrations` | — | redirect |
| `/accounts/integrations/:connectionId` | [pages/accounts/integrations/details.vue](../packages/frontend/src/pages/accounts/integrations/details.vue) | historical detail |
| `/loans` | [pages/loans/index.vue](../packages/frontend/src/pages/loans/index.vue) | screen |
| `/loans/:id` | [pages/loans/detail.vue](../packages/frontend/src/pages/loans/detail.vue) | screen |
| `/investments` | [pages/investments/investments.vue](../packages/frontend/src/pages/investments/investments.vue) | screen |
| `/portfolios/:portfolioId` | [pages/portfolios/portfolio-detail.vue](../packages/frontend/src/pages/portfolios/portfolio-detail.vue) | screen |
| `/portfolios/:portfolioId/import-transactions` | [pages/portfolios/transactions-import/page.vue](../packages/frontend/src/pages/portfolios/transactions-import/page.vue) | screen |
| `/venture` | [pages/venture/venture.vue](../packages/frontend/src/pages/venture/venture.vue) | screen |
| `/venture/platforms` | [pages/venture/platforms.vue](../packages/frontend/src/pages/venture/platforms.vue) | screen |
| `/venture/deals/:dealId` | [pages/venture/deal-detail.vue](../packages/frontend/src/pages/venture/deal-detail.vue) | screen |
| `/analytics` | [pages/analytics/index.vue](../packages/frontend/src/pages/analytics/index.vue) | layout |
| `/analytics/trends-comparison` | [pages/analytics/subpages/annual-overview/index.vue](../packages/frontend/src/pages/analytics/subpages/annual-overview/index.vue) | screen |
| `/analytics/cash-flow` | [pages/analytics/subpages/cash-flow/index.vue](../packages/frontend/src/pages/analytics/subpages/cash-flow/index.vue) | screen |
| `/analytics/net-worth-history` | [pages/analytics/subpages/net-worth-history/index.vue](../packages/frontend/src/pages/analytics/subpages/net-worth-history/index.vue) | screen |
| `/analytics/fire` | [pages/analytics/subpages/fire/index.vue](../packages/frontend/src/pages/analytics/subpages/fire/index.vue) | screen |
| `/analytics/net-worth-drivers` | [pages/analytics/subpages/net-worth-drivers/index.vue](../packages/frontend/src/pages/analytics/subpages/net-worth-drivers/index.vue) | screen |
| `/analytics/investment-contributions` | [pages/analytics/subpages/investment-contributions/index.vue](../packages/frontend/src/pages/analytics/subpages/investment-contributions/index.vue) | screen |
| `/analytics/pivot-report` | [pages/analytics/subpages/pivot-report/index.vue](../packages/frontend/src/pages/analytics/subpages/pivot-report/index.vue) | screen |
| `/analytics/investment-calculator` | [pages/analytics/subpages/investment-calculator/index.vue](../packages/frontend/src/pages/analytics/subpages/investment-calculator/index.vue) | screen |
| `/budget` | [pages/budget/budget.vue](../packages/frontend/src/pages/budget/budget.vue) | screen |
| `/budget/:planId` | [pages/budget/budget-plan.vue](../packages/frontend/src/pages/budget/budget-plan.vue) | screen |
| `/planned` | [pages/planned/index.vue](../packages/frontend/src/pages/planned/index.vue) | redirect, layout |
| `/planned/recurring-payments` | [pages/planned/subscriptions/index.vue](../packages/frontend/src/pages/planned/subscriptions/index.vue) | screen |
| `/planned/recurring-payments/:id` | [pages/planned/subscriptions/subscription-details.vue](../packages/frontend/src/pages/planned/subscriptions/subscription-details.vue) | screen |
| `/planned/trackers` | [pages/trackers/trackers.vue](../packages/frontend/src/pages/trackers/trackers.vue) | screen |
| `/planned/trackers/:id` | [pages/trackers/trackers-info/index.vue](../packages/frontend/src/pages/trackers/trackers-info/index.vue) | screen |
| `/goals` | [pages/goals/goals.vue](../packages/frontend/src/pages/goals/goals.vue) | screen |
| `/goals/:goalId` | [pages/goals/goal-details.vue](../packages/frontend/src/pages/goals/goal-details.vue) | screen |
| `/planned/subscriptions` | — | redirect |
| `/planned/subscriptions/:id` | — | redirect |
| `/transactions` | [pages/records/root.vue](../packages/frontend/src/pages/records/root.vue) | screen |
| `/transactions/trash` | [pages/transactions-trash/index.vue](../packages/frontend/src/pages/transactions-trash/index.vue) | screen |
| `/transaction-groups` | [pages/transaction-groups/index.vue](../packages/frontend/src/pages/transaction-groups/index.vue) | screen |
| `/transactions/optimizations` | [pages/optimizations/index.vue](../packages/frontend/src/pages/optimizations/index.vue) | screen |
| `/transactions/optimizations/transfers` | [pages/optimizations/transfers/index.vue](../packages/frontend/src/pages/optimizations/transfers/index.vue) | screen |
| `/transactions/optimizations/ai-categorization` | [pages/optimizations/ai-categorization/index.vue](../packages/frontend/src/pages/optimizations/ai-categorization/index.vue) | screen |
| `/transactions/optimizations/reconciliation` | [pages/optimizations/reconciliation/index.vue](../packages/frontend/src/pages/optimizations/reconciliation/index.vue) | screen |
| `/transactions/automations` | [pages/automations/index.vue](../packages/frontend/src/pages/automations/index.vue) | screen |
| `/transactions/automations/new` | [pages/automations/editor.vue](../packages/frontend/src/pages/automations/editor.vue) | screen |
| `/transactions/automations/:id` | [pages/automations/editor.vue](../packages/frontend/src/pages/automations/editor.vue) | screen |
| `/settings` | [pages/settings/settings.vue](../packages/frontend/src/pages/settings/settings.vue) | layout |
| `/settings/categories` | [pages/settings/subpages/categories/index.vue](../packages/frontend/src/pages/settings/subpages/categories/index.vue) | screen |
| `/settings/plan-billing` | [pages/settings/subpages/plan-billing/index.vue](../packages/frontend/src/pages/settings/subpages/plan-billing/index.vue) | guarded |
| `/settings/tags` | [pages/settings/subpages/tags/index.vue](../packages/frontend/src/pages/settings/subpages/tags/index.vue) | screen |
| `/settings/payees` | [pages/settings/subpages/payees/index.vue](../packages/frontend/src/pages/settings/subpages/payees/index.vue) | redirect, layout |
| `/settings/payees/manage` | [pages/settings/subpages/payees/pages/manage.vue](../packages/frontend/src/pages/settings/subpages/payees/pages/manage.vue) | screen |
| `/settings/payees/settings` | [pages/settings/subpages/payees/pages/settings.vue](../packages/frontend/src/pages/settings/subpages/payees/pages/settings.vue) | screen |
| `/settings/payees/:id` | [pages/settings/subpages/payees/detail.vue](../packages/frontend/src/pages/settings/subpages/payees/detail.vue) | screen |
| `/settings/currencies` | [pages/settings/subpages/currencies/index.vue](../packages/frontend/src/pages/settings/subpages/currencies/index.vue) | screen |
| `/settings/accounts` | [pages/settings/subpages/accounts-groups/index.vue](../packages/frontend/src/pages/settings/subpages/accounts-groups/index.vue) | screen |
| `/settings/data-management` | [pages/settings/subpages/data-management/index.vue](../packages/frontend/src/pages/settings/subpages/data-management/index.vue) | redirect, layout |
| `/settings/data-management/import` | [pages/settings/subpages/data-management/pages/import.vue](../packages/frontend/src/pages/settings/subpages/data-management/pages/import.vue) | screen |
| `/settings/data-management/export` | [pages/settings/subpages/data-management/pages/export.vue](../packages/frontend/src/pages/settings/subpages/data-management/pages/export.vue) | screen |
| `/settings/data-management/export/configure` | [pages/settings/subpages/data-management/pages/export-configure.vue](../packages/frontend/src/pages/settings/subpages/data-management/pages/export-configure.vue) | screen |
| `/settings/data-management/import/csv` | [pages/import-export/csv-import.vue](../packages/frontend/src/pages/import-export/csv-import.vue) | screen |
| `/settings/data-management/import/text-source` | [pages/import-export/statement-parser/index.vue](../packages/frontend/src/pages/import-export/statement-parser/index.vue) | screen |
| `/settings/data-management/import/ynab` | [pages/import-export/ynab-import/index.vue](../packages/frontend/src/pages/import-export/ynab-import/index.vue) | screen |
| `/settings/data-management/import/budget-bakers-wallet` | [pages/import-export/budget-bakers-wallet-import/index.vue](../packages/frontend/src/pages/import-export/budget-bakers-wallet-import/index.vue) | screen |
| `/settings/data-management/import/ms-money` | [pages/import-export/ms-money-import/index.vue](../packages/frontend/src/pages/import-export/ms-money-import/index.vue) | screen |
| `/settings/data-management/import/ofx` | [pages/import-export/ofx-import/index.vue](../packages/frontend/src/pages/import-export/ofx-import/index.vue) | screen |
| `/settings/data-management/import/history` | [pages/import-export/import-history/index.vue](../packages/frontend/src/pages/import-export/import-history/index.vue) | screen |
| `/settings/appearance` | [pages/settings/subpages/appearance/index.vue](../packages/frontend/src/pages/settings/subpages/appearance/index.vue) | screen |
| `/settings/language` | [pages/settings/subpages/language/index.vue](../packages/frontend/src/pages/settings/subpages/language/index.vue) | screen |
| `/settings/general` | [pages/settings/subpages/general/index.vue](../packages/frontend/src/pages/settings/subpages/general/index.vue) | screen |
| `/settings/admin` | [pages/settings/subpages/admin/index.vue](../packages/frontend/src/pages/settings/subpages/admin/index.vue) | screen |
| `/settings/ai` | [pages/settings/subpages/ai/index.vue](../packages/frontend/src/pages/settings/subpages/ai/index.vue) | redirect, layout |
| `/settings/ai/features` | [pages/settings/subpages/ai/pages/features.vue](../packages/frontend/src/pages/settings/subpages/ai/pages/features.vue) | screen |
| `/settings/ai/models` | [pages/settings/subpages/ai/pages/models.vue](../packages/frontend/src/pages/settings/subpages/ai/pages/models.vue) | screen |
| `/settings/ai/connected-apps` | [pages/settings/subpages/ai/pages/connected-apps.vue](../packages/frontend/src/pages/settings/subpages/ai/pages/connected-apps.vue) | screen |
| `/settings/ai/keys` | — | redirect |
| `/settings/ai/endpoints` | — | redirect |
| `/settings/security` | [pages/settings/subpages/security/index.vue](../packages/frontend/src/pages/settings/subpages/security/index.vue) | redirect, layout |
| `/settings/security/login-methods` | [pages/settings/subpages/security/pages/login-methods.vue](../packages/frontend/src/pages/settings/subpages/security/pages/login-methods.vue) | screen |
| `/settings/security/sessions` | [pages/settings/subpages/security/pages/sessions.vue](../packages/frontend/src/pages/settings/subpages/security/pages/sessions.vue) | screen |
| `/settings/security/password` | [pages/settings/subpages/security/pages/password.vue](../packages/frontend/src/pages/settings/subpages/security/pages/password.vue) | screen |
| `/settings/security/danger` | [pages/settings/subpages/security/pages/danger-zone.vue](../packages/frontend/src/pages/settings/subpages/security/pages/danger-zone.vue) | screen |
| `/settings/ai-integrations` | — | redirect |
| `/settings/shared-with-me` | [pages/shared-with-me/shared-with-me.vue](../packages/frontend/src/pages/shared-with-me/shared-with-me.vue) | screen |
| `/settings/household` | [pages/settings/subpages/household/index.vue](../packages/frontend/src/pages/settings/subpages/household/index.vue) | screen |
| `/auth` | [layouts/auth.vue](../packages/frontend/src/layouts/auth.vue) | redirect, layout |
| `/sign-in` | [pages/auth/login.vue](../packages/frontend/src/pages/auth/login.vue) | guarded |
| `/sign-up` | [pages/auth/register.vue](../packages/frontend/src/pages/auth/register.vue) | guarded |
| `/verify-email` | [pages/auth/verify-email.vue](../packages/frontend/src/pages/auth/verify-email.vue) | screen |
| `/forgot-password` | [pages/auth/forgot-password.vue](../packages/frontend/src/pages/auth/forgot-password.vue) | screen |
| `/reset-password` | [pages/auth/reset-password.vue](../packages/frontend/src/pages/auth/reset-password.vue) | screen |
| `/welcome` | [pages/auth/welcome.vue](../packages/frontend/src/pages/auth/welcome.vue) | guarded |
| `/auth/callback` | [pages/auth/oauth-callback.vue](../packages/frontend/src/pages/auth/oauth-callback.vue) | screen |
| `/oauth/authorize` | [pages/auth/oauth-authorize.vue](../packages/frontend/src/pages/auth/oauth-authorize.vue) | screen |
| `/` | — | redirect |
| `/:pathMatch(.*)*` | [pages/not-found/not-found.vue](../packages/frontend/src/pages/not-found/not-found.vue) | screen |
