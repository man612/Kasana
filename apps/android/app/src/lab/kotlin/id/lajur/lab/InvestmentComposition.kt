package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

internal fun Style.unitCount(n:Long):String = if(masked) MASKED_AMOUNT else
    String.format(if(english) Locale.US else Locale.forLanguageTag("id-ID"),"%,d",n)+invoke(" unit"," units")

private fun Style.portion(n:Long,total:Long):String {
    val value=n.toDouble()/total*100
    return when {
        value>0 && value<.1 -> invoke("<0,1%","<0.1%")
        n<total && value>99.9 -> invoke(">99,9%",">99.9%")
        else -> String.format(if(english) Locale.US else Locale.forLanguageTag("id-ID"),
            if(n==total || n==0L)"%.0f%%" else "%.1f%%",value)
    }
}

@Composable internal fun InvestmentMoney(amount:Long,size:Int){
    val s=style
    BoxWithConstraints(Modifier.fillMaxWidth()){
        if(s.masked || fitsEntryRow(listOf(s.money(amount)),14,maxWidth.value))
            FittedRollingMoney(amount,size)
        else Label(s.money(amount),16,true)
    }
}

private data class Sector(val title:String,val amount:Long,val ink:Color,val symbol:String?=null,val grouped:Boolean=false)

// The outer marks are registration ticks. Only angles encode money. The same
// angular origin and ordering are retained when a position comes into focus.
@Composable
private fun Disc(sectors:List<Sector>,focus:String?,caption:String,description:String,modifier:Modifier) {
    val s=style
    val reveal=rememberReveal(sectors to focus,Motion.ChartDuration)
    val reduced=LocalReducedMotion.current
    Box(modifier.testTag("investment-disc").clearAndSetSemantics { contentDescription=description },
        contentAlignment=Alignment.Center) {
        Spacer(Modifier.fillMaxSize().graphicsLayer {
            val t=if(reduced)1f else Motion.smooth(reveal.value)
            rotationZ=-18f*(1-t)
            scaleX=.88f+.12f*t
            scaleY=scaleX
        }.drawWithCache {
            val r=size.minDimension/2
            val c=Offset(r,r)
            val total=sectors.sumOf{it.amount}.toDouble()
            val bezel=Stroke(r*.016f)
            val track=Stroke(r*.365f)
            val tooth=Path()
            val major=Path()
            fun point(i:Int,k:Float):Offset {
                val a=i*Math.PI/60
                return c+Offset(cos(a).toFloat(),sin(a).toFloat())*(r*k)
            }
            repeat(120){i->
                val path=if(i%10==0)major else tooth
                val start=point(i,if(i%10==0).91f else .94f)
                val end=point(i,.99f)
                path.moveTo(start.x,start.y)
                path.lineTo(end.x,end.y)
            }
            val arcs=sectors.filter{it.amount>0L}.map{it to (360.0*it.amount/total).toFloat()}
            val grooves=List(6){Stroke(r*if(it==0 || it==5).016f else .009f)}
            // A pointer locates even a subpixel position without enlarging its slice.
            val pointer=focus?.let{ symbol->
                val index=arcs.indexOfFirst{it.first.symbol==symbol}
                if(index<0)null else {
                    val bearing=arcs.take(index).sumOf{it.second.toDouble()}+arcs[index].second/2-90
                    val a=Math.toRadians(bearing)
                    Offset(cos(a).toFloat(),sin(a).toFloat())*r to arcs[index].first.ink
                }
            }
            val fine=Stroke(r*.011f)
            onDrawBehind {
                drawPath(tooth,s.muted.copy(.52f),style=fine)
                drawPath(major,s.text.copy(.84f),style=bezel)
                drawCircle(s.text.copy(.16f),r*.455f,style=bezel)
                pointer?.let{(direction,ink)->
                    drawCircle(ink,r*.072f)
                    drawCircle(s.card,r*.036f)
                    drawLine(ink,c+direction*.06f,c+direction*.42f,r*.034f)
                    drawCircle(ink,r*.034f,c+direction*.94f)
                }
                var start=-90f
                arcs.forEach{(part,angle)->
                    val selected=focus==null || part.symbol==focus
                    val ink=if(selected)part.ink else part.ink.copy(.21f)
                    fun arc(radius:Float,color:Color,stroke:Stroke) {
                        val radiusPx=r*radius
                        drawArc(color,start,angle,false,c-Offset(radiusPx,radiusPx),
                            Size(radiusPx*2,radiusPx*2),style=stroke)
                    }
                    arc(.694f,ink,track)
                    grooves.forEachIndexed{i,stroke->
                        arc(.532f+i*.064f,if(i==5)s.text.copy(.34f) else s.card.copy(.38f),stroke)
                    }
                    start+=angle
                }
                // No minimum slice size or fixed gaps that erase small positions.
                if(arcs.size>1){
                    start=-90f
                    arcs.forEachIndexed{i,(_,sweep)->
                        val prior=arcs[(i+arcs.lastIndex)%arcs.size].second
                        val a=Math.toRadians(start.toDouble())
                        val axis=Offset(cos(a).toFloat(),sin(a).toFloat())*r
                        drawLine(s.card,c+axis*.49f,c+axis*.89f,r*minOf(.033f,minOf(sweep,prior)*.002f))
                        start+=sweep
                    }
                }
            }
        })
        val lines=caption.lines()
        if(caption.isNotEmpty() && LocalDensity.current.fontScale<=1.15f && fitsEntryRow(lines,14,50f))
            Column(horizontalAlignment=Alignment.CenterHorizontally){
                lines.forEach{ Label(it,14,true) }
            }
    }
}

