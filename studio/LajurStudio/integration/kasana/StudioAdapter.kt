package id.lajur.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import lajur.studio.*
import lajur.kit.*

/** Install in shared/commonMain alongside the host's LajurUi. No dependency on Lab. */
class StudioAdapter(
    metrics:UiMetrics=UiMetrics(), motion:UiMotion=UiMotion(), allowBackdrop:Boolean=false,
    private val type:(UiPart,TextStyle)->TextStyle={_,style->style},
    private val decorate:@Composable (UiPart,@Composable ()->Unit)->Unit={_,content->content()}
):LajurUi(metrics,motion,allowBackdrop) {
    override fun typography(part:UiPart,original:TextStyle)=type(part,original)
    @Composable override fun Content(part:UiPart,content:@Composable ()->Unit)=decorate(part,content)
    @Composable override fun Action(
        title:String,modifier:Modifier,intent:ButtonIntent,variant:ButtonVariant,
        enabled:Boolean,onClick:()->Unit,icon:(@Composable ()->Unit)?,original:@Composable ()->Unit
    ) {
        if(title.isBlank()) { original();return }
        StudioAction(title,onClick,modifier,enabled,when(intent){
            ButtonIntent.Primary->Emphasis.Primary
            ButtonIntent.Secondary->Emphasis.Secondary
            ButtonIntent.Destructive->Emphasis.Destructive
        },variant==ButtonVariant.Compact,variant==ButtonVariant.Bare,icon)
    }
    @Composable override fun Card(
        part:UiPart,modifier:Modifier,content:@Composable ColumnScope.()->Unit,original:@Composable ()->Unit
    ) {
        if(part==UiPart.Card)Content(part){StudioCard(modifier,content)}
        else Content(part,original) // Vehicle and other specialized surface semantics stay with the host.
    }
    @Composable override fun Segments(
        labels:List<String>,active:Int,tag:(Int)->String,enabled:(Int)->Boolean,
        select:(Int)->Unit,original:@Composable ()->Unit
    ){
        if(active !in labels.indices)original()
        else Content(UiPart.Tabs){StudioSegments(labels,active,select,enabled=enabled,tag=tag)}
    }
    @Composable override fun Form(
        variant:FormVariant,modifier:Modifier,gap:androidx.compose.ui.unit.Dp,
        header:@Composable ColumnScope.()->Unit,body:@Composable ColumnScope.()->Unit,
        footer:@Composable ColumnScope.()->Unit
    )=Content(UiPart.Form){StudioForm(modifier,gap,header,body,footer)}
}

fun LajurUi.studioTokens(base:StudioTheme):StudioTheme = base.copy(
    inset=UiSpacing.inset, gap=UiSpacing.item, touch=UiSpacing.touchTarget, row=UiSpacing.rowHeight,
    radius=UiSpacing.cardRadius, buttonRadius=UiSpacing.buttonRadius, fieldRadius=UiSpacing.fieldRadius,
    compactInset=metrics.compactInset,actionInset=metrics.prominentInset,iconGap=metrics.iconGap,
    actionVertical=metrics.actionVertical,fieldHeight=metrics.fieldHeight,actionHeight=metrics.prominentHeight,
    compactPress=motion.compactPress,widePress=motion.widePress,blurAvailable=base.blurAvailable && allowBackdrop
)

/** Place above LabApp. Android MotionEnvironment owns the clock, never multiply tempo here. */
@Composable fun WithLajurStudio(
    ui:StudioAdapter,theme:StudioTheme,reduced:Boolean,
    profile:MotionStyle=MotionStyle.Smooth,content:@Composable ()->Unit
) {
    val spec=profile.spec
    CompositionLocalProvider(LocalLajurUi provides ui,LocalStudio provides ui.studioTokens(theme)){
        LajurMotion(spec.copy(reduced=reduced || spec.reduced || ui.motion.durationScale==0f),content)
    }
}
