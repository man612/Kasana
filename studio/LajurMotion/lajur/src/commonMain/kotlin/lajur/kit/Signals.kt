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

@Composable fun LajurBadge(
    count:Int, modifier:Modifier=Modifier, label:String=count.toString(), content:@Composable ()->Unit
) {
    val s=motion
    Box(modifier.padding(12.dp)) {
        content()
        AnimatedVisibility(count>0,Modifier.align(Alignment.TopEnd).offset(9.dp,(-9).dp),
            enter=scaleIn(s.settle())+fadeIn(s.timed(Tempo.Fast)),
            exit=scaleOut(s.timed(Tempo.Fast))+fadeOut(s.timed(Tempo.Fast))) {
            Box(Modifier.sizeIn(minWidth=26.dp,minHeight=26.dp).background(palette.alert,pillShape)
                .clearAndSetSemantics { contentDescription=label }.padding(horizontal=6.dp),contentAlignment=Alignment.Center) {
                Crossfade(count,animationSpec=s.timed(Tempo.Fast),label="Count") {
                    Caption(if(it>99)"99+" else it.toString(),color=palette.onAccent,size=13)
                }
            }
        }
    }
}

@Composable fun LajurSuccess(
    success:Boolean, message:String, modifier:Modifier=Modifier
) {
    val c=palette
    val phase by fraction(success)
    Column(modifier, horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp),contentAlignment=Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val p=phase.coerceIn(0f,1f)
                repeat(8) { i ->
                    val angle=i*PI.toFloat()/4
                    drawCircle(c.accent,3.dp.toPx()*sin(PI.toFloat()*p).coerceAtLeast(0f),
                        center+Offset(cos(angle),sin(angle))*center.x*p)
                }
            }
            Caption(if(success)"✓" else "○",Modifier.scale(.76f+phase*.24f)
                .background(if(success)c.accent else c.surface,CircleShape).padding(14.dp),
                if(success)c.onAccent else c.ink,26)
        }
        LajurFeedback(if(success)Feedback.Success else Feedback.Idle,message,c.text.copy(color=c.ink))
    }
}

@Composable fun LajurValidation(
    errorMessage:String?, modifier:Modifier=Modifier, attempt:Int=0, field:@Composable ()->Unit
) {
    val s=motion
    val x=remember { Animatable(0f) }
    val c=palette
    LaunchedEffect(errorMessage,attempt,s) {
        x.snapTo(0f)
        if(errorMessage!=null && !s.reduced) {
            val ms=s.ms(Tempo.Fast).coerceAtLeast(4)
            x.animateTo(0f,keyframes {
                durationMillis=ms*2
                -5f at ms/3
                5f at ms
                -2f at ms*3/2
            })
        }
    }
    Column(modifier.lajurFlow().semantics { errorMessage?.let { error(it) } }) {
        Box(Modifier.graphicsLayer { translationX=x.value*density }.border(1.dp,
            if(errorMessage==null)c.surface else c.alert,c.shape).padding(14.dp)) { field() }
        if(errorMessage!=null) Caption(errorMessage,Modifier.padding(8.dp)
            .semantics { liveRegion=LiveRegionMode.Polite },c.alert,14,4)
    }
}

@Composable fun LajurToast(
    visible:Boolean, message:String, actionLabel:String, onAction:()->Unit, modifier:Modifier=Modifier
) {
    val s=motion
    AnimatedVisibility(visible,modifier,enter=slideInVertically(s.settle()){it}+fadeIn(s.timed(Tempo.Fast)),
        exit=slideOutVertically(s.timed(Tempo.Select)){it}+fadeOut(s.timed(Tempo.Fast))) {
        Row(Modifier.fillMaxWidth().background(palette.surface,palette.shape).padding(start=14.dp,end=6.dp)
            .semantics { liveRegion=LiveRegionMode.Polite },verticalAlignment=Alignment.CenterVertically) {
            Caption(message,Modifier.weight(1f),lines=3)
            Box(Modifier.heightIn(min=48.dp).lajurClick(enabled=visible,onClick=onAction)
                .padding(horizontal=10.dp),contentAlignment=Alignment.Center) { Caption(actionLabel,color=palette.accent) }
        }
    }
}

