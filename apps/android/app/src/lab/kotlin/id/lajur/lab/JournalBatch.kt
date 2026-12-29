package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import java.time.LocalDate
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

internal enum class BatchKind { Account, Date, Category, AddTag, RemoveTag, ReplaceTag, Payee, CreateGroup, JoinGroup, Trash,
    Payment, AppendNote, ReplaceNote, ClearTags, ClearPayee, ClearReference
}

private val BatchKind.clearOnly get()=this in setOf(BatchKind.ClearTags,BatchKind.ClearPayee,BatchKind.ClearReference)
private val BatchKind.noteEdit get()=this==BatchKind.AppendNote || this==BatchKind.ReplaceNote

private fun Entry.batchNote(kind:BatchKind,text:String)=
    if(kind==BatchKind.ReplaceNote || note.isBlank())text else note+" · "+text
internal data class JournalChange(val ids: Set<String>, val kind: BatchKind, val target: String? = null, val includePayeeTags:Boolean=false)

// Intersect the editable date windows. Keep the clock from each original receipt.
internal fun Ledger.batchDates(rows:List<Entry>):DraftDateBounds {
    val first=maxOf(months.lastOrNull()?.month?.atDay(1) ?: asOf,
        rows.mapNotNull { it.account.openingDate }.maxOrNull() ?: LocalDate.MIN)
    return DraftDateBounds(first, if(rows.any { it.time>asOfTime }) asOf.minusDays(1) else asOf)
}

private fun Ledger.batchAccounts(rows:List<Entry>):List<Account> {
    val first=rows.minOf { it.date }
    return activeManual().filter { account ->
        (account.openingDate==null || first>=account.openingDate) && rows.any { it.account!=account }
    }
}

// Only standalone posted rows. Check the entire selection again at commit, even
// when it was constructed from the eligible list in the UI.
internal fun Ledger.applyJournalChange(change: JournalChange): Ledger {
    require(!change.includePayeeTags || change.kind==BatchKind.Payee)
    val ids = change.ids
    require(ids.size in 1..100)
    val rows = entries.filter { it.id in ids }
    require(rows.size == ids.size && rows.map { it.id }.toSet() == ids && rows.all { optimizationEligible(it) })
    if (change.kind == BatchKind.Trash) {
        require(change.target == null)
        return copy(entries = entries.filterNot { it.id in ids },
            deleted = deleted + rows.map { DeletedBatch(listOf(it), false) }).reconcileTrackers()
    }
    if(change.kind.clearOnly || change.kind.noteEdit || change.kind==BatchKind.Payment){
        val input=change.target
        when{
            change.kind.clearOnly->require(input==null)
            change.kind.noteEdit->require(input!=null && input.isNotBlank() && input==input.trim() &&
                input.length<=1000 && input.none{it.isISOControl()})
            else->require(input in payments)
        }
        val edited=entries.map{row->
            if(row.id !in ids)row else when(change.kind){
                BatchKind.ClearTags->row.copy(tagIds=emptySet())
                BatchKind.ClearPayee->row.copy(payeeId=null)
                BatchKind.ClearReference->row.copy(reference=null)
                BatchKind.Payment->row.copy(payment=requireNotNull(input))
                BatchKind.AppendNote,BatchKind.ReplaceNote->row.copy(
                    note=row.batchNote(change.kind,requireNotNull(input)).also{require(it.length<=1000)})
                else->error("Unsupported operation")
            }
        }
        require(edited!=entries)
        return copy(entries=edited).reconcileTrackers().also{check(it.balances==balances)}
    }
    val target = requireNotNull(change.target)
    if(change.kind==BatchKind.Account || change.kind==BatchKind.Date) {
        val account=if(change.kind==BatchKind.Account) batchAccounts(rows).single { it.id==target } else null
        val day=if(account==null) LocalDate.parse(target).also { require(batchDates(rows).contains(it)) } else null
        val edited=entries.map { row ->
            if(row.id !in ids) row else row.copy(account=account ?: row.account,date=day ?: row.date)
        }
        require(edited!=entries)
        val result=copy(entries=if(day==null) edited else edited.sortedByDescending { it.date }).reconcileTrackers()
        check(result.balances.values.sumOf { it.toBigInteger() }==balances.values.sumOf { it.toBigInteger() })
        if(day!=null) check(result.balances==balances)
        return result
    }
    if(change.kind==BatchKind.CreateGroup)
        return changeGroup(GroupChange.Create(java.util.UUID.randomUUID().toString(),target,"",null,ids))
    if(change.kind==BatchKind.JoinGroup)return changeGroup(GroupChange.Add(target,ids))
    val payee=if(change.kind==BatchKind.Payee) catalog.payees.single{it.id==target} else null
    val defaults=if(change.includePayeeTags)requireNotNull(payee).defaultTags else emptySet()
    require(defaults.all { id -> catalog.tags.any{it.id==id} })
    val category = if (change.kind == BatchKind.Category) categories.single { !it.protected && it.id == target }
        else null
    if (category == null && payee==null) require(catalog.tags.any { it.id == target })
    val changed = entries.map { row ->
        if (row.id !in ids) row else when (change.kind) {
            BatchKind.Category -> if (row.category == category) row else row.copy(
                category = requireNotNull(category), automationCategoryProtected = true,
                tagIds = row.tagIds + requireNotNull(category).defaultTagIds)
            BatchKind.AddTag -> row.copy(tagIds = row.tagIds + target)
            BatchKind.RemoveTag -> row.copy(tagIds = row.tagIds - target)
            BatchKind.Payee -> row.copy(payeeId=target,tagIds=row.tagIds+defaults)
            BatchKind.ReplaceTag -> row.copy(tagIds=setOf(target))
            else -> error("Unsupported metadata edit")
        }
    }
    require(changed != entries)
    return copy(entries = changed).reconcileTrackers().also { check(it.balances == balances) }
}

