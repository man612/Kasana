package id.lajur.lab

import id.lajur.mobile.ButtonVariant
import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import id.lajur.mobile.RupiahGrouping
import lajur.motion.Cue
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as DayStyle
import java.util.Locale

internal val garageModalBase = pigment("#141517")
internal val garageSelected = pigment("#393D44")
internal val garageDanger = pigment("#FF6C70")
internal val garageError = pigment("#FF8286")
internal val garageGroup = SoftCorner(35.dp)

@Composable internal fun GarageAction(
    text:String, tag:String, icon:Int?=null, enabled:Boolean=true,
    intent:ActionIntent=ActionIntent.Primary, compact:Boolean=false, click:()->Unit
) {
    val fill by garageColor(when {
        !enabled -> pigment("#292B30")
        intent==ActionIntent.Destructive -> garageDanger
        intent==ActionIntent.Secondary -> pigment("#303237")
        else -> enamel
    })
    val ink by garageColor(when {
        !enabled -> pigment("#A1A5AD")
        intent==ActionIntent.Secondary -> snow
        else -> garageModalBase
    })
    val height = if (compact) LocalLajurUi.current.metrics.fieldHeight else LocalLajurUi.current.metrics.prominentHeight
    val inset = if (compact) LocalLajurUi.current.metrics.compactInset else LocalLajurUi.current.metrics.prominentInset
    val cue = if (enabled && icon == R.drawable.garage_check) Cue.Success else Cue.Icon
    val glyph: (@Composable () -> Unit)? = if (icon == null) null else ({
        GarageIcon(icon, ink, 18, Modifier.garageCue(cue, enabled))
    })
    ActionFace(text, Modifier.fillMaxWidth().testTag(tag), intent, enabled, click, glyph,
        if (compact) ButtonVariant.Compact else ButtonVariant.Prominent) {
        Row(Modifier.fillMaxWidth().heightIn(min = height).testTag(tag)
            .motionClick(enabled, role = Role.Button, onClick = click).background(fill, GarageCapsule)
            .padding(horizontal = inset, vertical = LocalLajurUi.current.metrics.actionVertical),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (glyph != null) {
                glyph()
                Spacer(Modifier.width(LocalLajurUi.current.metrics.iconGap))
            }
            GarageLabel(text,15.5f,Modifier.garageCue(Cue.Status,text),ink,730,spacing=-.02f,lines=3)
        }
    }
}

