package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test
class VentureNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun deal(platform:String?=null)=VentureDeal("deal","Uji venture",ledger.asOf.minusDays(10),platform,principal=100_000L,terms=VentureTerms(entryBps=250))
    private fun event(id:String,k:VentureEventKind,days:Long,gross:Long=0,carry:Long=0,nav:Long?=null)=VentureEvent(id,k,ledger.asOf.minusDays(days),gross,carry,nav)
    @Test fun localEventsReplayNetCapitalCarryAndValuation(){
        var l=ledger.saveVentureDeal(deal())
        l=l.addVentureEvent("deal",event("initial",VentureEventKind.Initial,10))
        var m=l.ventureDeal("deal")!!.metrics(ledger.asOf)
        assertEquals(102_500L,m.paidNet);assertEquals(100_000L,m.nav);assertEquals(-2500L,m.pnl)
        l=l.addVentureEvent("deal",event("call",VentureEventKind.CapitalCall,8,20_000))
            .addVentureEvent("deal",event("refund",VentureEventKind.CapitalRefund,7,10_000))
            .addVentureEvent("deal",event("dist",VentureEventKind.Distribution,6,30_000,3_000))
            .addVentureEvent("deal",event("fee",VentureEventKind.FeePayment,5,1_000))
        m=l.ventureDeal("deal")!!.metrics(ledger.asOf)
        assertEquals(113_500L,m.paidNet);assertEquals(27_000L,m.distributions);assertEquals(3_000L,m.carry)
        assertEquals(10_000L,m.refunds);assertNull(m.nav);assertNull(m.pnl);assertNull(m.tvpi)
        l=l.addVentureEvent("deal",event("nav",VentureEventKind.NavUpdate,4,nav=110_000))
        m=l.ventureDeal("deal")!!.metrics(ledger.asOf)
        assertEquals(23_500L,m.pnl);assertEquals(137_000.0/113_500,m.tvpi!!,1e-9)
        l=l.addVentureEvent("deal",event("exit",VentureEventKind.Exit,0,120_000,5_000,0))
        m=l.ventureDeal("deal")!!.metrics(ledger.asOf)
        assertEquals(VentureStatus.FullyExited,m.status)
        assertEquals(28_500L,m.pnl)
        assertEquals(ledger.balances,l.balances);assertEquals(ledger.entries,l.entries)
    }
    @Test fun rejectsBadEventOrderOverRefundCarryAndRetroactiveTerms(){
        var l=ledger.saveVentureDeal(deal())
        fun reject(f:()->Unit){assertTrue(runCatching(f).isFailure)}
        reject{l.addVentureEvent("deal",event("fee",VentureEventKind.FeePayment,8,1))}
        l=l.addVentureEvent("deal",event("initial",VentureEventKind.Initial,10))
        reject{l.addVentureEvent("deal",event("refund",VentureEventKind.CapitalRefund,8,100_001))}
        reject{l.addVentureEvent("deal",event("dist",VentureEventKind.Distribution,8,10,11))}
        reject{l.saveVentureDeal(l.ventureDeal("deal")!!.copy(principal=1))}
        l=l.addVentureEvent("deal",event("write",VentureEventKind.Writedown,4,nav=0))
        reject{l.deleteVentureEvent("deal","initial")}
        reject{l.addVentureEvent("deal",event("nav",VentureEventKind.NavUpdate,0,nav=1))}
        assertEquals(VentureStatus.WrittenOff,l.ventureDeal("deal")!!.metrics(ledger.asOf).status)
        assertEquals(VentureStatus.Outstanding,l.deleteVentureEvent("deal","write").ventureDeal("deal")!!.metrics(ledger.asOf).status)
    }
    @Test fun platformDefaultsAreSnapshotsAndReferencesBlockDeletion(){
        val p=VenturePlatform("p","Platform uji","https://example.invalid",terms=VentureTerms(entryBps=150))
        var l=ledger.saveVenturePlatform(p).saveVentureDeal(deal("p").copy(terms=p.terms))
        assertTrue(runCatching{l.deleteVenturePlatform("p")}.isFailure)
        l=l.saveVenturePlatform(p.copy(terms=VentureTerms(entryBps=500)))
        assertEquals(1500L,l.ventureDeal("deal")!!.actualEntryFee)
        assertTrue(runCatching{l.saveVenturePlatform(p.copy(website="javascript:alert(1)"))}.isFailure)
        assertEquals(ledger.balances,l.deleteVentureDeal("deal").deleteVenturePlatform("p").balances)
    }
}
