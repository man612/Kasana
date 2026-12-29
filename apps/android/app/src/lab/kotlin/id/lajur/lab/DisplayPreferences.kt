package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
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
        Blue -> if (dark) Color(0xff4f97ef) else Color(0xff2f68bf)
        Purple -> if (dark) Color(0xffb58af7) else Color(0xff7046b0)
        Green -> if (dark) Color(0xff36c59c) else Color(0xff126550)
    }
}

internal val LocalInsightTint=androidx.compose.runtime.compositionLocalOf { true }
internal val LocalLeather=androidx.compose.runtime.compositionLocalOf { SurfaceTone.Classic }

// Scale the original grain and seam contrast rather than covering it with a solid tint.
@Composable
internal fun leatherFilter(tone:SurfaceTone):androidx.compose.ui.graphics.ColorFilter? = remember(tone) {
    val (gain,red,blue)=when(tone) {
        SurfaceTone.Classic -> return@remember null
        SurfaceTone.Ink -> Triple(.58f,0f,1f)
        SurfaceTone.Carbon -> Triple(.77f,1f,1f)
        SurfaceTone.Graphite -> Triple(.94f,4f,6f)
        SurfaceTone.Slate -> Triple(.82f,0f,11f)
    }
    val matrix=androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
        gain,0f,0f,0f,red,
        0f,gain,0f,0f,(red+blue)*.46f,
        0f,0f,gain,0f,blue,
        0f,0f,0f,1f,0f))
    androidx.compose.ui.graphics.ColorFilter.colorMatrix(matrix)
}

@Composable
private fun PreferenceOption(label: String, tag: String, selected: Boolean, swatch: Color? = null, choose: () -> Unit): Unit = LajurSlot(UiPart.Selector) {
    val s = style
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(tag)
        .motionSelect(selected, role = Role.RadioButton, onClick = choose)
        .choiceFill(s.blue.copy(if(selected).11f else 0f))
        .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
        if (swatch != null) Box(Modifier.size(20.dp).background(swatch, CircleShape))
        Label(label, 15, selected, modifier = Modifier.weight(1f))
        SelectionGlyph(selected,Modifier.size(26.dp))
    }
}

@Composable
private fun ChoiceGroup(title: String, body: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
        Label(title, 16, true, style.text, Modifier.semantics { heading() })
        CatalogGroup { body() }
    }
}

private fun Style.toneName(tone: SurfaceTone) = when(tone) {
    SurfaceTone.Graphite -> invoke("Grafit","Graphite")
    SurfaceTone.Ink -> invoke("Pekat","Ink")
    SurfaceTone.Carbon -> invoke("Arang","Carbon")
    SurfaceTone.Slate -> invoke("Baja","Slate")
    SurfaceTone.Classic -> invoke("Klasik","Classic")
}

private fun Color.hexRgb() = "#"+(toArgb() and 0xffffff).toString(16).padStart(6,'0').uppercase()

@Composable
private fun SurfacePicker(select:(SurfaceTone)->Unit) {
    val s=style
    val choice=remember { ChoiceMotion() }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
            Label(s("Warna kartu & modal","Card & sheet color"),14,true,s.muted,
                Modifier.weight(1f).semantics { heading() })
            Label(s.card.hexRgb(),12,true,s.text,Modifier.testTag("surface-hex").reform(changePhase(s.card),0))
        }
        CatalogGroup {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(LajurSpacing.compact)) {
                val minCell=(if(s.english)70.dp else 59.dp)*LocalDensity.current.fontScale.coerceAtLeast(1f)
                val count=when {
                    maxWidth>=minCell*5 -> 5
                    maxWidth>=minCell*3 -> 3
                    maxWidth>=minCell*2 -> 2
                    else -> 1
                }
                Column(Modifier.fillMaxWidth().selectableGroup().then(choice.track(s.blue.copy(.13f),15.dp))) {
                    SurfaceTone.entries.chunked(count).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { tone ->
                                val on=s.tone==tone
                                val colors=tone.colors(s.dark)
                                val shape=RoundedCornerShape(12.dp)
                                val code=colors.card.hexRgb()
                                Column(Modifier.weight(1f).testTag("surface-"+tone.name).then(choice.slot(on))
                                    .semantics { stateDescription=code }
                                    .motionSelect(on) { if(!on)select(tone) }
                                    .padding(horizontal=5.dp,vertical=8.dp),
                                    horizontalAlignment=Alignment.CenterHorizontally,
                                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
                                    Box(Modifier.fillMaxWidth().height(48.dp).background(colors.card,shape),
                                        contentAlignment=Alignment.Center) {
                                        SelectionGlyph(on,Modifier.size(28.dp))
                                    }
                                    Label(s.toneName(tone),12,on,s.text,align=TextAlign.Center)
                                }
                            }
                            repeat(count-row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            SheetRule()
            Label(s("Warna kartu transaksi, panel, dan kolom isian mengikuti pilihan ini.",
                "Transaction cards, sheets, and fields share this palette."),12,color=s.muted,
                modifier=Modifier.padding(horizontal=14.dp,vertical=10.dp))
        }
    }
}

