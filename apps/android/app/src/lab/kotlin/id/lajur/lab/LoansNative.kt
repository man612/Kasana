@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.time.LocalDate
import java.time.YearMonth

internal enum class LoanKind(val key:String){
    Mortgage("mortgage"),Auto("auto"),Student("student"),Personal("personal"),Business("business"),Medical("medical"),Other("other")
}
internal enum class LoanEventKind{Rate,Term,PlannedPayment,Correction,Note}
@kotlinx.serialization.Serializable
internal data class LoanEvent(val kind:LoanEventKind,val date:LocalDate,val before:String?,val after:String?)
@kotlinx.serialization.Serializable
internal data class LoanProfile(
    val id:String,val type:LoanKind,val original:Long,val annualRate:Double,val term:Int?,
    val start:LocalDate,val anchor:LocalDate,val minPayment:Long?,val plannedPayment:Long?,val paymentDay:Int?,
    val lender:String,val accountNumber:String,val archived:Boolean=false,val events:List<LoanEvent> = emptyList(),
    val linkedCategories:Map<String,String> = emptyMap()
)
internal enum class LoanIssue{Invalid,Missing,Archived,Overpay,History,Source,Date,Linked,Group}
internal class LoanFailure(val issue:LoanIssue):IllegalArgumentException(issue.name)
internal sealed interface LoanChange{
    val id:String
    data class Save(override val id:String,val name:String,val type:LoanKind,val original:Long,val outstanding:Long,
        val annualRate:Double,val term:Int?,val start:LocalDate,val minPayment:Long?,val plannedPayment:Long?,val paymentDay:Int?,
        val lender:String,val accountNumber:String,val create:Boolean):LoanChange
    data class Pay(override val id:String,val sourceId:String,val amount:Long,val key:String,val editingId:String?=null):LoanChange
    data class DeletePayment(override val id:String,val paymentId:String):LoanChange
    data class Correct(override val id:String,val target:Long,val key:String):LoanChange
    data class Archive(override val id:String,val archived:Boolean):LoanChange
    data class Delete(override val id:String):LoanChange
    data class Plan(override val id:String,val amount:Long):LoanChange
    data class Note(override val id:String,val note:String):LoanChange
    data class Link(override val id:String,val entryIds:Set<String>):LoanChange
    data class Unlink(override val id:String,val paymentId:String):LoanChange
}
private fun loanRequire(condition:Boolean,issue:LoanIssue=LoanIssue.Invalid){if(!condition)throw LoanFailure(issue)}
internal fun Ledger.loan(id:String?)=catalog.loans.firstOrNull{it.id==id}
internal fun Ledger.loanAccount(id:String)=accounts.single{it.id==id}
internal fun Ledger.manualAccounts()=accounts.filter{loan(it.id)==null&&vehicle(it.id)==null}.sortedBy{isArchived(it.id)}
internal fun Ledger.outstanding(id:String)=(-balances.getValue(loanAccount(id))).coerceAtLeast(0L)
internal fun Ledger.loanPayments(id:String):List<Entry>{
    val ids=entries.filter{it.account.id==id&&it.transfer!=null&&it.signed>0}.mapNotNull{it.transfer}.toSet()
    return entries.filter{it.transfer in ids&&it.signed<0}.sortedWith(compareByDescending<Entry>{it.date}.thenByDescending{it.time})
}
internal fun Ledger.paymentLoan(entry:Entry):LoanProfile? =
    entry.transfer?.let{pair->entries.firstOrNull{it.transfer==pair&&it.signed>0}?.account?.id}?.let{loan(it)}
internal fun Ledger.isLinkedLoanPayment(entry:Entry):Boolean =
    paymentLoan(entry)?.let{profile->entry.id in profile.linkedCategories||
        loanPayments(profile.id).any{it.transfer==entry.transfer&&it.id in profile.linkedCategories}}==true
internal fun Ledger.loanLinkCandidates(id:String):List<Entry>{
    val p=loan(id)?:return emptyList()
    val grouped=catalog.groups.flatMap{it.transactionIds}.toSet()
    return entries.filter{protections.ordinary(it)&&it.signed<0&&it.date in p.anchor..asOf&&loan(it.account.id)==null&&vehicle(it.account.id)==null&&it.id !in grouped}
}
internal fun Ledger.loanMax(id:String,editingId:String?):Long =
    checkedSum(outstanding(id),loanPayments(id).firstOrNull{it.id==editingId}?.signed?.let{-it}?:0L)
