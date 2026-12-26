package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*

@Composable
internal fun Explorer(ledger: Ledger, offset: Int, model: LabModel) {
    val s=style
    val month=ledger.months[offset]
    var selected by remember(month) { mutableIntStateOf(month.points.lastIndex) }
    val projection=remember(ledger,month) { ledger.monthEndProjection(month) }
    RevealItem(0) { BalanceInspector(month,selected,model) { selected=it } }
    RevealItem(1) {
        Card {
            ValuePair(s.money(month.opening),Modifier.fillMaxWidth(),size=15) {
                Label(s("Awal bulan","Month start"),14,color=s.muted)
            }
            val delta=Math.subtractExact(month.closing,month.opening)
            ValuePair(s.money(delta,true),Modifier.fillMaxWidth(),if(delta<0)s.red else if(delta>0)s.green else s.text,15) {
                Label(s("Perubahan bulan ini","Monthly change"),14,color=s.muted)
            }
            if(projection!=null) {
                Hairline()
                ValuePair(projection.closing?.let { s.money(it) } ?: s("Di luar batas","Out of range"),
                    Modifier.fillMaxWidth(),size=15) {
                    Column {
                        Label(s("Perkiraan akhir bulan","Projected month end"),14,true)
                        Label(projection.count.toString()+s(" terjadwal"," scheduled"),12,color=s.muted)
                    }
                }
            }
        }
    }
    RevealItem(2) {
        PanelHeading(LajurGlyph.Calendar,s("Saldo harian","Daily balances"),s.month(java.time.YearMonth.from(month.points[selected].date)))
        CatalogGroup {
            month.points.forEachIndexed { index, point ->
                if(index>0) SheetRule()
                val previous=month.points.getOrNull(index-1)?.value ?: month.opening
                val change=Math.subtractExact(point.value,previous)
                CatalogRow(s.day(point.date),if(change==0L) s("Tetap","Unchanged") else s.money(change,true),amount=point.value,selected=selected==index,
                    modifier=Modifier.testTag("balance-day-$index"),open={selected=index})
            }
        }
    }
}
