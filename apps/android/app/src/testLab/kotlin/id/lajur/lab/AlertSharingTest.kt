package id.lajur.lab

import id.lajur.mobile.*
import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class AlertSharingTest {
    private val sample by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private val tag get()=sample.catalog.tags.first().id
    private val now=1000000000000L

    @Test fun calendarUsesMondayQuarterBoundariesAndShortMonthFallback(){
        fun day(value:String)=LocalDate.parse(value)
        val leap=day("2024-02-29")
        assertEquals(leap,TagCadence.Monthly.next(leap,31))
        assertEquals(day("2025-02-28"),TagCadence.Monthly.next(day("2025-02-01"),31))
        assertEquals(day("2024-04-30"),TagCadence.Quarterly.next(leap,31))
        assertEquals(day("2025-01-31"),TagCadence.Yearly.next(leap,31))
        assertEquals(day("2024-03-04"),TagCadence.Weekly.next(leap,1))
        assertEquals(day("2024-03-04"),TagCadence.Weekly.next(day("2024-03-04"),1))
        assertEquals(day("2024-02-28"),TagCadence.Daily.from(leap))
        assertEquals(day("2024-02-23"),TagCadence.Weekly.from(leap))
        assertEquals(day("2024-03-03"),TagCadence.Monthly.from(day("2024-03-31")))
        assertEquals(day("2023-03-01"),TagCadence.Yearly.from(leap))
        assertEquals(day("2024-01-16"),TagCadence.Quarterly.from(day("2024-04-15")))
    }

    @Test fun tagLimitUsesEveryMatchingPostedAmountAndChecksStrictlyAbove(){
        val today=sample.asOf
        val seed=sample.entries.first{it.isCashFlow}.copy(date=today,tagIds=setOf(tag),signed=-100L,splits=emptyList())
        val list=(1..140).map{seed.copy(id="t-"+it)}+listOf(seed.copy(id="plus",signed=50L),
            seed.copy(id="adjust",balanceAdjustment=true,signed=25L),seed.copy(id="old",date=today.withDayOfMonth(1).minusDays(1)),
            seed.copy(id="other",tagIds=emptySet()))
        val book=sample.copy(entries=list,planned=listOf(seed.copy(id="plan",isPlanned=true)),refunds=emptyList())
        val rule=TagAlert(tag,TagCadence.Immediate,threshold=14075)
        val result=book.evaluateTag(rule)
        assertEquals(142,result.ids.size)
        assertEquals(14075.toBigInteger(),result.amount)
        assertFalse(result.triggered)
        assertTrue(book.evaluateTag(rule.copy(threshold=14074)).triggered)
        assertFalse(book.evaluateTag(rule.copy(threshold=14074,enabled=false)).triggered)
        val read=rule.copy(threshold=null,reviewed=result.ids)
        assertFalse(book.evaluateTag(read).triggered)
        assertTrue(book.copy(entries=list+seed.copy(id="new")).evaluateTag(read).triggered)
    }

    @Test fun editingAnAlertRejectsDuplicatesStaleRowsAndUnrelatedTags(){
        val s=Session(ledger=sample,panel=Panel.TagDetail,selectedEntityId=tag)
        val rule=TagAlert(tag,TagCadence.Monthly,31)
        val current=s.setTagAlert(sample,null,rule)
        assertEquals(listOf(rule),current.tagAlerts)
        for(invalid in listOf(rule.copy(enabled=false),rule.copy(day=32),rule.copy(tag="other"),rule.copy(threshold=0),
            rule.copy(cadence=TagCadence.Weekly)))assertSame(current,current.setTagAlert(sample,null,invalid))
        assertSame(current,current.setTagAlert(sample.copy(),rule,null))
        assertSame(current,current.setTagAlert(sample,rule.copy(),null))
        assertEquals(s,current.setTagAlert(sample,rule,null))
        assertSame(sample,current.ledger)
    }

    @Test fun localAccountOffersCannotCrossBooksOrRecipientsAndResendIsBounded(){
        val accounts=sample.manualAccounts()
        val session=Session(ledger=sample,panel=Panel.AccountDetail,selectedAccountId=accounts.first().id)
        val item=session.currentItem(sample)!!
        val permission=ShareAccess.normalized(item.kind,SharePermission.Write,ShareWriteScope.Own)!!
        for(mail in listOf("x","person@example.com",SHARE_SAMPLE_EMAIL))
            assertNull(session.previewInvite(sample,item,mail,permission,now))
        val proposal=session.previewInvite(sample,item,"  Guest@example.invalid ",permission,now)!!
        assertTrue(session.resourceInvites.isEmpty())
        for(changed in listOf(session.copy(selectedAccountId=accounts.last().id),session.copy(panel=null),
            session.copy(saving=true),session.copy(ledger=sample.copy())))
            assertSame(changed,changed.confirmInvite(sample,item,proposal,now))
        assertSame(session,session.confirmInvite(sample,item,proposal,proposal.expiresAt))
        var sent=session.confirmInvite(sample,item,proposal,now)
        assertEquals("guest@example.invalid",sent.resourceInvites.single().recipientEmail)
        assertSame(sent,sent.confirmInvite(sample,item,proposal,now))
        repeat(3){sent=sent.changeInvite(sample,item,sent.resourceInvites.single(),false,now+it)}
        assertEquals(3,sent.resourceInvites.single().recentResends.size)
        assertSame(sent,sent.changeInvite(sample,item,sent.resourceInvites.single(),false,now+4))
        val revoked=sent.changeInvite(sample,item,sent.resourceInvites.single(),true,now+5)
        assertEquals(ShareInvitationStatus.Revoked,revoked.resourceInvites.single().status)
        assertSame(sample,revoked.ledger)
        assertEquals(session.sharingLab,revoked.sharingLab)
        assertEquals(session.committedBook(),revoked.committedBook())
    }

    @Test fun trackerSharingDoesNotGrantAccountWriteScope(){
        val tracker=sample.catalog.trackers.first{it.status!=TrackerStatus.Archived}
        val s=Session(ledger=sample,panel=Panel.TrackerDetail,selectedEntityId=tracker.id)
        val target=s.currentItem(sample)!!
        val policy=ShareAccess.normalized(target.kind,SharePermission.Manage,ShareWriteScope.All)!!
        val offer=s.previewInvite(sample,target,"review@example.invalid",policy,now)!!
        assertNull(offer.access.scope)
        assertFalse(offer.access.canModifyExistingTransaction(true))
        assertTrue(offer.access.canLinkTrackerTransaction(true))
        assertNull(s.previewInvite(sample,target,"review@example.invalid",policy.copy(kind=ShareKind.Account),now))
    }

    @Test fun outsideWalletPreservesSinglePostingAndSurvivesTrashAndBookReopen(){
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        for(direction in listOf(1,-1)){
            val row=sample.entries.first{it.signed*direction>0 && sample.optimizationEligible(it)}
            val current=Session(ledger=sample,panel=Panel.Receipt,receipt=row)
            val result=current.classifyOutside(sample,row)
            val next=result.ledger!!
            assertSame(sample,result.undoLedger)
            assertEquals(sample.balances,next.balances)
            assertEquals(sample.entries.size,next.entries.size)
            next.verifyBalances()
            val marked=next.entries.single{it.id==row.id}
            assertTrue(marked.outsideWallet)
            assertNull(marked.transfer)
            assertFalse(marked.refundable())
            assertFalse(next.canDuplicateReceipt(marked))
            val query=JournalQuery("",JournalFilter(kind=Kind.Transfer),next.months.first().month)
            assertEquals(0L,next.journalResult(query).contributions.getValue(row.id))
            val exported=next.exportBundle(ExportSpec(groups=setOf(ExportGroup.Transactions)))
            assertEquals(listOf(listOf(row.id)),exported.tables.single{it.name=="outside_wallet"}.rows)
            val local=BookCodec.open(BookCodec.seal(result.committedBook()!!,key),key).session().ledger!!
            assertTrue(local.entries.single{it.id==row.id}.outsideWallet)
            val removed=local.trash(row.id)
            val batch=removed.findDeleted("",BinFilter.Transfers,false).single{it.entries.any{e->e.id==row.id}}
            assertEquals(1,batch.entries.size)
            val restored=removed.restore(batch)
            assertEquals(sample.balances,restored.balances)
            val original=Session(ledger=restored,panel=Panel.Receipt,receipt=marked).classifyOutside(restored,marked).ledger!!
            assertEquals(row,original.entries.single{it.id==row.id})
            original.verifyBalances()
        }
    }

    @Test fun classificationRejectsPlansPairsAndAnOutdatedReview(){
        for(row in listOf(sample.planned.first(),sample.entries.first{it.transfer!=null})){
            val session=Session(ledger=sample,panel=Panel.Receipt,receipt=row)
            assertSame(session,session.classifyOutside(sample,row))
        }
        val row=sample.entries.first{sample.optimizationEligible(it)}
        val session=Session(ledger=sample,panel=Panel.Receipt,receipt=row)
        assertSame(session,session.classifyOutside(sample.copy(),row))
        assertSame(session,session.classifyOutside(sample,row.copy(note="different")))
    }

    @Test fun customReportsSeparateTransfersEvenWhenTheyNetToZero(){
        val day=sample.asOf
        val a=sample.manualAccounts()[0]
        val b=sample.manualAccounts()[1]
        val c=sample.categories.first{!it.protected}
        val seed=Entry("out",day,a,c,"",-91000L,"cash",null,outsideWallet=true)
        val rows=listOf(seed,seed.copy(id="in",account=b,signed=91000L),
            seed.copy(id="old",date=day.minusDays(1)),
            Entry("purchase",day,a,c,"",-2000L,"cash",null),
            Entry("internal-a",day,a,c,"",-100L,"cash","pair"),
            Entry("internal-b",day,b,c,"",100L,"cash","pair"),
            Entry("correction",day,b,c,"",300L,"cash",null,balanceAdjustment=true))
        val book=sample.copy(entries=rows,refunds=emptyList(),planned=emptyList())
        val month=book.months.first().month
        for(id in listOf(null,a.id,b.id)){
            val span=ReportSpan(day,day,id)
            fun journal(filter:JournalFilter)=book.journalResult(JournalQuery("",filter,month))
            val cash=journal(span.filter())
            val move=journal(span.movements())
            val outside=journal(span.movements(RecordDetail.OutsideWallet))
            val correction=journal(span.movements(RecordDetail.Correction))
            assertEquals(when(id){a.id->setOf("out");b.id->setOf("in");else->setOf("in","out")},outside.contributions.keys)
            assertEquals(0L,outside.net)
            assertEquals(0L,cash.income)
            assertEquals(if(id==b.id)0L else 2000L,cash.expense)
            for(axis in PivotAxis.entries){
                val report=book.rangeReport(span,axis)
                assertEquals(move.count,report.transferCount)
                assertEquals(outside.count,report.outsideCount)
                assertEquals(correction.count,report.correctionCount)
                assertEquals((if(id==a.id)0L else 91000L).toBigInteger(),report.outsideIn)
                assertEquals((if(id==b.id)0L else 91000L).toBigInteger(),report.outsideOut)
                assertEquals(when(id){a.id-> -91100L;b.id->91100L;else->0L}.toBigInteger(),report.transfers)
                assertEquals(cash.count,report.count)
                assertEquals(cash.income,report.income)
                assertEquals(cash.expense,report.expense)
                assertEquals(book.accountValuesAt(day).filterKeys{id==null || it.id==id}.values.sum().toBigInteger(),report.closing)
            }
        }
    }

    @Test fun eachMonthWithAnOutsidePostingMatchesEveryPivotAndRunningBalance(){
        for(sign in listOf(1,-1)){
            val row=sample.entries.first{it.signed*sign>0 && sample.optimizationEligible(it) &&
                it.date>=sample.months.last().month.atDay(1)}
            val book=Session(ledger=sample,panel=Panel.Receipt,receipt=row).classifyOutside(sample,row).ledger!!
            val m=book.months.single{it.month==java.time.YearMonth.from(row.date)}
            val span=ReportSpan(m.month.atDay(1),m.points.last().date)
            val changes=book.balanceChanges(m)
            for(axis in PivotAxis.entries){
                val custom=book.rangeReport(span,axis)
                assertEquals(m.income,custom.income)
                assertEquals(m.expense,custom.expense)
                assertEquals(m.closing.toBigInteger(),custom.closing)
                assertEquals(changes.transfers.toBigInteger(),custom.transfers)
                assertEquals(book.pivot(m,axis).toSet(),custom.rows.toSet())
            }
        }
    }
}