internal fun Ledger.loanDraftAllowed(draft:Draft):Boolean{
    if(loan(draft.from.id)!=null||vehicle(draft.from.id)!=null||(draft.kind==Kind.Transfer&&vehicle(draft.to?.id)!=null))return false
    val priorEntry=draft.editingId?.let{id->entries.firstOrNull{it.id==id}}
    if(priorEntry?.let{isLinkedLoanPayment(it)}==true)return false
    val prior=priorEntry?.let{paymentLoan(it)}
    val target=draft.to?.takeIf{draft.kind==Kind.Transfer}?.let{loan(it.id)}
    if(prior!=null&&(draft.kind!=Kind.Transfer||target?.id!=prior.id))return false
    if(target==null)return true
    if(target.archived||draft.kind!=Kind.Transfer||draft.isPlanned||(draft.date?:asOf)<target.anchor)return false
    val amount=draft.amount?:return false
    return amount<=loanMax(target.id,draft.editingId)
}
internal fun Ledger.loanRestoreAllowed(rows:List<Entry>):Boolean{
    if(rows.any{vehicle(it.account.id)!=null})return false
    return rows.filter{loan(it.account.id)!=null}.groupBy{it.account.id}.all{(id,parts)->
        val profile=loan(id)?:return@all false
        !profile.archived&&parts.all{it.transfer!=null&&it.signed>0&&it.date>=profile.anchor}&&
            parts.fold(0L){sum,part->checkedSum(sum,part.signed)}<=outstanding(id)
    }
}
internal fun nextLoanPayment(day:Int?,start:LocalDate,today:LocalDate):LocalDate?{
    if(day==null||day !in 1..31)return null
    val ref=maxOf(start,today)
    fun date(month:YearMonth)=month.atDay(minOf(day,month.lengthOfMonth()))
    val month=YearMonth.from(ref)
    val candidate=date(month)
    return if(candidate<ref)date(month.plusMonths(1))else candidate
}
private val loanAdjustmentCategory=Category("lab-loan-adjustment","Koreksi saldo pinjaman","#888888","arrow-swap-loan-adjustment",null, "internal")
internal fun Ledger.changeLoan(change:LoanChange):Ledger{
    val current=loan(change.id)
    fun profile()=current?:throw LoanFailure(LoanIssue.Missing)
    fun update(p:LoanProfile)=copy(catalog=catalog.copy(loans=catalog.loans.map{if(it.id==p.id)p else it}))
    fun unique(key:String)=key.isNotBlank()&&key !in appliedDrafts&&
        (entries+planned+deleted.flatMap{it.entries}).none{it.id==key||it.id==key+":in"}
    return when(change){
        is LoanChange.Save->{
            loanRequire((current==null)==change.create,LoanIssue.Missing)
            loanRequire(change.id.isNotBlank()&&change.name.trim().length in 1..200&&change.original in 1..ACCOUNT_INPUT_LIMIT&&
                change.outstanding in 0..ACCOUNT_INPUT_LIMIT&&change.annualRate.isFinite()&&change.annualRate in 0.0..99.9999&&
                (change.term==null||change.term in 1..1200)&&(change.minPayment==null||change.minPayment in 0..ACCOUNT_INPUT_LIMIT)&&
                (change.plannedPayment==null||change.plannedPayment in 0..ACCOUNT_INPUT_LIMIT)&&(change.paymentDay==null||change.paymentDay in 1..31)&&
                change.lender.length<=200&&change.accountNumber.length<=100)
            loanRequire(change.start<=asOf,LoanIssue.Date)
            if(current==null){
                loanRequire(accounts.none{it.id==change.id})
                val account=Account(change.id,change.name.trim(),"#5584c7",change.name.trim().take(2).uppercase(),-change.outstanding,asOf)
                val p=LoanProfile(change.id,change.type,change.original,change.annualRate,change.term,change.start,asOf,
                    change.minPayment,change.plannedPayment,change.paymentDay,change.lender.trim(),change.accountNumber.trim())
                copy(accounts=accounts+account,catalog=catalog.copy(accounts=catalog.accounts+(account.id to AccountInfo("loan",0)),
                    loans=catalog.loans+p))
            }else{
                loanRequire(!current.archived,LoanIssue.Archived)
                // Principal/type and actual balance cannot silently change in metadata editor.
                loanRequire(change.original==current.original&&change.type==current.type&&change.outstanding==outstanding(current.id))
                loanRequire(change.start<=current.anchor,LoanIssue.Date)
                val oldAccount=loanAccount(current.id)
                val revised=oldAccount.copy(name=change.name.trim(),initials=change.name.trim().take(2).uppercase())
                fun remap(row:Entry)=if(row.account.id==revised.id)row.copy(account=revised)else row
                val events=buildList{
                    if(current.annualRate!=change.annualRate)add(LoanEvent(LoanEventKind.Rate,asOf,current.annualRate.toString(),change.annualRate.toString()))
                    if(current.term!=change.term)add(LoanEvent(LoanEventKind.Term,asOf,current.term?.toString(),change.term?.toString()))
                    if(current.plannedPayment!=change.plannedPayment)add(LoanEvent(LoanEventKind.PlannedPayment,asOf,current.plannedPayment?.toString(),change.plannedPayment?.toString()))
                }
                val p=current.copy(annualRate=change.annualRate,term=change.term,start=change.start,minPayment=change.minPayment,
                    plannedPayment=change.plannedPayment,paymentDay=change.paymentDay,lender=change.lender.trim(),accountNumber=change.accountNumber.trim(),
                    events=current.events+events)
                copy(accounts=accounts.map{if(it.id==revised.id)revised else it},entries=entries.map(::remap),planned=planned.map(::remap),
                    deleted=deleted.map{it.copy(entries=it.entries.map(::remap))},catalog=catalog.copy(loans=catalog.loans.map{if(it.id==p.id)p else it}))
            }
        }
        is LoanChange.Pay->{
            val p=profile()
            loanRequire(!p.archived,LoanIssue.Archived)
            val source=manualAccounts().firstOrNull{it.id==change.sourceId}?:throw LoanFailure(LoanIssue.Source)
            val prior=change.editingId?.let{key->loanPayments(p.id).firstOrNull{it.id==key}?:throw LoanFailure(LoanIssue.Missing)}
            loanRequire(prior==null||prior.id !in p.linkedCategories,LoanIssue.Linked)
            loanRequire(unique(change.key))
            loanRequire(change.amount in 1..loanMax(p.id,prior?.id),LoanIssue.Overpay)
            val base=if(prior!=null)edit(prior)else begin(source)
            val draft=base.copy(key=change.key,kind=Kind.Transfer,from=source,to=loanAccount(p.id),digits=change.amount.toString(),
                note=prior?.note?:"Pembayaran pinjaman",date=prior?.date?:asOf,time=prior?.time?:asOfTime,
                payment=prior?.payment?:catalog.accounts[source.id]?.defaultPayment?:"bankTransfer")
            loanRequire(accepts(draft),LoanIssue.Source)
            simulate(draft)
        }
        is LoanChange.DeletePayment->{
            val p=profile()
            loanRequire(!p.archived,LoanIssue.Archived)
            val payment=loanPayments(p.id).firstOrNull{it.id==change.paymentId}?:throw LoanFailure(LoanIssue.Missing)
            loanRequire(payment.id !in p.linkedCategories,LoanIssue.Linked)
            trash(payment.id)
        }
        is LoanChange.Correct->{
            val p=profile()
            loanRequire(!p.archived,LoanIssue.Archived)
            loanRequire(change.target in 0..ACCOUNT_INPUT_LIMIT&&unique(change.key))
            val old=outstanding(p.id)
            if(old==change.target)return this
            val delta=checkedSum(old,-change.target)
            val row=Entry(change.key,asOf,loanAccount(p.id),loanAdjustmentCategory,"Koreksi saldo pinjaman",delta,"bankTransfer",null,time=asOfTime,balanceAdjustment=true)
            val updated=p.copy(events=p.events+LoanEvent(LoanEventKind.Correction,asOf,old.toString(),change.target.toString()))
            copy(categories=if(loanAdjustmentCategory in categories)categories else categories+loanAdjustmentCategory,
                entries=(listOf(row)+entries).sortedByDescending{it.date},catalog=catalog.copy(loans=catalog.loans.map{if(it.id==p.id)updated else it}))
        }
        is LoanChange.Archive->update(profile().copy(archived=change.archived))
        is LoanChange.Plan->{
            val p=profile()
            loanRequire(!p.archived,LoanIssue.Archived)
            loanRequire(change.amount in maxOf(1L,p.minPayment?:0L)..ACCOUNT_INPUT_LIMIT)
            loanRequire(p.plannedPayment!=change.amount && p.schedule(outstanding(p.id),asOf,change.amount).isNotEmpty())
            val event=LoanEvent(LoanEventKind.PlannedPayment,asOf,p.plannedPayment?.toString(),change.amount.toString())
            update(p.copy(plannedPayment=change.amount,events=p.events+event))
        }
        is LoanChange.Note->{
            val p=profile()
            loanRequire(change.note.trim().length in 1..1000)
            update(p.copy(events=p.events+LoanEvent(LoanEventKind.Note,asOf,null,change.note.trim())))
        }
        is LoanChange.Link->{
            val p=profile()
            loanRequire(!p.archived,LoanIssue.Archived)
            val candidates=loanLinkCandidates(p.id).filter{it.id in change.entryIds}
            loanRequire(candidates.isNotEmpty()&&candidates.size==change.entryIds.size&&candidates.size<=100,LoanIssue.Source)
            val total=candidates.fold(0L){sum,e->checkedSum(sum,-e.signed)}
            loanRequire(total<=outstanding(p.id),LoanIssue.Overpay)
            val transferCategory=categories.single{it.icon=="arrow-swap-20-filled"}
            val target=loanAccount(p.id)
            val selected=candidates.associateBy{it.id}
            val converted=candidates.map{e->
                val pair=e.id+":loan-transfer"
                loanRequire((entries+planned+deleted.flatMap{it.entries}).none{it.id==pair+":in"||it.transfer==pair},LoanIssue.Invalid)
                e.copy(category=transferCategory,transfer=pair)
            }
            val byId=converted.associateBy{it.id}
            val legs=converted.map{e->e.copy(id=requireNotNull(e.transfer)+":in",account=target,signed=-e.signed,payeeId=null,
                reference=null,url=null)}
            val revised=p.copy(linkedCategories=p.linkedCategories+selected.mapValues{it.value.category.id})
            copy(entries=(entries.map{byId[it.id]?:it}+legs).sortedByDescending{it.date},
                catalog=catalog.copy(loans=catalog.loans.map{if(it.id==p.id)revised else it})).reconcileTrackers()
        }
        is LoanChange.Unlink->{
            val p=profile()
            loanRequire(!p.archived,LoanIssue.Archived)
            val original=p.linkedCategories[change.paymentId]?:throw LoanFailure(LoanIssue.Missing)
            val row=loanPayments(p.id).firstOrNull{it.id==change.paymentId}?:throw LoanFailure(LoanIssue.Missing)
            val pairIds=entries.filter{it.transfer==row.transfer}.map{it.id}.toSet()
            loanRequire(catalog.groups.none{g->g.transactionIds.any{it in pairIds}},LoanIssue.Group)
            val category=categories.firstOrNull{it.id==original&&!it.protected}?:throw LoanFailure(LoanIssue.Missing)
            val revised=p.copy(linkedCategories=p.linkedCategories-row.id)
            val restored=row.copy(category=category,transfer=null)
            copy(entries=entries.filterNot{it.transfer==row.transfer&&it.id!=row.id}.map{if(it.id==row.id)restored else it},
                catalog=catalog.copy(loans=catalog.loans.map{if(it.id==p.id)revised else it})).reconcileTrackers()
        }
        is LoanChange.Delete->{
            profile()
            loanRequire((entries+planned+deleted.flatMap{it.entries}).none{it.account.id==change.id}&&
                catalog.goals.none{g->g.shares.any{it.accountId==change.id}}&&bills.none{it.accountId==change.id},LoanIssue.History)
            copy(accounts=accounts.filterNot{it.id==change.id},catalog=catalog.copy(accounts=catalog.accounts-change.id,
                loans=catalog.loans.filterNot{it.id==change.id},accountGroups=catalog.accountGroups.map{it.copy(accountIds=it.accountIds-change.id)}))
        }
    }
}
