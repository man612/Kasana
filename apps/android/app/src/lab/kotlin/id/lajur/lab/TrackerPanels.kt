package id.lajur.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import id.lajur.mobile.parseLabAmount
import java.time.LocalDate
import java.util.UUID

private fun Style.kind(k:TrackerKind)=when(k){
    TrackerKind.Spending->invoke("Batas pengeluaran","Spending limit")
    TrackerKind.IncomeTarget->invoke("Target pemasukan","Income target")
    TrackerKind.IncomeCap->invoke("Batas pemasukan","Income cap")
}
private fun Style.trackerStatus(t:Tracker)=when(t.status){
    TrackerStatus.Active->invoke("Aktif","Active")
    TrackerStatus.Closed->invoke("Selesai","Closed")
    TrackerStatus.Archived->invoke("Diarsipkan","Archived")
}
private fun Style.range(t:Tracker)=listOf(t.start?.let{day(it)+" "+it.year}?:invoke("Sejak awal","Any start"),
    t.end?.let{day(it)+" "+it.year}?:invoke("Tanpa akhir","No end")).joinToString(" – ")
private fun Style.trackerIssue(i:TrackerIssue)=when(i){
    TrackerIssue.Invalid->invoke("Periksa data pelacak atau transaksi terkait.","Check tracker data or linked records.")
    TrackerIssue.Missing->invoke("Pelacak tidak ditemukan.","Tracker no longer exists.")
    TrackerIssue.Rules->invoke("Pilih kategori atau tag jika aturan aktif.","Select a category or tag when rules are enabled.")
    TrackerIssue.Date->invoke("Tanggal mulai tidak boleh setelah tanggal akhir.","Start date must not follow end date.")
}
@Composable private fun TrackerError(session:Session){session.trackerIssue?.let{Label(style.trackerIssue(it),13,color=style.red)}}

