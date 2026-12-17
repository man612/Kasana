package id.lajur.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun DetailChoice(title: String, value: String, modifier: Modifier = Modifier,
    enabled: Boolean = true, open: () -> Unit) {
    val s = style
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).motionClick(enabled, onClick = open)
        .clip(RoundedCornerShape(16.dp)).background(s.field).padding(horizontal = 13.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (LocalDensity.current.fontScale > 1.15f) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Label(title, 12, color = s.muted)
                Label(value, 13, true)
            }
        } else {
            Label(title, 13, color = s.muted, modifier = Modifier.weight(1f))
            Label(value, 13, true, modifier = Modifier.weight(1.15f), align = TextAlign.End)
        }
        ChoiceChevron()
    }
}

@Composable
internal fun SmallToggle(value: Boolean, enabled: Boolean, tag: String, label: String? = null, toggle: () -> Unit) {
    val s = style
    val reduced = LocalReducedMotion.current
    val position = animateFloatAsState(if (value) 1f else 0f,
        if (reduced) snap() else spring(Motion.TravelDamping, 440f), label = "Switch thumb")
    Box(Modifier.size(60.dp, 48.dp).testTag(tag)
        .then(if (label == null) Modifier else Modifier.semantics { contentDescription=label })
        .motionToggle(value, enabled, onClick = toggle),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(50.dp, 30.dp)) {
            val p=position.value.coerceIn(0f,1f)
            val off=if(s.dark)Color(0xff454549)else Color(0xffd5d5da)
            val r=12.dp.toPx()
            val x=15.dp.toPx()+(size.width-30.dp.toPx())*p
            drawRoundRect(lerp(off,s.text,p),cornerRadius=CornerRadius(size.height/2))
            drawCircle(lerp(Color(0xfff5f5f7),s.actionText,p),r,Offset(x,center.y))
        }
    }
}

internal fun Style.draftDateMessage(issue:DraftDateIssue)=when(issue){
    DraftDateIssue.Range -> invoke("Tanggal tidak tersedia untuk rekening atau status ini.","Date unavailable for this account or status.")
    DraftDateIssue.FutureTime -> invoke("Jam transaksi belum boleh melebihi waktu sesi.","Transaction time cannot exceed the session time.")
    DraftDateIssue.PlanDate -> invoke("Sesuaikan tanggal dengan status terencana.","Match the date to the planned status.")
    DraftDateIssue.PostedPlan -> invoke("Transaksi yang sudah tercatat tidak dapat dijadikan rencana.","A posted transaction cannot become a plan.")
    DraftDateIssue.PlannedTransfer -> invoke("Transfer tidak mendukung rencana.","Transfers cannot be planned.")
}

@Composable
internal fun CalendarPanel(draft: Draft, ledger: Ledger, model: LabModel) {
    val s = style
    val bounds=remember(ledger,draft){ledger.draftDateBounds(draft)}
    var month by remember { mutableStateOf(YearMonth.from((draft.date?:ledger.asOf).let{
        if(bounds.first<=bounds.last)it.coerceIn(bounds.first,bounds.last)else ledger.asOf
    })) }
    var day by remember { mutableStateOf(draft.date ?: ledger.asOf) }
    var clock by remember { mutableStateOf((draft.time ?: ledger.asOfTime).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))) }
    val parsed = runCatching { java.time.LocalTime.parse(clock) }.getOrNull()
    val earliest = bounds.first
    val latest = bounds.last
    val locale = if (s.english) Locale.ENGLISH else Locale.forLanguageTag("id-ID")
    RevealItem(0) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Action("‹", Modifier.width(48.dp), enabled = month.atDay(1) > earliest) { month = month.minusMonths(1) }
            Label(s.month(month), 16, true, modifier = Modifier.weight(1f), align = TextAlign.Center)
            Action("›", Modifier.width(48.dp), enabled = month.atEndOfMonth() < latest) { month = month.plusMonths(1) }
        }
    }
    RevealItem(1) {
        Column(Modifier.fillMaxWidth().background(s.field, RoundedCornerShape(18.dp)).padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val weekdays = java.time.DayOfWeek.entries
            Row {
                weekdays.forEach { day -> Label(day.getDisplayName(TextStyle.SHORT, locale), 11, color = s.muted,
                    modifier = Modifier.weight(1f), align = TextAlign.Center) }
            }
            val start = month.atDay(1).dayOfWeek.value - 1
            val weeks = (start + month.lengthOfMonth() + 6) / 7
            repeat(weeks) { row ->
                Row {
                    repeat(7) { column ->
                        val number = row * 7 + column - start + 1
                        if (number !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).height(48.dp))
                        else {
                            val date = month.atDay(number)
                            val active = date == day
                            val enabled = bounds.contains(date)
                            Box(Modifier.weight(1f).height(48.dp).testTag("date-${date}")
                                .motionSelect(active, enabled) {
                                    day = date
                                }.padding(2.dp).clip(CircleShape).background(if (active) s.text else Color.Transparent),
                                contentAlignment = Alignment.Center) {
                                Label(number.toString(), 14, active, if (!enabled) s.muted.copy(.4f) else if (active) s.actionText else s.text)
                            }
                        }
                    }
                }
            }
        }
    }
    Field(clock, s("Jam (HH:mm)", "Time (HH:mm)"), "transaction-clock") { clock = it.take(5) }
    val candidate=parsed?.let{ledger.selectDraftDate(draft,day,it)}
    val dateError=when{
        parsed==null -> s("Jam harus berformat HH:mm.","Enter time as HH:mm.")
        !bounds.contains(day) -> s.draftDateMessage(DraftDateIssue.Range)
        day==ledger.asOf&&parsed>ledger.asOfTime -> s.draftDateMessage(DraftDateIssue.FutureTime)
        candidate==null -> s.draftDateMessage(DraftDateIssue.PlanDate)
        else -> null
    }
    if(dateError!=null)Label(dateError,12,color=s.red,modifier=Modifier.testTag("calendar-date-error").semantics{liveRegion=LiveRegionMode.Polite})
    Action(s("Terapkan", "Apply"), Modifier.fillMaxWidth().testTag("date-apply"), true,
        enabled = candidate!=null) {
        model.update {
            val current = this.draft
            val actualLedger=this.ledger
            val updated=if(current?.key==draft.key&&parsed!=null&&actualLedger!=null)
                actualLedger.selectDraftDate(current,day,parsed)else null
            if(panel!=Panel.DatePicker||updated==null)this else copy(panel=Panel.Editor,draft=updated)
        }
    }
    Label(if(draft.editingId==null&&draft.kind!=Kind.Transfer)
        s("Tanggal mendatang menjadi transaksi terencana. Saldo aktual tidak berubah.",
            "Future dates create planned records. Actual balances do not change.")
        else s("Pemilihan tanggal tidak mengubah status transaksi.","Choosing a date does not change posting status."),
        12,color=s.muted)
}

