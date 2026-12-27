@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

internal enum class BillType(val key:String){ Subscription("subscription"),Bill("bill"),Installment("installment") }
internal enum class BillFrequency(val key:String,val weeks:Long,val months:Long,val annualCount:Int){
    Weekly("weekly",1,0,52),Biweekly("biweekly",2,0,26),Monthly("monthly",0,1,12),
    Quarterly("quarterly",0,3,4),SemiAnnual("semi_annual",0,6,2),Annual("annual",0,12,1),Daily("daily",0,0,365);
    fun after(date:LocalDate,anchor:Int?):LocalDate {
        if(this==Daily)return date.plusDays(1)
        if(weeks>0)return date.plusWeeks(weeks)
        val month=YearMonth.from(date).plusMonths(months)
        return month.atDay((anchor?:date.dayOfMonth).coerceAtMost(month.lengthOfMonth()))
    }
}
internal enum class BillPeriodStatus{Paid,Skipped}
@kotlinx.serialization.Serializable
internal data class BillPeriod(val due:LocalDate,val status:BillPeriodStatus,val transactionId:String?=null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val generated:GeneratedPayment?=null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val originalDue:LocalDate?=null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val expected:Long?=null)

@kotlinx.serialization.Serializable
internal data class GeneratedPayment(val account:String,val date:LocalDate,val signed:Long)
internal enum class BillIssue{Invalid,Missing,Schedule,Record}
internal class BillFailure(val issue:BillIssue):IllegalArgumentException(issue.name)
internal sealed interface BillChange{
    val id:String
    data class Save(override val id:String,val name:String,val expected:Long?,val type:BillType,val frequency:BillFrequency,
        val direction:Kind,val start:LocalDate,val end:LocalDate?,val due:LocalDate?,val accountId:String?,val categoryId:String?,
        val notes:String,val color:String,val maxOccurrences:Int?,val create:Boolean):BillChange
    data class Postpone(override val id:String,val due:LocalDate,val until:LocalDate):BillChange
    data class Stop(override val id:String):BillChange
    data class Toggle(override val id:String):BillChange
    data class Pay(override val id:String,val due:LocalDate,val createTransaction:Boolean,val key:String,val reviewedDuplicate:Boolean=false):BillChange
    data class Match(override val id:String,val due:LocalDate,val row:String):BillChange
    data class Unlink(override val id:String,val period:BillPeriod):BillChange
    data class Reverse(override val id:String,val period:BillPeriod):BillChange
    data class Reopen(override val id:String,val period:BillPeriod):BillChange
    data class Skip(override val id:String,val due:LocalDate):BillChange
    data class Delete(override val id:String):BillChange
}
private fun checkBill(condition:Boolean,issue:BillIssue=BillIssue.Invalid){if(!condition)throw BillFailure(issue)}
internal fun Ledger.activeBills()=bills.filter{it.active&&!it.completed}
internal fun List<Bill>.yearly(direction:Kind=Kind.Expense)=filter{it.direction==direction&&it.active&&!it.completed}
    .fold(0L){sum,b->checkedSum(sum,Math.multiplyExact(b.amount,b.frequency.annualCount.toLong()))}
internal fun List<Bill>.monthly(direction:Kind=Kind.Expense)=BigDecimal.valueOf(yearly(direction))
    .divide(BigDecimal.valueOf(12),0,RoundingMode.HALF_UP).longValueExact()
// Both skipped and paid periods consume an installment. Never rewind a
// schedule behind its recorded history or grant an extra payment by editing.
internal fun Bill.canSchedule(next: LocalDate?, limit: Int?): Boolean {
    val latest = periods.maxOfOrNull { it.due }
    if (next != null && latest != null && next <= latest) return false
    return limit == null || historicalPaid.toLong() + periods.size < limit.toLong()
}

// An exception moves just the open occurrence. All later dates keep the original cadence.
internal fun Bill.nextRegularDate()=frequency.after(requireNotNull(originalDue ?: due),anchorDay)

internal fun Bill.postponeThrough():LocalDate? {
    if(!active || completed || due==null)return null
    val next=upcomingDates(2).getOrNull(1)
    return listOfNotNull(next?.minusDays(1),end).minOrNull() ?: LocalDate.MAX
}

