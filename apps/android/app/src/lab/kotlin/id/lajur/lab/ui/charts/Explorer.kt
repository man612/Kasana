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
        CatalogGroup {
            CatalogRow(s("Saldo awal","Opening balance"),amount=month.opening,glyph=LajurGlyph.Wallet)
            SheetRule()
            CatalogRow(s("Perubahan","Change"),glyph=LajurGlyph.Chart,amount=Math.subtractExact(month.closing,month.opening))
            if (projection!=null) {
                SheetRule()
                CatalogRow(s("Proyeksi akhir bulan","Projected month end"),
                    if (projection.closing==null) s("Nilai di luar batas","Amount out of range")
                    else projection.count.toString()+s(" transaksi terencana"," scheduled entries"),
                    amount=projection.closing,glyph=LajurGlyph.Calendar)
            }
        }
    }
    RevealItem(2) {
        Label(s("Saldo harian","Daily balances"),14,true)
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
