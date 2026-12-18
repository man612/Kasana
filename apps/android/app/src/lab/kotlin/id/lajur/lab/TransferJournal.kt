package id.lajur.lab

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import id.lajur.mobile.BookCommand
import id.lajur.mobile.BookSync
import id.lajur.mobile.CommandJournal
import java.io.DataInputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

// Synthetic Android lab only. No file is created on launch, in a temporary
// book, or by the design exercise. Enrollment is explicit and off the UI thread.
internal fun deviceTransferJournal(context:Context):TransferJournal {
    val alias="id.lajur.lab.transfer.v1"
    return TransferJournal(File(context.noBackupFilesDir,"transfer-v1")) { enroll ->
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if(enroll) {
            // A lost or inaccessible journal must never reset the retry barrier.
            check(!store.containsAlias(alias))
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
                generateKey()
            }
        } else store.getKey(alias,null) as SecretKey
    }
}

@Serializable private data class StoredCommand(
    val actor:String,val account:String,val id:String,val to:String,val rupiah:Long,
    val confirmed:Boolean,val pair:String?
)
private fun canonical(id:String)=id.length==36 && runCatching{UUID.fromString(id).toString()==id}.getOrDefault(false)
private fun actorId(id:String)=id.toIntOrNull()?.let{it>0 && it.toString()==id}==true
private fun BookCommand.checkTransfer(){
    require(actorId(actor) && canonical(account) && canonical(id) && to!=null && canonical(requireNotNull(to)))
    require(account!=to && (rupiah?:0L) in 1L..999_999_999_999L)
    require(if(confirmed) pair!=null && canonical(requireNotNull(pair)) else pair==null)
}

// A single installation-wide journal. AtomicFile provides publication only.
// Hold the process monitor AND a separate OS lock over the complete CAS.
internal enum class JournalPoint { Staged, Published, Witnessed }

internal class TransferJournal(
    private val path:File,
    private val capacity:Int=4*1024*1024,
    private val checkpoint:(JournalPoint)->Unit={},
    private val secret:(Boolean)->SecretKey
):CommandJournal {
    init { require(capacity in 30..4*1024*1024) }
    private companion object {
        val monitor=Any()
        val label="Lajur/IDR/transfer/1".encodeToByteArray()
        val witnessLabel="Lajur/IDR/witness/1".encodeToByteArray()
    }
    private val file=AtomicFile(path)
    // Separate authenticated witness detects rollback of the journal alone.
    // A coordinated restore of BOTH files still needs a trusted external anchor.
    private val marker=AtomicFile(File(path.path+".witness"))
    private fun witness(bytes:ByteArray,key:SecretKey,write:Boolean) {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        val proof=if(write) {
            cipher.init(Cipher.ENCRYPT_MODE,key)
            check(cipher.iv.size==12)
            null
        } else marker.openRead().use {
            check(it.channel.size()==28L)
            val raw=ByteArray(28)
            DataInputStream(it).readFully(raw)
            cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,raw,0,12))
            raw
        }
        cipher.updateAAD(witnessLabel)
        cipher.updateAAD(MessageDigest.getInstance("SHA-256").digest(bytes))
        if(proof!=null) {
            check(cipher.doFinal(proof,12,16).isEmpty())
            return
        }
        val tag=cipher.iv+cipher.doFinal()
        val out=marker.startWrite()
        try {
            out.write(tag)
            out.fd.sync()
            marker.finishWrite(out)
        } catch(e:Exception) {
            marker.failWrite(out)
            throw e
        }
    }
    private fun <T> locked(action:()->T):T=synchronized(monitor){
        RandomAccessFile(File(path.path+".lock"),"rw").use { lock ->
            lock.channel.lock().use { action() }
        }
    }
    fun enroll()=locked {
        for(base in listOf(path,marker.baseFile))
            require(listOf("",".bak",".new").none{File(base.path+it).exists()})
        write(emptyList(),secret(true))
        check(read().isEmpty())
    }
    private fun read():List<BookCommand> {
        val bytes=file.openRead().use { input ->
            val n=input.channel.size()
            require(n in 30L..capacity.toLong())
            ByteArray(n.toInt()).also { DataInputStream(input).readFully(it) }
        }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        val key=secret(false)
        witness(bytes,key,false)
        cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes,0,12))
        cipher.updateAAD(label)
        val clear=cipher.doFinal(bytes,12,bytes.size-12)
        return try {
            Json.decodeFromString<List<StoredCommand>>(clear.decodeToString(throwOnInvalidSequence=true)).map {
                BookCommand(it.actor,it.account,it.id,it.to,it.rupiah,it.confirmed,it.pair).also { op -> op.checkTransfer() }
            }
        } finally { clear.fill(0) }
    }
    private fun write(rows:List<BookCommand>,key:SecretKey) {
        val data=rows.map {
            it.checkTransfer()
            StoredCommand(it.actor,it.account,it.id,it.to!!,it.rupiah!!,it.confirmed,it.pair)
        }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key)
        check(cipher.iv.size==12)
        cipher.updateAAD(label)
        val clear=Json.encodeToString(data).encodeToByteArray()
        val bytes=try { cipher.iv+cipher.doFinal(clear) } finally { clear.fill(0) }
        // JSON null -> quoted 36-char UUID (+34), false -> true (-1).
        // Reserve the full confirmation cost for every outstanding intent.
        require(bytes.size.toLong()+33L*rows.count{!it.confirmed}<=capacity)
        val stream=file.startWrite()
        try {
            stream.write(bytes)
            stream.fd.sync()
            check(stream.channel.size()==bytes.size.toLong())
            val staged=File(path.path+".new")
            val candidate=if(staged.exists()) staged else path
            check(candidate.length()==bytes.size.toLong() && candidate.readBytes().contentEquals(bytes))
            checkpoint(JournalPoint.Staged)
            file.finishWrite(stream)
        } catch(e:Exception) {
            file.failWrite(stream)
            throw e
        }
        checkpoint(JournalPoint.Published)
        // Interruption between publication and the witness fails closed.
        witness(bytes,key,true)
        checkpoint(JournalPoint.Witnessed)
    }
    override fun snapshot():List<BookCommand>? = try { locked{ read() } } catch(e:Exception) {
        if(e is java.util.concurrent.CancellationException)throw e
        null
    }
    override fun replace(expected:List<BookCommand>,next:List<BookCommand>)=locked {
        val before=read()
        if(before!=expected) return@locked false
        val after=next.toList()
        // Only append one pending transfer or acknowledge precisely one.
        val valid=when(after.size-before.size){
            1 -> after.dropLast(1)==before && !after.last().confirmed &&
                before.none{it.actor==after.last().actor && (it.id==after.last().id ||
                    (!it.confirmed && (it.touches(after.last().account)||it.touches(after.last().to!!))))}
            0 -> before.indices.singleOrNull{before[it]!=after[it]}?.let { i ->
                val row=after[i]
                !before[i].confirmed && row.confirmed && row.copy(confirmed=false,pair=null)==before[i] &&
                    before.none{it.actor==row.actor && it.pair==row.pair}
            }==true
            else -> false
        }
        if(!valid) return@locked false
        write(after,secret(false))
        read()==after
    }
}

