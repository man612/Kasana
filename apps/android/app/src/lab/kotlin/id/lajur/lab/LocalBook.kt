@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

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
    val dark: Boolean?, val english: Boolean?, val tuning: Tuning, val journalViews:List<JournalView> = emptyList()
) {
    fun validate() {
        require(journalViews.distinctBy { it.name.lowercase() }.size==journalViews.size)
        require(version == 1 && accounts.isNotEmpty() && categories.any { it.id == defaultCategory })
        val owners = accounts.associateBy { it.id }
        val kinds = categories.associateBy { it.id }
        require(accounts.all { validAccountMark(it.logoKey) && validCardStyle(it.cardStyle) })
        require(owners.size == accounts.size && kinds.size == categories.size)
        require(owners.keys.none { it.isBlank() } && kinds.keys.none { it.isBlank() })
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
        entries.forEach { verify(it, false) }
        planned.forEach { verify(it, true) }
        deleted.forEach { batch -> batch.entries.forEach { verify(it, batch.planned) } }
        for (rows in listOf(entries,planned) + deleted.map { it.entries }) {
            rows.filter { it.transfer != null }.groupBy { requireNotNull(it.transfer) }.forEach { (key, legs) ->
                require(key.isNotBlank() && seenTransfers.add(key))
                require(legs.size == 2 && legs[0].account.id != legs[1].account.id && legs[0].signed == -legs[1].signed)
                require(legs.none { it.balanceAdjustment || it.signed == 0L })
            }
        }
        require(widgets.distinctBy { it.id }.size == widgets.size)
    }

    fun session(): Session {
        validate()
        val ledger = Ledger(asOf, accounts, categories, entries, planned, bills, catalog, applied,
            deleted, time, defaultCategory, refunds)
        return Session(ledger = ledger, templates = templates, general = general, widgets = widgets,
            journalViews=journalViews, accountSort = sort, dark = dark, english = english, tuning = tuning)
    }
}

internal fun Session.committedBook(): LocalBook? = ledger?.let {
    LocalBook(1, it.asOf, it.asOfTime, it.accounts, it.categories, it.defaultCategoryId,
        it.entries, it.planned, it.bills, it.catalog, it.appliedDrafts, it.deleted,
        it.refunds, templates, general, widgets, accountSort, dark, english, tuning, journalViews)
}

internal object BookCodec {
    private val codec = Json { encodeDefaults = true }
    private val header = "Lajur.Lab/1".encodeToByteArray()
    const val limit = 16 * 1024 * 1024
    private const val algorithm = "AES/GCM/NoPadding"

    fun seal(book: LocalBook, key: SecretKey): ByteArray {
        book.validate()
        val cipher = Cipher.getInstance(algorithm)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val nonce = cipher.iv
        require(nonce.size == 12)
        cipher.updateAAD(header)
        val plain = codec.encodeToString(LocalBook.serializer(), book).encodeToByteArray()
        return try {
            require(plain.size <= limit - header.size - 28)
            header + nonce + cipher.doFinal(plain)
        } finally { plain.fill(0) }
    }

    fun open(bytes: ByteArray, key: SecretKey): LocalBook {
        require(bytes.size in (header.size + 28)..limit && bytes.copyOfRange(0, header.size).contentEquals(header))
        val cipher = Cipher.getInstance(algorithm)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, header.size, 12))
        cipher.updateAAD(header)
        val start = header.size + 12
        val plain = cipher.doFinal(bytes, start, bytes.size - start)
        return try {
            codec.decodeFromString(LocalBook.serializer(), plain.decodeToString(throwOnInvalidSequence = true))
        } finally { plain.fill(0) }
    }
}
