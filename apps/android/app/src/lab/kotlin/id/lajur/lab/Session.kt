package id.lajur.lab

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal enum class Tab { Dashboard, Accounts, Journal, Analysis }
internal enum class Panel {
    Directory, Trend, Bills, Receipt, Editor, Source, Destination, Category, Payment,
    Discard, Lab, Trial, DatePicker, Payee, Tags, Split, Delete, Filters, Planned,
    Budget, Goals, Trackers, Groups, PayeeDirectory, TagDirectory, WidgetLayout, WidgetDetail,
    Period, Report, AccountCreate, AccountDetail, Categories, Currencies, Appearance, Feature, Trash, Language, GoalDetail, TrackerDetail, PayeeDetail
}

internal data class JournalFilter(val accountId: String? = null, val categoryId: String? = null,
    val payeeId: String? = null, val tagId: String? = null, val kind: Kind? = null,
    val monthOnly: Boolean = false) {
    val active get() = this != JournalFilter()
    fun accepts(entry: Entry, month: java.time.YearMonth): Boolean =
        (accountId == null || entry.account.id == accountId) &&
        (categoryId == null || entry.category.id == categoryId || entry.splits.any { it.category.id == categoryId }) &&
        (payeeId == null || entry.payeeId == payeeId) &&
        (tagId == null || tagId in entry.tagIds) &&
        (kind == null || when (kind) {
            Kind.Transfer -> entry.transfer != null
            Kind.Income -> entry.transfer == null && entry.signed > 0
            Kind.Expense -> entry.transfer == null && entry.signed < 0
        }) && (!monthOnly || java.time.YearMonth.from(entry.date) == month)
}
internal data class Tuning(val opacity: Int = 92, val radius: Int = 28, val blur: Int = 4, val solid: Boolean = false) {
    init { require(opacity in 86..100 && radius in 20..32 && blur in 0..6) }
    fun encode() = """{"version":1,"opacity":$opacity,"radius":$radius,"blur":$blur,"solid":$solid}"""
    companion object {
        fun decode(text: String): Tuning {
            // Accept our own canonical schema only, never expressions, URLs or unknown properties.
            require(text.length <= 256)
            val value = JSONObject(text)
            val tuning = Tuning(value.getInt("opacity"), value.getInt("radius"), value.getInt("blur"), value.getBoolean("solid"))
            require(text.trim() == tuning.encode())
            return tuning
        }
    }
}

internal data class Session(
    val ledger: Ledger? = null, val failed: Boolean = false, val tab: Tab = Tab.Dashboard,
    val panel: Panel? = null, val draft: Draft? = null, val original: Draft? = null,
    val receipt: Entry? = null, val filter: String = "", val offset: Int = 0,
    val dark: Boolean? = null, val tuning: Tuning = Tuning(), val saving: Boolean = false,
    val saveFailed: Boolean = false, val saved: Boolean = false,
    val createMore: Boolean = false, val undoLedger: Ledger? = null, val receiptOrigin: Panel? = null,
    val filters: JournalFilter = JournalFilter(), val widgets: List<WidgetPlacement> = defaultWidgets,
    val widgetDraft: List<WidgetPlacement>? = null, val widgetDetail: WidgetId? = null,
    val selectedAccountId: String? = null, val report: ReportKind = ReportKind.Spending,
    val feature: FeatureRoute? = null, val english: Boolean? = false, val selectedEntityId: String? = null
) {
    fun back(): Session = when {
        saving -> this
        panel == Panel.Editor && draft != original -> copy(panel = Panel.Discard)
        panel == Panel.Editor -> cancelDraft()
        draft != null -> copy(panel = Panel.Editor)
        panel == Panel.Delete -> copy(panel = Panel.Receipt)
        panel == Panel.Receipt -> copy(panel = receiptOrigin, receipt = null, receiptOrigin = null)
        panel == Panel.GoalDetail -> copy(panel = Panel.Goals, selectedEntityId = null)
        panel == Panel.TrackerDetail -> copy(panel = Panel.Trackers, selectedEntityId = null)
        panel == Panel.PayeeDetail -> copy(panel = Panel.PayeeDirectory, selectedEntityId = null)
        panel == Panel.WidgetLayout -> copy(panel = null, widgetDraft = null)
        panel != null -> copy(panel = null, receipt = null, receiptOrigin = null)
        tab != Tab.Dashboard -> copy(tab = Tab.Dashboard)
        else -> this
    }
    fun cancelDraft() = copy(panel = if (draft?.editingId != null && receipt != null) Panel.Receipt else null,
        draft = null, original = null, saveFailed = false, createMore = false)
}