@Composable fun LajurHeart(
    selected:Boolean, onChange:(Boolean)->Unit, label:String, modifier:Modifier=Modifier
) {
    val k by fraction(selected)
    val c=palette
    Box(modifier.sizeIn(minWidth=76.dp,minHeight=76.dp).toggleable(selected,role=Role.Checkbox,onValueChange=onChange)
        .semantics { contentDescription=label },contentAlignment=Alignment.Center) {
        Canvas(Modifier.size(72.dp)) {
            val p=k.coerceIn(0f,1f)
            if(p in .01f.. .99f) drawCircle(c.alert.copy(alpha=1-p),center.x*p,style=Stroke(2.dp.toPx()))
        }
        Caption(if(selected)"♥" else "♡",Modifier.scale(1+.3f*sin(PI.toFloat()*k)),if(selected)c.alert else c.ink,36)
    }
}

@Composable fun LajurMatrix(active:Boolean, label:String, modifier:Modifier=Modifier) {
    val t=wave(active,1500)
    val c=palette
    val moving=active && !motion.reduced
    Canvas(modifier.size(182.dp,110.dp).semantics { contentDescription=label }) {
        val dx=size.width/11; val dy=size.height/7
        repeat(11) { i -> repeat(7) { j ->
            val pulse=if(moving) .5f+.5f*cos(t*6.283f-hypot(i-5f,j-3f)*1.24f) else if(active) .75f else .1f
            drawCircle(lerp(c.surface,c.accent,pulse),min(dx,dy)*(.18f+.22f*pulse),Offset(dx*(i+.5f),dy*(j+.5f)))
        } }
    }
}

@Composable fun LajurSpinner(active:Boolean, label:String, modifier:Modifier=Modifier, color:Color=palette.accent) {
    val t=wave(active,1050)
    val track=palette.hint.copy(alpha=.2f)
    Canvas(modifier.size(50.dp).semantics {
        contentDescription=label
        if(active) progressBarRangeInfo=ProgressBarRangeInfo.Indeterminate
    }.padding(4.dp)) {
        val stroke=Stroke(4.dp.toPx(),cap=StrokeCap.Round)
        drawArc(track,0f,360f,false,style=stroke)
        if(active)drawArc(color,t*360-90,156-106*cos(6.283f*t),false,style=stroke)
    }
}

@Composable fun LajurLoadingButton(
    state:Feedback, label:String, onClick:()->Unit, modifier:Modifier=Modifier
) {
    val c=palette
    LajurButton(onClick,modifier,enabled=state!=Feedback.Working,label=label) {
        Crossfade(state,animationSpec=motion.timed(Tempo.Select),label="Save") {
            when(it) {
                Feedback.Working -> LajurSpinner(true,label,Modifier.size(28.dp),c.onAccent)
                Feedback.Success -> Caption("✓   $label",color=c.onAccent)
                else -> Caption(label,color=c.onAccent)
            }
        }
    }
}

@Composable fun LajurProgress(
    progress:Float?, label:String, modifier:Modifier=Modifier, segments:Int=5
) {
    require(segments in 1..50 && (progress==null || progress.isFinite()))
    val c=palette
    val p=progress?.coerceIn(0f,1f)
    val fraction by animateFloatAsState(p ?: 0f,motion.timed(Tempo.Layout),label="Progress")
    val wave=wave(p==null)
    val track=lerp(c.surface,c.hint,.22f)
    Column(modifier.semantics(mergeDescendants=true) {
        progressBarRangeInfo=if(p==null) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(p,0f..1f)
    },verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Caption(label)
        Canvas(Modifier.fillMaxWidth().height(10.dp).clip(pillShape)) {
            if(p==null) {
                drawRect(track)
                drawRect(c.accent,Offset((wave*1.2f-.1f)*size.width,0f),Size(size.width*.24f,size.height))
            } else {
                val step=size.width/segments
                val w=(step-2.dp.toPx()).coerceAtLeast(1f)
                repeat(segments) { i ->
                    val origin=Offset(step*i,0f)
                    drawRect(track,origin,Size(w,size.height))
                    drawRect(c.accent,origin,Size(w*(fraction*segments-i).coerceIn(0f,1f),size.height))
                }
            }
        }
    }
}

