package id.lajur.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class ButtonIntent { Primary, Secondary, Destructive }
enum class ButtonVariant { Standard, Compact, Prominent, Bare }
enum class FormVariant { Sheet, Vehicle }

/** Visual roles. Business objects, routes and Android resources stay outside the kit. */
enum class UiPart {
    Page, Workspace, Overlay, Navigation, Toolbar, Period, Sheet, Dialog, Header,
    Card, FormCard, Section, Row, Rule, Label, ValuePair, Icon, IconButton,
    TextField, Notes, AmountField, Search, Selector, Tabs, Check, Switch, Slider,
    Picker, Filter, Form, Footer, Editor, Empty, Feedback, Catalog,
    Reveal, Visibility, Money, Identity, Account, Transaction, Day, Activity,
    Balance, Recent, Due, Layers, Wallet, Privacy, Ratio, Trend, Flow, Meter, Artwork,
    Vehicle, VehicleDetail, VehicleKind, Calendar, Photo
}

/** Shared by Compose layouts, measures and draw code on every target. */
object UiSpacing {
    // Only content rhythm changes here. Never scale hit targets, canvas geometry,
    // data-dependent offsets, system insets or font sizes along with layout gaps.
    private const val rhythm = 1f
    fun space(steps: Int): Dp = (steps * rhythm).dp

    val caption = space(4)
    val compact = space(6)
    val related = space(8)
    val control = space(10)
    val item = space(12)
    val content = space(14)
    val inset = space(16)
    val section = space(24)
    val cardRadius = 24.dp
    val fieldRadius = 16.dp
    val buttonRadius = 18.dp
    val iconFace = 42.dp
    val rowHeight = 64.dp
    val touchTarget = 48.dp
    val groupRadius = 22.dp
    val transactionIndent = 52.dp
}

/** Physical metrics only. Do not scale text, safe areas or hit targets with an arbitrary multiplier. */
@Immutable
data class UiMetrics(
    val fieldPadding: Dp = UiSpacing.content,
    val fieldIconGap: Dp = UiSpacing.control,
    val captionGap: Dp = UiSpacing.compact,
    val actionVertical: Dp = UiSpacing.control,
    val compactInset: Dp = UiSpacing.control,
    val prominentInset: Dp = UiSpacing.space(18),
    val iconGap: Dp = UiSpacing.space(9),
    val fieldHeight: Dp = 52.dp,
    val prominentHeight: Dp = 56.dp
)

/** The Android host applies durationScale once via its frame clock, including springs. */
@Immutable
data class UiMotion(
    val durationScale: Float = 1f,
    val digitEntryMs: Int = 270,
    val digitUpdateMs: Int = 415,
    val compactPress: Float = .046f,
    val widePress: Float = .022f,
    val edgeResponse: Boolean = true,
    val vehicleEffects: Boolean = true
) {
    fun durationForDigitEntry(editing: Boolean): Int = if (editing) digitEntryMs else digitUpdateMs

    init {
        require(durationScale.isFinite() && durationScale >= 0f)
        require(digitEntryMs > 0 && digitUpdateMs > 0)
        require(compactPress in 0f..1f && widePress in 0f..1f)
    }
}

/**
 * An adapter can be supplied for the whole app or scoped to just one preview.
 * Keep slot identity, accessibility and a single live copy of editable or private content.
 * The built-in renderer adds no layout node, gesture, padding or animation.
 */
@Stable
open class LajurUi(
    val metrics: UiMetrics = UiMetrics(),
    val motion: UiMotion = UiMotion(),
    val allowBackdrop: Boolean = true
) {
    @Composable
    open fun Content(part: UiPart, content: @Composable () -> Unit) = content()

    open fun typography(part: UiPart, original: TextStyle): TextStyle = original

    @Composable
    open fun Action(
        title: String, modifier: Modifier, intent: ButtonIntent, variant: ButtonVariant,
        enabled: Boolean, onClick: () -> Unit, icon: (@Composable () -> Unit)?,
        original: @Composable () -> Unit
    ) = original()

    @Composable
    open fun Card(
        part: UiPart, modifier: Modifier, content: @Composable ColumnScope.() -> Unit,
        original: @Composable () -> Unit
    ) = Content(part, original)

    @Composable
    open fun Segments(
        labels: List<String>, active: Int, tag: (Int) -> String, enabled: (Int) -> Boolean,
        select: (Int) -> Unit, original: @Composable () -> Unit
    ) = Content(UiPart.Tabs, original)

    // The body owns scroll and keyboard handling. Keep these slots in the same ColumnScope.
    @Composable
    open fun Form(
        variant: FormVariant, modifier: Modifier, gap: Dp,
        header: @Composable ColumnScope.() -> Unit = {},
        body: @Composable ColumnScope.() -> Unit,
        footer: @Composable ColumnScope.() -> Unit
    ) {
        Content(UiPart.Form) {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
                header()
                body()
                footer()
            }
        }
    }
}

// Replace this one default, or provide a scoped instance above LabApp / BalanceTrial.
private val defaultUi = LajurUi()
val LocalLajurUi = staticCompositionLocalOf { defaultUi }

@Composable
fun LajurSlot(part: UiPart, content: @Composable () -> Unit) =
    LocalLajurUi.current.Content(part, content)
