package lajur.studio

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import lajur.kit.*
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.*

enum class Panel { Period, Wallet, Look, Goal, Filter, Detail, Add, Bills, Budget }
internal val months=listOf("Januari","Februari","Maret","April","Mei","Juni","Juli")
internal fun periodName(i:Int)=months[i]+" 2026"
internal val names=listOf("Total saldo","BCA · Harian","Mandiri · Tabungan")
internal val filters=listOf("Semua","Masuk","Keluar","Transfer")

/** Synthetic Studio session only. Product values and validation live in the host. */
@Stable class DashboardState {
    var layout by mutableStateOf(ArrangementStyle.Fan)
    var figures by mutableStateOf(Figures.Display)
    var bank by mutableIntStateOf(0)
    val variants=mutableStateListOf(2,3)
    var palette by mutableStateOf(Palette.Ink)
    var accent by mutableStateOf(Accent.Snow)
    var motionStyle by mutableStateOf(MotionStyle.Smooth)
    var tab by mutableStateOf(Destination.Home)
        private set
    val journal get()=tab==Destination.Journal
    val summary get()=tab==Destination.Analysis
    var query by mutableStateOf("")
    var category by mutableStateOf<Symbol?>(null)
    var source by mutableIntStateOf(0)
    var metric by mutableIntStateOf(0)
    var fromAnalysis by mutableStateOf(false)
        private set
    private var originMonth=6
    private var originSource=0
    var lastAdded by mutableStateOf<Entry?>(null)
    val history=sampleHistory()
    var month by mutableIntStateOf(6)
    var art by mutableStateOf(Art.Mix)
    var panel by mutableStateOf<Panel?>(null)
    var privateMode by mutableStateOf(false)
    var light by mutableStateOf(false)
    var compact by mutableStateOf(false)
    var systemFont by mutableStateOf(false)
    var depth by mutableStateOf(true)
    var round by mutableStateOf(true)
    var filter by mutableIntStateOf(0)
    var page by mutableIntStateOf(0)
    var selection by mutableStateOf<Entry?>(null)
    var saved by mutableLongStateOf(3750000L)
    val entries=mutableStateListOf(
        Entry("Kopi sore","Hari ini · 15.12",-35000,1,Symbol.Cup,payment="QRIS"),
        Entry("Ramen","Hari ini · 12.34",-115000,2,Symbol.Cup),
        Entry("Isi kartu KRL","Hari ini · 08.00",-400000,1,Symbol.Train),
        Entry("Belanja bulanan","Kemarin · 18.45",-200000,1,Symbol.Bag,day=13),
        Entry("Sewa apartemen","12 Juli · 07.15",-1850000,2,Symbol.Home,day=12),
        Entry("Pasar pagi","8 Juli · 07.30",-335000,1,Symbol.Cup,day=8),
        Entry("Katering","4 Juli · 09.00",-500000,2,Symbol.Cup,day=4),
        Entry("Gaji bulanan","2 Juli · 08.00",5000000,1,Symbol.Work,day=2)
    )
    fun period(w:Int=month)=if(w==6) activity(source) else history.filter{it.month==w && it.belongsTo(source)}
    fun expenses(w:Int=month)=period(w).filter{it.transferTo==null && it.value<0}
    fun income(w:Int=month)=period(w).filter{it.transferTo==null && it.value>0}
    fun filtered()=period().filter { entry->
        val matches=when(filter){
            1->entry.transferTo==null && entry.value>0
            2->entry.transferTo==null && entry.value<0
            3->entry.transferTo!=null
            else->true
        }
        matches && (category==null || category==entry.icon) &&
            listOf(entry.title,categoryName(entry.icon),names[entry.account],entry.transferTo?.let{names[it]}.orEmpty())
                .any{it.contains(query.trim(),true)}
    }
    fun resetFilters(){filter=0;category=null;query=""}
    fun drill(kind:Symbol?,direction:Int=2) {
        originMonth=month
        originSource=source
        resetFilters()
        category=kind
        filter=direction
        fromAnalysis=true
        tab=Destination.Journal
    }
    fun navigate(next:Destination){
        if(next==tab)return
        if(tab==Destination.Accounts){source=page;month=6}
        if(next==Destination.Home || tab==Destination.Home){source=0;month=6}
        resetFilters()
        tab=next
        fromAnalysis=false
    }
    fun back(){
        if(panel!=null){panel=null;return}
        if(journal && fromAnalysis){
            navigate(Destination.Analysis)
            month=originMonth
            source=originSource
        }else navigate(Destination.Home)
    }
    fun activity(account:Int)=entries.filter{it.belongsTo(account)}
    fun total(account:Int)=entries.sumOf { it.signed(account) }+when(account){1->4220000L;2->6645000L;else->10865000L}
    fun add(value:Long,account:Int,note:String="",kind:Symbol=Symbol.Wallet,yesterday:Boolean=false,
            transferTo:Int?=null,payment:String="") {
        require(account in 1..2 && value in -999999999..999999999 && value!=0L)
        require(transferTo==null || (transferTo in 1..2 && transferTo!=account && value<0))
        val e=Entry(note.ifBlank{if(transferTo!=null)"Transfer" else categoryName(kind)},
            if(yesterday)"Kemarin" else "Baru saja",value,account,kind,day=if(yesterday)13 else 14,
            transferTo=transferTo,payment=payment)
        val index=entries.indexOfFirst{it.day<=e.day}
        entries.add(if(index<0)entries.size else index,e)
        lastAdded=e
        month=6
        if(source!=0)source=account
        resetFilters()
        panel=null
    }
    fun undo(){
        val i=entries.indexOfFirst{it===lastAdded}
        if(i>=0)entries.removeAt(i)
        lastAdded=null
    }
}

