package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@kotlinx.serialization.Serializable
internal enum class InterfaceAccent {
    Blue, Purple, Green;

    // Adjust for readable text on all five surfaces. Income and expense
    // colors always come from the financial palette.
    fun ink(dark: Boolean): Color = when (this) {
        Blue -> if (dark) Color(0xff91b4eb) else Color(0xff2f68bf)
        Purple -> if (dark) Color(0xffbf9cff) else Color(0xff7046b0)
        Green -> if (dark) Color(0xff5ac5aa) else Color(0xff126550)
    }
}

@Composable
private fun PreferenceOption(label: String, tag: String, selected: Boolean, swatch: Color? = null, choose: () -> Unit) {
    val s = style
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(tag)
        .motionSelect(selected, role = Role.RadioButton, onClick = choose)
        .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (swatch != null) Box(Modifier.size(20.dp).background(swatch, CircleShape))
        Label(label, 15, selected, modifier = Modifier.weight(1f))
        Box(Modifier.size(20.dp).border(2.dp, if (selected) s.blue else s.muted, CircleShape), Alignment.Center) {
            if (selected) Box(Modifier.size(10.dp).background(s.blue, CircleShape))
        }
    }
}

@Composable
private fun ChoiceGroup(title: String, body: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(title, 14, true, style.muted, Modifier.semantics { heading() })
        CatalogGroup { body() }
    }
}

@Composable
internal fun DisplayPreferences(session: Session, book: Ledger, model: LabModel) {
    val s = style
    fun change(block: Session.() -> Session) {
        model.update { if (panel == session.panel && ledger === book) block() else this }
    }
    Card {
        Label(s("Contoh tampilan", "Preview") + " · " + s.day(book.asOf), 13, true, s.muted)
        Label(s.money(1250000L), 24, true, s.blue, Modifier.testTag("display-example"))
    }
    if (session.panel == Panel.Language) {
        ChoiceGroup(s("Bahasa aplikasi", "App language")) {
            PreferenceOption(s("Ikuti sistem", "System"), "language-system", session.english == null) {
                change { copy(english = null) }
            }
            SheetRule()
            PreferenceOption("Bahasa Indonesia", "language-id", session.english == false) { change { copy(english = false) } }
            SheetRule()
            PreferenceOption("English", "language-en", session.english == true) { change { copy(english = true) } }
        }
        Label(s("Format angka dan tanggal mengikuti bahasa. Mata uang tetap rupiah.",
            "Numbers and dates follow the language. Amounts stay in rupiah."), 13, color = s.muted)
        return
    }
    ChoiceGroup(s("Tema", "Theme")) {
        PreferenceOption(s("Ikuti sistem", "System"), "theme-system", session.dark == null) { change { copy(dark = null) } }
        SheetRule()
        PreferenceOption(s("Terang", "Light"), "theme-light", session.dark == false) { change { copy(dark = false) } }
        SheetRule()
        PreferenceOption(s("Gelap", "Dark"), "theme-dark", session.dark == true) { change { copy(dark = true) } }
    }
    ChoiceGroup(s("Warna aksen", "Accent color")) {
        InterfaceAccent.entries.forEachIndexed { i, accent ->
            if (i > 0) SheetRule()
            val name = when (accent) {
                InterfaceAccent.Blue -> s("Biru", "Blue")
                InterfaceAccent.Green -> s("Hijau", "Green")
                InterfaceAccent.Purple -> s("Ungu", "Purple")
            }
            PreferenceOption(name, "accent-" + accent.name, session.general.accent == accent, accent.ink(s.dark)) {
                change { copy(general = general.copy(accent = accent)) }
            }
        }
    }
    val swipe = s("Geser untuk pindah tab", "Swipe to switch tabs")
    CatalogGroup {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label(swipe, 15, true)
                Label(s("Tombol di bawah tetap bisa dipakai.", "The bottom bar is always available."), 13, color = s.muted)
            }
            SmallToggle(session.general.swipeTabs, true, "appearance-swipe", swipe) {
                change { copy(general = general.copy(swipeTabs = !general.swipeTabs)) }
            }
        }
    }
}