private fun Style.batchLabel(kind: BatchKind) = when(kind) {
    BatchKind.Account -> invoke("Ganti rekening","Change account")
    BatchKind.Date -> invoke("Ganti tanggal","Change date")
    BatchKind.Category -> invoke("Ganti kategori","Change category")
    BatchKind.AddTag -> invoke("Tambah tag","Add tag")
    BatchKind.RemoveTag -> invoke("Lepas tag","Remove tag")
    BatchKind.Payee -> invoke("Ganti mitra","Change payee")
    BatchKind.CreateGroup -> invoke("Buat grup transaksi","Create transaction group")
    BatchKind.JoinGroup -> invoke("Tambahkan ke grup","Add to group")
    BatchKind.ReplaceTag -> invoke("Ganti semua tag","Replace all tags")
    BatchKind.Payment -> invoke("Ubah metode pembayaran","Change payment method")
    BatchKind.AppendNote -> invoke("Tambahkan ke catatan","Append to notes")
    BatchKind.ReplaceNote -> invoke("Ganti catatan","Replace notes")
    BatchKind.ClearTags -> invoke("Kosongkan tag","Clear tags")
    BatchKind.ClearPayee -> invoke("Lepas mitra","Remove payees")
    BatchKind.ClearReference -> invoke("Hapus nomor referensi","Clear reference numbers")
    BatchKind.Trash -> invoke("Pindah ke sampah","Move to trash")
}

private fun BatchKind.glyph()=when(this) {
    BatchKind.Account -> LajurGlyph.Wallet
    BatchKind.Date -> LajurGlyph.Calendar
    BatchKind.Category -> LajurGlyph.Tiles
    BatchKind.Payee -> LajurGlyph.Person
    BatchKind.Payment -> LajurGlyph.Cards
    BatchKind.CreateGroup,BatchKind.JoinGroup -> LajurGlyph.Group
    BatchKind.AddTag,BatchKind.RemoveTag,BatchKind.ReplaceTag -> LajurGlyph.Tag
    BatchKind.AppendNote,BatchKind.ReplaceNote -> LajurGlyph.List
    BatchKind.Trash -> LajurGlyph.Trash
    else -> LajurGlyph.Clear
}

@Composable
private fun BatchPages(page: Int, size: Int, update: (Int) -> Unit) {
    val s = style
    if (size > 8) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        PeriodStep(false,s("Halaman sebelumnya","Previous page"),Modifier.testTag("batch-page-back"),
            enabled=page>0){update(page-1)}
        Label(s("Halaman ","Page ")+(page+1)+" / "+((size+7)/8),14,true,modifier=Modifier.weight(1f),
            align=androidx.compose.ui.text.style.TextAlign.Center)
        PeriodStep(true,s("Halaman berikutnya","Next page"),Modifier.testTag("batch-page-next"),
            enabled=(page+1)*8<size){update(page+1)}
    }
}

