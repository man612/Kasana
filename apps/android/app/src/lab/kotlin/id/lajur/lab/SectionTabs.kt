package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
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

internal fun Session.switchSection(origin: Panel, target: Panel, expected: Ledger?): Session {
    if (documentBusy || panel != origin || target == origin || ledger == null || ledger !== expected ||
        saving || clockConflict || failed || identityLab != null || draft != null ||
        importRequest != null || readingImport != null || exportRequest != null ||
        sectionLinks(origin).none { it.target == target }) return this
    return copy(panel = target, directoryReturn = if (directoryReturn == origin) target else directoryReturn,
        payeeSettingsError = false, billIssue = null, trackerIssue = null,
        journalExport = false, exportStatus = null, lastExportSpec = null)
}

@Composable
internal fun SectionTabs(session: Session, model: LabModel) {
    val origin = session.panel ?: return
    val links = sectionLinks(origin)
    if (links.isEmpty()) return
    val s = style
    val warning = links.any { it.target == Panel.AiModels } &&
        session.aiConfiguration.profiles.any { it.health == AiHealth.Invalid }
    val labels = links.associate { it.target to s(it.id, it.en) }
    val enabled = !session.documentBusy && !session.saving && session.importRequest == null && session.readingImport == null &&
        session.exportRequest == null
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val names = labels.values.toList()
        val columns = when {
            fitsEntryRow(names, 13, (maxWidth.value - 8) / links.size - 16) -> links.size
            links.size == 4 && fitsEntryRow(names, 13, (maxWidth.value - 8) / 2 - 16) -> 2
            else -> 1
        }
        Column(Modifier.fillMaxWidth().selectableGroup().clip(RoundedCornerShape(17.dp))
            .background(s.field).padding(4.dp)) {
            for (line in links.chunked(columns)) {
                Row(Modifier.fillMaxWidth()) {
                    for (link in line) {
                        val selected = link.target == origin
                        val tag = if (link.target == Panel.PayeeSettings) "payee-settings" else "section-" + link.target.name
                        Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(13.dp))
                            .then(if (selected) Modifier.background(s.card) else Modifier)
                            .testTag(tag).selectable(selected, enabled = enabled, role = Role.Tab) {
                                model.update { switchSection(origin, link.target, session.ledger) }
                            }.padding(6.dp), contentAlignment = Alignment.Center) {
                            Label(labels.getValue(link.target), 13, selected, if (selected) s.blue else s.text,
                                align = TextAlign.Center)
                        }
                    }
                }
            }
            if (warning) Label(s("Model · Periksa koneksi yang gagal atau belum diuji.",
                "Models · Check failed or untested connections."), 13, true, s.red,
                Modifier.testTag("section-model-warning").padding(8.dp))
        }
    }
}