// One disposable synthetic session. Draft survives activity recreation, never written to disk.
internal class LabModel(application: Application) : AndroidViewModel(application) {
    private val mutable = MutableStateFlow(Session())
    val state = mutable.asStateFlow()
    private var generation = 0

    init { load() }
    fun load() {
        val ticket = ++generation
        mutable.value = Session()
        viewModelScope.launch {
            val ledger = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().assets.open("ledger.json").bufferedReader().use { parseLedger(it.readText()) }
                }.getOrNull()
            }
            if (ticket == generation) mutable.value = Session(ledger, failed = ledger == null)
        }
    }
    fun update(block: Session.() -> Session) {
        val current = mutable.value
        if (!current.saving) mutable.value = current.block()
    }
    fun openEditor() = update {
        if (panel != null || ledger == null) return@update this
        val new = ledger.begin()
        copy(panel = Panel.Editor, draft = new, original = new, saved = false, saveFailed = false, createMore = false)
    }
    fun editReceipt() = update {
        if (panel != Panel.Receipt || ledger == null || receipt == null) return@update this
        val new = ledger.edit(receipt)
        copy(panel = Panel.Editor, draft = new, original = new, saveFailed = false, createMore = false)
    }
    fun duplicateReceipt() = update {
        if (panel != Panel.Receipt || ledger == null || receipt == null) return@update this
        val new = ledger.edit(receipt).copy(editingId = null)
        copy(panel = Panel.Editor, draft = new, original = new, receipt = null, receiptOrigin = null,
            saved = false, saveFailed = false, createMore = false)
    }
    fun deleteReceipt() {
        val current = mutable.value
        val id = current.receipt?.id ?: return
        val ledger = current.ledger ?: return
        if (current.panel != Panel.Delete || current.saving) return
        val ticket = generation
        mutable.value = current.copy(saving = true)
        viewModelScope.launch {
            val next = withContext(Dispatchers.Default) { runCatching { ledger.trash(id) }.getOrNull() }
            if (generation != ticket || mutable.value.receipt?.id != id) return@launch
            mutable.value = if (next == null) current.copy(saveFailed = true) else current.copy(
                ledger = next, undoLedger = ledger, panel = null, receipt = null, receiptOrigin = null,
                tab = Tab.Journal, offset = 0, saved = true, saveFailed = false)
        }
    }
    fun undo() = update {
        val previous = undoLedger ?: return@update this
        if (panel != null) this else copy(ledger = previous, undoLedger = null, saved = false, offset = 0)
    }
    fun save() {
        val current = mutable.value
        val draft = current.draft ?: return
        if (current.panel != Panel.Editor || current.saving) return
        val ledger = current.ledger ?: return
        if (!ledger.accepts(draft)) return
        val ticket = generation
        mutable.value = current.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            val next = withContext(Dispatchers.Default) { runCatching { ledger.simulate(draft) }.getOrNull() }
            if (generation != ticket || mutable.value.draft?.key != draft.key) return@launch
            mutable.value = if (next == null) current.copy(saveFailed = true) else {
                val base = current.copy(ledger = next, undoLedger = ledger, panel = null,
                    draft = null, original = null, receipt = null, receiptOrigin = null, saved = true,
                    tab = Tab.Journal, offset = 0, filter = "", filters = JournalFilter(), saveFailed = false)
                if (current.createMore && draft.editingId == null) {
                    val fresh = next.createMore(draft)
                    base.copy(panel = Panel.Editor, draft = fresh, original = fresh)
                } else base.copy(panel = Panel.Planned.takeIf { draft.isPlanned }, createMore = false)
            }
        }
    }
}
