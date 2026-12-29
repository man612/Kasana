package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun DetailChoice(title: String, value: String, modifier: Modifier = Modifier,
    enabled: Boolean = true, icon: LajurGlyph? = null, expanded:Boolean?=null, stacked:Boolean=false, open: () -> Unit) {
    val s = style
    Row(modifier.disclosureState(expanded,s).fillMaxWidth().heightIn(min = 56.dp).motionClick(enabled, onClick = open)
        .clip(RoundedCornerShape(LajurSpacing.fieldRadius)).background(if(expanded==true)s.blue.copy(.12f) else s.field).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LajurSpacing.related), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) LajurIcon(icon,symbolColor(icon),Modifier.size(20.dp))
        if (stacked || LocalDensity.current.fontScale > 1.15f || (icon!=null && title.length>17)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                Label(title, 12, color = s.muted)
                Label(value, 13, true)
            }
        } else {
            Label(title, 13, color = s.muted, modifier = Modifier.weight(1f))
            Label(value, 13, true, modifier = Modifier.weight(1.15f), align = TextAlign.End)
        }
        if (expanded==null) ChoiceChevron() else DisclosureArrow(expanded)
    }
}

@Composable
internal fun SmallToggle(value: Boolean, enabled: Boolean, tag: String, label: String, toggle: () -> Unit): Unit = LajurSlot(UiPart.Switch) {
    val s = style
    val reduced = LocalReducedMotion.current
    val flat = LocalFlatControls.current
    val position = animateFloatAsState(if (value) 1f else 0f,
        if (reduced) snap() else spring(Motion.TravelDamping, Motion.TravelStiffness), label = "Switch thumb")
    Box(Modifier.size(60.dp, 48.dp).testTag(tag)
        .semantics { contentDescription=label }
        .motionToggle(value, enabled, onClick = toggle),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(50.dp, 30.dp)) {
            val p=position.value.coerceIn(0f,1f)
            val off=s.switchOff
            val r=12.dp.toPx()
            val x=15.dp.toPx()+(size.width-30.dp.toPx())*p
            drawRoundRect(lerp(off,s.text,p),cornerRadius=CornerRadius(size.height/2))
            val stretch = if (reduced) 0f else 3.1.dp.toPx() * Motion.indicatorStretch(p)
            val thumb = androidx.compose.ui.geometry.Size(2f * (r + stretch), 2f * r - stretch)
            val left = Offset(x - r - stretch, center.y - r + stretch*.5f)
            if (!flat) drawRoundRect(Color.Black.copy(.16f), left + Offset(0f, 1.dp.toPx()), thumb, CornerRadius(r))
            drawRoundRect(lerp(s.switchThumb,s.actionText,p), left, thumb, CornerRadius(r))
            // Keep the thumb's organic stretch and contrast; no per-frame
            // gradient allocation on a control inside the content layer.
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

// The editable value stays numeric. Both cursor positions around the
// inserted colon resolve to the same boundary in the underlying four digits.
internal object ClockDisplay : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (text.length <= 2) return TransformedText(text, OffsetMapping.Identity)
        val shown = text.text.take(2) + ":" + text.text.drop(2)
        return TransformedText(AnnotatedString(shown), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (offset<=2) offset else offset+1
            override fun transformedToOriginal(offset: Int) = if (offset<=2) offset else offset-1
        })
    }
}

internal fun parseClockDigits(digits: String): java.time.LocalTime? {
    if (digits.length!=4 || digits.any { it !in '0'..'9' }) return null
    val hour=digits.take(2).toInt()
    val minute=digits.takeLast(2).toInt()
    return if (hour<24 && minute<60) java.time.LocalTime.of(hour,minute) else null
}

