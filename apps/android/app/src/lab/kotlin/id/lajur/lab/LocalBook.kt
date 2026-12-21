@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.time.LocalDate
import java.time.LocalTime
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

internal object DateText : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LabDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
internal object TimeText : KSerializer<LocalTime> {
    override val descriptor = PrimitiveSerialDescriptor("LabTime", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalTime) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalTime = LocalTime.parse(decoder.decodeString())
}

// Allowlist committed data only. A Session also contains identity scenarios,
// external file selections, editor drafts and undo history which must stay transient.
@Serializable
internal data class LocalBook(
    val version: Int, val asOf: LocalDate, val time: LocalTime,
    val accounts: List<Account>, val categories: List<Category>, val defaultCategory: String,
    val entries: List<Entry>, val planned: List<Entry>, val bills: List<Bill>,
    val catalog: Catalog, val applied: Set<String>, val deleted: List<DeletedBatch>,
    val refunds: List<RefundShare>, val templates: List<TransactionTemplate>,
    val general: GeneralPrefs, val widgets: List<WidgetPlacement>, val sort: AccountSort,
    val dark: Boolean?, val english: Boolean?, val tuning: Tuning, val journalViews:List<JournalView> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val startedEmpty: Boolean = false,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val tagAlerts:List<TagAlert> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val noticeMarks:List<NoticeMark> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val pivotBookmarks:List<PivotBookmark> = emptyList()
) {
    fun validate() {
        val pivotOwners=accounts.mapTo(hashSetOf()){it.id}
        require(pivotBookmarks.size<=25 && pivotBookmarks.distinctBy{it.name.lowercase()}.size==pivotBookmarks.size)
        require(pivotBookmarks.all{it.matches(pivotOwners,asOf)})
        require(noticeMarks.distinctBy{it.id}.size==noticeMarks.size)
        require(noticeMarks.all{it.id.owner.isNotBlank() && it.occurrence.isNotEmpty() && it.state!=NoticeState.Unread})
        val tagIds=catalog.tags.mapTo(hashSetOf()){it.id}
        require(tagAlerts.all{it.valid && it.tag in tagIds})
        require(tagAlerts.distinctBy{it.copy(enabled=true,reviewed=emptySet())}.size==tagAlerts.size)
        require(journalViews.distinctBy { it.name.lowercase() }.size==journalViews.size)
        require(accounts.isNotEmpty() && categories.any { it.id == defaultCategory })
        require(version == (if(catalog.budgetHistory.isEmpty()) 1 else 2))
        if (version==2) {
            require(startedEmpty)
            catalog.validatePeriods(categories.filterNot{it.protected}.map{it.id}.toSet())
        }
        require(catalog.trackers.all{validTrackerLines(it.lines,categories)})
        val owners = accounts.associateBy { it.id }
        val kinds = categories.associateBy { it.id }
        require(accounts.all { validAccountMark(it.logoKey) && validCardStyle(it.cardStyle) })
        if(catalog.accounts.values.any{it.archived}){
            val dedicated=catalog.loans.map{it.id}.toSet()+catalog.vehicles.map{it.id}
            require(catalog.accounts.all{(id,info)->!info.archived || (id in owners && id !in dedicated)})
            require(accounts.any{it.id !in dedicated && catalog.accounts[it.id]?.archived!=true})
        }
        require(owners.size == accounts.size && kinds.size == categories.size)
        require(owners.keys.none { it.isBlank() } && kinds.keys.none { it.isBlank() })
        require(accounts.none { it.openingDate?.isAfter(asOf) == true })
        val seenTransfers = hashSetOf<String>()
        val ids = hashSetOf<String>()
        fun verify(row: Entry, future: Boolean) {
            require(row.id.isNotBlank() && ids.add(row.id) && row.isPlanned == future)
            require(owners[row.account.id] == row.account && kinds[row.category.id] == row.category)
            require(row.signed != Long.MIN_VALUE && row.splits.all { it.amount > 0 && kinds[it.category.id] == it.category })
            if (row.splits.isNotEmpty()) {
                require(row.isCashFlow)
                val magnitude = kotlin.math.abs(row.signed)
                val assigned = row.splits.fold(0L) { sum, split -> Math.addExact(sum, split.amount) }
                require(assigned <= magnitude)
                require(row.categoryAllocations().fold(0L) { sum, part -> Math.addExact(sum, part.second) } == row.signed)
            }
        }
        // Mirror the order of Ledger.balances. A book which cannot be
        // reopened due to overflow must never replace the prior copy.
        val balances = accounts.associate { it.id to it.opening }.toMutableMap()
        entries.forEach {
            verify(it, false)
            require(it.date <= asOf)
            val id = it.account.id
            balances[id] = Math.addExact(balances.getValue(id), it.signed)
        }
        planned.forEach { verify(it, true) }
        deleted.forEach { batch -> batch.entries.forEach { verify(it, batch.planned) } }
        fun verifyTransfers(rows: List<Entry>) {
            val pending = hashMapOf<String, Entry>()
            for (row in rows) {
                val key = row.transfer ?: continue
                require(key.isNotBlank() && key !in seenTransfers && !row.balanceAdjustment && row.signed != 0L)
                val other = pending.remove(key)
                if (other == null) pending[key] = row else {
                    require(other.account.id != row.account.id && other.signed == -row.signed && other.date == row.date)
                    seenTransfers.add(key)
                }
            }
            require(pending.isEmpty())
        }
        verifyTransfers(entries)
        verifyTransfers(planned)
        deleted.forEach { verifyTransfers(it.entries) }
        // The derived chart and monthly totals are constructed during open.
        // Catch aggregate overflow even if every individual account fits.
        balances.values.fold(java.math.BigInteger.ZERO) { total, value ->
            total + value.toBigInteger()
        }.checkedBookLong()
        require(widgets.distinctBy { it.id }.size == widgets.size)
    }

    fun session(): Session {
        validate()
        val ledger = Ledger(asOf, accounts, categories, entries, planned, bills, catalog, applied,
            deleted, time, defaultCategory, refunds)
        return Session(ledger = ledger, startedEmpty = startedEmpty, templates = templates, general = general, widgets = widgets,
            sharingLab = if (startedEmpty) emptySharing() else sampleSharing(),
            pivotBookmarks=pivotBookmarks,tagAlerts=tagAlerts,noticeMarks=noticeMarks,journalViews=journalViews, accountSort = sort, dark = dark, english = english, tuning = tuning)
    }
}

