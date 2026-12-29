package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable internal fun CsvHistoryPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val b=ledger.csvBatch(session.selectedCsvBatchId)
    when(session.panel){
        Panel.CsvHistory->{
            val batches=ledger.catalog.csvBatches.asReversed()
            if(batches.isEmpty())RevealItem(0){EmptyPanel(LajurGlyph.Layers,
                s("Belum ada riwayat impor","No import history"),
                s("Pilih berkas CSV lalu periksa transaksi sebelum memasukkannya ke buku.",
                    "Choose a CSV file and review the entries before importing.")){
                Action(s("Impor CSV","Import CSV"),Modifier.fillMaxWidth().testTag("csv-history-import"),true){model.update{copy(panel=Panel.CsvImport,csv=CsvWizard())}}
            }}else RevealItem(0){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                PanelHeading(LajurGlyph.Clock,batches.size.toString()+s(" kali impor"," import batches"),s("Terbaru di atas","Newest first"))
                CatalogGroup{
                batches.forEachIndexed{i,batch->
                    if(i>0)SheetRule()
                    CatalogRow(batch.format.title+" · "+s.day(batch.date)+" "+batch.date.year,
                        batch.imported.toString()+s(" transaksi · "," transactions · ")+(ledger.accounts.firstOrNull{it.id==batch.accountId}?.name?:"—"),
                        glyph=LajurGlyph.List,modifier=Modifier.testTag("csv-batch-"+batch.id),
                        open={model.update{copy(panel=Panel.CsvBatchDetail,selectedCsvBatchId=batch.id,csvHistoryError=false)}})
                }
            }}}
        }
        Panel.CsvBatchDetail->{
            if(b==null)return
            RevealItem(0){Card{
                PanelHeading(LajurGlyph.List,b.format.title+" · "+s.day(b.date)+" "+b.date.year,ledger.accounts.firstOrNull{it.id==b.accountId}?.name)
                Label(b.imported.toString()+s(" transaksi diimpor"," imported transactions"),13,color=s.muted)
                AdaptiveMoneyPair(s("Saldo sebelum","Before"),s.money(b.before),s("Saldo setelah","After"),s.money(b.after)){
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
                        Column(Modifier.weight(1f)){Label(s("Saldo sebelum","Before"),12,color=s.muted);FittedRollingMoney(b.before,20)}
                        Column(Modifier.weight(1f)){Label(s("Saldo setelah","After"),12,color=s.muted);FittedRollingMoney(b.after,20)}
                    }
                }
                if(b.openingOffset!=0L){
                    SheetRule()
                    ValuePair(s.money(b.openingOffset,true)){Label(s("Penyesuaian saldo awal","Opening adjustment"),13,color=s.muted)}
                    if(b.before==b.after)Label(s("Saldo saat impor tetap sama karena transaksi lama sudah diperhitungkan dalam saldo awal.",
                        "The balance was kept unchanged by adjusting the opening balance for imported entries."),13,color=s.muted)
                }
            }}
            val rows=remember(ledger,b){val ids=b.rowIds.toSet();ledger.entries.filter{it.id in ids}}
            if(rows.isNotEmpty())Card{
                val totals=remember(rows){rows.groupBy{it.signed>=0}.mapValues{(_,items)->items.fold(java.math.BigInteger.ZERO){sum,e->sum+e.signed.toBigInteger()}}}
                ValuePair(s.grossMoney(totals[true]?:java.math.BigInteger.ZERO)){Label(s("Masuk","Inflow"),13,true)}
                ValuePair(s.grossMoney(totals[false]?:java.math.BigInteger.ZERO)){Label(s("Keluar","Outflow"),13,true)}
            }
            if (rows.isNotEmpty()) Action(s("Buka di jurnal","Open in journal"), Modifier.fillMaxWidth().testTag("import-journal")) {
                model.update { openJournal(JournalFilter(source=JournalSource.Import(b.id))) }
            }
            RevealItem(1){CatalogGroup{
                PanelList(Modifier.fillMaxWidth().heightIn(max=288.dp)){
                    itemsIndexed(rows,key={_,e->e.id}){i,e->
                        if(i>0)SheetRule()
                        CatalogRow(e.note.ifBlank{e.category.name},s.day(e.date)+" · "+e.account.name,e.signed)
                    }
                }
            }}
            if(ledger.canRemoveCsvBatch(b.id))RevealItem(2){IntentAction(s("Batalkan impor","Delete import batch"),
                Modifier.fillMaxWidth().testTag("csv-batch-delete"),ActionIntent.Destructive,!session.saving){model.update{copy(panel=Panel.CsvBatchDelete,csvHistoryError=false)}}}
            else RevealItem(2){Card{Label(s("Impor ini tidak bisa dibatalkan karena ada transaksi yang sudah dipindah, ditautkan, atau dihapus.","This batch contains moved, linked or removed transactions. Batch deletion is blocked to preserve balances and references."),13,color=s.muted)}}
        }
        Panel.CsvBatchDelete->{
            if(b==null)return
            Confirmation(s("Batalkan impor?","Delete import batch?"),
                s("Sebanyak ","Remove ")+b.rowIds.size+s(" transaksi dari impor ini akan dihapus. Penyesuaian saldo awal akan dibatalkan. Transaksi lain tetap ada."," transactions and reverse this batch's opening-balance adjustment. Other transactions remain unchanged."),
                s("Pertahankan","Keep"),s("Hapus ","Delete ")+b.rowIds.size+s(" transaksi"," records"),"csv-batch-confirm",!session.saving&&ledger.canRemoveCsvBatch(b.id),
                session.csvHistoryError,{model.update{back()}},
                subject=listOfNotNull(b.format.title,s.day(b.date)+" "+b.date.year,ledger.accounts.firstOrNull{it.id==b.accountId}?.name).joinToString(" · ")){model.deleteCsvBatch()}
        }
        else->Unit
    }
}
