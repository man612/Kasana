package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.graphics.graphicsLayer

// A child page keeps navigation separate from commands and the scrollable body.
@Composable
internal fun DetailHeading(title:String,tag:String,subtitle:String?=null,enabled:Boolean=true,back:()->Unit) {
    val s=style
    val header = LocalPageHeading.current
    if (header != null) {
        // The page has one back target. Its title follows the visible child.
        DisposableEffect(header, title, tag, enabled) {
            val heading = PageHeading(title,tag,enabled)
            header.value = heading
            onDispose { if (header.value === heading) header.value = null }
        }
        // The controlling screen already owns Back, including deeper pickers.
        if (subtitle != null) Label(subtitle,14,true,s.muted)
        return
    }
    @Composable fun Back(){
        Row(Modifier.sizeIn(minHeight=LajurSpacing.touchTarget,minWidth=LajurSpacing.touchTarget).testTag(tag)
            .motionClick(enabled=enabled,onClick=back).padding(end=4.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.graphicsLayer { rotationZ=180f }) { ChoiceChevron() }
            Label(s("Kembali","Back"),14,true,if(enabled)s.blue else s.muted)
        }
    }
    @Composable fun Heading(modifier:Modifier){
        Column(modifier,verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)){
            Label(title,16,true,modifier=Modifier.semantics{heading()})
            if(subtitle!=null) Label(subtitle,13,color=s.muted)
        }
    }
    val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()){
        if(maxWidth < (232f*scale).dp){
            Column { Back(); Heading(Modifier.fillMaxWidth()) }
        }else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
            Back()
            Heading(Modifier.weight(1f))
        }
    }
}