@Composable fun StudioDashboard(state:DashboardState, jakarta:FontFamily, toy:Painter, sketch:Painter, travelArt:Painter, reduced:Boolean=false, catalog:List<List<BankCard>> = emptyList(),blurAvailable:Boolean=false) {
    require(catalog.isEmpty() || (catalog.size==2 && catalog.all{it.isNotEmpty()}))
    val scope=rememberCoroutineScope()
    val base=t
    val darkTokens=base.copy(palette=state.palette,accent=state.accent.color,blurAvailable=blurAvailable,
        family=if(state.systemFont)FontFamily.SansSerif else jakarta,
        radius=if(state.round)base.radius else 16.dp,compact=state.compact,row=if(state.compact)60.dp else base.row)
    val theme=if(state.light)darkTokens.lightVariant() else darkTokens
    val pager=rememberPagerState(initialPage=state.page){3}
    val homeScroll=rememberScrollState()
    val accountScroll=rememberScrollState()
    val journalScroll=rememberScrollState()
    val analysisScroll=rememberScrollState()
    val scroll=when(state.tab){
        Destination.Home->homeScroll
        Destination.Accounts->accountScroll
        Destination.Journal->journalScroll
        Destination.Analysis->analysisScroll
    }
    LaunchedEffect(state.query,state.category,state.source,state.month,state.filter,state.lastAdded){
        if(state.journal)journalScroll.scrollTo(0)
        if(state.lastAdded!=null)scroll.scrollTo(0)
    }
    LaunchedEffect(pager.settledPage){state.page=pager.settledPage}

    LaunchedEffect(state.tab){
        if(state.tab==Destination.Accounts)accountScroll.scrollTo(0)
    }
    val at=pager.settledPage
    val secret=state.privateMode
    val profile=state.motionStyle.spec
    val limited=reduced || LocalLajur.current.reduced || profile.reduced
    val parallax=!limited && state.depth
    CompositionLocalProvider(LocalStudio provides theme) {
        LajurMotion(profile.copy(reduced=limited)) {
            Box(Modifier.fillMaxSize().background(t.canvas),contentAlignment=Alignment.TopCenter) {
                val travel={if(parallax) kotlin.math.sin((pager.currentPage+pager.currentPageOffsetFraction)*3.1415927f) else 0f}
                if(state.tab==Destination.Accounts && !state.light) LightField(travel,Modifier.widthIn(max=580.dp).fillMaxWidth().height(419.dp))
                val behind=if(state.panel!=null) Modifier.clearAndSetSemantics{} else Modifier
                Column(behind.widthIn(max=530.dp).fillMaxSize().padding(bottom=79.dp).verticalScroll(scroll)
                    .padding(horizontal=t.inset).padding(top=10.dp,bottom=18.dp)) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                        if(state.journal && state.fromAnalysis)StudioButton("Kembali ke analisis",Symbol.Back,state::back)
                        else if(state.tab==Destination.Home) StudioIcon(Symbol.Brand,t.accent,28)
                        StudioText(if(state.tab==Destination.Home)"Lajur." else state.tab.label,TypeRole.Brand,Modifier.weight(1f))
                        StudioButton(if(secret)"Tampilkan nominal" else "Sembunyikan nominal",if(secret)Symbol.Closed else Symbol.Eye,{state.privateMode=!secret})
                        StudioButton("Atur tampilan",Symbol.Tune,{state.panel=Panel.Look})
                    }
                    Spacer(Modifier.height(14.dp))
                    if(state.lastAdded!=null) AddedNotice(state)
                    if(state.tab==Destination.Home){
                        Overview(state)
                        return@Column
                    }
                    if(state.summary || state.journal) {
                        Records(state)
                        return@Column
                    }
                    val colors=listOf(t.accent,t.lavender,t.peach)
                    val cards=names.mapIndexed { i,label ->
                        val items=state.activity(i)
                        Balance(label,money(state.total(i)),money(items.filter{it.transferTo==null}.sumOf{it.value.coerceAtLeast(0L)}),
                            money(-items.filter{it.transferTo==null}.sumOf{it.value.coerceAtMost(0L)}),colors[i])
                    }
                    if(catalog.isEmpty()) BalanceDeck(cards,pager,secret,parallax)
                    else CompositionLocalProvider(LocalStudio provides darkTokens){WalletDeck(cards,catalog.mapIndexed { i,bank->bank[state.variants[i].coerceIn(bank.indices)] },
                        pager,secret,parallax,state.layout,state.figures,{bank->
                            state.bank=bank
                            state.panel=Panel.Wallet
                        },showCards=!state.summary)}
                    val all=state.activity(at)
                    Column {
                        Spacer(Modifier.height(9.dp))
                        GoalCard("Dana liburan",if(secret)"Disembunyikan" else money(state.saved)+" terkumpul",
                            if(secret)null else state.saved/5000000f,{state.panel=Panel.Goal},
                            artwork=if(state.art==Art.Off)null else { mod->
                                val range=with(LocalDensity.current){300.dp.toPx()}
                                val shift={
                                    if(parallax) kotlin.math.sin(pager.currentPageOffsetFraction * 6.283185f)*.68f -
                                        minOf(.65f,scroll.value/range) else 0f
                                }
                                val covered=state.panel==Panel.Goal
                                val opacity by animateFloatAsState(if(covered)0f else 1f,LocalLajur.current.timed(Tempo.Fast),label="Ilustrasi")
                                MovingArt(state.art,toy,sketch,travelArt,shift,mod.graphicsLayer{ alpha=opacity },if(secret)null else state.saved/5000000f)
                            })
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        StudioText("Terbaru",TypeRole.Title,Modifier.weight(1f))
                        Pill("Buka jurnal",false,{state.navigate(Destination.Journal)},Symbol.Next)
                    }
                    Spacer(Modifier.height(8.dp))
                    EntryGroup(state,all.take(4))
                    StudioText("Lajur Studio  ·  Data contoh",TypeRole.Small,Modifier.align(Alignment.CenterHorizontally).padding(18.dp),t.dim)
                }
                Box(behind.align(Alignment.BottomCenter).widthIn(max=530.dp).fillMaxWidth().background(t.canvas)
                    .height(79.dp),contentAlignment=Alignment.Center) { Dock(state) }
                StudioPanels(state,toy,sketch,travelArt,catalog) { page->
                    state.panel=null
                    scope.launch { if(limited)pager.scrollToPage(page) else pager.animateScrollToPage(page) }
                }
            }
        }
    }
}

