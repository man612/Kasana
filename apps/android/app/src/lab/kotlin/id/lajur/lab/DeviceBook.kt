package id.lajur.lab

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

internal interface BookStore {
    fun read(): LocalBook?
    // Unlike opening a session, inspection cannot acquire a newer owner's lease.
    fun inspect(): LocalBook? = read()
    fun save(book: LocalBook)
    fun remove()
}

internal class StaleBook : IllegalStateException("Local revision changed")

// AtomicFile protects replacement, not concurrent access. The lab runs in
// one process. Every model for this file shares one gate; a former owner
// cannot overwrite or delete a revision it has never opened.
internal class BookGate {
    private var revision = 0L
    fun connect(target: BookStore): BookStore = object : BookStore {
        private var seen: Long? = null
        private var readable = false

        override fun read(): LocalBook? = synchronized(this@BookGate) {
            seen = revision
            readable = false
            target.read().also { readable = true }
        }

        override fun inspect(): LocalBook? = synchronized(this@BookGate) {
            if (seen != revision || !readable) throw StaleBook()
            target.read()
        }

        private fun change(action: () -> Unit) = synchronized(this@BookGate) {
            if (seen != revision || !readable) throw StaleBook()
            // A failed readback can follow a successful rename. Invalidate
            // competing owners even if this writer doesn't report success.
            revision += 1
            seen = revision
            action()
        }

        override fun save(book: LocalBook) = change {
            target.save(book)
        }

        override fun remove() = change {
            target.remove()
            readable = true
        }
    }
}

private val localBookGate = BookGate()
internal class DeviceBook(context: Context) : BookStore by localBookGate.connect(AndroidBook(context))

private class AndroidBook(context: Context) : BookStore {
    private val app = context.applicationContext
    private val file by lazy { AtomicFile(File(app.noBackupFilesDir, "lajur-session-v1")) }
    // The lab manifest uses the platform Application. Host tests supply
    // keys explicitly at the Application boundary, never on a key error.
    private val keys:LocalBookKeys = (app as? LocalBookKeys) ?: PlatformBookKeys()
    private val storage by lazy { AtomicBookStore(file, keys::resolve, keys::removeKey, keys::present) }
    override fun read() = storage.read()
    override fun save(book: LocalBook) = storage.save(book)
    override fun remove() = storage.remove()
}

internal interface LocalBookKeys {
    fun resolve(create:Boolean):SecretKey
    fun present():Boolean
    fun removeKey()
}

private class PlatformBookKeys : LocalBookKeys {
    private val alias = "id.lajur.lab.local.v1"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    override fun present()=store().containsAlias(alias)
    override fun removeKey()=store().deleteEntry(alias)
    override fun resolve(create: Boolean): SecretKey {
        val existing = store().getKey(alias, null)
        if (existing != null) return existing as SecretKey
        check(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }
}

// Keep the real AtomicFile path testable with host keys and a failing stream.
internal class AtomicBookStore(
    private val file: AtomicFile,
    private val key: (create: Boolean) -> SecretKey,
    private val deleteKey: () -> Unit,
    private val keyPresent: () -> Boolean = { false },
    private val writeBytes: (java.io.OutputStream, ByteArray) -> Unit = { out, data -> out.write(data) }
) : BookStore {
    private fun hasCopy(): Boolean {
        val base = file.baseFile
        return base.exists() || File(base.path + ".bak").exists() || File(base.path + ".new").exists()
    }

    // An interrupted first write has no committed base. Even a complete
    // ciphertext in .new is not a published revision. Keep it untouched.
    private fun rejectOrphan() {
        val base = file.baseFile
        val backup = File(base.path + ".bak")
        val stage = File(base.path + ".new")
        // Legacy recovery can rename .bak over an existing base on open
        // or write. When two candidates coexist neither has known authority.
        // Preserve both until resolved. A lone backup can still be recovered.
        check(!backup.exists() || (!base.exists() && !stage.exists()))
        check(base.exists() || !stage.exists())
    }

    private fun bytes(): ByteArray? {
        rejectOrphan()
        // AtomicFile.openRead can delete .new or promote .bak. Authenticate
        // the committed candidate before letting recovery touch either copy.
        val base=file.baseFile
        val backup=File(base.path+".bak")
        val stage=File(base.path+".new")
        if(backup.exists() || stage.exists()){
            val committed=if(backup.exists())backup else base
            val prior=committed.inputStream().use { readBounded(it) }
            BookCodec.open(prior,key(false))
        }
        val stream = try { file.openRead() } catch (e: FileNotFoundException) {
            if (hasCopy()) throw e
            return null
        }
        return stream.use { readBounded(it) }
    }

    private fun readBounded(it: java.io.FileInputStream):ByteArray {
        val length = it.channel.size()
        require(length in 1L..BookCodec.limit.toLong())
        val data = ByteArray(length.toInt())
        java.io.DataInputStream(it).readFully(data)
        check(it.read()==-1)
        return data
    }

    // Do not call AtomicFile.openRead during startWrite: it can discard
    // the pending file. Android writes to .new, or directly to the base
    // with a backup on older versions. Refuse to finish on a mismatch.
    private fun verifyPending(expected: ByteArray) {
        val base = file.baseFile
        val staged = File(base.path + ".new")
        val candidate = if (staged.exists()) staged else base
        verifyExactBytes(candidate,expected)
    }

    // A surviving key is evidence of a previous attempt, not proof of a
    // fresh installation. Fail closed even on a cold read without a base.
    private fun requireEmpty(){
        if(hasCopy() || keyPresent())throw StaleBook()
    }

    override fun read(): LocalBook? {
        val data=bytes()
        if(data==null){requireEmpty();return null}
        return BookCodec.open(data,key(false))
    }
    override fun save(book: LocalBook) {
        // A missing alias may be temporary. Never generate a replacement
        // while an encrypted copy or an unfinished write is still present.
        rejectOrphan()
        val fresh=!hasCopy()
        if(fresh)requireEmpty() else requireNotNull(read())
        val sealed = BookCodec.seal(book, key(fresh))
        val output = file.startWrite()
        try {
            writeBytes(output, sealed)
            // Detect a silent short write before publishing the replacement.
            check(output.channel.size() == sealed.size.toLong())
            output.fd.sync()
            verifyPending(sealed)
            // Re-resolve after the write. A key lost or replaced mid-write
            // must fail while AtomicFile can still keep the previous base.
            check(BookCodec.open(sealed,key(false))==book)
            file.finishWrite(output)
        } catch (e: Exception) {
            file.failWrite(output)
            throw e
        }
        // Do not allocate a second encrypted book (up to 16 MiB) or
        // let openRead silently remove a leftover stage after failed rename.
        val published = file.baseFile
        if (File(published.path + ".new").exists() || File(published.path + ".bak").exists()) throw StaleBook()
        verifyExactBytes(published, sealed)
    }
    override fun remove() {
        rejectOrphan()
        if(!hasCopy()){requireEmpty();return}
        requireNotNull(read())
        file.delete()
        check(bytes() == null)
        deleteKey()
        requireEmpty()
    }
}

// Compare without allocating another copy of a multi-megabyte encrypted file.
internal fun verifyExactBytes(candidate: File, expected: ByteArray) {
    val buffer = ByteArray(8192)
    candidate.inputStream().use { input ->
        var offset = 0
        while (offset < expected.size) {
            val n = input.read(buffer, 0, minOf(buffer.size, expected.size - offset))
            check(n > 0)
            for (i in 0 until n) check(buffer[i] == expected[offset + i])
            offset += n
        }
        check(input.read() == -1)
    }
}