@Composable
internal fun PayeePicker(draft: Draft, ledger: Ledger, model: LabModel) {
    val s = style
    var query by remember { mutableStateOf("") }
    fun choose(id: String?) = model.update {
        val active = this.draft
        if (panel != Panel.Payee || active?.key != draft.key) this
        else copy(panel = Panel.Editor, draft = active.choosePayee(ledger.catalog.payee(id),ledger))
    }
    RevealItem(0) { Field(query, s("Cari penerima", "Find payee"), "payee-search") { query = it.take(100) } }
    RevealItem(1) { Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Action(s("Tambah penerima baru", "Add new payee"), Modifier.fillMaxWidth().testTag("picker-add-payee")) {
            model.openMetadata(MetadataKind.Payee, seed=query)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(s.field)) {
            DetailChoice(s("Tanpa penerima", "No payee"), if (draft.payeeId == null) "✓" else "") { choose(null) }
            ledger.catalog.payees.filter { it.name.contains(query, true) || it.aliases.any { alias -> alias.contains(query,true) } }.forEach { payee ->
                SheetRule()
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("payee-${payee.id}")
                    .motionSelect(draft.payeeId == payee.id) { choose(payee.id) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(36.dp).background(pigment(payee.color).copy(.12f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center) { Label(payee.initials, 12, true, pigment(payee.color)) }
                    Label(payee.name, 14, true, modifier = Modifier.weight(1f))
                    if (draft.payeeId == payee.id) Label("✓", 16, true)
                }
            }
        }
    } }
}

@Composable
internal fun TagPicker(draft: Draft, ledger: Ledger, model: LabModel) {
    val s = style
    var query by remember { mutableStateOf("") }
    RevealItem(0) {
        Field(query,s("Cari tag","Find tag"),"tag-search"){query=it.take(100)}
    }
    RevealItem(1) { Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Action(s("Tambah tag baru","Add new tag"),Modifier.fillMaxWidth().testTag("picker-add-tag")) {
            model.openMetadata(MetadataKind.Tag,seed=query)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(s.field)) {
            ledger.catalog.tags.filter{it.name.contains(query,true)}.forEachIndexed { index, tag ->
                if (index > 0) SheetRule()
                val checked = tag.id in draft.tagIds
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("tag-${tag.id}")
                    .motionSelect(checked, role = Role.Checkbox) {
                        model.update {
                            val active = this.draft
                            if (panel != Panel.Tags || active?.key != draft.key) this
                            else copy(draft = active.copy(tagIds = if (tag.id in active.tagIds) active.tagIds - tag.id else active.tagIds + tag.id, autoCategoryTags = active.autoCategoryTags - tag.id, autoPayeeTags=active.autoPayeeTags-tag.id))
                        }
                    }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(12.dp).background(pigment(tag.color), CircleShape))
                    Label(tag.name, 14, modifier = Modifier.weight(1f))
                    Label(if (checked) "✓" else "○", 18, true, if (checked) s.text else s.muted)
                }
            }
        }
    } }
    Action(s("Selesai", "Done"), Modifier.fillMaxWidth().testTag("tags-done"), primary = true) {
        model.update { if (panel == Panel.Tags) copy(panel = Panel.Editor) else this }
    }
}
