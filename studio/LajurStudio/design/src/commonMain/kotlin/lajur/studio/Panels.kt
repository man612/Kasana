package lajur.studio

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import lajur.kit.*

@Composable private fun Choice(text:String,active:Boolean,action:()->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clip(RoundedCornerShape(18.dp))
        .background(if(active)t.raised else Color.Transparent)
        .semantics { selected=active }.lajurClick(onClick=action).padding(horizontal=14.dp,vertical=10.dp),
        verticalAlignment=Alignment.CenterVertically) {
        StudioText(text,TypeRole.Name,Modifier.weight(1f))
        if(active)StudioIcon(Symbol.Check,t.accent,18)
    }
}

@Composable internal fun Options(labels:List<String>,selected:Int,modifier:Modifier=Modifier.fillMaxWidth(),choose:(Int)->Unit) {
    Row(modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i,label->Pill(label,i==selected,{choose(i)}) }
    }
}

@Composable internal fun Primary(title:String,action:()->Unit)=
    StudioAction(title,action,Modifier.fillMaxWidth())

@Composable private fun QuickEntry(s:DashboardState) {
    var digits by remember { mutableStateOf("") }
    var kind by remember { mutableIntStateOf(0) }
    var account by remember { mutableIntStateOf((when(s.tab) {
        Destination.Home->1
        Destination.Accounts->s.page
        else->s.source
    }).coerceAtLeast(1)) }
    var note by remember { mutableStateOf("") }
    var pay by remember { mutableIntStateOf(0) }
    var whenIndex by remember { mutableIntStateOf(0) }
    var expense by remember { mutableIntStateOf(0) }
    var income by remember { mutableIntStateOf(0) }
    val kinds=if(kind==1)listOf(Symbol.Work,Symbol.Wallet) else listOf(Symbol.Cup,Symbol.Train,Symbol.Bag,Symbol.Home,Symbol.Wallet)
    val methods=listOf("QRIS","Debit","Tunai")
    val value=digits.toLongOrNull()?:0
    val transfer=kind==2
    val ok=value in 1L..999999999L && !s.privateMode
    val scroller=rememberScrollState()
    Column(Modifier.widthIn(max=530.dp).fillMaxWidth().fillMaxHeight(.95f)
        .clip(RoundedCornerShape(topStart=32.dp,topEnd=32.dp)).background(t.surface)
        .pointerInput(Unit){detectTapGestures {}}.padding(horizontal=t.inset,vertical=12.dp)
        .semantics { paneTitle="Tambah transaksi" }){
        Row(verticalAlignment=Alignment.CenterVertically){
            StudioText("Tambah transaksi",TypeRole.Title,Modifier.weight(1f))
            StudioButton("Tutup",Symbol.Close,s::back,t.raised)
        }
        if(s.privateMode){
            StudioText("Buka mode privat dahulu untuk mencoba input nominal.",color=t.dim)
            Primary("Kembali",s::back)
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(scroller).padding(vertical=12.dp),
            verticalArrangement=Arrangement.spacedBy(t.gap)){
            StudioSegments(listOf("Keluar","Masuk","Transfer"),kind,{kind=it})
            val size=when{digits.length>7->26;digits.length>5->32;else->40}
            BasicTextField(digits,{if(it.length<=9 && it.all{c->c in '0'..'9'})digits=it},
                Modifier.fillMaxWidth().heightIn(min=72.dp).background(t.raised,RoundedCornerShape(t.fieldRadius)).semantics {contentDescription="Nominal rupiah"}.padding(vertical=9.dp),
                textStyle=TextStyle(color=t.ink,fontSize=size.sp,fontFamily=t.family,fontWeight=androidx.compose.ui.text.font.FontWeight.SemiBold),
                cursorBrush=SolidColor(t.accent),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
                decorationBox={inner-> Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
                    StudioText("Rp ",TypeRole.Title,color=t.dim)
                    Box(Modifier.widthIn(min=32.dp).width(IntrinsicSize.Max)){
                        if(digits.isEmpty())StudioText("0",TypeRole.Amount,color=t.dim)
                        inner()
                    }
                }})
            Options(listOf("Hari ini","Kemarin"),whenIndex,Modifier.align(Alignment.CenterHorizontally)){whenIndex=it}
            StudioText(if(transfer)"Dari" else "Rekening",TypeRole.Note,color=t.dim)
            StudioSegments(names.drop(1),account-1,{account=it+1})
            if(transfer){
                StudioText("Ke",TypeRole.Note,color=t.dim)
                StudioAction(names[3-account]+"  ·  Tukar rekening",{account=3-account},Modifier.fillMaxWidth(),emphasis=Emphasis.Secondary)
                StudioText("Saldo total tetap. Transfer tidak masuk perhitungan arus kas.",TypeRole.Note,color=t.dim)
            }else{
                StudioText("Kategori",TypeRole.Note,color=t.dim)
                Options(kinds.map{categoryName(it)},if(kind==1)income else expense){if(kind==1)income=it else expense=it}
                StudioText("Pembayaran",TypeRole.Note,color=t.dim)
                Options(methods,pay){pay=it}
            }
            InputLine(note,"Catatan (opsional)",false){note=it.take(100)}
        }
        StudioText(if(!ok)"Masukkan nominal lebih dari nol." else "Data contoh · hanya untuk sesi ini",TypeRole.Small,
            Modifier.padding(vertical=8.dp),t.dim)
        StudioAction((if(transfer)"Transfer" else "Simpan")+(if(ok)" "+money(value) else ""),{
            if(ok)s.add(if(kind==1)value else -value,account,note.trim(),
                if(transfer)Symbol.Wallet else kinds[if(kind==1)income else expense],whenIndex==1,
                transferTo=if(transfer)3-account else null,payment=if(transfer)"" else methods[pay])
        },Modifier.fillMaxWidth(),enabled=ok)
    }
}

