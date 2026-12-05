# Vehicle depreciation: shared rate selection and reference tests

Source reviewed at [719b9d5](https://github.com/man612/Kasana/tree/719b9d5502128b7eba35ed90bbe9b65e5f43ae06).
Frontend chart sampling and backend valuation contained duplicate annual-rate
selection. Both already use the same shared curve constants. This candidate
extracts just the rate selection into the shared vehicle module, retaining
the existing custom, slow, fast, default and tail branches.

Do not unify the complete algorithms by mechanically moving them: backend
Money uses big.js decimal arithmetic; frontend chart points use JavaScript
numbers. The separate multiplication, calendar-day proration, salvage floor,
segment anchoring, date handling and API contracts are unchanged. No change
to valuation rates, taxonomies, or accounting policies is intended.

The previous frontend parity test was a commented-out skipped scaffold.
Backend test containers do not copy the frontend package, and the frontend
test runner does not expose the backend Money alias. Rather than introduce
cross-workspace runtime dependencies or change test infrastructure, replace
that scaffold with eleven shared, synthetic reference cases. The actual
frontend timeline and actual backend Money calculation each independently
assert the same expected values. The cases cover the anchor, ordinary and
leap-year partial periods, anniversary, slow/fast, compounding, straight-line,
manual, salvage clamp and tail rate. The expectation uses an absolute
toBeCloseTo precision of five decimal digits for these test amounts;
not a production rounding rule.

This is sampled reference agreement, not proof of complete numerical parity
for arbitrary dates, currencies, extreme values, timezones, valuation
revisions or overrides. Existing tests are retained; the previous scaffold
is replaced rather than counted as a passing test. The 33 legacy skipped
transaction-form scenarios remain separately tracked.

The wider repository duplication audit is still incomplete; exact Git blob
matches and manually verified code clones are distinct measurements.
Token-based tools such as [jscpd](https://jscpd.dev/concepts/how-detection-works)
may be used in an isolated checkout with reviewed version and exclusions.
Do not install a permanent dependency, set a failing percentage threshold,
or merge automatically deduplicated financial logic just to improve a score.

References:
- [Shared vehicle constants](../packages/shared/src/types/vehicles.ts)
- [Frontend chart math](../packages/frontend/src/pages/accounts/utils/depreciation-math.ts)
- [Backend calculation](../packages/backend/src/services/vehicles/compute-vehicle-value.ts)
- [Shared synthetic reference cases](../packages/shared/src/test-fixtures/vehicle-depreciation.ts)
- [big.js decimal arithmetic](https://github.com/MikeMcl/big.js)

Require fresh frontend and backend unit tests, typecheck/build and browser
CI before merge. No local execution or production deployment is claimed.