// Only the response object of an authorized GET can reach this decoder.
// Reject duplicate fields, type coercion, trailing content and ambiguous legs.
internal fun decodeReceipt(payload:String?,envelope:Boolean=false):BookSync.Receipt? {
    if(payload==null || payload.length !in 1..4096)return null
    return runCatching {
        android.util.JsonReader(payload.reader()).use { reader ->
            fun string():String {
                require(reader.peek()==android.util.JsonToken.STRING)
                return reader.nextString()
            }
            fun uuid()=string().also{require(canonical(it))}
            fun leg():BookSync.Leg {
                var row:String?=null
                var account:String?=null
                var pair:String?=null
                var value:Long?=null
                reader.beginObject()
                while(reader.hasNext()) when(reader.nextName()){
                    "row" -> {require(row==null);row=uuid()}
                    "account" -> {require(account==null);account=uuid()}
                    "pair" -> {require(pair==null);pair=uuid()}
                    "signedRupiah" -> {
                        require(value==null && reader.peek()==android.util.JsonToken.NUMBER)
                        value=reader.nextString().toLong()
                        require(value!=0L && value in -999_999_999_999L..999_999_999_999L)
                    }
                    else -> error("Unknown posting field")
                }
                reader.endObject()
                return BookSync.Leg(requireNotNull(row),requireNotNull(account),requireNotNull(value),requireNotNull(pair))
            }
            fun body():BookSync.Receipt {
                var actor:String?=null
                var command:String?=null
                var legs:List<BookSync.Leg>?=null
                reader.beginObject()
                while(reader.hasNext()) when(reader.nextName()){
                    "actor" -> {require(actor==null);actor=string().also{require(actorId(it))}}
                    "command" -> {require(command==null);command=uuid()}
                    "legs" -> {
                        require(legs==null)
                        reader.beginArray()
                        legs=listOf(leg(),leg())
                        reader.endArray()
                    }
                    else -> error("Unknown receipt field")
                }
                reader.endObject()
                return BookSync.Receipt(requireNotNull(actor),requireNotNull(command),requireNotNull(legs))
            }
            val result=if(!envelope) body() else {
                var status=false
                var response:BookSync.Receipt?=null
                reader.beginObject()
                while(reader.hasNext()) when(reader.nextName()) {
                    "status" -> { require(!status && string()=="success"); status=true }
                    "response" -> { require(response==null); response=body() }
                    else -> error("Unknown envelope field")
                }
                reader.endObject()
                require(status)
                requireNotNull(response)
            }
            require(reader.peek()==android.util.JsonToken.END_DOCUMENT)
            result
        }
    }.getOrNull()
}

