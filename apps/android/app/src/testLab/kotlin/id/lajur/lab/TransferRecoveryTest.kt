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
    @Test fun restartVerifiesBothOffPageLegsWithoutAlteringTheVisibleJournal() {
        val store = TransferRecovery(temp.newFolder())
        store.reserve(transfer)
        val partial = book.copy(posted = emptyList(), truncated = true)
        val wire = object : ReviewedWire, CashCommandChannel {
            var wrongAmount = true
            var lookups = 0
            var reads = 0
            override fun receipt(key: String): String = error("wrong receipt type")
            override fun command(key: String, payload: JSONObject?): String {
                assertNull(payload)
                assertEquals(transfer.key, key)
                lookups++
                return this@TransferRecoveryTest.receipt
            }
            override fun exchange(method: String, path: String, body: JSONObject?): String {
                assertEquals("GET", method)
                assertEquals("/transactions/by-ids?ids=row1,row2", path)
                assertNull(body)
                reads++
                val value = if (wrongAmount) 7501 else 7500
                return """{"response":[
                    {"id":"row2","accountId":"to","currencyCode":"IDR","transferId":"pair","transferNature":"transfer_between_user_accounts","transactionType":"income","amount":$value,"time":"1970-01-01T00:00:00Z"},
                    {"id":"row1","accountId":"from","currencyCode":"IDR","transferId":"pair","transferNature":"transfer_between_user_accounts","transactionType":"expense","amount":7500,"time":"1970-01-01T00:00:00Z"}
                ]}"""
            }
        }
        val server = ServerCash(wire, true)
        assertEquals(setOf(a.id), store.reconcile(wire, partial, server))
        assertEquals(transfer.key, store.find(a.id))
        wire.wrongAmount = false
        assertTrue(store.reconcile(wire, partial, server).isEmpty())
        assertNull(store.find(a.id))
        assertTrue(partial.posted.isEmpty())
        assertEquals(2, wire.lookups)
        assertEquals(2, wire.reads)
    }
}
