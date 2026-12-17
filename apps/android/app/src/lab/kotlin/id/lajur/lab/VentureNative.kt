@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.net.URI

// A bounded, standalone IDR book. No implicit journal links, provider access or
// automatic waterfall claims. Carry is an explicit manual allocation.
@kotlinx.serialization.Serializable
internal data class VentureTerms(val entryBps:Int=0,val managementBps:Int=0,val carryBps:Int=2000,val hurdleBps:Int=0){
    fun validate(){require(listOf(entryBps,managementBps,carryBps,hurdleBps).all{it in 0..10000})}
    fun entry(principal:Long):Long{
        validate()
        return BigDecimal.valueOf(principal).multiply(BigDecimal.valueOf(entryBps.toLong()))
            .divide(BigDecimal.valueOf(10000),0,RoundingMode.HALF_UP).longValueExact()
    }
}
@kotlinx.serialization.Serializable
internal data class VenturePlatform(val id:String,val name:String,val website:String="",val description:String="",val terms:VentureTerms=VentureTerms())
internal enum class VentureSubtype{SingleCompany,MultiCompany}
internal enum class VentureEventKind{Initial,CapitalCall,Distribution,NavUpdate,Exit,Writedown,FeePayment,CapitalRefund}
internal enum class VentureStatus{Unfunded,Outstanding,PartialExit,FullyExited,WrittenOff}
@kotlinx.serialization.Serializable
internal data class VentureEvent(val id:String,val kind:VentureEventKind,val date:LocalDate,
    val gross:Long=0,val carry:Long=0,val nav:Long?=null,val note:String="")