@Composable internal fun TrackerDirectory(ledger:Ledger,model:LabModel){
    val s=style
    var query by rememberReading("TrackerPanels.query"){mutableStateOf("")}
    var archived by rememberReading("TrackerPanels.archived"){mutableStateOf(false)}
    RevealItem(0){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.weight(1f)){SearchEntry(query,if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f)s("Cari","Search")else s("Cari pelacak","Find trackers"),"tracker-search"){query=it.take(100)}}
        Action(s("Tambah","Add"),Modifier.testTag("tracker-create"),true){model.update{copy(panel=Panel.TrackerCreate,selectedEntityId=null,trackerIssue=null)}}
    }}
    var mode by rememberReading("TrackerPanels.mode"){mutableStateOf(TrackerMode.All)}
    var expanded by rememberReading("TrackerPanels.expanded"){mutableStateOf(false)}
    var allEnded by rememberReading("TrackerPanels.allEnded"){mutableStateOf(false)}
    var attention by rememberReading("TrackerPanels.attention"){mutableStateOf(false)}
    val sections=remember(ledger,query,mode,archived,allEnded,attention){
        val list=ledger.trackerSections(query,mode,archived,allEnded)
        if(!attention)list else list.mapNotNull{group->
            val rows=group.rows.filter{ledger.trackerAttention(it)}
            if(rows.isEmpty())null else TrackerSection(group.period,rows,rows.size)
        }
    }
    val live=ledger.catalog.trackers.filterNot{it.status==TrackerStatus.Archived}
    val saved=ledger.catalog.trackers.size-live.size
    fun caption(m:TrackerMode)=when(m){
        TrackerMode.All->s("Semua","All")
        TrackerMode.Automatic->s("Otomatis","Automatic")
        TrackerMode.Manual->s("Manual","Manual")
    }
    RevealItem(1){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
        DetailChoice(s("Filter","Filter"),caption(mode)+if(attention)s(" · risiko"," · risk")else if(archived)s(" + arsip"," + archived")else "",
            Modifier.testTag("tracker-filters"),icon=LajurGlyph.Sliders,expanded=expanded){expanded=!expanded}
        androidx.activity.compose.BackHandler(expanded){expanded=false}
        if(expanded)CatalogGroup(picker=true){
            for(option in TrackerMode.entries){
                val n=if(option==TrackerMode.All)live.size else live.count{it.rulesEnabled==(option==TrackerMode.Automatic)}
                CatalogRow(caption(option)+" · "+n,mode=RowMode.Radio(mode==option),modifier=Modifier.testTag("tracker-mode-"+option.name),
                    open={mode=option})
            }
            CatalogRow(s("Berisiko atau melewati batas","At risk or over limit"),mode=RowMode.Check(attention),
                modifier=Modifier.testTag("tracker-risk"),open={attention=!attention})
            if(saved>0 && !attention)CatalogRow(s("Sertakan arsip","Include archived")+" · "+saved,mode=RowMode.Check(archived),
                modifier=Modifier.testTag("tracker-archives"),open={archived=!archived})
        }
    }}
    for(group in sections){
        val title=when(group.period){
            TrackerPeriod.Active->s("Berjalan","Active")
            TrackerPeriod.Upcoming->s("Akan datang","Upcoming")
            TrackerPeriod.Undated->s("Tanpa tanggal","Undated")
            TrackerPeriod.Ended->s("Berakhir","Ended")
            TrackerPeriod.Archived->s("Arsip","Archived")
        }
        if(group.rows.isNotEmpty())Label(title+" · "+group.total,14,true,
            modifier=Modifier.testTag("tracker-group-"+group.period.name).semantics{heading()})
        for(t in group.rows)key(t.id){
            val value=remember(ledger,t){ledger.trackerValue(t)}
            CatalogGroup{
                CatalogRow(t.name,t.limit?.let{s.kind(t.kind)+" · "+s.money(it)}?:s("Tanpa batas","No limit"),value,pigment(t.color),
                    modifier=Modifier.testTag("tracker-"+t.id),open={model.update{copy(panel=Panel.TrackerDetail,selectedEntityId=t.id,trackerIssue=null)}})
                t.limit?.let{Meter(value,it,if(t.kind!=TrackerKind.IncomeTarget&&value>it)s.red else pigment(t.color))}
                val day=ledger.asOf.toEpochDay()
                val status=when{
                    t.status!=TrackerStatus.Active->s.trackerStatus(t)
                    t.suggestArchive(ledger.asOf)->s("Bisa diarsipkan","Ready to archive")
                    group.period==TrackerPeriod.Upcoming->{
                        val n=requireNotNull(t.start).toEpochDay()-day
                        if(n==1L)s("Mulai besok","Starts tomorrow")else s("Mulai dalam $n hari","Starts in $n days")
                    }
                    group.period==TrackerPeriod.Active && t.end!=null->when(val n=t.end.toEpochDay()-day){
                        0L->s("Hari terakhir","Last day")
                        1L->s("Sisa 1 hari","One day left")
                        else->s("Sisa $n hari","$n days left")
                    }
                    else->title
                }
                Label(status+if(group.period==TrackerPeriod.Undated)"" else " · "+s.range(t),12,
                    color=s.muted,modifier=Modifier.padding(horizontal=12.dp,vertical=10.dp))
            }
        }
        if(group.period==TrackerPeriod.Ended && group.total>3){
            val n=group.total-group.rows.size
            Action(if(allEnded)s("Tampilkan tiga terbaru","Show latest three")else s("Tampilkan $n lainnya","Show $n more"),
                Modifier.fillMaxWidth().testTag("tracker-expand-ended")){allEnded=!allEnded}
        }
        if(group.period==TrackerPeriod.Archived && !archived)
            Action(s("Sertakan arsip","Include archived")+" · "+group.total,Modifier.fillMaxWidth().testTag("tracker-include-archive")){archived=true}
    }
    if(sections.none{it.rows.isNotEmpty()})RevealItem(2){EmptyPanel(LajurGlyph.Activity,s("Tidak ada pelacak","No trackers"),
        if(query.isNotBlank() || mode!=TrackerMode.All || saved>0)s("Coba kata lain atau periksa pilihan tampilan.","Try another search or check the selected view.")
        else s("Kelompokkan transaksi untuk memantau satu kegiatan.","Follow the transactions for a specific activity."))}
}

