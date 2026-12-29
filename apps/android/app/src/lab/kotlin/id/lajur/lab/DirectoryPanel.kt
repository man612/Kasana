package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

private data class Destination(
    val tag: String, val title: String, val glyph: LajurGlyph,
    val terms: String, val scope: String? = null, val open: () -> Unit
)

private fun FeatureRoute.keywords(): String = when (this) {
    FeatureRoute.Inventory -> "inventaris inventory kendaraan motor mobil vehicle garasi garage"
    FeatureRoute.AccountList -> "saldo rekening dompet wallet"
    FeatureRoute.Subscriptions -> "langganan tagihan rutin subscription"
    FeatureRoute.ImportExport -> "csv xlsx ofx json mutasi"
    FeatureRoute.Trash -> "hapus pulihkan deleted restore"
    FeatureRoute.Planned -> "mendatang terencana jadwal upcoming"
    FeatureRoute.Security -> "autentikasi masuk sandi sesi perangkat passkey oauth login password sessions authentication devices"
    FeatureRoute.Sharing -> "izin undangan akses permissions invite"
    FeatureRoute.Household -> "keluarga anggota family members"
    FeatureRoute.Connected -> "sinkronisasi bank status integrasi offline sync consent bank"
    FeatureRoute.Ai -> "model profil aplikasi terhubung token connected apps"
    FeatureRoute.Administration -> "admin pengumuman broadcast"
    FeatureRoute.Billing -> "paket tagihan plan billing"
    FeatureRoute.Automations -> "otomasi aturan otomatis rule"
    FeatureRoute.Optimizations -> "optimasi deteksi transfer rekonsiliasi cek duplikat transaksi ganda categorization"
    FeatureRoute.Venture -> "usaha pendanaan modal bisnis deal"
    FeatureRoute.Trackers -> "pemantau batas pengeluaran spending limit"
    FeatureRoute.Goals -> "tabungan target menabung saving"
    FeatureRoute.General -> "pengaturan penyimpanan lokal settings storage mode ringan aksesibilitas lightweight accessibility"
    FeatureRoute.Loans -> "utang hutang pinjam piutang cicilan debt"
    FeatureRoute.Appearance -> "tema gelap terang warna kartu modal aksen dark light card color sheet grafit pekat arang baja klasik kulit dompet tekstur latar berwarna pengeluaran tagihan rutin dasbor wallet leather texture spending recurring bills tinted backgrounds"
    else -> ""
}

internal fun ReportKind.glyph(): LajurGlyph = when(this) {
    ReportKind.Spending -> LajurGlyph.Dial
    ReportKind.Trends -> LajurGlyph.Gauge
    ReportKind.CashFlow -> LajurGlyph.Transfer
    ReportKind.NetWorth -> LajurGlyph.Wallet
    ReportKind.Pivot -> LajurGlyph.Tiles
    ReportKind.Drivers -> LajurGlyph.Layers
    ReportKind.Contributions -> LajurGlyph.Chart
    ReportKind.InvestmentCalculator -> LajurGlyph.Loan
    ReportKind.Fire -> LajurGlyph.Target
}

internal enum class MenuScope { All, Book, Reports, Settings }

// Navigation ink has one accent per role. Account and category pigments are independent.
@Composable
private fun Style.menuTone(item: Destination): Color = when (item.tag) {
    "theme" -> symbolPurple
    "guide-open" -> green
    else -> symbolColor(item.glyph)
}

