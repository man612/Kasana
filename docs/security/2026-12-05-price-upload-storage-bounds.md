# Manual price upload storage bounds — 5 December 2026

Baseline [67a62e5](https://github.com/man612/Kasana/tree/67a62e5f70dfd7c95596ee8d7c256f66fc2eb36c).
The HTTP schema previously accepted positive prices up to one trillion,
while the SecurityPricings priceClose model and creation migration use
DECIMAL(20,10). PostgreSQL allows ten integer digits and rounds excess
fractional digits before checking for overflow. A value of 10^10 or
more cannot fit this column.

Use an exclusive upper bound of 10^10 at the HTTP boundary. Keep the
existing positive-number requirement and fractional rounding behavior.
This aligns the existing numeric JSON contract with storage; it does
not widen or migrate the column, change valuation formulas, or impose
a currency-specific business limit. At the upper boundary the spacing
between representable JavaScript numbers is larger than 10^-10, so
the previous representable number below 10^10 cannot round up at
the database's ten-decimal scale.

Two HTTP/database tests cover rejected overflow mixed with valid input
(no security or price rows written) and a representable large price
below the limit persisted as a decimal string. CI must verify both.
Tiny positive prices that round to zero, arbitrary-precision input,
provider ingestion limits, and a possible future schema widening
require separate product/financial contract review.

References: [PostgreSQL numeric types](https://www.postgresql.org/docs/16/datatype-numeric.html),
[MDN Number](https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Global_Objects/Number).
No local tests, no dependency changes.

## G1.1 — No-override duplicate and concurrent write contract

PR #116 is merged at [3125b6a](https://github.com/man612/Kasana/tree/3125b6a9c4b36234b211d086c80c2cd6ab213d05).
The no-override branch formerly read existing dates, then separately
inserted the remaining rows. Two simultaneous uploads could both see
a missing date and collide on the unique index. Repeated dates in one
payload also collided. Sequelize 6.37.8 bulkCreate returns the original
instance array even when INSERT ignores conflicts, so array length is
not an inserted-row count.

Select first occurrence per timestamp in request order (the chosen
no-override policy), preserve existing database rows, then insert via
a single parameter-bound PostgreSQL statement. Reuse model-generated
UUIDs, original decimal strings, source and timestamps. Only
(securityId, date) conflicts are ignored; unrelated integrity failures
are not swallowed. Sort by timestamp to reduce lock-order inversions
among these inserts. Count actual RETURNING rows via CTE and derive
duplicates from the number of valid inputs minus inserted rows.
No update to existing price, identity or timestamps. The override path
and the existing date normalization and partial-write policy are
unchanged. This is not a universal deadlock guarantee.

New HTTP/database tests cover repeated dates with override false/default
and competing uploads for an already-established security, asserting
the real winner's value and exact counts. Parallel requests exercise
concurrency, not a forced execution interleaving. Concurrent creation of
a previously unknown shared security remains a separate contract.
No local run; CI must verify. References:
[PostgreSQL INSERT](https://www.postgresql.org/docs/16/sql-insert.html),
[transaction isolation](https://www.postgresql.org/docs/16/transaction-iso.html),
[Sequelize raw queries](https://sequelize.org/docs/v6/core-concepts/raw-queries/),
[Sequelize 6.37.8 bulkCreate](https://github.com/sequelize/sequelize/blob/v6.37.8/src/model.js).

## G1.1 — UTC daily price identity

Baseline [db63160](https://github.com/man612/Kasana/tree/db631600d35f689f8b0937be711a452bcbcfd05b).
#117 passed all 20 required checks, including 4513 backend E2E passed
and 31 skipped; it was merged. #119 remains an independent UI candidate.
The manual upload took an ISO date-only string (ECMAScript parses it
at midnight UTC) and then applied date-fns startOfDay in server-local
time. For example, in Asia/Jakarta 2026-08-27 became
2026-08-26T17:00:00Z, different from the provider daily anchor.
The TIMESTAMPTZ unique index compares instants, not calendar labels.
Reuse startOfDayUtc for the write in both override modes. The existing
exchange-rate eligibility filter remains unchanged: the historical FX
loader also uses local startOfDay, so changing range semantics or
rewriting existing data requires independent evidence/decision.

Two HTTP/database regression cases assert exact timestamp, provider
refresh deduplication, stable ID, source and value for override off/on.
Four fresh-process helper tests exercise actual UTC, Jakarta, Los
Angeles and Sydney TZ settings (Node 24 native type stripping), without
changing the global Jest timezone. The source helper import is type-only
to allow direct execution. The HTTP/database suite normally runs in UTC;
fresh-process coverage proves the shared helper, not a complete non-UTC
HTTP/database deployment.

No historical repair, FX range change, crypto intraday change, feature,
schema or dependency change. Audit existing non-midnight manual rows,
FX date storage/UI display and partial writes separately. No local run.
References: [MDN Date.parse](https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Global_Objects/Date/parse),
[date-fns startOfDay](https://date-fns.org/v4.2.0/docs/startOfDay),
[PostgreSQL date/time types](https://www.postgresql.org/docs/16/datatype-datetime.html).