@Composable private fun TrackerExceptions(book:Ledger,t:Tracker,model:LabModel,saving:Boolean){
    if(t.status==TrackerStatus.Archived)return
    val s=style
    if(t.suggestArchive(book.asOf))Card{
        Label(s("Pelacak ini berakhir setidaknya 30 hari lalu. Arsipkan lewat tombol di atas jika sudah tidak dipakai.",
            "This tracker ended at least 30 days ago. Use Archive above if you are done."),14)
        Action(s("Jangan ingatkan lagi","Dismiss reminder"),Modifier.fillMaxWidth().testTag("tracker-dismiss"),enabled=!saving){
            model.applyTracker(TrackerChange.DismissArchive(t.id),book)
        }
    }
    if(t.rejected.isEmpty())return
    val rows=remember(book,t){(book.entries+book.planned).filter{it.id in t.rejected}.sortedByDescending{it.date}}
    if(rows.isEmpty())return
    var show by remember(t.id){mutableStateOf(false)}
    var limit by remember(t.id){mutableIntStateOf(10)}
    CatalogRow(s("Transaksi yang dikecualikan","Excluded entries")+" · "+rows.size,
        modifier=Modifier.testTag("tracker-exclusions"),mode=RowMode.Disclosure(show),open={show=!show})
    androidx.activity.compose.BackHandler(show){show=false}
    if(show)CatalogGroup{
        Label(s("Izinkan lagi agar transaksi bisa ditautkan jika memenuhi aturan. Saldo tetap.",
            "Allow a record again to let matching rules link it. Balances stay the same."),13,color=s.muted,
            modifier=Modifier.padding(LajurSpacing.item))
        for(row in rows.take(limit)){
            SheetRule()
            val name=book.catalog.payees.firstOrNull{it.id==row.payeeId}?.name ?: row.note.ifBlank{row.category.name}
            CatalogRow(name,s.day(row.date)+" · "+row.category.name+if(row.isPlanned)s(" · rencana"," · planned")else "",row.signed)
            Action(s("Izinkan lagi","Allow again"),Modifier.fillMaxWidth().testTag("tracker-allow-"+row.id),enabled=!saving){
                model.applyTracker(TrackerChange.AllowAgain(t.id,row.id),book)
            }
        }
        if(rows.size>limit)Action(s("Tampilkan lagi","Show more"),Modifier.fillMaxWidth()){limit+=10}
    }
}

