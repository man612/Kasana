package id.lajur.lab

import android.util.AtomicFile
import id.lajur.mobile.BookSync
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36])
class TransferJournalTest {
    private fun id()=UUID.randomUUID().toString()
    private val a=id()
    private val b=id()
    private val key=id()
    private val pair=id()
    private val debit=id()
    private val credit=id()
    private val receipt="""{"actor":"7","command":"$key","legs":[{"row":"$debit","account":"$a","signedRupiah":-12500,"pair":"$pair"},{"row":"$credit","account":"$b","signedRupiah":12500,"pair":"$pair"}]}"""
    private fun secret()=KeyGenerator.getInstance("AES").apply {init(256)}.generateKey()
    private class Disk(val file:File,var key:SecretKey?=null){
        fun open()=TransferJournal(file){create->
            if(create) {
                check(key==null)
                key=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
            }
            requireNotNull(key)
        }
        fun desk()=TransferDesk(BookSync(open()))
    }
    private fun temporary(block:(Disk)->Unit) {
        val dir=Files.createTempDirectory("synthetic-commands").toFile()
        try {
            val disk=Disk(File(dir,"journal"))
            assertNull(disk.open().snapshot())
            disk.open().enroll()
            assertEquals(0,disk.open().snapshot()!!.size)
            block(disk)
        } finally { dir.deleteRecursively() }
    }
    private fun TransferDesk.source()=requireNotNull(authorize("7",a,setOf(b),250000L))

    @Test fun encryptedColdReopenBindsBothSidesAndRejectsLostAuthority()=temporary { disk ->
        val initial=disk.desk()
        val scope=initial.source()
        assertNull(initial.prepare(scope,"invalid",b,12500L))
        assertNotNull(initial.prepare(scope,key,b,12500L))
        assertNull(initial.prepare(scope,id(),b,12500L))
        val original=disk.file.readBytes()
        for(value in listOf(a,b,key,"12500"))assertFalse(original.decodeToString().contains(value))
        val owner=disk.desk()
        val fresh=owner.source()
        assertNull(owner.prepare(fresh,id(),b,12500L))
        val late=owner.lookup(fresh)!!
        owner.signOut(fresh)
        val other=owner.authorize("8",a,setOf(b),10000L)!!
        assertNull(owner.lookup(other))
        assertFalse(owner.receive(late,receipt))
        assertNull(owner.lookup(owner.authorize("7",a,emptySet(),0L)!!))
        val reverse=owner.authorize("7",b,setOf(a),0L)!!
        assertNull(owner.prepare(reverse,id(),a,12500L))
        assertArrayEquals(original,disk.file.readBytes())
        for(bad in listOf(null,receipt.replace(key,id()),receipt.replace(credit,debit),
            receipt.replace("12500","10000"),receipt.replace("\"7\"","\"8\""),
            receipt.replaceFirst(pair,id()),receipt.replace(b,a))){
            val reader=disk.desk()
            assertFalse(reader.receive(reader.lookup(reader.source())!!,bad))
            assertArrayEquals(original,disk.file.readBytes())
        }
        val verified=disk.desk()
        val ticket=verified.lookup(verified.source())!!
        assertTrue(verified.receive(ticket,receipt))
        assertFalse(verified.receive(ticket,receipt))
        val reopened=disk.desk()
        val now=reopened.source()
        assertNull(reopened.lookup(now))
        assertNull(reopened.prepare(now,key,b,12500L))
        assertEquals(pair,disk.open().snapshot()!!.single().pair)
        assertNotNull(reopened.prepare(now,id(),b,12500L))
        assertEquals(2,disk.open().snapshot()!!.size)
    }

    @Test fun corruptLockedOrMissingJournalCannotBeReenrolledOrTurnIntoAnEmptyQueue()=temporary { disk ->
        val desk=disk.desk()
        assertNotNull(desk.prepare(desk.source(),key,b,12500L))
        val previous=disk.file.readBytes()
        val original=disk.key
        for(unavailable in listOf(null,secret())) {
            disk.key=unavailable
            assertNull(disk.desk().authorize("7",a,setOf(b),1L))
            assertTrue(runCatching{disk.open().enroll()}.isFailure)
            assertArrayEquals(previous,disk.file.readBytes())
        }
        disk.key=original
        val staged=AtomicFile(disk.file)
        staged.startWrite().use{it.write(previous,0,previous.size/2);it.fd.sync()}
        assertEquals(key,disk.open().snapshot()!!.single().id)
        for(damaged in listOf(previous.copyOf(20),previous.copyOf().apply{this[lastIndex]=(last().toInt() xor 1).toByte()})){
            disk.file.writeBytes(damaged)
            assertNull(disk.desk().authorize("7",a,setOf(b),1L))
            assertTrue(runCatching{disk.open().enroll()}.isFailure)
            assertArrayEquals(damaged,disk.file.readBytes())
        }
        assertTrue(disk.file.delete())
        assertNull(disk.open().snapshot())
        assertTrue(runCatching{disk.open().enroll()}.isFailure)
        assertFalse(disk.file.exists())
    }

    @Test fun malformedSessionSwitchInvalidatesAnOutstandingReceiptEvenForTheSameActor()=temporary { disk ->
        val desk=disk.desk()
        val prior=desk.source()
        assertNotNull(desk.prepare(prior,key,b,12500L))
        val late=desk.lookup(prior)!!
        val bytes=disk.file.readBytes()
        assertNull(desk.authorize("7",a,setOf("invalid"),250000L))
        assertFalse(desk.receive(late,receipt))
        assertNull(desk.lookup(prior))
        assertArrayEquals(bytes,disk.file.readBytes())
        val fresh=desk.source()
        desk.signOut(prior)
        assertTrue(desk.receive(desk.lookup(fresh)!!,receipt))
        assertEquals(pair,disk.open().snapshot()!!.single().pair)
    }

    @Test fun twoWritersRaceForOneReservationAndCannotEraseIt()=temporary { disk ->
        val left=disk.desk()
        val right=disk.desk()
        val first=left.source()
        val second=right.source()
        val pool=Executors.newFixedThreadPool(2)
        try {
            val calls=listOf(left to first,right to second).map{(desk,scope)->
                pool.submit<Boolean> { desk.prepare(scope,id(),b,12500L)!=null }
            }
            assertEquals(1,calls.count{it.get(10,TimeUnit.SECONDS)})
            val rows=disk.open().snapshot()!!
            assertEquals(1,rows.size)
            assertFalse(disk.open().replace(rows,emptyList()))
            assertFalse(disk.open().replace(rows,listOf(rows.single().copy(rupiah=40000L))))
            assertEquals(rows,disk.open().snapshot())
        } finally { pool.shutdownNow() }
    }

    @Test fun strictReceiptDoesNotCoerceAmountsOrAcceptAmbiguousKeys() {
        assertNotNull(decodeReceipt(receipt))
        for(bad in listOf(receipt.replace("-12500","\"-12500\""),receipt.replace("-12500","-12500.5"),
            receipt.replace("\"actor\":","\"actor\":\"3\",\"actor\":"),
            receipt.replaceFirst("\"pair\":","\"pair\":\"$pair\",\"pair\":"),
            receipt.replace("12500","1000000000000"),receipt+"{}",receipt.dropLast(1)," ".repeat(4097))){
            assertNull(decodeReceipt(bad))
        }
    }
}
