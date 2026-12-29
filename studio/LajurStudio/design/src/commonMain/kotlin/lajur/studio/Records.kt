package lajur.studio

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt
import lajur.kit.*

internal fun categoryName(icon:Symbol)=when(icon){
    Symbol.Home->"Hunian";Symbol.Cup->"Makan";Symbol.Train->"Transportasi";Symbol.Bag->"Belanja"
    Symbol.Work->"Pendapatan";else->"Lainnya"
}

internal fun sampleHistory()=buildList {
    val totals=listOf(1900000L,2100000L,2450000L,3100000L,2760000L,3750000L)
    for((i,total) in totals.withIndex()){
        val food=total/4
        add(Entry("Gaji bulanan","2 "+months[i],5000000L,1,Symbol.Work,i,2))
        add(Entry("Makan siang","1 "+months[i],-food,1,Symbol.Cup,i,1))
        add(Entry("Isi kartu KRL","1 "+months[i],-110000,1,Symbol.Train,i,1))
        add(Entry("Belanja mingguan","1 "+months[i],-300000,2,Symbol.Bag,i,1))
        add(Entry("Biaya rumah","1 "+months[i],-total+food+410000,2,Symbol.Home,i,1))
    }
}

@Composable internal fun AccentPicker(s:DashboardState) {
    StudioText("Aksen  ·  "+s.accent.label,TypeRole.Name)
    for(row in Accent.entries.chunked(6))Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        for(tone in row) Box(Modifier.weight(1f).height(48.dp).clip(CircleShape)
            .semantics {contentDescription=tone.label;selected=s.accent==tone}.lajurClick{s.accent=tone},
            contentAlignment=Alignment.Center) {
            Box(Modifier.size(33.dp).background(tone.color,CircleShape),contentAlignment=Alignment.Center) {
                if(s.accent==tone)StudioIcon(Symbol.Check,Color.Black,19)
            }
        }
    }
}

@Composable internal fun Dock(s:DashboardState)=StudioDock(s.tab,s::navigate,{s.panel=Panel.Add})

@Composable internal fun InputLine(value:String,label:String,search:Boolean,update:(String)->Unit){
    Row(Modifier.fillMaxWidth().background(t.surface,RoundedCornerShape(20.dp))
        .border(1.dp,t.raised,RoundedCornerShape(20.dp)).padding(start=16.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
        if(search)StudioIcon(Symbol.Search,t.dim,18)
        BasicTextField(value,update,Modifier.weight(1f).semantics { contentDescription=label }.padding(vertical=15.dp),
            singleLine=true,textStyle=TextStyle(fontFamily=t.family,color=t.ink,fontSize=15.sp),cursorBrush=SolidColor(t.accent),
            decorationBox={inner->Box {if(value.isEmpty())StudioText(label,TypeRole.Body,color=t.dim);inner()}})
        if(value.isNotEmpty())StudioButton("Kosongkan",Symbol.Close,{update("")})
    }
}

@Composable internal fun AddedNotice(s:DashboardState) {
    Row(Modifier.fillMaxWidth().background(t.raised,RoundedCornerShape(20.dp)).padding(start=14.dp),
        verticalAlignment=Alignment.CenterVertically){
        StudioText("Transaksi tersimpan",TypeRole.Body,Modifier.weight(1f))
        Pill("Urungkan",false,{
            s.undo()
        })
        StudioButton("Tutup pesan",Symbol.Close,{s.lastAdded=null},t.raised)
    }
    Spacer(Modifier.height(10.dp))
}

@Composable internal fun EntryGroup(s:DashboardState,entries:List<Entry>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(t.radius)).background(t.surface).padding(vertical=4.dp)) {
        if(entries.isEmpty())StudioText("Belum ada transaksi",modifier=Modifier.padding(18.dp),color=t.dim)
        entries.forEachIndexed { i,e->
            if(i>0)Box(Modifier.fillMaxWidth().padding(start=69.dp,end=16.dp).height(1.dp).background(t.raised))
            val time=e.time.substringAfter(" · ",e.time)
            val account=if(e.transferTo!=null)"Transfer" else names[e.account].substringBefore(" ·")
            ActivityLine(e,s.privateMode,{s.selection=e;s.panel=Panel.Detail},description="$account · $time")
        }
    }
}

@Composable internal fun Records(s:DashboardState) {
    Options(listOf("Semua akun","BCA","Mandiri"),s.source){s.source=it}
    Spacer(Modifier.height(14.dp))
    if(s.summary) Analysis(s) else Journal(s)
}


