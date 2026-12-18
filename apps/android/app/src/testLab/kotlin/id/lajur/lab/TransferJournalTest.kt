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
    private class Disk(val file:File,var key:SecretKey?=null):JournalKeys {
        val guards=mutableMapOf<Int,SecretKey>()
        var failRetire=false
        var ignoreRetire=false
        var failCreate=false
        override fun load(slot:Int)=if(slot==-1)key else guards[slot]
        override fun create(slot:Int):SecretKey {
            check(!failCreate && load(slot)==null)
            val generated=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
            if(slot==-1)key=generated else guards[slot]=generated
            return generated
        }
        override fun retire(slot:Int) {
            check(!failRetire)
            if(!ignoreRetire)guards.remove(slot)
        }
        fun open()=TransferJournal(file,this)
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
    // Synchronous test fixtures use the same two phases as the disconnected UI.
    private fun TransferDesk.authorize(actor:String,source:String,destinations:Set<String>,balance:Long)=
        begin(actor,source,destinations)?.let{accept(it,balance)}
    private val authority=SyntheticGrantSource()
    private fun LinkedTransfers.open(book:String,from:String,to:String,link:BookLink,grants:BookGrants):Boolean {
        authority.replace(grants)
        val request=begin(book,from,to,link)?:return false
        return complete(request,authority.answer(request))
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

    private fun response(body:String?)=ReceiptReply(200,"application/json; charset=utf-8","private, no-store",
        body?.let { """{"status":"success","response":$it}""" })
    private fun TransferDesk.receive(ticket:BookSync.Review,payload:String?)=
        inspect(ticket,response(payload))==ProofState.Verified

    @Test fun isolatedHttpEnvelopeSurvivesMappingAndEncryptedReopen()=temporary { disk ->
        val raw=File(requireNotNull(System.getProperty("lajur.transferContract"))).readText()
        fun uuid(i:Int)="00000000-0000-4000-8000-"+i.toString().padStart(12,'0')
        val link=BookLink("sample","7",mapOf("cash" to uuid(2),"bank" to uuid(3)))
        val grants=BookGrants("7",setOf(uuid(2),uuid(3)),250000L,"sample",mapOf("cash" to uuid(2),"bank" to uuid(3)),uuid(2))
        val writer=LinkedTransfers(disk.desk(),authority)
        assertTrue(writer.open("sample","cash","bank",link,grants))
        assertNotNull(writer.prepare(uuid(1),12500L))
        val reader=LinkedTransfers(disk.desk(),authority)
        assertTrue(reader.open("sample","cash","bank",link,grants))
        val ticket=reader.lookup()!!
        val reply=response(null).copy(body=raw)
        assertEquals(ProofState.Verified,reader.inspect(ticket,reply))
        assertEquals(ProofState.Stale,reader.inspect(ticket,reply))
        assertEquals(uuid(6),disk.open().snapshot()!!.single().pair)
    }

    @Test fun lateGrantCannotPrepareASecondDebitAfterAnotherWriterHasAlreadySettled()=temporary { disk ->
        val ids=mapOf("cash" to a,"bank" to b)
        val link=BookLink("book","7",ids)
        val grants=BookGrants("7",setOf(a,b),250000L,"book",ids,a)
        val delayed=SyntheticGrantSource().apply{replace(grants)}
        val waiting=LinkedTransfers(disk.desk(),delayed)
        val old=waiting.begin("book","cash","bank",link)!!
        val late=delayed.answer(old)!!
        val first=LinkedTransfers(disk.desk(),authority)
        assertTrue(first.open("book","cash","bank",link,grants))
        assertNotNull(first.prepare(key,12500L))
        assertEquals(ProofState.Verified,first.inspect(first.lookup()!!,response(receipt)))
        val before=disk.open().snapshot()!!
        assertTrue(before.single().confirmed)
        assertFalse(waiting.complete(old,late))
        assertNull(waiting.prepare(id(),12500L))
        delayed.replace(grants.copy(sourceBalance=237500L))
        assertFalse(waiting.complete(old,delayed.answer(old)))
        assertEquals(before,disk.open().snapshot())
        val retry=waiting.begin("book","cash","bank",link)!!
        assertTrue(waiting.complete(retry,delayed.answer(retry)))
        assertNull(waiting.prepare(key,12500L))
        assertNotNull(waiting.prepare(id(),2000L))
    }

    @Test fun authorizationResponseIsSingleUseAndCannotReopenAClosedOrReplacedView()=temporary { disk ->
        val ids=mutableMapOf("cash" to a,"bank" to b)
        val link=BookLink("book","7",ids)
        val grants=BookGrants("7",setOf(a,b),250000L,"book",ids,a)
        val gate=LinkedTransfers(disk.desk(),authority)
        authority.replace(grants)
        fun start()=gate.begin("book","cash","bank",link)!!
        val old=start()
        val fresh=start()
        assertFalse(gate.complete(old,authority.answer(old)))
        assertNull(gate.prepare(key,12500L))
        assertTrue(gate.complete(fresh,authority.answer(fresh)))
        assertFalse(gate.complete(fresh,null))
        assertNotNull(gate.prepare(key,12500L))
        val ticket=gate.lookup()!!
        val pending=start()
        assertEquals(ProofState.Stale,gate.inspect(ticket,response(receipt)))
        assertFalse(gate.complete(pending,null))
        assertFalse(gate.complete(pending,authority.answer(pending)))
        val closed=start()
        gate.close()
        assertFalse(gate.complete(closed,authority.answer(closed)))
        val replaced=start()
        assertNull(gate.begin("book","cash","cash",link))
        assertFalse(gate.complete(replaced,authority.answer(replaced)))
        val alternate=id()
        authority.replace(grants.copy(bindings=ids+("bank" to alternate),ownedIdr=setOf(a,alternate)))
        val edited=start()
        ids["bank"]=alternate
        assertFalse(gate.complete(edited,authority.answer(edited)))
        assertNull(gate.lookup())
        assertFalse(disk.open().snapshot()!!.single().confirmed)
    }

    @Test fun expiryIncludesWaitingTimeAndCannotBeRenewedByReanswering()=temporary { disk ->
        var now=100L
        val src=SyntheticGrantSource{now}
        val ids=mapOf("cash" to a,"bank" to b)
        val link=BookLink("book","7",ids)
        src.replace(BookGrants("7",setOf(a,b),250000L,"book",ids,a))
        val gate=LinkedTransfers(disk.desk(),src)
        fun request()=gate.begin("book","cash","bank",link)!!
        val wait=request()
        now+=60000
        assertFalse(gate.complete(wait,src.answer(wait)))
        val backwards=request()
        now--
        assertFalse(gate.complete(backwards,src.answer(backwards)))
        val valid=request()
        now+=59999
        assertTrue(gate.complete(valid,src.answer(valid)))
        now++
        assertNull(gate.prepare(key,12500L))
        assertTrue(disk.open().snapshot()!!.isEmpty())
    }

    @Test fun receiptExpiryKeepsPendingBytesAndRequiresANewLookup()=temporary { disk ->
        var now=0L
        val src=SyntheticGrantSource{now}
        val ids=mapOf("cash" to a,"bank" to b)
        val link=BookLink("book","7",ids)
        src.replace(BookGrants("7",setOf(a,b),250000L,"book",ids,a))
        val gate=LinkedTransfers(disk.desk(),src)
        fun refresh(){
            val r=gate.begin("book","cash","bank",link)!!
            assertTrue(gate.complete(r,src.answer(r)))
        }
        refresh()
        assertNotNull(gate.prepare(key,12500L))
        val ticket=gate.lookup()!!
        val before=disk.file.readBytes()
        now=60000
        assertEquals(ProofState.Stale,gate.inspect(ticket,response(receipt)))
        assertArrayEquals(before,disk.file.readBytes())
        assertNull(gate.lookup())
        refresh()
        val fresh=gate.lookup()!!
        assertEquals(ProofState.Stale,gate.inspect(ticket,response(receipt)))
        gate.inspect(fresh,response(receipt))
        assertTrue(disk.open().snapshot()!!.single().confirmed)
    }

    @Test fun staleGrantNewTokenOtherInstallationAndRevocationCannotAuthorizeOrConfirm()=temporary { disk ->
        val ids=mapOf("cash" to a,"bank" to b)
        val link=BookLink("book","7",ids)
        val grants=BookGrants("7",setOf(a,b),250000L,"book",ids,a)
        val other=SyntheticGrantSource().apply{replace(grants)}
        val gate=LinkedTransfers(disk.desk(),authority)
        fun start()=gate.begin("book","cash","bank",link)!!
        authority.replace(grants)
        val held=start()
        val old=authority.answer(held)!!
        authority.replace(grants.copy(ownedIdr=setOf(a)))
        assertFalse(gate.complete(held,old))
        val denied=start()
        assertFalse(gate.complete(denied,authority.answer(denied)))
        authority.replace(grants)
        val acrossSessions=start()
        authority.replace(grants)
        assertFalse(gate.complete(acrossSessions,authority.answer(acrossSessions)))
        val fresh=start()
        assertFalse(gate.complete(fresh,old))
        assertFalse(gate.complete(fresh,authority.answer(fresh)))
        val foreign=start()
        assertFalse(gate.complete(foreign,other.answer(foreign)))
        val current=start()
        val replay=authority.answer(current)!!
        assertFalse(gate.complete(start(),replay))
        val ready=start()
        assertTrue(gate.complete(ready,authority.answer(ready)))
        authority.replace(null)
        assertNull(gate.prepare(key,12500L))
        assertTrue(disk.open().snapshot()!!.isEmpty())
        assertTrue(gate.open("book","cash","bank",link,grants))
        assertNotNull(gate.prepare(key,12500L))
        val ticket=gate.lookup()!!
        val bytes=disk.file.readBytes()
        authority.replace(grants.copy(actor="8"))
        authority.replace(grants)
        assertEquals(ProofState.Stale,gate.inspect(ticket,response(receipt)))
        assertArrayEquals(bytes,disk.file.readBytes())
        assertFalse(disk.open().snapshot()!!.single().confirmed)
        assertTrue(gate.open("book","cash","bank",link,grants))
        assertNull(gate.prepare(id(),12500L))
        assertEquals(ProofState.Verified,gate.inspect(gate.lookup()!!,response(receipt)))
        authority.replace(null)
        assertNull(gate.lookup())
        assertEquals(pair,disk.open().snapshot()!!.single().pair)
    }

    @Test fun unavailableJournalAtGrantCompletionConsumesTheRequestEvenAfterRecovery()=temporary { disk ->
        val ids=mapOf("cash" to a,"bank" to b)
        val link=BookLink("book","7",ids)
        val grants=BookGrants("7",setOf(a,b),250000L,"book",ids,a)
        val gate=LinkedTransfers(disk.desk(),authority)
        authority.replace(grants)
        val request=gate.begin("book","cash","bank",link)!!
        val saved=disk.key
        disk.key=null
        assertFalse(gate.complete(request,authority.answer(request)))
        disk.key=saved
        assertFalse(gate.complete(request,authority.answer(request)))
        assertNull(gate.prepare(key,12500L))
        assertTrue(disk.open().snapshot()!!.isEmpty())
        assertTrue(gate.open("book","cash","bank",link,grants))
        assertNotNull(gate.prepare(key,12500L))
    }

    @Test fun aDifferentBookActorOrAccountCannotConsumeAnOutstandingLookup()=temporary { disk ->
        val link=BookLink("book","7",mapOf("cash" to a,"bank" to b))
        val grants=BookGrants("7",setOf(a,b),250000L,"book",mapOf("cash" to a,"bank" to b),a)
        val gate=LinkedTransfers(disk.desk(),authority)
        fun open()=gate.open("book","cash","bank",link,grants)
        assertTrue(open())
        assertNotNull(gate.prepare(key,12500L))
        for(bad in listOf(
            link.copy(book="another") to grants,
            link to grants.copy(actor="8"),
            link to grants.copy(balanceAccount=b),
            link to grants.copy(book="other"),
            link.copy(accounts=mapOf("cash" to b,"bank" to a)) to grants.copy(balanceAccount=b),
            link to grants.copy(ownedIdr=setOf(a)),
            link.copy(accounts=link.accounts+("alias" to a)) to grants,
            link.copy(accounts=mapOf("cash" to a)) to grants
        )){
            assertTrue(open())
            val old=gate.lookup()!!
            assertFalse(gate.open("book","cash","bank",bad.first,bad.second))
            assertNull(gate.lookup())
            assertNull(gate.prepare(id(),12500L))
            assertEquals(ProofState.Stale,gate.inspect(old,response(receipt)))
            assertFalse(disk.open().snapshot()!!.single().confirmed)
        }
    }

    @Test fun onlyFreshPrivateJsonCanConfirmAndOldDenialsCannotLogOutTheNewSession()=temporary { disk ->
        val desk=disk.desk()
        val scope=desk.source()
        assertNotNull(desk.prepare(scope,key,b,12500L))
        val bytes=disk.file.readBytes()
        val ok=response(receipt)
        val body=requireNotNull(ok.body)
        val cases=listOf(
            null to ProofState.Unavailable, ReceiptReply(401) to ProofState.Expired,
            ReceiptReply(403) to ProofState.Revoked, ReceiptReply(404) to ProofState.Missing,
            ReceiptReply(409) to ProofState.Conflict, ok.copy(code=503) to ProofState.Unavailable,
            ok.copy(contentType="text/html") to ProofState.Invalid, ok.copy(cacheControl="x-no-store") to ProofState.Invalid,
            ok.copy(body=receipt) to ProofState.Invalid,
            ok.copy(body=body.replace("success","error")) to ProofState.Invalid,
            ok.copy(body=body.replaceFirst("{","""{"status":"success",""")) to ProofState.Invalid,
            ok.copy(body=body.replaceFirst("{","""{"response":$receipt,""")) to ProofState.Invalid,
            ok.copy(body=body+"{}") to ProofState.Invalid,
            response(receipt.replace(credit,debit)) to ProofState.Unconfirmed
        )
        for((reply,state) in cases) {
            val fresh=desk.source()
            val ticket=desk.lookup(fresh)!!
            assertEquals(state,desk.inspect(ticket,reply))
            assertNull(desk.lookup(fresh))
            assertEquals(ProofState.Stale,desk.inspect(ticket,ok))
            assertArrayEquals(bytes,disk.file.readBytes())
        }
        val fresh=desk.source()
        val old=desk.lookup(fresh)!!
        val current=desk.lookup(fresh)!!
        assertEquals(ProofState.Stale,desk.inspect(old,ReceiptReply(401)))
        assertEquals(ProofState.Verified,desk.inspect(current,ok))
    }

    @Test fun capacityAlwaysReservesRoomToConfirmAndNeverEvictsHistory()=temporary { disk ->
        val desk=disk.desk()
        assertNotNull(desk.prepare(desk.source(),key,b,12500L))
        val full=disk.file.length().toInt()+33
        val atLimit=TransferDesk(BookSync(TransferJournal(disk.file,disk,full)))
        assertTrue(atLimit.receive(atLimit.lookup(atLimit.source())!!,receipt))
        assertEquals(full.toLong(),disk.file.length())
        val before=disk.file.readBytes()
        assertNull(atLimit.prepare(atLimit.source(),id(),b,1L))
        assertArrayEquals(before,disk.file.readBytes())
        assertTrue(disk.open().snapshot()!!.single().confirmed)
        temporary { second ->
            val small=TransferDesk(BookSync(TransferJournal(second.file,second,full-1)))
            assertNull(small.prepare(small.source(),key,b,12500L))
            assertTrue(second.open().snapshot()!!.isEmpty())
        }
    }

    @Test fun oversizedColdJournalPreservesBytesAndWitnessUntilAValidCopyReturns()=temporary { disk ->
        val writer=disk.desk()
        assertNotNull(writer.prepare(writer.source(),key,b,12500L))
        val original=disk.file.readBytes()
        val witness=File(disk.file.path+".witness")
        val proof=witness.readBytes()
        val guards=disk.guards.toMap()
        val limit=4L*1024*1024
        java.io.RandomAccessFile(disk.file,"rw").use{it.setLength(limit+1)}
        val oversized=disk.file.readBytes()
        assertNull(disk.open().snapshot())
        assertNull(disk.desk().authorize("7",a,setOf(b),250000L))
        assertTrue(runCatching{disk.open().enroll()}.isFailure)
        assertArrayEquals(oversized,disk.file.readBytes())
        assertArrayEquals(proof,witness.readBytes())
        assertEquals(guards,disk.guards)
        // Undo only the synthetic append, without enrolling a new journal.
        java.io.RandomAccessFile(disk.file,"rw").use{it.setLength(original.size.toLong())}
        assertArrayEquals(original,disk.file.readBytes())
        val reopened=disk.desk()
        val scope=reopened.source()
        assertNull(reopened.prepare(scope,id(),b,12500L))
        assertTrue(reopened.receive(reopened.lookup(scope)!!,receipt))
        assertEquals(pair,disk.open().snapshot()!!.single().pair)
    }

    @Test fun rotatingEitherKeyDuringStagingCannotReplaceThePendingJournal()=temporary { disk ->
        val original=disk.key
        val guards=disk.guards.toMap()
        val before=disk.file.readBytes()
        val marker=File(disk.file.path+".witness")
        val proof=marker.readBytes()
        for(mode in 0..3){
            val store=TransferJournal(disk.file,disk,checkpoint={
                if(it==JournalPoint.Staged)when(mode){
                    0->disk.key=null
                    1->disk.key=secret()
                    2->disk.guards.clear()
                    else->disk.guards[guards.keys.single()]=secret()
                }
            })
            val desk=TransferDesk(BookSync(store))
            assertNull(desk.prepare(desk.source(),key,b,12500L))
            assertArrayEquals(before,disk.file.readBytes())
            assertArrayEquals(proof,marker.readBytes())
            disk.key=original
            disk.guards.putAll(guards)
            assertTrue(disk.open().snapshot()!!.isEmpty())
        }
    }

    @Test fun changedStagedBytesAfterSyncCannotReceiveAWitness()=temporary { disk ->
        val original=disk.file.readBytes()
        val store=TransferJournal(disk.file,disk,checkpoint={
            if(it==JournalPoint.Staged){
                val stage=File(disk.file.path+".new").takeIf{f->f.exists()}?:disk.file
                val bytes=stage.readBytes()
                bytes[0]=(bytes[0].toInt() xor 1).toByte()
                stage.writeBytes(bytes)
            }
        })
        val desk=TransferDesk(BookSync(store))
        assertNull(desk.prepare(desk.source(),key,b,12500L))
        assertArrayEquals(original,disk.file.readBytes())
        assertTrue(disk.open().snapshot()!!.isEmpty())
    }

    @Test fun interruptedPublicationNeverReturnsATicketOrSilentlyResets() {
        for(point in JournalPoint.entries)temporary { disk ->
            var hit=false
            val storage=TransferJournal(disk.file,disk,checkpoint={
                if(it==point){hit=true;throw java.io.IOException("synthetic disk interruption")}
            })
            val desk=TransferDesk(BookSync(storage))
            assertNull(desk.prepare(desk.source(),key,b,12500L))
            assertTrue(hit)
            val rows=disk.open().snapshot()
            when(point){
                JournalPoint.Staged -> assertTrue(rows!!.isEmpty())
                JournalPoint.Published -> assertNull(rows)
                JournalPoint.Witnessed -> assertEquals(key,rows!!.single().id)
            }
            assertTrue(runCatching{disk.open().enroll()}.isFailure)
        }
    }

    @Test fun coldReaderRejectsAValidOlderJournalOrMissingWitness()=temporary { disk ->
        val empty=disk.file.readBytes()
        val writer=disk.desk()
        assertNotNull(writer.prepare(writer.source(),key,b,12500L))
        val pending=disk.file.readBytes()
        assertTrue(writer.receive(writer.lookup(writer.source())!!,receipt))
        val confirmed=disk.file.readBytes()
        for(older in listOf(empty,pending)) {
            disk.file.writeBytes(older)
            assertNull(disk.open().snapshot())
            assertNull(disk.desk().authorize("7",a,setOf(b),250000L))
        }
        disk.file.writeBytes(confirmed)
        assertTrue(disk.open().snapshot()!!.single().confirmed)
        assertTrue(File(disk.file.path+".witness").delete())
        assertNull(disk.open().snapshot())
        assertTrue(runCatching{disk.open().enroll()}.isFailure)
    }

    @Test fun restoringBothFilesCannotReviveAnOldGenerationEvenAfterSlotReuse()=temporary { disk ->
        val witness=File(disk.file.path+".witness")
        fun save()=disk.file.readBytes() to witness.readBytes()
        fun restore(copy:Pair<ByteArray,ByteArray>){
            disk.file.writeBytes(copy.first)
            witness.writeBytes(copy.second)
        }
        val empty=save()
        val initial=disk.guards.keys.single()
        val desk=disk.desk()
        assertNotNull(desk.prepare(desk.source(),key,b,12500L))
        val pending=save()
        assertNotEquals(initial,disk.guards.keys.single())
        assertTrue(desk.receive(desk.lookup(desk.source())!!,receipt))
        assertEquals(initial,disk.guards.keys.single())
        val current=save()
        for(old in listOf(empty,pending)){
            restore(old)
            assertNull(disk.open().snapshot())
            assertNull(disk.desk().authorize("7",a,setOf(b),250000L))
            assertTrue(runCatching{disk.open().enroll()}.isFailure)
        }
        restore(current)
        assertEquals(pair,disk.open().snapshot()!!.single().pair)
        disk.guards.clear()
        assertNull(disk.open().snapshot())
        assertTrue(runCatching{disk.open().enroll()}.isFailure)
    }

    @Test fun failedKeyCreationDeletionOrSilentNoOpNeverReleasesACommand() {
        for(fault in 0..2)temporary { disk ->
            val desk=disk.desk()
            val scope=desk.source()
            disk.failCreate=fault==0
            disk.failRetire=fault==1
            disk.ignoreRetire=fault==2
            assertNull(desk.prepare(scope,key,b,12500L))
            assertNull(disk.open().snapshot())
            assertTrue(runCatching{disk.open().enroll()}.isFailure)
        }
    }

    @Test fun ambiguousBackupCannotOverwriteTheLivePairDuringRead()=temporary { disk ->
        val desk=disk.desk()
        val old=disk.file.readBytes()
        assertNotNull(desk.prepare(desk.source(),key,b,12500L))
        val live=disk.file.readBytes()
        val backup=File(disk.file.path+".bak")
        backup.writeBytes(old)
        assertNull(disk.open().snapshot())
        assertArrayEquals(live,disk.file.readBytes())
        assertArrayEquals(old,backup.readBytes())
        assertTrue(backup.delete())
        assertEquals(key,disk.open().snapshot()!!.single().id)
    }

    @Test fun interruptedConfirmationNeverPermitsASecondDebitOnUncertainStorage() {
        for(point in JournalPoint.entries)temporary { disk ->
            val writer=disk.desk()
            assertNotNull(writer.prepare(writer.source(),key,b,12500L))
            var hit=false
            val reader=TransferDesk(BookSync(TransferJournal(disk.file,disk,checkpoint={
                if(it==point){hit=true;throw java.io.IOException("lost confirmation")}
            })))
            assertFalse(reader.receive(reader.lookup(reader.source())!!,receipt))
            assertTrue(hit)
            val cold=disk.open().snapshot()
            when(point){
                JournalPoint.Staged -> {
                    assertFalse(cold!!.single().confirmed)
                    val next=disk.desk()
                    assertNull(next.prepare(next.source(),id(),b,12500L))
                }
                JournalPoint.Published -> assertNull(cold)
                JournalPoint.Witnessed -> assertEquals(pair,cold!!.single().pair)
            }
        }
    }

    @Test fun failedNewLookupCancelsTheOlderResultEvenIfStorageReturns()=temporary { disk ->
        val desk=disk.desk()
        val scope=desk.source()
        assertNotNull(desk.prepare(scope,key,b,12500L))
        val ticket=desk.lookup(scope)!!
        val saved=disk.key
        disk.key=null
        assertNull(desk.lookup(scope))
        disk.key=saved
        assertEquals(ProofState.Stale,desk.inspect(ticket,response(receipt)))
        assertFalse(disk.open().snapshot()!!.single().confirmed)
    }

    private fun controlled(disk:Disk,src:SyntheticGrantSource,hook:(JournalPoint)->Unit):LinkedTransfers {
        val desk=TransferDesk(BookSync(TransferJournal(disk.file,disk,checkpoint=hook)))
        val ids=mapOf("cash" to a,"bank" to b)
        val link=BookLink("book","7",ids)
        src.replace(BookGrants("7",setOf(a,b),250000L,"book",ids,a))
        val gate=LinkedTransfers(desk,src)
        val request=gate.begin("book","cash","bank",link)!!
        assertTrue(gate.complete(request,src.answer(request)))
        return gate
    }

    @Test fun stagedReservationRejectsRevocationFromAnIndependentWorker()=temporary { disk ->
        val before=disk.file.readBytes()
        val witness=File(disk.file.path+".witness")
        val prior=witness.readBytes()
        val pool=Executors.newSingleThreadExecutor()
        try {
            var reached=false
            val gate=controlled(disk,authority){point->
                if(point==JournalPoint.Staged){
                    pool.submit { authority.replace(null) }.get(3,TimeUnit.SECONDS)
                    reached=true
                }
            }
            assertNull(gate.prepare(key,12500L))
            assertTrue(reached)
            assertArrayEquals(before,disk.file.readBytes())
            assertArrayEquals(prior,witness.readBytes())
            assertNull(gate.lookup())
            assertTrue(disk.open().snapshot()!!.isEmpty())
            assertNotNull(controlled(disk,authority){}.prepare(key,12500L))
        } finally { pool.shutdownNow() }
    }

    @Test fun expiryAtPublicationPreservesPriorBytesForBothKindsOfWrite()=temporary { disk ->
        var now=0L
        val src=SyntheticGrantSource{now}
        var hits=0
        val slow:(JournalPoint)->Unit={if(it==JournalPoint.Staged){now+=60000;hits++}}
        val empty=disk.file.readBytes()
        assertNull(controlled(disk,src,slow).prepare(key,12500L))
        assertArrayEquals(empty,disk.file.readBytes())
        assertNotNull(controlled(disk,src){}.prepare(key,12500L))
        val pending=disk.file.readBytes()
        val gate=controlled(disk,src,slow)
        val ticket=gate.lookup()!!
        assertEquals(ProofState.Stale,gate.inspect(ticket,response(receipt)))
        assertEquals(2,hits)
        assertArrayEquals(pending,disk.file.readBytes())
        assertFalse(disk.open().snapshot()!!.single().confirmed)
        val again=controlled(disk,src){}
        assertNull(again.prepare(id(),12500L))
        assertEquals(ProofState.Verified,again.inspect(again.lookup()!!,response(receipt)))
    }

    @Test fun revocationAfterRenameWithholdsTicketWithoutDroppingPendingTransfer()=temporary { disk ->
        val gate=controlled(disk,authority){if(it==JournalPoint.Published)authority.replace(null)}
        assertNull(gate.prepare(key,12500L))
        assertNull(gate.lookup())
        assertEquals(key,disk.open().snapshot()!!.single().id)
        val fresh=controlled(disk,authority){}
        assertNull(fresh.prepare(id(),12500L))
        val ticket=fresh.lookup()!!
        assertEquals(ProofState.Missing,fresh.inspect(ticket,ReceiptReply(404)))
        assertEquals(ProofState.Stale,fresh.inspect(ticket,response(receipt)))
        val after=controlled(disk,authority){}
        assertEquals(ProofState.Verified,after.inspect(after.lookup()!!,response(receipt)))
        assertEquals(pair,disk.open().snapshot()!!.single().pair)
    }

    @Test fun lostAccessDuringReceiptPublicationNeverLeaksSuccessOrPostsAgain()=temporary { disk ->
        assertNotNull(controlled(disk,authority){}.prepare(key,12500L))
        for(point in listOf(JournalPoint.Staged,JournalPoint.Witnessed)){
            val gate=controlled(disk,authority){if(it==point)authority.replace(null)}
            val review=gate.lookup()!!
            assertEquals(ProofState.Stale,gate.inspect(review,response(receipt)))
            assertNull(gate.lookup())
            assertEquals(point==JournalPoint.Witnessed,disk.open().snapshot()!!.single().confirmed)
        }
        val fresh=controlled(disk,authority){}
        assertNull(fresh.lookup())
        assertNull(fresh.prepare(key,12500L))
        assertEquals(pair,disk.open().snapshot()!!.single().pair)
    }

    @Test fun blockedGrantCompletionAndLookupRecheckAfterDiskReturns()=temporary { disk ->
        val pending=controlled(disk,authority){}
        assertNotNull(pending.prepare(key,12500L))
        var now=0L
        val src=SyntheticGrantSource{now}
        val ids=mapOf("cash" to a,"bank" to b)
        src.replace(BookGrants("7",setOf(a,b),250000L,"book",ids,a))
        var delay=false
        val lag=object:JournalKeys by disk {
            override fun load(slot:Int):SecretKey? {
                if(delay){now+=60000;delay=false}
                return disk.load(slot)
            }
        }
        val gate=LinkedTransfers(TransferDesk(BookSync(TransferJournal(disk.file,lag))),src)
        fun begin()=gate.begin("book","cash","bank",BookLink("book","7",ids))!!
        val old=begin()
        delay=true
        assertFalse(gate.complete(old,src.answer(old)))
        val fresh=begin()
        assertTrue(gate.complete(fresh,src.answer(fresh)))
        delay=true
        assertNull(gate.lookup())
        assertFalse(disk.open().snapshot()!!.single().confirmed)
    }

    @Test fun coldReadPreservesUnpublishedFilesEvenWhenCommittedPairIsInvalid()=temporary { disk ->
        val witness=File(disk.file.path+".witness")
        val stage=File(disk.file.path+".new")
        val guard=File(witness.path+".new")
        val prior=witness.readBytes()
        stage.writeBytes(byteArrayOf(4,5,6))
        guard.writeBytes(byteArrayOf(7,8,9))
        witness.writeBytes(prior.copyOf(20))
        assertNull(disk.open().snapshot())
        witness.writeBytes(prior)
        assertTrue(disk.open().snapshot()!!.isEmpty())
        assertArrayEquals(byteArrayOf(4,5,6),stage.readBytes())
        assertArrayEquals(byteArrayOf(7,8,9),guard.readBytes())
    }

    @Test fun boundedStagingComparisonChecksEveryChunkAndRejectsShortAndLongFiles() {
        val path=Files.createTempFile("lab-buffer",".dat").toFile()
        try {
            val expected=ByteArray(4*1024*1024){(it%251).toByte()}
            path.writeBytes(expected)
            verifyExactBytes(path,expected)
            java.io.RandomAccessFile(path,"rw").use { file->
                for(index in listOf(0,8191,8192,8193,expected.lastIndex)){
                    file.seek(index.toLong())
                    file.write(expected[index].toInt() xor 1)
                    assertTrue(runCatching { verifyExactBytes(path,expected) }.isFailure)
                    file.seek(index.toLong())
                    file.write(expected[index].toInt())
                }
                file.setLength(expected.size+1L)
                assertTrue(runCatching { verifyExactBytes(path,expected) }.isFailure)
                file.setLength(expected.size-1L)
                assertTrue(runCatching { verifyExactBytes(path,expected) }.isFailure)
            }
        } finally { path.delete() }
    }

    @Test fun accountProjectionBeforeAndAfterPostingMatchesHttpContractOnColdReopen()=temporary { disk ->
        val raw=File(requireNotNull(System.getProperty("lajur.transferContract"))).readText()
        val evidence=decodeReceipt(raw,true)!!
        val ids=mapOf("cash" to evidence.legs[0].account,"bank" to evidence.legs[1].account)
        val source=GrantBinding("7","demo",ids,"cash")
        val link=BookLink("demo","7",ids)
        // Exact fields projected by the isolated GET /accounts test.
        fun projected(posted:Boolean):List<GrantAccount> {
            val wire=evidence.legs.joinToString(",",prefix="[",postfix="]"){leg->
                val balance=if(posted)leg.signedRupiah else 0L
                """{"id":"${leg.account}","userId":7,"currencyCode":"IDR","currentBalance":$balance,"status":"active","share":{"isOwner":true}}"""
            }
            return kotlinx.serialization.json.Json.decodeFromString<List<GrantAccount>>(wire)
        }
        var rows=projected(false)
        var calls=0
        authority.connect(source){calls++;rows.toList()}
        fun fresh():LinkedTransfers {
            val gate=LinkedTransfers(disk.desk(),authority)
            val count=calls
            val request=gate.begin("demo","cash","bank",link)!!
            assertEquals(count,calls)
            val answer=authority.answer(request)
            assertNull(authority.answer(request))
            assertEquals(count+1,calls)
            assertTrue(gate.complete(request,answer))
            return gate
        }
        val writer=fresh()
        val op=writer.prepare(evidence.command,12500L)!!
        assertEquals(ids["cash"],op.account)
        assertEquals(ids["bank"],op.to)
        rows=projected(true).reversed()
        assertEquals(-12500L,source.project(rows)!!.sourceBalance)
        val reader=fresh()
        val ticket=reader.lookup()!!
        assertEquals(ProofState.Verified,reader.inspect(ticket,response(null).copy(body=raw)))
        assertNull(fresh().prepare(evidence.command,12500L))
        assertEquals(evidence.legs.first().pair,disk.open().snapshot()!!.single().pair)
    }

    @Test fun visibleSharedArchivedAndIncompleteAccountsNeverAuthorizeAReservation()=temporary { disk ->
        val ids=mapOf("cash" to a,"bank" to b)
        val binding=GrantBinding("7","book",ids,"cash")
        val link=BookLink("book","7",ids)
        val source=GrantAccount(a,7,"IDR",12500L,"active",GrantRole(true))
        val target=source.copy(id=b,currentBalance=0L)
        val gate=LinkedTransfers(disk.desk(),authority)
        val invalid=listOf(listOf(source),listOf(source,source),listOf(source,target,target),
            listOf(source,target.copy(userId=8)),listOf(source,target.copy(share=GrantRole(false))),
            listOf(source.copy(share=null),target),listOf(source.copy(status="archived"),target),
            listOf(source,target.copy(currencyCode="USD")),listOf(source,target.copy(id=id())))
        for(rows in invalid){
            authority.connect(binding){rows}
            val check=gate.begin("book","cash","bank",link)!!
            assertFalse(gate.complete(check,authority.answer(check)))
            assertNull(gate.prepare(key,12500L))
        }
        assertTrue(disk.open().snapshot()!!.isEmpty())
    }

    @Test fun newReadInvalidatesAnOlderAnswerAcrossTwoViewsEvenOnReadFailure()=temporary { disk ->
        val ids=mapOf("cash" to a,"bank" to b)
        val link=BookLink("book","7",ids)
        var available=true
        authority.connect(GrantBinding("7","book",ids,"cash")){
            if(!available)throw java.io.IOException("synthetic read unavailable")
            ids.values.map{GrantAccount(it,7,"IDR",0L,"active",GrantRole(true))}
        }
        val first=LinkedTransfers(disk.desk(),authority)
        val waiting=first.begin("book","cash","bank",link)!!
        assertTrue(first.complete(waiting,authority.answer(waiting)))
        available=false
        val second=LinkedTransfers(disk.desk(),authority)
        val newer=second.begin("book","cash","bank",link)!!
        assertFalse(second.complete(newer,authority.answer(newer)))
        assertNull(first.prepare(key,12500L))
        assertTrue(disk.open().snapshot()!!.isEmpty())
    }

    @Test fun replacingSessionWhileAccountLookupIsBlockedDiscardsTheLateResult()=temporary { disk ->
        val ids=mapOf("cash" to a,"bank" to b)
        val link=BookLink("book","7",ids)
        val entered=java.util.concurrent.CountDownLatch(1)
        val release=java.util.concurrent.CountDownLatch(1)
        val pool=Executors.newSingleThreadExecutor()
        val completed=java.util.concurrent.atomic.AtomicBoolean(false)
        authority.connect(GrantBinding("7","book",ids,"cash")){
            entered.countDown()
            check(release.await(5,TimeUnit.SECONDS))
            completed.set(true)
            ids.values.map{GrantAccount(it,7,"IDR",0L,"active",GrantRole(true))}
        }
        try {
            val gate=LinkedTransfers(disk.desk(),authority)
            val wait=gate.begin("book","cash","bank",link)!!
            val future=pool.submit<SyntheticGrantSource.Answer?> { authority.answer(wait) }
            assertTrue(entered.await(3,TimeUnit.SECONDS))
            authority.replace(null)
            release.countDown()
            val answer=future.get(3,TimeUnit.SECONDS)
            assertTrue(completed.get())
            assertNull(answer)
            assertFalse(gate.complete(wait,answer))
            assertNull(gate.prepare(key,12500L))
            assertTrue(disk.open().snapshot()!!.isEmpty())
        } finally { release.countDown();pool.shutdownNow() }
    }

    private val capture get()=org.json.JSONObject(observedTransfer)
    private fun projection(name:String)=capture.getJSONObject(name).toString()
    private val capturedProof get()=capture.getJSONObject("proof").let{
        ReceiptReply(it.getInt("code"),it.getString("contentType"),it.getString("cacheControl"),it.getString("body"))
    }
    private val capturedIds get()=capture.getJSONObject("start").getJSONArray("response").let{
        mapOf("cash" to it.getJSONObject(0).getString("id"),"bank" to it.getJSONObject(1).getString("id"))
    }
    private val capturedLink get()=BookLink("lab","1",capturedIds)
    private fun resumeTrace(disk:Disk,source:SyntheticGrantSource):LinkedTransfers? {
        val owner=LinkedTransfers(disk.desk(),source)
        val request=owner.begin("lab","cash","bank",capturedLink)!!
        return owner.takeIf{it.complete(request,source.answer(request))}
    }

    @Test fun readOnlyPostgresPlaybackSurvivesMissingSessionConflictLostOwnerAndColdReopen()=temporary{disk->
        val receipt=decodeReceipt(capturedProof.body,true)!!
        val scope=GrantBinding("1","lab",capturedIds,"cash")
        var response=projection("start")
        var reads=0
        authority.connectProjection(scope){reads++;response}
        val pending=resumeTrace(disk,authority)!!.prepare(receipt.command,31700L)!!
        assertEquals(capturedIds["cash"],pending.account)
        assertEquals(capturedIds["bank"],pending.to)
        assertEquals(1,reads)
        val bytes=disk.file.readBytes()
        response=projection("after")
        for((status,state) in listOf("missing" to ProofState.Missing,"expired" to ProofState.Expired,
            "conflict" to ProofState.Conflict)){
            val owner=resumeTrace(disk,authority)!!
            val ticket=owner.lookup()!!
            assertEquals(state,owner.inspect(ticket,ReceiptReply(capture.getInt(status))))
            assertEquals(ProofState.Stale,owner.inspect(ticket,capturedProof))
            assertArrayEquals(bytes,disk.file.readBytes())
        }
        val active=resumeTrace(disk,authority)!!
        val ticket=active.lookup()!!
        // Ownership changes in the provider without replacing our in-memory source.
        val removed=capture.getJSONObject("removed")
        response=removed.getJSONObject("limited").toString()
        assertEquals(404,removed.getInt("code"))
        assertEquals(ProofState.Stale,active.inspect(ticket,capturedProof))
        assertNull(resumeTrace(disk,authority))
        assertArrayEquals(bytes,disk.file.readBytes())
        response=projection("restored")
        val fresh=resumeTrace(disk,authority)!!
        assertNull(fresh.prepare(id(),31700L))
        val readOnly=resumeTrace(disk,authority)!!
        val count=reads
        assertEquals(ProofState.Verified,readOnly.inspect(readOnly.lookup()!!,capturedProof))
        assertEquals(count+1,reads)
        val saved=disk.open().snapshot()!!.single()
        assertTrue(saved.confirmed)
        assertEquals(receipt.legs.first().pair,saved.pair)
        assertEquals(receipt.command,saved.id)
        assertNull(resumeTrace(disk,authority)!!.lookup())
        assertNull(resumeTrace(disk,authority)!!.prepare(receipt.command,31700L))
    }

    @Test fun accountWireRejectsDuplicateCoercedTruncatedOrNonOwnerEvidence(){
        val scope=GrantBinding("1","lab",capturedIds,"cash")
        val text=projection("after")
        fun accept(input:String?)=decodeGrantProjection(input)?.let(scope::project)
        assertEquals(-31700L,accept(text)!!.sourceBalance)
        for(i in text.indices)assertNull(accept(text.take(i)))
        for(bad in listOf(null,"",text+"[]",text+" ".repeat(4096),
            text.replaceFirst("\"userId\":1","\"userId\":\"1\""),
            text.replaceFirst("\"userId\":1","\"userId\":1,\"userId\":1"),
            text.replaceFirst("\"userId\":1","\"userId\":2"),
            text.replaceFirst("\"isOwner\":true","\"isOwner\":false,\"isOwner\":true"),
            text.replaceFirst("\"isOwner\":true","\"isOwner\":\"true\""),
            text.replaceFirst("\"isOwner\":true","\"isOwner\":false"),
            text.replaceFirst("active","archived"),text.replaceFirst("IDR","USD"),
            text.replaceFirst("success","failure"),
            text.replaceFirst("-31700","-31700.5"),text.replaceFirst("-31700","-31700e0"),
            text.replaceFirst("-31700","9007199254740992"),
            text.replaceFirst(capturedIds.getValue("bank"),capturedIds.getValue("cash")))){
            assertNotEquals(text,bad)
            assertNull(accept(bad))
        }
    }

    @Test fun receiptRecheckDoesNotExtendTheOriginalDeadlineOrBlockRevocation()=temporary{disk->
        var time=0L
        val source=SyntheticGrantSource{time}
        val scope=GrantBinding("1","lab",capturedIds,"cash")
        val receipt=decodeReceipt(capturedProof.body,true)!!
        source.connectProjection(scope){projection("start")}
        resumeTrace(disk,source)!!.prepare(receipt.command,31700L)!!
        val before=disk.file.readBytes()
        for(expire in listOf(false,true)){
            val entered=java.util.concurrent.CountDownLatch(1)
            val release=java.util.concurrent.CountDownLatch(1)
            var count=0
            source.connectProjection(scope){
                if(++count==2){
                    entered.countDown()
                    check(release.await(8,TimeUnit.SECONDS))
                }
                projection("after")
            }
            val gate=resumeTrace(disk,source)!!
            val ticket=gate.lookup()!!
            val pool=Executors.newFixedThreadPool(2)
            try {
                val answer=pool.submit<ProofState>{gate.inspect(ticket,capturedProof)}
                assertTrue(entered.await(8,TimeUnit.SECONDS))
                if(expire)time+=60000L else pool.submit{source.replace(null)}.get(3,TimeUnit.SECONDS)
                release.countDown()
                assertEquals(ProofState.Stale,answer.get(8,TimeUnit.SECONDS))
                assertArrayEquals(before,disk.file.readBytes())
                assertFalse(disk.open().snapshot()!!.single().confirmed)
            }finally{release.countDown();pool.shutdownNow()}
        }
    }

    @Test fun receiptRefreshAcceptsNewBalancesButRefusesMalformedOrFailedLookups()=temporary{disk->
        val binding=GrantBinding("1","lab",capturedIds,"cash")
        val receipt=decodeReceipt(capturedProof.body,true)!!
        var current:String?=projection("start")
        authority.connectProjection(binding){current?:throw java.io.IOException("missing projection")}
        resumeTrace(disk,authority)!!.prepare(receipt.command,31700L)!!
        val before=disk.file.readBytes()
        for(bad in listOf(null,"",projection("after").dropLast(1),projection("after").replace("IDR","EUR"))){
            current=projection("start")
            val gate=resumeTrace(disk,authority)!!
            val ticket=gate.lookup()!!
            current=bad
            assertEquals(ProofState.Stale,gate.inspect(ticket,capturedProof))
            assertArrayEquals(before,disk.file.readBytes())
        }
        current=projection("start")
        val gate=resumeTrace(disk,authority)!!
        val ticket=gate.lookup()!!
        current=projection("after")
        assertEquals(ProofState.Verified,gate.inspect(ticket,capturedProof))
        assertTrue(disk.open().snapshot()!!.single().confirmed)
    }
}
