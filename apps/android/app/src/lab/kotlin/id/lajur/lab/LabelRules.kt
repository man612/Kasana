package id.lajur.lab

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.*
import org.json.JSONObject

internal val reminderPeriods = mapOf("" to "Saat transaksi disimpan", "daily" to "Harian",
    "weekly" to "Mingguan · Senin", "monthly" to "Bulanan", "quarterly" to "Triwulan", "yearly" to "Tahunan")

internal data class LabelRule(val id: String?, val threshold: Long?, val frequency: String, val day: Int?, val enabled: Boolean) {
    init {
        require(id == null || id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        require(frequency in reminderPeriods && (day == null || day in 1..31))
        require(threshold == null || threshold in 1..999_999_999_999L)
    }
    fun wire() = JSONObject()
        .put("type", if (threshold == null) "existence_check" else "amount_threshold")
        .put("frequency", frequency.takeIf { it.isNotEmpty() } ?: JSONObject.NULL)
        .put("dayOfMonth", day ?: JSONObject.NULL)
        .put("isEnabled", enabled)
        .put("settings", JSONObject().apply { threshold?.let { put("amountThreshold", it) } })
}

// Delivery metadata can advance without changing the user's editable rule.
internal data class RuleActivity(val rule: LabelRule, val triggered: java.time.Instant?)

internal class LabelRules(private val http: BookTransport) {
    private fun path(tag: ServerItem): String {
        require(tag.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        return "/tags/" + tag.id + "/reminders"
    }
    fun list(tag: ServerItem): List<LabelRule> = activity(tag).map { it.rule }

    fun activity(tag: ServerItem): List<RuleActivity> {
        val rows = JSONObject(http.exchange("GET", path(tag), null)).getJSONArray("response")
        return List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            check(row.getString("tagId") == tag.id)
            val settings = row.getJSONObject("settings")
            val threshold = when (row.getString("type")) {
                "amount_threshold" -> settings.exactRupiah("amountThreshold")
                "existence_check" -> null
                else -> throw BookRequestFailure(ServerProblem.Invalid)
            }
            check(settings.length() == if (threshold == null) 0 else 1)
            val rule = LabelRule(row.getString("id"), threshold,
                if (row.isNull("frequency")) "" else row.getString("frequency"),
                if (row.isNull("dayOfMonth")) null else row.getInt("dayOfMonth"), row.getBoolean("isEnabled"))
            RuleActivity(rule, if (row.isNull("lastTriggeredAt")) null else
                java.time.Instant.parse(row.getString("lastTriggeredAt")))
        }.also { check(it.distinctBy { row -> row.rule.id }.size == it.size) }
    }
    fun save(tag: ServerItem, shown: List<LabelRule>, old: LabelRule?, next: LabelRule?) {
        require((old != null || next != null) && (next == null || next.id == old?.id))
        require(old == null || (old.id != null && old in shown))
        if (ServerCatalog(http).detail(ServerDirectory.Tag, tag.id) != tag ||
            list(tag).toSet() != shown.toSet()) throw BookRequestFailure(ServerProblem.Conflict)
        val base = path(tag)
        var acknowledged = false
        try {
            val reply = when {
                old == null -> http.exchange("POST", base, requireNotNull(next).wire())
                next == null -> http.exchange("DELETE", base + "/" + old.id, null)
                else -> http.exchange("PUT", base + "/" + old.id, next.wire())
            }
            acknowledged = true
            val expected = shown.filterNot { it == old }.toMutableSet()
            if (next != null) {
                val id = old?.id ?: JSONObject(reply).getJSONObject("response").getString("id")
                check(expected.none { it.id == id })
                expected.add(next.copy(id = id))
            }
            check(list(tag).toSet() == expected)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (e is BookRequestFailure && (e.problem == ServerProblem.Expired ||
                    (!acknowledged && e.problem != ServerProblem.Unavailable))) throw e
            throw BookRequestFailure(ServerProblem.Unconfirmed)
        }
    }
}

@Composable
internal fun LabelReminders(session: DirectorySession, editor: DirectorySession.DirectoryEditor, tag: ServerItem) {
    var opened by remember(tag) { mutableStateOf(false) }
    val full = Modifier.fillMaxWidth()
    CatalogRow(style("Pengingat tag","Tag reminders"),glyph=LajurGlyph.Bell,
        modifier=full.testTag("rules-open"),mode=RowMode.Disclosure(opened),open={opened=!opened})
    if (!opened) return
    var result by remember(tag) { mutableStateOf<List<RuleActivity>?>(null) }
    var failed by remember(tag) { mutableStateOf(false) }
    LaunchedEffect(tag) {
        try {
            result = withContext(Dispatchers.IO) { session.rules.activity(tag) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is BookRequestFailure && e.problem == ServerProblem.Expired) session.close() else failed = true
        }
    }
    val history = result
    if (history == null) {
        Label(if (failed) "Pengingat tidak tersedia. Tutup dan buka lagi untuk mencoba." else "Memuat pengingat…", 14)
        return
    }
    val rows = remember(history) { history.map { it.rule } }
    var editing by remember(rows) { mutableStateOf(false) }
    var old by remember(rows) { mutableStateOf<LabelRule?>(null) }
    if (!editing) {
        val s = style
        for ((rule, triggered) in history) {
            val amount = rule.threshold?.let { style.money(it) } ?: "Ada transaksi"
            Action(amount + " · " + reminderPeriods[rule.frequency] + if (rule.enabled) " · Aktif" else " · Nonaktif",
                full.testTag("rule-" + rule.id)) { old = rule; editing = true }
            val last = triggered?.atZone(java.time.ZoneId.systemDefault())
            Label(if (last == null) s("Belum ada pemicu tercatat", "No recorded trigger")
                else s("Terakhir dipicu · ", "Last triggered · ") + s.day(last.toLocalDate()) + " " +
                    last.format(java.time.format.DateTimeFormatter.ofPattern("yyyy · HH:mm z")), 13,
                color = s.muted, modifier = Modifier.testTag("rule-last-" + rule.id))
        }
        if (rows.isNotEmpty()) Label(s("Pemicu dicatat oleh server. Pengiriman ke HP belum dikonfirmasi.",
            "The server records triggers. Device delivery is unconfirmed."), 13)
        if (rows.isEmpty()) Label("Belum ada pengingat.", 14)
        Action("Tambah pengingat", full.testTag("rule-add")) { old = null; editing = true }
        return
    }
    var threshold by remember(old) { mutableStateOf(old?.threshold?.toString().orEmpty()) }
    var money by remember(old) { mutableStateOf(old?.threshold != null) }
    var period by remember(old) { mutableStateOf(old?.frequency ?: "monthly") }
    var active by remember(old) { mutableStateOf(old?.enabled ?: false) }
    var day by remember(old) { mutableStateOf(old?.day?.toString().orEmpty()) }
    var deleting by remember(old) { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(deleting){deleting=false}
    if (deleting) {
        Label("Hapus pengingat ini? Label dan transaksi tetap ada.", 15, true)
        IntentAction("Hapus pengingat", full.testTag("rule-confirm"), ActionIntent.Destructive, true) {
            editor.saveRule(tag, rows, old, null)
        }
        Action("Kembali", full.testTag("rule-keep")) { deleting = false }
        return
    }
    ChoiceCheck(style("Gunakan batas nominal","Set an amount threshold"),money,full.testTag("rule-type")){money=!money}
    if (money) Field(threshold, "Batas (Rp)", "rule-threshold", numeric = true) { threshold = it }
    BookChoice("Jadwal", "rule-frequency", reminderPeriods, period) { period = it }
    val scheduled = period in listOf("monthly", "quarterly", "yearly")
    if (scheduled) Field(day, "Tanggal 1–31, bawaan 1", "rule-day", numeric = true) { day = it }
    ChoiceCheck(style("Aktifkan pengingat","Enable reminder"),active,full.testTag("rule-active")){active=!active}
    val valid = (!money || threshold.toLongOrNull()?.let { it in 1..999_999_999_999L } == true) &&
        (!scheduled || day.isEmpty() || day.toIntOrNull()?.let { it in 1..31 } == true)
    val next = if (valid) LabelRule(old?.id, if (money) threshold.toLong() else null, period,
        if (scheduled) day.toIntOrNull() else null, active) else null
    if (!valid) Label("Periksa nominal dan tanggal.", 14, color = style.red)
    Action("Simpan pengingat", full.testTag("rule-save"), true, next != null && next != old) {
        if (next != null) editor.saveRule(tag, rows, old, next)
    }
    if (old != null) Action("Hapus pengingat", full.testTag("rule-delete")) { deleting = true }
    Action("Batal", full.testTag("rule-cancel")) { editing = false }
}
