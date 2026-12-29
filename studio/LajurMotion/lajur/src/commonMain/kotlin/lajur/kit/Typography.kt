package lajur.kit

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.*

private enum class DigitMotion { Pop, Reel, Quiet }

@Composable private fun Digits(
    value:Long, mode:DigitMotion, modifier:Modifier, style:TextStyle, prefix:String, hidden:Boolean
) {
    val s=motion
    if(hidden || s.reduced) {
        LajurNumber(value,style,modifier,prefix,hidden)
        return
    }
    val display=groupedNumber(value)
    val title=prefix+display
    val history=remember { mutableLongStateOf(value) }
    val sign=remember(value) { if(value>=history.longValue) 1 else -1 }
    val structure=display.length to (value<0)
    val entrance=remember(structure) {
        val prior=history.longValue
        Animatable(if(groupedNumber(prior).length!=display.length || (prior<0)!=(value<0)) .91f else 1f)
    }
    LaunchedEffect(entrance,s) { if(entrance.value!=1f) entrance.animateTo(1f,s.settle()) }
    SideEffect { history.longValue=value }
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription=title }) {
        val measured=rememberTextMeasurer().measure(title,style,softWrap=false)
        if(measured.size.width+display.length>constraints.maxWidth) {
            BasicText(title,style=style,maxLines=1,overflow=TextOverflow.Ellipsis)
        } else Row(Modifier.graphicsLayer { scaleX=entrance.value; scaleY=scaleX },verticalAlignment=Alignment.CenterVertically) {
            if(prefix.isNotEmpty()) BasicText(prefix,style=style,softWrap=false)
            display.forEachIndexed { index,digit ->
                val place=display.lastIndex-index
                key(structure,place) {
                    val stagger=if(mode==DigitMotion.Quiet) 0 else (min(place,8)*18/s.tempo).roundToInt()
                    if(mode==DigitMotion.Reel && digit.isDigit()) {
                        val wheel=remember { Animatable(digit.digitToInt().toFloat()) }
                        LaunchedEffect(digit,s) {
                            val start=wheel.value
                            val dist=((digit.digitToInt()-start)*sign%10+10)%10
                            if(dist>.001f) {
                                wheel.animateTo(start+(dist+10)*sign,tween(s.ms(Tempo.Emphasis),stagger,s.ease))
                                wheel.snapTo(digit.digitToInt().toFloat())
                            }
                        }
                        val base=floor(wheel.value).toInt()
                        Box(Modifier.clipToBounds()) {
                            for(i in 0..1) BasicText((((base+i)%10+10)%10).toString(),
                                Modifier.graphicsLayer { translationY=size.height*(base+i-wheel.value) },
                                style=style,softWrap=false)
                        }
                    } else {
                        AnimatedContent(digit,transitionSpec={
                            val enter=if(mode==DigitMotion.Pop)
                                slideInVertically(tween(s.ms(Tempo.Layout),stagger,s.ease)){sign*it}+
                                    scaleIn(s.settle(),initialScale=.64f)
                            else slideInVertically(s.timed(Tempo.Fast)){sign*it/4}
                            (enter+fadeIn(tween(s.ms(Tempo.Fast),stagger))).togetherWith(
                                fadeOut(tween(s.ms(Tempo.Fast),stagger))+
                                slideOutVertically(tween(s.ms(Tempo.Select),stagger)){-sign*it/2})
                                .using(SizeTransform { _,_->s.timed(Tempo.Select) })
                        },label="Place") { BasicText(it.toString(),style=style,softWrap=false) }
                    }
                }
            }
        }
    }
}

@Composable fun LajurPopNumber(value:Long, modifier:Modifier=Modifier, style:TextStyle=palette.text.copy(color=palette.ink),
    prefix:String="", hidden:Boolean=false) = Digits(value,DigitMotion.Pop,modifier,style,prefix,hidden)

@Composable fun LajurReel(value:Long, modifier:Modifier=Modifier, style:TextStyle=palette.text.copy(color=palette.ink),
    prefix:String="", hidden:Boolean=false) = Digits(value,DigitMotion.Reel,modifier,style,prefix,hidden)

@Composable fun LajurQuietNumber(value:Long, modifier:Modifier=Modifier, style:TextStyle=palette.text.copy(color=palette.ink),
    prefix:String="", hidden:Boolean=false) = Digits(value,DigitMotion.Quiet,modifier,style,prefix,hidden)