// The open field belongs to the current form. Back dismisses its inline list
// before the sheet consumes Back, without mutating any of the draft values.
@Composable
internal fun rememberFormPicker(readingKey: String? = null): MutableState<String?> {
    // Only restore the open section for an explicitly named reading surface.
    val field = if (readingKey == null) remember { mutableStateOf<String?>(null) }
        else rememberReading(readingKey) { mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(enabled = field.value != null) { field.value = null }
    return field
}

internal fun Modifier.disclosureState(expanded: Boolean?, s: Style): Modifier =
    if (expanded == null) this else semantics {
        stateDescription = if (expanded) s("Terbuka","Expanded") else s("Tertutup","Collapsed")
    }

// Selection, navigation and disclosure cannot be combined on the same row.
internal sealed interface RowMode {
    data object Plain : RowMode
    data class Disclosure(val expanded: Boolean) : RowMode
    data class Radio(val selected: Boolean) : RowMode
    data class Check(val checked: Boolean) : RowMode

    companion object {
        fun choice(selected: Boolean, multiple: Boolean): RowMode =
            if (multiple) Check(selected) else Radio(selected)
    }
}

@Composable
internal fun CatalogLink(title:String, subtitle:String?, modifier:Modifier=Modifier,
    glyph:LajurGlyph?=null, open:()->Unit) =
    CatalogRow(title,subtitle,modifier=modifier,glyph=glyph,open=open)

@Composable
internal fun CatalogRadio(title:String, checked:Boolean, modifier:Modifier=Modifier,
    subtitle:String?=null, glyph:LajurGlyph?=null, choose:()->Unit) =
    CatalogRow(title,subtitle,modifier=modifier,glyph=glyph,mode=RowMode.Radio(checked),open=choose)

@Composable
internal fun CatalogRow(title: String, subtitle: String? = null, amount: Long? = null,
    tint: Color? = null, modifier: Modifier = Modifier, glyph: LajurGlyph? = null, mode: RowMode = RowMode.Plain,
    account: Account? = null, captionColor:Color=style.muted, open: (() -> Unit)? = null): Unit = LajurSlot(UiPart.Row) {
    val s = style
    val selected = when (mode) {
        is RowMode.Radio -> mode.selected
        is RowMode.Check -> mode.checked
        is RowMode.Disclosure, RowMode.Plain -> null
    }
    val expanded = (mode as? RowMode.Disclosure)?.expanded
    val multiple = mode is RowMode.Check
    val option = LocalPickerRows.current
    Row(modifier.disclosureState(expanded,s).fillMaxWidth().heightIn(min = if (option) 52.dp else LajurSpacing.rowHeight).componentEntrance(1, byRow = true)
        .then(when {
            selected != null -> Modifier.motionOption(selected, multiple, enabled = open != null) { open?.invoke() }
            open != null -> Modifier.motionClick(onClick = open)
            else -> Modifier
        })
        .padding(horizontal = if(option) 10.dp else LajurSpacing.inset, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
        // Checkboxes start a row. A radio mark occupies the navigation slot at the end.
        if (selected != null && multiple) SelectionGlyph(selected, multiple = true)
        if (account != null) AccountMark(account, 30.dp)
        else if (glyph != null && !multiple) Badge(glyph,tint ?: symbolColor(glyph))
        else if (selected == null && tint != null) Box(Modifier.size(10.dp).background(tint, CircleShape))
        @Composable fun Details(mod: Modifier) {
            Column(mod, verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                Label(title, if(option) 14 else 15, !option || selected==true, color=when { expanded==true -> s.blue; selected!=null && open==null -> s.muted; else -> s.text })
                subtitle?.let { Label(it, 13, color = captionColor) }
            }
        }
        if (amount == null) Details(Modifier.weight(1f))
        else ValuePair(s.money(amount), Modifier.weight(1f), size=14) { Details(Modifier) }
        if (selected != null && !multiple) SelectionGlyph(selected)
        if (open != null && selected == null) {
            if(expanded == null) ChoiceChevron() else DisclosureArrow(expanded)
        }
    }
}

@Composable
internal fun CatalogGroup(picker: Boolean = false, radioGroup: Boolean = false, content: @Composable ColumnScope.() -> Unit): Unit = LajurSlot(UiPart.Section) {
    val group = if (radioGroup) Modifier.selectableGroup() else Modifier
    if (!picker) {
        Column(group.fillMaxWidth().ledgerCard(), content = content)
        return@LajurSlot
    }
    CompositionLocalProvider(LocalPickerRows provides true) {
        Column(group.pickerSurface(), content = content)
    }
}

private val LocalPickerRows = compositionLocalOf { false }

// Keep options on the form's scroll axis. One frame per open group, never
// one lens per option. Use an inset and outline even with effects disabled.
@Composable
internal fun Modifier.pickerSurface(): Modifier {
    val s = style
    val shape = RoundedCornerShape(LajurSpacing.fieldRadius)
    return fillMaxWidth().padding(start=8.dp, end=8.dp, bottom=10.dp, top=2.dp)
        .clip(shape).background(s.popup)
        .border(1.dp, s.muted.copy(alpha=.22f), shape)
        .padding(LajurSpacing.caption)
}

@Composable
internal fun PlanningPanel(panel: Panel, ledger: Ledger, model: LabModel, schedule:ScheduleState) {
    val s = style
    if (panel == Panel.PayeeDirectory || panel == Panel.TagDirectory) {
        val remote by model.directorySession.collectAsState()
        remote?.let {
            DirectoryServerPanel(it, if (panel == Panel.TagDirectory) ServerDirectory.Tag else ServerDirectory.Payee)
            return
        }
    }
    when (panel) {
        Panel.Planned -> ScheduledEntries(ledger,model,schedule)
        Panel.Goals -> GoalDirectory(ledger,model)
        Panel.Trackers -> TrackerDirectory(ledger,model)
        Panel.PayeeDirectory -> {
            var query by rememberReading("CatalogPanels.query"){ mutableStateOf("") }
            RevealItem(0) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SearchEntry(query,if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f)s("Cari","Search")else s("Cari penerima", "Find payee"),"directory-payee-search"){query=it.take(200)} }
                    Action(s("Tambah", "Add"),Modifier.testTag("add-payee-directory"),true) { model.openMetadata(MetadataKind.Payee,seed=query) }
                }
            }
            val totals=remember(ledger){
                ledger.entries.groupBy{it.payeeId}.mapValues{(_,rows)->rows.size to ledger.entityNet(rows)}
            }
            PayeeModes(ledger,model,query)
            RevealItem(1) {
                CatalogGroup {
                    val matches=ledger.catalog.payees.filter { it.name.contains(query,true) || it.aliases.any { alias -> alias.contains(query,true) } }
                    if(matches.isEmpty()) Label(s("Penerima tidak ditemukan","No matching payees"),13,color=s.muted,modifier=Modifier.padding(LajurSpacing.inset))
                    matches.forEachIndexed { index, payee ->
                        if (index > 0) SheetRule()
                        val (count,total)=totals[payee.id]?: (0 to 0L)
                        val alias=if(payee.name.contains(query,true))null else payee.aliases.firstOrNull{it.contains(query,true)}
                        CatalogRow(payee.name, listOfNotNull(alias,count.toString() + s(" transaksi", " entries")).joinToString(" · "), total,
                            pigment(payee.color), modifier = Modifier.testTag("payee-"+payee.id),
                            open = { model.update { copy(panel = Panel.PayeeDetail, selectedEntityId = payee.id) } })
                    }
                }
            }
        }
        Panel.TagDirectory -> {
            var query by rememberReading("CatalogPanels.query.2"){ mutableStateOf("") }
            RevealItem(0) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SearchEntry(query,s("Cari tag", "Find tag"),"directory-tag-search"){query=it.take(100)} }
                    Action(s("Tambah", "Add"),Modifier.testTag("add-tag-directory"),true) { model.openMetadata(MetadataKind.Tag,seed=query) }
                }
            }
            val totals=remember(ledger){
                val grouped=mutableMapOf<String,MutableList<Entry>>()
                for(row in ledger.entries)for(id in row.tagIds)grouped.getOrPut(id){mutableListOf()}.add(row)
                grouped.mapValues{(_,rows)->rows.size to ledger.entityNet(rows)}
            }
            TagCalendar(ledger,model,query)
            RevealItem(1) {
                CatalogGroup {
                    val matches=ledger.catalog.tags.filter{it.name.contains(query,true)}
                    if(matches.isEmpty()) Label(s("Tag tidak ditemukan","No matching tags"),13,color=s.muted,modifier=Modifier.padding(LajurSpacing.inset))
                    matches.forEachIndexed { index, tag ->
                        if (index > 0) SheetRule()
                        val (count,total)=totals[tag.id]?: (0 to 0L)
                        CatalogRow(tag.name, listOfNotNull(tag.description.takeIf{it.isNotBlank()},count.toString() + s(" transaksi", " entries")).joinToString(" · "), total,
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
internal fun Meter(value: Long, total: Long, tone: Color): Unit = LajurSlot(UiPart.Meter) {
    val s = style
    val reduced = LocalReducedMotion.current
    val ratio = if (total <= 0) 0f else (value.toDouble() / total).toFloat().coerceIn(0f,1f)
    val fill = animateFloatAsState(ratio, if (reduced) snap() else Motion.progressSpring(), label = "Progress")
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(6.dp)
        .clip(CircleShape).background(s.muted.copy(.15f))) {
        drawRect(tone, size = Size(size.width * fill.value.coerceIn(0f,1f), size.height))
    }
}
