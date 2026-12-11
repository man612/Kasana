# G2.4 source hygiene dispositions

Baseline: [cf06a43](https://github.com/man612/Kasana/tree/cf06a43b9ff2cc3c57daa896d5540079482622ba), tree bda8557fede694b668aa972e52c18ff179fa663f. See the [maintenance roadmap](MAINTENANCE-PRIORITIES.md) and [repository hygiene](REPOSITORY-HYGIENE.md). This records specific removals and explicit retention decisions, not proof that every retained file is live or that public release is approved.

## Measurement

- Baseline source inventory: 5,474 tracked files across the application packages, 3,459 source candidates, 940 frontend Vue candidates, and three identical-source groups (dialog/sheet wrapper, trigger, close). These groups are separate primitive entry points; deliberate ownership is covered by the [foundation inventory](UI-FOUNDATION-INVENTORY.md). Broader token-clone semantics remain G2.3.
- Frontend default Knip reported 18 files, 10 exports, 3 exported types and 4 enum members. Expanded audit reported 18 files, 36 exports, 6 exported types and 4 enum members. Expanded comparison after this change reports 14 files, 36 exports, 6 types and 4 enum members. Analyzer warnings are inputs for review, not orders to delete code.
- [Source inventory](../scripts/audit-source-inventory.mjs), [UI references](../packages/frontend/scripts/audit-ui-references.mjs), [Docs anchors](../scripts/check-doc-links.mjs), [locale inventory](../scripts/check-locale-inventory.mjs), and [public identity](../scripts/check-public-identity.mjs) remain available and unchanged. Both application packages retain 10 locales. The 31 primitive families are reconciled in the foundation inventory.
- Tracked frontend public assets: 17 root files, 8 .well-known files, 26 images, 1 skills file. No tracked path matched dependency-install, distribution, coverage or backup/archive artifact categories in this snapshot. The change replaces neither assets nor attribution. Node's existing module-type warning when reading TypeScript locale metadata is not an unmet locale check; no manifest change to silence it.

## Expanded file findings: all 18

Paths below start at packages/frontend/src. Retained dormant files are explicitly outside this cleanup: do not treat absence of a verified route as permission to delete a financial or historical contract.

| File or group | Count | Disposition and rationale |
| --- | ---: | --- |
| pages/accounts/integrations/components/{account-selection-list,account-selection-row,account-visual-chip,integration-currency-select}.vue | 4 | Remove. Baseline references are confined to the four-file retired external-account selector chain, apart from historical documentation. No new routing or dynamic registration; shared currency/visual utilities, disconnected history, data and API unchanged. |
| components/dialogs/feedback-dialog.vue; pages/accounts/integrations/components/shared/instructions-dialog.vue | 2 | Retain. Source is consumed by repository identity/privacy checks. Non-app references are real dependencies. |
| components/accounts-relink-warning.vue; components/sync-confirmation-dialog.vue; pages/account/components/account-link-section.vue | 3 | Retain historical interfaces. The scroll-area identifier remains; account-link handles currency and balance differences. No live caller is claimed for sync confirmation. Revisit only with a defined historical account/action contract and tests. |
| components/dialogs/add-currency-dialog.vue; pages/settings/subpages/currencies/add-new-currency.vue | 2 | Retain adjacent currency mutation, store-refresh and cache-invalidating surfaces; revisit together under a separately tested currency workflow. Neither is the retired provider currency picker. |
| components/dialogs/exchange-currency-dialog.vue; components/forms/exchange-currency-form.vue; components/fields/display-currency-select.vue | 3 | Retain the dialog/form import and portfolio FX, amount/date and display-currency contract. Current route reachability is not established for every file; revisit with financial coverage, not collateral deletion. |
| components/sync-status-tooltip.vue | 1 | Retain mixed-purpose sync/error display and AI categorization progress interfaces. Revisit with both state consumers, not as provider-only onboarding. |
| components/external-link.vue; pages/accounts/integrations/components/shared/{credentials-help-trigger,instruction-step}.vue | 3 | Retain bounded low-risk helpers without asserting an active consumer. The refund form's has-external-link prop is not a component import. Revisit only as scoped UI wrapper cleanup. |

## Expanded exports, types and enum members

| Group | Count | Disposition |
| --- | ---: | --- |
| Application APIs, metadata and composables | 10 | Retain linkAccountToBankConnection, NO_CURRENCY_CODE, connectProvider, getAvailableAccounts, syncSelectedAccounts, syncConnection, addUserCurrencies, REGION_FILTER_ALL, useExchangeCurrency, useAvailableUpdate. Preserve historical account, currency/portfolio, filtering and PWA interface boundaries; active version comparison has tests. Account-link and currency/exchange source still use parts of this group, not proof every export is routed. |
| Card | 1 | Retain CardDescription as existing compound dependency boundary. |
| Combobox | 13 | Retain Combobox, ComboboxAnchor, ComboboxEmpty, ComboboxGroup, ComboboxInput, ComboboxItem, ComboboxList, ComboboxSeparator, ComboboxTrigger, ComboboxContent, ComboboxItemIndicator, ComboboxViewport, ComboboxLabel. The [tag filter](../packages/frontend/src/components/records-filters/filters/tag-filter.vue) contains positive namespace-template consumers; preserve the complete compound entry point. |
| HoverCard and RangeCalendar | 4 | Retain HoverCard, HoverCardTrigger, HoverCardContent and RangeCalendar. The [hover wrapper](../packages/frontend/src/components/common/responsive-hover-card.vue) consumes the namespace; the [date selector](../packages/frontend/src/components/lib/ui/date-selector/date-selector-day-panel.vue) imports the calendar directly. |
| Select and Sheet | 8 | Retain SelectGroup, SelectItemText, SelectLabel, SelectSeparator, SheetClose, SheetFooter, SheetHeader, SheetTrigger as compound entry points. A reported barrel export is not an unused component. |
| Exported types | 6 | Retain AvailableAccount, PricingType, DifficultyType, DateSelectorPeriodType, DateSelectorFilterMode and TabsVariant; historical DTO/metadata and shared date/tab interfaces. |
| Enum members | 4 | Retain SyncStatus.IDLE, QUEUED, SYNCING and COMPLETED as API state vocabulary. |

## Legal and maintenance boundaries

Preserve [AGPL and upstream history](../LICENSING.md), [license text](../LICENSE), [archived CLA](upstream/CLA.md) and [branding provenance](BRANDING.md). The icon's repository history does not establish permission. No artwork ownership or public-release eligibility is asserted; record provenance or seek separate approval for replacement before making ownership claims. Do not delete generated counterparts or historical provider marks by basename.

No impact to Knip configuration, product policies, routes, API contracts, accounting precision, required tests, or protected history. The next removal requires an exact importer/route/test/operator-use check and the owning behavioral evidence. Retaining with a documented reason is legitimate even if the analyzer still reports the candidate.
