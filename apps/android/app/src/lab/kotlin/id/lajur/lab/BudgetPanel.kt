package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.lajur.mobile.checkedSum
import id.lajur.mobile.parseLabAmount
import java.util.UUID

private fun Style.budgetIssue(issue:BudgetIssue)=when(issue){
    BudgetIssue.Missing->invoke("Alokasi tidak ditemukan.","Allocation no longer exists.")
    BudgetIssue.Invalid->invoke("Periksa nama, nominal, kategori dan grup.","Check name, amount, categories and group.")
    BudgetIssue.CategoryConflict->invoke("Kategori atau cabangnya sudah digunakan alokasi lain.","A category or its branch is already allocated elsewhere.")
}
private fun budgetAmount(digits:String):Long? =
    if(digits.isNotEmpty()&&digits.length<=12&&digits.all{it=='0'})0L else parseLabAmount(digits)

@Composable private fun BudgetEnvelope(assigned:Long,remaining:Long): Unit = LajurSlot(UiPart.Section) {
    val s=style
    val consumed=if(assigned>0) (1.0-remaining.toDouble()/assigned).coerceIn(0.0,1.0) else 0.0
    val available=if(assigned>0) 1.0-consumed else 0.0
    val clock=rememberReveal(assigned to remaining,Motion.ChartDuration)
    val description=s("Porsi anggaran terpakai dan tersisa","Used and available budget proportions")
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(42.dp).semantics {
        contentDescription=description
    }) {
        val radius=androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
        val h=size.height*.72f
        val y=4.dp.toPx()
        val gap=2.dp.toPx()
        val p=Motion.reveal(clock.value,0)
        val cut=size.width*consumed.toFloat()
        drawRoundRect(s.field,androidx.compose.ui.geometry.Offset(0f,y+4.dp.toPx()),androidx.compose.ui.geometry.Size(size.width,h),radius)
        drawRoundRect(s.field,androidx.compose.ui.geometry.Offset(0f,y),androidx.compose.ui.geometry.Size(size.width,h),radius)
        if(consumed>0.0) drawRoundRect(s.red.copy(alpha=.83f),androidx.compose.ui.geometry.Offset(0f,y),
            androidx.compose.ui.geometry.Size((cut-gap).coerceAtLeast(0f)*p,h),radius)
        if(available>0.0) drawRoundRect(s.green,androidx.compose.ui.geometry.Offset(cut,y),
            androidx.compose.ui.geometry.Size((size.width-cut).coerceAtLeast(0f)*p,h),radius)
    }
}

@Composable private fun ReviewFact(name:String, result:String) {
    val s=style
    val row=Modifier.fillMaxWidth().semantics(mergeDescendants=true){}.padding(vertical=LajurSpacing.compact)
    if(LocalDensity.current.fontScale>1.15f) {
        Column(row,verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(3))){
            Label(name,13,color=s.muted)
            Label(result,14,true)
        }
    } else Row(row,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
        Label(name,13,color=s.muted,modifier=Modifier.weight(1f))
        Label(result,14,true,modifier=Modifier.weight(1f),align=TextAlign.End)
    }
}

