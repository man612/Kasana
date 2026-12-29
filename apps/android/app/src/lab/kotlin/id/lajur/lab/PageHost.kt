package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

internal val LocalPage = staticCompositionLocalOf { false }

// Short-lived, local form signals only. No field values enter navigation or saved state.
internal data class PageHeading(val title: String, val tag: String, val enabled: Boolean)
internal val LocalPageHeading = staticCompositionLocalOf<MutableState<PageHeading?>?> { null }

internal class FormEdits {
    var dirty by mutableStateOf(false)
    var confirming by mutableStateOf(false)

    fun requestExit(): Boolean {
        if (dirty) confirming = true
        return dirty
    }
}
internal val LocalFormEdits = staticCompositionLocalOf<FormEdits?> { null }

// Compare accepted inputs, including non-text choices. Typing and reverting,
// searching for an option or opening the calendar must not create a dirty form.
@Composable
internal fun TrackPageChoices(vararg values: Any?) {
    val edits = LocalFormEdits.current ?: return
    val original = rememberReading("form.initial", edits) { mutableStateOf(values) }.value
    SideEffect { edits.dirty = !original.contentEquals(values) }
}

@Composable
internal fun FormExitHost(policy: PresentationPolicy, session: Session, s: Style, leave: () -> Unit,
    content: @Composable () -> Unit) {
    val focus = LocalFocusManager.current
    val edits = remember(policy.panel, policy.risk) {
        if (policy.risk == ExitRisk.UnsavedForm) FormEdits() else null
    }
    val confirming = edits?.confirming == true
    // Retain the editor, but remove its layout, semantics and input until Cancel.
    val garage=policy.panel in setOf(Panel.VehicleCreate,Panel.VehicleEdit,Panel.VehicleOverride)
    val form = if (!confirming) Modifier else if(garage) Modifier.garageBackdrop().clearAndSetSemantics{} else Modifier.clearAndSetSemantics {}.layout { measurable, constraints ->
        val child = measurable.measure(constraints)
        layout(child.width, child.height) {}
    }
    Box(Modifier.fillMaxSize()) {
        Box(form.fillMaxSize()) {
            CompositionLocalProvider(LocalFormEdits provides edits, content = content)
        }
        BackHandler(confirming) { edits?.confirming = false }
        if (edits != null && confirming) {
            val busy = session.saving || session.documentBusy
            val title = policy.title(session, s)
            LaunchedEffect(edits) { focus.clearFocus(force = true) }
            if(garage)Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding().testTag("discard-review")){
                GarageDecision(Decision.Discard,title,s("Isian yang belum disimpan akan hilang.","Unsaved input will be lost."),
                    "page-discard",{edits.confirming=false},leave,!busy,cancelTag="page-discard-cancel")
            }else Box(Modifier.fillMaxSize().background(s.canvas).windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding().testTag("discard-review"), contentAlignment = Alignment.Center) {
                Column(Modifier.widthIn(max = 380.dp).verticalScroll(rememberScrollState())
                    .padding(LajurSpacing.inset).ledgerCard().padding(LajurSpacing.inset)) {
                    Confirmation(s("Buang perubahan?", "Discard changes?"),
                        s("Isian yang belum disimpan akan hilang.", "Unsaved input will be lost."),
                        s("Lanjut isi", "Keep editing"), s("Buang", "Discard"), "page-discard", !busy, false,
                        { edits.confirming = false }, subject = title, proceed = leave)
                }
            }
        }
    }
}

// A destination replaces the root. No modal drag, backdrop, scale or sheet insets.
// Header and system gestures both reach the innermost active BackHandler first.
@Composable
internal fun PageHost(panel: Panel, title: String, split: Boolean, busy: Boolean,
    up: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val s = style
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val child = remember(panel) { mutableStateOf<PageHeading?>(null) }
    val visibleTitle = child.value?.title ?: title
    val titleChange = changePhase(visibleTitle, Motion.IdentityStepDuration)
    val back = s("Kembali", "Back")
    // Keep the historic automation boundary for action-overlap checks on both hosts.
    Box(Modifier.fillMaxSize().background(s.canvas).testTag("sheet")
        .windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = if (split) 1040.dp else 720.dp).fillMaxSize()
            .testTag("page-" + panel.name).semantics { paneTitle = visibleTitle; isTraversalGroup = true }
            .padding(horizontal = LajurSpacing.inset).padding(bottom = LajurSpacing.related)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(LajurSpacing.touchTarget).testTag(child.value?.tag ?: "close")
                    .semantics { contentDescription = back; role = Role.Button }
                    .motionClick(enabled = !busy && child.value?.enabled != false) {
                        if (dispatcher == null) up() else dispatcher.onBackPressed()
                    }, contentAlignment = Alignment.Center) {
                    Box(Modifier.graphicsLayer { rotationZ = 180f; scaleX = 1.6f; scaleY = 1.6f }) { ChoiceChevron() }
                }
                Label(visibleTitle, 22, true, modifier = Modifier.weight(1f).padding(vertical = LajurSpacing.related)
                    .testTag("sheet-title").reform(titleChange, 0).semantics { heading() })
            }
            CompositionLocalProvider(LocalPageHeading provides child, LocalPage provides true, LocalGlassSource provides null,
                LocalSheetContent provides false) { content() }
        }
    }
}
