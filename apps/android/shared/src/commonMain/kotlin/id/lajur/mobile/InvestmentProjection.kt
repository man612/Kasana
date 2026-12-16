package id.lajur.mobile

import kotlin.math.pow

// Port of the existing web use-projection-calc.ts. Projection values are estimates,
// never ledger/API write units. Round only in the presentation layer.
// A native bound prevents unrepresentable display sums and unbounded allocations.
data class InvestmentProjectionParams(
    val initialBalance: Double, val monthlyContribution: Double, val years: Int,
    val annualReturn: Double, val annualInflation: Double
)
data class InvestmentProjectionPoint(val month: Int, val nominal: Double, val real: Double, val totalInvested: Double)
data class InvestmentProjection(
    val params: InvestmentProjectionParams, val points: List<InvestmentProjectionPoint>
) {
    val final get() = points.last()
    val totalContributions get() = final.totalInvested - params.initialBalance
    val nominalGrowth get() = final.nominal - final.totalInvested
    val realGrowth get() = final.real - final.totalInvested
    val realMultiplier get() = if(final.totalInvested > 0.0) final.real / final.totalInvested else 0.0
}

fun projectInvestment(params: InvestmentProjectionParams): InvestmentProjection? {
    val (initial, contribution, years, annualReturn, annualInflation) = params
    if (!initial.isFinite() || initial !in 0.0..999_999_999_999.0 ||
        !contribution.isFinite() || contribution !in 0.0..999_999_999_999.0 ||
        years !in 0..100 || !annualReturn.isFinite() || annualReturn !in -99.99..100.0 ||
        !annualInflation.isFinite() || annualInflation !in 0.0..15.0) return null
    val monthly = (1 + annualReturn / 100).pow(1.0 / 12.0) - 1
    var nominal = initial
    val points = ArrayList<InvestmentProjectionPoint>(years * 12 + 1)
    points += InvestmentProjectionPoint(0, initial, initial, initial)
    for (m in 1..(years * 12)) {
        nominal = nominal * (1 + monthly) + contribution
        val invested = initial + contribution * m
        val real = nominal / (1 + annualInflation / 100).pow(m / 12.0)
        // Keep whole-IDR display within exactly representable numeric magnitudes.
        if (!nominal.isFinite() || !invested.isFinite() || !real.isFinite() ||
            maxOf(nominal, invested, real) > 9_000_000_000_000_000.0) return null
        points += InvestmentProjectionPoint(m, nominal, real, invested)
    }
    return InvestmentProjection(params, points)
}