private fun destinations(s: Style, model: LabModel, beta: Boolean, scope: MenuScope): List<Pair<String,List<Destination>>> {
    val shortcuts = listOf(
        Destination("customize-dashboard",s("Atur dasbor","Customize home"),LajurGlyph.Sliders,"widget dashboard dasbor") {
            model.update { copy(panel=Panel.WidgetLayout,widgetDraft=widgets) }
        },
        Destination("theme",s("Ganti tema","Switch theme"),LajurGlyph.Spark,"tema theme gelap terang dark light") {
            model.update { copy(dark = !s.dark) }
        }
    )
    val features = FeatureFamily.entries.filter { family ->
        val book = when (family) {
            FeatureFamily.Assets, FeatureFamily.Records, FeatureFamily.Plans -> true
            FeatureFamily.Personal, FeatureFamily.Workspace -> false
        }
        when (scope) {
            MenuScope.All -> true
            MenuScope.Book -> book
            MenuScope.Settings -> !book
            MenuScope.Reports -> false
        }
    }.map { family ->
        when(family){
            FeatureFamily.Personal -> s("Setelan aplikasi","App settings")
            FeatureFamily.Workspace -> s("Pengaturan buku","Book settings")
            else -> s(family.id,family.en)
        } to FeatureRoute.entries.filter { it.family == family && (!beta ||
            it !in setOf(FeatureRoute.Ai, FeatureRoute.Administration, FeatureRoute.Connected)) }.map { route ->
            Destination("feature-"+route.name,
                if (beta && route == FeatureRoute.Billing) s("Beta gratis", "Free beta") else s.featureName(route),route.glyph(),
                "${route.id} ${route.en} ${route.keywords()}", when (route) {
                    FeatureRoute.Connected, FeatureRoute.Ai, FeatureRoute.Security, FeatureRoute.Household,
                    FeatureRoute.Sharing -> s("Simulasi lokal", "Local demo")
                    FeatureRoute.Billing, FeatureRoute.Administration -> if (beta) s("Tanpa biaya", "No charge")
                        else s("Belum terverifikasi", "Unverified")
                    else -> null
                }) { model.update {
                    if (panel != Panel.Directory) this
                    else openFeature(route).let { opened -> opened.copy(directoryReturn=opened.panel) }
                } }
        }
    }
    val reports = ReportKind.entries.map { report ->
        val aliases = when (report) {
            ReportKind.Pivot -> "pivot tabel silang rekap"
            ReportKind.Drivers -> "penggerak perubahan uang selisih"
            ReportKind.Fire -> "fire kebebasan finansial pensiun dini"
            ReportKind.Spending -> "belanja biaya uang keluar habis"
            ReportKind.CashFlow -> "uang masuk dan keluar sisa arus kas"
            else -> ""
        }
        Destination("menu-report-"+report.name,s.reportName(report),report.glyph(),
            "${report.id} ${report.en} ${report.idDetail} ${report.enDetail} $aliases",
            s.reportDescription(report)) {
            model.update { if(panel==Panel.Directory)copy(panel=Panel.Report,report=report,directoryReturn=Panel.Report) else this }
        }
    }
    val tools = listOf(
        Destination("lab",s("Desain","Design Lab"),LajurGlyph.Sliders,"laboratorium desain design lab") {
            model.update { copy(panel=Panel.Lab) }
        },
        Destination("trial",s("Simulasi saldo","Balance trial"),LajurGlyph.Wallet,"saldo simulasi balance trial") {
            model.update { copy(panel=Panel.Trial) }
        },
        Destination("settings-index-open",s("Semua pengaturan","All settings"),LajurGlyph.Gear,"preferensi preferences settings") {
            model.update { if(panel==Panel.Directory)openInternalPath("/settings") else this }
        },
        Destination("route-check",s("Uji navigasi","Test navigation"),LajurGlyph.Link,"uji navigasi internal route") {
            model.update { copy(panel=Panel.RouteCheck) }
        }
    )
    val settings = tools.filter { it.tag == "settings-index-open" }
    val lab = tools.filterNot { it.tag == "settings-index-open" }
    return buildList {
        if (scope == MenuScope.All) add("" to shortcuts)
        if (scope == MenuScope.Settings) add("" to settings)
        addAll(features.filter { it.second.isNotEmpty() })
        if (scope == MenuScope.All || scope == MenuScope.Reports) add(s("Laporan","Reports") to reports)
        if (scope == MenuScope.All) add(s("Pengaturan","Settings") to settings)
        if (!beta && (scope == MenuScope.All || scope == MenuScope.Settings))
            add(s("Laboratorium","Lab") to lab)
    }
}