@Composable internal fun StudioPanels(s:DashboardState,toy:Painter,sketch:Painter,travelArt:Painter,catalog:List<List<BankCard>>,select:(Int)->Unit) {
    var last by remember { mutableStateOf(s.panel ?: Panel.Look) }
    val panel=s.panel ?: last
    SideEffect { last=panel }
    val motion=LocalLajur.current
    val shown=s.panel!=null
    AnimatedVisibility(shown,enter=fadeIn(motion.timed(Tempo.Fast)),exit=fadeOut(motion.timed(Tempo.Fast))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(if(t.glass).80f else .69f))
            .pointerInput(Unit){detectTapGestures { s.back() }})
    }
    AnimatedVisibility(shown,enter=slideInVertically(motion.timed(Tempo.Layout)){it},
        exit=slideOutVertically(motion.timed(Tempo.Select)){it}) {
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.BottomCenter){
            val illustration=panel==Panel.Goal && s.art!=Art.Off
            val scroller=rememberScrollState()
            val title=when(panel){
                Panel.Look->"Tampilan";Panel.Goal->"Dana liburan";Panel.Filter->"Aktivitas"
                Panel.Period->"Periode";Panel.Wallet->"Koleksi kartu";Panel.Detail->"Rincian";Panel.Add->"Tambah transaksi"
                Panel.Bills->"Tagihan berikutnya";Panel.Budget->"Anggaran makan"
            }
            if(panel==Panel.Add){ QuickEntry(s);return@Box }
            if(panel==Panel.Wallet && catalog.isNotEmpty()) {
                Collection(s,catalog,select)
                return@Box
            }
            Box(Modifier.widthIn(max=530.dp).fillMaxWidth().verticalScroll(scroller)
                .padding(top=if(illustration)149.dp else 12.dp)){
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart=t.radius+6.dp,topEnd=t.radius+6.dp)).background(t.surface).pointerInput(Unit){detectTapGestures {}}
                    .semantics {paneTitle=title}.padding(start=22.dp,end=22.dp,top=18.dp,bottom=27.dp),
                    verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        StudioText(title,TypeRole.Title,Modifier.weight(1f))
                        StudioButton("Tutup",Symbol.Close,s::back,t.raised)
                    }
                    when(panel){
                        Panel.Period -> (6 downTo 0).forEach{w->Choice(periodName(w),w==s.month){s.month=w;s.back()}}
                        Panel.Wallet -> Unit
                        Panel.Look -> {
                            StudioSegments(listOf("Gelap","Terang"),if(s.light)1 else 0,{s.light=it==1})
                            AccentPicker(s)
                            StudioText("Tampilan dompet",TypeRole.Note,color=t.dim)
                            val finishes=listOf(Palette.Ink,Palette.Glass,Palette.Beam,Palette.Neon,Palette.Soft)
                            Options(finishes.map{it.title},finishes.indexOf(s.palette)){s.palette=finishes[it]}
                            StudioText("Gerak",TypeRole.Note,color=t.dim)
                            Options(MotionStyle.entries.map{it.label},s.motionStyle.ordinal){s.motionStyle=MotionStyle.entries[it]}
                            StudioText("Huruf",TypeRole.Note,color=t.dim)
                            Options(listOf("Plus Jakarta Sans","Sistem"),if(s.systemFont)1 else 0){s.systemFont=it==1}
                            Column {
                                Choice("Sudut ekstra bulat",s.round){s.round=!s.round}
                                Choice("Teks dan baris ringkas",s.compact){s.compact=!s.compact}
                                Choice("Paralaks saat digeser",s.depth){s.depth=!s.depth}
                            }
                            StudioText("Ilustrasi target",TypeRole.Note,color=t.dim)
                            Options(Art.entries.take(4).map{it.title},s.art.ordinal){s.art=Art.entries[it]}
                            Options(Art.entries.drop(4).map{it.title},s.art.ordinal-4){s.art=Art.entries[it+4]}
                            Primary("Selesai",s::back)
                        }
                        Panel.Goal -> {
                            if(s.privateMode)StudioText("Nilai target disembunyikan.",color=t.dim) else {
                                StudioText(money(s.saved),TypeRole.Amount)
                                StudioText("Terkumpul dari target Rp5.000.000",color=t.dim)
                                val progress=s.saved/5000000f
                                Box(Modifier.fillMaxWidth().height(13.dp).background(t.raised,CircleShape)){
                                    Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(t.lavender,CircleShape))
                                }
                                StudioText(if(progress==1f)"Target tercapai!" else "Kurang "+money(5000000L-s.saved)+" lagi.",TypeRole.Name)
                                StudioText("Simulasi target terpisah dari saldo contoh.",TypeRole.Note,color=t.dim)
                                Primary(if(progress==1f)"Ulangi simulasi" else "Simulasikan +Rp250.000"){
                                    s.saved=if(progress==1f)3750000L else s.saved+250000
                                }
                            }
                        }
                        Panel.Filter -> filters.forEachIndexed { i,text -> Choice(text,i==s.filter){s.filter=i;s.back()} }
                        Panel.Detail -> s.selection?.let { e ->
                            StudioText(e.title,TypeRole.Heading)
                            StudioText(if(s.privateMode)"••••••" else if(e.transferTo!=null)"↔ "+money(-e.value) else money(e.value),TypeRole.Amount)
                            StudioText(names[e.account]+"  ·  "+e.time)
                            StudioText(e.transferTo?.let{"Transfer ke "+names[it]} ?: (categoryName(e.icon)+if(e.payment.isBlank())"" else "  ·  "+e.payment),TypeRole.Note,color=t.dim)
                            Primary("Selesai",s::back)
                        }
                        Panel.Add -> Unit
                        Panel.Bills -> {
                            StudioText("Internet rumah",TypeRole.Heading)
                            StudioText(if(s.privateMode)"••••" else "Rp350.000",TypeRole.Amount)
                            StudioText("16 Juli 2026  ·  Jatuh tempo 2 hari lagi",color=t.dim)
                            StudioText("Tagihan contoh belum dipotong dari saldo.",TypeRole.Note,color=t.dim)
                            Primary("Tutup",s::back)
                        }
                        Panel.Budget -> {
                            val used=-s.entries.filter{it.icon==Symbol.Cup && it.value<0 && it.transferTo==null}.sumOf{it.value}
                            val remaining=1500000-used
                            StudioText(if(remaining<0)"Melebihi anggaran" else "Sisa bulan ini",TypeRole.Note,color=t.dim)
                            StudioText(if(s.privateMode)"••••" else money(kotlin.math.abs(remaining)),TypeRole.Amount)
                            if(!s.privateMode)StudioText(money(used)+" dari Rp1.500.000")
                            Primary("Lihat pengeluaran"){s.panel=null;s.drill(Symbol.Cup)}
                        }
                    }
                }
                if(illustration) CharacterArt(s.art,toy,sketch,travelArt,if(s.depth)-minOf(.6f,scroller.value/450f)else 0f,
                    Modifier.align(Alignment.TopCenter).offset(y=when(s.art) {
                        Art.Mix -> (-144).dp
                        Art.Paint -> (-149).dp
                        else -> (-115).dp
                    }).size(150.dp),if(s.privateMode)null else s.saved/5000000f)
            }
        }
    }
}

