package id.lajur.lab

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.math.BigInteger

class ReviewMemoryTest {
    private val book by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun reopen(session:Session):Session{
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        return BookCodec.open(BookCodec.seal(session.committedBook()!!,key),key).session()
    }

    @Test fun pendingReadingIsBoundToTheExactSessionAndDisappearsAfterUse(){
        val owner=Session(ledger=book,panel=Panel.Bills)
        val registry=ReviewMemory()
        val date=androidx.compose.runtime.mutableStateOf("2026-12-18")
        registry.bind("from",date)
        val retained=registry.snapshot(owner)
        date.value="changed"
        registry.release("from",date)
        assertTrue(registry.snapshot(owner).forSession(owner).isEmpty())
        assertTrue(retained.forSession(owner.copy()).isEmpty())
        assertTrue(retained.forSession(owner.copy(ledger=book.copy(entries=emptyList()))).isEmpty())
        val fresh=ReviewMemory()
        fresh.restore(retained,owner)
        val restored=fresh.read("from"){androidx.compose.runtime.mutableStateOf("")}
        assertEquals("2026-12-18",restored.value)
        fresh.bind("from",restored)
        fresh.release("from",restored)
        assertEquals("",fresh.read("from"){androidx.compose.runtime.mutableStateOf("")}.value)
    }

    @Test fun navigationAndInFlightWritesCannotReplayAnUnboundChoice(){
        val owner=Session(ledger=book,panel=Panel.Report)
        val fresh=ReviewMemory()
        fresh.restore(ReviewSnapshot(owner,mapOf("range" to 2)),owner)
        fresh.checkOwner(owner.copy(panel=Panel.Bills))
        assertEquals(0,fresh.read("range"){androidx.compose.runtime.mutableStateOf(0)}.value)
        val busy=owner.copy(saving=true)
        assertTrue(ReviewSnapshot(busy,mapOf("range" to 2)).forSession(busy).isEmpty())
    }

}