@Composable
internal fun InvestmentFact(title:String,value:String,ink:Color=style.text,tag:String?=null) {
    ValuePair(value,if(tag==null)Modifier else Modifier.testTag(tag),ink,15){Label(title,14,color=style.muted)}
}

internal fun Style.positionInk(index:Int)=when(index){
    0->blue
    1->symbolPurple
    2->symbolGold
    else->muted
}

@Composable
internal fun InvestmentComposition(title:String,balances:List<PortfolioBalance>,focus:HoldingPosition?=null,
    overview:Boolean=false,compact:Boolean=false,showAll:(()->Unit)?=null,open:((String)->Unit)?=null) {
    val s=style
    val market=balances.sumOf{it.knownMarket}
    val cash=balances.sumOf{it.cash}
    val missing=balances.sumOf{it.missingPrices}
    val total=market+cash
    val b=balances.firstOrNull()
    val ranked=remember(b,overview,s.masked){
        if(overview || s.masked)emptyList() else b?.holdings.orEmpty().sortedByDescending{it.market}
    }
    val showDisc=!s.masked && missing==0 && total>0 && market>0 && !compact
    val sectors=remember(ranked,s,showDisc,cash,market,focus){
        if(!showDisc)emptyList() else buildList {
            if(overview)add(Sector(s("Aset","Holdings"),market,s.blue))
            else {
                val visible=if(ranked.size<=3)ranked else ranked.take(2)
                visible.forEachIndexed{i,h->add(Sector(h.symbol,requireNotNull(h.market),s.positionInk(i),h.symbol))}
                if(ranked.size>3){
                    val rest=ranked.drop(2)
                    val extra=rest.firstOrNull{it.symbol==focus?.symbol}
                    if(extra!=null)add(Sector(extra.symbol,requireNotNull(extra.market),s.green,extra.symbol))
                    val others=rest.filterNot{it==extra}
                    add(Sector(others.size.toString()+s(" aset lain"," others"),others.sumOf{requireNotNull(it.market)},s.symbolGold,grouped=true))
                }
            }
            if(cash>0)add(Sector(s("Kas","Cash"),cash,s.muted))
        }
    }
    val focusMarket=focus?.market
    val share=if(!showDisc)"" else s.portion(focusMarket?:market,total)
    Column(Modifier.fillMaxWidth().ledgerCard().portfolioWeave(s,LajurSpacing.cardRadius).padding(LajurSpacing.inset),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
        if(focus==null){
            Label(title,if(overview)15 else 18,true,if(overview)s.muted else s.text)
        }else{
            Label(focus.symbol,22,true,modifier=Modifier.testTag("holding-symbol-"+focus.symbol))
            Label(s.unitCount(focus.units)+" · "+title,14,color=s.muted,modifier=Modifier.testTag("holding-units-"+focus.symbol))
        }
        when{
            focus!=null && focusMarket==null -> Label(s("Belum ada harga manual. Harga beli hanya menentukan modal.",
                "No manual price yet. Purchase prices only determine cost."),15,true,modifier=Modifier.testTag("holding-unpriced"))
            focusMarket!=null -> InvestmentMoney(focusMarket,32)
            missing>0 -> Label(missing.toString()+s(" posisi belum dinilai"," holdings need prices"),18,true,s.symbolGold)
            else -> InvestmentMoney(total,if(compact)26 else 34)
        }
        if(showDisc){
            val subtitle=if(focus!=null) s("Porsi dari total","Share of total") else s("Porsi aset","Invested")
            val description=if(focus==null && !overview)s("Komposisi termasuk kas","Allocation including cash") else "$subtitle $share"
            @Composable fun legend(){
                if(focus!=null) {
                    Label(subtitle,13,color=s.muted)
                    Label(share,21,true)
                    Spacer(Modifier.height(LajurSpacing.related))
                    Label(s("Harga per unit","Price per unit"),13,color=s.muted)
                    InvestmentMoney(requireNotNull(focus.price),18)
                }else for(part in sectors){
                    val symbol=part.symbol
                    val action:(()->Unit)?=when{
                        symbol!=null && open!=null -> {{ open(symbol) }}
                        part.grouped -> showAll
                        else -> null
                    }
                    Column(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget)
                        .then(if(action!=null)Modifier.testTag("slice-"+(symbol?:"others")).motionClick{action()} else Modifier),
                        verticalArrangement=Arrangement.Center){
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                            Label(part.title,13,true,part.ink,Modifier.weight(1f,false))
                            if(action!=null)ChoiceChevron()
                        }
                        Label(s.money(part.amount),if(overview)17 else 15,true)
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()){
                val diameter=minOf(156.dp,maxWidth*.46f)
                val fits=fitsEntryRow(sectors.map{s.money(it.amount)},if(overview)17 else 15,(maxWidth-diameter-16.dp).value)
                val caption=when{
                    focus!=null -> ""
                    overview -> s("Aset","Assets")+"\n"+share
                    else -> ranked.size.toString()+"\n"+s("aset","assets")
                }
                if(fits && LocalDensity.current.fontScale<=1.3f){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.inset)){
                        Disc(sectors,focus?.symbol,caption,description,Modifier.size(diameter))
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(if(overview) LajurSpacing.related else 0.dp)){legend()}
                    }
                }else Column(Modifier.fillMaxWidth()){
                    Disc(sectors,focus?.symbol,caption,description,Modifier.size(128.dp).align(Alignment.CenterHorizontally))
                    legend()
                }
            }
        }
        if(focus!=null){
            if(!showDisc && focus.price!=null)InvestmentFact(s("Harga per unit","Price per unit"),s.money(focus.price))
            focus.priceDate?.let{day->
                Label(s("Harga manual · ","Manual price · ")+s.day(day)+" "+day.year,13,color=s.muted,
                    modifier=Modifier.testTag("holding-price-date"))
            }
        }else{
            if(!showDisc || !overview || cash==0L){
                if(!compact && showDisc)Hairline()
                if(!compact && (!overview || !showDisc))InvestmentFact(if(missing>0)s("Aset yang sudah dinilai","Priced holdings") else s("Nilai aset","Holdings"),s.money(market))
                if(!showDisc || cash==0L)InvestmentFact(s("Kas tersedia","Available cash"),s.money(cash))
            }
            if(overview){
                Hairline()
                InvestmentFact(s("Setoran bersih","Net deposits"),s.money(balances.sumOf{it.contributions}))
            }
            if(!compact)remember(balances){
                balances.asSequence().flatMap{it.holdings.asSequence()}.mapNotNull{it.priceDate}.minOrNull()
            }?.let{
                    Label(s("Harga manual tertua · ","Oldest manual price · ")+s.day(it)+" "+it.year,13,color=s.muted)
                }
        }
    }
}
