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
