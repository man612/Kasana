package id.lajur.lab

import kotlin.math.abs

// A null share consumes the whole refund. A null original denotes an external purchase.
@kotlinx.serialization.Serializable
internal data class RefundShare(val refund:String,val original:String?,val amount:Long?=null,val splitCategory:String?=null)

internal fun Entry.refundable() = isCashFlow && !isPlanned && signed != 0L && signed != Long.MIN_VALUE

// Validate the full proposed graph before exposing any net amounts. Whole IDR only.
internal fun refundRemainders(rows:List<Entry>, links:List<RefundShare>):Map<String,Long>? {
    val index=rows.associateBy { it.id }
    if(index.size!=rows.size)return null
    val refunds=links.mapTo(mutableSetOf()){it.refund}
    val remaining=mutableMapOf<String,Long>()
    val splits=mutableMapOf<Pair<String,String>,Long>()
    val pairs=mutableSetOf<Pair<String,String?>>()
    for((id,group) in links.groupBy{it.refund}){
        val source=index[id]?.takeIf{it.refundable()}?:return null
        if(group.size>1 && group.any{it.amount==null||it.original==null})return null
        var available=abs(source.signed)
        for(link in group){
            if(!pairs.add(id to link.original))return null
            val amount=link.amount?:available
            if(amount<=0 || amount>available)return null
            available-=amount
            val target=link.original
            if(target==null){
                if(link.amount!=null||link.splitCategory!=null)return null
                continue
            }
            val purchase=index[target]?.takeIf{it.refundable()}?:return null
            if(target in refunds || (source.signed<0)==(purchase.signed<0))return null
            val cap=remaining[target]?:abs(purchase.signed)
            if(amount>cap)return null
            remaining[target]=cap-amount
            val category=link.splitCategory?:continue
            val key=target to category
            val limit=splits[key]?:purchase.splits.singleOrNull{it.category.id==category}?.amount?:return null
            if(amount>limit)return null
            splits[key]=limit-amount
        }
        remaining[id]=available
    }
    return remaining.mapValues{(id,value)->if(index.getValue(id).signed<0)-value else value}
}

// A saved lab link always reserves an explicit amount. Keeping reservations while
// a row is in trash makes restore deterministic. Only live pairs affect reports.
internal class RefundIndex(entries: List<Entry>, deleted: List<DeletedBatch>, links: List<RefundShare>) {
    private val rows = if (links.isEmpty()) emptyMap() else
        (entries + deleted.flatMap { it.entries }).associateBy { it.id }
    private val reserved = links.flatMap { listOf(it.refund, requireNotNull(it.original)) }.toSet()
    private val byPurchase = links.groupBy { it.original }
    private val byCredit = links.groupBy { it.refund }
    private val netRows: Map<String, Entry>
    private val liveCredits: Map<String,List<RefundShare>>

    init {
        if (links.isEmpty()) {
            netRows = emptyMap()
            liveCredits = emptyMap()
        } else {
            require(rows.size == entries.size + deleted.sumOf { it.entries.size })
            requireNotNull(refundRemainders(rows.values.toList(), links))
            for (link in links) {
                val credit = rows.getValue(link.refund)
                val original = rows.getValue(requireNotNull(link.original))
                require(link.amount != null && credit.signed > 0 && credit.splits.isEmpty())
                require(original.signed < 0 && credit.date >= original.date)
                require(available(original, link.splitCategory) >= 0)
            }
            val live = entries.mapTo(hashSetOf()) { it.id }
            val active = links.filter { it.original in live && it.refund in live }
            liveCredits = active.groupBy { it.refund }
            val purchases = active.groupBy { it.original }
            val net = requireNotNull(refundRemainders(entries, active))
            netRows = net.mapValues { (id, signed) ->
                val row = rows.getValue(id)
                val parts = row.splits.mapNotNull { part ->
                    val left = part.amount - purchases[id].orEmpty()
                        .filter { it.splitCategory == part.category.id }.sumOf { requireNotNull(it.amount) }
                    if (left == 0L) null else part.copy(amount = left)
                }
                row.copy(signed = signed, splits = parts)
            }
        }
    }

    fun linked(id: String?) = id != null && id in reserved
    fun net(row: Entry) = netRows[row.id] ?: row
    fun counterpart(link: RefundShare, id: String) =
        rows.getValue(if (link.refund == id) requireNotNull(link.original) else link.refund)
    fun active(link: RefundShare) = link in liveCredits[link.refund].orEmpty()
    fun available(row: Entry, split: String? = null): Long {
        if (row.signed > 0) return row.signed - byCredit[row.id].orEmpty().sumOf { requireNotNull(it.amount) }
        val cap = if (split == null) abs(row.signed) - row.splits.sumOf { it.amount }
            else row.splits.single { it.category.id == split }.amount
        return cap - byPurchase[row.id].orEmpty().filter { it.splitCategory == split }.sumOf { requireNotNull(it.amount) }
    }

    // A budget credits the purchase category on the credit date only if this
    // plan counted the purchase. Other amounts stay with the credit category.
    fun budgetParts(row: Entry, plan: BudgetPlan): List<Pair<Category, Long>> {
        val shares = liveCredits[row.id] ?: return row.categoryAllocations()
        val parts = mutableListOf<Pair<Category, Long>>()
        var rest = row.signed
        for (link in shares) {
            val original = rows.getValue(requireNotNull(link.original))
            if (original.date < plan.start || original.date >= plan.end) continue
            val category = if (link.splitCategory == null) original.category else
                original.splits.single { it.category.id == link.splitCategory }.category
            val amount = requireNotNull(link.amount)
            parts.add(category to amount)
            rest -= amount
        }
        if (rest > 0) parts.add(row.category to rest)
        return parts
    }
}

internal fun Ledger.changeRefund(link: RefundShare, remove: Boolean): Ledger {
    val next = if (remove) {
        require(link in refunds)
        refunds - link
    } else {
        require(entries.any { it.id == link.original } && entries.any { it.id == link.refund })
        refunds + link
    }
    return copy(refunds = next).also { check(it.balances == balances) }
}

// A replacement is validated as a single ledger change. The previous share
// must still match exactly, including the split and amount.
internal fun Ledger.replaceRefund(previous: RefundShare?, next: RefundShare?): Ledger {
    if (previous == null) return changeRefund(requireNotNull(next), false)
    if (next == null) return changeRefund(previous, true)
    require(previous in refunds && refundIndex.active(previous))
    require(previous.original == next.original && previous.refund == next.refund)
    return copy(refunds = refunds.map { if (it == previous) next else it })
        .also { check(it.balances == balances) }
}

internal fun RefundIndex.remainingRoom(row: Entry): Long =
    available(row) + if (row.signed > 0) 0L else row.splits.sumOf { available(row, it.category.id) }

internal fun Ledger.refundCandidates(anchor: Entry): List<Entry> {
    if (!anchor.refundable() || (anchor.signed > 0 && anchor.splits.isNotEmpty()) ||
        refundIndex.remainingRoom(anchor) <= 0) return emptyList()
    val used = refunds.filter { it.original == anchor.id || it.refund == anchor.id }
        .mapTo(hashSetOf()) { refundIndex.counterpart(it, anchor.id).id }
    return entries.filter { row ->
        row.refundable() && row.id !in used &&
            (if (anchor.signed < 0) row.signed > 0 && row.splits.isEmpty() && row.date >= anchor.date
             else row.signed < 0 && row.date <= anchor.date) &&
            refundIndex.remainingRoom(row) > 0
    }.sortedByDescending { it.date }
}
