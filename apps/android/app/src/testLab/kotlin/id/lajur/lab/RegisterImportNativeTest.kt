package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test
class RegisterImportNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private val day get()=ledger.asOf.minusDays(2)
    @Test fun ynabCreatesFreshDatedAccountsAndPairsTransfersWithoutDuplicateFlow(){
        val src="Account,Date,Payee,Category Group/Category,Memo,Outflow,Inflow,Flag\n"+
            "A (IDR),${day.minusDays(1)},Starting Balance,,,0,100000,\n"+
            "B (IDR),${day.minusDays(1)},Starting Balance,,,0,50000,\n"+
            "A (IDR),$day,Transfer : B (IDR),,Pindah,10000,0,\n"+
            "B (IDR),$day,Transfer : A (IDR),,Pindah,0,10000,\n"+
            "B (IDR),$day,Warung,Makan,Siang,5000,0,red"
        val p=ledger.previewRegister(src,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(p.problems.isEmpty());assertEquals(1,p.transferCount);assertEquals(1,p.ordinaryCount)
        val (l,r)=ledger.importRegister(p,false,"test")
        assertEquals(145000L,r.total);assertEquals(2,r.accounts)
        val a=l.accounts.single{it.name=="YNAB · A (IDR)"};val b=l.accounts.single{it.name=="YNAB · B (IDR)"}
        assertEquals(90000L,l.balances.getValue(a));assertEquals(55000L,l.balances.getValue(b))
        val rows=l.entries.filter{it.id.startsWith("register-test-row-")}
        assertEquals(3,rows.size);assertEquals(-5000L,rows.filter{it.isCashFlow}.sumOf{it.signed})
        assertTrue(rows.single{it.isCashFlow}.note.contains("Label: red"))
        assertTrue(ledger.accounts.all{l.balances[it]==ledger.balances[it]})
        assertTrue(runCatching{l.importRegister(p,false,"duplicate")}.isFailure)
    }
    @Test fun walletRequiresExactPairedStampAndPositiveAmount(){
        val date=day.toString()+"T09:00:00Z"
        val src="account;date;type;amount;currency;category;note;payment_type\n"+
            "A;$date;Income;50000;IDR;Gaji;Masuk;Cash\n"+
            "A;$date;Expense;10000;IDR;Transfer, withdraw;;Transfer\n"+
            "B;$date;Income;10000;IDR;Transfer, withdraw;;Transfer"
        val p=ledger.previewRegister(src,RegisterFormat.Wallet,CsvDateOrder.DayFirst)
        assertTrue(p.problems.isEmpty());assertEquals(1,p.transferCount)
        val(l,r)=ledger.importRegister(p,true,"wallet")
        assertEquals(50000L,r.total)
        assertEquals(2,l.entries.count{it.id.startsWith("register-wallet-row")&&it.transfer!=null})
        val bad=ledger.previewRegister(src.replace("B;$date;Income;10000","B;$date;Income;10001"),RegisterFormat.Wallet,CsvDateOrder.DayFirst)
        assertTrue(bad.problems.any{it.issue==RegisterIssue.Transfer})
        assertTrue(runCatching{ledger.importRegister(bad,true,"bad")}.isFailure)
    }
    @Test fun rejectsForeignFractionAndRequiresUnknownCurrencyConfirmation(){
        val src="Account,Date,Payee,Outflow,Inflow\nA,$day,Warung,1000,0"
        val p=ledger.previewRegister(src,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(p.unknownCurrency)
        assertTrue(runCatching{ledger.importRegister(p,false,"bad")}.isFailure)
        assertEquals(-1000L,ledger.importRegister(p,true,"ok").second.total)
        val bad=ledger.previewRegister(src+"\nA (USD),$day,Warung,1000,0\nA,$day,Warung,10.5,0",RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(bad.problems.any{it.issue==RegisterIssue.Currency});assertTrue(bad.problems.any{it.issue==RegisterIssue.Amount})
        assertTrue(runCatching{ledger.importRegister(bad,true,"bad")}.isFailure)
    }

    @Test fun reorderedReplayIsBlockedEvenAfterRenamingAccountsAndAcrossEncryptedRestart(){
        val header="Account,Date,Payee,Outflow,Inflow\n"
        val a="Uji (IDR),$day,Warung,5000,0"
        val b="Uji (IDR),$day,Bus,7000,0"
        fun preview(l:Ledger,vararg rows:String)=l.previewRegister(header+rows.joinToString("\n"),RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        val original=preview(ledger,a,b,a)
        assertEquals(-17000L,original.total)
        assertEquals(original.fingerprint,preview(ledger,b,a,a).fingerprint)
        assertNotEquals(original.fingerprint,preview(ledger,b,a).fingerprint)
        assertNotEquals(original.legacyFingerprint,preview(ledger,b,a,a).legacyFingerprint)
        assertTrue(runCatching{ledger.copy().importRegister(original,true,"stale")}.isFailure)
        val next=ledger.importRegister(original,true,"fresh").first
        val disk=Session(ledger=next).committedBook()!!
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val restored=BookCodec.open(BookCodec.seal(disk,key),key).session().ledger!!
        val account=restored.accounts.single{it.name=="YNAB · Uji (IDR)"}
        val renamed=restored.changeAccount(AccountChange.Edit(account.id,"Akun baru","#35b779","AN","qris"))
        val repeated=preview(renamed,b,a,a)
        assertTrue(repeated.replay);assertFalse(repeated.conflict);assertFalse(repeated.ready)
        assertTrue(runCatching{renamed.importRegister(repeated,true,"again")}.isFailure)
        val legacy=ledger.copy(catalog=ledger.catalog.copy(registerFingerprints=setOf(original.legacyFingerprint)))
        assertTrue(preview(legacy,a,b,a).replay)
    }
    @Test fun caseCollisionsAndBatchCapacityAreBlockedAtPreview(){
        val header="Account,Date,Payee,Outflow,Inflow\n"
        val row="Tunai (IDR),$day,Bus,2000,0"
        val p=ledger.previewRegister(header+row+"\n"+row.replace("Tunai","TUNAI"),RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(p.conflict);assertFalse(p.ready)
        val full=ledger.copy(catalog=ledger.catalog.copy(registerFingerprints=(1..100).map{it.toString()}.toSet()))
        val r=full.previewRegister(header+row,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(r.full);assertFalse(r.ready)
    }

    @Test fun ynabTsvAndCsvShareTheSameIdentityIncludingQuotedTabs(){
        val csv="Account,Date,Payee,Outflow,Inflow,Memo\nCash (IDR),$day,Bus,3500,0,\"x\ty\""
        val tsv="\uFEFF"+csv.replace(',', '\t').replace("\n","\r\n")
        val a=ledger.previewRegister(csv,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        val b=ledger.previewRegister(tsv,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(b.ready)
        assertEquals(a.fingerprint,b.fingerprint)
        assertEquals("x\ty",b.rows.single().note)
        val next=ledger.importRegister(b,true,"tsv").first
        assertTrue(next.previewRegister(csv,RegisterFormat.Ynab,CsvDateOrder.DayFirst).replay)
        assertEquals(-3500L,b.total)
    }

    @Test fun allRejectedRowsStillExplainHowToFixTheSource(){
        val text="Account,Date,Payee,Outflow,Inflow\n"+
            "Cash (IDR),$day,Bus,IDR,5000\nCash (IDR),$day,Bus,IDRRp300,0\n"+
            "Cash (IDR),$day,Transfer : ,6000,0\nCash (IDR),$day,Transfer: Other,4000,0\n"+
            "Cash (IDR),01/12-2026,Bus,500,0"
        val p=ledger.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(p.rows.isEmpty())
        assertEquals(listOf(RegisterIssue.Amount,RegisterIssue.Amount,RegisterIssue.Transfer,
            RegisterIssue.Transfer,RegisterIssue.Date),p.problems.map{it.issue})
        assertFalse(p.ready)
        assertTrue(runCatching{ledger.importRegister(p,true,"blocked")}.isFailure)
    }

    @Test fun emptyAmountSideAndGroupedRupiahRemainValidAcrossDelimiters(){
        val src="Account\tDate\tPayee\tOutflow\tInflow\nCash (IDR)\t$day\tBus\tRp1.250,00\t\n"+
            "Cash (IDR)\t$day\tSalary\t\tIDR 2,500.00"
        val p=ledger.previewRegister(src,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(p.ready)
        assertEquals(1250L,p.total)
        assertEquals(1250L,ledger.importRegister(p,false,"grouped").second.total)
    }

    @Test fun ambiguousGroupingNeverTurnsThousandsIntoSingleRupiah(){
        val header="Account\tDate\tPayee\tOutflow\tInflow\n"
        val amounts=listOf("12.000","Rp1.000","IDR 125,000","9,000","23.00","12000","12.000,00","12,000.00")
        val rows=amounts.joinToString("\n"){"Cash (IDR)\t$day\tBus\t$it\t0"}
        val preview=ledger.previewRegister(header+rows,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertEquals((1..4).toList(),preview.problems.map{it.index})
        assertTrue(preview.problems.all{it.issue==RegisterIssue.AmbiguousAmount})
        assertEquals(listOf(-23L,-12000L,-12000L,-12000L),preview.rows.map{it.signed})
        assertFalse(preview.ready)
        val wallet=ledger.previewRegister("account;date;type;amount;currency;category\n"+
            "Cash;$day;Expense;12.000;IDR;Bus",RegisterFormat.Wallet,CsvDateOrder.DayFirst)
        assertEquals(RegisterIssue.AmbiguousAmount,wallet.problems.single().issue)
    }

    @Test fun rejectedExtraRowCannotMasqueradeAsAnAlreadyImportedRegister(){
        val text="Account,Date,Payee,Outflow,Inflow\nDana (IDR),$day,Bus,1700,0"
        val valid=ledger.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        val next=ledger.importRegister(valid,true,"first").first
        val mixed=next.previewRegister(text+"\nDana (IDR),$day,Bus,12.000,0",RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertEquals(valid.fingerprint,mixed.fingerprint)
        assertFalse(mixed.replay)
        assertFalse(mixed.ready)
        assertEquals(2,mixed.problems.single().index)
        assertTrue(next.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst).replay)
    }

    @Test fun denseSameDayTransfersRequireExactlyOneReciprocalCounterpart(){
        val head="Account,Date,Payee,Outflow,Inflow\n"
        val rows=(0 until 1000).flatMap { _->
            listOf("A (IDR),$day,Transfer : B (IDR),1,0",
                "B (IDR),$day,Transfer : A (IDR),0,1")
        }
        val p=ledger.previewRegister(head+rows.joinToString("\n"),RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertEquals(2000,p.problems.size)
        assertTrue(p.problems.all{it.issue==RegisterIssue.Transfer})
        assertTrue(p.pairs.isEmpty())
        assertFalse(p.ready)
    }

    @Test fun walletAccountExclusionAgreesWithBruteForceForEverySmallGroup(){
        val header="account;date;type;amount;currency;category\n"
        val possibilities=listOf("A","B","C").flatMap{account->
            listOf("Expense","Income").map{type->"$account;$day;$type;4000;IDR;Transfer, withdraw"}
        }
        for(mask in 1 until (1 shl possibilities.size)){
            val selected=possibilities.filterIndexed{i,_->(mask and (1 shl i))!=0}
            val text=header+selected.joinToString("\n")
            val p=ledger.previewRegister(text,RegisterFormat.Wallet,CsvDateOrder.DayFirst)
            fun counterpart(r:RegisterRow)=p.rows.singleOrNull{it.account!=r.account && it.signed== -r.signed}
            val expected=p.rows.mapNotNull{r->
                val q=counterpart(r)
                if(q!=null && counterpart(q)==r) r.index to q.index else null
            }.toMap()
            assertEquals(expected,p.pairs)
            assertEquals(p.rows.size-expected.size,p.problems.size)
        }
    }

    @Test fun thousandDistinctPairsPreserveDirectionAndZeroNetAcrossTwoAccounts(){
        val header="Account,Date,Payee,Outflow,Inflow\n"
        val rows=(1..1000).flatMap { n->
            listOf("A (IDR),$day,Transfer : B (IDR),$n,0",
                "B (IDR),$day,Transfer : A (IDR),0,$n")
        }
        val p=ledger.previewRegister(header+rows.joinToString("\n"),RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(p.ready)
        assertEquals(1000,p.transferCount)
        val (next,result)=ledger.importRegister(p,true,"dense")
        val disk=Session(ledger=next).committedBook()!!
        val secret=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val restored=BookCodec.open(BookCodec.seal(disk,secret),secret).session().ledger!!
        assertEquals(next.balances,restored.balances)
        assertEquals(next.entries,restored.entries)
        assertTrue(restored.previewRegister(header+rows.reversed().joinToString("\n"),RegisterFormat.Ynab,CsvDateOrder.DayFirst).replay)
        assertEquals(0L,result.total)
        assertEquals(-500500L,next.balances.getValue(next.accounts.single{it.name=="YNAB · A (IDR)"}))
        assertEquals(500500L,next.balances.getValue(next.accounts.single{it.name=="YNAB · B (IDR)"}))
        assertTrue(ledger.accounts.all{next.balances[it]==ledger.balances[it]})
    }

    @Test fun indexedAliasesStillRespectAmbiguityIgnoredNamesAndNestedCategoryPaths(){
        val one=Payee("test-1","First","#35b779","F",null,setOf("Lab Alias","Solo Lab"))
        val two=Payee("test-2","Second","#35b779","S",null,setOf("Lab Alias","Ignore Lab"))
        val category=Category("child-lab","Lab child","#35b779","money-20-filled",parentId=ledger.defaultCategory.id)
        val book=ledger.copy(categories=ledger.categories+category,
            catalog=ledger.catalog.copy(payees=ledger.catalog.payees+listOf(one,two))).ignorePayeeName("Ignore Lab")
        val path=book.categoryPath(category.id)
        val header="Account\tDate\tPayee\tOutflow\tInflow\tCategory\n"
        val rows=listOf("Lab Alias","solo lab","Ignore Lab").mapIndexed{i,label->
            "A (IDR)\t$day\t$label\t${i+1}\t0\t$path"
        }
        val p=book.previewRegister(header+rows.joinToString("\n"),RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        val next=book.importRegister(p,true,"aliases").first
        val created=next.entries.filter{it.id.startsWith("register-aliases-row-")}.sortedBy{it.id}
        assertEquals(listOf(null,one.id,null),created.map{it.payeeId})
        assertTrue(created.all{it.category==category})
    }

    @Test fun reviewKeepsTheFirstPositionWhenCreditPrecedesDebitAndDoesNotInflateIncome(){
        val text="Account,Date,Payee,Outflow,Inflow,Memo\n"+
            "B (IDR),$day,Transfer : A (IDR),0,7000,diterima\n"+
            "A (IDR),$day,Warung,2400,0,siang\n"+
            "A (IDR),$day,Transfer : B (IDR),7000,0,dikirim\n"+
            "B (IDR),$day,Gaji,0,12000,\n"+
            "A (IDR),$day,Starting Balance,5000,0,"
        val p=ledger.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        val info=p.breakdown
        assertEquals(listOf(3,2,4,5),info.events.map{it.row.index})
        assertEquals(listOf(-5000L,12000L,-2400L,7000L),listOf(info.opening,info.incoming,info.outgoing,info.moved))
        assertEquals(4600L,p.total)
        for(word in listOf("Diterima"," DIKIRIM ","#1","#3","7000")){
            val event=info.matching(word,null).single()
            assertEquals(3,event.row.index)
            assertEquals(1,event.credit!!.index)
        }
        assertEquals(0,info.matching("7000",RegisterKind.Income).size)
        assertEquals(1,info.matching("Warung",RegisterKind.Expense).size)
        assertTrue(info.matching("#",null).isEmpty())
        assertTrue(info.matching("#13",null).isEmpty())
        assertTrue(info.matching("no match",null).isEmpty())
        assertEquals(4,info.matching(day.toString(),null).size)
        val result=ledger.importRegister(p,false,"review")
        assertEquals(p.total,result.second.total)
        assertEquals(1,result.second.transfers)
    }

    @Test fun walletReviewMatchesBothAccountsAndNeitherCountsAsNewMoney(){
        val text="account;date;type;amount;currency;category;note\n"+
            "Kartu;$day;Income;4200;IDR;Transfer, withdraw;Masuk\n"+
            "Bank;$day;Expense;4200;IDR;Transfer, withdraw;Keluar"
        val p=ledger.previewRegister(text,RegisterFormat.Wallet,CsvDateOrder.DayFirst)
        assertEquals(0L,p.total)
        assertEquals(4200L,p.breakdown.moved)
        for(q in listOf("kartu","BANK","masuk","keluar","#1","#2")){
            assertEquals(2,p.breakdown.matching(q,RegisterKind.Transfer).single().row.index)
        }
        assertEquals(0L,p.breakdown.incoming)
        assertEquals(0L,p.breakdown.outgoing)
        val rejected=ledger.previewRegister(text.replace("Income;4200","Income;4100"),RegisterFormat.Wallet,CsvDateOrder.DayFirst)
        assertTrue(runCatching{rejected.breakdown}.isFailure)
    }

    @Test fun searchAtTwoThousandRowsKeepsEveryRepeatedExpenseAndOriginalIndex(){
        val header="Account,Date,Payee,Outflow,Inflow\n"
        val text=header+(1..2000).joinToString("\n"){"Tunai (IDR),$day,Kopi,3500,0"}
        val preview=ledger.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertEquals(-7000000L,preview.breakdown.outgoing)
        assertEquals(2000,preview.breakdown.matching("KoPi",RegisterKind.Expense).size)
        for(i in listOf(1,2,10,19,111,2000)){
            assertEquals(i,preview.breakdown.matching("#"+i,null).single().row.index)
        }
        assertEquals(0,preview.breakdown.matching("Kopi",RegisterKind.Transfer).size)
        assertEquals(2000,preview.rows.size)
    }

    @Test fun choosingADateOrderRechecksEveryRowIncludingEarlierOpeningBalanceAndReplay(){
        fun read(dates:String,order:CsvDateOrder=CsvDateOrder.DayFirst,book:Ledger=ledger)=
            book.reviewRegister("Account,Date,Payee,Outflow,Inflow\n"+dates,RegisterFormat.Ynab,order)
        val text="A (IDR),05/04/2026,Starting Balance,0,100000\nA (IDR),04/05/2026,Kopi,9000,0"
        val wrong=read(text,CsvDateOrder.MonthFirst)
        assertEquals(RegisterIssue.Opening,wrong.preview!!.problems.single().issue)
        assertTrue(wrong.alternate!!.ready)
        assertNull(read(text).alternate)
        val imported=ledger.importRegister(wrong.alternate!!,false,"date").first
        assertTrue(read(text,book=imported).preview!!.replay)
        assertNull(read(text,book=imported).alternate)
        val correction=read("A (IDR),11/27/2026,Bus,5000,0")
        assertEquals(RegisterIssue.Date,correction.preview!!.problems.single().issue)
        assertTrue(correction.alternate!!.ready)
        assertNull(read("A (IDR),10/10/2026,Kopi,4500,0").alternate)
        assertNull(read("A (IDR),$day,Kopi,4500,0").alternate)
    }
}
