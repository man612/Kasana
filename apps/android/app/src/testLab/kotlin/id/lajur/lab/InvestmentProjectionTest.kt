package id.lajur.lab

import id.lajur.mobile.InvestmentProjectionParams
import id.lajur.mobile.projectInvestment
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class InvestmentProjectionTest {
    private fun params(initial:Double=1_000_000.0,monthly:Double=100_000.0,years:Int=10,rate:Double=10.0,inflation:Double=3.0) =
        InvestmentProjectionParams(initial,monthly,years,rate,inflation)

    @Test fun matchesWebMonthlyRecurrenceAndInflation() {
        val p=requireNotNull(projectInvestment(params()))
        // Independent JS recurrence, from use-projection-calc.ts (120 months).
        assertEquals(121,p.points.size)
        assertEquals(120,p.final.month)
        assertEquals(22_580_128.13150341,p.final.nominal,.01)
        assertEquals(16_801_735.940240044,p.final.real,.01)
        assertEquals(13_000_000.0,p.final.totalInvested,.01)
        assertEquals(12_000_000.0,p.totalContributions,.01)
        assertEquals(9_580_128.13150341,p.nominalGrowth,.01)
    }

    @Test fun zeroYearsZeroRatesAndZeroCapital() {
        val p=requireNotNull(projectInvestment(params(rate=0.0,inflation=0.0)))
        assertEquals(p.final.totalInvested,p.final.nominal,0.0)
        assertEquals(p.final.nominal,p.final.real,0.0)
        val zero=requireNotNull(projectInvestment(params(years=0)))
        assertEquals(1,zero.points.size)
        assertEquals(1.0,zero.realMultiplier,0.0)
        assertEquals(0.0,zero.totalContributions,0.0)
        val empty=requireNotNull(projectInvestment(params(initial=0.0,monthly=0.0)))
        assertEquals(0.0,empty.realMultiplier,0.0)
        assertEquals(0.0,empty.final.real,0.0)
    }

    @Test fun lossesAndNativeSafeBounds() {
        val p=requireNotNull(projectInvestment(params(monthly=0.0,years=1,rate=-10.0,inflation=0.0)))
        assertEquals(900_000.0,p.final.nominal,.01)
        assertTrue(p.realGrowth<0)
        assertNull(projectInvestment(params(initial=-1.0)))
        assertNull(projectInvestment(params(years=101)))
        assertNull(projectInvestment(params(rate=-100.0)))
        assertNull(projectInvestment(params(rate=Double.NaN)))
        assertNull(projectInvestment(params(inflation=16.0)))
        assertNull(projectInvestment(params(initial=999_999_999_999.0,years=100,rate=100.0)))
    }

    @Test fun seedUsesNonTransferHistoryAndClampsNegative() {
        val ledger=parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())
        val months=ledger.months.take(6).map { month -> month.entries.filter{it.transfer==null}.sumOf{it.signed} }
        val expected=kotlin.math.round(months.average().coerceAtLeast(0.0)).toLong()
        // Whole-IDR rounding differs only at a half-IDR tie.
        assertTrue(kotlin.math.abs(expected-ledger.averageContribution(6))<=1L)
        val expenseOnly=ledger.copy(entries=ledger.entries.filter{it.signed<0 && it.transfer==null})
        assertEquals(0L,expenseOnly.averageContribution(12))
    }
}
