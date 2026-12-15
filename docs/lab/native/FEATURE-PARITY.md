# Native coverage and contract boundaries

Source audit baseline: fffd7b52a8b935c7c27cc2724a8d18eec430648e. This is a
family-level map, not a count of screens or claims of parity. Keep source
implementation, synthetic test, isolated HTTP/database evidence and real
device behavior separate.

| Surface | Existing contract owner | Candidate scope / what remains |
| --- | --- | --- |
| Shell, navigation, insets, Dashboard | Vue route tree and guards; dashboard widget registry and persisted layout | Four destinations and direct Add are the first slice. Role-gated destinations, saved layout and customization of all 18 widgets require separate coverage. No resetting existing preferences. |
| Accounts and identity | Account, account group, currencies and share clients; backend ownership | Lab account overview and selection are fixture-only. Permissions, groups, sharing, FX, credit, portfolios, loans, inventory, vehicles and venture remain unverified. |
| Journal, editor and data mutation | Transaction API, schemas and services; Money; related permission paths | Lab income/expense/transfer intents only. Retain grouping, search, pagination, saved views, planned, payment legs, splits, refund, attachments, linked entities, automation, reconciliation, bulk, trash/undo, Create More and dirty-draft handling. Lab save is not persisted transaction proof. |
| Analytics | Stats clients, signed amounts, report types, dates and period filters | One slice can chart the fixture but does not imply parity for trends, cash flow, net worth history, FIRE, net worth drivers, investment contributions, pivot or investment calculator. Missing points remain distinct from zero; forecasts distinct from actual values. |
| Planning | Budget plans, goals, trackers, subscriptions and planned records APIs | Dashboard digest does not imply full native views, redesign or write parity. |
| Import, export and jobs | CSV, OFX/QFX, MS Money, YNAB, Budget Bakers, statement, export, batch and job APIs | No integration in the lab. Test supported formats, fields, duplicate review, pending jobs, transactional failure, permissions and undo before promotion. |
| Authentication and settings | Better Auth, user preferences, session/passkey and security endpoints | No real login, auth transport, endpoint selection, telemetry or runtime permission needed for the synthetic app. Current web supports cookies, email/password, Google and passkeys. Do not reuse mobile redirect assumptions by analogy. |
| Entitlements, admin and tools | Backend feature access, share, billing, admin, attachments, MCP and AI interfaces | Not authorized to change semantics; visibility, read/write capabilities and privacy must be proved before sharing production access. |
| Removed or inactive | Pre-release policy and canonical maintenance receipts | Historical backup/restore and retired providers stay OWNER_SCOPE_REMOVED; Lunch Flow stays inactive. Ordinary import/export/undo/refunds stay retained. |

## Exact financial and session seam

- [Route](../../../packages/backend/src/routes/transactions.route.ts) applies
  session auth and currency-transition guards. The attachment upload route has
  its own authorized path and bounds; it must not become a general write route.
- [Create/update schemas](../../../packages/backend/src/controllers/transactions.controller/schemas.ts)
  use positive magnitudes as appropriate, direction/type and transfer nature,
  existing record IDs, per-mode destination/category/FX and valid optional
  details. Characterize omitted, null and empty collection separately per
  endpoint; do not put defaults into update payloads merely for serialization.
- [Money](../../../packages/backend/src/common/types/money.ts) converts
  database cent integers to decimal; HALF_UP is used at its explicit rounding
  boundary. Transaction API decimal numbers and investment precision strings
  are not interchangeable. Kotlin should preserve precision using BigDecimal
  from the wire representation or verified integral units, not binary floats.
  Chart coordinates may be floating-point only after values are computed.
- [Create service](../../../packages/backend/src/services/transactions/create-transaction.ts)
  has an account authorization boundary and transactional write ownership.
  A local fixture cannot substitute for proof of atomic opposite transfer legs,
  ownership handling, shared write authorization or persisted balances.
- [API transport](../../../packages/frontend/src/api/_api.ts),
  [Vue auth client](../../../packages/frontend/src/lib/auth-client.ts) and
  [server auth config](../../../packages/backend/src/config/auth.ts) distinguish
  authenticated sessions, locale, feature access and transient availability.
  Android integration needs a reviewed TLS/origin/callback/session approach,
  cancellation and actor identity before applying a delayed response, and cache
  eviction for logout or account switch. No live connection is authorized.

## G-N5 evidence required before integration

1. Cross-language golden data: decimal/malformed/overflow, IDR formatting,
   currency scale, cent rounding, FX/date/time zone, transfer, partial refund,
   split sums, investment precision, and absent versus explicit update fields.
2. Run through actual HTTP and isolated DB: normal plus read-only/foreign
   account, expired session, network recovery, permission change, overlapping
   response, fast repeated submission and rollback. Verify rows and balances
   independently of the response/shown toast.
3. Review backup, logs, screenshots and memory/persistence on logout, process
   death and account switching. No automatic retry of an uncertain write
   without an idempotency contract. No raw financial data or secrets in traces.
4. Track regression witnesses against the exact candidate SHA. Existing web
   tests and offline lab navigation do not close the Android integration gate.
