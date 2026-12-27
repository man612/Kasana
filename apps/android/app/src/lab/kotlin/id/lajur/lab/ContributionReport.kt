package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth

internal data class CapitalPeriod(val from: YearMonth, val through: YearMonth, val amounts: Map<String, Long>) {
    val net = amounts.values.fold(0L) { a,b -> Math.addExact(a,b) }
}
internal data class ContributionReport(
    val periods: List<CapitalPeriod>, val previousStart: LocalDate, val previousEnd: LocalDate,
    val previous: Long, val savings: BigInteger
) {
    val net = periods.fold(0L) { sum,p -> Math.addExact(sum,p.net) }
    val share = contributionPercent(net.toBigInteger(),savings)
    val change = contributionPercent(net.toBigInteger()-previous.toBigInteger(),previous.toBigInteger().abs())
}

// Integer percentages with ties toward positive infinity, as in Math.round.
// No percentages for a zero base or for non-positive savings.
internal fun contributionPercent(numerator: BigInteger, base: BigInteger): BigInteger? {
    if (base.signum() <= 0) return null
    val scaled = numerator * 200.toBigInteger() + base
    val divisor = base + base
    val parts = scaled.divideAndRemainder(divisor)
    return if (parts[1].signum()<0) parts[0]-BigInteger.ONE else parts[0]
}

internal fun Ledger.capitalReport(ids: Set<String>, span: Int, quarters: Boolean): ContributionReport {
    require(span in 1..12 && ids.all { portfolio(it)!=null })
    val selected=catalog.portfolios.filter { it.enabled && (ids.isEmpty() || it.id in ids) }
    val first=YearMonth.from(asOf).minusMonths(span-1L)
    val previousStart=first.minusMonths(span.toLong()).atDay(1)
    val previousEnd=asOf.minusMonths(span.toLong())
    val byMonth=List(span) { first.plusMonths(it.toLong()) }.associateWith {
        selected.associate { p -> p.id to BigInteger.ZERO }.toMutableMap()
    }
    var previous=BigInteger.ZERO
    for (p in selected) for (event in p.events) {
        val value=when(event.kind) {
            PortfolioEventKind.Deposit -> event.amount.toBigInteger()
            PortfolioEventKind.Withdraw -> -event.amount.toBigInteger()
            else -> continue
        }
        if (event.date in previousStart..previousEnd) previous+=value
        val row=byMonth[YearMonth.from(event.date)] ?: continue
        if (event.date<=asOf) row[p.id]=row.getValue(p.id)+value
    }
    val groups=byMonth.keys.groupBy { if (quarters) it.withMonth((it.monthValue-1)/3*3+1) else it }
    val periods=groups.values.map { window ->
        CapitalPeriod(window.first(),window.last(),selected.associate { p ->
            p.id to window.fold(BigInteger.ZERO) { sum,m -> sum+byMonth.getValue(m).getValue(p.id) }.checkedBookLong()
        })
    }
    val savings=months.take(span).fold(BigInteger.ZERO) { sum,m -> sum+m.income.toBigInteger()-m.expense.toBigInteger() }
    return ContributionReport(periods,previousStart,previousEnd,previous.checkedBookLong(),savings)
}

@Composable internal fun CapitalBreakdown(report: ContributionReport, portfolios: List<Portfolio>) {
    val s=style
    var expanded by remember(report) { mutableStateOf<YearMonth?>(null) }
    Card {
        Label(s("Periode sebelumnya","Previous period"),14,true)
        Label(s.day(report.previousStart)+" "+report.previousStart.year+" – "+
            s.day(report.previousEnd)+" "+report.previousEnd.year,13,color=s.muted)
        FittedRollingMoney(report.previous,21)
        if(!s.masked)Label(report.change?.let { s("Perubahan · ","Change · ")+it+"%" }
            ?: s("Nilai awal nol, persentase tidak tersedia.","Zero baseline. No percentage available."),13,color=s.muted)
        Hairline()
        Label(s("Sisa arus kas jurnal","Journal cash surplus"),14,true)
        Label(s.grossMoney(report.savings),17,true)
        if(!s.masked)Label(report.share?.let { s("Setoran bersih terhadap surplus · ","Net contributions vs surplus · ")+it+"%" }
            ?: s("Tanpa surplus, rasio tidak dihitung.","No surplus to compare against."),13,color=s.muted)
        Label(s("Perbandingan saja. Dana portofolio dicatat terpisah dari jurnal.",
            "For comparison only. Portfolio funding is recorded separately from the journal."),12,color=s.muted)
    }
    CatalogGroup {
        for ((i,p) in report.periods.asReversed().withIndex()) {
            if(i>0)SheetRule()
            val title=if(p.from==p.through)s.month(p.from) else s.month(p.from)+" – "+s.month(p.through)
            val previous=report.periods.getOrNull(report.periods.lastIndex-i-1)?.net
            val delta=if(!s.masked && previous!=null && previous>0 && p.net>0)
                contributionPercent((p.net-previous).toBigInteger(),previous.toBigInteger()) else null
            val open=expanded==p.from
            CatalogRow(title,delta?.let { s("Dari periode lalu · ","From previous · ")+it+"%" },p.net,
                modifier=Modifier.testTag("capital-"+p.from),open={expanded=if(open)null else p.from})
            if(open) Column(Modifier.fillMaxWidth().padding(start=12.dp)) {
                for(portfolio in portfolios) {
                    val amount=p.amounts[portfolio.id] ?: continue
                    CatalogRow(portfolio.name,amount=amount,modifier=Modifier.testTag("capital-source-"+portfolio.id))
                }
            }
        }
    }
}
