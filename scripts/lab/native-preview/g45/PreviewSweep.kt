package id.lajur.lab

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

// Temporary test source for an offline LabDebug Preview ONLY. Never ship it.
@Composable
internal fun MainActivity.Sweep() {
    if (!BuildConfig.DEBUG || packageName != "id.lajur.lab.preview") return
    LaunchedEffect(Unit) {
        val flag = java.io.File(cacheDir,"lajur-sweep-start")
        if (!withContext(Dispatchers.IO) { flag.delete() }) return@LaunchedEffect
        val record = java.io.File(cacheDir,"lajur-sweep-times")
        val marks = StringBuilder()
        val initial = withTimeoutOrNull(8000) { model.state.first { it.firstRun || it.ledger != null || it.failed } }
        if (initial?.firstRun != true || model.storage.state.value != DiskStatus.Off) return@LaunchedEffect
        model.exploreSample(includeExamples=false)
        val demo = withTimeoutOrNull(12000) { model.state.first { it.ledger != null } } ?: return@LaunchedEffect
        if (demo.startedEmpty || demo.ledger?.entries?.size != 572 || demo.ledger?.accounts?.size != 6) return@LaunchedEffect
        delay(2600)
        fun checkActive() {
            if (model.storage.state.value != DiskStatus.Off || !hasWindowFocus() || model.state.value.startedEmpty ||
                model.state.value.walletHidden || model.isolatedAccess.value != null || model.directorySession.value != null)
                throw CancellationException("Preview session ended")
        }
        suspend fun step(label:String,ms:Long=970,action:()->Unit) {
            checkActive()
            val begin = System.nanoTime()
            action()
            delay(ms)
            checkActive()
            marks.appendLine("$label,$begin,${System.nanoTime()},${model.state.value.tab},${model.state.value.panel}")
        }
        suspend fun close(label:String) {
            step("close-$label",630) { model.update { demo } }
        }
        try {
            repeat(3) { round ->
                for (tab in listOf(Tab.Accounts,Tab.Journal,Tab.Analysis,Tab.Dashboard)) {
                    step("tab-$round-$tab") { model.update { copy(tab=tab,saved=false) } }
                }
            }
            suspend fun directory() { model.update { copy(panel=Panel.Directory) } }
            step("panel-Directory") { model.update { copy(panel=Panel.Directory) } }
            close("Directory")
            for (route in FeatureRoute.entries) {
                val label="feature-$route"
                directory()
                delay(820)
                step(label) { model.update { openFeature(route) } }
                close(label)
            }
            for (report in ReportKind.entries) {
                val label="report-$report"
                directory()
                delay(820)
                step(label) { model.update { copy(panel=Panel.Report,report=report) } }
                close(label)
            }
            for (p in listOf(Panel.Period,Panel.WidgetLayout,Panel.AccountCreate,Panel.AccountSort,
                    Panel.Trend,Panel.Lab,Panel.Trial,Panel.RouteCheck)) {
                step("panel-$p") { model.update { copy(panel=p,widgetDraft=if(p==Panel.WidgetLayout)widgets else null) } }
                close("panel-$p")
            }
            step("panel-Editor") { model.openEditor() }
            close("panel-Editor")
            marks.appendLine("done")
        } finally {
            withContext(NonCancellable+Dispatchers.IO) { record.writeText(marks.toString()) }
        }
    }
}
