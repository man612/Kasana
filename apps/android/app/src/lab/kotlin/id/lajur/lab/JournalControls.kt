package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

private fun Style.windowTitle(w:JournalWindow)=if(w==JournalWindow.Current) invoke("Bulan ini","This month")
    else w.months.toString()+invoke(" bulan terakhir"," months back")

private fun Style.scopeName(source:JournalSource,book:Ledger):String {
    val missing=invoke("Sumber tidak tersedia","Source unavailable")
    return when(source) {
        is JournalSource.Budget -> book.catalog.budget?.lines?.find { it.id==source.id }?.name?.let {
            invoke("Anggaran · ","Budget · ")+it
        }
        is JournalSource.Tracker -> book.catalog.trackers.find { it.id==source.id }?.name?.let {
            invoke("Pelacak · ","Tracker · ")+it
        }
        is JournalSource.Import -> book.csvBatch(source.id)?.let { it.format.title+" · "+day(it.date)+" "+it.date.year }
    } ?: missing
}

private fun Style.criteria(f:JournalFilter,book:Ledger):String = listOfNotNull(
    f.window?.let { windowTitle(it) },
    f.source?.let { scopeName(it,book) },
    f.accountId?.let { id -> book.accounts.find { it.id==id }?.name },
    f.categoryId?.let { id -> book.categories.find { it.id==id }?.name },
    f.payeeId?.let { book.catalog.payee(it)?.name },
    invoke("Tanpa mitra","No payee").takeIf { f.noPayee },
    f.tagId?.let { id -> book.catalog.tags.find { it.id==id }?.name },
    f.payment?.let { payment(it) },
    f.minimum?.let { "≥ "+money(it) },f.maximum?.let { "≤ "+money(it) },
    f.from?.let { invoke("Dari ","From ")+day(it)+" "+it.year },
    f.until?.let { invoke("Sampai ","To ")+day(it)+" "+it.year },
    invoke("Arus kas","Cash flow").takeIf { f.cashOnly }
).joinToString(" · ")

@Composable
internal fun JournalHeader(query:String,f:JournalFilter,book:Ledger,result:JournalResult,model:LabModel,
    period:@Composable ()->Unit) {
    val s=style
    fun edit()=model.update { copy(panel=Panel.Filters) }
    val summary=remember(f,book,s.english) { s.criteria(f,book) }
    WorkspaceHeading(s("Transaksi","Transactions"), if(f.monthOnly) period else null,
        if(f.monthOnly) s("Semua tanggal","All dates") else s("Pilih bulan","Pick month"),
        if(f.monthOnly) LajurGlyph.List else LajurGlyph.Calendar) {
        model.update {
            if(filters.monthOnly) copy(filters=filters.copy(monthOnly=false))
            else copy(panel=Panel.Period)
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.card)
        .padding(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            val scope=when {
                f.monthOnly -> s("Bulan terpilih","Selected month")
                f.window!=null || f.from!=null || f.until!=null -> s("Rentang tanggal","Date range")
                f.source!=null -> s("Hasil pilihan","Selection")
                else -> s("Semua bulan","All months")
            }
            Column(Modifier.weight(1f)) {
                Label(s("Arus bersih","Net flow")+" · "+scope,11,color=s.muted)
                FittedRollingMoney(result.net,22,modifier=Modifier.testTag("journal-net"))
            }
            Action(s("Terencana","Planned"),Modifier.testTag("journal-planned")) {
                model.update { copy(panel=Panel.Planned) }
            }
        }
        Hairline()
        @Composable fun Metric(title:String,amount:Long,income:Boolean,modifier:Modifier) {
            Column(modifier) {
                Label(title,11,color=s.muted)
                FittedRollingMoney(amount,15,if(income)s.green else s.red)
            }
        }
        if(LocalDensity.current.fontScale>1.2f || maxOf(result.income,result.expense)>999999999L) {
            Metric(s("Masuk","In"),result.income,true,Modifier.fillMaxWidth())
            Metric(s("Keluar","Out"),result.expense,false,Modifier.fillMaxWidth())
        } else Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Metric(s("Masuk","In"),result.income,true,Modifier.weight(1f))
            Metric(s("Keluar","Out"),result.expense,false,Modifier.weight(1f))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f)) {
            Field(query,s("Cari transaksi","Search transactions"),"search") {
                model.update { copy(filter=it.take(100)) }
            }
        }
        if(query.isNotEmpty()) Action("×",Modifier.width(48.dp).semantics {
            contentDescription=s("Hapus pencarian","Clear search")
        }) { model.update { copy(filter="") } }
        Action(s("Filter","Filters"),Modifier.testTag("journal-filters"),f.active) { edit() }
    }
    if(summary.isNotBlank()) Row(verticalAlignment=Alignment.CenterVertically) {
        Label(summary,12,true,s.blue,Modifier.weight(1f))
        Action(s("Hapus","Clear"),Modifier.testTag("journal-reset")) { model.update { copy(filters=JournalFilter()) } }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically) {
        @Composable fun Chip(text:String,active:Boolean,tag:String,action:()->Unit) {
            Box(Modifier.heightIn(min=48.dp).testTag(tag).motionSelect(active,onClick=action),
                contentAlignment=Alignment.Center) {
                Label(text,12,true,if(active)s.actionText else s.muted,
                    Modifier.background(if(active)s.text else androidx.compose.ui.graphics.Color.Transparent,
                        RoundedCornerShape(22.dp)).padding(horizontal=12.dp,vertical=7.dp))
            }
        }
        fun select(type:Kind?)=model.update { copy(filters=filters.copy(kind=type,
            cashOnly=filters.cashOnly && type!=Kind.Transfer)) }
        Chip(s("Semua","All"),f.kind==null,"quick-all") { select(null) }
        Kind.entries.forEach { type -> Chip(s.kind(type),f.kind==type,"quick-"+type.name) { select(type) } }
    }
    if(book.refunds.isNotEmpty() || f.refundsOnly) Action(
        if(f.refundsOnly)s("Lepas filter pengembalian","Clear refund filter") else s("Hanya pengembalian","Refunds only"),
        Modifier.testTag("journal-refunds").semantics { selected=f.refundsOnly },f.refundsOnly) {
        model.update { copy(filters=filters.copy(refundsOnly=!filters.refundsOnly)) }
    }
}

