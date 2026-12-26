@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

import java.time.LocalDate
import java.util.Locale

@kotlinx.serialization.Serializable
internal data class ReconcileEvent(val id:String,val date:LocalDate,val removed:Set<String>,val kept:String?)
internal data class DuplicateSet(val rows:List<Entry>)
internal data class TransferCandidate(val outgoing:Entry,val incoming:Entry)

// Keep the scope and exclusions with the in-memory scan, never in saved instance state.
// A new scan starts with no skipped rows. Cancelling a review keeps the existing scan.
internal data class TransferScanResult(
    val candidates: List<TransferCandidate>,
    val source: String? = null,
    val destination: String? = null,
    val from: LocalDate? = null,
    val through: LocalDate? = null,
    val skipped: Set<String> = emptySet()
) {
    fun selected(ids: Set<String>) = candidates.singleOrNull {
        it.outgoing.id !in skipped && ids.size == 2 && it.outgoing.id in ids && it.incoming.id in ids
    }
}

private data class DuplicateKey(val account:String,val date:LocalDate,val signed:Long,val note:String)
private fun Entry.duplicateKey()=DuplicateKey(account.id,date,signed,note.trim().lowercase(Locale.ROOT))
internal class EntryProtections(ledger:Ledger) {
    private val manual = ledger.manualAccounts().toHashSet()
    private val obligations = buildSet<String> {
        ledger.catalog.loans.forEach { addAll(it.linkedCategories.keys) }
        ledger.bills.forEach { bill -> bill.periods.forEach { it.transactionId?.let { id -> add(id) } } }
    }
    private val assigned = buildSet<String> {
        ledger.catalog.groups.forEach { addAll(it.transactionIds) }
        ledger.catalog.trackers.forEach { addAll(it.manualLinks) }
    }
    private val refunds = ledger.refundIndex
    // Cash-flow entries have no transfer identifier, so they cannot be a loan transfer leg.
    fun ordinary(e:Entry) = e.isCashFlow && !e.isPlanned && e.splits.isEmpty() &&
        !e.category.protected && !refunds.linked(e.id) && e.id !in obligations
    fun standalone(e:Entry) = ordinary(e) && e.account in manual && e.id !in assigned
}

internal fun Ledger.optimizationEligible(e:Entry) = protections.standalone(e)
internal fun Ledger.duplicateSets():List<DuplicateSet> = duplicateGroups(entries.filter { optimizationEligible(it) })
internal fun duplicateGroups(eligible:List<Entry>):List<DuplicateSet> = eligible
    .groupBy{it.duplicateKey()}.values.filter{it.size in 2..100}.sortedByDescending{it.first().date}
    .take(100).map{DuplicateSet(it.sortedBy{row->row.id})}
internal fun Ledger.reconcileRows(ids:Set<String>,keep:String?,id:String):Ledger {
    require(ids.size in 1..100&&id.isNotBlank()&&catalog.reconciliation.none{it.id==id})
    val rows=entries.filter{it.id in ids}
    require(rows.size==ids.size&&rows.all{optimizationEligible(it)})
    if(keep!=null)require(keep in ids&&ids.size>=2&&rows.map{it.duplicateKey()}.distinct().size==1)
    val remove=rows.filterNot{it.id==keep}
    require(remove.isNotEmpty())
    val history=ReconcileEvent(id,asOf,remove.map{it.id}.toSet(),keep)
    // Preserve original rows in trash; keep the survivor exactly as selected, no data merging.
    val next=copy(entries=entries.filterNot{it.id in history.removed},deleted=deleted+remove.map{DeletedBatch(listOf(it),false)},
        catalog=catalog.copy(reconciliation=catalog.reconciliation+history)).reconcileTrackers()
    return next
}
internal fun Ledger.canRestoreReconcile(e:ReconcileEvent):Boolean=
    e in catalog.reconciliation&&e.removed.isNotEmpty()&&e.removed.all{id->deleted.any{it.entries.size==1&&it.key==id}}&&
    (entries+planned).none{it.id in e.removed}
internal fun Ledger.restoreReconcile(id:String):Ledger {
    val event=catalog.reconciliation.single{it.id==id}
    require(canRestoreReconcile(event))
    val selected=deleted.filter{it.key in event.removed}
    require(selected.size==event.removed.size&&loanRestoreAllowed(selected.flatMap{it.entries}))
    return copy(entries=(entries+selected.flatMap{it.entries}).sortedByDescending{it.date},deleted=deleted-selected.toSet(),
        catalog=catalog.copy(reconciliation=catalog.reconciliation.filterNot{it.id==id})).reconcileTrackers()
}
private fun Ledger.transferEligible(e:Entry)=optimizationEligible(e)&&e.payeeId==null&&e.reference==null&&e.url==null&&e.tagIds.isEmpty()
internal fun Ledger.transferCandidates(source:String?=null,destination:String?=null,from:LocalDate?=null,through:LocalDate?=null):List<TransferCandidate>{
    require(source==null || source!=destination)
    require(from==null || through==null || from<=through)
    require(listOfNotNull(source,destination).all{id->manualAccounts().any{it.id==id}})
    val rows=entries.asSequence().filter{
        (from==null || it.date>=from) && (through==null || it.date<=through) &&
            transferEligible(it) && (if(it.signed<0)source==null || it.account.id==source else destination==null || it.account.id==destination)
    }.take(5000).toList()
    val income=rows.filter{it.signed>0}.groupBy{it.date to it.signed}
    return rows.asSequence().filter{it.signed<0}.flatMap{out->
        // Exact same day, exact opposite IDR, different accounts; never auto-link.
        income[out.date to -out.signed].orEmpty().asSequence().filter{it.account.id!=out.account.id}
            .map{TransferCandidate(out,it)}
    }.take(200).toList()
}
internal fun Ledger.linkTransfer(outId:String,inId:String, reviewed: TransferCandidate? = null):Ledger{
    val out=entries.single{it.id==outId};val incoming=entries.single{it.id==inId}
    // Revalidate the exact rows displayed before committing a two-sided link.
    if (reviewed != null) require(out == reviewed.outgoing && incoming == reviewed.incoming)
    require(transferEligible(out)&&transferEligible(incoming)&&out.account.id!=incoming.account.id&&
        out.signed<0&&incoming.signed>0&&out.signed== -incoming.signed&&out.date==incoming.date)
    val category=categories.single{it.icon=="arrow-swap-20-filled"}
    val next=copy(entries=entries.map{e->if(e.id==outId||e.id==inId)e.copy(category=category,transfer=outId,
        importedForAutomation=false,automationCategoryProtected=true)else e}).reconcileTrackers()
    require(next.balances==balances)
    return next
}
