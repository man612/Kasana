package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

private fun Style.importIssue(i:PortfolioImportIssue)=when(i){
    PortfolioImportIssue.Width->invoke("Kolom tidak lengkap","Column width mismatch")
    PortfolioImportIssue.Date->invoke("Tanggal tidak valid","Invalid date")
    PortfolioImportIssue.Side->invoke("Jenis bukan beli/jual","Unsupported transaction side")
    PortfolioImportIssue.Symbol->invoke("Simbol tidak valid","Invalid symbol")
    PortfolioImportIssue.AmbiguousNumber->invoke("Gunakan angka tanpa pemisah untuk unit, harga dan biaya. Contoh 12000.",
        "Remove separators from units, price and fees. Example 12000.")
    PortfolioImportIssue.Quantity->invoke("Unit harus bulat positif","Whole positive units required")
    PortfolioImportIssue.Price->invoke("Harga IDR tidak valid","Invalid IDR price")
    PortfolioImportIssue.Fee->invoke("Biaya IDR tidak valid","Invalid IDR fee")
    PortfolioImportIssue.Currency->invoke("Mata uang bukan IDR","Currency is not IDR")
    PortfolioImportIssue.Duplicate->invoke("Dilewati karena detail sama. Cek apakah ada dua transaksi.","Matching details skipped. Check for separate trades.")
}
@Composable internal fun PortfolioImportPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style;val w=session.portfolioImport;val p=ledger.portfolio(session.portfolioId)?:return
    if(s.masked || !p.enabled){
        Label(if(s.masked)s("Tampilkan nominal untuk mengimpor transaksi.","Show amounts to import trades.")
            else s("Aktifkan portofolio untuk mengimpor.","Enable the portfolio to import."),15)
        BareAction(s("Kembali","Back"),Modifier.fillMaxWidth()){model.update{back()}}
        return
    }
    @Composable fun Error(){
        if(w.issue!=null)Label(when(w.issue){
            CsvIssue.File->s("File tidak terbaca utuh. Pilih ulang file asli.","Could not read the complete file. Choose the original again.")
            CsvIssue.Format->s("CSV tidak valid atau terlalu besar (2 MB / 2.000 baris).","Invalid CSV or exceeds limits (2 MB / 2,000 rows).")
            CsvIssue.Mapping->s("Pemetaan tidak valid.","Invalid mapping.")
            CsvIssue.Commit->s("Impor ditolak: kas/unit tidak cukup atau urutan transaksi tidak konsisten. Tidak ada catatan berubah.","Import rejected: insufficient cash/units or inconsistent history. No records changed.")
        },13,color=s.red)
    }
    StageIndicator(w.stage.ordinal,4,s.csvStage(w.stage))
    when(w.stage){
        CsvStage.Upload->{
            ImportEntry(session,model,p.name,s("Beli dan jual · Rupiah","Buy and sell · IDR"),
                s("Gunakan CSV UTF-8 dengan unit bulat. Pembelian memakai kas yang sudah ada di portofolio.",
                    "Use UTF-8 CSV with whole units. Purchases use existing portfolio cash."),
                "date,symbol,side,quantity,price,fee,currency","portfolio-file","portfolio-csv-paste",
                "portfolio-csv-read",model::pastePortfolioCsv){Error()}
        }
        CsvStage.Map->{
            val t=w.table?:return;val m=w.mapping?:return
            var open by rememberFormPicker()
            val required=listOf(m.date,m.symbol,m.side,m.quantity,m.price)
            val mapped=(required+listOf(m.fee,m.currency)).filterNotNull()
            val duplicates=mapped.groupingBy{it}.eachCount().filterValues{it>1}.keys
            fun update(next:PortfolioImportMap){model.update{copy(portfolioImport=portfolioImport.copy(mapping=next,issue=null))}}
            ImportChoiceForm({
                PanelHeading(LajurGlyph.Tiles,t.rows.size.toString()+s(" baris terdeteksi"," rows detected"),p.name+" · "+required.count{it in t.headers}+s("/5 kolom wajib","/5 required columns"))
                Label(s("Pilih kolom untuk beli atau jual. Harga dan biaya harus bulat. Tanpa kolom mata uang, semua nilai dianggap rupiah.","Source columns can be changed. Whole prices/fees, buy or sell. Without a currency column all rows are treated as IDR."),12,color=s.muted)
                @Composable fun choice(key:String,label:String,value:String?,change:(String?)->Unit){
                    CatalogGroup{
                        CatalogRow(label,value?:s("Tidak dipetakan","Not mapped"),
                            captionColor=if(value in duplicates)s.red else s.muted,modifier=Modifier.testTag("portfolio-map-"+key),mode=RowMode.Disclosure(open==key),open={open=if(open==key)null else key})
                        if(open==key)CatalogGroup(picker=true, radioGroup=true){
                            SheetRule();CatalogRow(s("Tidak dipetakan","Not mapped"),mode=RowMode.Radio(value==null),open={change(null);open=null})
                            t.headers.forEach{h->SheetRule();CatalogRow(h,mode=RowMode.Radio(value==h),modifier=Modifier.testTag("portfolio-map-"+key+"-"+h),open={change(h);open=null})}
                        }
                    }
                }
                choice("date",s("Tanggal","Date"),m.date){if(it!=m.date)update(m.copy(date=it,dateOrder=null))}
                choice("symbol",s("Simbol","Symbol"),m.symbol){update(m.copy(symbol=it))}
                choice("side",s("Jenis beli/jual","Buy/sell side"),m.side){update(m.copy(side=it))}
                choice("quantity",s("Unit bulat","Whole units"),m.quantity){update(m.copy(quantity=it))}
                choice("price",s("Harga per unit","Unit price"),m.price){update(m.copy(price=it))}
                choice("fee",s("Biaya (opsional)","Fee (optional)"),m.fee){update(m.copy(fee=it))}
                choice("currency",s("Mata uang (opsional)","Currency (optional)"),m.currency){update(m.copy(currency=it))}
                ImportDateExample(t,m.date,m.dateOrder,!session.saving,false){update(m.copy(dateOrder=it))}
                Error()
            },{
                val issue=when{
                    duplicates.isNotEmpty()->s("Kolom digunakan dua kali · ","Column used twice · ")+duplicates.joinToString(", ")
                    required.any{it !in t.headers}->s("Lengkapi lima kolom wajib.","Map all five required columns.")
                    m.dateOrder==null && m.requiresDateOrder(t)->s("Pilih urutan tanggal.","Choose the date order.")
                    else->null
                }
                if(issue!=null)Label(issue,12,color=s.red,modifier=Modifier.testTag("portfolio-map-warning"))
                Action(s("Periksa transaksi","Review trades"),Modifier.fillMaxWidth().testTag("portfolio-import-review"),true,m.valid(t)&&!session.saving){model.reviewPortfolioImport()}
            })
        }
        CsvStage.Review->{
            val preview=w.preview?:return
            val review=w.review?.takeIf{it.matches(ledger,p.id,w)}
            val valid=remember(preview){preview.recommended}
            val all=w.selected==valid
            val problem=review?.problem
            val blocked=review?.row?.let{index->preview.rows.getOrNull(index-1)?.takeIf{it.index==index}}
            val scroll=rememberScrollState()
            val rows=rememberLazyListState()
            val scope=rememberCoroutineScope()
            val density=LocalDensity.current
            val warning=when {
                w.issue!=null || (w.review!=null && review==null) -> s("Periksa ulang file dan pilihan.","Review the file and selection again.")
                valid.isEmpty() && preview.rows.isNotEmpty() && preview.rows.all{it.issue==PortfolioImportIssue.Duplicate}->
                    s("Semua transaksi sudah tercatat. Tidak ada yang perlu diimpor.","All trades were already recorded. Nothing to import.")
                valid.isEmpty()->s("Tidak ada transaksi yang bisa diimpor. Periksa tanggal, unit dan harga.",
                    "No trades to import. Check dates, units and prices.")
                w.selected.isEmpty() -> s("Pilih transaksi untuk diimpor.","Select trades to import.")
                review==null -> s("Menghitung kas…","Calculating cash…")
                problem==null -> null
                else -> {
                    val cause=when(problem){
                        TradeProblem.Cash -> s("Kas kurang ","Cash short by ")+s.money(review.shortage)
                        TradeProblem.Units -> s("Kurang ","Short by ")+review.shortage+s(" unit"," units")
                        TradeProblem.Fee -> s("Biaya melebihi hasil jual","Fee exceeds sale proceeds")
                        TradeProblem.PriceHistory -> s("Harga tanpa kepemilikan","Price without a holding")
                        TradeProblem.Limit -> s("Batas nominal atau riwayat terlampaui","Amount or history limit exceeded")
                    }
                    val where=when{
                        blocked!=null -> s("Baris ","Row ")+blocked.index+" · "+blocked.event?.symbol.orEmpty()
                        review.existing!=null -> {
                            val event=review.existing
                            val kind=when(event.kind){
                                PortfolioEventKind.Buy -> s("Beli","Buy")
                                PortfolioEventKind.Sell -> s("Jual","Sell")
                                PortfolioEventKind.Price -> s("Harga","Price")
                                PortfolioEventKind.Withdraw -> s("Penarikan","Withdrawal")
                                PortfolioEventKind.Fee -> s("Biaya","Fee")
                                else -> s("Transaksi","Entry")
                            }
                            (kind+" "+event.symbol).trimEnd()+"\n"+s("Tercatat ","Recorded ")+event.date
                        }
                        problem!=TradeProblem.Limit -> s("Riwayat lama","Existing history")
                        else -> ""
                    }
                    if(where.isEmpty())cause else "$where\n$cause"
                }
            }
            // Keep long historical details scrollable at large type. The
            // fixed action must remain reachable even for a 30-character symbol.
            val longHistory=review?.existing!=null && density.fontScale>1.3f
            val historyAbove by remember(scroll){derivedStateOf{scroll.canScrollBackward}}
            ScrollableFormWithPinnedAction(scroll,{
                if(longHistory && warning!=null)Label(warning,13,true,s.red,
                    Modifier.fillMaxWidth().testTag("trade-history").semantics{liveRegion=LiveRegionMode.Polite})
                Card{
                    val projected=review?.after
                    PanelHeading(LajurGlyph.Chart,p.name,if(projected!=null)s("Kas setelah impor","Cash after import")
                        else if(problem!=null)s("Perlu koreksi","Needs review") else null)
                    if(projected!=null){
                        FittedRollingMoney(projected,28,modifier=Modifier.testTag("trade-after"))
                        Label(s("Saldo rekening tetap.","Account balances stay unchanged."),13,color=s.muted)
                        SheetRule()
                    }
                    if(review!=null){
                        ValuePair(s.money(review.before)){Label(s("Kas awal","Starting cash"),13,color=s.muted)}
                        ValuePair(s.money(review.fees)){Label(s("Total biaya","Total fees"),13,color=s.muted)}
                    }
                }
                ValuePair(w.selected.size.toString()+" / "+preview.rows.size,modifier=Modifier.padding(horizontal=LajurSpacing.compact)){
                    Label(s("Transaksi dipilih","Selected trades"),14,true)
                }
                if(valid.isNotEmpty())Action(if(all)s("Hapus pilihan","Clear selection")else s("Pilih semua yang valid","Select all valid"),
                    Modifier.fillMaxWidth().testTag("trade-all"),enabled=!session.saving){
                    model.selectTrades(w,if(all)emptySet() else valid)
                }
                CatalogGroup{
                    val cap=if(density.fontScale>=1.3f)232.dp else 340.dp
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max=cap).softEdges(rows,s.popup),state=rows){
                        items(preview.rows,key={it.index}){r->
                            if(r.index>1)SheetRule()
                            val e=r.event
                            val row=s("Baris ","Row ")+r.index
                            if(e!=null){
                                val side=if(e.kind==PortfolioEventKind.Buy)s("Beli","Buy")else s("Jual","Sell")
                                val details=row+" · "+s.day(e.date)+" "+e.date.year+"\n"+e.units+" × "+s.money(e.price)+
                                    if(e.fee==0L)"" else s(" · Biaya "," · Fee ")+s.money(e.fee)
                                CatalogRow(e.symbol+" · "+side,details,mode=RowMode.Check(r.index in w.selected),
                                    captionColor=if(review?.row==r.index)s.red else s.muted,
                                    modifier=Modifier.testTag("portfolio-import-row-"+r.index),
                                    open=if(session.saving)null else ({model.selectTrades(w,if(r.index in w.selected)w.selected-r.index else w.selected+r.index)}))
                            }else CatalogRow(row,s.importIssue(requireNotNull(r.issue)),captionColor=s.red,
                                modifier=Modifier.testTag("trade-invalid-"+r.index))
                        }
                    }
                }
            },{
                if(warning!=null){
                    val feedback=Modifier.fillMaxWidth().testTag("trade-feedback").semantics{liveRegion=LiveRegionMode.Polite}
                    if(longHistory){
                        if(historyAbove)Action(s("Lihat kendala","Show problem"),feedback,enabled=!session.saving){
                            scope.launch{scroll.scrollTo(0)}
                        }
                    }else if(blocked!=null){
                        val hint=s("Lihat baris ","Show row ")+blocked.index
                        Row(feedback.heightIn(min=LajurSpacing.touchTarget).semantics{onClick(label=hint,action=null)}
                            .motionClick(enabled=!session.saving){
                                scope.launch{
                                    rows.scrollToItem(blocked.index-1,-with(density){14.dp.roundToPx()})
                                    scroll.scrollTo(scroll.maxValue)
                                }
                            }.padding(horizontal=5.dp,vertical=4.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                            Label(warning,13,true,s.red,Modifier.weight(1f))
                            Label(s("Lihat","Show"),13,true,s.blue)
                            ChoiceChevron()
                        }
                    }else Label(warning,13,true,color=if(problem!=null || w.issue!=null)s.red else s.muted,modifier=feedback)
                }
                Action(s("Impor ","Import ")+w.selected.size+s(" transaksi"," trades"),
                    Modifier.fillMaxWidth().testTag("portfolio-import-commit"),true,
                    review?.after!=null && warning==null && !session.saving){review?.let(model::commitPortfolioImport)}
            })
        }
        CsvStage.Done->{
            val r=w.result?:return
            FormWithPinnedAction({
                ImportStorageNotice(session,model)
                Card{
                    PanelHeading(LajurGlyph.Shield,s("Impor selesai","Import complete"),p.name,tone=s.green)
                    Label(s("Kas setelah impor","Cash after import"),13,color=s.muted,modifier=Modifier.padding(top=6.dp))
                    FittedRollingMoney(r.afterCash,27)
                    SheetRule()
                    ValuePair(s.money(r.beforeCash)){Label(s("Kas awal","Starting cash"),13,color=s.muted)}
                    ValuePair(s.money(r.afterCash-r.beforeCash,true)){Label(s("Perubahan","Change"),13,color=s.muted)}
                }
                Card{
                    ValuePair(r.count.toString(),ink=s.green){Label(s("Diimpor","Imported"),14)}
                    Label(s("Harga beli dan jual menentukan kas portofolio. Isi harga manual di Aset untuk melihat nilai terkini. Saldo rekening tetap.",
                        "Trade prices change portfolio cash. Add a manual price in Holdings for the latest value. Account balances stay unchanged."),13,color=s.muted)
                    ValuePair(r.skipped.toString()){Label(s("Dilewati","Skipped"),14)}
                }
            },{
                Action(s("Kembali ke portofolio","Back to portfolio"),Modifier.fillMaxWidth().testTag("portfolio-import-done"),true){model.update{back()}}
            })
        }
    }
}
