package id.lajur.lab

import java.io.File

// Synthetic tests only. Record stable enum names once per test, never field values.
// A pre-draw is evidence of visiting a screen, not approval of its appearance.
internal fun MainActivity.recordPanelVisits(test: String) {
    val target = System.getenv("LAJUR_AUDIT_DIR") ?: return
    val file = File(target,"visits.tsv")
    val seen = mutableSetOf<Panel>()
    window.decorView.viewTreeObserver.addOnPreDrawListener {
        val panel = model.state.value.panel
        if (panel != null && seen.add(panel)) file.appendText("${panel.name}\t$test\n")
        true
    }
}
