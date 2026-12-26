package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File

// Synthetic tests only. Record stable enum names once per test, never field values.
// A pre-draw is evidence of visiting a screen, not approval of its appearance.
internal fun MainActivity.recordPanelVisits(test: String) {
    val target = System.getenv("LAJUR_AUDIT_DIR") ?: return
    val file = File(target,"visits.tsv")
    val seen = mutableSetOf<Panel>()
    // Optional host-only contact sheets. Never change the canonical render set.
    // Prefer later frames in the same visit, retaining a sample even for a short visit.
    val views = if (application is RenderBookApplication && System.getenv("LAJUR_PANEL_VIEWS") == "1" &&
        System.getenv("LAJUR_PANEL_AUDIT") == "1") File(target, "panel-views").apply { mkdirs() } else null
    val root = window.decorView
    var last: Panel? = null
    var frame = 0
    root.viewTreeObserver.addOnPreDrawListener {
        val panel = model.state.value.panel
        if (panel != null && seen.add(panel)) file.appendText("${panel.name}\t$test\n")
        if (views != null) {
            if (panel != last) { last = panel; frame = 0 }
            frame++
            if (panel != null && (frame == 1 || frame == 5 || frame == 24) && root.width > 0 && root.height > 0) {
                val image = File(views, "${panel.name}.png")
                val score = File(views, "${panel.name}.tsv")
                if (!score.exists() || score.readText().substringBefore('\t').toInt() < frame) {
                    val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                    try {
                        root.draw(Canvas(bitmap))
                        image.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                        score.writeText("$frame\t$test\n")
                    } finally { bitmap.recycle() }
                }
            }
        }
        true
    }
}
