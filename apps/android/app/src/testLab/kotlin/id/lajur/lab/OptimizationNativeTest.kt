package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class OptimizationNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun rows():Pair<Ledger,List<Entry>>{
        val a=ledger.manualAccounts().take(2)
        val out=Entry("opt-out",ledger.asOf,a[0],ledger.defaultCategory,"Transfer uji unik",-87111,"bankTransfer",null)
        val duplicate=out.copy(id="opt-dup")
        val incoming=out.copy(id="opt-in",account=a[1],signed=87111,note="Transfer diterima")
        return ledger.copy(entries=ledger.entries+listOf(out,duplicate,incoming)) to listOf(out,duplicate,incoming)
    }
    @Test fun reconciliationKeepsExplicitSurvivorAndRestoresExactRows(){
        val (before,rows)=rows()
        val (out,dup)=rows
        assertTrue(before.duplicateSets().any{it.rows.map{r->r.id}.toSet()==setOf(out.id,dup.id)})
        val after=before.reconcileRows(setOf(out.id,dup.id),out.id,"merge")
        assertEquals(out,after.entries.single{it.id==out.id})
        assertFalse(after.entries.any{it.id==dup.id})
        assertEquals(before.balances.getValue(out.account)-dup.signed,after.balances.getValue(out.account))
        assertTrue(after.canRestoreReconcile(after.catalog.reconciliation.single()))
        val restored=after.restoreReconcile("merge")
        assertEquals(before.entries.toSet(),restored.entries.toSet())
        assertEquals(before.balances,restored.balances)
        assertTrue(restored.catalog.reconciliation.isEmpty())
    }
    @Test fun transferLinksAtomicallyWithNoBalanceChange(){
        val (before,rows)=rows()
        val (out,_,incoming)=rows
        assertTrue(before.transferCandidates().any{it.outgoing.id==out.id&&it.incoming.id==incoming.id})
        val after=before.linkTransfer(out.id,incoming.id)
        assertEquals(before.balances,after.balances)
        assertEquals(before.entries.map{it.id}.toSet(),after.entries.map{it.id}.toSet())
        val linked=after.entries.filter{it.transfer==out.id}
        assertEquals(2,linked.size)
        assertTrue(linked.none{it.isCashFlow})
        assertEquals(0L,linked.sumOf{it.signed})
        assertFalse(after.transferCandidates().any{it.outgoing.id==out.id||it.incoming.id==incoming.id})
    }
    @Test fun refusesDifferentAmountsLinkedRecordsAndStaleSelections(){
        val (before,rows)=rows()
        val (out,dup,incoming)=rows
        fun reject(block:()->Unit){assertTrue(runCatching(block).isFailure)}
        reject{before.reconcileRows(setOf(out.id,incoming.id),out.id,"not-duplicate")}
        reject{before.reconcileRows(setOf("missing"),null,"missing")}
        reject{before.linkTransfer(out.id,dup.id)}
        val protected=before.copy(entries=before.entries.map{if(it.id==out.id)it.copy(balanceAdjustment=true)else it})
        reject{protected.linkTransfer(out.id,incoming.id)}
        reject{protected.reconcileRows(setOf(out.id),null,"adjustment")}
        val after=before.reconcileRows(setOf(dup.id),null,"remove")
        reject{after.reconcileRows(setOf(dup.id),null,"stale")}
        assertEquals(before.balances,after.restoreReconcile("remove").balances)
    }
}
