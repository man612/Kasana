package id.lajur.lab

import java.math.BigInteger
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

internal enum class TagCadence(val span:Int=0){
    Immediate,Daily,Weekly,Monthly(1),Quarterly(3),Yearly(12);

    fun next(today:LocalDate,day:Int):LocalDate{
        require(day in 1..31)
        if(this==Weekly)return today.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
        if(span==0)return today
        val current=YearMonth.from(today)
        val block=current.minusMonths(((today.monthValue-1)%span).toLong())
        fun at(m:YearMonth)=m.atDay(minOf(day,m.lengthOfMonth()))
        return at(block).takeUnless{it<today} ?: at(block.plusMonths(span.toLong()))
    }

    // Match the inclusive bounds in check-reminders.ts. JS Date.setMonth
    // overflows short months instead of clamping the start of the lookback.
    fun from(today:LocalDate):LocalDate=when(this){
        Immediate->today.withDayOfMonth(1)
        Daily->today.minusDays(1)
        Weekly->today.minusDays(6)
        Monthly,Quarterly,Yearly->YearMonth.from(today).minusMonths(span.toLong()).atDay(1)
            .plusDays(today.dayOfMonth.toLong()-if(this==Yearly)1L else 0L)
    }
}

@kotlinx.serialization.Serializable
internal data class TagAlert(
    val tag:String,val cadence:TagCadence,val day:Int=1,val threshold:Long?=null,
    val enabled:Boolean=true,val reviewed:Set<String> = emptySet()
){
    val valid get()=day in 1..31 && (cadence.span>0 || day==1) &&
        (threshold==null || threshold in 1..ACCOUNT_INPUT_LIMIT)
    fun sameRule(other:TagAlert)=tag==other.tag && cadence==other.cadence && day==other.day && threshold==other.threshold
}

internal data class TagEvaluation(val from:LocalDate,val next:LocalDate,val ids:Set<String>,val amount:BigInteger,
    val triggered:Boolean)

internal fun Ledger.evaluateTag(alert:TagAlert,candidates:List<Entry> = entries):TagEvaluation{
    require(alert.valid)
    val start=alert.cadence.from(asOf)
    val next=alert.cadence.next(asOf,alert.day)
    val rows=candidates.filter{!it.isPlanned && it.date in start..asOf && alert.tag in it.tagIds}
    val amount=rows.sumOf{it.signed.toBigInteger().abs()}
    val ids=rows.mapTo(mutableSetOf()){it.id}
    val hit=alert.threshold?.let{amount>it.toBigInteger()} ?: ids.any{it !in alert.reviewed}
    return TagEvaluation(start,next,ids,amount,alert.enabled && next==asOf && hit)
}

internal fun Session.setTagAlert(book:Ledger,previous:TagAlert?,replacement:TagAlert?):Session{
    val id=selectedEntityId ?: return this
    if(!sectionReady() || panel!=Panel.TagDetail || ledger!==book || book.catalog.tags.none{it.id==id})return this
    if(previous==null && replacement==null)return this
    if(previous!=null && (previous.tag!=id || tagAlerts.none{it===previous}))return this
    if(replacement!=null && (replacement.tag!=id || !replacement.valid ||
        tagAlerts.any{it!==previous && it.sameRule(replacement)}))return this
    val revised=when{
        replacement==null->tagAlerts.filterNot{it===previous}
        previous==null->tagAlerts+replacement
        else->tagAlerts.map{if(it===previous)replacement else it}
    }
    val oldKey=previous?.let{it.cadence.name+"/"+it.day+"/"+it.threshold}
    val marks=if(oldKey==null || (replacement!=null && previous?.sameRule(replacement)==true))noticeMarks
        else noticeMarks.filterNot{it.id==NoticeId(NoticeKind.Tag,id,oldKey)}
    return copy(tagAlerts=revised,noticeMarks=marks)
}
