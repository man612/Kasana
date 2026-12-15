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
internal enum class Panel { Directory, Trend, Bills, Receipt, Editor, Source, Destination, Category, Payment, Discard, Lab, Trial }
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
    val saveFailed: Boolean = false, val saved: Boolean = false
) {
    fun back(): Session = when {
        saving -> this
        panel == Panel.Editor && draft != original -> copy(panel = Panel.Discard)
        panel == Panel.Editor -> copy(panel = null, draft = null, original = null)
        draft != null -> copy(panel = Panel.Editor)
        panel != null -> copy(panel = null, receipt = null)
        tab != Tab.Dashboard -> copy(tab = Tab.Dashboard)
        else -> this
    }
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
        copy(panel = Panel.Editor, draft = new, original = new, saved = false, saveFailed = false)
    }
    fun save() {
        val current = mutable.value
        val draft = current.draft ?: return
        if (current.panel != Panel.Editor || !draft.valid || current.saving) return
        val ledger = current.ledger ?: return
        val ticket = generation
        mutable.value = current.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            val next = withContext(Dispatchers.Default) { runCatching { ledger.simulate(draft) }.getOrNull() }
            if (generation != ticket || mutable.value.draft?.key != draft.key) return@launch
            mutable.value = if (next == null) current.copy(saveFailed = true) else
                current.copy(ledger = next, panel = null, draft = null, original = null, saved = true,
                    tab = Tab.Journal, offset = 0, filter = "", saveFailed = false)
        }
    }
}
