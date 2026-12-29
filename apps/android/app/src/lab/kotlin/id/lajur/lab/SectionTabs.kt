package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.input.key.*
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.lajur.mobile.AiHealth

internal data class SectionLink(val target: Panel, val id: String, val en: String)
private val sections = listOf(
    listOf(SectionLink(Panel.Bills,"Tagihan","Bills"), SectionLink(Panel.Trackers,"Pelacak","Trackers")),
    listOf(SectionLink(Panel.PayeeDirectory,"Penerima","Payees"), SectionLink(Panel.PayeeSettings,"Pengaturan","Settings")),
    listOf(SectionLink(Panel.DataImport,"Impor","Import"), SectionLink(Panel.DataExport,"Ekspor","Export")),
    listOf(SectionLink(Panel.AiFeatures,"Fitur","Features"), SectionLink(Panel.AiModels,"Model","Models"),
        SectionLink(Panel.AiConnectedApps,"Aplikasi","Apps")),
    listOf(SectionLink(Panel.SecurityMethods,"Masuk","Sign-in"), SectionLink(Panel.SecuritySessions,"Sesi","Sessions"),
        SectionLink(Panel.SecurityPassword,"Kata sandi","Password"), SectionLink(Panel.SecurityDanger,"Zona risiko","Danger zone"))
)

internal fun sectionLinks(panel: Panel?) = sections.firstOrNull { group -> group.any { it.target == panel } }.orEmpty()

// The page back button and system gesture walk the same sibling history. Persist no history in a saved book.
internal fun Session.sectionReady() = !documentBusy && !saving && !clockConflict && !failed &&
    !creationFailed && !firstRun && identityLab == null && draft == null && ledger != null &&
    importRequest == null && readingImport == null && exportRequest == null

internal fun Session.trimSectionHistory(): Session {
    if (sectionTrail.isEmpty()) return this
    val root = when (panel) {
        Panel.TrackerDetail, Panel.TrackerCreate, Panel.TrackerEdit, Panel.TrackerDelete,
        Panel.TrackerLink, Panel.TrackerUnlink -> Panel.Trackers
        Panel.BillDetail, Panel.BillCreate, Panel.BillEdit, Panel.BillPay,
        Panel.BillDelete, Panel.BillSkip -> Panel.Bills
        Panel.PayeeDetail -> Panel.PayeeDirectory
        Panel.PayeeBulkConfirm -> Panel.PayeeSettings
        Panel.OAuthConsent -> Panel.AiConnectedApps
        Panel.DataExportConfigure -> Panel.DataExport
        Panel.CsvImport, Panel.RegisterImport, Panel.CsvHistory, Panel.CsvBatchDetail,
        Panel.CsvBatchDelete, Panel.MoneyImport, Panel.StatementImport -> Panel.DataImport
        else -> panel
    }
    val children = sectionLinks(root)
    if (identityLab != null || ledger == null || children.isEmpty() ||
        sectionTrail.any { entry -> children.none { it.target == entry } }) return copy(sectionTrail = emptyList())
    return this
}

internal fun Session.sectionSystemBack(expected: Ledger?): Session {
    val current = panel ?: return this
    if (expected !== ledger || !sectionReady() || sectionLinks(current).isEmpty()) return this
    val previous = sectionTrail.lastOrNull() ?: return back()
    if (previous == current || sectionLinks(current).none { it.target == previous })
        return copy(sectionTrail = emptyList()).back()
    return switchSection(current, previous, expected).copy(sectionTrail = sectionTrail.dropLast(1))
}

internal fun Session.switchSection(origin: Panel, target: Panel, expected: Ledger?): Session {
    if (!sectionReady() || panel != origin || target == origin || ledger !== expected ||
        sectionLinks(origin).none { it.target == target }) return this
    return copy(panel = target, sectionTrail = (sectionTrail + origin).takeLast(32), directoryReturn = if (directoryReturn == origin) target else directoryReturn,
        payeeSettingsError = false, billIssue = null, trackerIssue = null,
        journalExport = false, exportStatus = null, lastExportSpec = null)
}

