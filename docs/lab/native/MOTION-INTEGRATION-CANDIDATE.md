# Native motion + web parity expansion candidate

Status: **IMPLEMENTATION CANDIDATE — not owner accepted; owner authorized a synthetic APK trial after tests**.
Isolated integration branch based on preview 3b167801f6b3f0ac58f3e5aead378a7b5d4a454b; web
oracle 3f19afa12a51723886f3807238986538edc23b91. Original preview/native
branches and main are untouched. This branch's workflow now gates a signed, optimized, one-off sample APK on exact-revision host tests and preview evidence.

## Design and research

Apple WWDC25 [Meet Liquid Glass](https://developer.apple.com/videos/play/wwdc2025/219/)
and [Motion HIG](https://developer.apple.com/design/human-interface-guidelines/motion)
explain interaction-linked optical change and spring-like motion, not arbitrary
ornament. [Android AGSL](https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl)
and [Compose GraphicsLayer](https://developer.android.com/reference/kotlin/androidx/compose/ui/graphics/layer/GraphicsLayer)
guide the separate Android dock experiment. No Apple assets or proprietary API
ported. API 33 hardware-only, one content display list and one small sampled
lens, software/older API and reduced motion fallback; no bitmap readback or
dependency upgrade. Need physical optical and perf validation. Modal uses the
existing single dim/blur, not a nested full-screen lens.
D039/D040 neutral palette, 16dp/12dp grid, 61dp detached Add, single adaptive
pill, finger-driven horizontal scrubbing with release-only selection, pressed rim lighting, continuous labels, exact nominal roll, bounded content reveal and
direct editable amount retained. Actual preview exposed a mis-centered editable amount; the follow-up uses measured text and a bounded editable run, with an explicit geometry regression. This is a candidate, not design acceptance.

## Source-backed synthetic scope

The old core fixture digest remains a mandatory assertion. New deterministic
fixture extension maps the existing web simulation's 575 metadata rows
(572 actual + 3 planned), 14 payees, 5 tags, 2 groups, 8 budget lines, 3 goals,
3 trackers. Core balance Rp101,288,000. No actual records, backend, auth or
persistence touched. Date, planned mode, payees, tags, references, create more,
edit/delete/one-step undo, category split with unallocated remainder, stable-ID journal filters, and planning/catalog views
now use the synthetic ledger. Transfer legs remain atomic. Category splits follow the existing backend partial allocation contract: no transfer splits, at most ten unique category allocations, positive whole IDR, remaining amount on the primary category; category analytics do not double count. The 18 original
widget IDs are available in the session layout editor; size/order/add/remove
are live; summaries are fixture-derived. FIRE's original entitlement/settings
are absent. Some widget-specific options and advanced report detail are still
not equivalent to web. No claim of full widget parity.

## Explicit blockers

- Full transaction parity: multiple payment accounts, attachments, refund/link reconciliation, automation, location, FX and permissions still require actual contracts. Local date/time and HTTP(S) link editing are available in the synthetic model; production timezone and data contracts are not verified.
- Full web route parity: account and group management/sharing, loans, vehicles,
  investments, venture, complete goal/tracker/budget editing, plans/scheduled
  processing, APIs, authentication, settings, import/export and jobs.
- No persistent dashboard preference; session layout only. Taxes uses local
  category selection and recorded payments, not a tax estimate. FIRE is not
  a working calculator. The catalog has legitimate fixture empty states.
- The first candidate (61c0ebb) compiled app and unit test Kotlin in Actions; host tests were blocked by Maven Central HTTP 429 for the pinned Robolectric runtime. The split candidate (8b09f6a) passed all 35 host tests and produced 17 synthetic captures; exact preview run 49672012420, manifest verified. Later gesture and geometry commits require separate verification. Android compilation and Robolectric host screenshot evidence must be judged
  from exact commit CI; compile errors are not release-ready. Physical 120Hz,
  TalkBack, iOS, true material parity, and owner approval are OPEN.
- Owner authorized an APK trial; build only after exact host tests pass. Not release or maintenance acceptance. No main merge or production connection.

## Folio reconstruction
Separate page title/period, balance trend folio, paired spending donut and recurring cost card, grouped journal, account details and month charts. Local theme and language selection, account creation (zero opening balance), duplicate and trash/restore. The expanded directory retains named feature routes; unavailable online modules are labeled rather than masquerading as working features. The pinned host-only Robolectric runtime uses the official Google Cloud Maven Central mirror after repeated HTTP 429.