@Composable fun LajurStatus(message:String, modifier:Modifier=Modifier) {
    val s=motion
    AnimatedContent(message,modifier.clearAndSetSemantics {
        contentDescription=message; liveRegion=LiveRegionMode.Polite
    },transitionSpec={
        (slideInVertically(s.timed(Tempo.Select)){it/3}+fadeIn(s.timed(Tempo.Fast)))
            .togetherWith(slideOutVertically(s.timed(Tempo.Fast)){-it/3}+fadeOut(s.timed(Tempo.Fast)))
    },label="Status") { Caption(it) }
}

/** Field state clears immediately. The non-interactive outgoing text animates independently. */
@Composable fun LajurClearField(
    value:String, onValueChange:(String)->Unit, label:String, modifier:Modifier=Modifier,
    clearLabel:String="Hapus teks"
) {
    var previous by remember { mutableStateOf("") }
    val s=motion
    val p=remember { Animatable(1f) }
    LaunchedEffect(previous,value) {
        if(previous.isNotEmpty() && value.isEmpty()) {
            p.snapTo(0f)
            p.animateTo(1f,s.timed(Tempo.Emphasis))
            previous=""
        }
    }
    Row(modifier.background(palette.surface,palette.shape).padding(start=14.dp),
        verticalAlignment=Alignment.CenterVertically) {
        BasicTextField(value,{previous="";onValueChange(it)},Modifier.weight(1f)
            .semantics { contentDescription=label }.padding(vertical=14.dp),singleLine=true,
            textStyle=palette.text.copy(color=palette.ink),cursorBrush=SolidColor(palette.accent),
            decorationBox={ field ->
                Box {
                    if(value.isEmpty()) {
                        if(previous.isEmpty()) Caption(label,color=palette.hint)
                        else Row(Modifier.clearAndSetSemantics {}.clipToBounds()) {
                            val words=previous.take(160).split(' ')
                            words.forEachIndexed { i,word ->
                                Caption("$word ",Modifier.graphicsLayer {
                                    val exit=(p.value*2-i.toFloat()/words.size).coerceIn(0f,1f)
                                    alpha=1-exit; translationY=-size.height*exit
                                },lines=1)
                            }
                        }
                    }
                    field()
                }
            })
        Box(Modifier.size(48.dp).lajurClick(value.isNotEmpty(),clearLabel) {
            previous=value
            onValueChange("")
        },contentAlignment=Alignment.Center) { Caption("×",color=palette.hint,size=23) }
    }
}

@Composable fun LajurReveal(lines:List<String>, visible:Boolean, modifier:Modifier=Modifier,
    line:@Composable (String)->Unit={Caption(it)}) {
    val s=motion
    Column(modifier,verticalArrangement=Arrangement.spacedBy(5.dp)) {
        lines.forEachIndexed { i,text ->
            val wait=if(s.reduced)0 else (min(i,12)*40/s.tempo).roundToInt()
            AnimatedVisibility(visible,enter=fadeIn(tween(s.ms(Tempo.Layout),wait))+
                slideInVertically(tween(s.ms(Tempo.Morph),wait,s.ease)){it/2},
                exit=fadeOut(s.timed(Tempo.Fast))+shrinkVertically(s.timed(Tempo.Layout))) { line(text) }
        }
    }
}

@Composable internal fun wave(running:Boolean, duration:Int=1200):Float {
    val s=motion
    if(!running || s.reduced) return 0f
    val f=rememberInfiniteTransition(label="Pulse").animateFloat(0f,1f,
        infiniteRepeatable(tween((duration/s.tempo).roundToInt(),easing=LinearEasing)),label="Phase")
    return f.value
}

@Composable fun LajurShimmer(text:String, active:Boolean, modifier:Modifier=Modifier) {
    val x=wave(active,1550)
    val c=palette
    var width by remember { mutableIntStateOf(0) }
    val left=(x*1.8f-.4f)*width
    val style=if(active && !motion.reduced && width>0) c.text.copy(brush=Brush.linearGradient(
        listOf(c.hint,c.accent,c.hint),Offset(left-width*.3f,0f),Offset(left+width*.3f,0f)))
        else c.text.copy(color=c.ink)
    BasicText(text,modifier,style=style,onTextLayout={width=it.size.width})
}

@Composable fun LajurThinking(step:String, running:Boolean, modifier:Modifier=Modifier) {
    val t=wave(running)
    val s=motion
    val c=palette
    Column(modifier, horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Crossfade(step,animationSpec=s.timed(Tempo.Select),label="Processing") { LajurShimmer(it,running) }
        if(running) Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            repeat(3) { i -> Box(Modifier.size(6.dp).alpha(.6f+.4f*cos(t*6.28f-i)).background(c.accent,CircleShape)) }
        }
    }
}