// These shortcuts share the same guarded, book-scoped dispatch as the
// compatibility tests. Search terms are never interpreted as routes.
private fun nestedDestinations(s:Style,model:LabModel,book:Ledger):List<Destination> {
    fun item(tag:String,label:String,feature:FeatureRoute,path:String,terms:String,simulation:Boolean=false)=
        Destination("jump-"+tag,label,feature.glyph(),terms,if(simulation)s("Simulasi lokal","Local demo")else null){
            model.update{
                if(panel!=Panel.Directory)this else {
                    val next=openInternalPath(path,book)
                    if(next===this || next.panel==Panel.NotFound)this else next.copy(directoryReturn=next.panel)
                }
            }
        }
    return listOf(
        item("reconcile",s("Periksa transaksi ganda","Review duplicates"),FeatureRoute.Optimizations,
            "/transactions/optimizations/reconciliation","rekonsiliasi duplikat reconciliation duplicate"),
        item("transfer",s("Cari pasangan transfer","Find transfer pairs"),FeatureRoute.Optimizations,
            "/transactions/optimizations/transfers","deteksi transfer antar rekening match"),
        item("new-rule",s("Buat aturan otomatis","Create automation"),FeatureRoute.Automations,
            "/transactions/automations/new","otomasi aturan baru new rule"),
        item("payee",s("Aturan penerima","Payee settings"),FeatureRoute.Payees,
            "/settings/payees/settings","pengaturan penerima pengirim payee detection"),
        item("export",s("Atur ekspor","Configure export"),FeatureRoute.ImportExport,
            "/settings/data-management/export/configure","unduh data export transaksi"),
        item("platforms",s("Platform pendanaan","Venture platforms"),FeatureRoute.Venture,
            "/venture/platforms","platform pendanaan venture"),
        item("sessions",s("Sesi aktif","Active sessions"),FeatureRoute.Security,
            "/settings/security/sessions","perangkat masuk sesi devices sessions",true),
        item("methods",s("Metode masuk","Login methods"),FeatureRoute.Security,
            "/settings/security/login-methods","login autentikasi kunci akses",true),
        item("connected",s("Aplikasi terhubung","Connected apps"),FeatureRoute.Ai,
            "/settings/ai/connected-apps","izin aplikasi terhubung permissions",true),
        item("models",s("Profil model AI","AI profiles"),FeatureRoute.Ai,
            "/settings/ai/models","penyedia model profil",true)
    )
}

@Composable
internal fun SearchEntry(value: String, hint: String, tag: String, change: (String) -> Unit) {
    val s = style
    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
        Box(Modifier.weight(1f)) {
            TextEntry(value,hint,tag,leading={
                LajurIcon(LajurGlyph.Search,if(value.isEmpty())s.muted else s.blue,Modifier.size(18.dp))
            }) { change(it.take(100)) }
        }
        if(value.isNotEmpty()) LajurIconButton(s("Hapus pencarian","Clear search"),
            { change("") },Modifier.testTag("$tag-clear"),base=s.field) {
            LajurIcon(LajurGlyph.Clear,s.text,Modifier.size(20.dp))
        }
    }
}

@Composable
private fun DestinationTile(item: Destination, tone: Color, mod: Modifier, paired:Boolean=false) {
    val s=style
    Row(mod.heightIn(min=60.dp).testTag(item.tag).motionClick(onClick=item.open)
        .then(if (paired) Modifier.clip(RoundedCornerShape(18.dp)).background(s.sheetCard) else Modifier)
        .padding(horizontal=LajurSpacing.item,vertical=10.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(
            if (paired) LajurSpacing.related else LajurSpacing.item)) {
        Box(Modifier.componentEntrance(1,emblem=true)) { Badge(item.glyph,tone) }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
            Label(item.title, if(paired)14 else 15, true)
            item.scope?.let { Label(it, 12, color = s.muted) }
        }
        if(!paired) ChoiceChevron()
    }
}