@Composable private fun MonthReview(source:String, target:String, total:Long, plan:BudgetPlan, firstArchive:Boolean) {
    val s=style
    Card(Modifier.testTag("budget-review-amount")) {
        PanelHeading(LajurGlyph.Calendar,target,s("Batas belanja","Spending limit"))
        FittedRollingMoney(total,32)
        SheetRule()
        val n=plan.lines.size
        val detail=when(n){
            0 -> s("Belum ada alokasi","No allocations yet")
            1 -> plan.lines.single().name
            else -> s("$n alokasi","$n allocations")
        }
        Label(detail,14,true)
        if(n>0) Label(s("Sama seperti ","Limits from ")+source,13,color=s.muted)
    }
    Card {
        ReviewFact(source,s("Masuk riwayat","Archived"))
        SheetRule()
        ReviewFact(s("Sisa anggaran","Unused budget"),s("Tidak dibawa","Not carried over"))
        SheetRule()
        ReviewFact(s("Saldo rekening","Account balance"),s("Tetap","Unchanged"))
    }
    if(firstArchive) {
        Row(Modifier.fillMaxWidth().testTag("budget-format-warning").semantics(mergeDescendants=true){}
            .padding(horizontal=6.dp,vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
            Label("ⓘ",16,true,s.blue)
            Label(s("Setelah ini, buku tidak bisa dibuka di versi lama.",
                "Older versions will no longer open this book."),13,modifier=Modifier.weight(1f))
        }
    }
}

@Composable internal fun BudgetPanel(session:Session,ledger:Ledger,model:LabModel): Unit = LajurSlot(UiPart.Page) {
    val s=style
    // The dashboard notice is behind the modal and has no accessible
    // semantics while the sheet owns focus. Report the failure here too.
    val disk by model.storage.state.collectAsStateWithLifecycle()
    if(session.panel==Panel.Budget && (disk==DiskStatus.WriteFailed || disk==DiskStatus.Changed)) {
        val retryable=disk==DiskStatus.WriteFailed
        Card(Modifier.testTag("budget-disk-error").semantics { liveRegion=LiveRegionMode.Polite }) {
            PanelHeading(LajurGlyph.Shield,
                if(retryable)s("Belum tersimpan di HP","Not saved on this device")
                else s("Simpan otomatis berhenti","Autosave paused"),
                if(retryable)s("Perubahan masih di sesi ini. Coba lagi sebelum menutup aplikasi.",
                    "Changes are still in this session. Retry before closing the app.")
                else s("Salinan di HP belum bisa dipastikan. Buku ini tidak akan menimpanya.",
                    "The device copy could not be verified. This session will not overwrite it."))
            if(retryable) {
                Spacer(Modifier.height(LajurSpacing.caption))
                Action(s("Coba simpan lagi","Retry save"),Modifier.fillMaxWidth().testTag("budget-disk-retry"),true) {
                    if(model.storage.state.value==DiskStatus.WriteFailed) model.storage.enable()
                }
            }
        }
        return@LajurSlot
    }
    if(session.panel==Panel.Budget && session.historyPlanId!=null){
        val prior=ledger.catalog.budgetHistory.singleOrNull{it.id==session.historyPlanId}
        if(prior!=null){
            Card{
                PanelHeading(LajurGlyph.Calendar,s.month(java.time.YearMonth.from(prior.start)),s("Arsip anggaran","Budget archive"))
                FittedRollingMoney(prior.lines.fold(0L){sum,line->checkedSum(sum,line.assigned)},26)
                Label(s("Total alokasi","Total assigned"),13,color=s.muted)
            }
            BudgetReview(ledger,prior,model)
            ArchivedLines(ledger,prior,model)
        }else Label(s("Periode tidak ditemukan","Period unavailable"),14)
        Action(s("Anggaran saat ini","Current budget"),Modifier.fillMaxWidth().testTag("budget-current")){
            model.update{if(panel==Panel.Budget && ledger===session.ledger)copy(historyPlanId=null)else this}
        }
        return@LajurSlot
    }
    val firstMonth = if(ledger.catalog.budget==null) java.time.YearMonth.from(ledger.asOf) else null
    if(firstMonth!=null && session.panel!=Panel.BudgetLineCreate) {
        if(session.panel!=Panel.Budget) {
            Label(s.budgetIssue(BudgetIssue.Missing),color=s.red)
            return@LajurSlot
        }
        EmptyPanel(LajurGlyph.Target,s("Anggaran pertamamu","Your first budget"),
            s("Pilih kategori untuk ","Choose categories for ")+s.month(firstMonth)+
                s(". Atur batas belanja tanpa mengubah saldo.",". Set a spending limit without changing your balance."),
            scene=BookScene.Allocation) {
            val expectedBook=ledger
            Action(s("Tambah alokasi","Add allocation"),Modifier.fillMaxWidth().testTag("budget-create"),true) {
                model.update {
                    if(panel!=Panel.Budget || this.ledger!==expectedBook) this
                    else copy(panel=Panel.BudgetLineCreate,selectedBudgetLineId=UUID.randomUUID().toString(),budgetIssue=null)
                }
            }
        }
        return@LajurSlot
    }
    val budget=ledger.catalog.budget?:initialBudget(requireNotNull(firstMonth))
    val line=budget.lines.firstOrNull{it.id==session.selectedBudgetLineId}
    fun navigate(panel:Panel)=model.update{copy(panel=panel,budgetIssue=null)}
    @Composable fun Error(){session.budgetIssue?.let{Label(s.budgetIssue(it),13,color=s.red)}}
    when(session.panel){
        Panel.Budget->{
            val activity=remember(ledger,budget){budget.lines.associate{it.id to ledger.budgetNet(it,budget)}}
            val assigned=budget.lines.fold(0L){sum,row->checkedSum(sum,row.assigned)}
            val net=activity.values.fold(0L,::checkedSum)
            val remaining=checkedSum(assigned,net)
            if(session.startedEmpty && budget.monthly() && ledger.asOf>=budget.end) {
                val target=java.time.YearMonth.from(ledger.asOf)
                val source=s.month(java.time.YearMonth.from(budget.start))
                val next=s.month(target)
                var review by remember(budget,target,session.clockConflict){mutableStateOf(false)}
                androidx.activity.compose.BackHandler(review) { if(!session.saving)review=false }
                if(session.clockConflict) {
                    Label(s("Periksa tanggal HP sebelum memulai bulan baru.",
                        "Check the device date before starting a month."),color=s.red)
                    return@LajurSlot
                }
                if(review) {
                    MonthReview(source,next,assigned,budget,ledger.catalog.budgetHistory.isEmpty())
                    Error()
                    Action(s("Mulai ","Start ")+next,Modifier.fillMaxWidth().testTag("budget-next-confirm"),true,!session.saving) {
                        model.applyBudget(BudgetChange.NextMonth(budget.id,target),ledger)
                    }
                    Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("budget-next-cancel"),enabled=!session.saving){review=false}
                    return@LajurSlot
                }
                Card {
                    PanelHeading(LajurGlyph.Calendar,s("Anggaran ","Budget for ")+next,
                        if(budget.lines.isEmpty())s("Mulai tanpa alokasi.","Start without allocations.")
                        else s("Gunakan batas belanja dari ","Reuse spending limits from ")+source+"?")
                    Spacer(Modifier.height(LajurSpacing.caption))
                    Action(s("Tinjau anggaran","Review budget"),Modifier.fillMaxWidth().testTag("budget-next"),true,!session.saving){review=true}
                }
            } else if (session.startedEmpty && ledger.asOf<budget.start) {
                Label(s("Anggaran ini dimulai setelah tanggal HP. Periksa tanggal sebelum mengubahnya.",
                    "This plan starts after the current device date. Check the date before editing."),13,color=s.muted)
                return@LajurSlot
            }
            RevealItem(0){Card{
                @Composable fun Title(modifier:Modifier){
                    Column(modifier){
                        Label(budget.name,18,true)
                        Label(s.day(budget.start)+" – "+s.day(budget.end.minusDays(1))+" "+budget.start.year,12,color=s.muted)
                    }
                }
                @Composable fun Rename(modifier:Modifier){
                    Action(s("Ubah nama","Rename"),modifier.testTag("budget-rename")){navigate(Panel.BudgetRename)}
                }
                if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f || budget.name.length>24){
                    Title(Modifier.fillMaxWidth())
                    Rename(Modifier.fillMaxWidth())
                }else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Title(Modifier.weight(1f))
                    Rename(Modifier)
                }
                Spacer(Modifier.height(LajurSpacing.space(3)))
                Label(s("Sisa anggaran","Budget remaining"),13,color=s.muted)
                FittedRollingMoney(remaining,34,if(remaining<0)s.red else s.text)
                // Display the allocation envelope as real consumed/remaining
                // capacity. No fictional forecast or interpolated money.
                BudgetEnvelope(assigned,remaining)
                if(remaining<0) Label(s("Melebihi alokasi","Above allocation"),12,true,s.red)
            }}
            RevealItem(1){Card{
                ValuePair(s.money(assigned)){Label(s("Dialokasikan","Assigned"),13,color=s.muted)}
                ValuePair(s.money(net,true),ink=if(s.masked)s.text else if(net<0)s.red else s.green){
                    Label(s("Aktivitas bersih","Net activity"),13,color=s.muted)
                }
            }}
            ShortfallReview(ledger,budget,activity,model,session.saving)
            var compare by rememberReading("BudgetPanel.compare"){ mutableStateOf(false) }
            RevealItem(2) {
                @Composable fun Add(mod:Modifier) {
                    Action(s("Tambah alokasi","Add allocation"),mod.testTag("budget-create"),true) {
                        model.update { copy(panel=Panel.BudgetLineCreate,selectedBudgetLineId=UUID.randomUUID().toString(),budgetIssue=null) }
                    }
                }
                @Composable fun Compare(mod:Modifier) {
                    Action(if(compare) s("Tutup","Hide comparison") else s("Bandingkan","Compare"),
                        mod.testTag("budget-compare")) { compare=!compare }
                }
                if (LocalDensity.current.fontScale>1.15f) {
                    Add(Modifier.fillMaxWidth())
                    Compare(Modifier.fillMaxWidth())
                } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                    Add(Modifier.weight(1.1f).fillMaxHeight())
                    Compare(Modifier.weight(1f).fillMaxHeight())
                }
                MotionVisibility(compare) { CompareBudget(ledger,budget) }
            }
            val groups=budget.groups.map{it.id to it.name}+listOf(null to s("Tanpa grup","Ungrouped"))
            groups.forEachIndexed{index,(groupId,groupName)->
                val rows=budget.lines.filter{it.groupId==groupId}
                if(rows.isNotEmpty())RevealItem(index+3){
                    Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(7))){
                        Label(groupName,13,true,color=s.muted,modifier=Modifier.padding(start=5.dp))
                        CatalogGroup{
                            rows.forEachIndexed{i,row->
                                if(i>0)SheetRule()
                                val netLine=activity.getValue(row.id)
                                CatalogRow(row.name,s("Alokasi ","Assigned ")+s.money(row.assigned),checkedSum(row.assigned,netLine),
                                    modifier=Modifier.testTag("budget-"+row.id),open={model.update{copy(panel=Panel.BudgetLineDetail,selectedBudgetLineId=row.id,budgetIssue=null)}})
                                Box(Modifier.padding(start=12.dp,end=12.dp,bottom=9.dp)){
                                    Meter((-netLine).coerceAtLeast(0),row.assigned,if(checkedSum(row.assigned,netLine)<0)s.red else s.green)
                                }
                            }
                        }
                    }
                }
            }
            BudgetReview(ledger,budget,model)
            BudgetPace(ledger,budget,null,assigned,net)
            if(ledger.catalog.budgetHistory.isNotEmpty()) BudgetHistory(ledger,model)
            LayoutEditor(ledger,budget,activity,model,session.saving)
            if(budget.lines.isEmpty())RevealItem(4){
                EmptyPanel(LajurGlyph.Target,s("Belum ada alokasi kategori","No category allocations"),
                    s("Pilih Tambah alokasi untuk mengatur batas belanja per kategori.","Choose Add allocation to set limits by category."))
            }
        }
        Panel.BudgetLineDetail->{
            if(line==null)return@LajurSlot
            val rows=remember(ledger,budget,line){ledger.budgetAllocations(line,budget).sortedByDescending{it.first.date}.toList()}
            val net=rows.fold(0L){sum,pair->checkedSum(sum,pair.second)}
            val remaining=checkedSum(line.assigned,net)
            RevealItem(0){Card{
                Label(line.name,22,true)
                Label(s.day(budget.start)+" – "+s.day(budget.end.minusDays(1)),13,color=s.muted)
                Label(s("Sisa anggaran","Budget remaining"),12,color=s.muted)
                FittedRollingMoney(remaining,34,if(remaining<0)s.red else s.text)
                Meter((-net).coerceAtLeast(0),line.assigned,if(remaining<0)s.red else s.green)
                ValuePair(s.money(line.assigned)){Label(s("Dialokasikan","Assigned"),13,color=s.muted)}
                ValuePair(s.money(net,true)){Label(s("Aktivitas bersih","Net activity"),13,color=s.muted)}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    Action(s("Atur nominal","Set amount"),Modifier.weight(1f).testTag("budget-assign"),true){navigate(Panel.BudgetAssign)}
                    Action(s("Ubah","Edit"),Modifier.weight(1f).testTag("budget-edit")){navigate(Panel.BudgetLineEdit)}
                }
            }}
            RevealItem(2){CatalogGroup{
                CatalogRow(s("Grup","Group"),budget.groups.firstOrNull{it.id==line.groupId}?.name?:s("Tanpa grup","Ungrouped"))
                SheetRule()
                CatalogRow(s("Kategori","Categories"),line.categoryIds.map{ledger.categoryPath(it)}.sorted().joinToString(", "))
            }}
            BudgetPace(ledger,budget,line,line.assigned,net)
            RevealItem(3){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Label(s("Aktivitas transaksi","Transaction activity"),16,true,modifier=Modifier.weight(1f))
                Label(rows.size.toString(),13,color=s.muted)
            }}
            if (rows.isNotEmpty()) Action(s("Buka di jurnal","Open in journal"), Modifier.fillMaxWidth().testTag("budget-journal")) {
                model.update { openJournal(JournalFilter(source=JournalSource.Budget(line.id))) }
            }
            if(rows.isEmpty())RevealItem(4){
                EmptyPanel(LajurGlyph.Activity,s("Belum ada aktivitas","No activity yet"),
                    s("Transaksi dalam kategori dan periode di atas akan muncul di sini.",
                      "Entries in the categories and period above will appear here."))
            }
            else CatalogGroup{
                rows.forEachIndexed{i,(entry,contribution)->
                    if(i>0)SheetRule()
                    RevealItem(i+4){CatalogRow(entry.note.ifBlank{entry.category.name},
                        s.day(entry.date)+" · "+entry.account.name,contribution,modifier=Modifier.testTag("budget-tx-"+entry.id),
                        open={model.update{copy(panel=Panel.Receipt,receipt=entry,receiptOrigin=Panel.BudgetLineDetail)}})}
                }
            }
            RevealItem(rows.size+5){IntentAction(s("Hapus alokasi","Delete allocation"),Modifier.fillMaxWidth().testTag("budget-delete"),
                ActionIntent.Destructive,!session.saving){navigate(Panel.BudgetLineDelete)}}
        }
        Panel.BudgetLineCreate,Panel.BudgetLineEdit->{
            val creating=session.panel==Panel.BudgetLineCreate
            if(!creating&&line==null)return@LajurSlot
            val id=session.selectedBudgetLineId?:return@LajurSlot
            var initialDigits by rememberReading("BudgetPanel.initialDigits",id){mutableStateOf("")}
            val initialAmount=if(initialDigits.isEmpty())0L else budgetAmount(initialDigits)
            var name by rememberReading("BudgetPanel.name"){mutableStateOf(line?.name.orEmpty())}
            var categories by rememberReading("BudgetPanel.categories"){mutableStateOf(line?.categoryIds.orEmpty())}
            var groupId by rememberReading("BudgetPanel.groupId"){mutableStateOf(line?.groupId)}
            TrackPageChoices(initialDigits,name,categories,groupId)
            val picker=rememberFormPicker("BudgetPanel.categoryPicker")
            val groupsOpen=picker.value=="groups"
            val suggesting=picker.value=="suggest-allocation"
            val choices=remember(ledger,budget,id){ledger.orderedCategories().filterNot{it.protected}}
            FormWithPinnedAction(body={
                RevealItem(0){Card{
                    Label(s("Nama alokasi","Allocation name"),12,true,s.muted)
                    Field(name,s("Nama","Name"),"budget-line-name"){name=it.take(100)}
                    if(firstMonth!=null) {
                        Label(s("Batas belanja · ","Spending limit · ")+s.month(firstMonth),12,true,s.muted)
                        Field(initialDigits,s("Rp0","Rp0"),"budget-first-amount",true,23){initialDigits=it}
                        Label(s("Bisa diubah nanti. Saldo rekening tetap sama.","You can edit it later. Account balances stay the same."),12,color=s.muted)
                    } else if(creating)Label(s("Atur nominal setelah menambahkan alokasi.","Set the amount after adding the allocation."),12,color=s.muted)
                }}
                if(budget.groups.isNotEmpty() || groupId!=null) RevealItem(1){CatalogGroup{
                    CatalogRow(s("Grup","Group"),budget.groups.firstOrNull{it.id==groupId}?.name?:s("Tanpa grup","Ungrouped"),
                        modifier=Modifier.testTag("budget-line-group"),mode=RowMode.Disclosure(groupsOpen),open={picker.value=if(groupsOpen)null else "groups"})
                    MotionVisibility(groupsOpen,follow=true){CatalogGroup(picker=true, radioGroup=true){
                        SheetRule();CatalogRow(s("Tanpa grup","Ungrouped"),mode=RowMode.Radio(groupId==null),open={groupId=null;picker.value=null})
                        budget.groups.forEach{group->SheetRule();CatalogRow(group.name,modifier=Modifier.testTag("budget-group-"+group.id),mode=RowMode.Radio(groupId==group.id),open={groupId=group.id;picker.value=null})}
                    }}
                }}
                if(creating && firstMonth==null){
                    InsightFold("suggest-allocation",s("Kategori yang belum dialokasikan","Unallocated categories"),group=picker){
                        val free=remember(ledger,budget){ledger.unassigned(budget).filter{(c,_)->
                            !c.protected && ledger.budgetConflict(budget,c.id,null)==null
                        }}
                        if(free.isEmpty())Label(s("Tidak ada aktivitas yang dapat dipilih.","No eligible activity."),14)
                        for((c,n) in free){
                            val inherited=ledger.categoryAncestors(c.id).any{it in categories}
                            CatalogRow(ledger.categoryPath(c.id),if(inherited)s("Termasuk kategori induk","Included with parent")else s.grossMoney(n),
                                mode=RowMode.Check(c.id in categories||inherited),modifier=Modifier.testTag("suggest-"+c.id),
                                open=if(inherited||session.saving)null else ({
                                    categories=if(c.id in categories)categories-c.id else ledger.collapseBudgetCategories(categories+c.id)
                                    if(name.isBlank())name=c.name.take(100)
                                }))
                        }
                        Action(s("Kembali ke semua kategori","Back to all categories"),Modifier.fillMaxWidth().testTag("suggest-done")){
                            picker.value=null
                        }
                    }
                }
                RevealItem(2){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
                    PanelHeading(LajurGlyph.Tiles,s("Kategori","Categories")+" · "+categories.size,
                        choices.filter{it.id in categories}.joinToString(", "){it.name}.ifBlank{null})
                    Label(s("Kategori yang dipilih mencakup subkategorinya. Satu cabang tidak boleh masuk dua alokasi.","A selected category includes its descendants. A branch cannot belong to two allocations."),12,color=s.muted)
                }}
                var term by remember(id,suggesting){mutableStateOf("")}
                if (!suggesting && choices.size > 6) {
                    SearchEntry(term,s("Cari kategori","Find category"),"budget-category-search"){term=it}
                }
                val visible=remember(choices,term){
                    if(term.isBlank()) choices else choices.filter{ledger.categoryPath(it.id).contains(term.trim(),true)}
                }
                if(!suggesting && visible.isEmpty()) Label(s("Tidak ada kategori yang cocok","No matching categories"),14,color=s.muted)
                if(!suggesting && visible.isNotEmpty()) CatalogGroup{
                    visible.forEachIndexed{i,c->
                        if(i>0)SheetRule()
                        val selected=c.id in categories
                        val inherited=ledger.categoryAncestors(c.id).any{it in categories}
                        val conflict=ledger.budgetConflict(budget,c.id,id)
                        val enabled=!session.saving&&!inherited&&(conflict==null||selected)
                        RevealItem(i+3){Row(Modifier.fillMaxWidth().heightIn(min=52.dp)
                            .testTag("budget-category-"+c.id)
                            .motionCheckbox(selected||inherited,enabled){
                                categories=if(selected)categories-c.id else ledger.collapseBudgetCategories(categories+c.id)
                                if(name.isBlank())name=c.name.take(100)
                            }.padding(start=(12+ledger.categoryAncestors(c.id).size*10).dp,end=12.dp,top=6.dp,bottom=6.dp),
                            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control),verticalAlignment=Alignment.CenterVertically){
                            SelectionGlyph(selected||inherited,Modifier.size(28.dp),multiple=true)
                            Entity(c)
                            Column(Modifier.weight(1f)){
                                Label(c.name,14,selected,color=if(enabled||inherited)s.text else s.muted)
                                if(inherited)Label(s("Termasuk kategori induk","Included with parent"),12,color=s.muted)
                                else if(conflict!=null&&!selected)Label(s("Sudah di ","Already in ")+conflict.name,12,color=s.muted)
                            }
                        }}
                    }
                }
                Error()
            },footer={
                val selection = BudgetChange.SaveLine(id,name.trim(),categories,groupId,creating,firstMonth,initialAmount?:0L)
                Action(s("Simpan alokasi","Save allocation"),Modifier.fillMaxWidth().testTag("budget-line-save"),true,
                    !session.saving && selection.name.isNotBlank() && selection.categories.isNotEmpty() && initialAmount!=null){
                    model.applyBudget(selection,ledger)
                }
            })
        }
        Panel.BudgetAssign->{
            if(line==null)return@LajurSlot
            var digits by rememberReading("BudgetPanel.digits"){mutableStateOf(line.assigned.toString())}
            TrackPageChoices(digits)
            val parsed=budgetAmount(digits)
            RevealItem(0){Card{
                Label(line.name,18,true)
                Label(s.day(budget.start)+" – "+s.day(budget.end.minusDays(1)),13,color=s.muted)
                Label(s("Nominal alokasi","Allocation amount"),12,true,s.muted)
                Field(digits,s("Nominal","Amount"),"budget-assign-amount",true,26){digits=it}
                Label(s("Berlaku untuk periode ini. Saldo rekening tetap sama.","Applies to this period. Account balances stay the same."),12,color=s.muted)
            }}
            Error()
            RevealItem(1){Action(s("Simpan nominal","Save amount"),Modifier.fillMaxWidth().testTag("budget-assign-save"),true,!session.saving&&parsed!=null){
                model.applyBudget(BudgetChange.Assign(line.id,requireNotNull(parsed)))
            }}
        }
        Panel.BudgetRename->{
            var name by rememberReading("BudgetPanel.name.2"){mutableStateOf(budget.name)}
            TrackPageChoices(name)
            RevealItem(0){Field(name,s("Nama anggaran","Budget name"),"budget-rename-name",caption=true){name=it.take(100)}}
            Error()
            RevealItem(1){Action(s("Simpan nama","Save name"),Modifier.fillMaxWidth().testTag("budget-rename-save"),true,!session.saving&&name.isNotBlank()){
                model.applyBudget(BudgetChange.Rename(name))
            }}
        }
        Panel.BudgetLineDelete->{
            if(line==null)return@LajurSlot
            Error()
            Confirmation(s("Hapus alokasi?","Delete allocation?"),s("Alokasi periode ini dihapus. Transaksi dan saldo akun tetap utuh.","Remove this period allocation. Transactions and balances stay intact."),
                s("Batal","Cancel"),s("Hapus alokasi","Delete allocation"),"budget-confirm",!session.saving,false,{model.update{back()}},
                subject=line.name+" · "+s.money(line.assigned)+"\n"+s.day(budget.start)+" – "+s.day(budget.end.minusDays(1))+" "+budget.end.minusDays(1).year){
                model.applyBudget(BudgetChange.DeleteLine(line.id))
            }
        }
        else->Unit
    }
}

