package id.lajur.lab

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import id.lajur.mobile.BookCommand
import id.lajur.mobile.BookSync
import id.lajur.mobile.CommandJournal
import id.lajur.mobile.PublicationGate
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
// The witness key lives outside the file set. Require exactly one live
// generation on read. Two generations indicate an interrupted rotation.
// Never guess which one to keep or recreate a missing key during recovery.
internal interface JournalKeys {
    fun load(slot:Int):SecretKey?
    fun create(slot:Int):SecretKey
    fun retire(slot:Int)
}

internal fun deviceTransferJournal(context:Context):TransferJournal {
    val alias="id.lajur.lab.transfer.v1"
    val keys=object:JournalKeys {
        private fun store()=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        private fun name(slot:Int)=if(slot==-1)alias else "$alias.witness.$slot"
        override fun load(slot:Int):SecretKey? {
            val db=store()
            if(!db.containsAlias(name(slot)))return null
            return db.getKey(name(slot),null) as SecretKey
        }
        override fun retire(slot:Int) {
            require(slot in 0..1)
            store().deleteEntry(name(slot))
        }
        override fun create(slot:Int):SecretKey {
            check(!store().containsAlias(name(slot)))
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(name(slot),KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
                generateKey()
            }
        }
    }
    return TransferJournal(File(context.noBackupFilesDir,"transfer-v1"),keys)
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
    private val keys:JournalKeys,
    private val capacity:Int=4*1024*1024,
    private val checkpoint:(JournalPoint)->Unit={},
):CommandJournal {
    init { require(capacity in 30..4*1024*1024) }
    private companion object {
        val monitor=Any()
        val label="Lajur/IDR/transfer/1".encodeToByteArray()
        val witnessLabel="Lajur/IDR/witness/1".encodeToByteArray()
    }
    private val file=AtomicFile(path)
    private fun generations()=(0..1).mapNotNull { slot -> keys.load(slot)?.let{slot to it} }
    private fun noBackups() {
        // AtomicFile may silently replace even a valid base with a .bak.
        for(base in listOf(path,marker.baseFile))check(!File(base.path+".bak").exists())
    }
    private val marker=AtomicFile(File(path.path+".witness"))
    private fun witness(bytes:ByteArray,key:SecretKey,write:Boolean) {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        val proof=if(write) {
            cipher.init(Cipher.ENCRYPT_MODE,key)
            check(cipher.iv.size==12)
            null
        } else marker.baseFile.inputStream().use {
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
        check(keys.load(-1)==null && generations().isEmpty())
        write(emptyList(),keys.create(-1),null)
        check(read().isEmpty())
    }
    private fun published():ByteArray {
        noBackups()
        // A read must never clean up .new before the journal and witness
        // authenticate. No implicit AtomicFile recovery on a read-only path.
        return path.inputStream().use { input ->
            val n=input.channel.size()
            require(n in 30L..capacity.toLong())
            ByteArray(n.toInt()).also { DataInputStream(input).readFully(it) }
        }
    }
    private fun read(key:SecretKey=requireNotNull(keys.load(-1)),generation:Pair<Int,SecretKey> = generations().single()):List<BookCommand> {
        val bytes=published()
        witness(bytes,generation.second,false)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes,0,12))
        cipher.updateAAD(label)
        val clear=cipher.doFinal(bytes,12,bytes.size-12)
        return try {
            Json.decodeFromString<List<StoredCommand>>(clear.decodeToString(throwOnInvalidSequence=true)).map {
                BookCommand(it.actor,it.account,it.id,it.to,it.rupiah,it.confirmed,it.pair).also { op -> op.checkTransfer() }
            }
        } finally { clear.fill(0) }
    }
    private fun write(rows:List<BookCommand>,key:SecretKey,previous:Int?,gate:PublicationGate?=null) {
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
            checkpoint(JournalPoint.Staged)
            // Check the current key against the actual staged ciphertext.
            // Do not call file.openRead while the replacement is pending.
            verifyExactBytes(candidate,bytes)
            val verifier=Cipher.getInstance("AES/GCM/NoPadding")
            verifier.init(Cipher.DECRYPT_MODE,requireNotNull(keys.load(-1)),GCMParameterSpec(128,bytes,0,12))
            verifier.updateAAD(label)
            verifier.doFinal(bytes,12,bytes.size-12).fill(0)
            val live=generations()
            if(previous==null)check(live.isEmpty()) else {
                val owner=live.single()
                check(owner.first==previous)
                // Newer Android stages to .new. Older AtomicFile moves the
                // original to .bak before exposing the replacement as base.
                val prior=if(staged.exists())path else File(path.path+".bak")
                val original=prior.inputStream().use { input ->
                    val size=input.channel.size()
                    require(size in 30L..capacity.toLong())
                    ByteArray(size.toInt()).also { DataInputStream(input).readFully(it); check(input.read()==-1) }
                }
                witness(original,owner.second,false)
            }
            // The permission may have changed while waiting for the OS
            // lock, syncing bytes, or loading keys. Serialize only publication
            // against revocation, never the entire staging operation.
            if(gate==null)file.finishWrite(stream)
            else check(gate.runIfCurrent { file.finishWrite(stream); true })
        } catch(e:Exception) {
            file.failWrite(stream)
            throw e
        }
        checkpoint(JournalPoint.Published)
        // Interruption between publication and the witness fails closed.
        check(published().contentEquals(bytes))
        val next=if(previous==0)1 else 0
        val guard=keys.create(next)
        witness(bytes,guard,true)
        witness(bytes,requireNotNull(keys.load(next)),false)
        check(published().contentEquals(bytes))
        if(previous!=null)keys.retire(previous)
        check(generations().single().first==next)
        checkpoint(JournalPoint.Witnessed)
    }
    override fun snapshot():List<BookCommand>? = try { locked{ read() } } catch(e:Exception) {
        if(e is java.util.concurrent.CancellationException)throw e
        null
    }
    override fun replace(expected:List<BookCommand>,next:List<BookCommand>)=commit(expected,next,null)
    override fun replaceUnder(expected:List<BookCommand>,next:List<BookCommand>,gate:PublicationGate)=
        commit(expected,next,gate)
    private fun commit(expected:List<BookCommand>,next:List<BookCommand>,gate:PublicationGate?)=locked {
        val key=requireNotNull(keys.load(-1))
        val generation=generations().single()
        val before=read(key,generation)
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
        write(after,key,generation.first,gate)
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
internal data class BookGrants(val actor:String,val ownedIdr:Set<String>,val sourceBalance:Long,
    val book:String,val bindings:Map<String,String>,val balanceAccount:String)

// Only these projected fields from the two synthetic /accounts rows
// are needed. A shared row may be visible without granting ownership.
@Serializable internal data class GrantRole(val isOwner:Boolean)
@Serializable internal data class GrantAccount(val id:String,val userId:Int,val currencyCode:String,
    val currentBalance:Long,val status:String,val share:GrantRole?)
internal class GrantBinding(val actor:String,val book:String,bindings:Map<String,String>,val from:String) {
    private val ids=bindings.toMap()
    fun project(rows:List<GrantAccount>):BookGrants? {
        val account=ids[from]?:return null
        if(!actorId(actor) || book.isBlank() || ids.size!=2 || ids.keys.any{it.isBlank()} ||
            ids.values.toSet().size!=2 || !ids.values.all(::canonical) || rows.size!=2)return null
        val byId=rows.associateBy{it.id}
        if(byId.keys!=ids.values.toSet() || rows.any{
                it.userId.toString()!=actor || it.currencyCode!="IDR" || it.status!="active" || it.share?.isOwner!=true
            })return null
        return BookGrants(actor,byId.keys.toSet(),byId.getValue(account).currentBalance,book,ids,account)
    }
}

// An independent, serial, in-memory authority for the disconnected lab.
// Each installation owns its own source. Replacing a session (even with
// identical facts) or revoking it retires every answer from that revision.
// Never construct these facts from the link being checked.
internal class SyntheticGrantSource(
    private val clockMillis:()->Long={System.nanoTime()/1_000_000L}
) {
    // Lab-only request lifetime, including time spent waiting for the answer.
    // Never refresh the deadline by answering the same request again.
    private val lifetimeMillis=60_000L
    private var revision=Any()
    private var lookup:(()->BookGrants?)?=null
    private var latest:LinkedTransfers.Request?=null
    private var answered=false
    class Answer internal constructor(internal val request:LinkedTransfers.Request,
        internal val revision:Any,internal val snapshot:BookGrants)
    @Synchronized private fun reset(read:(()->BookGrants?)?) {
        revision=Any()
        latest=null
        lookup=read
    }
    fun replace(next:BookGrants?) {
        val copy=next?.copy(ownedIdr=next.ownedIdr.toSet(),bindings=next.bindings.toMap())
        reset { copy }
    }
    fun connect(binding:GrantBinding,read:()->List<GrantAccount>?) {
        reset { read()?.let(binding::project) }
    }
    fun connectProjection(binding:GrantBinding,read:()->String?){
        connect(binding){decodeGrantProjection(read())}
    }

    // Re-read the independently supplied owner facts after waiting for
    // a receipt. A balance can legitimately move. Permissions, both IDs,
    // currency and the original request lifetime cannot drift. Never hold
    // the revision lock while executing an external read.
    fun revalidate(answer:Answer):Boolean {
        val read=synchronized(this){
            if(current(answer)==null)return false
            lookup?:return false
        }
        val observed=try{read()}catch(e:Exception){
            if(e is java.util.concurrent.CancellationException)throw e
            null
        }?:return false
        val original=current(answer)?:return false
        return original.copy(sourceBalance=observed.sourceBalance)==observed
    }
    @Synchronized fun request():LinkedTransfers.Request {
        answered=false
        return LinkedTransfers.Request(revision,clockMillis()).also{latest=it}
    }
    fun answer(request:LinkedTransfers.Request):Answer? {
        val read=synchronized(this){
            if(latest!==request || answered || request.revision!==revision)return null
            answered=true
            lookup?:return null
        }
        // Fetch only after the initial journal observation. A blocked reader
        // must not prevent a separate worker from revoking the session.
        val snapshot=try { read() } catch(e:Exception) {
            if(e is java.util.concurrent.CancellationException)throw e
            null
        }?:return null
        return synchronized(this){
            if(request!==latest || request.revision!==revision)null else Answer(request,revision,snapshot)
        }
    }
    fun publication(answer:Answer)=PublicationGate { publish ->
        synchronized(this) { current(answer)!=null && publish() }
    }
    @Synchronized fun current(answer:Answer):BookGrants? {
        if(answer.request!==latest || answer.revision!==revision || answer.request.revision!==revision)return null
        val now=clockMillis()
        val start=answer.request.startedAt
        if(now<start || now-start !in 0L until lifetimeMillis)return null
        return answer.snapshot
    }
}

internal class LinkedTransfers(private val desk:TransferDesk,private val source: SyntheticGrantSource) {
    private var accepted:SyntheticGrantSource.Answer?=null
    private var active:BookSync.Scope?=null
    private var target:String?=null

    // Process-local identity only. Never put the mapping or a balance in a ticket.
    class Request internal constructor(internal val revision:Any,internal val startedAt:Long)
    private class Pending(val token:Request,val read:BookSync.Read,val book:String,
        val ids:Map<String,String>,val destination:String)
    private var pending:Pending?=null

    fun close() {
        pending?.let{desk.signOut(it.read.scope)}
        pending=null
        active?.let(desk::signOut)
        active=null
        target=null
        accepted=null
    }

    // Start BEFORE fetching grants. Even a malformed replacement invalidates
    // the previous request, prepared scope and any receipt in flight.
    fun begin(book:String,from:String,to:String,link:BookLink):Request? {
        close()
        if(book.isBlank() || book!=link.book || from.isBlank() || to.isBlank() || from==to)return null
        val ids=link.accounts.toMap()
        if(ids.keys.any{it.isBlank()} || ids.values.toSet().size!=ids.size || !ids.values.all(::canonical))return null
        val source=ids[from]?:return null
        val destination=ids[to]?:return null
        val read=desk.begin(link.actor,source,setOf(destination))?:return null
        val token=this.source.request()
        pending=Pending(token,read,book,ids,destination)
        return token
    }

    // Consume exactly once, including denial. The bound read compares the
    // journal before and after waiting for this particular grant response.
    fun complete(token:Request,answer:SyntheticGrantSource.Answer?):Boolean {
        val waiting=pending?:return false
        if(waiting.token!==token)return false
        pending=null
        val scope=waiting.read.scope
        val grants=answer?.takeIf{it.request===token}?.let(source::current)
        if(grants==null || grants.actor!=scope.actor || grants.book!=waiting.book ||
            grants.bindings!=waiting.ids || grants.balanceAccount!=scope.account ||
            scope.account !in grants.ownedIdr || waiting.destination !in grants.ownedIdr){
            desk.signOut(scope)
            return false
        }
        active=desk.accept(waiting.read,grants.sourceBalance)?:return false
        accepted=answer
        target=waiting.destination
        return authorized()!=null
    }

    private fun authorized():BookSync.Scope? {
        val scope=active?:return null
        if(accepted?.let(source::current)==null){
            close()
            return null
        }
        return scope
    }
    fun prepare(key:String,amount:Long):BookCommand? {
        val scope=authorized()?:return null
        val gate=source.publication(accepted?:return null)
        val op=desk.prepare(scope,key,target?:return null,amount,gate)
        // A change *after* publication cannot roll back a durable intent.
        // Withhold the ticket and require a fresh, read-only reconciliation.
        return if(authorized()===scope)op else null
    }
    fun lookup():BookSync.Review? {
        val scope=authorized()?:return null
        val ticket=desk.lookup(scope)
        return if(authorized()===scope)ticket else null
    }
    fun inspect(ticket:BookSync.Review,reply:ReceiptReply?):ProofState {
        if(ticket.scope!==authorized())return ProofState.Stale
        val answer=accepted?:return ProofState.Stale
        if(!desk.pending(ticket))return ProofState.Stale
        if(reply?.code==200 && !source.revalidate(answer)){
            if(accepted===answer)close()
            return ProofState.Stale
        }
        val gate=source.publication(answer)
        val result=desk.inspect(ticket,reply,gate)
        if(authorized()!==ticket.scope)return ProofState.Stale
        if(result!=ProofState.Stale)close()
        return result
    }
}

// One serial owner per authenticated scope. The transport remains disconnected.
// A caller must obtain a fresh balance and grants before each prepare. All
// durable work runs on the caller's IO worker, never on the main thread.
internal class TransferDesk(private val sync:BookSync<Long>) {
    private var current:BookSync.Scope?=null
    private var checking:BookSync.Review?=null
    private var awaiting:BookSync.Read?=null
    fun begin(actor:String,source:String,destinations:Set<String>):BookSync.Read? {
        current?.let(sync::invalidate)
        awaiting?.let{sync.invalidate(it.scope)}
        current=null
        checking=null
        awaiting=null
        if(!actorId(actor) || !canonical(source) || !destinations.all(::canonical))return null
        val scope=sync.enter(actor,source,true,destinations)
        val read=sync.request(scope)?:run{sync.invalidate(scope);return null}
        awaiting=read
        return read
    }
    fun accept(read:BookSync.Read,balance:Long):BookSync.Scope? {
        if(read!==awaiting)return null
        awaiting=null
        val scope=read.scope
        if(!sync.receive(read,scope.actor,scope.account,balance)){
            sync.invalidate(scope)
            return null
        }
        current=scope
        return scope
    }
    fun prepare(scope:BookSync.Scope,key:String,to:String,amount:Long,gate:PublicationGate?=null):BookCommand? {
        if(scope!==current || !canonical(key) || !canonical(to))return null
        val ticket=sync.transfer(scope,key,to,amount,gate)?:return null
        // Never equate a successful transport with a verified receipt.
        sync.finish(ticket,false)
        return ticket.operation
    }
    fun lookup(scope:BookSync.Scope):BookSync.Review? {
        if(scope!==current)return null
        checking=null
        return sync.review(scope)?.also { checking=it }
    }

    fun pending(ticket:BookSync.Review)=ticket===checking && ticket.scope===current

    // A synthetic, already authenticated GET result only. Never issues a POST.
    fun inspect(ticket:BookSync.Review,reply:ReceiptReply?,gate:PublicationGate?=null):ProofState {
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
        return if(sync.reconcile(ticket,receipt,gate))ProofState.Verified else stop(ProofState.Unconfirmed)
    }

    fun signOut(scope:BookSync.Scope) {
        sync.invalidate(scope)
        if(awaiting?.scope===scope)awaiting=null
        if(current===scope){current=null;checking=null}
    }
}