@Composable internal fun TrackerPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val t=ledger.catalog.trackers.firstOrNull{it.id==session.selectedEntityId}
    val creating=session.panel==Panel.TrackerCreate
    if(!creating&&t==null)return
    fun navigate(panel:Panel)=model.update{copy(panel=panel,trackerIssue=null)}
    when(session.panel){
        Panel.TrackerCreate,Panel.TrackerEdit->{
            val id=remember{t?.id?:UUID.randomUUID().toString()}
            var name by rememberReading("TrackerPanels.form0.name"){mutableStateOf(t?.name.orEmpty())}
            var start by rememberReading("TrackerPanels.form0.start"){mutableStateOf(t?.start)}
            var end by rememberReading("TrackerPanels.form0.end"){mutableStateOf(t?.end)}
            var limit by rememberReading("TrackerPanels.form0.limit"){mutableStateOf(t?.limit?.toString().orEmpty())}
            var kind by rememberReading("TrackerPanels.form0.kind"){mutableStateOf(t?.kind?:TrackerKind.Spending)}
            var color by rememberReading("TrackerPanels.form0.color"){mutableStateOf(t?.color?:"#4384ce")}
            var enabled by rememberReading("TrackerPanels.form0.enabled"){mutableStateOf(t?.rulesEnabled?:false)}
            var cleanup by rememberReading("TrackerPanels.form0.cleanup"){mutableStateOf(t?.rulesCleanup?:true)}
            var categories by rememberReading("TrackerPanels.form0.categories"){mutableStateOf(t?.categoryIds.orEmpty())}
            var tags by rememberReading("TrackerPanels.form0.tags"){mutableStateOf(t?.tagIds.orEmpty())}
            TrackPageChoices(name,start,end,limit,kind,color,enabled,cleanup,categories,tags)
            val picker=rememberFormPicker()
            val catOpen=picker.value=="categories"
            val tagsOpen=picker.value=="tags"
            val formScroll=androidx.compose.foundation.rememberScrollState()
            if(catOpen || tagsOpen){
                // One draft for both tabs. Back returns to the editor, Cancel restores both sets.
                val originalCategories=remember{categories}
                val originalTags=remember{tags}
                TrackerRulePicker(ledger,catOpen,categories,tags,
                    tab={picker.value=if(it==0)"categories" else "tags"},
                    onCategory={categories=if(it in categories)categories-it else categories+it},
                    onTag={tags=if(it in tags)tags-it else tags+it},
                    cancel={categories=originalCategories;tags=originalTags;picker.value=null},
                    done={picker.value=null})
                return
            }
            ScrollableFormWithPinnedAction(formScroll,body={
                RevealItem(0){Card{
                    PanelHeading(LajurGlyph.Gauge,s("Nama pelacak","Tracker name"),s.kind(kind),pigment(color))
                    Field(name,s("Nama","Name"),"tracker-name",caption=true){name=it.take(100)}
                    Palette(color,!session.saving){color=it}
                }}
                RevealItem(1){
                    Column(Modifier.fillMaxWidth().testTag("tracker-kind"),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                        Label(s("Apa yang ingin dipantau?","What do you want to track?"),14,true)
                        val kinds=TrackerKind.entries
                        ChoiceSegments(kinds.map{s.kind(it)},kinds.indexOf(kind),
                            tag={"tracker-kind-"+kinds[it].key}){kind=kinds[it]}
                    }
                }
                RevealItem(2){Card{
                    Label(s.kind(kind),13,true)
                    Field(limit,s("Opsional","Optional"),"tracker-limit",numeric=true,amountSize=24){limit=it}
                }}
                Label(s("Periode pelacakan","Tracking period"),13,true,s.muted)
                RevealItem(3){PlanningDate(start,null,"tracker-start",s("Mulai","Start"),ledger.asOf,picker){start=it}}
                RevealItem(4){PlanningDate(end,start,"tracker-end",s("Selesai","End"),ledger.asOf,picker){end=it}}
                RevealItem(5){Card{
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){Label(s("Aturan otomatis","Automatic rules"),14,true);Label(s("Hubungkan transaksi yang cocok dengan kategori atau tag","Link records matching categories or tags"),12,color=s.muted)}
                        SmallToggle(enabled,!session.saving,"tracker-rules",s("Aturan otomatis","Automatic rules")){enabled=!enabled;if(!enabled&&(catOpen||tagsOpen))picker.value=null}
                    }
                    MotionVisibility(enabled){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                        CatalogGroup{
                            CatalogRow(s("Kategori","Categories"),if(categories.isEmpty())s("Pilih kategori","Choose categories")
                                else categories.size.toString()+s(" dipilih"," selected"),
                                modifier=Modifier.testTag("tracker-categories"),open={picker.value="categories"})
                            SheetRule()
                            CatalogRow(s("Tag","Tags"),if(tags.isEmpty())s("Pilih tag","Choose tags")
                                else tags.size.toString()+s(" dipilih"," selected"),
                                modifier=Modifier.testTag("tracker-tags"),open={picker.value="tags"})
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){Label(s("Lepas otomatis","Automatic cleanup"),14,true);Label(s("Lepas transaksi aturan yang tidak cocok lagi","Unlink rule records that no longer match"),12,color=s.muted)}
                            SmallToggle(cleanup,!session.saving,"tracker-cleanup",s("Lepas otomatis","Automatic cleanup")){cleanup=!cleanup}
                        }
                    }}
                }}
                TrackerError(session)
            },footer={
                val parsed=parseLabAmount(limit)
                if(start!=null&&end!=null&&start!!>end!!)
                    Label(s("Tanggal akhir mendahului tanggal mulai.","End date precedes start date."),13,color=s.red)
                else if(enabled && categories.isEmpty() && tags.isEmpty())
                    Label(s("Pilih kategori atau tag untuk aturan otomatis.","Choose a category or tag for automatic rules."),13,color=s.muted)
                Action(s("Simpan pelacak","Save tracker"),Modifier.fillMaxWidth().testTag("tracker-save"),true,
                    !session.saving&&name.isNotBlank()&&(limit.isBlank()||parsed!=null)&&
                        (start==null||end==null||start!!<=end!!)&&(!enabled||categories.isNotEmpty()||tags.isNotEmpty())){
                    model.applyTracker(TrackerChange.Save(id,name,start,end,parsed,color,kind,enabled,cleanup,categories,tags,creating))
                }
            })
        }
        Panel.TrackerDetail->{
            if(t==null)return
            val rows=remember(ledger,t){ledger.trackerRows(t)}
            val value=remember(ledger,t){ledger.trackerValue(t)}
            RevealItem(0){Card{
                PanelHeading(LajurGlyph.Gauge,t.name,s.kind(t.kind),pigment(t.color))
                val target=t.kind==TrackerKind.IncomeTarget
                val limit=t.limit
                val over=limit!=null && value>limit
                ProgressAmount(if(target)s("Terkumpul","Received")else if(t.kind==TrackerKind.Spending)s("Terpakai","Spent")
                    else s("Pemasukan","Income"),value,limit,if(!target && over)s.red else pigment(t.color))
                if(limit!=null){
                    ValuePair(s.money(limit)){Label(if(target)s("Target","Target")else s("Batas","Limit"),13,color=s.muted)}
                    val gap=limit.toBigInteger()-value.toBigInteger()
                    ValuePair(s.grossMoney(gap.abs())){
                        Label(when{
                            target && over->s("Di atas target","Above target")
                            target->s("Kurang dari target","Left to reach target")
                            over->s("Melebihi batas","Over limit")
                            else->s("Sisa batas","Remaining allowance")
                        },14,true,if(!target && over)s.red else s.text)
                    }
                }
                Label(s.trackerStatus(t)+" · "+s.range(t),12,color=s.muted)
                val pending=rows.count{it.isPlanned}
                if(pending>0)Label(pending.toString()+s(" rencana belum masuk total."," planned entries excluded from the total."),13,color=s.muted)
            }}
            var page by rememberReading("TrackerPanels.page",t.id){mutableIntStateOf(0)}
            ChoiceSegments(listOf(s("Transaksi","Entries"),s("Analisis","Analysis"),s("Kelola","Manage")),page,
                tag={"tracker-tab-"+it},role=androidx.compose.ui.semantics.Role.Tab){page=it}
            when(page){
                0->{
                    RevealItem(1){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                        Column(Modifier.weight(1f)){Label(s("Tertaut","Linked"),17,true);Label(rows.size.toString()+" "+s("transaksi","records"),12,color=s.muted)}
                        Action(s("Tautkan","Link"),Modifier.testTag("tracker-link"),true){navigate(Panel.TrackerLink)}
                    }}
                    var shown by rememberReading("TrackerPanels.shown",t.id){mutableIntStateOf(12)}
                    var unlinking by remember(t.id,rows){mutableStateOf(false)}
                    androidx.activity.compose.BackHandler(unlinking){unlinking=false}
                    if(rows.isNotEmpty()){
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                        if (rows.any { !it.isPlanned }) BareAction(s("Buka jurnal","Open in journal"), Modifier.weight(1f).testTag("tracker-journal")) {
                            model.update { openJournal(JournalFilter(source=JournalSource.Tracker(t.id))) }
                        }
                            BareAction(if(unlinking)s("Batal melepas","Cancel unlink")else s("Lepas tautan","Unlink"),
                                Modifier.weight(1f).testTag("tracker-unlink-mode")){unlinking=!unlinking}
                        }
                        if(unlinking)Label(s("Pilih satu transaksi. Catatan asli tetap ada di jurnal.",
                            "Choose one entry. The original stays in your journal."),13,color=s.muted)
                        CatalogGroup{
                            rows.take(shown).forEachIndexed{i,e->
                                if(i>0)SheetRule()
                                CatalogRow(e.note.ifBlank{e.category.name},s.day(e.date)+" · "+e.account.name+
                                    if(e.isPlanned)" · "+s("terencana","planned")else "",e.signed,
                                    modifier=Modifier.testTag((if(unlinking)"tracker-unlink-"else "tracker-row-")+e.id),open={
                                        if(unlinking)model.update{copy(panel=Panel.TrackerUnlink,selectedTrackerRow=e.id,trackerIssue=null)}
                                        else model.update{copy(panel=Panel.Receipt,receipt=e,receiptOrigin=Panel.TrackerDetail)}
                                    })
                            }
                        }
                    }
                    if(rows.size>shown)Action(s("Tampilkan lagi","Show more"),Modifier.fillMaxWidth()){shown+=12}
                    if(rows.isEmpty())RevealItem(2){Label(s("Belum ada transaksi terkait","No linked records"),14,color=s.muted)}
                }
                1->{
                    CompositionLocalProvider(LocalAnalysisSection provides rememberFormPicker("TrackerPanels.analysis")){
                        TrackerBreakdown(ledger,t,model)
                        val timelineBook=ledger
                        if(rows.isNotEmpty())InsightFold("tracker-timeline",s("Akumulasi per hari","Daily running total")){
                            val days=remember(ledger,t){ledger.trackerTimeline(t)}
                            val changes=remember(days){days.mapIndexed{i,row->row.first to
                                (row.second-(days.getOrNull(i-1)?.second?:java.math.BigInteger.ZERO))}.toMap()}
                            var size by remember{mutableIntStateOf(14)}
                            Label(s("Transaksi terbukukan, setelah pengembalian.","Posted records after refunds."),13,color=s.muted)
                            for((date,value) in days.asReversed().take(size)){
                                val daily=changes.getValue(date)
                                CatalogRow(s.day(date)+" "+date.year,s("Hari itu ","Daily ")+s.grossMoney(daily)+s(" · terkumpul "," · running ")+s.grossMoney(value),
                                    modifier=Modifier.testTag("tracker-day-"+date),open={
                                    model.update{if(this.ledger!==timelineBook || !sectionReady())this else openJournal(
                                        JournalFilter(source=JournalSource.Tracker(t.id),from=date,until=date,cashOnly=true))}
                                })
                            }
                            if(size<days.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){size+=14}
                        }
                        TrackerLinesPanel(ledger,t,model,session.saving)
                    }
                }
                else->{
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                        Action(s("Ubah","Edit"),Modifier.weight(1f).fillMaxHeight().testTag("tracker-edit"),true){navigate(Panel.TrackerEdit)}
                        Action(if(t.status==TrackerStatus.Archived)s("Pulihkan","Restore")else s("Arsipkan","Archive"),
                            Modifier.weight(1f).fillMaxHeight().testTag("tracker-archive"),enabled=!session.saving){
                            model.applyTracker(TrackerChange.Status(t.id,if(t.status==TrackerStatus.Archived)TrackerStatus.Active else TrackerStatus.Archived))
                        }
                    }
                    TrackerExceptions(ledger,t,model,session.saving)
                    ResourceSharing(session,ledger,model)
                    RevealItem(2){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                        Action(s("Duplikat pelacak","Duplicate tracker"),Modifier.fillMaxWidth().testTag("tracker-duplicate"),enabled=!session.saving){
                            model.applyTracker(TrackerChange.Duplicate(t.id,UUID.randomUUID().toString()))
                        }
                        IntentAction(s("Hapus pelacak","Delete tracker"),Modifier.fillMaxWidth().testTag("tracker-delete"),ActionIntent.Destructive,!session.saving){navigate(Panel.TrackerDelete)}
                    }}
                }
            }
            TrackerError(session)
        }
        Panel.TrackerLink->{
            if(t==null)return
            var query by remember{mutableStateOf("")}
            var selected by remember{mutableStateOf(emptySet<String>())}
            var shown by remember(query){mutableIntStateOf(12)}
            val linked=t.ruleLinks+t.manualLinks
            val candidates=remember(ledger,t,query){(ledger.entries+ledger.planned).filter{it.id !in linked&&
                listOf(it.note,it.category.name,it.account.name).any{label->label.contains(query.trim(),true)}}}
            FormWithPinnedAction(body={
                PanelHeading(LajurGlyph.Link,t.name,s.range(t))
                Label(s("Pilih transaksi yang sudah ada. Saldo tetap sama.","Choose existing transactions. Your balance stays the same."),13,color=s.muted)
                RevealItem(0){SearchEntry(query,s("Cari transaksi","Find records"),"tracker-link-search"){query=it.take(100)}}
                if(candidates.isEmpty())Label(s("Tidak ada transaksi yang cocok.","No matching transactions."),13,color=s.muted)
                CatalogGroup{candidates.take(shown).forEachIndexed{i,e->
                    if(i>0)SheetRule()
                    Row(Modifier.fillMaxWidth().heightIn(min=55.dp)
                        .choiceFill(s.blue.copy(if(e.id in selected).14f else 0f),RoundedCornerShape(LajurSpacing.fieldRadius))
                        .motionCheckbox(e.id in selected,!session.saving){
                        selected=if(e.id in selected)selected-e.id else selected+e.id
                    }.testTag("tracker-link-row-"+e.id).padding(horizontal=LajurSpacing.control),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                        SelectionGlyph(e.id in selected,multiple=true)
                        ValuePair(s.money(e.signed,true),Modifier.weight(1f)){
                            Column{Label(e.note.ifBlank{e.category.name},14,true);Label(s.day(e.date)+" · "+e.account.name,12,color=s.muted)}
                        }
                    }
                }}
                if(candidates.size>shown)Action(s("Tampilkan lagi","Show more"),Modifier.fillMaxWidth()){shown+=12}
                TrackerError(session)
            },footer={
                if(selected.isNotEmpty()){
                    val total=remember(ledger,selected){(ledger.entries+ledger.planned).filter{it.id in selected}.sumOf{it.signed.toBigInteger()}}
                    ValuePair(s.grossMoney(total),Modifier.fillMaxWidth().padding(bottom=6.dp).testTag("tracker-selection-total")){
                        Label(s("Bersih pilihan termasuk rencana","Selection net including plans"),12,true)
                    }
                }
                Action(s("Tautkan","Link")+" ("+selected.size+")",Modifier.fillMaxWidth().testTag("tracker-link-save"),true,!session.saving&&selected.isNotEmpty()){
                    model.applyTracker(TrackerChange.Link(t.id,selected))
                }
            })
        }
        Panel.TrackerDelete,Panel.TrackerUnlink->{
            if(t==null)return
            val unlink=session.panel==Panel.TrackerUnlink
            Confirmation(if(unlink)s("Lepas transaksi?","Unlink transaction?")else s("Hapus pelacak?","Delete tracker?"),
                if(unlink)s("Transaksi hanya dilepas dari pelacak dan tidak ditautkan ulang oleh aturan.","The record is detached and will not be relinked by rules.")
                else s("Pelacak dan kaitannya dihapus. Transaksi dan saldo akun tetap utuh.","The tracker and its links are removed. Transactions and balances stay intact."),
                s("Batal","Cancel"),if(unlink)s("Lepas","Unlink")else s("Hapus pelacak","Delete tracker"),
                "tracker-confirm",!session.saving,session.trackerIssue!=null,{model.update{back()}},
                subject=listOfNotNull(t.name,if(unlink)(ledger.entries.asSequence()+ledger.planned.asSequence())
                    .firstOrNull{it.id==session.selectedTrackerRow}?.let{s.entrySubject(it)}
                    else (t.manualLinks+t.ruleLinks).size.toString()+s(" tautan"," links")).joinToString("\n"),
                symbol=if(unlink)LajurGlyph.Link else null){
                if(unlink)session.selectedTrackerRow?.let{model.applyTracker(TrackerChange.Unlink(t.id,setOf(it)))}
                else model.applyTracker(TrackerChange.Delete(t.id))
            }
        }
        else->Unit
    }
}