@Composable private fun Collection(s:DashboardState,catalog:List<List<BankCard>>,select:(Int)->Unit) {
    val cards=catalog[s.bank]
    val chosen=s.variants[s.bank].coerceIn(cards.indices)
    val radius=t.radius
    val shape=remember(radius){ Recess(true,radius) }
    Box(Modifier.widthIn(max=530.dp).fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(horizontal=10.dp,vertical=12.dp).padding(top=32.dp)) {
        Column(Modifier.fillMaxWidth().clip(shape).background(t.surface)
            .pointerInput(Unit){detectTapGestures {}}
            .semantics { paneTitle="Koleksi kartu" }
            .padding(start=18.dp,end=18.dp,top=44.dp,bottom=18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                StudioText("Kartu saya",TypeRole.Title,Modifier.weight(1f))
                StudioText(if(s.privateMode)"••••••" else money(s.total(s.bank+1)),TypeRole.Value,color=t.accent)
            }
            Options(listOf("BCA","Mandiri"),s.bank){s.bank=it}
            if(!s.privateMode) {
                Image(cards[chosen].face,cards[chosen].title,Modifier.fillMaxWidth().aspectRatio(1.586f).clip(RoundedCornerShape(15.dp)))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    cards.forEachIndexed { i,card->
                        val rim=RoundedCornerShape(11.dp)
                        Box(Modifier.size(74.dp,50.dp).clip(rim)
                            .then(if(i==chosen)Modifier.border(2.dp,t.accent,rim) else Modifier)
                            .semantics { selected=i==chosen; contentDescription=card.title }
                            .lajurClick { s.variants[s.bank]=i }.padding(4.dp)){
                            Image(card.face,null,Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp)))
                        }
                    }
                }
                StudioText(cards[chosen].title+"  ·  Kartu contoh",TypeRole.Small,color=t.dim)
            } else StudioText("Kartu disembunyikan dalam mode privat.",color=t.dim)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                StudioText("Susunan",TypeRole.Note,color=t.dim)
                Options(ArrangementStyle.entries.map{it.title},s.layout.ordinal,Modifier){s.layout=ArrangementStyle.entries[it]}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                StudioText("Angka",TypeRole.Note,color=t.dim)
                Options(Figures.entries.map{it.title},s.figures.ordinal,Modifier){s.figures=Figures.entries[it]}
            }
            Primary("Lihat saldo "+if(s.bank==0)"BCA" else "Mandiri"){ select(s.bank+1) }
            Box(Modifier.align(Alignment.CenterHorizontally)){
                Pill("Total saldo",false,{select(0)},Symbol.Next)
            }
        }
        Box(Modifier.align(Alignment.TopCenter).offset(y=(-27).dp)) {
            StudioButton("Tutup",Symbol.Close,s::back,t.ink,t.canvas,54)
        }
    }
}
