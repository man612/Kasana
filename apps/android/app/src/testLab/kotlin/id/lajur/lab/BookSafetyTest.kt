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

    @Test fun uncertainDeleteNeverAuthorizesRetryOrReplacementOfAnUnknownCopy() = runBlocking {
        for(mode in listOf("lost-ack","different","unreadable","replaced-after-return","no-op")){
            val memory=Memory(base)
            var attempts=0
            val changed=base.copy(dark=base.dark!=true)
            val store=object:BookStore by memory{
                override fun remove(){
                    attempts++
                    when(mode){
                        "lost-ack"->memory.book=null
                        "different"->memory.book=changed
                        "unreadable"->memory.rejectRead=true
                        "replaced-after-return"->{memory.book=changed;return}
                        "no-op"->return
                    }
                    throw java.io.IOException("simulated loss")
                }
            }
            val owner=BookPersistence(BookGate().connect(store))
            val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
            try{
                val restored=owner.open()!!
                val sessions=MutableStateFlow(restored)
                owner.start(scope,sessions)
                owner.remove()
                val expected=if(mode=="no-op")DiskStatus.DeleteFailed else DiskStatus.Changed
                withTimeout(8000L){owner.state.first{it==expected}}
                owner.enable()
                if(mode!="no-op")owner.remove()
                sessions.value=restored.copy(dark=restored.dark!=true)
                assertEquals(expected,owner.state.value)
                assertEquals(1,attempts)
                assertEquals(when(mode){
                    "lost-ack"->null
                    "different","replaced-after-return"->changed
                    else->base
                },memory.book)
            }finally{scope.cancel()}
        }
    }

    @Test fun twoThousandChangesDuringOneBlockedPublicationWriteOnlyTheFirstAndLatest() = runBlocking {
        val started=CountDownLatch(1)
        val release=CountDownLatch(1)
        val memory=Memory(base)
        val writes=java.util.concurrent.CopyOnWriteArrayList<LocalBook>()
        val reads=java.util.concurrent.atomic.AtomicInteger()
        val store=object:BookStore by memory {
            override fun inspect():LocalBook? { reads.incrementAndGet();return memory.read() }
            override fun save(book:LocalBook) {
                writes.add(book)
                if(writes.size==1){
                    started.countDown()
                    check(release.await(15,TimeUnit.SECONDS))
                }
                memory.save(book)
            }
        }
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        try {
            val owner=BookPersistence(store)
            val initial=owner.open()!!
            val first=initial.copy(dark=initial.dark!=true)
            val states=MutableStateFlow(first)
            owner.start(scope,states)
            owner.resumeRestored()
            assertTrue(started.await(10,TimeUnit.SECONDS))
            val last=initial.copy(english=initial.english!=true)
            repeat(2000){states.value=if(it%2==0)initial else last}
            assertFalse(owner.includes(last))
            assertEquals(1,writes.size)
            release.countDown()
            withTimeout(15000){owner.state.first{it==DiskStatus.Saved && owner.includes(last)}}
            assertEquals(listOf(first.committedBook(),last.committedBook()),writes.toList())
            assertEquals(4,reads.get())
            assertEquals(3L,owner.publication.value)
            assertEquals(last.committedBook(),memory.read())
            assertFalse(owner.includes(first))
        } finally { release.countDown();scope.cancel() }
    }

    @Test fun writeFailureDuringBurstKeepsLatestUntilAnExplicitRetry() = runBlocking {
        val started=CountDownLatch(1)
        val release=CountDownLatch(1)
        val memory=Memory(base)
        val attempts=java.util.concurrent.atomic.AtomicInteger()
        val store=object:BookStore by memory {
            override fun save(book:LocalBook) {
                if(attempts.incrementAndGet()==1){
                    started.countDown()
                    check(release.await(15,TimeUnit.SECONDS))
                    throw java.io.IOException("interrupted before publish")
                }
                memory.save(book)
            }
        }
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        try {
            val owner=BookPersistence(store)
            val original=owner.open()!!
            val states=MutableStateFlow(original.copy(dark=original.dark!=true))
            owner.start(scope,states)
            owner.resumeRestored()
            assertTrue(started.await(10,TimeUnit.SECONDS))
            val next=original.copy(english=original.english!=true)
            states.value=next
            release.countDown()
            withTimeout(15000){owner.state.first{it==DiskStatus.WriteFailed}}
            assertEquals(base,memory.read())
            assertFalse(owner.includes(next))
            assertEquals(1,attempts.get())
            owner.enable()
            withTimeout(15000){owner.state.first{it==DiskStatus.Saved && owner.includes(next)}}
            assertEquals(2,attempts.get())
            assertEquals(next.committedBook(),memory.read())
            assertEquals(2L,owner.publication.value)
        } finally {release.countDown();scope.cancel()}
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

    @Test fun balancedFuturePostingsAndOverflowCannotPassTheWriteBoundary() {
        val row = sample.entries.first { it.isCashFlow }.copy(splits = emptyList(), signed = 1L)
        val future = row.copy(date = sample.asOf.plusDays(1))
        val rows = listOf(future, future.copy(id = "offset", signed = -1L))
        val invalid = base.copy(entries = rows, refunds = emptyList())
        assertTrue(runCatching { invalid.validate() }.isFailure)
        assertTrue(runCatching { sample.copy(entries = rows, refunds = emptyList()).verifyBalances() }.isFailure)
        val account = row.account.copy(opening = Long.MAX_VALUE)
        val overflow = base.copy(accounts = listOf(account), entries = listOf(row.copy(account = account)),
            planned = emptyList(), deleted = emptyList(), refunds = emptyList())
        assertTrue(runCatching { overflow.validate() }.exceptionOrNull() is ArithmeticException)
    }

    @Test fun dailyInspectionDetectsAnIntermediateErrorWithAnUnchangedClose() {
        val ledger = sample.copy()
        val first = java.time.YearMonth.from(ledger.asOf).minusMonths(11).atDay(1)
        val days = java.time.temporal.ChronoUnit.DAYS.between(first, ledger.asOf) + 1
        assertEquals(days, ledger.verifyBalances().days.toLong())
        val month = ledger.months.last()
        val close = month.closing
        val points = month.points as MutableList<DayPoint>
        points[1] = points[1].copy(value = points[1].value + 1)
        assertEquals(close, month.closing)
        assertTrue(runCatching { ledger.verifyBalances() }.isFailure)
    }

    @Test fun refundsAndTrashReconcileAcrossAllDailyPoints() {
        val credit = sample.entries.filter { it.refundable() && it.signed > 0 }.maxBy { it.date }
        val purchase = sample.refundCandidates(credit).first()
        val linked = sample.changeRefund(RefundShare(credit.id, purchase.id, 1L), false)
        val before = linked.verifyBalances()
        val removed = linked.trash(purchase.id)
        assertTrue(removed.verifyBalances().entries < before.entries)
        assertEquals(before, removed.restore(removed.deleted.last()).verifyBalances())
    }

    @Test fun transferEditReservesItsDestinationEvenIfTheOtherPostingIsInTrash() {
        val source = sample.begin().copy(key = "entry", digits = "40701")
        val first = sample.simulate(source)
        val entry = first.entries.single { it.id == source.key }
        val edit = first.edit(entry).copy(kind = Kind.Transfer, to = sample.manualAccounts()[1])
        val target = entry.copy(id = "entry:in", signed = -99L)
        val conflict = first.copy(entries = first.entries + target)
        val inTrash = conflict.trash(target.id)
        for (book in listOf(conflict, inTrash)) {
            assertTrue(book.accepts(edit))
            assertTrue(runCatching { book.simulate(edit) }.exceptionOrNull() is IllegalArgumentException)
            assertEquals(1, book.entries.count { it.id == "entry" })
            assertTrue(book.entries.none { it.transfer == "entry" })
        }
        val good = first.simulate(edit)
        assertEquals(2, good.entries.count { it.transfer == "entry" })
        assertEquals(sample.balances.values.sum(), good.balances.values.sum())
        assertSame(good, good.simulate(edit))
    }

    @Test fun differentPostingDaysCannotMasqueradeAsANeutralTransfer() {
        val leg = sample.entries.first { it.transfer != null }
        val skewed = sample.entries.map { if (it.id == leg.id) it.copy(date=it.date.minusDays(1)) else it }
        val changed = sample.copy(entries=skewed)
        assertEquals(sample.balances, changed.balances)
        assertTrue(runCatching { changed.verifyBalances() }.isFailure)
        assertTrue(runCatching { BookCodec.seal(base.copy(entries=skewed),key()) }.isFailure)
    }

    @Test fun futureOpeningAndAggregateOverflowCannotReplaceReadableBook() {
        val a = base.accounts[0].copy(opening=Long.MAX_VALUE)
        val b = base.accounts[1].copy(opening=1L)
        val empty = base.copy(accounts=listOf(a,b),entries=emptyList(),planned=emptyList(),deleted=emptyList(),refunds=emptyList())
        assertTrue(runCatching { empty.validate() }.exceptionOrNull() is ArithmeticException)
        val invalid = b.copy(openingDate=base.asOf.plusDays(1))
        assertTrue(runCatching { empty.copy(accounts=listOf(invalid)).validate() }.isFailure)
    }

    @Test fun clearedPeriodsCannotBeReopenedByScheduleEditOrReplay() {
        val bill = sample.bills.first().copy(type=BillType.Installment,historicalPaid=0,historicalLinks=0,maxOccurrences=3)
        val first = requireNotNull(bill.due)
        val start = sample.copy(bills=listOf(bill))
        val paid = start.changeBill(BillChange.Pay(bill.id,first,false,"first"))
        val due = requireNotNull(paid.bills.single().due)
        val skipped = paid.changeBill(BillChange.Skip(bill.id,due))
        val last = requireNotNull(skipped.bills.single().due)
        fun edit(date:java.time.LocalDate,count:Int) = BillChange.Save(bill.id,bill.name,bill.expectedAmount,bill.type,
            bill.frequency,bill.direction,bill.start,bill.end,date,bill.accountId,bill.categoryId,bill.notes,bill.color,count,false)
        for (bad in listOf(edit(first,3),edit(due,3),edit(last,2),BillChange.Pay(bill.id,first,true,"retry"))) {
            val error = runCatching { skipped.changeBill(bad) }.exceptionOrNull() as? BillFailure
            assertEquals(BillIssue.Schedule,error?.issue)
        }
        val done = skipped.changeBill(edit(last,3)).changeBill(BillChange.Pay(bill.id,last,false,"last"))
        assertTrue(done.bills.single().completed)
        assertEquals(3,done.bills.single().periods.size)
        assertEquals(sample.balances,done.balances)
    }


    private val now = java.time.LocalDateTime.of(2026,12,31,23,59)

    @Test fun partialRefundAcrossNewYearCannotDuplicateCashOrMoveTheOriginalPosting() {
        val initial=emptySession(now)
        val december=java.time.YearMonth.from(now)
        val old=initial.ledger!!.changeBudget(BudgetChange.SaveLine("old","Food",setOf("food"),null,true,december,250000L))
        val food=old.categories.single{it.id=="food"}
        val purchase=old.simulate(old.begin().copy(digits="12500",category=food))
        val next=initial.copy(ledger=purchase).atLocalTime(now.plusMinutes(1)).ledger!!
            .changeBudget(BudgetChange.NextMonth("monthly-$december",december.plusMonths(1)))
        val credit=next.simulate(next.begin().copy(kind=Kind.Income,digits="5000",category=food))
        val source=purchase.entries.single()
        val returned=credit.entries.single{it.signed>0}
        val share=RefundShare(returned.id,source.id,5000L)
        val linked=credit.changeRefund(share,false)
        val key=key()
        val copy=BookCodec.open(BookCodec.seal(initial.copy(ledger=linked).committedBook()!!,key),key).session().ledger!!
        assertEquals(listOf(share),copy.refunds)
        assertEquals(credit.balances,copy.balances)
        assertEquals(-7500L,copy.balances.values.single())
        assertEquals(credit.entries,copy.entries)
        val previous=copy.catalog.budgetHistory.single()
        val current=copy.catalog.budget!!
        assertEquals(previous,copy.catalog.planAt(source.date))
        assertEquals(current,copy.catalog.planAt(returned.date))
        assertEquals(-12500L,copy.budgetNet(previous.lines.single(),previous))
        assertEquals(5000L,copy.budgetNet(current.lines.single(),current))
        assertFalse(copy.accepts(copy.edit(source).copy(digits="1000")))
        copy.verifyBalances()
    }

    @Test fun leapDayChildSpendingEditsAndLastLineRemovalKeepTheOriginalPeriod() {
        val start=java.time.LocalDateTime.of(2028,2,29,23,59)
        val base=emptySession(start)
        val feb=java.time.YearMonth.from(start)
        val add=CategoryChange.Save("snack","Camilan","#dd8646","food-20-filled","food",emptySet(),false,true)
        val plan=base.ledger!!.changeCategory(add)
            .changeBudget(BudgetChange.SaveLine("feb","Food",setOf("food"),null,true,feb,999_999_999_999L))
        val spent=plan.simulate(plan.begin().copy(category=plan.categories.single{it.id=="snack"},digits="12500"))
        val march=base.copy(ledger=spent).atLocalTime(start.plusMinutes(1)).ledger!!
            .changeBudget(BudgetChange.NextMonth("monthly-$feb",feb.plusMonths(1)))
        val old=march.catalog.budgetHistory.single()
        val active=march.catalog.budget!!.lines.single()
        assertEquals(999_999_999_999L,active.assigned)
        assertEquals(old,march.catalog.planAt(start.toLocalDate()))
        assertEquals(-12500L,march.budgetNet(old.lines.single(),old))
        assertThrows(BudgetFailure::class.java){march.changeBudget(BudgetChange.Assign(active.id,1_000_000_000_000L))}
        assertThrows(CategoryFailure::class.java){march.changeCategory(add.copy(parentId=null,create=false))}
        assertThrows(CategoryFailure::class.java){march.changeCategory(CategoryChange.Delete("snack","other"))}
        val edited=march.simulate(march.edit(march.entries.single()).copy(digits="15000"))
        assertEquals(-15000L,edited.budgetNet(old.lines.single(),old))
        assertEquals(0L,edited.budgetNet(active,edited.catalog.budget!!))
        val empty=edited.changeBudget(BudgetChange.DeleteLine(active.id))
        val april=base.copy(ledger=empty).atLocalTime(start.plusMinutes(1).plusMonths(1)).ledger!!
            .changeBudget(BudgetChange.NextMonth("monthly-2028-03",feb.plusMonths(2)))
        val k=key()
        val reopened=BookCodec.open(BookCodec.seal(base.copy(ledger=april).committedBook()!!,k),k).session().ledger!!
        assertEquals(2,reopened.catalog.budgetHistory.size)
        assertTrue(reopened.catalog.budgetHistory.last().lines.isEmpty())
        assertTrue(reopened.catalog.budget!!.lines.isEmpty())
        assertEquals(old,reopened.catalog.budgetHistory.first())
        assertEquals(-15000L,reopened.balances.values.single())
        assertEquals(mapOf("feb" to -15000L),reopened.receiptBudgetAmounts(reopened.entries.single()))
    }

    @Test fun unreadablePublicationOfFirstArchiveCannotBeRetriedOrDeleted() = runBlocking {
        val before=emptySession(now)
        val plan=before.ledger!!.changeBudget(BudgetChange.SaveLine("old","Food",setOf("food"),null,true,
            java.time.YearMonth.from(now),250000L))
        val initial=before.copy(ledger=plan).committedBook()!!
        val key=key()
        val disk=object : BookStore {
            @Volatile var payload=BookCodec.seal(initial,key)
            @Volatile var blocked=false
            @Volatile var saves=0
            override fun read():LocalBook { check(!blocked);return BookCodec.open(payload,key) }
            override fun save(book:LocalBook) {
                saves++
                payload=BookCodec.seal(book,key)
                blocked=true
                throw java.io.IOException("no readback")
            }
            override fun remove() { error("unsafe delete") }
        }
        val owner=BookPersistence(BookGate().connect(disk))
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        try {
            val opened=owner.open()!!
            val january=before.copy(ledger=plan).atLocalTime(now.plusMinutes(1))
            val next=january.copy(ledger=january.ledger!!.changeBudget(
                BudgetChange.NextMonth("monthly-2026-12",java.time.YearMonth.of(2027,1))))
            val states=MutableStateFlow(opened)
            owner.start(scope,states)
            owner.resumeRestored()
            states.value=next
            withTimeout(8000L){ owner.state.first{it==DiskStatus.Changed} }
            disk.blocked=false
            owner.enable()
            owner.remove()
            assertEquals(DiskStatus.Changed,owner.state.value)
            assertFalse(owner.includes(next))
            assertEquals(1,disk.saves)
            assertEquals(next.committedBook(),disk.read())
            assertEquals(plan.catalog.budget,disk.read().catalog.budgetHistory.single())
        } finally { scope.cancel() }
    }

    @Test fun firstAllocationSurvivesEncryptedReopenWithoutTouchingMoneyOrImportingShares() {
        val original=emptySession(now)
        assertEquals(emptySharing(),original.sharingLab)
        val book=original.ledger!!
        val first=BudgetChange.SaveLine("groceries","Makan",setOf("food"),null,true,java.time.YearMonth.from(book.asOf))
        assertThrows(BudgetFailure::class.java){book.changeBudget(first.copy(categories=setOf("transfer")))}
        assertThrows(BudgetFailure::class.java){book.changeBudget(first.copy(firstMonth=first.firstMonth!!.plusMonths(1)))}
        assertThrows(BudgetFailure::class.java){book.changeBudget(first.copy(create=false))}
        assertThrows(BudgetFailure::class.java){book.changeBudget(first.copy(initialAmount=-1L))}
        assertThrows(BudgetFailure::class.java){book.changeBudget(first.copy(initialAmount=1_000_000_000_000L))}
        assertThrows(BudgetFailure::class.java){book.changeBudget(first.copy(firstMonth=null))}
        assertNull(book.catalog.budget)
        val allocated=book.changeBudget(first).changeBudget(BudgetChange.Assign(first.id,250000L))
        assertThrows(BudgetFailure::class.java){allocated.changeBudget(first.copy(id="stale",categories=setOf("other")))}
        assertEquals(book.balances,allocated.balances)
        val posted=allocated.simulate(allocated.begin().copy(category=allocated.categories.single{it.id=="food"},digits="12500"))
        val secret=key()
        val stored=original.copy(ledger=posted,sharingLab=sampleSharing()).committedBook()!!
        val opened=BookCodec.open(BookCodec.seal(stored,secret),secret).session().atLocalTime(now.plusMinutes(1))
        assertEquals(emptySharing(),opened.sharingLab)
        assertTrue(sampleSharing().received.isNotEmpty())
        val ledger=opened.ledger!!
        val plan=ledger.catalog.budget!!
        assertEquals(now.toLocalDate().withDayOfMonth(1),plan.start)
        assertEquals(now.toLocalDate().plusDays(1),plan.end)
        assertEquals(plan.end,ledger.asOf)
        assertEquals(250000L,plan.lines.single().assigned)
        val next=ledger.simulate(ledger.begin().copy(category=ledger.categories.single{it.id=="food"},digits="7000"))
        assertEquals(-12500L,next.budgetNet(plan.lines.single(),plan))
        assertEquals(-19500L,next.balances.values.single())
        assertEquals(2,next.entries.size)
    }

    @Test fun monthlyHistoryPreservesJournalExportAndEncryptedBookAcrossTheYear() {
        val start=emptySession(now)
        val december=java.time.YearMonth.from(now)
        val january=december.plusMonths(1)
        val planned=start.ledger!!.changeBudget(BudgetChange.SaveLine("original","Food",setOf("food"),null,true,december,250000L))
        fun Ledger.spend(n:String)=simulate(begin().copy(category=categories.single{it.id=="food"},digits=n))
        val posted=planned.spend("12500")
        val secret=key()
        val prior=start.copy(ledger=posted).committedBook()!!
        assertEquals(1,prior.version)
        val oldBytes=BookCodec.seal(prior,secret)
        val current=BookCodec.open(oldBytes,secret).session().atLocalTime(now.plusMinutes(1))
        val book=current.ledger!!.spend("7000")
        val widget=WidgetPlacement(WidgetId.Budget)
        assertNull(book.widget(widget,book.months.first(),false).amount)
        val onlyJanuary=ExportSpec(groups=setOf(ExportGroup.Budgets),from=january.atDay(1))
        val before=book.exportBundle(onlyJanuary).tables
        assertTrue(before.single{it.name=="manifest"}.rows.isNotEmpty())
        for (name in listOf("budgets","budget_lines","budget_groups")) {
            assertTrue(name,before.single{it.name==name}.rows.isEmpty())
        }
        val command=BudgetChange.NextMonth("monthly-$december",january)
        assertThrows(BudgetFailure::class.java){posted.changeBudget(command)}
        val next=book.changeBudget(command)
        assertThrows(BudgetFailure::class.java){next.changeBudget(command)}
        val fresh=next.catalog.budget!!.lines.single()
        assertNotEquals("original",fresh.id)
        assertEquals(250000L,fresh.assigned)
        assertEquals(book.entries,next.entries)
        assertEquals(book.balances,next.balances)
        val changed=next.changeBudget(BudgetChange.Assign(fresh.id,100000L))
        val data=current.copy(ledger=changed).committedBook()!!
        assertEquals(2,data.version)
        val restored=BookCodec.open(BookCodec.seal(data,secret),secret).session().ledger!!
        assertEquals(-19500L,restored.balances.values.single())
        assertEquals(93000L,restored.widget(widget,restored.months.first(),false).amount)
        assertEquals(237500L,restored.widget(widget,restored.months[1],false).amount)
        assertEquals(mapOf("original" to -12500L),restored.receiptBudgetAmounts(posted.entries.single()))
        assertEquals(-12500L,restored.journalResult(JournalQuery("",JournalFilter(source=JournalSource.Budget("original")),january)).net)
        val rows=restored.exportBundle(onlyJanuary).tables.single{it.name=="budget_lines"}.rows
        assertEquals(fresh.id,rows.single()[1])
        assertEquals(2,restored.exportBundle(onlyJanuary.copy(from=null)).tables.single{it.name=="budgets"}.rows.size)
        assertThrows(CategoryFailure::class.java){restored.changeCategory(CategoryChange.Delete("food","other"))}
        val history=data.catalog.budgetHistory
        assertThrows(IllegalArgumentException::class.java){data.copy(catalog=data.catalog.copy(budgetHistory=history+history)).session()}
        assertThrows(IllegalArgumentException::class.java){data.copy(version=1).session()}
        assertEquals(prior,BookCodec.open(oldBytes,secret))
    }

    @Test fun skippedMonthsStayEmptyAndOldBudgetCannotBeReplayed() {
        val month=java.time.YearMonth.from(now)
        val original=emptySession(now)
        val plan=original.ledger!!.changeBudget(BudgetChange.SaveLine("a","Makan",setOf("food"),null,true,month,300000L))
        val later=original.copy(ledger=plan).atLocalTime(now.plusMonths(3)).ledger!!
        val copied=later.changeBudget(BudgetChange.NextMonth("monthly-$month",month.plusMonths(3)))
        assertEquals(2,copied.catalog.periods().size)
        assertNull(copied.catalog.planAt(month.plusMonths(2).atDay(1)))
        assertThrows(BudgetFailure::class.java){
            copied.changeBudget(BudgetChange.SaveLine("a","Stale",setOf("other"),null,true))
        }
        assertEquals(plan.balances,copied.balances)
    }

    @Test fun freshWalletIsIndependentAndReconcilesAfterReopen() {
        val fresh = emptySession(now)
        val l = requireNotNull(fresh.ledger)
        assertNotEquals(l.accounts.single().id, emptySession(now).ledger!!.accounts.single().id)
        assertEquals(0L, l.balances.values.single())
        assertTrue(l.entries.isEmpty() && l.planned.isEmpty() && l.bills.isEmpty())
        assertEquals(Catalog(accounts = mapOf(l.accounts.single().id to AccountInfo("cash",0L,"cash"))), l.catalog)
        val draft = l.begin().copy(digits = "12500")
        val posted = l.simulate(draft)
        val k = key()
        val encoded = BookCodec.seal(fresh.copy(ledger = posted).committedBook()!!, k)
        val loaded = BookCodec.open(encoded,k).session().atLocalTime(now.plusMinutes(1))
        assertTrue(loaded.startedEmpty)
        val book = requireNotNull(loaded.ledger)
        assertEquals(now.toLocalDate().plusDays(1), book.asOf)
        assertEquals(now.toLocalDate(), book.entries.single().date)
        assertEquals(-12500L, book.balances.values.single())
        assertEquals(book.asOf, loaded.atLocalTime(now.minusDays(1)).ledger!!.asOf)
        assertEquals(book, book.simulate(draft))
        val active = loaded.copy(panel = Panel.Editor, draft = book.begin())
        assertSame(active, active.atLocalTime(now.plusDays(2)))
    }

    @Test fun creatingRequiresAnAbsentBookAndReadbackBeforeSuccess() = runBlocking {
        val memory = Memory(null)
        val storage = BookPersistence(memory)
        val fresh = emptySession(now)
        assertFalse(storage.create(fresh))
        assertNull(storage.open())
        assertFalse(storage.create(base.session()))
        assertTrue(storage.create(fresh))
        assertTrue(storage.includes(fresh))
        assertFalse(storage.create(emptySession(now)))
        assertEquals(fresh.committedBook(), memory.book)
        val cold = BookPersistence(memory)
        assertTrue(cold.open()!!.startedEmpty)
        assertFalse(cold.create(emptySession(now)))
        assertEquals(fresh.committedBook(), memory.book)
    }

    @Test fun competingCreationAndUncertainCommitNeverResetABook() = runBlocking {
        val memory = Memory(null)
        val owner = BookPersistence(memory)
        assertNull(owner.open())
        memory.book = base
        assertFalse(owner.create(emptySession(now)))
        assertEquals(base,memory.book)
        assertEquals(DiskStatus.ReadFailed,owner.state.value)
        assertFalse(owner.create(emptySession(now)))
        assertEquals(base, owner.open()!!.committedBook())
        for (rename in listOf(true,false)) {
            val disk = Memory(null)
            val failing = object : BookStore by disk {
                override fun save(book: LocalBook) {
                    if (rename) disk.save(book)
                    throw java.io.IOException()
                }
            }
            val storage = BookPersistence(failing)
            val first = emptySession(now)
            assertNull(storage.open())
            assertFalse(storage.create(first))
            assertFalse(storage.includes(first))
            assertFalse(storage.create(emptySession(now)))
            assertEquals(if (rename) first.committedBook() else null, disk.book)
            assertEquals(rename,storage.open() != null)
        }
    }

    @Test fun firstAutosaveSurvivesWriterLossAndColdReconstruction() = runBlocking {
        val k = key()
        val disk = object : BookStore {
            @Volatile var data: ByteArray? = null
            override fun read() = data?.let { BookCodec.open(it, k) }
            override fun save(book: LocalBook) { data = BookCodec.seal(book, k) }
            override fun remove() { error("Unexpected delete") }
        }
        val storage = BookPersistence(BookGate().connect(disk))
        val states = MutableStateFlow(Session())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val fresh = emptySession(java.time.LocalDateTime.now())
        val l = fresh.ledger!!
        val draft = l.begin().copy(digits = "12500", note = "synthetic")
        val updated = fresh.copy(ledger = l.simulate(draft), undoLedger = l, filter = "volatile")
        try {
            storage.start(scope, states)
            assertNull(storage.open())
            assertTrue(storage.create(fresh))
            states.value = fresh
            storage.resumeRestored()
            states.value = updated
            withTimeout(8000L) { while (!storage.includes(updated)) delay(10L) }
        } finally { scope.cancel() }
        val sealed = disk.data!!.copyOf()
        val restored = BookPersistence(BookGate().connect(disk)).open()!!
        assertArrayEquals(sealed, disk.data)
        assertEquals("", restored.filter)
        assertNull(restored.undoLedger)
        assertTrue(restored.startedEmpty)
        val book = restored.ledger!!
        assertEquals(l.accounts,book.accounts)
        assertEquals(draft.key,book.entries.single().id)
        assertEquals(-12500L,book.balances.values.single())
        assertSame(book,book.simulate(draft))
    }

    @Test fun bothPreviousEnvelopesOpenWithoutARewriteOrAnOriginChange() = runBlocking {
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        val raw = json.encodeToString(LocalBook.serializer(),base).encodeToByteArray()
        assertFalse(raw.decodeToString().contains("\"startedEmpty\""))
        val k = key()
        for (packed in listOf(false,true)) {
            val header = (if (packed) "Lajur.Lab/2" else "Lajur.Lab/1").encodeToByteArray()
            val bytes = if (!packed) raw else ByteArrayOutputStream().apply {
                java.util.zip.GZIPOutputStream(this).use { it.write(raw) }
            }.toByteArray()
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE,k)
            cipher.updateAAD(header)
            val old = header + cipher.iv + cipher.doFinal(bytes)
            val disk = Memory(BookCodec.open(old,k))
            val original = disk.book
            val restored = BookPersistence(disk).open()!!
            assertFalse(restored.startedEmpty)
            assertSame(original,disk.book)
            assertEquals(base,restored.committedBook())
            assertArrayEquals(raw,json.encodeToString(LocalBook.serializer(),restored.committedBook()!!).encodeToByteArray())
            old[header.lastIndex] = '9'.code.toByte()
            assertTrue(runCatching { BookCodec.open(old,k) }.isFailure)
        }
        Unit
    }
}