@Composable internal fun GarageLine(
    label:String,value:String,hint:String,tag:String,big:Boolean=false,focused:Boolean=false,
    issue:String?=null,money:Boolean=false,keyboard:KeyboardType=KeyboardType.Text,
    enabled:Boolean=true,limit:Int=100,last:Boolean=false,onInvalid:((Boolean)->Unit)?=null,change:(String)->Unit
): Unit = LajurSlot(UiPart.TextField) {
    val s=style
    val grouping=remember(s.english){RupiahGrouping(if(s.english)',' else '.')}
    val scale=LocalDensity.current.fontScale
    // Reserve the full amount width from the start, so a longer value never moves the cursor to a new row.
    val stacked=!big && (scale>1.2f || money && LocalConfiguration.current.screenWidthDp < 384*scale)
    val interaction=remember{androidx.compose.foundation.interaction.MutableInteractionSource()}
    val focus by interaction.collectIsFocusedAsState()
    val ink=TextStyle(color=snow,fontFamily=if(money)garageNumbers else garageSans,
        fontSize=if(big)21.sp else 15.sp,textAlign=if(big||stacked)TextAlign.Start else TextAlign.End,
        fontWeight=FontWeight(if(big)650 else 550))
    Column(Modifier.fillMaxWidth()) {
        if(stacked) GarageLabel(label,13f,Modifier.padding(top=12.dp),mist,lines=3)
        Row(Modifier.fillMaxWidth().heightIn(min=if(stacked)LajurSpacing.touchTarget else LocalLajurUi.current.metrics.fieldHeight),verticalAlignment=Alignment.CenterVertically) {
            if(!big&&!stacked)GarageLabel(label,14f,Modifier.weight(.42f).padding(end=8.dp),mist,lines=3)
            // A masked amount must never reach BasicTextField, the IME or its semantics.
            if(money && s.masked) {
                GarageLabel("••••••",14f,Modifier.weight(1f).semantics{contentDescription=label},mist)
            } else LedgerTextInput(value,{ raw ->
                if(money) {
                    val clean=garageDigits(raw,s.english)
                    onInvalid?.invoke(clean==null)
                    if(clean!=null)change(clean)
                } else change(raw.take(limit))
            },Modifier.weight(if(big||stacked)1f else .58f).testTag(tag)
                .semantics { contentDescription=label; if(issue!=null)error(issue) },
                interactionSource=interaction,textStyle=ink,singleLine=true,cursorBrush=SolidColor(snow),enabled=enabled,
                keyboardOptions=KeyboardOptions(keyboardType=if(money)KeyboardType.Number else keyboard,
                    imeAction=if(last)ImeAction.Done else ImeAction.Next),
                visualTransformation=if(money)grouping else VisualTransformation.None,
                decorationBox={inner->
                    Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=if(big||stacked)Arrangement.Start else Arrangement.End) {
                        if(money&&value.isNotEmpty())GarageLabel("Rp ",14f,color=mist)
                        Box(Modifier.weight(1f,!money||value.isEmpty()),if(big||stacked)Alignment.CenterStart else Alignment.CenterEnd) {
                            if(value.isEmpty())GarageLabel(hint,if(big)20f else 14f,color=mist.copy(.9f),weight=if(big)650 else 500,lines=2)
                            inner()
                        }
                    }
                })
        }
        Box(Modifier.fillMaxWidth().height(1.dp).garageFocus(issue!=null,focused||focus))
        MotionVisibility(issue!=null){
            // A focused field can already be at the bottom edge when validation adds a line.
            val errorAnchor=remember{BringIntoViewRequester()}
            val visible=transition.currentState==androidx.compose.animation.EnterExitState.Visible
            var placed by remember{mutableStateOf(false)}
            LaunchedEffect(focus,visible,placed,issue){
                if(focus && visible && placed && issue!=null)errorAnchor.bringIntoView()
            }
            GarageLabel(issue.orEmpty(),13f,Modifier.bringIntoViewRequester(errorAnchor)
                .onPlaced{placed=true}.padding(vertical=LajurSpacing.related)
                .garageCue(Cue.Reveal,issue),garageError,lines=3)
        }
    }
}

@Composable internal fun GarageMenuRow(label:String,value:String,tag:String,expanded:Boolean,calendar:Boolean=false,open:()->Unit): Unit = LajurSlot(UiPart.Picker) {
    val angle=animateFloatAsState(if(expanded && !calendar)180f else 0f,
        if(LocalReducedMotion.current)snap() else tween(Motion.VehicleReturnDuration,easing=Motion.VehicleEase),label="Menu")
    val stacked=LocalDensity.current.fontScale>1.2f
    Column(Modifier.fillMaxWidth().testTag(tag).disclosureState(expanded,style).motionClick{open()}) {
        if(stacked)GarageLabel(label,13f,Modifier.padding(top=12.dp),mist,lines=3)
        Row(Modifier.fillMaxWidth().heightIn(min=if(stacked)LajurSpacing.touchTarget else LocalLajurUi.current.metrics.fieldHeight),verticalAlignment=Alignment.CenterVertically) {
            if(!stacked)GarageLabel(label,14f,Modifier.weight(.42f).padding(end=8.dp),mist,lines=3)
            Row(Modifier.weight(.58f),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=if(stacked)Arrangement.Start else Arrangement.End){
                GarageLabel(value,15f,Modifier.weight(1f,fill=stacked).garageCue(Cue.Status,value),snow,550,lines=3)
                GarageIcon(if(calendar)R.drawable.garage_calendar_days else R.drawable.garage_chevron_down,mist,17,
                    Modifier.padding(start=8.dp).graphicsLayer{rotationZ=angle.value})
            }
        }
    }
}