@Composable private fun ReceiptArt(){
    val tone=Color(0xffedb466)
    Canvas(Modifier.size(54.dp)){
        scale(size.width/54f,size.height/54f,Offset.Zero){
            rotate(-9f,Offset(29f,27f)){
                val bill=Path().apply{
                    moveTo(7f,3f);lineTo(48f,3f);lineTo(48f,49f)
                    for(i in 1..8)lineTo(48f-5.125f*i,if(i%2==0)49f else 44f)
                    close()
                }
                drawPath(bill,Brush.linearGradient(listOf(lerp(tone,Color.White,.5f),tone)))
                for(i in 0..2)drawLine(Color(0xff563208),Offset(15f,14f+i*9),Offset(if(i==2)29f else 40f,14f+i*9),3f,StrokeCap.Round)
                drawRect(Color.White.copy(.24f),Offset(7f,3f),Size(41f,4f))
            }
        }
    }
}

@Composable internal fun Overview(s:DashboardState){
    val change=s.entries.sumOf{it.signed(0)}
    val observations=(1..14).map{d-> BalancePoint("$d Juli",s.total(0)-s.entries.filter{it.day>d}.sumOf{it.signed(0)})}
    BalanceFolio(s.total(0),change,observations,s.privateMode,{s.navigate(Destination.Accounts)})
    Spacer(Modifier.height(t.gap))
    val outgoing=s.entries.filter{it.value<0 && it.transferTo==null}
    @Composable fun Spending(mod:Modifier){
        InsightTile("Pengeluaran",if(s.privateMode)"••••" else money(-outgoing.sumOf{it.value}),
            "${outgoing.size} transaksi",{s.navigate(Destination.Analysis);s.metric=0},mod){ReceiptArt()}
    }
    @Composable fun Bills(mod:Modifier){
        InsightTile("Tagihan",if(s.privateMode)"••••" else "Rp350.000","2 hari lagi",{s.panel=Panel.Bills},mod){
            Column(Modifier.size(54.dp).background(Color(0xffb199ed),RoundedCornerShape(14.dp)),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                StudioText("JUL",TypeRole.Small,color=Color(0xff241537))
                StudioText("16",TypeRole.Title,color=Color(0xff241537))
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()){
        if(maxWidth.value/LocalDensity.current.fontScale<335)Column(verticalArrangement=Arrangement.spacedBy(t.gap)){
            Spending(Modifier.fillMaxWidth());Bills(Modifier.fillMaxWidth())
        }else Row(horizontalArrangement=Arrangement.spacedBy(t.gap)){
            Spending(Modifier.weight(1f));Bills(Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment=Alignment.CenterVertically){
        StudioText("Transaksi terbaru",TypeRole.Heading,Modifier.weight(1f))
        Pill("Buka jurnal",false,{s.navigate(Destination.Journal)},Symbol.Next)
    }
    s.entries.take(5).groupBy{it.day}.forEach{(day,entries)->
        StudioText(dayLabel(day,6),TypeRole.Note,Modifier.padding(vertical=8.dp),t.dim)
        EntryGroup(s,entries)
    }
    StudioText("Juli 2026  ·  Data contoh",TypeRole.Small,Modifier.padding(vertical=20.dp),t.dim)
}
internal fun dayLabel(day:Int,month:Int)=when{
    month==6 && day==14->"Hari ini"
    month==6 && day==13->"Kemarin"
    else->"$day "+months[month]
}