@Composable
private fun CompareBudget(ledger:Ledger, plan:BudgetPlan) {
    val s=style
    var distance by rememberReading("BudgetPanel.distance"){ mutableIntStateOf(1) }
    val (current,prior)=remember(ledger,plan,distance) { ledger.compareBudget(plan,distance) }
    ComparisonGap("budget",distance,ledger.months.lastIndex) { distance=it }
    val days=current.plan.end.minusDays(1).dayOfMonth
    Label(s("Simulasi dengan alokasi saat ini untuk kedua bulan.",
        "Both months use current allocations."),12,color=s.muted)
    ComparisonHeader(java.time.YearMonth.from(current.plan.start),java.time.YearMonth.from(prior.plan.start),days)
    CatalogGroup {
        ComparisonLine(s("Sisa anggaran","Available"),current.available,prior.available,Modifier.testTag("budget-variance"))
        for (line in plan.lines) {
            val a=checkedSum(line.assigned,current.activity.getValue(line.id))
            val b=checkedSum(line.assigned,prior.activity.getValue(line.id))
            SheetRule()
            ComparisonLine(line.name,a,b)
        }
    }
}


@Composable private fun BudgetHistory(book:Ledger,model:LabModel) {
    val s=style
    var open by rememberReading("BudgetPanel.open",book.catalog.budget?.id){mutableStateOf<String?>(null)}
    Label(s("Riwayat anggaran","Budget history"),15,true,modifier=Modifier.padding(start=5.dp))
    CatalogGroup {
        book.catalog.budgetHistory.asReversed().forEachIndexed { index,old ->
            if(index>0)SheetRule()
            val assigned=remember(old){old.lines.fold(0L){sum,line->checkedSum(sum,line.assigned)}}
            CatalogRow(s.month(java.time.YearMonth.from(old.start)),s("Total alokasi","Total assigned"),assigned,
                glyph=LajurGlyph.Calendar,modifier=Modifier.testTag("history-"+old.id),
                mode=RowMode.Disclosure(open==old.id),open={open=if(open==old.id)null else old.id})
            if(open==old.id) {
                ArchivedLines(book,old,model)
            }
        }
    }
}

@Composable private fun ArchivedLines(book:Ledger,old:BudgetPlan,model:LabModel){
    val s=style
    if(old.lines.isEmpty()) Label(s("Tanpa alokasi","No allocations"),13,color=s.muted,modifier=Modifier.padding(LajurSpacing.content))
    old.lines.forEach { line ->
        SheetRule()
        val net=remember(book,old,line){book.budgetNet(line,old)}
        CatalogRow(line.name,s("Sisa dari ","Left of ")+s.money(line.assigned),
            checkedSum(line.assigned,net),modifier=Modifier.testTag("history-line-"+line.id),open={
                model.update {
                    if(panel!=Panel.Budget || ledger!==book) this
                    else openJournal(JournalFilter(source=JournalSource.Budget(line.id))).copy(directoryReturn=null,historyPlanId=null)
                }
            })
    }
}
