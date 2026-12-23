package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun Discard(title: String, exit: () -> Unit, confirm: () -> Unit) {
    val s = style
    Confirmation(title, s("Isian yang belum disimpan akan hilang.", "Unsaved changes will be lost."),
        s("Lanjut mengisi", "Keep editing"), s("Buang draf", "Discard draft"), "discard", true, false, exit, proceed = confirm)
}

@Composable
internal fun Confirmation(title: String, description: String, cancel: String, confirm: String,
    tag: String, enabled: Boolean, failed: Boolean, exit: () -> Unit, intent:ActionIntent=ActionIntent.Destructive, proceed: () -> Unit) {
    val s = style
    val large = LocalDensity.current.fontScale > 1.15f || cancel.length + confirm.length > 22
    Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        RevealItem(0) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Label(title, 20, true, modifier = Modifier.semantics { heading() }, align = TextAlign.Center)
                Spacer(Modifier.height(LajurSpacing.related))
                Label(description, 14, color = s.muted, align = TextAlign.Center)
                if (failed) Label(s("Gagal menghapus", "Delete failed"), color = s.red)
            }
        }
        RevealItem(1) {
            @Composable fun Cancel(m: Modifier) = Action(cancel, m.testTag("close"), enabled = enabled, onClick = exit)
            @Composable fun Confirm(m: Modifier) = IntentAction(confirm, m.testTag(tag), intent, enabled, proceed)
            if (large) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Cancel(Modifier.fillMaxWidth()); Confirm(Modifier.fillMaxWidth())
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cancel(Modifier.weight(1f)); Confirm(Modifier.weight(1f))
            }
        }
    }
}
