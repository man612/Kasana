package id.lajur.lab

import id.lajur.mobile.checkedSum

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun CatalogRow(title: String, subtitle: String? = null, amount: Long? = null,
    tint: Color? = null, modifier: Modifier = Modifier, glyph: LajurGlyph? = null, selected: Boolean? = null, multiple: Boolean = false, account: Account? = null, captionColor:Color=style.muted, expanded:Boolean?=null, open: (() -> Unit)? = null) {
    val s = style
    Row(modifier.fillMaxWidth().heightIn(min = LajurSpacing.rowHeight).componentEntrance(1, byRow = true)
        .then(when {
            selected != null && multiple -> Modifier.motionCheckbox(selected, enabled = open != null, onClick = { open?.invoke() })
            selected != null -> Modifier.motionSelect(selected, enabled = open != null, onClick = { open?.invoke() })
            open != null -> Modifier.motionClick(onClick = open)
            else -> Modifier
        })
        .padding(horizontal = LajurSpacing.inset, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
        if (selected != null) SelectionGlyph(selected)
        if (account != null) AccountMark(account, 30.dp)
        else if (selected == null && glyph != null) Badge(glyph,tint ?: symbolColor(glyph))
        else if (selected == null && tint != null) Box(Modifier.size(10.dp).background(tint, CircleShape))
        @Composable fun Details(mod: Modifier) {
            Column(mod, verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                Label(title, 14, true)
                subtitle?.let { Label(it, 12, color = captionColor) }
            }
        }
        if (amount == null) Details(Modifier.weight(1f))
        else ValuePair(s.money(amount), Modifier.weight(1f), size=14) { Details(Modifier) }
        if (open != null && selected == null) {
            if(expanded == null) ChoiceChevron() else DisclosureArrow(expanded)
        }
    }
}

@Composable
internal fun CatalogGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(LajurSpacing.cardRadius)).background(if(LocalSheetContent.current)style.sheetCard else style.card), content = content)
}