@Composable
internal fun FilterPanel(session:Session,ledger:Ledger,model:LabModel) {
    val s=style
    val month=ledger.months[session.offset].month
    var draft by remember { mutableStateOf(session.filters) }
    var panel by remember { mutableStateOf("") }
    val count=remember(draft,session.filter,month,ledger) {
        if(!draft.valid) null else ledger.journalResult(JournalQuery(session.filter,draft,month)).count
    }
    @Composable fun SectionRow(key:String,title:String,subtitle:String,body:@Composable ()->Unit) {
        CatalogRow(title,subtitle,modifier=Modifier.testTag("filter-"+key).semantics {
            stateDescription=if(panel==key) s("Terbuka","Expanded") else s("Tertutup","Collapsed")
        },open={ panel=if(panel==key) "" else key })
        if(panel==key) Column(Modifier.padding(horizontal=10.dp,vertical=6.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp)) { body() }
    }
    val all=s("Semua","All")
    @Composable fun Choices(key:String,title:String,items:List<Pair<String,String>>,selected:String?,
        change:(String?)->Unit) {
        SectionRow(key,title,items.find { it.first==selected }?.second ?: all) {
            var search by remember(key) { mutableStateOf("") }
            var page by remember(key,search) { mutableIntStateOf(0) }
            val matches=items.filter { it.second.contains(search.trim(),true) }
            if(items.size>6) Field(search,s("Cari","Search"),"filter-search-"+key) { search=it.take(100) }
            CatalogRow(all,selected=selected==null,modifier=Modifier.testTag("filter-"+key+"-all"),
                open={ change(null); panel="" })
            matches.drop(page*6).take(6).forEach { (id,name) ->
                CatalogRow(name,selected=selected==id,modifier=Modifier.testTag("filter-"+key+"-"+id),
                    open={ change(id); panel="" })
            }
            if(matches.isEmpty()) Label(s("Tidak ada hasil","No matches"),12,color=s.muted)
            if(matches.size>6) Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Action(s("Sebelumnya","Previous"),Modifier.weight(1f),enabled=page>0) { page-- }
                Action(s("Berikutnya","Next"),Modifier.weight(1f),enabled=(page+1)*6<matches.size) { page++ }
            }
        }
    }
    FormWithPinnedAction(body={
        draft.source?.let { ref ->
            Action(s("Lepas · ","Remove · ")+s.scopeName(ref,ledger),Modifier.fillMaxWidth()) {
                draft=draft.copy(source=null)
            }
        }
        CatalogGroup {
            SectionRow("views",s("Filter tersimpan","Saved filters"),session.journalViews.size.toString()) {
                JournalViewList(session,ledger,model,draft) { draft=it; panel="" }
            }
        }
        val period=when {
            draft.window!=null -> s.windowTitle(requireNotNull(draft.window))
            draft.monthOnly -> s.month(month)
            draft.from!=null || draft.until!=null -> (draft.from?.toString() ?: "…")+" – "+(draft.until?.toString()?:"…")
            else -> s("Semua tanggal","All dates")
        }
        CatalogGroup {
            SectionRow("dates",s("Periode","Period"),period) {
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Action(all,Modifier.weight(1f).testTag("filter-all-dates"),
                        draft.window==null && !draft.monthOnly && draft.from==null && draft.until==null) {
                        draft=draft.copy(window=null,monthOnly=false,from=null,until=null)
                    }
                    Action(s.month(month),Modifier.weight(1f).testTag("filter-month"),draft.monthOnly) {
                        draft=draft.copy(window=null,monthOnly=true,from=null,until=null)
                    }
                }
                JournalWindow.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        pair.forEach { w ->
                            Action(s.windowTitle(w),Modifier.weight(1f).testTag("filter-window-"+w.name),draft.window==w) {
                                draft=draft.copy(window=w,from=null,until=null,monthOnly=false)
                            }
                        }
                    }
                }
                PlanningDate(draft.from,null,"filter-from",s("Mulai","From"),month.atDay(1)) {
                    draft=draft.copy(window=null,from=it,monthOnly=false)
                }
                PlanningDate(draft.until,null,"filter-until",s("Sampai","Through"),ledger.asOf) {
                    draft=draft.copy(window=null,until=it,monthOnly=false)
                }
            }
            SheetRule()
            SectionRow("amount",s("Nominal asli","Original amount"),
                if(draft.minimum==null && draft.maximum==null) all else
                    (draft.minimum?.let { s.money(it) } ?: "…")+" – "+(draft.maximum?.let { s.money(it) } ?: "…")) {
                Label(s("Minimum · Rp","Minimum · IDR"),12,color=s.muted)
                Field(draft.minimum?.toString().orEmpty(),"0","filter-min",true,16) {
                    if(it.length<=15 && it.all { c -> c in '0'..'9' }) draft=draft.copy(minimum=it.toLongOrNull())
                }
                Label(s("Maksimum · Rp","Maximum · IDR"),12,color=s.muted)
                Field(draft.maximum?.toString().orEmpty(),s("Tanpa batas","No limit"),"filter-max",true,16) {
                    if(it.length<=15 && it.all { c -> c in '0'..'9' }) draft=draft.copy(maximum=it.toLongOrNull())
                }
            }
            SheetRule()
            Choices("kind",s("Jenis","Type"),Kind.entries.map { it.name to s.kind(it) },draft.kind?.name) { id ->
                draft=draft.copy(kind=id?.let { Kind.valueOf(it) },cashOnly=draft.cashOnly && id!=Kind.Transfer.name)
            }
        }
        CatalogGroup {
            Choices("account",s("Rekening","Account"),ledger.accounts.map { it.id to it.name },draft.accountId) {
                draft=draft.copy(accountId=it)
            }
            if(draft.source !is JournalSource.Budget) {
                SheetRule()
                Choices("category",s("Kategori","Category"),ledger.categories.map { it.id to it.name },draft.categoryId) {
                    draft=draft.copy(categoryId=it)
                }
            }
            SheetRule()
            Choices("payee",s("Mitra transaksi","Payee"),listOf("" to s("Tanpa mitra","No payee"))+
                ledger.catalog.payees.map { it.id to it.name },if(draft.noPayee) "" else draft.payeeId) { id ->
                draft=draft.copy(payeeId=id?.takeIf { it.isNotEmpty() },noPayee=id=="")
            }
            SheetRule()
            Choices("tag",s("Tag","Tag"),ledger.catalog.tags.map { it.id to it.name },draft.tagId) {
                draft=draft.copy(tagId=it)
            }
            SheetRule()
            Choices("payment",s("Pembayaran","Payment"),payments.map { it to s.payment(it) },draft.payment) {
                draft=draft.copy(payment=it)
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Label(s("Hanya arus kas bersih","Only nonzero cash flow"),13,true,modifier=Modifier.weight(1f))
            SmallToggle(draft.cashOnly,draft.kind!=Kind.Transfer,"filter-cash") { draft=draft.copy(cashOnly=!draft.cashOnly) }
        }
        if(ledger.refunds.isNotEmpty() || draft.refundsOnly) Row(verticalAlignment=Alignment.CenterVertically) {
            Label(s("Terkait pengembalian","Linked to refunds"),13,true,modifier=Modifier.weight(1f))
            SmallToggle(draft.refundsOnly,true,"filter-refunds") { draft=draft.copy(refundsOnly=!draft.refundsOnly) }
        }
    },footer={
        Column {
            if(count==null) Label(s("Periksa urutan tanggal dan nominal.","Check date and amount ranges."),12,color=s.red)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Action(s("Reset","Reset"),Modifier.testTag("filter-reset")) { draft=JournalFilter(); panel="" }
                Action(if(count==null)s("Terapkan","Apply") else s("Lihat $count catatan","Show $count entries"),
                    Modifier.weight(1f).testTag("filter-apply"),true,count!=null) {
                    val chosen=draft
                    model.update { if(this.panel==Panel.Filters) copy(filters=chosen,panel=null) else this }
                }
            }
        }
    })
}
