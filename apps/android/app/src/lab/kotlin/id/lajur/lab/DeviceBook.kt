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

internal class DeviceBook(context: Context) : BookStore {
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
            if (base.exists() || File(base.path + ".bak").exists()) throw e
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
