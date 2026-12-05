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