@Composable internal fun GarageOption(label:String,tag:String,chosen:Boolean,icon:Int?=null,detail:String?=null,choose:()->Unit): Unit = LajurSlot(UiPart.Selector) {
    val fill by garageColor(if(chosen)garageSelected else Color.Transparent)
    Row(Modifier.fillMaxWidth().heightIn(min=50.dp).garageFace(fill,if(chosen).13f else 0f,SoftCorner(26.dp))
        .testTag(tag).semantics{selected=chosen}.motionClick(role=Role.RadioButton){choose()}
        .padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
        if(icon!=null){GarageIcon(icon,if(chosen)snow else mist,18);Spacer(Modifier.width(LajurSpacing.item))}
        Column(Modifier.weight(1f).padding(end=8.dp)) {
            GarageLabel(label,14f,color=if(chosen)snow else mist,weight=650,lines=3)
            if(detail!=null)GarageLabel(detail,12f,Modifier.padding(top=4.dp),mist,lines=4)
        }
        if(icon==null)GarageCheck(chosen,false)
        else if(chosen)GarageIcon(R.drawable.garage_check_swatch,snow,18,Modifier.garageChange(chosen))
    }
}
@Composable internal fun GarageCheck(checked:Boolean,multiple:Boolean): Unit = LajurSlot(UiPart.Check) {
    val shape=if(multiple)SoftCorner(10.dp) else CircleShape
    val fill by garageColor(if(checked)enamel else pigment("#25262A"))
    val progress=animateFloatAsState(if(checked)1f else 0f,
        if(LocalReducedMotion.current)snap() else Motion.choiceSpec(),label="Check")
    Box(Modifier.size(26.dp).garageFace(fill,.12f,shape).border(.9.dp,snow.copy(.26f),shape),Alignment.Center){
        GarageIcon(R.drawable.garage_check_swatch,carbon,16,Modifier.graphicsLayer{
            val p=progress.value.coerceAtLeast(0f)
            alpha=p.coerceAtMost(1f);scaleX=p;scaleY=p
        })
    }
}

