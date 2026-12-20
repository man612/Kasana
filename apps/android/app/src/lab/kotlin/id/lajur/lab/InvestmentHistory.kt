package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.checkedSum
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class InvestmentMark(
    val key: String, val title: String, val source: FireSource, val value: Long?,
    val gain: Long?, val markDate: LocalDate?, val missing: List<String> = emptyList()
)

// Replay only events known at the cutoff. Never backfill from later quotes or
// assume the purchase price is a market valuation. Books are external to cash.
internal fun Ledger.investmentMarks(day: LocalDate): List<InvestmentMark> {
    require(day <= asOf)
    return buildList {
        for (portfolio in catalog.portfolios) {
            if (!portfolio.enabled) continue
            val events = portfolio.events.filter { it.date <= day }
            if (events.isEmpty()) continue
            val balance = portfolio.copy(events=events).balance(day)
            val lastQuotes = events.filter { it.kind == PortfolioEventKind.Price }
                .groupBy { it.symbol }.mapValues { (_, quotes) -> quotes.maxOf { it.date } }
            val missing = balance.holdings.filter { it.price == null }.map { it.symbol }
            val oldest = balance.holdings.mapNotNull { lastQuotes[it.symbol] }.minOrNull()
            val total = balance.total
            add(InvestmentMark("p:"+portfolio.id, portfolio.name, FireSource.Portfolio, total,
                total?.let { checkedSum(it,-balance.contributions) }, oldest, missing))
        }
        for (deal in catalog.ventureDeals) {
            if (deal.investmentDate > day) continue
            val events = deal.events.filter { it.date <= day }
            if (events.isEmpty()) continue
            val state = deal.copy(events=events).metrics(day)
            if (state.status == VentureStatus.Unfunded) continue
            add(InvestmentMark("v:"+deal.id,deal.name,FireSource.Venture,state.nav,state.pnl,state.navDate))
        }
    }
}

internal fun List<InvestmentMark>.includedValue(keys: Set<String>, base: Long = 0L): Long? {
    val chosen = filter { it.key in keys }
    if (chosen.size != keys.size || chosen.any { it.value == null }) return null
    return runCatching { chosen.fold(base) { sum, item -> checkedSum(sum,requireNotNull(item.value)) } }.getOrNull()
}

@Composable
internal fun InvestmentHistory(ledger: Ledger, month: MonthView) {
    if (ledger.catalog.portfolios.isEmpty() && ledger.catalog.ventureDeals.isEmpty()) return
    val s = style
    val day = month.points.last().date
    key(ledger,day) {
        val result by produceState<Result<List<InvestmentMark>>?>(null) {
            value = withContext(Dispatchers.Default) { runCatching { ledger.investmentMarks(day) } }
        }
        val loaded = result
        when {
            loaded == null -> Label(s("Menghitung posisi…","Calculating positions…"),13,color=s.muted)
            loaded.isFailure -> Label(s("Posisi tidak bisa dihitung.","Position values unavailable."),13,color=s.red)
            else -> InvestmentChoices(loaded.getOrThrow(),month.closing)
        }
    }
}

@Composable
private fun InvestmentChoices(marks: List<InvestmentMark>, closing: Long) {
    val s = style
    var selected by rememberReading("InvestmentHistory.selected"){ mutableStateOf(emptySet<String>()) }
    var page by rememberReading("InvestmentHistory.page"){ mutableIntStateOf(0) }
    if (marks.isEmpty()) {
        Label(s("Belum ada investasi aktif pada tanggal ini.","No active investments at this date."),13,color=s.muted)
        return
    }
    val total = marks.includedValue(selected,closing)
    PanelHeading(LajurGlyph.Layers,s("Investasi terpisah","Separate investments"),selected.size.toString()+s(" dipilih"," selected"))
    Label(s("Pilih hanya aset yang belum masuk saldo rekening. Nilai memakai catatan terakhir hingga tanggal laporan.",
        "Select only assets outside account balances. Values use the last records up to the report date."),12,color=s.muted)
    CatalogGroup {
        marks.drop(page*6).take(6).forEachIndexed { i, mark ->
            if (i>0) SheetRule()
            val checked = mark.key in selected
            val date = mark.markDate
            val source = if(mark.source==FireSource.Venture) s("Usaha","Venture") else s("Portofolio","Portfolio")
            val info = when {
                mark.missing.isNotEmpty() -> s("Harga belum ada · ","Missing prices · ")+mark.missing.take(4).joinToString()
                mark.value==null -> s("Perlu valuasi terbaru","New valuation needed")
                date==null -> s("Kas","Cash")
                else -> (if(mark.source==FireSource.Venture) s("Valuasi ","Valuation ") else s("Harga tertua ","Oldest quote "))+s.day(date)+" "+date.year
            }
            val pnl = mark.gain?.let { s("\nLaba rugi ","\nGain/loss ")+s.money(it,true) }.orEmpty()
            CatalogRow(mark.title,source+" · "+info+pnl,mark.value,
                modifier=Modifier.testTag("worth-"+mark.key),selected=checked,multiple=true,
                open=if(mark.value==null) null else ({ selected=if(checked) selected-mark.key else selected+mark.key }))
        }
    }
    if (marks.size>6) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Action(s("Sebelumnya","Previous"),Modifier.weight(1f),enabled=page>0){page--}
        Action(s("Berikutnya","Next"),Modifier.weight(1f),enabled=(page+1)*6<marks.size){page++}
    }
    if (selected.isNotEmpty()) {
        if (total==null) Label(s("Nilai gabungan di luar batas.","Total outside supported range."),13,color=s.red)
        else Card {
            Label(s("Rekening + ","Accounts + ")+selected.size+s(" investasi"," investments"),13,color=s.muted,
                modifier=Modifier.testTag("worth-combined"))
            FittedRollingMoney(total,24)
            Label(s("Simulasi untuk bulan ini. Saldo asli tetap.","Preview for this month. Original balances unchanged."),12,color=s.muted)
        }
    }
}