internal enum class ProofState {
    Pending, Verified, Missing, Conflict, Expired, Revoked, SignedOut, Unavailable, Invalid, Unconfirmed, Stale
}

internal data class ReceiptReply(val code:Int,val contentType:String="",val cacheControl:String="",val body:String?=null)

// Inputs for a disconnected mapping exercise. Neither is a credential.
// Only stable IDs are compared. No account names, tokens or balances on disk.
internal data class BookLink(val book:String,val actor:String,val accounts:Map<String,String>)
internal data class BookGrants(val actor:String,val ownedIdr:Set<String>,val sourceBalance:Long)

internal class LinkedTransfers(private val desk:TransferDesk) {
    private var active:BookSync.Scope?=null
    private var target:String?=null

    fun close() {
        active?.let(desk::signOut)
        active=null
        target=null
    }

    fun open(book:String,from:String,to:String,link:BookLink,grants:BookGrants):Boolean {
        close()
        if(book.isBlank() || book!=link.book || link.actor!=grants.actor ||
            from.isBlank() || to.isBlank() || from==to)return false
        val ids=link.accounts.toMap()
        if(ids.values.toSet().size!=ids.size)return false
        val source=ids[from]?:return false
        val destination=ids[to]?:return false
        if(source !in grants.ownedIdr || destination !in grants.ownedIdr)return false
        active=desk.authorize(grants.actor,source,setOf(destination),grants.sourceBalance)?:return false
        target=destination
        return true
    }

    fun prepare(key:String,amount:Long):BookCommand? {
        val scope=active?:return null
        return desk.prepare(scope,key,target?:return null,amount)
    }
    fun lookup()=active?.let(desk::lookup)
    fun inspect(ticket:BookSync.Review,reply:ReceiptReply?)=desk.inspect(ticket,reply)
}

// One serial owner per authenticated scope. The transport remains disconnected.
// A caller must obtain a fresh balance and grants before each prepare. All
// durable work runs on the caller's IO worker, never on the main thread.
internal class TransferDesk(private val sync:BookSync<Long>) {
    private var current:BookSync.Scope?=null
    private var checking:BookSync.Review?=null
    fun authorize(actor:String,source:String,destinations:Set<String>,balance:Long):BookSync.Scope? {
        // Discard the previous capability even if the next identity payload
        // cannot be parsed. No late lookup may act across that boundary.
        current?.let(sync::invalidate)
        current=null
        checking=null
        if(!actorId(actor) || !canonical(source) || !destinations.all(::canonical))return null
        val scope=sync.enter(actor,source,true,destinations)
        val read=sync.request(scope)?:return null
        if(!sync.receive(read,actor,source,balance))return null
        current=scope
        return scope
    }
    fun prepare(scope:BookSync.Scope,key:String,to:String,amount:Long):BookCommand? {
        if(!canonical(key) || !canonical(to))return null
        val ticket=sync.transfer(scope,key,to,amount)?:return null
        // Never equate a successful transport with a verified receipt.
        sync.finish(ticket,false)
        return ticket.operation
    }
    fun lookup(scope:BookSync.Scope)=sync.review(scope)?.also { checking=it }

    // A synthetic, already authenticated GET result only. Never issues a POST.
    fun inspect(ticket:BookSync.Review,reply:ReceiptReply?):ProofState {
        if(ticket!==checking || ticket.scope!==current)return ProofState.Stale
        checking=null
        fun stop(state:ProofState):ProofState {
            signOut(ticket.scope)
            return state
        }
        if(reply==null)return stop(ProofState.Unavailable)
        when(reply.code) {
            401 -> return stop(ProofState.Expired)
            403 -> return stop(ProofState.Revoked)
            404 -> return stop(ProofState.Missing)
            409 -> return stop(ProofState.Conflict)
            200 -> Unit
            else -> return stop(ProofState.Unavailable)
        }
        if(!reply.contentType.substringBefore(';').trim().equals("application/json",true) ||
            reply.cacheControl.split(',').none{it.trim().equals("no-store",true)})
            return stop(ProofState.Invalid)
        val receipt=decodeReceipt(reply.body,true)?:return stop(ProofState.Invalid)
        val op=ticket.operation
        if(receipt.actor!=op.actor || receipt.command!=op.id)return stop(ProofState.Invalid)
        return if(sync.reconcile(ticket,receipt))ProofState.Verified else stop(ProofState.Unconfirmed)
    }

    fun signOut(scope:BookSync.Scope) {
        sync.invalidate(scope)
        if(current===scope){current=null;checking=null}
    }
}
