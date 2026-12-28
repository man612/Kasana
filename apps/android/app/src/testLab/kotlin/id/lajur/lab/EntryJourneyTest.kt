package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class EntryJourneyTest {
    private val book by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }

    @Test fun highlightsExcludeIncomeMissingDatesAndFinishedSchedules() {
        val base=book.bills.first().copy(direction=Kind.Expense,active=true,completed=false,due=book.asOf)
        val earlier=base.copy(id="early",due=book.asOf.minusDays(2),expectedAmount=null)
        val excluded=listOf(base.copy(direction=Kind.Income),base.copy(active=false),base.copy(completed=true),
            base.copy(due=null))
        assertNull(excluded.firstExpenseDue())
        assertEquals(earlier,(excluded+base+earlier).firstExpenseDue())
        assertNull((excluded+earlier).firstExpenseDue()?.expectedAmount)
        assertEquals("59%",spendingShare(2045000L,3452000L))
        assertEquals("0%",spendingShare(0L,0L))
        assertEquals("<1%",spendingShare(1L,Long.MAX_VALUE))
        assertEquals(">99%",spendingShare(Long.MAX_VALUE-1,Long.MAX_VALUE))
        assertEquals("100%",spendingShare(735L,735L))
    }

    @Test fun splitPercentageRoundsOnlyTheDisplayAndPreservesNearBoundaries() {
        assertEquals("25",splitPercent(25000L,100001L))
        assertEquals("90",splitPercent(90000L,100001L))
        assertEquals("<1",splitPercent(1L,999999999999L))
        assertEquals(">99",splitPercent(999999999998L,999999999999L))
        assertEquals("100",splitPercent(999999999999L,999999999999L))
    }

    @Test fun evenAllocationProtectsEnteredRowsAndLeavesOddRupiahInMainCategory() {
        val empty=SplitDraft()
        val fixed=SplitDraft(digits="25001",note="Fixed")
        val rows=listOf(empty,fixed,SplitDraft())
        val share=requireNotNull(splitShare(100001L,rows))
        assertEquals(25000L,share)
        assertEquals(25001L,fixed.amount)
        assertEquals(33333L,splitShare(100001L,listOf(empty,SplitDraft())))
        assertEquals(33335L,100001L-2*requireNotNull(splitShare(100001L,listOf(empty,SplitDraft()))))
        assertNull(splitShare(null,rows))
        assertNull(splitShare(1L,listOf(empty)))
        assertNull(splitShare(20000L,rows))
        assertNull(splitShare(40000L,listOf(fixed)))
        assertNull(splitShare(50000L,listOf(empty,fixed.copy(digits="1234567890123"))))
        assertEquals(499999999999L,splitShare(999999999999L,listOf(empty)))
    }

    @Test fun projectionPicksByElapsedTimeAndClampsOutsideTheChart() {
        val samples=listOf(ProjectionSample(0f,100,"a"),ProjectionSample(.05f,90,"b"),ProjectionSample(1f,0,"c"))
        assertEquals(0,nearestProjection(samples,-.05f))
        assertEquals(1,nearestProjection(samples,.04f))
        assertEquals(1,nearestProjection(samples,.52f))
        assertEquals(2,nearestProjection(samples,.6f))
        assertEquals(2,nearestProjection(samples,1.1f))
        assertEquals(0,nearestProjection(samples.take(1),.9f))
    }

    @Test fun settingsShortcutsResolveToTheExpectedPanelWithoutChangingBooks(){
        val initial=Session(ledger=book,panel=Panel.Directory)
        val paths=mapOf(
            "/settings/language" to Panel.Language,
            "/settings/general" to Panel.General,
            "/settings/security" to Panel.SecurityMethods,
            "/settings/plan-billing" to Panel.Billing,
            "/settings/currencies" to Panel.Currencies,
            "/settings/categories" to Panel.Categories,
            "/settings/data-management" to Panel.DataImport,
            "/settings/ai" to Panel.AiFeatures,
            "/settings/shared-with-me" to Panel.SharedWithMe,
            "/settings/household" to Panel.Household,
            "/settings/admin" to Panel.Administration,
            "/settings/payees/settings" to Panel.PayeeSettings,
            "/settings/data-management/export/configure" to Panel.DataExportConfigure,
            "/settings/security/sessions" to Panel.SecuritySessions,
            "/settings/security/login-methods" to Panel.SecurityMethods,
            "/settings/ai/connected-apps" to Panel.AiConnectedApps,
            "/settings/ai/models" to Panel.AiModels
        )
        for((path,panel) in paths){
            val opened=initial.openInternalPath(path,book)
            assertEquals(path,panel,opened.panel)
            assertSame(book,opened.ledger)
        }
        val hit=book.directoryIndex().first{it.route==FeatureRoute.Categories}
        val detail=initial.openDirectoryHit(book,hit)
        assertEquals(Panel.CategoryDetail,detail.panel)
        assertEquals(hit.id,detail.selectedEntityId)
        assertEquals(Panel.Directory,detail.back().panel)
    }

    @Test fun planningAndAssetShortcutsResolveToTheExpectedPanel(){
        val data=book.changeLoan(LoanChange.Save("loan","Pinjaman uji",LoanKind.Personal,12_000_000,10_000_000,12.0,24,
            book.asOf.minusMonths(2),900_000,1_000_000,31,"Pemberi uji","123",true))
            .changeVehicle(VehicleChange.Save("vehicle-test","Kendaraan uji","Honda","Scooter","",2024,"",12000,
                100_000_000,book.asOf.minusYears(1),VehicleMethod(VehicleType.Scooter,VehiclePreset.Default),true))
            .savePortfolio(Portfolio("import-p","Uji impor"))
            .saveVentureDeal(VentureDeal("deal","Uji venture",book.asOf.minusDays(10),null,principal=100_000L))
            .changeAccountGroup(AccountGroupChange.Create("root","Grup uji",null,"","#557FC5"))
        val initial=Session(ledger=data,panel=Panel.Directory)
        val hits=data.directoryIndex()
        for((route,panel) in mapOf(
            FeatureRoute.Loans to Panel.LoanDetail,FeatureRoute.Inventory to Panel.VehicleDetail,
            FeatureRoute.Investments to Panel.PortfolioDetail,FeatureRoute.Venture to Panel.VentureDealDetail,
            FeatureRoute.AccountGroups to Panel.AccountGroupDetail,FeatureRoute.Budget to Panel.BudgetLineDetail,
            FeatureRoute.Goals to Panel.GoalDetail,FeatureRoute.Trackers to Panel.TrackerDetail,
            FeatureRoute.Subscriptions to Panel.BillDetail)){
            val hit=requireNotNull(hits.firstOrNull{it.route==route}){route.name}
            val opened=initial.openDirectoryHit(data,hit)
            assertEquals(route.name,panel,opened.panel)
            assertSame(data,opened.ledger)
            assertEquals(Panel.Directory,opened.back().panel)
        }
        for((path,panel) in mapOf("/venture/platforms" to Panel.VenturePlatforms,"/settings/accounts" to Panel.AccountGroups)){
            val opened=initial.openInternalPath(path,data)
            assertEquals(path,panel,opened.panel)
            assertSame(data,opened.ledger)
        }
    }

    @Test fun directoryResolvesOnlyCurrentObjectsAndReturnsToSearch() {
        val hits = book.directoryIndex()
        val initial = Session(ledger = book, panel = Panel.Directory)
        assertEquals(hits.size, hits.distinctBy { it.key }.size)
        assertTrue(hits.map { it.route }.distinct().size >= 8)
        for (hit in hits) {
            val opened = initial.openDirectoryHit(book, hit)
            assertNotEquals(Panel.Directory, opened.panel)
            assertSame(book, opened.ledger)
            assertEquals(Panel.Directory, opened.back().panel)
            assertSame(initial, initial.openDirectoryHit(book, hit.copy(id = "missing-id")))
        }
        assertSame(initial, initial.openDirectoryHit(book.copy(), hits.first()))
        val busy = initial.copy(saving = true)
        assertSame(busy, busy.openDirectoryHit(book, hits.first()))
    }

    @Test fun contextDraftUsesDefaultsAndCancellationKeepsParent() {
        val initial = Session(ledger = book, panel = Panel.Directory)
        for (hit in book.directoryIndex().filter { it.route in listOf(FeatureRoute.Payees, FeatureRoute.Tags,
                FeatureRoute.Categories, FeatureRoute.AccountList) }) {
            val parent = initial.openDirectoryHit(book, hit)
            val session = parent.contextEntry(book, requireNotNull(parent.panel))
            if (hit.route == FeatureRoute.Categories && book.categories.single { it.id == hit.id }.protected) {
                assertSame(parent, session)
                continue
            }
            val draft = requireNotNull(session.draft)
            when (hit.route) {
                FeatureRoute.AccountList -> assertEquals(hit.id, draft.from.id)
                FeatureRoute.Categories -> assertEquals(hit.id, draft.category.id)
                FeatureRoute.Tags -> assertTrue(hit.id in draft.tagIds)
                FeatureRoute.Payees -> assertEquals(hit.id, draft.payeeId)
                else -> fail()
            }
            assertSame(book, session.ledger)
            assertEquals(parent.panel, session.back().panel)
            assertEquals(Panel.Discard, session.copy(draft = draft.copy(note = "X")).back().panel)
        }
        val planned = initial.copy(panel = Panel.Planned).contextEntry(book, Panel.Planned)
        assertTrue(planned.draft!!.isPlanned)
        assertEquals(book.asOf.plusDays(1), planned.draft!!.date)
        assertEquals(Panel.Planned, planned.back().panel)
    }

    @Test fun dailyNetUsesOnlyAttributedFlowIncludingSplits() {
        val seed = book.begin()
        val category = book.categories.first { !it.protected && it != seed.category }
        val changed = book.simulate(seed.copy(digits = "90000", note = "A123test",
            splits = listOf(SplitDraft(category = category, digits = "32000"))))
        val result = changed.journalResult(JournalQuery("A123test", JournalFilter(categoryId = category.id), book.months.first().month))
        assertEquals(-32000L, result.netOn(book.asOf))
        assertEquals(0L, result.netOn(book.asOf.plusDays(1)))
        listOf(JournalFilter(), JournalFilter(kind = Kind.Transfer), JournalFilter(categoryId = category.id)).forEach {
            val all = changed.journalResult(JournalQuery("", it, book.months.first().month))
            assertEquals(all.net, all.groups.keys.sumOf(all::netOn))
        }
    }

    @Test fun wholeMoneyParsingNeverTurnsFractionsOrOverflowIntoSmallerTransactions() {
        assertEquals("1200000", entryDigits("Rp 1.200.000", false))
        assertEquals("25000", entryDigits("Rp 25,000", true))
        listOf("2,50", "2.5", "12x", "-12", "1e6", "1234567890123").forEach {
            assertFalse(entryDigits(it, false).wholeInput())
            assertFalse(entryDigits(it, true).wholeInput())
        }
    }

    @Test fun ruleFoundByNameReturnsToSearchOnlyAfterResolvingDirtyState() {
        val rule = AutoRule("example", "Transport")
        val data = book.copy(catalog = book.catalog.copy(automations = listOf(rule)))
        val search = Session(ledger = data, panel = Panel.Directory)
        val edit = search.openDirectoryHit(data, data.directoryIndex().single { it.route == FeatureRoute.Automations })
        assertEquals(Panel.AutomationEditor, edit.panel)
        assertEquals(Panel.Directory, edit.back().panel)
        val changed = edit.copy(autoDraft = rule.copy(name = "Transport A"))
        assertEquals(Panel.AutomationDiscard, changed.back().panel)
        assertEquals(changed, changed.back().back())
        val discard = changed.back().closeAutomationDetail()
        assertEquals(Panel.Directory, discard.panel)
        assertNull(discard.autoDraft)
        assertSame(data, discard.ledger)
    }

    @Test fun receiptAmountsAgreeWithBudgetAndExcludePlansAndTransfers() {
        val plan = requireNotNull(book.catalog.budget)
        val expected = plan.lines.associate { line ->
            line.id to book.budgetAllocations(line, plan).associate { it.first.id to it.second }
        }
        assertTrue(expected.values.any { it.isNotEmpty() })
        for (row in book.entries + book.planned) {
            val amounts = expected.mapNotNull { (id, values) -> values[row.id]?.let { id to it } }.toMap()
            assertEquals(amounts, book.receiptBudgetAmounts(row))
        }
    }

    @Test fun splitReceiptExplainsOnlyTheAmountForEachLine() {
        val plan = requireNotNull(book.catalog.budget)
        val byLine = book.categories.filter { !it.protected }.mapNotNull { c ->
            book.lineOwner(c.id, plan.categoryOwners())?.let { it to c }
        }.toMap().entries.toList()
        val (first, second) = byLine
        val draft = book.begin().chooseCategory(first.value).copy(digits = "90000",
            splits = listOf(SplitDraft(category = second.value, digits = "32000")))
        val data = book.simulate(draft)
        val row = data.entries.single { it.id == draft.key }
        assertEquals(mapOf(first.key to -58000L, second.key to -32000L), data.receiptBudgetAmounts(row))
        assertTrue(data.receiptBudgetAmounts(row.copy(date = plan.end)).isEmpty())
        assertTrue(data.receiptBudgetAmounts(row.copy(isPlanned = true)).isEmpty())
    }

    @Test fun similarEntryNeedsMoreEvidenceThanAnAmountAndNeverComparesEditsToThemselves() {
        val first = book.begin().copy(digits = "43721", note = "Kopi  sore")
        val data = book.simulate(first)
        val again = first.copy(key = "other", note = " kopi sore ", time = java.time.LocalTime.NOON)
        assertEquals(first.key, data.similarEntry(again)?.id)
        assertNull(data.similarEntry(again.copy(note = "Sarapan")))
        assertNull(data.similarEntry(again.copy(date = book.asOf.minusDays(1))))
        assertNull(data.similarEntry(again.copy(digits = "43722")))
        assertNull(data.similarEntry(again.copy(kind = Kind.Income)))
        assertNull(data.similarEntry(again.copy(isPlanned = true)))
        assertNull(data.similarEntry(again.copy(from = book.accounts.first { it != first.from })))
        assertNull(data.similarEntry(data.edit(data.entries.first { it.id == first.key })))
        assertNull(data.similarEntry(first))
        val referenced = book.simulate(first.copy(reference = "ABC-3045"))
        assertEquals(first.key, referenced.similarEntry(again.copy(note = "Revisi", reference = " ABC-3045 "))?.id)
        assertNull(referenced.similarEntry(again.copy(reference = "ABC-3046")))
        val blank = first.copy(note = "", time = java.time.LocalTime.of(9, 5))
        val cash = book.simulate(blank)
        assertNull(cash.similarEntry(blank.copy(key = "evening", time = java.time.LocalTime.of(17, 5))))
        assertNotNull(cash.similarEntry(blank.copy(key = "same-minute")))
        assertNull(data.trash(first.key).similarEntry(again))
    }

    @Test fun similarTransferChecksDestinationAndNeverMatchesAnIncomeOrReverseLeg() {
        val first = book.begin().copy(kind = Kind.Transfer, digits = "45733", note = "Pindah saldo",
            to = book.manualAccounts()[1])
        val data = book.simulate(first)
        val again = first.copy(key = "copy")
        assertEquals(first.key, data.similarEntry(again)?.id)
        assertNull(data.similarEntry(again.copy(to = book.manualAccounts()[2])))
        assertNull(data.similarEntry(again.copy(from = requireNotNull(first.to), to = first.from)))
        assertNull(data.similarEntry(again.copy(kind = Kind.Expense, to = null)))
        val plan = book.planned.first { it.transfer == null && !it.balanceAdjustment }
        val future = book.edit(plan).copy(editingId = null)
        assertNotNull(book.similarEntry(future))
        assertNull(book.similarEntry(future.copy(isPlanned = false)))
    }

    @Test fun transferReviewRanksStrongEvidenceAndNeverCountsEditedOrReciprocalLegs(){
        val from=book.manualAccounts().first()
        val to=book.manualAccounts().first{it!=from}
        val first=book.begin(from).copy(kind=Kind.Transfer,digits="178921",to=to,note="Dana",reference="REF-01")
        val second=first.copy(key="other",reference=null)
        val third=first.copy(key="different",reference="REF-02")
        val prior=book.simulate(first).simulate(second).simulate(third)
        val next=first.copy(key="next",reference=" REF-01 ")
        val matches=prior.similarEntries(next)
        assertEquals(listOf(first.key,second.key),matches.map{it.id})
        assertTrue(matches.all{it.signed<0 && it.account==from})
        val consent=SimilarEntry(next,matches.first(),matches)
        assertTrue(consent.covers(matches))
        assertFalse(consent.covers(matches.dropLast(1)))
        assertFalse(consent.covers(matches.reversed()))
        assertFalse(consent.covers(matches.map{it.copy()}))
        assertTrue(prior.similarEntries(next.copy(from=to,to=from)).isEmpty())
        val edit=prior.edit(prior.entries.single{it.id==first.key+":in"})
        assertEquals(listOf(second.key),prior.similarEntries(edit).map{it.id})
        val after=prior.simulate(edit.copy(note="Catatan baru"))
        assertEquals(prior.entries.size,after.entries.size)
        assertEquals(prior.balances,after.balances)
        assertEquals(2,after.entries.count{it.transfer==first.key})
    }

    @Test fun localStatusFollowsActualWritesAndDoesNotSerializeReviewOrMistakeAFailedRetryForSuccess() {
        val initial = Session(ledger = book)
        val draft = book.begin().copy(digits = "38231", note = "Tiket")
        val changed = initial.copy(ledger = book.simulate(draft))
        val snapshot = requireNotNull(changed.committedBook())
        val other = draft.copy(key = "different")
        val pending = changed.copy(draft = other, similar = SimilarEntry(other, snapshot.entries.first()))
        assertEquals(snapshot, pending.committedBook())
        assertNull(snapshot.session().similar)
        assertNull(snapshot.session().draft)
        var stored = initial.committedBook()
        var fail = true
        val disk = BookPersistence(object : BookStore {
            override fun read() = stored
            override fun save(book: LocalBook) {
                if (fail) throw java.io.IOException("Synthetic full storage")
                stored = book
            }
            override fun remove() { stored = null }
        })
        kotlinx.coroutines.runBlocking {
            val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
            val stream = kotlinx.coroutines.flow.MutableStateFlow(initial)
            try {
                disk.start(scope, stream)
                assertEquals(DiskStatus.Off, disk.state.value)
                assertEquals(initial.committedBook(), disk.open()?.committedBook())
                assertTrue(disk.includes(initial))
                assertFalse(disk.includes(changed))
                disk.resumeRestored()
                stream.value = changed
                suspend fun waitFor(expected: DiskStatus) = kotlinx.coroutines.withTimeout(6000L) {
                    while (disk.state.value != expected) kotlinx.coroutines.delay(5)
                }
                waitFor(DiskStatus.WriteFailed)
                assertEquals(initial.committedBook(), stored)
                assertFalse(disk.includes(changed))
                fail = false
                disk.enable()
                waitFor(DiskStatus.Saved)
                assertTrue(disk.includes(pending))
                assertEquals(snapshot, stored)
                disk.remove()
                waitFor(DiskStatus.Off)
                assertNull(stored)
                assertFalse(disk.includes(changed))
            } finally {
                scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            }
        }
    }
}
