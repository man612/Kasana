package id.lajur.lab

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.math.BigInteger

class DirectoryActionsTest {
    private val book by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun reopen(session:Session):Session{
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        return BookCodec.open(BookCodec.seal(session.committedBook()!!,key),key).session()
    }

    @Test fun categoryOrderSurvivesReopenWithoutChangingParentsOrTransactionUndo(){
        val siblings=book.orderedCategories().filter{it.parentId==null}
        val s=Session(ledger=book,panel=Panel.Categories,undoLedger=book)
        val revised=s.reorderCategory(book,siblings[1].id,-1)
        val read=reopen(revised).ledger!!
        assertEquals(siblings[1].id,read.orderedCategories().first().id)
        assertEquals(read.orderedCategories(),revised.undoLedger!!.orderedCategories())
        assertEquals(book.entries,read.entries)
        assertEquals(book.categories,read.categories)
        assertSame(s,s.reorderCategory(book,siblings[0].id,-1))
    }
    @Test fun tagsCalendarOmitsPausedRulesFiltersAndOpensTodayBeforeLater(){
        val tag=book.catalog.tags.first()
        val today=TagAlert(tag.id,TagCadence.Immediate)
        val later=TagAlert(tag.id,TagCadence.Monthly,if(book.asOf.dayOfMonth==1)2 else 1)
        val s=Session(ledger=book,tagAlerts=listOf(later,today,today.copy(enabled=false)))
        val rows=s.reminderSequence(book,tag.name)
        assertEquals(2,rows.size)
        assertEquals(book.asOf,rows.first().second.next)
        assertTrue(rows.last().second.next>book.asOf)
        assertTrue(s.reminderSequence(book,"#no-hit0009").isEmpty())
    }
    @Test fun onlySelectedPayeesChangeAndStaleEditsAreIgnored(){
        val first=book.catalog.payees.first()
        val s=Session(ledger=book,undoLedger=book,panel=Panel.PayeeDirectory)
        val ids=setOf(first.id)
        val changed=s.setPayeeModes(book,ids,PayeeCategoryMode.Off)
        val l=reopen(changed).ledger!!
        assertEquals(PayeeCategoryMode.Off,l.catalog.payees.first().categoryMode)
        assertEquals(book.catalog.payees.drop(1),l.catalog.payees.drop(1))
        assertEquals(l.catalog.payees,changed.undoLedger!!.catalog.payees)
        assertEquals(book.entries,l.entries)
        assertSame(s,s.setPayeeModes(book.copy(),ids,PayeeCategoryMode.Off))
        assertSame(s,s.setPayeeModes(book,ids+"missing",PayeeCategoryMode.Off))
    }
    @Test fun individualPayeeModePersistsWithAliasAndDefaults(){
        val c=book.categories.first{!it.protected}
        val new=MetadataChange.SavePayee("temp","Shop AX 504","#123456","AX",c.id,true,
            setOf(book.catalog.tags.first().id),PayeeCategoryMode.Enforce)
        val saved=book.changeMetadata(new).changeMetadata(new.copy(name="New AX 504",create=false,mode=null))
        val p=reopen(Session(ledger=saved)).ledger!!.catalog.payee("temp")!!
        assertTrue(new.name in p.aliases)
        assertEquals(PayeeCategoryMode.Enforce,p.categoryMode)
        assertEquals(new.defaultTags,p.defaultTags)
    }

}
