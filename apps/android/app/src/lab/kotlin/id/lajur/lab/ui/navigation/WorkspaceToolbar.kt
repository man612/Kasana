package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
internal fun WorkspaceToolbar(tab: Tab, state: WorkspaceState, model: LabModel, period: @Composable () -> Unit,
    activity:Boolean, toggleActivity:()->Unit): Unit = LajurSlot(UiPart.Toolbar) {
    val s = style
    val page = changePhase(activity)
    val monthly = state.filters.monthOnly
    val dated = tab == Tab.Dashboard || tab == Tab.Analysis || (tab == Tab.Journal && monthly)
    val hasTool = when (tab) {
        Tab.Dashboard -> true
        Tab.Analysis -> false
        else -> true
    }
    val title = when (tab) {
        Tab.Dashboard -> "Lajur."
        Tab.Journal -> if(activity) s("Aktivitas","Activity") else s("Jurnal","Journal")
        else -> s.tab(tab)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("toolbar").padding(vertical = LajurSpacing.caption)) {
        val scale = LocalDensity.current.fontScale
        val reserve = when (tab) {
            Tab.Dashboard -> 122
            Tab.Analysis -> 152
            else -> if (s.english) 231 else 214
        }
        // Reserve two full arrow targets plus the month label before allocating a title.
        val compactHome = (tab==Tab.Dashboard && scale<=1.35f && maxWidth<(192+reserve*scale).dp) ||
            (tab==Tab.Journal && monthly && scale<=1.25f && maxWidth>=310.dp && maxWidth<(192+reserve*scale).dp)
        val wrap = dated && !compactHome && maxWidth < ((if (hasTool) 192 else 144) + reserve * scale).dp
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (compactHome) {
                    period()
                    Spacer(Modifier.weight(1f))
                } else {
                    Label(title,28,true,modifier=Modifier.weight(1f).reform(page,1,if(activity) 1f else -1f).semantics { heading() })
                    if (dated && !wrap) period()
                }
                if (tab==Tab.Accounts) WalletVisibility(state.walletHidden) {
                    model.update { copy(walletHidden=!walletHidden) }
                }
                if (tab==Tab.Journal) ToolbarAction(
                    if(activity) s("Daftar transaksi","Transaction list") else s("Peta aktivitas","Activity map"),
                    if(activity) LajurGlyph.List else LajurGlyph.Activity,Modifier.reform(page,2).testTag("journal-map"),toggleActivity)
                if (hasTool) when (tab) {
                    Tab.Dashboard -> WidgetAction(model)
                    Tab.Accounts -> ToolbarAction(s("Tambah akun", "Add account"), LajurGlyph.Plus) {
                        model.update { copy(panel = Panel.AccountCreate, saveFailed = false) }
                    }
                    Tab.Journal -> ToolbarAction(if (monthly) s("Semua tanggal", "All dates") else s("Pilih bulan", "Pick month"),
                        if (monthly && !activity) LajurGlyph.List else LajurGlyph.Calendar) {
                        model.update { if (filters.monthOnly) copy(filters = filters.copy(monthOnly = false))
                            else copy(panel = Panel.Period) }
                    }
                    else -> Unit
                }
                ToolbarAction(s("Menu", "Menu"), null, Modifier.testTag("directory")) {
                    model.update { copy(panel = Panel.Directory) }
                }
            }
            if (wrap) Box(Modifier.fillMaxWidth().padding(top=4.dp)) { period() }
        }
    }
}

@Composable
private fun WidgetAction(model: LabModel) {
    ToolbarAction(style("Atur widget", "Customize widgets"), LajurGlyph.Sliders, Modifier.testTag("balance-config")) {
        model.update { copy(panel = Panel.WidgetLayout, widgetDraft = widgets) }
    }
}

@Composable
private fun ToolbarAction(label: String, glyph: LajurGlyph?, modifier: Modifier = Modifier, action: () -> Unit) {
    val s = style
    LajurIconButton(label, action, modifier, toolbar = true, beat = if (glyph == null) 4 else 2) {
        if (glyph != null) LajurIcon(glyph, s.text)
        else Canvas(Modifier.size(20.dp)) {
            val side = size.width * .37f
            val step = size.width * .55f
            for (i in 0..3) drawRoundRect(s.text,
                topLeft = Offset(size.width * .04f + (i % 2) * step, size.height * .04f + (i / 2) * step),
                size = Size(side, side), cornerRadius = CornerRadius(1.8.dp.toPx()),
                style = Stroke(1.6.dp.toPx()))
        }
    }
}

@Composable
internal fun PeriodRail(month: MonthView, offset: Int, last: Int, open: () -> Unit, change: (Int) -> Unit) {
    val s = style
    val canGoBack = offset < last
    val canGoForward = offset > 0
    BookPeriodRail(month.month, s.month(month.month), "period-picker",
        s("Bulan sebelumnya", "Previous month"), s("Bulan berikutnya", "Next month"),
        canGoBack, canGoForward, open, { change(offset + 1) }, { change(offset - 1) }, toolbar = true)
}

// Navigation and motion are shared. Each surface decides its own calendar,
// eligibility, and whether the period opens a picker or an inline editor.
@Composable
internal fun BookPeriodRail(identity: Any, title: String, tag: String,
    backLabel: String, nextLabel: String, canBack: Boolean, canNext: Boolean,
    open: () -> Unit, previous: () -> Unit, next: () -> Unit, wide: Boolean = false,
    toolbar: Boolean = false): Unit = LajurSlot(UiPart.Period) {
    // Each hit target owns its press. The shared face follows the strongest active contact.
    val reduced=LocalReducedMotion.current
    val contacts=if(toolbar && !reduced) remember { List(3){ androidx.compose.animation.core.Animatable(0f) } } else null
    val light=contacts?.let { states -> remember(states){derivedStateOf{states.maxOf{it.value}}} }
    @Composable fun Step(back: Boolean, enabled: Boolean, click: () -> Unit) {
        PeriodStep(!back, if(back) backLabel else nextLabel,
            Modifier.testTag(tag + if (back) "-back" else "-next"), enabled, grouped=toolbar, pressure=contacts?.get(if(back)0 else 2), onClick=click)
    }
    Box {
        // One polished surface for the entire rail. The three hit regions stay independent.
        if (toolbar) Spacer(Modifier.matchParentSize()
            .padding(vertical = (LajurSpacing.touchTarget - LajurSpacing.iconFace) / 2)
            .toolbarGlass(light))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Step(true, canBack, previous)
            // Measure both step targets before the month at large font scales.
            val center = Modifier.weight(1f, fill = wide)
            Box(center.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .then(if(contacts==null) Modifier.motionClick(onClick=open) else Modifier.motionIconClick(contacts[1],true,open)).testTag(tag), contentAlignment = Alignment.Center) {
                val reveal = changePhase(identity, Motion.ChoiceDuration)
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                    val roomy = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 390 &&
                        LocalDensity.current.fontScale <= 1f
                    if (roomy && !wide) LajurIcon(LajurGlyph.Calendar, style.blue, Modifier.size(15.dp))
                    Label(title, 13, true, modifier = if(reveal==null) Modifier else Modifier.graphicsLayer {
                        val p = reveal.value
                        translationY = (1f - p) * 4.dp.toPx()
                        alpha = .68f + .32f * p
                    })
                }
            }
            Step(false, canNext, next)
        }
    }
}