@Composable
internal fun PlanningPanel(panel: Panel, ledger: Ledger, model: LabModel) {
    val s = style
    if (panel == Panel.PayeeDirectory || panel == Panel.TagDirectory) {
        val remote by model.directorySession.collectAsState()
        remote?.let {
            DirectoryServerPanel(it, if (panel == Panel.TagDirectory) ServerDirectory.Tag else ServerDirectory.Payee)
            return
        }
    }
    when (panel) {
        Panel.Planned -> {
            var period by remember{mutableStateOf(PlanPeriod.All)}
            var query by remember{mutableStateOf("")}
            val matching=remember(ledger,period,query){ledger.scheduled(period,query)}
            val schedule=remember(matching){matching.groupBy{it.date}}
            @Composable fun ScheduleEntry() {
                Action(s("Jadwalkan transaksi","Schedule transaction"),Modifier.fillMaxWidth().testTag("plan-record"),true) {
                    model.update { contextEntry(ledger, Panel.Planned) }
                }
            }
            @Composable fun PlanningLinks() { Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Label(s("Perencanaan","Planning"),14,true,s.muted)
                val budget=ledger.catalog.budget
                if(budget!=null) {
                    val remaining=remember(ledger,budget) {
                        val assigned=budget.lines.fold(0L){sum,line->checkedSum(sum,line.assigned)}
                        val net=budget.lines.fold(0L){sum,line->checkedSum(sum,ledger.budgetNet(line,budget))}
                        checkedSum(assigned,net)
                    }
                    Label(s("Sisa anggaran","Budget remaining"),12,color=s.muted)
                    FittedRollingMoney(remaining,32,if(remaining<0)s.red else s.text)
                }
                CatalogGroup {
                    CatalogRow(s("Anggaran","Budget"),glyph=LajurGlyph.Dial,modifier=Modifier.testTag("planning-budget"),
                        open={model.update{openFeature(FeatureRoute.Budget)}})
                    SheetRule()
                    val due=ledger.bills.firstExpenseDue()
                    CatalogRow(s("Tagihan rutin","Recurring bills"),due?.let{s("Berikutnya · ","Next · ")+s.day(it.due!!)},
                        glyph=LajurGlyph.Calendar,modifier=Modifier.testTag("planning-bills"),
                        open={model.update{openFeature(FeatureRoute.Subscriptions)}})
                    SheetRule()
                    CatalogRow(s("Pelacak","Trackers"),glyph=LajurGlyph.Activity,modifier=Modifier.testTag("planning-trackers"),
                        open={model.update{openFeature(FeatureRoute.Trackers)}})
                    SheetRule()
                    CatalogRow(s("Tujuan","Goals"),glyph=LajurGlyph.Target,modifier=Modifier.testTag("planning-goals"),
                        open={model.update{openFeature(FeatureRoute.Goals)}})
                }
            } }
            if(ledger.planned.isEmpty()) {
                RevealItem(1) {
                    EmptyPanel(LajurGlyph.Calendar,s("Belum ada transaksi terencana","No planned records"),
                        s("Jadwalkan pemasukan atau pengeluaran. Saldo baru berubah saat transaksi dicatat.",
                            "Schedule income or spending. Your balance changes only when you post it.")) { ScheduleEntry() }
                }
                PlanningLinks()
                return
            }
            RevealItem(0) { Card {
                val totals = remember(matching) { matching.planTotals() }
                val incoming = totals.income
                val outgoing = totals.expense
                @Composable fun Money(value:java.math.BigInteger,size:Int,ink:Color,signed:Boolean=false) {
                    if (value.abs().bitLength() <= 63) FittedRollingMoney(value.toLong(),size,ink,signed=signed)
                    else Label((if(signed && value.signum()>0) "+" else "") + s.grossMoney(value),14,true,ink)
                }
                ValuePair(matching.size.toString()+s(" rencana"," planned"),ink=s.muted,size=12) {
                    Label(s("Selisih terencana","Planned net flow"),13,color=s.muted)
                }
                Money(totals.net,34,s.text,signed=true)
                if(schedule.isNotEmpty()) {
                    RatioRail(listOf(incoming.toDouble() to s.green,outgoing.toDouble() to s.red))
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                            Label(s("Masuk","In"),12,color=s.muted)
                            Money(incoming,16,s.green)
                        }
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                            Label(s("Keluar","Out"),12,color=s.muted)
                            Money(outgoing,16,s.red)
                        }
                    }
                }
                Label(s("Belum dihitung dalam saldo.","Excluded from actual balances."),12,color=s.muted)
            } }
            ScheduleEntry()
            var filtering by remember{mutableStateOf(false)}
            val active=period!=PlanPeriod.All || query.isNotBlank()
            BareAction(if(filtering)s("Tutup filter","Close filters")else if(active)s("Ubah filter","Edit filters")
                else s("Cari dan saring jadwal","Search and filter"),Modifier.fillMaxWidth().testTag("plan-filter")){filtering=!filtering}
            if(filtering){
                SearchEntry(query,s("Cari jadwal","Search plans"),"plan-search"){query=it}
                CatalogGroup{
                    PlanPeriod.entries.forEach{item->
                        val name=when(item){
                            PlanPeriod.All->s("Semua","All")
                            PlanPeriod.Due->s("Hari ini dan tertunda","Today and overdue")
                            PlanPeriod.Week->s("7 hari ke depan","Next 7 days")
                            PlanPeriod.Month->s("30 hari ke depan","Next 30 days")
                        }
                        CatalogRow(name,selected=item==period,modifier=Modifier.testTag("plan-period-"+item.name),open={period=item})
                    }
                }
            }
            if(active){
                Label(if(matching.isEmpty())s("Tidak ada jadwal yang cocok","No matching plans")else
                    s("Total mengikuti filter","Totals reflect filters"),13,color=s.muted,modifier=Modifier.testTag("plan-filtered"))
                Action(s("Hapus filter","Clear filters"),Modifier.fillMaxWidth().testTag("plan-reset")){query="";period=PlanPeriod.All;filtering=false}
            }
            schedule.entries.forEachIndexed { index,(date,rows) ->
                RevealItem(index+1) { Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Label(s.day(date)+" "+date.year,13,true,s.muted,Modifier.padding(start=5.dp))
                    CatalogGroup {
                        rows.forEachIndexed { i,entry ->
                            if(i>0) Box(Modifier.padding(start=68.dp,end=LajurSpacing.inset)){Hairline()}
                            Box(Modifier.padding(horizontal=LajurSpacing.inset)) {
                                EntryLine(entry,model,Panel.Planned)
                            }
                        }
                    }
                } }
            }
            PlanningLinks()
        }
        Panel.Goals -> GoalDirectory(ledger,model)
        Panel.Trackers -> TrackerDirectory(ledger,model)
        Panel.PayeeDirectory -> {
            var query by rememberReading("CatalogPanels.query"){ mutableStateOf("") }
            RevealItem(0) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(query,s("Cari penerima", "Find payee"),"directory-payee-search"){query=it.take(200)} }
                    Action(s("Tambah", "Add"),Modifier.testTag("add-payee-directory"),true) { model.openMetadata(MetadataKind.Payee,seed=query) }
                }
            }
            PayeeModes(ledger,model,query)
            RevealItem(1) {
                CatalogGroup {
                    ledger.catalog.payees.filter { it.name.contains(query,true) || it.aliases.any { alias -> alias.contains(query,true) } }.forEachIndexed { index, payee ->
                        if (index > 0) SheetRule()
                        val rows = ledger.entries.filter { it.payeeId == payee.id }
                        CatalogRow(payee.name, rows.size.toString() + s(" transaksi", " entries"), rows.sumOf { it.signed },
                            pigment(payee.color), modifier = Modifier.testTag("payee-"+payee.id),
                            open = { model.update { copy(panel = Panel.PayeeDetail, selectedEntityId = payee.id) } })
                    }
                }
            }
        }
        Panel.TagDirectory -> {
            var query by rememberReading("CatalogPanels.query.2"){ mutableStateOf("") }
            RevealItem(0) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(query,s("Cari tag", "Find tag"),"directory-tag-search"){query=it.take(100)} }
                    Action(s("Tambah", "Add"),Modifier.testTag("add-tag-directory"),true) { model.openMetadata(MetadataKind.Tag,seed=query) }
                }
            }
            TagCalendar(ledger,model,query)
            RevealItem(1) {
                CatalogGroup {
                    ledger.catalog.tags.filter{it.name.contains(query,true)}.forEachIndexed { index, tag ->
                        if (index > 0) SheetRule()
                        val rows = ledger.entries.filter { tag.id in it.tagIds }
                        CatalogRow(tag.name, rows.size.toString() + s(" transaksi", " entries"), rows.sumOf { it.signed },
                            pigment(tag.color), modifier=Modifier.testTag("tag-directory-"+tag.id),
                            open = { model.update { copy(panel = Panel.TagDetail, selectedEntityId = tag.id) } })
                    }
                }
            }
        }
        else -> error("Not a catalog panel")
    }
}

@Composable
internal fun Meter(value: Long, total: Long, tone: Color) {
    val s = style
    val reduced = LocalReducedMotion.current
    val ratio = if (total <= 0) 0f else (value.toDouble() / total).toFloat().coerceIn(0f,1f)
    val fill = animateFloatAsState(ratio, if (reduced) snap() else Motion.progressSpring(), label = "Progress")
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(6.dp)
        .clip(CircleShape).background(s.muted.copy(.15f))) {
        drawRect(tone, size = Size(size.width * fill.value.coerceIn(0f,1f), size.height))
    }
}