@Composable private fun Journal(s:DashboardState){
    InputLine(s.query,"Cari transaksi atau kategori",true){s.query=it}
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Pill(periodName(s.month),false,{s.panel=Panel.Period},Symbol.More)
        Pill(filters[s.filter],s.filter!=0,{s.panel=Panel.Filter},Symbol.More)
        val category=s.category
        if(category!=null)Pill(categoryName(category),true,{s.category=null},Symbol.Close)
    }
    val visible=s.filtered()
    Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
        StudioText("${visible.size} transaksi",TypeRole.Body,Modifier.weight(1f),t.dim)
        if(!s.privateMode)StudioText("Neto  "+money(visible.sumOf{it.signed(s.source)}),TypeRole.Name)
    }
    if(visible.isEmpty()) {
        StudioCard(Modifier.fillMaxWidth()){
            Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                StudioText("Tidak ada yang cocok",TypeRole.Heading)
                StudioText("Coba periode lain atau hapus filter pencarian.",color=t.dim)
                Pill("Hapus semua filter",true,{s.source=0;s.month=6;s.resetFilters()})
            }
        }
    }
    visible.groupBy { it.day }.forEach { (day,entries)->
        Row(Modifier.fillMaxWidth().padding(vertical=10.dp)){
            StudioText(dayLabel(day,s.month),TypeRole.Note,Modifier.weight(1f),t.dim)
            if(!s.privateMode)StudioText(money(entries.sumOf{it.signed(s.source)}),TypeRole.Note,color=t.dim)
        }
        EntryGroup(s,entries)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable private fun Analysis(s:DashboardState){
    if(s.privateMode) {
        StudioText("Nominal dan grafik disembunyikan.",modifier=Modifier.padding(vertical=18.dp))
        Primary("Tampilkan analisis"){s.privateMode=false}
        return
    }
    val labels=listOf("Keluar","Masuk","Arus kas")
    StudioSegments(labels,s.metric,{s.metric=it})
    Spacer(Modifier.height(t.gap))
    val incoming=s.metric==1
    val spending=(0..6).map { i-> -s.expenses(i).sumOf{it.value} }
    val received=(0..6).map { i-> s.income(i).sumOf{it.value} }
    val values=if(incoming)received else spending
    val total=values[s.month]
    val previous=values.getOrNull(s.month-1)
    StudioCard(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(s.metric==2){
                Pill(periodName(s.month),false,{s.panel=Panel.Period},Symbol.More)
                StudioText("Arus kas bersih",TypeRole.Note,color=t.dim)
                StudioText(money(received[s.month]-spending[s.month]),TypeRole.Title)
                val peak=maxOf(received[s.month],spending[s.month],1L)
                CategoryLine("Masuk",money(received[s.month]),received[s.month].toFloat()/peak,Symbol.Down,t.positive){s.drill(null,1)}
                CategoryLine("Keluar",money(spending[s.month]),spending[s.month].toFloat()/peak,Symbol.Up,t.peach){s.drill(null)}
                StudioText("Panjang batang dibandingkan dengan nilai terbesar. Transfer antarbank dikecualikan.",TypeRole.Note,color=t.dim)
            }else{
                CapsuleChart(values,s.month,{s.month=it},periodLabel={"1–14 "+months[it]},title=if(incoming)"Pemasukan" else "Pengeluaran")
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    for(m in months.indices)StudioText(months[m].take(3),TypeRole.Small,color=if(m==s.month)t.ink else t.dim)
                }
                if(previous!=null){
                    val diff=total-previous
                    StudioText(when {diff==0L->"Sama dengan 1–14 "+months[s.month-1]
                        diff>0->"Naik "+money(diff)+" dari 1–14 "+months[s.month-1]
                        else->"Turun "+money(-diff)+" dari 1–14 "+months[s.month-1]},TypeRole.Note,
                        color=if((if(incoming)diff else -diff)>0)t.positive else t.dim)
                }
            }
        }
    }
    if(s.metric==2)return
    val categories=(if(incoming)s.income() else s.expenses()).groupBy{it.icon}
        .mapValues{(_,list)->kotlin.math.abs(list.sumOf{it.value})}.toList().sortedByDescending{it.second}
    val direction=if(incoming)1 else 2
    Row(Modifier.padding(top=12.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
        StudioText("Per kategori",TypeRole.Heading,Modifier.weight(1f))
        Pill("Buka jurnal",false,{s.drill(null,direction)},Symbol.Next)
    }
    StudioCard(Modifier.fillMaxWidth()){
        if(total==0L)StudioText("Tidak ada transaksi.",modifier=Modifier.padding(18.dp),color=t.dim)
        for((icon,n) in categories){
            val color=when(icon){
                Symbol.Cup->t.peach
                Symbol.Home->t.lavender
                Symbol.Work,Symbol.Bag->t.positive
                else->Color(0xff79b5ff)
            }
            CategoryLine(categoryName(icon),money(n),n.toFloat()/total,icon,color){s.drill(icon,direction)}
        }
    }
    if(!incoming && s.source==0 && s.month==6){
        Spacer(Modifier.height(10.dp))
        Pill("Anggaran makan",false,{s.panel=Panel.Budget},Symbol.Next)
    }
}
