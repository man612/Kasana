package id.lajur.lab

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

private fun Style.importIssue(i:PortfolioImportIssue)=when(i){
    PortfolioImportIssue.Width->invoke("Kolom tidak lengkap","Column width mismatch")
    PortfolioImportIssue.Date->invoke("Tanggal tidak valid","Invalid date")
    PortfolioImportIssue.Side->invoke("Jenis bukan beli/jual","Unsupported transaction side")
    PortfolioImportIssue.Symbol->invoke("Simbol tidak valid","Invalid symbol")
    PortfolioImportIssue.Quantity->invoke("Unit harus bulat positif","Whole positive units required")
    PortfolioImportIssue.Price->invoke("Harga IDR tidak valid","Invalid IDR price")
    PortfolioImportIssue.Fee->invoke("Biaya IDR tidak valid","Invalid IDR fee")
    PortfolioImportIssue.Currency->invoke("Mata uang bukan IDR","Currency is not IDR")
    PortfolioImportIssue.Duplicate->invoke("Identitas transaksi sudah tercatat","Transaction already identified")
}
@Composable internal fun PortfolioImportPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style;val w=session.portfolioImport;val p=ledger.portfolio(session.portfolioId)?:return
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){model.completePortfolioFile(it)}
    @Composable fun Error(){
        if(w.issue!=null)Label(when(w.issue){
            CsvIssue.File->s("File tidak dapat dibaca.","Could not read the file.")
            CsvIssue.Format->s("CSV tidak valid atau terlalu besar (2 MB / 2.000 baris).","Invalid CSV or exceeds limits (2 MB / 2,000 rows).")
            CsvIssue.Mapping->s("Pemetaan tidak valid.","Invalid mapping.")
            CsvIssue.Commit->s("Impor ditolak: kas/unit tidak cukup atau urutan transaksi tidak konsisten. Tidak ada catatan berubah.","Import rejected: insufficient cash/units or inconsistent history. No records changed.")
        },13,color=s.red)
    }
    StageIndicator(w.stage.ordinal,4,s.csvStage(w.stage))
    when(w.stage){
        CsvStage.Upload->{
            var pasted by remember{mutableStateOf("")}
            FormWithPinnedAction({
                Card{
                    PanelHeading(LajurGlyph.List,p.name,s("CSV transaksi investasi","Investment trade CSV"))
                    Label(s("Beli/jual dalam IDR dengan unit bulat. Pilih file UTF-8 atau tempel CSV. Kas yang diperlukan harus sudah dicatat di portofolio.","IDR buys/sells with whole units. Select UTF-8 CSV or paste CSV. Required cash must already be recorded."),13,color=s.muted)
                    Action(s("Pilih CSV","Choose CSV"),Modifier.fillMaxWidth().testTag("portfolio-file"),false,!session.saving){
                        if(model.preparePortfolioFile())try{launcher.launch(arrayOf("text/*","application/csv","application/vnd.ms-excel"))}catch(_:Exception){model.failPortfolioFile()}
                    }
                }
                Label(s("Atau tempel CSV","Or paste CSV"),13,true)
                MultilineField(pasted,"date,symbol,side,quantity,price,fee,currency","portfolio-csv-paste"){pasted=it.take(200_000)}
                Label(s("Kolom akan dipetakan sebelum transaksi ditinjau.","Columns are mapped before trades are reviewed."),12,color=s.muted)
                Error()
            },{
                Action(s("Baca CSV","Read CSV"),Modifier.fillMaxWidth().testTag("portfolio-csv-read"),true,pasted.isNotBlank()&&!session.saving){model.pastePortfolioCsv(pasted)}
            })
        }
        CsvStage.Map->{
            val t=w.table?:return;val m=w.mapping?:return
            var open by remember{mutableStateOf<String?>(null)}
            fun update(next:PortfolioImportMap){model.update{copy(portfolioImport=portfolioImport.copy(mapping=next,issue=null))}}
            FormWithPinnedAction({
                PanelHeading(LajurGlyph.Tiles,t.rows.size.toString()+s(" baris terdeteksi"," rows detected"))
                Label(s("Kolom sumber dapat diubah. Harga dan biaya bulat, sisi buy/beli atau sell/jual. Tanpa kolom mata uang, seluruh baris dianggap IDR.","Source columns can be changed. Whole prices/fees, buy or sell. Without a currency column all rows are treated as IDR."),12,color=s.muted)
                @Composable fun choice(key:String,label:String,value:String?,change:(String?)->Unit){
                    CatalogGroup{
                        CatalogRow(label,value?:s("Tidak dipetakan","Not mapped"),modifier=Modifier.testTag("portfolio-map-"+key),open={open=if(open==key)null else key})
                        if(open==key){
                            SheetRule();CatalogRow(s("Tidak dipetakan","Not mapped"),selected=value==null,open={change(null);open=null})
                            t.headers.forEach{h->SheetRule();CatalogRow(h,selected=value==h,modifier=Modifier.testTag("portfolio-map-"+key+"-"+h),open={change(h);open=null})}
                        }
                    }
                }
                choice("date",s("Tanggal","Date"),m.date){update(m.copy(date=it))}
                choice("symbol",s("Simbol","Symbol"),m.symbol){update(m.copy(symbol=it))}
                choice("side",s("Jenis beli/jual","Buy/sell side"),m.side){update(m.copy(side=it))}
                choice("quantity",s("Unit bulat","Whole units"),m.quantity){update(m.copy(quantity=it))}
                choice("price",s("Harga per unit","Unit price"),m.price){update(m.copy(price=it))}
                choice("fee",s("Biaya (opsional)","Fee (optional)"),m.fee){update(m.copy(fee=it))}
                choice("currency",s("Mata uang (opsional)","Currency (optional)"),m.currency){update(m.copy(currency=it))}
                if(m.requiresDateOrder(t)){
                    Label(s("Pilih urutan tanggal","Choose date order"),13,true)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Action("DD/MM/YYYY",Modifier.weight(1f),m.dateOrder==CsvDateOrder.DayFirst){update(m.copy(dateOrder=CsvDateOrder.DayFirst))}
                        Action("MM/DD/YYYY",Modifier.weight(1f),m.dateOrder==CsvDateOrder.MonthFirst){update(m.copy(dateOrder=CsvDateOrder.MonthFirst))}
                    }
                }
                Error()
            },{
                Action(s("Periksa transaksi","Review trades"),Modifier.fillMaxWidth().testTag("portfolio-import-review"),true,m.valid(t)&&!session.saving){model.reviewPortfolioImport()}
            })
        }
        CsvStage.Review->{
            val preview=w.preview?:return
            FormWithPinnedAction({
                Card{
                    PanelHeading(LajurGlyph.Chart,p.name,s("Tinjau transaksi","Review trades"))
                    Label(w.selected.size.toString()+s(" dipilih · "," selected · ")+preview.rows.count{it.issue!=null}+s(" ditolak"," rejected"),14)
                    Label(s("Kas tersedia","Available cash"),12,color=s.muted)
                    FittedRollingMoney(p.balance(ledger.asOf).cash,27)
                    Label(s("Kas dan unit akan diperiksa ulang saat impor. Duplikat identik diblokir; tidak ada pendanaan otomatis.","Cash and holdings are revalidated on import. Identical duplicates are blocked; there is no automatic funding."),12,color=s.muted)
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Action(s("Pilih semua valid","Select all valid"),Modifier.weight(1f)){model.update{copy(portfolioImport=portfolioImport.copy(selected=preview.recommended))}}
                    Action(s("Hapus pilihan","Clear"),Modifier.weight(1f)){model.update{copy(portfolioImport=portfolioImport.copy(selected=emptySet()))}}
                }
                PanelList(Modifier.fillMaxWidth().heightIn(max=380.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                    items(preview.rows,key={it.index}){r->
                        Card{
                            val e=r.event
                            if(e!=null){
                                CatalogRow(e.symbol+" · "+(if(e.kind==PortfolioEventKind.Buy)s("Beli","Buy")else s("Jual","Sell")),
                                    s.day(e.date)+" · "+e.units+" × "+s.money(e.price),selected=r.index in w.selected,
                                    modifier=Modifier.testTag("portfolio-import-row-"+r.index),open={model.update{copy(portfolioImport=portfolioImport.copy(selected=if(r.index in portfolioImport.selected)portfolioImport.selected-r.index else portfolioImport.selected+r.index,issue=null))}})
                                Label(s("Biaya: ","Fee: ")+s.money(e.fee),12,color=s.muted)
                            }else Label(s("Baris ","Row ")+r.index+" · "+s.importIssue(r.issue!!),13,color=s.red)
                        }
                    }
                }
                Error()
            },{
                Action(s("Impor ","Import ")+w.selected.size+s(" transaksi"," trades"),Modifier.fillMaxWidth().testTag("portfolio-import-commit"),true,w.selected.isNotEmpty()&&!session.saving){model.commitPortfolioImport()}
            })
        }
        CsvStage.Done->{
            val r=w.result?:return
            Card{
                PanelHeading(LajurGlyph.Shield,s("Impor selesai","Import complete"),p.name)
                Label(r.count.toString()+s(" transaksi diimpor · "," trades imported · ")+r.skipped+s(" dilewati"," skipped"),14)
                Label(s("Kas sebelum","Cash before"),12,color=s.muted);FittedRollingMoney(r.beforeCash,20)
                Label(s("Kas sesudah","Cash after"),12,color=s.muted);FittedRollingMoney(r.afterCash,26)
            }
            Action(s("Kembali ke portofolio","Back to portfolio"),Modifier.fillMaxWidth().testTag("portfolio-import-done"),true){model.update{back()}}
        }
    }
}