@Composable
private fun TrackerRulePicker(ledger:Ledger,categoryTab:Boolean,categories:Set<String>,tags:Set<String>,
    tab:(Int)->Unit,onCategory:(String)->Unit,onTag:(String)->Unit,cancel:()->Unit,done:()->Unit){
    val s=style
    val choices=remember(ledger){
        ledger.orderedCategories().filterNot{it.protected}.map{it to ledger.categoryPath(it.id)}
    }
    var query by remember(categoryTab){mutableStateOf("")}
    val term=query.trim()
    val matches=remember(categoryTab,term,choices){
        if(categoryTab) choices.filter{it.second.contains(term,true)} else emptyList()
    }
    val matchingTags=remember(categoryTab,term,ledger){
        if(categoryTab) emptyList() else ledger.catalog.tags.filter{it.name.contains(term,true)}
    }
    val scroll=key(categoryTab){androidx.compose.foundation.rememberScrollState()}
    ScrollableFormWithPinnedAction(scroll,body={
        DetailHeading(s("Aturan otomatis","Automatic rules"),"tracker-rule-back",back=done)
        ChoiceSegments(listOf(s("Kategori","Categories"),s("Tag","Tags")),if(categoryTab)0 else 1,
            tag={if(it==0)"tracker-categories" else "tracker-tags"},role=androidx.compose.ui.semantics.Role.Tab,select=tab)
        SearchEntry(query,if(categoryTab)s("Cari kategori","Find category")else s("Cari tag","Find tag"),
            "tracker-rule-search"){query=it}
        if(matches.isEmpty() && matchingTags.isEmpty()){
            Label(when{
                term.isNotEmpty()->s("Tidak ada hasil. Coba kata lain.","No matches. Try another word.")
                categoryTab->s("Belum ada kategori yang tersedia.","No available categories.")
                else->s("Belum ada tag. Tambahkan tag di menu Tag.","Create a tag in Tags first.")
            },14,color=s.muted,modifier=Modifier.testTag("tracker-rule-empty"))
        }else CatalogGroup{
            matches.forEachIndexed{index,(c,path)->
                key(c.id){
                    if(index>0)SheetRule()
                    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).testTag("tracker-rule-category-"+c.id)
                        .choiceFill(s.blue.copy(if(c.id in categories).14f else 0f),RoundedCornerShape(LajurSpacing.fieldRadius))
                        .motionCheckbox(c.id in categories){onCategory(c.id)}
                        .padding(horizontal=LajurSpacing.inset,vertical=10.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                        SelectionGlyph(c.id in categories,multiple=true)
                        Entity(c)
                        Label(path,14,c.id in categories,modifier=Modifier.weight(1f))
                    }
                }
            }
            matchingTags.forEachIndexed{index,tag->
                key(tag.id){
                    if(index>0)SheetRule()
                    CatalogRow(tag.name,mode=RowMode.Check(tag.id in tags),
                        modifier=Modifier.testTag("tracker-tag-"+tag.id),open={onTag(tag.id)})
                }
            }
        }
    },footer={
        Label(categories.size.toString()+s(" kategori · "," categories · ")+tags.size+s(" tag"," tags"),
            13,true,s.muted,modifier=Modifier.testTag("tracker-rule-count"))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
            Action(s("Batal","Cancel"),Modifier.weight(1f).testTag("tracker-rule-cancel")){cancel()}
            Action(s("Selesai","Done"),Modifier.weight(1f).testTag("tracker-rule-done"),true){done()}
        }
    })
}