@Composable fun LajurUpload(
    fileName:String, progress:Float?, completed:Boolean, modifier:Modifier=Modifier,
    document:@Composable ()->Unit={Caption("▤",size=30)}
) {
    val p by fraction(completed)
    Column(modifier.background(palette.surface,palette.shape).padding(16.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Box(Modifier.graphicsLayer { rotationZ=-8*(1-p);translationY=-6*density*(1-p) }) {
            if(completed) Caption("✓",color=palette.accent,size=30) else document()
        }
        LajurProgress(if(completed)1f else progress,fileName,segments=1)
    }
}

/** The host decides how to access the clipboard and confirms success via copied. */
@Composable fun LajurCopy(
    text:String, copied:Boolean, onCopy:(String)->Unit, modifier:Modifier=Modifier,
    actionLabel:String="Salin", successLabel:String="Tersalin"
) {
    Row(modifier.heightIn(min=56.dp).lajurClick(label=actionLabel){onCopy(text)}
        .background(palette.surface,palette.shape).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
        Caption(text,Modifier.weight(1f))
        LajurFeedback(if(copied)Feedback.Copied else Feedback.Idle,if(copied)"✓ $successLabel" else actionLabel,
            palette.text.copy(color=palette.accent))
    }
}

@Composable fun LajurPrivacy(
    value:Long, hidden:Boolean, onHiddenChange:(Boolean)->Unit, modifier:Modifier=Modifier,
    prefix:String="", hiddenLabel:String="Saldo disembunyikan",
    showLabel:String="Tampilkan", hideLabel:String="Sembunyikan"
) {
    val c=palette
    Row(modifier.background(c.surface,c.shape).padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if(hidden) {
                val phase=remember { Animatable(0f) }
                val s=motion
                LaunchedEffect(s) { phase.animateTo(1f,s.timed(Tempo.Morph)) }
                Row(Modifier.clearAndSetSemantics { contentDescription=hiddenLabel }) {
                    repeat(6) { i ->
                        Box(Modifier.padding(3.dp).size(9.dp).graphicsLayer {
                            translationY=-density*5*sin(PI.toFloat()*(phase.value*2-i*.15f).coerceIn(0f,1f))
                        }.background(c.ink,CircleShape))
                    }
                }
            } else LajurNumber(value,c.text.copy(color=c.ink,fontSize=20.sp),prefix=prefix)
        }
        Box(Modifier.heightIn(min=48.dp).lajurClick {onHiddenChange(!hidden)}.padding(5.dp),
            contentAlignment=Alignment.Center) { Caption(if(hidden)showLabel else hideLabel,color=c.accent,size=13) }
    }
}

@Composable fun LajurBudget(
    used:Float, label:String, modifier:Modifier=Modifier, warningAt:Float=.8f
) {
    require(used.isFinite() && used>=0 && warningAt in 0f..1f)
    val c=palette
    val p by animateFloatAsState(used,motion.timed(Tempo.Emphasis),label="Budget")
    val tone=if(p>=warningAt)c.alert else c.accent
    Box(modifier.size(170.dp).semantics(mergeDescendants=true) {
        progressBarRangeInfo=ProgressBarRangeInfo(used.coerceAtMost(1f),0f..1f)
    },contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val stroke=Stroke(12.dp.toPx(),cap=StrokeCap.Round)
            drawArc(c.surface,144f,252f,false,style=stroke)
            drawArc(tone,144f,252f*p.coerceIn(0f,1f),false,style=stroke)
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Caption("${(100*p).roundToInt()}%",size=28)
            Caption(label,color=c.hint,size=14)
        }
    }
}

@Composable fun LajurTransfer(
    sent:Boolean, modifier:Modifier=Modifier, source:@Composable ()->Unit,
    destination:@Composable ()->Unit, token:@Composable ()->Unit
) {
    val p by animateFloatAsState(if(sent)1f else 0f,motion.timed(Tempo.Emphasis),label="Transfer")
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min=132.dp),contentAlignment=Alignment.Center) {
        val rise=sin(PI.toFloat()*p)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.weight(1f).scale(1-.06f*rise),contentAlignment=Alignment.Center) { source() }
            Spacer(Modifier.width(32.dp))
            Box(Modifier.weight(1f).scale(1+.07f*rise),contentAlignment=Alignment.Center) { destination() }
        }
        Box(Modifier.offset(x=(maxWidth/2+16.dp)*(p-.5f),y=(-46*rise).dp).scale(.75f+.25f*rise)
            .align(Alignment.Center).alpha(rise.coerceIn(0f,1f))) { token() }
    }
}
