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

        private fun change(action: () -> Unit) = synchronized(this@BookGate) {
            if (seen != revision) throw StaleBook()
            // A failed readback can follow a successful rename. Invalidate
            // competing owners even if this writer doesn't report success.
            revision += 1
            seen = revision
            action()
        }

        override fun save(book: LocalBook) = change {
            check(readable)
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
    private val alias = "id.lajur.lab.local.v1"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun key(create: Boolean): SecretKey {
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

    private fun bytes(): ByteArray? {
        val stream = try { file.openRead() } catch (e: FileNotFoundException) {
            val base = file.baseFile
            if (base.exists() || File(base.path + ".bak").exists() || File(base.path + ".new").exists()) throw e
            return null
        }
        return stream.use {
            val length = it.channel.size()
            require(length in 1L..BookCodec.limit.toLong())
            val data = ByteArray(length.toInt())
            java.io.DataInputStream(it).readFully(data)
            data
        }
    }

    override fun read(): LocalBook? = bytes()?.let { BookCodec.open(it,key(false)) }
    override fun save(book: LocalBook) {
        val sealed = BookCodec.seal(book,key(true))
        val output = file.startWrite()
        try {
            output.write(sealed)
            output.fd.sync()
            file.finishWrite(output)
        } catch (e: Exception) {
            file.failWrite(output)
            throw e
        }
        check(sealed.contentEquals(bytes()))
    }
    override fun remove() {
        file.delete()
        check(bytes() == null)
        store().deleteEntry(alias)
    }
}