@Composable
internal fun DirectoryPanel(model: LabModel, book: Ledger, query: String,
    list: androidx.compose.foundation.lazy.LazyListState, scopeState: MutableState<MenuScope>, change: (String) -> Unit): Unit = LajurSlot(UiPart.Page) {
    val s = style
    var guide by remember(book){mutableStateOf(false)}
    if(guide){
        StartGuide(book,model){guide=false}
        return@LajurSlot
    }
    val session by model.state.collectAsStateWithLifecycle()
    val rules=session.tagAlerts
    val noticeList by produceState<NoticeList?>(null,book,rules){
        value=withContext(Dispatchers.Default){book.notices(rules)}
    }
    // Observe asynchronous results only where the badge or inbox is drawn.
    fun notices() = noticeList?.takeIf { it.source === book && it.rules == rules }
    val marks=remember(session.noticeMarks){session.noticeMarks.associateBy{it.id}}
    var inbox by remember(book){mutableStateOf(false)}
    val opened = if (inbox) notices() else null
    if (opened != null) {
        NoticePanel(model,opened,marks){inbox=false}
        return@LajurSlot
    }
    // Browsing the menu needs no account aliases or category paths.
    val searching = query.trim().length >= 2
    val index = if (searching) remember(book) { book.directoryIndex() } else emptyList()
    val results = remember(index, query) {
        val term = query.trim()
        val tokens = term.split(' ').filter { it.isNotBlank() }
        if (term.length < 2) emptyList() else index.filter { it.matches(tokens) }
            .sortedBy { if (it.title.startsWith(term, true)) 0 else 1 }
    }
    var scope by scopeState
    // Search must still find every authorized destination across all groups.
    val visibleScope = if (query.isBlank()) scope else MenuScope.All
    val catalog = remember(s,model,session.freeBeta,visibleScope) {
        destinations(s,model,session.freeBeta,visibleScope)
    }
    val nested=if (searching) remember(s,model,book,session.freeBeta) {
        nestedDestinations(s,model,book).filterNot { session.freeBeta && it.tag in setOf("jump-connected","jump-models") }
    } else emptyList()
    val groups = remember(query,catalog,nested) {
        val tokens = query.trim().split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return@remember catalog
        val sections=if(!searching)catalog else listOf(s("Pintasan","Shortcuts") to nested)+catalog
        sections.mapNotNull { (group, rows) ->
            val hits = rows.filter { row ->
                val terms = "$group ${row.title} ${row.terms}"
                tokens.all { terms.contains(it,ignoreCase=true) }
            }
            if (hits.isEmpty()) null else group to hits
        }
    }
    val focus=androidx.compose.ui.platform.LocalFocusManager.current
    androidx.activity.compose.BackHandler(query.isNotBlank()) {
        focus.clearFocus()
        list.requestScrollToItem(0)
        change("")
    }
    val hint=if(LocalDensity.current.fontScale>1.2f)s("Cari","Search") else s("Cari menu atau nama","Search menus or names")
    SearchEntry(query,hint,"menu-search") {
        list.requestScrollToItem(0)
        change(it)
    }
    if (query.isBlank()) JournalSegments(MenuScope.entries,scope,"menu-scope-",shortLabels=true,label={
        when (it) {
            MenuScope.All -> s("Semua","All")
            MenuScope.Book -> s("Keuangan","Book")
            MenuScope.Reports -> s("Laporan","Reports")
            MenuScope.Settings -> s("Setelan","Settings")
        }
    }) { next ->
        list.requestScrollToItem(0)
        scope = next
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Keep long results, permission labels and large type in reading order.
        val grid = query.isBlank() && maxWidth >= 320.dp && LocalDensity.current.fontScale <= 1.08f
        val reveal = LocalReveal.current
        LazyColumn(Modifier.fillMaxSize().softEdges(list,style.canvas).testTag("menu-list"),state=list,
            contentPadding=PaddingValues(bottom=LajurSpacing.inset)) {
            item("status") {
                val count=groups.sumOf { it.second.size } + results.size
                if (count == 0) EmptyPanel(LajurGlyph.Tiles, s("Menu tidak ditemukan","No matching menu"),
                    s("Coba nama rekening, laporan, atau menu lain.","Try another account, report or menu name."),
                    Modifier.testTag("menu-count").semantics { liveRegion = LiveRegionMode.Polite }) {
                    Action(s("Hapus pencarian","Clear search"), Modifier.fillMaxWidth().testTag("menu-clear-empty")) { change("") }
                } else Label(if (query.isBlank()) if(session.startedEmpty) s("Buku di perangkat · offline","On-device book · offline") else s("Buku contoh · tanpa internet","Sample book · offline")
                    else s("$count hasil di semua bagian","$count results across all sections"),12,color=s.muted,
                    modifier=Modifier.padding(vertical=LajurSpacing.related).testTag("menu-count").semantics { liveRegion=LiveRegionMode.Polite })
            }
            if (query.isBlank() && scope == MenuScope.All) item("shortcuts") {
                val current = notices()
                val unread = current?.items?.count { current.status(it,marks)==NoticeState.Unread }
                val notice = s("Notifikasi","Notifications") + when (unread) {
                    null -> "…"
                    0 -> ""
                    else -> " · $unread"
                }
                val actions = listOf(
                    Destination("notices-open",notice,LajurGlyph.Bell,"") { inbox=true },
                    Destination("guide-open",s("Panduan","Guide"),LajurGlyph.List,"") { guide=true }
                ) + catalog.first().second
                val across = if (maxWidth >= 310.dp * LocalDensity.current.fontScale) 4 else 2
                Column(Modifier.fillMaxWidth().padding(vertical=LajurSpacing.caption)) {
                    actions.chunked(across).forEachIndexed { line,row ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            row.forEachIndexed { column,action ->
                                val enabled = action.tag != "notices-open" || current != null
                                Column(Modifier.weight(1f).fillMaxHeight().reform(reveal,line*across+column).testTag(action.tag)
                                    .motionClick(enabled=enabled,onClick=action.open).padding(vertical=6.dp,horizontal=2.dp),
                                    horizontalAlignment=Alignment.CenterHorizontally,
                                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
                                    val tone=s.menuTone(action)
                                    Box(Modifier.size(42.dp).background(tone.copy(if(s.dark) .15f else .10f),
                                        androidx.compose.foundation.shape.CircleShape),
                                        contentAlignment = Alignment.Center) {
                                        LajurIcon(action.glyph, tone, Modifier.size(22.dp))
                                    }
                                    val label = when (action.tag) {
                                        "theme" -> if(s.dark)s("Tema terang","Light theme") else s("Tema gelap","Dark theme")
                                        "customize-dashboard" -> s("Atur dasbor","Widgets")
                                        else -> action.title
                                    }
                                    Label(label,12,true,align=TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
            groups.forEachIndexed { index, (title,items) ->
                if (query.isBlank() && scope==MenuScope.All && title.isEmpty()) return@forEachIndexed
                if (title.isNotEmpty()) item("section-$title","heading") {
                    Row(Modifier.fillMaxWidth().reform(reveal,index*2)
                        .padding(start=4.dp,top=18.dp,bottom=9.dp,end=4.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(9))) {
                        Label(title,18,true,modifier=Modifier.weight(1f).semantics { heading() })
                        if(query.isBlank()) Label(items.size.toString(),13,true,s.muted,
                            Modifier.background(s.sheetCard,RoundedCornerShape(9.dp))
                                .padding(horizontal=7.dp,vertical=3.dp).clearAndSetSemantics {})
                    }
                }
                val paired=grid && items.size>1 && items.none { it.scope!=null }
                val pairs=items.chunked(if(paired) 2 else 1)
                pairs.forEachIndexed { line,pair ->
                    item(pair.joinToString { it.tag },"pair") {
                        val top=if(line==0) LajurSpacing.groupRadius else 0.dp
                        val bottom=if(line==pairs.lastIndex) LajurSpacing.groupRadius else 0.dp
                        Column(Modifier.fillMaxWidth()
                            .then(if (reveal!=null) Modifier.revealAt(reveal,index,7f,.78f,12f) else Modifier)
                            .then(if(paired) Modifier.padding(top=if(line>0)8.dp else 0.dp)
                                else Modifier.clip(RoundedCornerShape(top,top,bottom,bottom)).background(s.sheetCard))) {
                            if (!paired && line>0) Box(Modifier.padding(start=60.dp,end=LajurSpacing.item)) { Hairline() }
                            // Only siblings need a shared height. Avoid an intrinsic text
                            // measurement for every single-column destination.
                            if (pair.size == 1) {
                                val item = pair.first()
                                CompositionLocalProvider(LocalBeat provides (index*2+line).coerceAtMost(10)) {
                                    DestinationTile(item,s.menuTone(item),Modifier.fillMaxWidth(),paired=paired)
                                }
                            } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                                pair.forEachIndexed { slot,item ->
                                    CompositionLocalProvider(LocalBeat provides (index*2+line+slot).coerceAtMost(10)) {
                                        DestinationTile(item,s.menuTone(item),Modifier.weight(1f).fillMaxHeight(),paired=true)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (results.isNotEmpty()) item("local-names", "heading") {
                Label(s("Di buku ini", "In this book"), 14, true, modifier = Modifier.padding(top = 6.dp).semantics { heading() })
            }
            items(results.size, key = { "hit-" + results[it].key }, contentType = { "record" }) { i ->
                val hit = results[i]
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).testTag("hit-" + hit.key)
                    .motionClick { model.update { openDirectoryHit(book, hit) } }
                    .background(s.field, RoundedCornerShape(16.dp)).padding(LajurSpacing.item),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.control)) {
                    val account = if (hit.route == FeatureRoute.AccountList) book.accounts.firstOrNull { it.id == hit.id } else null
                    if (account != null) AccountMark(account, 32.dp)
                    else LajurIcon(hit.route.glyph(), s.blue)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LajurSpacing.compact)) {
                        Label(hit.title, 13, true)
                        Label(s.featureName(hit.route), 12, color = s.muted)
                    }
                    ChoiceChevron()
                }
            }
        }
    }
}