internal fun Ledger.changeBill(change:BillChange):Ledger{
    val old=bills.firstOrNull{it.id==change.id}
    var next=this
    var updated:Bill?=null
    when(change){
        is BillChange.Save->{
            checkBill((old==null)==change.create,BillIssue.Missing)
            checkBill(old==null || !old.stopped && !old.completed,BillIssue.Schedule)
            checkBill(change.id.isNotBlank()&&change.name.trim().length in 1..100&&change.direction!=Kind.Transfer&&
                (change.expected==null||change.expected in 1..999_999_999_999L)&&change.notes.length<=1000&&
                Regex("^#[0-9a-fA-F]{6}$").matches(change.color))
            checkBill(change.end==null||change.end>=change.start,BillIssue.Schedule)
            checkBill(change.due==null||(change.due>=change.start&&(change.end==null||change.due<=change.end)),BillIssue.Schedule)
            checkBill(change.type!=BillType.Installment||change.due!=null,BillIssue.Schedule)
            checkBill(change.maxOccurrences==null||change.type==BillType.Installment&&change.maxOccurrences in 1..9999,BillIssue.Schedule)
            checkBill(old == null || old.canSchedule(change.due, change.maxOccurrences), BillIssue.Schedule)
            checkBill(change.accountId==null||manualAccounts().any{it.id==change.accountId})
            checkBill(change.categoryId==null||categories.any{it.id==change.categoryId&&!it.protected})
            updated=Bill(change.id,change.name.trim(),change.due,change.expected,change.type,change.frequency,
                change.direction,old?.active?:true,change.start,change.end,
                if(old?.due==change.due)old?.anchorDay?:change.due?.dayOfMonth else change.due?.dayOfMonth,change.accountId,change.categoryId,
                old?.payeeId,old?.tagIds.orEmpty(),change.notes.trim(),change.color,change.maxOccurrences,
                old?.historicalPaid?:0,old?.historicalLinks?:0,old?.periods.orEmpty(),originalDue=old?.originalDue?.takeIf{
                    change.due==old.due && change.frequency==old.frequency && change.start<=it
                })
        }
        is BillChange.Postpone->{
            val b=old?:throw BillFailure(BillIssue.Missing)
            val through=b.postponeThrough()?:throw BillFailure(BillIssue.Schedule)
            val original=b.originalDue ?: change.due
            checkBill(change.due==b.due && change.until!=change.due && change.until>=original &&
                change.until<=through && (change.until>=asOf || change.until==original) &&
                b.canSchedule(change.until,b.maxOccurrences),BillIssue.Schedule)
            updated=b.copy(due=change.until,originalDue=original.takeUnless{it==change.until})
        }
        is BillChange.Stop->{
            val b=old?:throw BillFailure(BillIssue.Missing)
            checkBill(!b.completed && !b.stopped,BillIssue.Schedule)
            updated=b.copy(active=false,stopped=true)
        }
        is BillChange.Toggle->{
            val b=old?:throw BillFailure(BillIssue.Missing)
            checkBill(!b.completed && !b.stopped,BillIssue.Schedule)
            updated=b.copy(active=!b.active)
        }
        is BillChange.Unlink->{
            val b=old?:throw BillFailure(BillIssue.Missing)
            val p=change.period
            checkBill(p.transactionId!=null && p.status==BillPeriodStatus.Paid &&
                b.periods.singleOrNull{it.due==p.due}==p,BillIssue.Record)
            updated=b.copy(periods=b.periods.map{if(it==p)p.copy(transactionId=null,generated=null,expected=null)else it})
        }
        is BillChange.Reverse->{
            val p=change.period
            val reopened=changeBill(BillChange.Reopen(change.id,p))
            // Only a payment created here may affect the ledger. A historical link
            // without provenance is always treated as a user-owned transaction.
            val origin=p.generated?:return reopened
            val live=entries.singleOrNull{it.id==p.transactionId}
            val trashed=deleted.singleOrNull{!it.planned && it.entries.singleOrNull()?.id==p.transactionId}
            val row=live?:trashed?.entries?.single()?:throw BillFailure(BillIssue.Record)
            checkBill(p.status==BillPeriodStatus.Paid && row.id in appliedDrafts &&
                origin==GeneratedPayment(row.account.id,row.date,row.signed) &&
                reopened.protections.standalone(row),BillIssue.Record)
            // Publish removal and the period together. A second balance reversal
            // for a payment already in trash would corrupt the account total.
            val staged=if(live==null)reopened else reopened.trash(row.id)
            return staged.changeTrash(TrashChange(TrashAction.Purge,row.id)).reconcileTrackers()
        }
        is BillChange.Reopen->{
            val b=old?:throw BillFailure(BillIssue.Missing)
            checkBill(b.periods.lastOrNull()==change.period && change.period.due>=b.start &&
                (b.end==null || change.period.due<=b.end),BillIssue.Schedule)
            val prior=b.copy(periods=b.periods.dropLast(1),due=change.period.due,
                originalDue=change.period.originalDue,completed=false,active=b.active || b.completed)
            checkBill(prior.canSchedule(change.period.due,prior.maxOccurrences),BillIssue.Schedule)
            updated=prior
        }
        is BillChange.Match,is BillChange.Pay,is BillChange.Skip->{
            val b=old?:throw BillFailure(BillIssue.Missing)
            val due=when(change){is BillChange.Match->change.due;is BillChange.Pay->change.due;is BillChange.Skip->change.due;else->error("unreachable")}
            checkBill(b.active&&!b.completed&&b.due==due&&b.canSchedule(due,b.maxOccurrences),BillIssue.Schedule)
            var linked:String?=null
            if(change is BillChange.Match){
                checkBill(billMatches(b).any{it.id==change.row},BillIssue.Record)
                linked=change.row
            }
            if(change is BillChange.Pay&&change.createTransaction){
                checkBill(change.reviewedDuplicate || billMatches(b).isEmpty(),BillIssue.Record)
                val account=activeManual().firstOrNull{it.id==b.accountId}?:throw BillFailure(BillIssue.Record)
                val category=categories.firstOrNull{it.id==b.categoryId&&!it.protected}?:defaultCategory
                val amount=b.expectedAmount?:throw BillFailure(BillIssue.Record)
                val draft=begin(account).copy(key=change.key,kind=b.direction,digits=amount.toString(),note=b.name,
                    category=category,payeeId=b.payeeId,tagIds=b.tagIds,date=asOf,time=asOfTime)
                checkBill(change.key.isNotBlank()&&accepts(draft)&&change.key !in appliedDrafts&&
                    (entries+planned).none{it.id==change.key}&&deleted.none{batch->batch.entries.any{it.id==change.key}},BillIssue.Record)
                next=simulate(draft)
                linked=change.key
                checkBill(next.entries.any{it.id==linked},BillIssue.Record)
            }
            val origin=if(change is BillChange.Pay && change.createTransaction){
                val e=next.entries.single{it.id==linked}
                GeneratedPayment(e.account.id,e.date,e.signed)
            }else null
            val period=BillPeriod(due,if(change is BillChange.Skip)BillPeriodStatus.Skipped else BillPeriodStatus.Paid,
                linked,origin,b.originalDue,b.expectedAmount.takeIf{linked!=null})
            val advanced=b.nextRegularDate()
            val consumed=b.historicalPaid.toLong()+b.periods.size+1
            val finishedInstallment=b.type==BillType.Installment&&b.maxOccurrences?.let{consumed>=it}==true
            val done=finishedInstallment||(b.end?.let{advanced>it}==true)
            updated=b.copy(due=advanced.takeUnless{done},originalDue=null,active=b.active&&!done,completed=done,periods=b.periods+period)
        }
        is BillChange.Delete->{checkBill(old!=null,BillIssue.Missing)}
    }
    val revised=if(change is BillChange.Delete)bills.filterNot{it.id==change.id}
        else if(old==null)bills+requireNotNull(updated) else bills.map{if(it.id==change.id)requireNotNull(updated)else it}
    return next.copy(bills=revised.sortedWith(compareBy<Bill>{it.due==null}.thenBy{it.due}))
}
