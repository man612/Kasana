package id.lajur.lab

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class TransferRecoveryTest {
    @get:Rule val temp = TemporaryFolder()
    private val a = CashAccount("from", "Uang", 10000)
    private val b = CashAccount("to", "Saku", 0)
    private val transfer = TransferOrder(a, b, 7500, "catatan rahasia")
    private val debit = CashRecord("row1", a.id, "c", -7500, "", Instant.EPOCH, pair = "pair")
    private val credit = debit.copy(id = "row2", account = b.id, signed = 7500)
    private val book = CashSnapshot(listOf(a.copy(balance = 2500), b.copy(balance = 7500)),
        listOf(debit, credit), emptyList(), emptyList(), false)
    private val receipt = """{"response":{"command":"${transfer.key}","legs":[
        {"row":"row1","account":"from","pair":"pair","signedRupiah":-7500},
        {"row":"row2","account":"to","pair":"pair","signedRupiah":7500}]}}"""

    private class Probe(var reply: String) : CashCommandChannel {
        var lookups = 0
        override fun command(key: String, payload: JSONObject?): String {
            assertNull(payload)
            lookups++
            return reply
        }
        override fun exchange(method: String, path: String, body: JSONObject?) = error("Unexpected write")
    }

    @Test fun reopenUsesOneOpaqueKeyAndNeverLeaksDraftOrReplaysCommand() {
        val dir = temp.newFolder()
        TransferRecovery(dir).reserve(transfer)
        assertEquals(transfer.key, dir.listFiles()!!.single().readText())
        val newInstance = TransferRecovery(dir)
        val probe = Probe(receipt)
        assertTrue(newInstance.reconcile(probe, book.copy(accounts = listOf(b))).isEmpty())
        assertEquals(0, probe.lookups)
        assertTrue(newInstance.reconcile(probe, book).isEmpty())
        assertEquals(1, probe.lookups)
        assertNull(newInstance.find(a.id))
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test fun mismatchedReceiptRetainsMarkerAndBlocksAnUnrelatedReplacement() {
        val dir = temp.newFolder()
        val store = TransferRecovery(dir)
        store.reserve(transfer)
        for (bad in listOf(receipt.replace("row1", "other"), receipt.replace("7500", "7501"),
                receipt.replace("pair", "wrong"), receipt.replace(transfer.key, "other"))) {
            assertEquals(setOf(a.id), store.reconcile(Probe(bad), book))
            assertEquals(transfer.key, store.find(a.id))
        }
        assertThrows(BookRequestFailure::class.java) { store.reserve(TransferOrder(a,b,200,"")) }
        store.clear(a.id, "other")
        assertEquals(transfer.key, store.find(a.id))
    }

    @Test fun missingDestinationOrAmbiguousLegNeverReleasesTransferHold() {
        val store = TransferRecovery(temp.newFolder())
        store.reserve(transfer)
        val channel = Probe(receipt)
        for (stale in listOf(book.copy(accounts = listOf(a)), book.copy(trash = listOf(credit)),
                book.copy(plans = listOf(debit)), book.copy(accounts = book.accounts + b))) {
            assertEquals(setOf(a.id), store.reconcile(channel, stale))
            assertEquals(transfer.key, store.find(a.id))
        }
        assertTrue(store.reconcile(channel, book).isEmpty())
        assertNull(store.find(a.id))
    }

    @Test fun unsupportedAccountSidecarsAreNeverCreatedByTheManualFlow() {
        val api = ServerCash(Probe(receipt))
        for (kind in listOf("vehicle", "loan", "invalid")) {
            assertThrows(IllegalArgumentException::class.java) { api.create("X", 1000L, kind) }
        }
    }
}