@Composable
internal fun BatchPanel(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val month = ledger.months[session.offset].month
    val matching = remember(ledger,session.filter,session.filters,month) {
        ledger.journalResult(session.journalQuery(ledger)).groups.values.flatten()
    }
    val eligible = remember(matching,ledger) { matching.filter { ledger.optimizationEligible(it) } }
    var ids by remember(eligible) { mutableStateOf(emptySet<String>()) }
    var page by remember(eligible) { mutableIntStateOf(0) }
    var lookup by remember(eligible) { mutableStateOf("") }
    var selectedOnly by remember(eligible) { mutableStateOf(false) }
    var editing by remember(eligible) { mutableStateOf(false) }
    var kind by remember { mutableStateOf<BatchKind?>(null) }
    var target by remember(kind) { mutableStateOf<String?>(null) }
    var search by remember(kind) { mutableStateOf("") }
    var groupName by remember(kind){mutableStateOf("")}
    var includeTags by remember(kind,target){mutableStateOf(false)}
    var optionPage by remember(kind,search) { mutableIntStateOf(0) }
    val selected = remember(ids,eligible) { eligible.filter { it.id in ids } }
    val action = kind
    val locked = matching.size - eligible.size
    val totals=remember(ledger,selected){ledger.selectionTotals(selected)}
    val net=totals.values.sumOf{it.first-it.second}
    var breakdown by remember(eligible){mutableStateOf(false)}
    var more by remember(eligible){mutableStateOf(false)}
    val selectionScroll=remember(page,selectedOnly,lookup){ ScrollState(0) }
    val actionsScroll=remember(more){ScrollState(0)}
    val pickerScroll=remember(kind,optionPage){ScrollState(0)}
    @Composable fun Totals() {
        if(selected.isNotEmpty()) CatalogGroup {
            CatalogRow(s("Rincian per rekening","By account"),totals.size.toString()+s(" rekening"," accounts"),
                glyph=LajurGlyph.Wallet,modifier=Modifier.testTag("batch-totals"),open={breakdown=true})
        }
    }
    if(breakdown) {
        BackHandler { breakdown=false }
        val scroll=remember { ScrollState(0) }
        val reveal=rememberReveal(Unit,Motion.PickerDuration)
        ScrollableFormWithPinnedAction(scroll,body={
            JournalSlip {
                SlipStamp(ids.size.toString()+s(" transaksi dipilih"," entries selected"),
                    s("Rincian per rekening","By account"),LajurGlyph.Wallet,"batch-breakdown")
                SlipSeam()
                ValuePair(s.grossMoney(net),Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.item)) {
                    Label(s("Selisih total","Total net"),14,true)
                }
            }
            totals.entries.forEachIndexed { i,(account,flow) ->
                Column(Modifier.fillMaxWidth().revealAt(reveal,i,travel=6f)) {
                    CatalogGroup {
                        CatalogRow(account.name,selected.count{it.account==account}.toString()+s(" transaksi"," entries"),account=account)
                        SheetRule()
                        Column(Modifier.fillMaxWidth().padding(LajurSpacing.inset),
                            verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                            ReceiptField(s("Masuk","Income"),s.grossMoney(flow.first))
                            ReceiptField(s("Keluar","Spending"),s.grossMoney(flow.second))
                            Hairline()
                            ReceiptField(s("Selisih","Net"),s.grossMoney(flow.first-flow.second))
                        }
                    }
                }
            }
        },footer={
            BareAction(if(editing)s("Kembali ke tindakan","Back to actions") else s("Kembali ke pilihan","Back to selection"),
                Modifier.fillMaxWidth().testTag("batch-close-totals")){breakdown=false}
        })
        return
    }
    if (!editing) {
        // A local search narrows the picker only. Selected IDs always refer
        // to the original filtered, eligible journal and survive paging.
        val rows=if(selectedOnly) selected else eligible
        val found=remember(rows,lookup) {
            val term=lookup.trim()
            if(term.isEmpty())rows else rows.filter { row ->
                row.note.contains(term,true) || row.category.name.contains(term,true) ||
                    row.account.matchesAccount(term) || row.date.toString().contains(term)
            }
        }
        val current=page.coerceAtMost((found.size-1).coerceAtLeast(0)/8)
        val visible=found.subList(current*8,minOf(found.size,current*8+8))
        val shown=visible.mapTo(mutableSetOf()){it.id}
        val all=shown.isNotEmpty() && ids.containsAll(shown)
        val combined=ids+shown
        val scroll=selectionScroll
        val listPhase=changePhase(visible,Motion.FilterChipDuration)
        fun update(value:Set<String>) {
            if(value.size>100)return
            ids=value
            if(value.isEmpty() && selectedOnly) { selectedOnly=false; page=0 }
        }
        ScrollableFormWithPinnedAction(scroll,body={
            if(eligible.isNotEmpty()) {
                Box(Modifier.testTag("batch-count")) {
                    JournalSegments(listOf("source","only"),if(selectedOnly)"only" else "source","batch-",
                        label={ if(it=="only")s("Terpilih","Selected")+" · "+ids.size
                            else s("Bisa diedit","Editable")+" · "+eligible.size },
                        enabled={it!="only" || ids.isNotEmpty()}) { mode ->
                        val next=mode=="only"
                        if(next!=selectedOnly) { selectedOnly=next; lookup=""; page=0 }
                    }
                }
                SearchEntry(lookup,s("Cari transaksi atau rekening","Find entry or account"),
                    "batch-find") { lookup=it; page=0 }
            }
            if(ids.isNotEmpty() && lookup.isNotBlank()) {
                val hidden=ids.size-found.count{it.id in ids}
                if(hidden>0) Label(hidden.toString()+s(" pilihan di luar hasil pencarian"," selections outside search results"),
                    12,true,s.muted,Modifier.testTag("batch-hidden"))
            }
            if(locked>0 && !selectedOnly) Label(
                s("$locked tidak ditampilkan. Transfer, koreksi, transaksi terbagi atau tertaut perlu ditinjau satu per satu.",
                    "$locked hidden. Review transfers, adjustments, split or linked entries individually."),
                13,color=s.muted,modifier=Modifier.testTag("batch-excluded"))
            if(ids.size==100) Label(s("Batas 100 transaksi tercapai.","Limit of 100 entries reached."),12,true,s.blue)
            if(found.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control),
                    verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("${current*8+1}–${current*8+visible.size}"+s(" dari "," of ")+found.size,
                            13,true,modifier=Modifier.reform(listPhase,0))
                    }
                    val title=if(all)s("Lepas halaman","Clear page") else s("Pilih halaman","Select page")
                    val pageTarget=Modifier.widthIn(max=150.dp).testTag("batch-page")
                        .semantics { contentDescription=title }
                    if(all || combined.size<=100) {
                        LajurIconAction((if(all)s("Lepas ","Clear ") else s("Pilih ","Select "))+shown.size,
                            if(all)LajurGlyph.Clear else LajurGlyph.Checklist,pageTarget) {
                            update(if(all)ids-shown else combined)
                        }
                    } else BareAction(title,pageTarget,enabled=false) {}
                }
                if(!selectedOnly && found.size>8 && found.size<=100) {
                    val union=ids+found.map { it.id }
                    BareAction(s("Pilih semua hasil","Select all matches"),Modifier.testTag("batch-all"),enabled=union.size<=100) {
                        update(union)
                    }
                }
                Box(Modifier.resizeForContent()) {
                    ReceiptStack(visible,ledger.asOf,picking=true) { index,row ->
                        val checked=row.id in ids
                        val mark=androidx.compose.animation.core.animateFloatAsState(if(checked)1f else 0f,
                            if(LocalReducedMotion.current)androidx.compose.animation.core.snap() else Motion.choiceSpec(),
                            label="Selected transaction")
                        Box(Modifier.padding(vertical=LajurSpacing.space(3)).reform(listPhase,index).drawBehind {
                            val p=mark.value.coerceIn(0f,1f)
                            if(p>0f) {
                                val corner=androidx.compose.ui.geometry.CornerRadius(13.dp.toPx())
                                drawRoundRect(s.blue.copy(.085f*p),cornerRadius=corner)
                                drawRoundRect(s.blue.copy(.36f*p),cornerRadius=corner,
                                    style=androidx.compose.ui.graphics.drawscope.Stroke(.9.dp.toPx()))
                            }
                        }) {
                            EntryLine(row,model,refunds=ledger.refundIndex,slip=true,pickIndex=index,
                                picked=checked,enabled=checked || ids.size<100,
                                onPick={update(if(checked) ids-row.id else ids+row.id)})
                        }
                    }
                }
                BatchPages(current,found.size) { page=it }
            } else Label(if(eligible.isEmpty())s("Tidak ada transaksi yang bisa dipilih.","No eligible transactions.")
                else s("Tidak ada hasil","No matches"),14,true)
            Totals()
        },footer={
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                if(ids.isNotEmpty()) BareAction(s("Bersihkan","Clear"),Modifier.testTag("batch-none")) { update(emptySet()) }
                else Label(s("Pilih 1–100","Select 1–100"),13,true,s.muted)
                CountAction(s("Lanjut","Continue")+" · "+ids.size,Modifier.weight(1f).testTag("batch-next"),
                    ids.isNotEmpty()) { editing=true }
            }
        })
        return
    }
    fun previous() {
        when {
            target!=null -> target=null
            kind!=null -> kind=null
            more -> more=false
            else -> editing=false
        }
    }
    BackHandler(enabled=!session.saving) { previous() }
    val reviewing=action!=null && (target!=null || action.clearOnly || action==BatchKind.Trash)
    val step=Triple(action,target,more)
    val reviewScroll=when {
        action==null -> actionsScroll
        !reviewing -> pickerScroll
        else -> remember(step) { ScrollState(0) }
    }
    val defaults=if(action==BatchKind.Payee)ledger.catalog.payee(target)?.defaultTags.orEmpty() else emptySet()
    val changed=remember(selected,action,target,includeTags) {
        if(!reviewing) emptyList() else selected.filter { row -> when(requireNotNull(action)) {
            BatchKind.Account -> row.account.id!=target
            BatchKind.Date -> row.date.toString()!=target
            BatchKind.Category -> row.category.id!=target
            BatchKind.AddTag -> target !in row.tagIds
            BatchKind.RemoveTag -> target in row.tagIds
            BatchKind.Payee -> row.payeeId!=target || includeTags && !row.tagIds.containsAll(defaults)
            BatchKind.ReplaceTag -> row.tagIds!=setOf(target)
            BatchKind.Payment -> row.payment!=target
            BatchKind.ClearPayee -> row.payeeId!=null
            BatchKind.ClearTags -> row.tagIds.isNotEmpty()
            BatchKind.ClearReference -> row.reference!=null
            BatchKind.AppendNote,BatchKind.ReplaceNote -> row.batchNote(action,requireNotNull(target))!=row.note
            BatchKind.CreateGroup, BatchKind.JoinGroup, BatchKind.Trash -> true
            } }
    }
    val trash=action==BatchKind.Trash
    ScrollableFormWithPinnedAction(reviewScroll,body={
        JournalSlip {
            SlipStamp(ids.size.toString()+s(" transaksi dipilih"," entries selected"),
                if(action!=null)s.batchLabel(action) else if(more)s("Tindakan lainnya","More actions") else s("Pilih tindakan","Choose an action"),
                action?.glyph() ?: LajurGlyph.Checklist,"batch-count")
            if(action==null && !more) {
                SlipSeam()
                Column(Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.item)) {
                    ValuePair(s.grossMoney(net),Modifier.fillMaxWidth(),size=16) {
                        Label(s("Selisih","Net"),14,true)
                    }
                }
            }
        }
        val reveal=rememberReveal(step,Motion.PickerDuration)
        Column(Modifier.fillMaxWidth().revealAt(reveal,0,travel=0f,initialAlpha=.72f,lateral=10f),
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) stageBody@{
            if (action == null) {
                if(!more) Totals()
                @Composable fun Section(title:String,vararg actions:BatchKind) {
                    Label(title,13,true,s.muted)
                    CatalogGroup {
                        actions.forEachIndexed { i,item ->
                            if(i>0)SheetRule()
                            val hint=when {
                                item==BatchKind.CreateGroup && ids.size !in 2..50 -> s("Pilih 2–50 transaksi","Select 2–50 entries")
                                item==BatchKind.JoinGroup && ledger.catalog.groups.none{it.transactionIds.size+ids.size<=50} ->
                                    s("Tidak ada grup yang muat","No group with enough room")
                                else -> null
                            }
                            CatalogRow(s.batchLabel(item),hint,glyph=item.glyph(),
                                tint=if(item.clearOnly)s.red else symbolColor(item.glyph()),
                                modifier=Modifier.testTag("batch-"+item.name),open=if(hint==null) ({kind=item}) else null)
                        }
                    }
                }
                if(more) {
                    Section(s("Tag","Tags"),BatchKind.RemoveTag,BatchKind.ReplaceTag,BatchKind.ClearTags)
                    Section(s("Catatan dan mitra","Notes and payees"),BatchKind.ReplaceNote,BatchKind.ClearPayee,BatchKind.ClearReference)
                    Section(s("Grup transaksi","Groups"),BatchKind.CreateGroup,BatchKind.JoinGroup)
                } else {
                    Section(s("Detail transaksi","Transaction details"),BatchKind.Category,BatchKind.Account,BatchKind.Date,
                        BatchKind.Payee,BatchKind.Payment)
                    Section(s("Tambahkan","Add"),BatchKind.AddTag,BatchKind.AppendNote)
                    CatalogGroup {
                        CatalogRow(s("Tindakan lainnya","More actions"),s("Kelola grup, tag, catatan dan mitra","Manage groups, tags, notes and payees"),
                            glyph=LajurGlyph.Sliders,modifier=Modifier.testTag("batch-more"),open={more=true})
                    }
                    CatalogGroup {
                        CatalogRow(s.batchLabel(BatchKind.Trash),s("Tinjau sebelum memindahkan","Review before moving"),
                            glyph=LajurGlyph.Trash,tint=s.red,modifier=Modifier.testTag("batch-Trash"),open={kind=BatchKind.Trash})
                    }
                }
                return@stageBody
            }
            val options = remember(action,ledger,selected,s.english) {
                when(action) {
                    BatchKind.Account -> ledger.batchAccounts(selected).map { it.id to it.name }
                    BatchKind.Category -> ledger.categories.filter { cat -> !cat.protected && selected.any { it.category != cat } }
                        .map { it.id to it.name }
                    BatchKind.AddTag, BatchKind.RemoveTag -> ledger.catalog.tags.filter { tag ->
                        selected.any { (tag.id in it.tagIds) == (action == BatchKind.RemoveTag) }
                    }.map { it.id to it.name }
                    BatchKind.ReplaceTag -> ledger.catalog.tags.filter{t->selected.any{it.tagIds!=setOf(t.id)}}.map{it.id to it.name}
                    BatchKind.Payee -> ledger.catalog.payees.filter{p->selected.any{it.payeeId!=p.id || !it.tagIds.containsAll(p.defaultTags)}}.map{it.id to it.name}
                    BatchKind.JoinGroup -> ledger.sortedTransactionGroups(2).filter{it.transactionIds.size+selected.size<=50}
                        .map{it.id to it.name+" · "+it.transactionIds.size+" → "+(it.transactionIds.size+selected.size)+"/50"}
                    BatchKind.Payment -> payments.filter{method->selected.any{it.payment!=method}}.map{it to s.payment(it)}
                    else -> emptyList()
                }
            }
            val choice = if(action==BatchKind.CreateGroup || action.noteEdit) target?.let{it to it} else options.find { it.first==target }
            if(action==BatchKind.Date && target==null){
                val bounds=remember(selected){ledger.batchDates(selected)}
                if(bounds.first>bounds.last) Label(s("Tanggal tidak cocok untuk semua pilihan.","No common date available."),14,true,s.muted)
                else {
                    Label(s("Pilih satu tanggal untuk semua. Jam tiap transaksi tetap.",
                        "Choose one date for all entries. Times stay the same."),14,color=s.muted)
                    CatalogGroup {
                        PlanningCalendar(null,bounds.first,bounds.last,"batch-date",selected.first().date,true,null){day->
                            target=day?.toString()
                        }
                    }
                }
                return@stageBody
            }
            if (action==BatchKind.CreateGroup && choice==null) {
                val focus=androidx.compose.ui.platform.LocalFocusManager.current
                Field(groupName,s("Nama grup","Group name"),"batch-group-name",caption=true){groupName=it.take(100)}
                Action(s("Periksa grup","Review group"),Modifier.fillMaxWidth().testTag("batch-group-review"),enabled=groupName.isNotBlank()){
                    focus.clearFocus()
                    target=groupName.trim()
                }
                return@stageBody
            }
            if(action.noteEdit && choice==null){
                val trimmed=groupName.trim()
                val valid=trimmed.isNotBlank() && trimmed.none{it.isISOControl()} &&
                    selected.all{it.batchNote(action,trimmed).length<=1000}
                Field(groupName,s("Catatan","Note"),"batch-note",caption=true){if(it.length<=1000)groupName=it}
                if(!valid && trimmed.isNotEmpty())Label(s("Periksa teks. Maksimal 1.000 karakter setelah digabung.",
                    "Check the text. Combined notes cannot exceed 1,000 characters."),13,color=s.red)
                Action(s("Tinjau catatan","Review notes"),Modifier.fillMaxWidth().testTag("batch-note-review"),enabled=valid){target=trimmed}
                return@stageBody
            }
            if (!reviewing) {
                if(action==BatchKind.Account) Label(s("Pilih rekening yang sudah aktif pada semua tanggal transaksi.",
                    "Choose an account open on all selected dates."),13,color=s.muted)
                if (options.isEmpty()) Label(s("Tidak ada perubahan yang tersedia.","No changes available."),13,color=s.muted)
                if (options.size>8) SearchEntry(search,when(action){
                    BatchKind.Account->s("Cari rekening","Find account")
                    BatchKind.Category->s("Cari kategori","Find category")
                    BatchKind.Payee->s("Cari mitra","Find payee")
                    BatchKind.JoinGroup->s("Cari grup","Find group")
                    BatchKind.Payment->s("Cari pembayaran","Find payment")
                    else->s("Cari tag","Find tag")
                },"batch-search") { search=it }
                val found = options.filter { it.second.contains(search.trim(),true) }
                val matches=found.drop(optionPage*8).take(8)
                val update=changePhase(matches,Motion.FilterChipDuration)
                if(found.isEmpty() && options.isNotEmpty()) Label(s("Tidak ada hasil","No matches"),13,true,s.muted)
                CatalogGroup(picker=true) {
                    matches.forEachIndexed { index, option ->
                        if(index>0) SheetRule()
                        val field=when(action) {
                            BatchKind.Account -> "account"
                            BatchKind.Category -> "category"
                            BatchKind.Payment -> "payment"
                            BatchKind.Payee -> "payee"
                            BatchKind.JoinGroup -> "group"
                            else -> "tag"
                        }
                        JournalOption(ledger,field,option.first,option.second,null,
                            Modifier.testTag("batch-target-$index").reform(update,index)) { target=option.first }
                    }
                }
                BatchPages(optionPage,found.size) { optionPage=it }
                return@stageBody
            }
            fun formatDay(day:LocalDate)=s.day(day)+" "+day.year
            val unchanged=selected.size-changed.size
            Label(s("Tinjau perubahan","Review changes"),14,true,s.muted)
            if(action==BatchKind.Date) Label(formatDay(LocalDate.parse(target)),18,true)
            else choice?.let { Label(it.second,18,true) }
            Label(s("${changed.size} berubah · $unchanged tetap","${changed.size} changing · $unchanged unchanged"),
                14,true,s.blue,modifier=Modifier.testTag("batch-impact"))
            if(action==BatchKind.Date) Label(s("Saldo tetap. Laporan per tanggal dapat berubah.",
                "Balances stay the same. Reports by date may change."),13,color=s.muted)
            if(action==BatchKind.Account && changed.isNotEmpty()) {
                val dest=ledger.accounts.single{it.id==target}
                Label(s("Saldo total tetap. Saldo tiap rekening setelah perubahan",
                    "Total unchanged. Account balances after this change"),13,color=s.muted)
                CatalogGroup {
                    (listOf(dest)+changed.map{it.account}.distinct()).forEachIndexed { i,a ->
                        if(i>0) SheetRule()
                        val before=ledger.balances.getValue(a).toBigInteger()
                        val delta=if(a==dest) changed.sumOf{it.signed.toBigInteger()}
                            else -changed.filter{it.account==a}.sumOf{it.signed.toBigInteger()}
                        CatalogRow(a.name,s.grossMoney(before)+" → "+s.grossMoney(before+delta),account=a)
                    }
                }
            }
            if(action.clearOnly || action==BatchKind.ReplaceNote)Label(s("Periksa data yang akan ditimpa. Saldo tetap.",
                "Review the details to be overwritten. Balances stay the same."),14,true,s.red)
            if(changed.isEmpty())Label(s("Tidak ada perubahan.","Nothing to change."),13,color=s.muted)
            if(defaults.isNotEmpty()) CatalogGroup {
                CatalogRow(s("Tambahkan tag penerima","Add payee tags"),ledger.catalog.tags.filter{it.id in defaults}.joinToString{it.name},
                    mode=RowMode.Check(includeTags),modifier=Modifier.testTag("batch-payee-tags"),open={includeTags=!includeTags})
            }
            if(action==BatchKind.ReplaceTag)Label(s("Semua tag lama akan diganti dengan satu tag ini.","This tag replaces all existing tags."),14,true,s.red)
            if(action==BatchKind.CreateGroup || action==BatchKind.JoinGroup)
                Label(s("Hanya keanggotaan grup yang berubah. Saldo tetap.","Only group membership changes. Balances stay the same."),13,color=s.muted)
            if (action==BatchKind.Category) Label(s("Tag lama tetap ada. Tag bawaan kategori baru ikut ditambahkan.",
                "Keep existing tags and add the new category defaults."),12,color=s.muted)
            if (trash) Label(s("Saldo akan berubah. Transaksi bisa dipulihkan dari sampah.",
                "Balances will change. Transactions can be restored from trash."),13,color=s.muted)
            if (session.saveFailed) Label(s("Perubahan gagal. Tidak ada transaksi yang diubah.",
                "Could not apply. No transactions changed."),13,color=s.red)
            val reviewPage = remember(action,target,includeTags) { mutableIntStateOf(0) }
            CatalogGroup {
                changed.drop(reviewPage.intValue*8).take(8).forEachIndexed { index,row ->
                    if(index>0) SheetRule()
                    val detail=when(action){
                        BatchKind.Account -> row.account.name+" → "+choice?.second
                        BatchKind.Date -> s("Sebelumnya · ","Previously · ")+formatDay(row.date)
                        BatchKind.AddTag,BatchKind.RemoveTag -> {
                            fun names(ids:Set<String>)=ledger.catalog.tags.filter{it.id in ids}.joinToString{it.name}.ifBlank{"—"}
                            val after=if(action==BatchKind.AddTag)row.tagIds+requireNotNull(target) else row.tagIds-requireNotNull(target)
                            when {
                                row.tagIds.isEmpty() -> s("Tag baru · ","New tag · ")+names(after)
                                after.isEmpty() -> s("Lepas tag · ","Remove tag · ")+names(row.tagIds)
                                else -> names(row.tagIds)+" → "+names(after)
                            }
                        }
                        BatchKind.Category -> row.category.name+" → "+choice?.second
                        BatchKind.Payment -> s.payment(row.payment)+" → "+choice?.second
                        BatchKind.ClearTags -> ledger.catalog.tags.filter{it.id in row.tagIds}.joinToString{it.name}+" → —"
                        BatchKind.ClearReference -> row.reference.orEmpty()+" → —"
                        BatchKind.ClearPayee -> (ledger.catalog.payee(row.payeeId)?.name?:"—")+" → —"
                        BatchKind.AppendNote,BatchKind.ReplaceNote -> row.batchNote(action,requireNotNull(target))
                        BatchKind.Payee -> (ledger.catalog.payee(row.payeeId)?.name ?: "—")+" → "+choice?.second
                        BatchKind.ReplaceTag -> ledger.catalog.tags.filter{it.id in row.tagIds}.joinToString{it.name}.ifBlank{"—"}+" → "+choice?.second
                        else -> row.category.name+" · "+row.account.name
                    }
                    CatalogRow(row.note.ifBlank { row.category.name },detail,amount=row.signed,account=row.account)
                }
            }
            BatchPages(reviewPage.intValue,changed.size) { reviewPage.intValue=it }
        }
    },footer={
        if(reviewing) {
            val count=changed.size
            IntentAction(if(trash) s("Pindahkan $count ke sampah","Move $count to trash") else s("Terapkan pada $count transaksi","Apply to $count entries"),
                Modifier.fillMaxWidth().testTag("batch-confirm"),if(trash || action==BatchKind.ReplaceTag || action==BatchKind.ReplaceNote || action.clearOnly) ActionIntent.Destructive else ActionIntent.Primary,
                !session.saving && changed.isNotEmpty()) { model.commitJournalBatch(ledger,JournalChange(ids,action,target,includeTags)) }
        }
        BareAction(when {
            action==null && !more -> s("Ubah pilihan","Edit selection")
            target==null -> s("Kembali ke tindakan","Back to actions")
            else -> s("Kembali ke pilihan","Back to options")
        },Modifier.fillMaxWidth().testTag("batch-edit-selection"),enabled=!session.saving){previous()}
    })
}