@Composable
private fun CalendarDays(month:YearMonth,day:LocalDate,bounds:DraftDateBounds,select:(LocalDate)->Unit) {
    val s=style
    val locale=if(s.english) Locale.ENGLISH else Locale.forLanguageTag("id-ID")
    val reveal=rememberReveal(month,Motion.CalendarDuration)
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(s.field)
        .padding(vertical=LajurSpacing.compact).selectableGroup()) {
        val scale=LocalDensity.current.fontScale
        val weekly=maxWidth>=336.dp && scale<=1.3f
        val columns=when {
            weekly -> 7
            scale>1.5f -> 3
            scale>1.15f || maxWidth<250.dp -> 4
            else -> 5
        }
        val start=if(weekly) month.atDay(1).dayOfWeek.value-1 else 0
        val rows=(month.lengthOfMonth()+start+columns-1)/columns
        Column {
            if(weekly) Row(Modifier.background(s.blue.copy(.085f),RoundedCornerShape(9.dp)).padding(vertical=LajurSpacing.space(7))) {
                java.time.DayOfWeek.entries.forEach { weekday ->
                    Label(weekday.getDisplayName(TextStyle.SHORT,locale),11,true,s.blue,
                        modifier=Modifier.weight(1f),align=TextAlign.Center)
                }
            }
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth().revealAt(reveal,row,4f)) {
                    repeat(columns) { column ->
                        val number=row*columns+column+1-start
                        if(number !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f))
                        else {
                            val date=month.atDay(number)
                            val enabled=bounds.contains(date)
                            val active=date==day
                            val weekday=date.dayOfWeek.getDisplayName(TextStyle.SHORT,locale)
                            val ink=if(active)s.actionText else if(enabled)s.text else s.muted.copy(.5f)
                            Column(Modifier.weight(1f).heightIn(min=LajurSpacing.touchTarget).testTag("date-$date")
                                .semantics { contentDescription="$weekday, ${s.day(date)} ${date.year}" }
                                .motionSelect(active,enabled) { select(date) }
                                .padding(LajurSpacing.space(2)).choiceFill(if(active)s.text else Color.Transparent,RoundedCornerShape(16.dp))
                                .padding(vertical=LajurSpacing.caption),horizontalAlignment=Alignment.CenterHorizontally,
                                verticalArrangement=Arrangement.Center) {
                                if(!weekly) Label(weekday,11,color=if(active)ink else s.muted)
                                Label(number.toString(),14,active,ink)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CalendarPanel(draft: Draft, ledger: Ledger, model: LabModel) {
    val s = style
    val bounds=remember(ledger,draft){ledger.draftDateBounds(draft)}
    var month by remember { mutableStateOf(YearMonth.from((draft.date?:ledger.asOf).let{
        if(bounds.first<=bounds.last)it.coerceIn(bounds.first,bounds.last)else ledger.asOf
    })) }
    var day by remember { mutableStateOf(draft.date ?: ledger.asOf) }
    var clock by remember { mutableStateOf((draft.time ?: ledger.asOfTime)
        .format(java.time.format.DateTimeFormatter.ofPattern("HHmm", Locale.ROOT))) }
    val parsed = parseClockDigits(clock)
    val candidate=parsed?.let{ledger.selectDraftDate(draft,day,it)}
    val dateError=when{
        parsed==null -> s("Gunakan jam 00–23 dan menit 00–59.","Enter time as HH:mm.")
        !bounds.contains(day) -> s.draftDateMessage(DraftDateIssue.Range)
        day==ledger.asOf&&parsed>ledger.asOfTime -> s.draftDateMessage(DraftDateIssue.FutureTime)
        candidate==null -> s.draftDateMessage(DraftDateIssue.PlanDate)
        else -> null
    }
    FormWithPinnedAction(body={
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            PeriodStep(false,s("Bulan sebelumnya","Previous month"),Modifier.testTag("calendar-prev"),enabled=month.atDay(1)>bounds.first) { month=month.minusMonths(1) }
            Label(s.month(month),18,true,modifier=Modifier.weight(1f).reform(changePhase(month),0),align=TextAlign.Center)
            PeriodStep(true,s("Bulan berikutnya","Next month"),Modifier.testTag("calendar-next"),enabled=month.atEndOfMonth()<bounds.last) { month=month.plusMonths(1) }
        }
        val shortcuts=listOf(
            ledger.asOf.minusDays(1) to s("Kemarin","Yesterday"),
            ledger.asOf to s("Hari ini","Today"),
            ledger.asOf.plusDays(1) to s("Besok","Tomorrow")
        ).filter { bounds.contains(it.first) }
        if(shortcuts.isNotEmpty()) {
            val quick=remember(shortcuts.any { it.first==day }) { ChoiceMotion() }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup()
                .then(quick.track(s.blue.copy(.16f),18.dp,s.field)),
                horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related,Alignment.CenterHorizontally)) {
                shortcuts.forEach { (target,label) ->
                    val active=day==target
                    Box(Modifier.heightIn(min=LajurSpacing.touchTarget).testTag("quick-date-$target")
                        .motionSelect(active,true) { month=YearMonth.from(target);day=target }
                        .padding(vertical=LajurSpacing.caption).then(quick.field(target,active))
                        .padding(horizontal=16.dp,vertical=6.dp),contentAlignment=Alignment.Center) {
                        val lit=quick.covered(target,active)
                        Label(label,13,lit,if(lit)s.blue else s.text)
                    }
                }
            }
        }
        CalendarDays(month,day,bounds) { day=it }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(7)),verticalAlignment=Alignment.CenterVertically) {
                    LajurIcon(LajurGlyph.Clock,s.blue,Modifier.size(19.dp))
                    Label(s("Jam transaksi","Transaction time"),13,true)
                }
                Label(if(parsed==null)s("Format 24 jam","24-hour clock") else s.day(day)+" "+day.year,11,color=s.muted)
            }
            Box(Modifier.width(116.dp)) {
                TextEntry(clock,"HH:mm","transaction-clock",
                    keyboard=KeyboardOptions(keyboardType=KeyboardType.Number,imeAction=ImeAction.Done),
                    transformation=ClockDisplay) { next ->
                    val digits=if(next.length==5 && next[2]==':') next.removeRange(2,3) else next
                    if (digits.length<=4 && digits.all { it in '0'..'9' }) clock=digits
                }
            }
        }
        if(dateError!=null) Label(dateError,12,color=s.red,
            modifier=Modifier.testTag("calendar-date-error").semantics { liveRegion=LiveRegionMode.Polite })
        else if(candidate?.isPlanned==true) Label(
            s("Terencana · saldo saat ini tetap.","Planned · current balance unchanged."),12,color=s.muted)
    },footer={
        Action((if(candidate?.isPlanned==true)s("Rencana · ","Planned · ") else s("Terapkan · ", "Apply · "))+s.day(day)+" "+day.year, Modifier.fillMaxWidth().testTag("date-apply"), true,
            enabled = candidate!=null) {
            model.update {
                val current = this.draft
                val actualLedger=this.ledger
                val updated=if(current?.key==draft.key&&parsed!=null&&actualLedger!=null)
                    actualLedger.selectDraftDate(current,day,parsed)else null
                if(panel!=Panel.DatePicker||updated==null)this else copy(panel=Panel.Editor,draft=updated)
            }
        }
    })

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
    RevealItem(0) { SearchEntry(query, s("Cari penerima", "Find payee"), "payee-search") { query = it } }
    RevealItem(1) { Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        Action(s("Tambah penerima baru", "Add new payee"), Modifier.fillMaxWidth().testTag("picker-add-payee")) {
            model.openMetadata(MetadataKind.Payee, seed=query)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(s.field)) {
            CatalogRow(s("Tanpa penerima", "No payee"), mode=RowMode.Radio(draft.payeeId == null), open = { choose(null) })
            val matches = ledger.catalog.payees.filter { it.name.contains(query.trim(), true) || it.aliases.any { alias -> alias.contains(query.trim(),true) } }
            if (matches.isEmpty()) Label(s("Mitra tidak ditemukan", "No matching payee"), 13, color = s.muted,
                modifier = Modifier.padding(LajurSpacing.content).testTag("payee-empty"))
            matches.forEach { payee ->
                SheetRule()
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("payee-${payee.id}")
                    .motionSelect(draft.payeeId == payee.id) { choose(payee.id) }.padding(LajurSpacing.control),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.control)) {
                    Box(Modifier.size(36.dp).background(pigment(payee.color).copy(.12f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center) { Label(payee.initials, 12, true, pigment(payee.color)) }
                    Column(Modifier.weight(1f)) {
                        Label(payee.name, 14, true)
                        val term = query.trim()
                        if (term.isNotEmpty() && !payee.name.contains(term, true))
                            payee.aliases.firstOrNull { it.contains(term, true) }?.let {
                                Label(s("Alias · ", "Alias · ") + it, 12, color = s.muted)
                            }
                    }
                    SelectionGlyph(draft.payeeId == payee.id,Modifier.size(26.dp))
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
        SearchEntry(query,s("Cari tag","Find tag"),"tag-search"){query=it}
    }
    RevealItem(1) { Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        Action(s("Tambah tag baru","Add new tag"),Modifier.fillMaxWidth().testTag("picker-add-tag")) {
            model.openMetadata(MetadataKind.Tag,seed=query)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(s.field)) {
            val matches = ledger.catalog.tags.filter { it.name.contains(query.trim(), true) }
            if (matches.isEmpty()) Label(s("Tag tidak ditemukan", "No matching tag"), 13, color = s.muted,
                modifier = Modifier.padding(LajurSpacing.content).testTag("tags-empty"))
            matches.forEachIndexed { index, tag ->
                if (index > 0) SheetRule()
                val checked = tag.id in draft.tagIds
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("tag-${tag.id}")
                    .choiceFill(s.blue.copy(if(checked).16f else 0f),RoundedCornerShape(LajurSpacing.fieldRadius))
                    .motionCheckbox(checked) {
                        model.update {
                            val active = this.draft
                            if (panel != Panel.Tags || active?.key != draft.key) this
                            else copy(draft = active.copy(tagIds = if (tag.id in active.tagIds) active.tagIds - tag.id else active.tagIds + tag.id, autoCategoryTags = active.autoCategoryTags - tag.id, autoPayeeTags=active.autoPayeeTags-tag.id))
                        }
                    }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.control)) {
                    SelectionGlyph(checked,Modifier.size(28.dp),multiple=true)
                    Box(Modifier.size(12.dp).background(pigment(tag.color), CircleShape))
                    Label(tag.name, 14, checked, modifier = Modifier.weight(1f))
                }
            }
        }
    } }
    Action(s("Selesai", "Done") + " · " + draft.tagIds.size, Modifier.fillMaxWidth().testTag("tags-done"), primary = true) {
        model.update { if (panel == Panel.Tags && this.draft == draft) copy(panel = Panel.Editor, pickerBaseline = null, saveFailed = false) else this }
    }
}