internal fun Session.committedBook(): LocalBook? = ledger?.let {
    LocalBook(if(it.catalog.budgetHistory.isEmpty()) 1 else 2, it.asOf, it.asOfTime, it.accounts, it.categories, it.defaultCategoryId,
        it.entries, it.planned, it.bills, it.catalog, it.appliedDrafts, it.deleted,
        it.refunds, templates, general, widgets, accountSort, dark, english, tuning, journalViews, startedEmpty,tagAlerts,noticeMarks,pivotBookmarks)
}

// Bound both sides of compression. The encrypted file still has its original
// ceiling. No temporary cleartext file, giant JSON string or trusted gzip size.
private class BookTooLarge : IllegalArgumentException("Local book exceeds size limit")

private class LimitedWriter(private val destination: OutputStream, private val limit: Int) : OutputStream() {
    private var used = 0
    override fun write(b: Int) {
        if (used >= limit) throw BookTooLarge()
        destination.write(b)
        used++
    }
    override fun write(b: ByteArray, off: Int, len: Int) {
        if (len > limit - used) throw BookTooLarge()
        destination.write(b, off, len)
        used += len
    }
    override fun flush() = destination.flush()
}

private class LimitedReader(private val source: InputStream, private var remaining: Int) : InputStream() {
    override fun read(): Int {
        val b = source.read()
        if (b != -1) {
            if (remaining == 0) throw BookTooLarge()
            remaining--
        }
        return b
    }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val read = source.read(b, off, minOf(len, remaining + 1))
        if (read > remaining) throw BookTooLarge()
        if (read > 0) remaining -= read
        return read
    }
}

private class ClearBuffer : ByteArrayOutputStream() {
    fun clearBytes() { buf.fill(0); reset() }
}

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
internal object BookCodec {
    private val codec = Json { encodeDefaults = true }
    private val header = "Lajur.Lab/1".encodeToByteArray()
    private val packed = "Lajur.Lab/2".encodeToByteArray()
    const val limit = 16 * 1024 * 1024
    private const val expandedLimit = 64 * 1024 * 1024
    private const val algorithm = "AES/GCM/NoPadding"

    private fun encode(book: LocalBook, compress: Boolean): ByteArray {
        val clear = ClearBuffer()
        try {
            val bounded = LimitedWriter(clear, limit - header.size - 28)
            if (compress) {
                GZIPOutputStream(bounded, 8192).use { gzip ->
                    codec.encodeToStream(LocalBook.serializer(), book, LimitedWriter(gzip, expandedLimit))
                }
            } else codec.encodeToStream(LocalBook.serializer(), book, bounded)
            return clear.toByteArray()
        } finally { clear.clearBytes() }
    }

    fun seal(book: LocalBook, key: SecretKey): ByteArray {
        // Reconstruct the derived ledger before replacing the only copy.
        // Net refunds and intermediate chart totals may fail even when the
        // final balances and transfer sums are valid.
        book.session()
        val cipher = Cipher.getInstance(algorithm)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val nonce = cipher.iv
        require(nonce.size == 12)
        // Keep the original authenticated format whenever it fits. Only books
        // that could not be saved in v1 need the packed envelope.
        var format = header
        val plain = try { encode(book, false) } catch (_: BookTooLarge) {
            format = packed
            encode(book, true)
        }
        return try {
            cipher.updateAAD(format)
            format + nonce + cipher.doFinal(plain)
        } finally { plain.fill(0) }
    }

    fun open(bytes: ByteArray, key: SecretKey): LocalBook {
        require(bytes.size in (header.size + 28)..limit)
        val format = bytes.copyOfRange(0, header.size)
        val compressed = format.contentEquals(packed)
        require(compressed || format.contentEquals(header))
        val cipher = Cipher.getInstance(algorithm)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, header.size, 12))
        cipher.updateAAD(format)
        val start = header.size + 12
        // Authenticate before parsing or inflating anything.
        val plain = cipher.doFinal(bytes, start, bytes.size - start)
        return try {
            if (!compressed) codec.decodeFromString(LocalBook.serializer(), plain.decodeToString(throwOnInvalidSequence = true))
            else GZIPInputStream(plain.inputStream(), 8192).use { gzip ->
                val source = LimitedReader(gzip, expandedLimit)
                codec.decodeFromStream(LocalBook.serializer(), source).also { require(source.read() == -1) }
            }
        } finally { plain.fill(0) }
    }
}

// BigInteger.longValueExact() requires API 31. bitLength excludes the sign
// bit, including at Long.MIN_VALUE. Reject overflow before narrowing.
internal fun java.math.BigInteger.checkedBookLong(): Long {
    if (bitLength() > 63) throw ArithmeticException("Book amount outside signed 64-bit range")
    return toLong()
}