@Composable
internal fun SectionTabs(session: Session, model: LabModel, choice:ChoiceMotion = remember { ChoiceMotion() }): Unit = LajurSlot(UiPart.Tabs) {
    val origin = session.panel ?: return@LajurSlot
    val links = sectionLinks(origin)
    if (links.isEmpty()) return@LajurSlot
    val s = style
    val warning = links.any { it.target == Panel.AiModels } &&
        session.aiConfiguration.profiles.any { it.health == AiHealth.Invalid }
    val labels = links.associate { it.target to s(it.id, it.en) }
    val enabled = session.sectionReady()
    val focus = remember { FocusRequester() }
    if (session.sectionKeyboardFocus == origin) LaunchedEffect(origin) {
        focus.requestFocus()
        model.update { if (panel == origin) copy(sectionKeyboardFocus = null) else this }
    }
    val groupTitle = when(links.first().target) {
        Panel.Bills -> s("Perencanaan", "Planning")
        Panel.PayeeDirectory -> s("Penerima dan pengirim", "Payees")
        Panel.DataImport -> s("Pengelolaan data", "Data management")
        Panel.AiFeatures -> s("Pengaturan AI", "AI settings")
        else -> s("Keamanan", "Security")
    }
    val caution = s("Periksa koneksi model", "Check model connections")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val names = labels.values.toList()
        val columns = when {
            fitsEntryRow(names, 13, (maxWidth.value - 8) / links.size - 16) -> links.size
            links.size == 4 && fitsEntryRow(names, 13, (maxWidth.value - 8) / 2 - 16) -> 2
            else -> 1
        }
        Column(Modifier.fillMaxWidth().selectableGroup().testTag("section-tabs").semantics {
            paneTitle = groupTitle
            collectionInfo = CollectionInfo((links.size + columns - 1) / columns, columns)
        }.clip(RoundedCornerShape(17.dp))
            .background(s.field).padding(LajurSpacing.caption).then(choice.track(
                androidx.compose.ui.graphics.lerp(if(s.dark)s.field else s.card,s.blue,if(s.dark).16f else .085f),13.dp))) {
            for (line in links.chunked(columns)) {
                Row(Modifier.fillMaxWidth()) {
                    for (link in line) {
                        val selected = link.target == origin
                        val tag = if (link.target == Panel.PayeeSettings) "payee-settings" else "section-" + link.target.name
                        val index = links.indexOf(link)
                        val ink = animateColorAsState(if(choice.covered(tag, selected)) s.blue else s.text,
                            if(LocalReducedMotion.current) snap() else tween(Motion.FilterChipDuration),
                            label="Section ink")
                        Box(Modifier.weight(1f).heightIn(min = LajurSpacing.touchTarget)
                            .clip(RoundedCornerShape(13.dp)).then(choice.field(tag, selected))
                            .testTag(tag).semantics {
                                collectionItemInfo = CollectionItemInfo(index / columns, 1, index % columns, 1)
                                if (warning && link.target == Panel.AiModels) stateDescription = caution
                            }.then(if (selected) Modifier.focusRequester(focus) else Modifier)
                            .onPreviewKeyEvent { event ->
                                if (!enabled || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                val next = when (event.key) {
                                    Key.DirectionRight -> (index + 1) % links.size
                                    Key.DirectionLeft -> (index + links.size - 1) % links.size
                                    Key.MoveHome -> 0
                                    Key.MoveEnd -> links.lastIndex
                                    else -> return@onPreviewKeyEvent false
                                }
                                val target = links[next].target
                                if (target != origin) model.update {
                                    val changed = switchSection(origin, target, session.ledger)
                                    if (changed === this) this else changed.copy(sectionKeyboardFocus = target)
                                }
                                true
                            }.motionSelect(selected, enabled = enabled, role = Role.Tab) {
                                model.update { switchSection(origin, link.target, session.ledger) }
                            }.padding(LajurSpacing.compact), contentAlignment = Alignment.Center) {
                            Label(labels.getValue(link.target), 13, selected, ink.value,
                                align = TextAlign.Center)
                        }
                    }
                }
            }
            if (warning) Label(s("Model · Periksa koneksi yang gagal atau belum diuji.",
                "Models · Check failed or untested connections."), 13, true, s.red,
                Modifier.testTag("section-model-warning").semantics { liveRegion = LiveRegionMode.Polite }.padding(LajurSpacing.related))
        }
    }
}