@Composable internal fun GarageCalendar(
    date:LocalDate, through:LocalDate, tag:String, pick:(LocalDate)->Unit
): Unit = LajurSlot(UiPart.Calendar) {
    val s=style
    val first=LocalDate.of(1900,1,1)
    val locale=if(s.english)Locale.US else Locale.forLanguageTag("id-ID")
    var month by remember(date){mutableStateOf(YearMonth.from(date))}
    var typed by remember(date){mutableStateOf(date.toString())}
    val valid=runCatching{LocalDate.parse(typed)}.getOrNull()?.takeIf{it in first..through}
    val offset=month.atDay(1).dayOfWeek.value-1
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        GarageRound(R.drawable.garage_arrow_left,s("Bulan sebelumnya","Previous month"),
            Modifier.testTag("$tag-prev"),enabled=month>YearMonth.from(first)){month=month.minusMonths(1)}
        Box(Modifier.weight(1f),Alignment.Center){
            GarageLabel(s.month(month),17f,Modifier.garageCue(Cue.Status,month),weight=730,lines=2)
        }
        GarageRound(R.drawable.garage_arrow_right,s("Bulan berikutnya","Next month"),
            Modifier.testTag("$tag-next"),enabled=month<YearMonth.from(through)){month=month.plusMonths(1)}
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Keep the entire week in view, including 320 dp and large text.
        val span=maxWidth
        val weekday=minOf(11f,span.value/7f/2.2f/LocalDensity.current.fontScale)
        Box {
            Column(Modifier.width(span).selectableGroup().garageCue(Cue.Page,month)) {
                Row {
                    for(day in java.time.DayOfWeek.entries)Box(Modifier.weight(1f).heightIn(min=34.dp),Alignment.Center) {
                        GarageLabel(day.getDisplayName(DayStyle.SHORT,locale),weekday,color=mist)
                    }
                }
                repeat((offset+month.lengthOfMonth()+6)/7){week->
                    Row {
                        repeat(7){col->
                            val day=week*7+col-offset+1
                            val cell=Modifier.weight(1f).heightIn(min=LajurSpacing.touchTarget)
                            if(day !in 1..month.lengthOfMonth()) Spacer(cell)
                            else {
                                val value=month.atDay(day)
                                val active=date==value
                                Box(cell.testTag("$tag-$value").semantics{
                                    selected=active
                                    contentDescription=s.vehicleDate(value)
                                }.motionClick(value<=through,Role.RadioButton){pick(value)},Alignment.Center){
                                    Box(Modifier.size(38.dp).background(if(active)enamel else Color.Transparent,CircleShape),Alignment.Center){
                                        GarageLabel("$day",14f,color=when{active->carbon;value>through->mist.copy(.45f);else->snow},numeric=true,weight=600)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    GarageLine(s("Ketik tanggal","Enter date"),typed,"YYYY-MM-DD","$tag-input",limit=10,last=true,
        issue=if(valid==null)s("Pilih tanggal antara 1900 dan ","Choose a date between 1900 and ")+s.vehicleDate(through) else null){
        typed=it
    }
    Spacer(Modifier.height(LajurSpacing.control))
    GarageAction(s("Gunakan tanggal","Use date"),"$tag-apply",enabled=valid!=null){valid?.let(pick)}
}

@Composable internal fun GarageSearch(value:String,hint:String,tag:String,change:(String)->Unit): Unit = LajurSlot(UiPart.Search) {
    val s=style
    Row(Modifier.fillMaxWidth().heightIn(min=LocalLajurUi.current.metrics.prominentHeight).background(pigment("#212124"),SoftCorner(23.dp))
        .padding(start=16.dp,end=6.dp),verticalAlignment=Alignment.CenterVertically) {
        GarageIcon(R.drawable.garage_search,mist)
        LedgerTextInput(value,change,Modifier.weight(1f).padding(horizontal=LajurSpacing.control).garageFocus().testTag(tag)
            .semantics{contentDescription=hint},singleLine=true,textStyle=TextStyle(color=snow,fontSize=15.sp,fontFamily=garageSans),
            cursorBrush=SolidColor(snow),decorationBox={field->
                Box(Modifier.heightIn(min=LajurSpacing.touchTarget),Alignment.CenterStart){
                    if(value.isEmpty())GarageLabel(hint,14f,color=mist,lines=2)
                    field()
                }
            })
        if(value.isNotEmpty())GarageRound(R.drawable.garage_x,s("Hapus pencarian","Clear search"),diameter=29){change("")}
    }
}

/** Progress is the fraction of catalog entries already verified, never a timer. */
@Composable internal fun GarageProgress(fraction:Float): Unit = LajurSlot(UiPart.Feedback) {
    val actual=fraction.coerceIn(0f,1f)
    val shown=animateFloatAsState(actual,if(LocalReducedMotion.current)snap() else Motion.progressSpring(),label="Catalog")
    Box(Modifier.fillMaxWidth().height(4.dp).progressSemantics(actual).clip(GarageCapsule)
        .background(garageSelected)){
        Box(Modifier.fillMaxSize().graphicsLayer{
            transformOrigin=TransformOrigin(0f,.5f)
            scaleX=shown.value.coerceIn(0f,1f)
        }.background(enamel))
    }
}

@Composable internal fun GaragePhotoLoading(): Unit = LajurSlot(UiPart.Photo) {
    val s=style
    Box(Modifier.size(54.dp).background(graphite,CircleShape).progressSemantics()
        .semantics{contentDescription=s("Memuat foto","Loading photo")},Alignment.Center){
        Box(Modifier.size(30.dp,20.dp).background(garageSelected,SoftCorner(8.dp)))
    }
}

internal val garageFormBase=pigment("#090B0E")

@Composable internal fun GarageHairline(): Unit = LajurSlot(UiPart.Rule) {
    Box(Modifier.fillMaxWidth().height(.65.dp).background(enamel.copy(.09f)))
}

@Composable internal fun GarageFormCard(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit) =
    LocalLajurUi.current.Card(UiPart.FormCard, modifier, content) {
    Column(modifier.fillMaxWidth().background(garageModalBase,SoftCorner(24.dp))
        .padding(horizontal=16.dp,vertical=4.dp),content=content)
}

@Composable internal fun GarageFormHeader(title:String,handle:Modifier,short:Boolean,close:()->Unit): Unit = LajurSlot(UiPart.Header) {
    val s=style
    Row(handle.fillMaxWidth().padding(vertical=if(short)0.dp else 8.dp),
        verticalAlignment=Alignment.CenterVertically){
        GarageLabel(title,if(short)20f else 26f,Modifier.weight(1f).semantics{heading()},enamel,730,lines=3,spacing=-.04f)
        GarageRound(R.drawable.garage_x,s("Tutup","Close"),Modifier.testTag("close"),diameter=35,click=close)
    }
}
