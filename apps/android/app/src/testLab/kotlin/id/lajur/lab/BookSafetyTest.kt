package id.lajur.lab

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import javax.crypto.KeyGenerator
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class BookSafetyTest {
    private val sample by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private val base by lazy { Session(ledger = sample).committedBook()!! }
    private fun key() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private class Memory(@Volatile var book: LocalBook?) : BookStore {
        @Volatile var rejectRead = false
        @Volatile var rejectDelete = false
        override fun read(): LocalBook? { check(!rejectRead); return book }
        override fun save(book: LocalBook) { this.book = book }
        override fun remove() { check(!rejectDelete); book = null }
    }

    @Test fun staleOwnerCannotOverwriteDeleteOrResurrectAnUpdatedBook() {
        val memory = Memory(base)
        val gate = BookGate()
        val a = gate.connect(memory)
        val b = gate.connect(memory)
        assertEquals(base, a.read())
        assertEquals(base, b.read())
        val newer = base.copy(dark = true)
        a.save(newer)
        assertTrue(runCatching { b.save(base) }.exceptionOrNull() is StaleBook)
        assertTrue(runCatching { b.remove() }.exceptionOrNull() is StaleBook)
        assertEquals(newer, memory.book)
        assertEquals(newer, b.read())
        b.remove()
        assertTrue(runCatching { a.save(base) }.exceptionOrNull() is StaleBook)
        assertNull(memory.book)
    }

    @Test fun deviceCopyChangedStopsAutosaveAndDisablesRemovalFromTheStaleSession() = runBlocking {
        val memory = Memory(base)
        val gate = BookGate()
        val writer = gate.connect(memory)
        val reader = BookPersistence(gate.connect(memory))
        val states = MutableStateFlow(Session(ledger = sample))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            reader.start(scope, states)
            states.value = requireNotNull(reader.open())
            reader.resumeRestored()
            writer.read()
            val newer = base.copy(dark = true)
            writer.save(newer)
            states.value = states.value.copy(english = true)
            withTimeout(8000L) { reader.state.first { it == DiskStatus.Changed } }
            reader.enable()
            reader.remove()
            assertEquals(DiskStatus.Changed, reader.state.value)
            assertEquals(newer, memory.book)
        } finally { scope.cancel() }
    }

    @Test fun temporaryFailureCanBeRetriedAndFailedDeletionDoesNotReportOff() = runBlocking {
        val memory = Memory(base).apply { rejectRead = true }
        val owner = BookPersistence(BookGate().connect(memory))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val states = MutableStateFlow(Session(ledger = sample))
        try {
            owner.start(scope, states)
            assertNull(owner.open())
            owner.enable()
            assertEquals(DiskStatus.ReadFailed, owner.state.value)
            memory.rejectRead = false
            assertEquals(base, owner.open()?.committedBook())
            memory.rejectDelete = true
            owner.remove()
            withTimeout(8000L) { owner.state.first { it == DiskStatus.DeleteFailed } }
            assertEquals(base, memory.book)
            memory.rejectDelete = false
            owner.remove()
            withTimeout(8000L) { owner.state.first { it == DiskStatus.Off } }
            assertNull(memory.book)
        } finally { scope.cancel() }
    }

    @Test fun removalOvertakesAQueuedWriteAndWaitsForOneInFlight() = runBlocking {
        val memory = Memory(null)
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val store = object : BookStore by memory {
            override fun save(book: LocalBook) {
                started.countDown()
                check(finish.await(10, TimeUnit.SECONDS))
                memory.save(book)
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val states = MutableStateFlow(Session(ledger = sample))
            val owner = BookPersistence(store)
            owner.start(scope, states)
            owner.open()
            owner.enable()
            assertTrue(started.await(8, TimeUnit.SECONDS))
            states.value = states.value.copy(dark = true)
            owner.remove()
            finish.countDown()
            withTimeout(8000L) { owner.state.first { it == DiskStatus.Off } }
            assertNull(memory.book)
            assertFalse(owner.includes(states.value))
        } finally { finish.countDown(); scope.cancel() }
    }

    @Test fun unbalancedDuplicateOrCrossedTransferAndExcessSplitCannotReplaceAGoodCopy() {
        val account = sample.accounts[0]
        val other = sample.accounts[1]
        val row = sample.entries.first { it.isCashFlow && it.signed < 0 }.copy(id = "x", account = account,
            signed = -6000L, splits = emptyList(), transfer = "pair")
        val incoming = row.copy(id = "y", account = other, signed = 6000L)
        val valid = base.copy(entries = listOf(row, incoming), refunds = emptyList())
        valid.validate()
        val secret = key()
        val previous = BookCodec.seal(base, secret)
        val part = SplitAllocation(sample.categories.first { !it.protected && it != row.category }, 6001L)
        val invalid = listOf(
            valid.copy(entries = listOf(row)),
            valid.copy(entries = listOf(row, incoming.copy(signed = 5999L))),
            valid.copy(entries = listOf(row, incoming.copy(account = account))),
            valid.copy(entries = listOf(row.copy(signed = 0L), incoming.copy(signed = 0L))),
            valid.copy(entries = listOf(row, incoming.copy(balanceAdjustment = true))),
            valid.copy(planned = listOf(row.copy(id = "p", isPlanned = true), incoming.copy(id = "q", isPlanned = true))),
            valid.copy(entries = listOf(row.copy(transfer = null, splits = listOf(part)))),
            valid.copy(entries = listOf(row.copy(transfer = null, splits = listOf(part.copy(amount = Long.MAX_VALUE), part))))
        )
        for (bad in invalid) assertTrue(runCatching { BookCodec.seal(bad, secret) }.isFailure)
        assertEquals(base, BookCodec.open(previous, secret))
    }

    @Test fun checkRejectsAmbiguousPostingIdsAndOrphanTransfersEvenWhenTheTotalsAgree() {
        val row = sample.entries.first { it.isCashFlow }.copy(splits = emptyList(), signed = -5000L)
        fun verify(vararg entries: Entry) = sample.copy(entries = entries.toList(), refunds = emptyList()).verifyBalances()
        assertEquals(2, verify(row, row.copy(id = "separate")).entries)
        assertTrue(runCatching { verify(row, row) }.isFailure)
        assertTrue(runCatching { verify(row.copy(transfer = "single")) }.isFailure)
        assertTrue(runCatching { verify(row.copy(account = row.account.copy(name = "Old"))) }.isFailure)
    }

    @Test fun importedTextCannotStartSpreadsheetFormulaAfterInvisibleCharacters() {
        val cells = listOf("\uFEFF=5", "\t+2", "\u200B@sum", "  -4", "＝9", "Toko biasa", -23L)
        val table = ExportTable("notes",listOf("data"),cells.map { listOf(it) })
        val out = ByteArrayOutputStream()
        writeExport(ExportBundle(sample.asOf,listOf(table)), ExportFormat.Csv, out)
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            assertEquals("manifest.json", requireNotNull(zip.nextEntry).name)
            assertEquals("notes.csv", requireNotNull(zip.nextEntry).name)
            val text = zip.readBytes().decodeToString()
            cells.take(5).forEach { assertTrue(text.contains("\"'$it\"")) }
            assertTrue(text.contains("\"Toko biasa\""))
            assertTrue(text.contains("\"-23\""))
        }
    }

    @Test fun plannedCashFlowExcludesTransfersAndAdjustmentsWithoutWrapping() {
        val seed = sample.planned.first().copy(transfer = null, balanceAdjustment = false)
        val rows = listOf(seed.copy(signed = Long.MAX_VALUE), seed.copy(signed = Long.MAX_VALUE),
            seed.copy(signed = -70L), seed.copy(transfer = "t", signed = 8L),
            seed.copy(transfer = "t", signed = -8L), seed.copy(balanceAdjustment = true, signed = 1L))
        val result = rows.planTotals()
        assertEquals(Long.MAX_VALUE.toBigInteger() * BigInteger.valueOf(2), result.income)
        assertEquals(70L.toBigInteger(), result.expense)
        assertEquals(result.income - 70L.toBigInteger(), result.net)
    }

    @Test fun editTrashRestoreAndEncryptedReopenReconcileWithoutLosingTransferLegs() {
        val start = sample.balances.values.sum()
        val draft = sample.begin().copy(digits = "43701", note = "Menu uji")
        val changed = sample.simulate(draft)
        val edit = changed.edit(changed.entries.single { it.id == draft.key }).copy(digits = "45678")
        val after = changed.simulate(edit)
        assertEquals(start - 45678L, after.balances.values.sum())
        val moved = after.begin().copy(kind = Kind.Transfer, to = sample.manualAccounts()[1], digits = "211000")
        val transfer = after.simulate(moved)
        val trashed = transfer.trash(moved.key)
        val restored = trashed.restore(trashed.deleted.last())
        val secret = key()
        val encoded = BookCodec.seal(Session(ledger = restored).committedBook()!!, secret)
        val reopened = BookCodec.open(encoded, secret).session().ledger!!
        assertEquals(transfer.balances, reopened.balances)
        assertEquals(start - 45678L, reopened.balances.values.sum())
        assertEquals(sample.verifyBalances().transfers + 1, reopened.verifyBalances().transfers)
        assertSame(reopened, reopened.simulate(moved))
        assertEquals(transfer.months.map { it.closing }, reopened.months.map { it.closing })
    }

    private fun largeBook(size: Int) {
        val first = sample.accounts.first()
        val source = sample.entries.first { it.isCashFlow && !it.category.protected }
        val rows = List(size) { i ->
            source.copy(id = "line-$i", account = first, date = sample.asOf.minusDays((i % 120).toLong()),
                note = if (i % 10 == 0) "UjiKhas73519" else "Belanja", splits = emptyList(), signed = if (i % 2 == 0) -17L else 29L)
        }.sortedByDescending { it.date }
        val book = sample.copy(entries = rows, planned = emptyList(), refunds = emptyList(), deleted = emptyList())
        assertEquals(size, book.verifyBalances().entries)
        assertSame(book.postedByDay, book.journal.groups(""))
        val all = book.journalResult(JournalQuery("", JournalFilter(), book.months.first().month))
        assertEquals(29L * size / 2, all.income)
        assertEquals(17L * size / 2, all.expense)
        val dates = JournalFilter(from = book.asOf.minusDays(29), until = book.asOf)
        val filtered = book.journalResult(JournalQuery("UjiKhas73519", dates, book.months.first().month))
        val matches = rows.count { it.date >= dates.from!! && it.note == "UjiKhas73519" }
        assertEquals(matches, filtered.count)
        assertEquals(-17L * matches, filtered.net)
        assertEquals(first.opening + 6L * size, book.balances.getValue(first))
        if (size >= 10000) {
            val secret = key()
            val encoded = BookCodec.seal(Session(ledger = book).committedBook()!!, secret)
            assertTrue(encoded.size <= BookCodec.limit)
            val expected = if (size == 50000) "Lajur.Lab/2" else "Lajur.Lab/1"
            assertEquals(expected, encoded.copyOfRange(0, expected.length).decodeToString())
            val file = File.createTempFile("encrypted-book", ".test")
            val restarted = try {
                file.writeBytes(encoded)
                BookCodec.open(file.readBytes(), secret).session().ledger!!
            } finally { file.delete() }
            assertEquals(book.entries, restarted.entries)
            val changed = encoded.copyOf()
            changed[expected.lastIndex] = (if (size == 50000) '1' else '2').code.toByte()
            assertTrue(runCatching { BookCodec.open(changed, secret) }.isFailure)
            assertEquals(book.verifyBalances(), restarted.verifyBalances())
            assertEquals(book.balances, restarted.balances)
        }
    }

    @Test fun reconcileSearch500() = largeBook(500)
    @Test fun reconcileSearch10000AndReopen() = largeBook(10000)
    @Test fun reconcileSearch50000AndReopenPackedBook() = largeBook(50000)
}