@Composable fun LajurSteps(steps:List<String>, active:Int, modifier:Modifier=Modifier) {
    if(steps.isEmpty()) return
    val i=active.coerceIn(steps.indices)
    val s=motion
    AnimatedContent(i,modifier,transitionSpec={
        val dir=if(targetState>initialState) 1 else -1
        (slideInVertically(s.timed(Tempo.Layout)){dir*it/2}+fadeIn(s.timed(Tempo.Select)))
            .togetherWith(slideOutVertically(s.timed(Tempo.Layout)){-dir*it/2}+fadeOut(s.timed(Tempo.Fast)))
    },label="Steps") { at ->
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            steps.getOrNull(at)?.let { Caption("●   $it",color=palette.accent) }
            steps.getOrNull(at+1)?.let { Caption("○   $it",color=palette.hint) }
        }
    }
}

@Composable fun LajurStream(text:String, modifier:Modifier=Modifier, style:TextStyle=palette.text.copy(color=palette.ink)) {
    val s=motion
    val progress=remember { Animatable(0f) }
    var prior by remember { mutableStateOf("") }
    LaunchedEffect(text,s) {
        if(!text.startsWith(prior)) progress.snapTo(0f)
        prior=text
        progress.animateTo(text.length.toFloat(),s.timed(Tempo.Emphasis))
    }
    val reveal=progress.value
    val body=remember(text,reveal) {
        buildAnnotatedString {
            Regex("\\s+|\\S+").findAll(text).forEach { word ->
                val a=((reveal-word.range.first+1)/word.value.length).coerceIn(0f,1f)
                withStyle(SpanStyle(color=style.color.takeOrElse { Color.Black }.copy(alpha=a))) { append(word.value) }
            }
        }
    }
    BasicText(body,modifier,style=style)
}

@Composable fun LajurFloatingField(
    value:String, onValueChange:(String)->Unit, label:String, modifier:Modifier=Modifier,
    maxLength:Int=60, onFocus:(Boolean)->Unit={}
) {
    var focus by remember { mutableStateOf(false) }
    val phase by fraction(focus || value.isNotEmpty())
    val c=palette
    Column(modifier) {
        BasicTextField(value,{if(it.length<=maxLength)onValueChange(it)},
            Modifier.fillMaxWidth().onFocusChanged { focus=it.isFocused; onFocus(focus) }
                .semantics { contentDescription=label }.border(if(focus)2.dp else 1.dp,
                    if(focus)c.accent else c.hint,c.shape).padding(horizontal=14.dp),
            singleLine=true,textStyle=c.text.copy(color=c.ink),cursorBrush=SolidColor(c.accent),
            decorationBox={ field ->
                Box(Modifier.heightIn(min=64.dp),contentAlignment=Alignment.CenterStart) {
                    Caption(label,Modifier.graphicsLayer {
                        transformOrigin=TransformOrigin(0f,.5f)
                        translationY=-14.dp.toPx()*phase
                        scaleX=1-.22f*phase;scaleY=scaleX
                    },if(focus)c.accent else c.hint,lines=1)
                    Box(Modifier.padding(top=17.dp)) { field() }
                }
            })
        Caption("${value.length} / $maxLength",Modifier.padding(6.dp),c.hint,12)
    }
}

/** Decimal digits only. Formatting is confined to the separate readout, preserving IME offsets. */
@Composable fun LajurRupiahField(
    digits:String, onDigitsChange:(String)->Unit, modifier:Modifier=Modifier, hidden:Boolean=false,
    label:String="Nominal rupiah", maxDigits:Int=15, onFocus:(Boolean)->Unit={}
) {
    require(maxDigits in 1..18 && digits.length<=maxDigits && digits.all { it in '0'..'9' })
    val c=palette
    Column(modifier,verticalArrangement=Arrangement.spacedBy(10.dp)) {
        LajurNumber(digits.toLongOrNull() ?: 0,c.text.copy(color=c.ink,fontSize=26.sp),prefix="Rp",hidden=hidden)
        if(!hidden) BasicTextField(digits,{ next ->
            if(next.length<=maxDigits && next.all { it in '0'..'9' }) onDigitsChange(next)
        },Modifier.fillMaxWidth().onFocusChanged {onFocus(it.isFocused)}.background(c.surface,c.shape).semantics { contentDescription=label }
            .padding(16.dp),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
            cursorBrush=SolidColor(c.accent),textStyle=c.text.copy(color=c.ink),
            decorationBox={ f -> Row { Caption("Rp   ",color=c.accent); f() } })
    }
}