// Only values controlled by Appearance. Never roll back account or payment defaults.
internal data class DisplayChoices(
    val dark:Boolean?, val accent:InterfaceAccent, val surface:SurfaceTone,
    val navigation:NavigationStyle, val corners:SheetCorners, val swipe:Boolean,
    val tint:Boolean, val leather:SurfaceTone
) {
    fun applyTo(session:Session)=session.copy(dark=dark,general=session.general.copy(
        accent=accent,surfaceTone=surface,navigationStyle=navigation,sheetCorners=corners,
        swipeTabs=swipe,insightTint=tint,leather=leather))
}
internal fun Session.displayChoices()=with(general){
    DisplayChoices(dark,accent,surfaceTone,navigationStyle,sheetCorners,swipeTabs,insightTint,leather)
}

@Composable
internal fun DisplayPreferences(session: Session, book: Ledger, model: LabModel) {
    val s = style
    fun change(block: Session.() -> Session) {
        model.update { if (panel == session.panel && ledger === book) block() else this }
    }
    // Show the actual journal card against this sheet, not another sheet inset.
    val preview=session.panel==Panel.Appearance
    CompositionLocalProvider(LocalSheetContent provides (!preview && LocalSheetContent.current)) {
        Card {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                if(preview) Badge(LajurGlyph.Banknote,s.blue)
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                    val caption=if(preview)s("Contoh kartu","Card preview") else s("Contoh tampilan","Preview")
                    Label(caption+" · "+s.day(book.asOf),13,true,s.muted)
                    FittedRollingMoney(1250000L,24,s.blue,Modifier.testTag("display-example"))
                }
            }
        }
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
    val current=session.displayChoices()
    val initial=rememberReading("appearance.initial",book){ mutableStateOf(current) }.value
    Label(s("Pilihan langsung berlaku. Untuk membatalkan, kembalikan tampilan sebelum keluar.",
        "Changes apply immediately. Restore your previous look before leaving to undo them."),13,color=s.muted)
    Action(s("Kembalikan tampilan sebelumnya","Undo appearance changes"),
        Modifier.fillMaxWidth().testTag("appearance-undo"),enabled=current!=initial){
        change { initial.applyTo(this) }
    }
    ChoiceGroup(s("Tema", "Theme")) {
        PreferenceOption(s("Ikuti sistem", "System"), "theme-system", session.dark == null) { change { copy(dark = null) } }
        SheetRule()
        PreferenceOption(s("Terang", "Light"), "theme-light", session.dark == false) { change { copy(dark = false) } }
        SheetRule()
        PreferenceOption(s("Gelap", "Dark"), "theme-dark", session.dark == true) { change { copy(dark = true) } }
    }
    MotionProfilePicker()
    val navigation=session.general.navigationStyle
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        Label(s("Bilah navigasi","Navigation bar"),16,true,modifier=Modifier.semantics { heading() })
        JournalSegments(NavigationStyle.entries,navigation,"navigation-",label={
            when(it) {
                NavigationStyle.Clear -> s("Kaca","Glass")
                NavigationStyle.Water -> s("Air","Water")
            }
        }) { next ->
            if (next!=navigation) change { copy(general=general.copy(navigationStyle=next)) }
        }
        NavigationPreview(navigation)
        val hint=when {
            LocalFlatControls.current || LocalGlassSource.current==null ->
                s("Tampil solid di mode ini. Pilihan tetap tersimpan.","Solid in this mode. Your choice is saved.")
            navigation==NavigationStyle.Water && LocalReducedMotion.current ->
                s("Air tanpa gerakan tambahan.","Water without extra motion.")
            navigation==NavigationStyle.Clear ->
                s("Kaca transparan dengan sedikit buram.","Clear glass with a soft blur.")
            else -> s("Gelombang dan gelembung saat disentuh.","Waves and bubbles on touch.")
        }
        Label(hint,13,color=s.muted,modifier=Modifier.testTag("navigation-hint"))
    }
    SurfacePicker { tone ->
        change { copy(general=general.copy(surfaceTone=tone)) }
    }
    Card {
        Label(s("Dasbor","Dashboard"),16,true)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
            Column(Modifier.weight(1f)){
                Label(s("Latar berwarna","Tinted backgrounds"),15,true)
                Label(s("Pengeluaran dan Tagihan rutin","Spending and recurring bills"),13,color=s.muted)
            }
            SmallToggle(session.general.insightTint,true,"display-insight-tint",s("Latar berwarna untuk Pengeluaran dan Tagihan rutin","Tint spending and recurring bill cards")){
                change{copy(general=general.copy(insightTint=!general.insightTint))}
            }
        }
        Hairline()
        val tone=session.general.leather
        Label(s("Warna dompet","Wallet color")+" · "+s.toneName(tone),15,true)
        Label(s("Warna kulit berubah. Tekstur dompet tetap sama.","Only the color changes. The leather texture stays the same."),13,color=s.muted)
        Box(Modifier.fillMaxWidth().height(92.dp).testTag("leather-preview"),contentAlignment=Alignment.Center){
            PocketLeather(Modifier.matchParentSize(),tone)
            Label(s("Saldo rekening","Account balance"),15,true,Color.White)
        }
        val colors=listOf(SurfaceTone.Classic,SurfaceTone.Ink,SurfaceTone.Carbon,SurfaceTone.Graphite,SurfaceTone.Slate)
        ChoiceSegments(colors.map{s.toneName(it)},colors.indexOf(tone),{"leather-"+colors[it].name}){ i->
            if(colors[i]!=tone)change{copy(general=general.copy(leather=colors[i]))}
        }
    }
    val corners = session.general.sheetCorners
    Column(Modifier.fillMaxWidth(), verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        Label(s("Sudut pop-up dan ringkasan akun", "Sheet and account summary corners"),16,true,modifier=Modifier.semantics { heading() })
        JournalSegments(SheetCorners.entries,corners,"corners-",shortLabels=true,label={
            when (it) {
                SheetCorners.Classic -> s("Klasik","Classic")
                SheetCorners.Soft -> s("Lembut","Soft")
                SheetCorners.Round -> s("Bulat","Round")
            }
        }) { next ->
            if (next != corners) change { copy(general=general.copy(sheetCorners=next)) }
        }
        // A scaled section of the actual sheet and its nested surface. No second live lens.
        val outer = corners.radius.dp * .75f
        val inset = LajurSpacing.item
        Box(Modifier.fillMaxWidth().testTag("corners-preview")
            .background(s.sheetCard,RoundedCornerShape(outer)).padding(inset)) {
            Row(Modifier.fillMaxWidth().background(s.field,RoundedCornerShape(outer-inset))
                .padding(horizontal=16.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
                Label(s("Contoh pop-up","Sheet preview"),14,true,modifier=Modifier.weight(1f))
                Label("${corners.radius} dp",13,color=s.muted)
            }
        }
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
        Row(Modifier.fillMaxWidth().padding(LajurSpacing.inset), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                Label(swipe, 15, true)
                Label(s("Tombol di bawah tetap bisa dipakai.", "The bottom bar is always available."), 13, color = s.muted)
            }
            SmallToggle(session.general.swipeTabs, true, "appearance-swipe", swipe) {
                change { copy(general = general.copy(swipeTabs = !general.swipeTabs)) }
            }
        }
    }
}
