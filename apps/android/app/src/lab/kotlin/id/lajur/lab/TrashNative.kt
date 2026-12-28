package id.lajur.lab

internal enum class TrashAction { Restore, Purge, RestoreAll, PurgeAll, RestoreSelected, PurgeSelected }
internal data class TrashChange(val action:TrashAction,val id:String?=null,val keys:Set<String> = emptySet())
internal val DeletedBatch.key get()=entries.first().id

internal fun Ledger.changeTrash(change:TrashChange):Ledger {
    val bulk=change.action in setOf(TrashAction.RestoreAll,TrashAction.PurgeAll)
    val subset=change.action==TrashAction.RestoreSelected || change.action==TrashAction.PurgeSelected
    require(subset || change.keys.isEmpty())
    val selected=when{
        subset->{
            require(change.id==null && change.keys.size in 1..100)
            deleted.filter{it.key in change.keys}.also{rows->
                require(rows.size==change.keys.size && rows.map{it.key}.toSet()==change.keys)
            }
        }
        bulk->{require(change.id==null);deleted}
        else->listOf(deleted.single{it.key==change.id})
    }
    require(selected.isNotEmpty())
    val rows=selected.flatMap{it.entries}
    val ids=rows.map{it.id}.toSet()
    require(ids.size==rows.size && (entries+planned).none{it.id in ids})
    // A transfer is in a single DeletedBatch; callers cannot select a leg.
    return if(change.action in setOf(TrashAction.Restore,TrashAction.RestoreAll,TrashAction.RestoreSelected)) {
        require(loanRestoreAllowed(rows))
        copy(entries=(entries+selected.filterNot{it.planned}.flatMap{it.entries}).sortedByDescending{it.date},
            planned=(planned+selected.filter{it.planned}.flatMap{it.entries}).sortedBy{it.date},
            deleted=deleted-selected.toSet()).reconcileTrackers()
    } else {
        // Permanent deletion only operates on already-trashed synthetic rows.
        // Prune references so no later view or restore can resurrect vanished IDs.
        val groups=catalog.groups.mapNotNull{g->
            val keep=g.transactionIds-ids
            if(keep==g.transactionIds)g else if(keep.size<2)null else g.copy(transactionIds=keep)
        }
        val trackers=catalog.trackers.map{t->t.copy(ruleLinks=t.ruleLinks-ids,
            manualLinks=t.manualLinks-ids,rejected=t.rejected-ids)}
        copy(refunds=refunds.filterNot { it.original in ids || it.refund in ids },deleted=deleted-selected.toSet(),bills=bills.map{b->b.copy(periods=b.periods.map{p->if(p.transactionId in ids)p.copy(transactionId=null,generated=null,expected=null)else p})},catalog=catalog.copy(groups=groups,trackers=trackers,
            records=catalog.records-ids))
    }
}