@kotlinx.serialization.Serializable
internal data class VentureDeal(val id:String,val name:String,val investmentDate:LocalDate,
    val platformId:String?=null,val subtype:VentureSubtype=VentureSubtype.MultiCompany,val company:String="",
    val principal:Long=0,val entryFee:Long?=null,val terms:VentureTerms=VentureTerms(),
    val expectedExit:LocalDate?=null,val notes:String="",val events:List<VentureEvent> = emptyList()){
    val actualEntryFee get()=entryFee?:terms.entry(principal)
}
internal data class VentureMetrics(val status:VentureStatus,val capital:Long,val fees:Long,val refunds:Long,
    val distributions:Long,val carry:Long,val nav:Long?,val navDate:LocalDate?){
    val paidNet get()=ventureAdd(capital,fees)
    val pnl get()=nav?.let{ventureAdd(ventureAdd(it,distributions),-paidNet)}
    // Local simple multiples, denominator is current net paid capital + fees.
    val tvpi get()=nav?.takeIf{paidNet>0}?.let{ventureAdd(it,distributions).toDouble()/paidNet}
    val dpi get()=if(paidNet>0)distributions.toDouble()/paidNet else null
}
private const val VENTURE_LIMIT=9_000_000_000_000_000L
private fun ventureAdd(a:Long,b:Long)=Math.addExact(a,b).also{require(it in -VENTURE_LIMIT..VENTURE_LIMIT)}
private fun VentureEvent.validate(deal:VentureDeal,asOf:LocalDate){
    require(id.isNotBlank()&&date>=deal.investmentDate&&date<=asOf&&note.length<=500)
    require(gross in 0..ACCOUNT_INPUT_LIMIT&&carry in 0..gross&&(nav==null||nav in 0..ACCOUNT_INPUT_LIMIT))
    when(kind){
        VentureEventKind.Initial->require(date==deal.investmentDate&&gross==0L&&carry==0L&&nav==null)
        VentureEventKind.CapitalCall,VentureEventKind.FeePayment,VentureEventKind.CapitalRefund->require(gross>0&&carry==0L&&nav==null)
        VentureEventKind.Distribution->require(gross>0&&nav==null)
        VentureEventKind.Exit->require(gross>=0&&nav!=null)
        VentureEventKind.NavUpdate,VentureEventKind.Writedown->require(gross==0L&&carry==0L&&nav!=null)
    }
}
internal fun VentureDeal.metrics(asOf:LocalDate):VentureMetrics{
    terms.validate()
    require(id.isNotBlank()&&name.trim().length in 1..100&&company.length<=100&&notes.length<=500)
    require(principal in 1..ACCOUNT_INPUT_LIMIT&&actualEntryFee in 0..ACCOUNT_INPUT_LIMIT)
    require(investmentDate.year>=1900&&investmentDate<=asOf&&(expectedExit==null||expectedExit>=investmentDate))
    require(events.size<=1000&&events.map{it.id}.distinct().size==events.size)
    var capital=0L;var fees=0L;var refunds=0L;var distributions=0L;var carryTotal=0L
    var nav:Long?=null;var navDate:LocalDate?=null;var status=VentureStatus.Unfunded
    for(e in events.sortedBy{it.date}){
        e.validate(this,asOf)
        if(status==VentureStatus.Unfunded)require(e.kind==VentureEventKind.Initial)
        else require(e.kind!=VentureEventKind.Initial)
        require(status !in setOf(VentureStatus.FullyExited,VentureStatus.WrittenOff))
        when(e.kind){
            VentureEventKind.Initial->{capital=principal;fees=actualEntryFee;nav=principal;navDate=e.date;status=VentureStatus.Outstanding}
            VentureEventKind.CapitalCall->{capital=ventureAdd(capital,e.gross);nav=null;navDate=null}
            VentureEventKind.CapitalRefund->{require(e.gross<=capital);capital=ventureAdd(capital,-e.gross);refunds=ventureAdd(refunds,e.gross);nav=null;navDate=null}
            VentureEventKind.FeePayment->fees=ventureAdd(fees,e.gross)
            VentureEventKind.Distribution,VentureEventKind.Exit->{
                distributions=ventureAdd(distributions,e.gross-e.carry);carryTotal=ventureAdd(carryTotal,e.carry)
                nav=e.nav;navDate=if(nav==null)null else e.date
                if(e.kind==VentureEventKind.Exit)status=if(nav==0L)VentureStatus.FullyExited else VentureStatus.PartialExit
            }
            VentureEventKind.NavUpdate->{nav=e.nav;navDate=e.date}
            VentureEventKind.Writedown->{
                // Require a new lower/equal mark if a preceding mark exists.
                require(nav==null||e.nav!!<=nav);nav=e.nav;navDate=e.date
                if(nav==0L)status=VentureStatus.WrittenOff
            }
        }
    }
    val m=VentureMetrics(status,capital,fees,refunds,distributions,carryTotal,nav,navDate)
    m.paidNet;m.pnl;m.tvpi
    return m
}
internal fun Ledger.venturePlatform(id:String?)=catalog.venturePlatforms.firstOrNull{it.id==id}
internal fun Ledger.ventureDeal(id:String?)=catalog.ventureDeals.firstOrNull{it.id==id}
internal fun Ledger.saveVenturePlatform(p:VenturePlatform):Ledger{
    p.terms.validate()
    require(p.id.isNotBlank()&&p.name.trim().length in 1..100&&p.description.length<=500&&p.website.length<=200)
    if(p.website.isNotBlank()){
        val uri=URI(p.website.trim())
        require(uri.scheme in setOf("https","http")&&uri.host!=null&&uri.userInfo==null)
    }
    require(catalog.venturePlatforms.none{it.id!=p.id&&it.name.equals(p.name.trim(),true)})
    require(venturePlatform(p.id)!=null||catalog.venturePlatforms.size<100)
    val saved=p.copy(name=p.name.trim(),website=p.website.trim(),description=p.description.trim())
    val rows=if(venturePlatform(p.id)==null)catalog.venturePlatforms+saved else catalog.venturePlatforms.map{if(it.id==p.id)saved else it}
    return copy(catalog=catalog.copy(venturePlatforms=rows))
}
internal fun Ledger.deleteVenturePlatform(id:String):Ledger{
    require(venturePlatform(id)!=null&&catalog.ventureDeals.none{it.platformId==id})
    return copy(catalog=catalog.copy(venturePlatforms=catalog.venturePlatforms.filterNot{it.id==id}))
}
internal fun Ledger.saveVentureDeal(d:VentureDeal):Ledger{
    require(d.platformId==null||venturePlatform(d.platformId)!=null)
    require(catalog.ventureDeals.none{it.id!=d.id&&it.name.equals(d.name.trim(),true)})
    val old=ventureDeal(d.id)
    require(old!=null||catalog.ventureDeals.size<100)
    // Funding terms remain fixed after actual entry to prevent retroactive cash changes.
    if(old?.events?.isNotEmpty()==true)require(old.principal==d.principal&&old.actualEntryFee==d.actualEntryFee&&old.investmentDate==d.investmentDate&&old.terms==d.terms)
    d.metrics(asOf)
    val saved=d.copy(name=d.name.trim(),company=d.company.trim(),notes=d.notes.trim())
    val rows=if(old==null)catalog.ventureDeals+saved else catalog.ventureDeals.map{if(it.id==d.id)saved else it}
    return copy(catalog=catalog.copy(ventureDeals=rows))
}
internal fun Ledger.deleteVentureDeal(id:String):Ledger{
    require(ventureDeal(id)!=null)
    return copy(catalog=catalog.copy(ventureDeals=catalog.ventureDeals.filterNot{it.id==id}))
}
internal fun Ledger.addVentureEvent(id:String,event:VentureEvent):Ledger{
    val d=requireNotNull(ventureDeal(id))
    require(d.events.none{it.id==event.id})
    return saveVentureDeal(d.copy(events=d.events+event))
}
internal fun Ledger.deleteVentureEvent(id:String,eventId:String):Ledger{
    val d=requireNotNull(ventureDeal(id));require(d.events.any{it.id==eventId})
    return saveVentureDeal(d.copy(events=d.events.filterNot{it.id==eventId}))
}
