package lajur.studio

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import lajur.kit.*

enum class Accent(val label:String,val color:Color) {
    Snow("Putih",Color.White), Lime("Lime",Color(0xffbbff19)), Mint("Mint",Color(0xff61efbf)),
    Cyan("Es",Color(0xff75deff)), Blue("Langit",Color(0xff84afff)), Lilac("Lila",Color(0xffbe9bff)),
    Rose("Mawar",Color(0xffff99cd)), Coral("Koral",Color(0xffff8d88)), Orange("Jingga",Color(0xffffaa65)),
    Gold("Emas",Color(0xffffd065)), Lemon("Lemon",Color(0xfff3fa75)), Cream("Krem",Color(0xffffe5bc))
}

enum class Palette(val title:String) { Neon("Neon"), Ink("Tinta"), Soft("Lembut"), Glass("Kaca"), Beam("Sorot") }

@Immutable data class StudioTheme(
    val palette: Palette = Palette.Ink,
    val family: FontFamily = FontFamily.SansSerif,
    val canvas: Color = if(palette==Palette.Soft) Color(0xff0c0d10) else Color(0xff000000),
    val surface: Color = if(palette==Palette.Soft) Color(0xff1a1b20) else Color(0xff1b1b19),
    val raised: Color = if(palette==Palette.Soft) Color(0xff282a30) else Color(0xff242422),
    val ink: Color = Color(0xffffffff),
    val dim: Color = Color(0xffa3a29b),
    val accent: Color = Color.White,
    val positive: Color = Color(0xff35c77d),
    val lavender: Color = if(palette==Palette.Soft) Color(0xffc9beff) else Color(0xffb199ed),
    val peach: Color = if(palette==Palette.Soft) Color(0xffffbd9c) else Color(0xffedb466),
    val danger:Color = Color(0xffff6c70),
    val inset: Dp = 16.dp,
    val gap:Dp=12.dp,
    val touch:Dp=48.dp,
    val fieldHeight:Dp=52.dp,
    val fieldRadius:Dp=16.dp,
    val buttonRadius:Dp=18.dp,
    val compactInset:Dp=10.dp,
    val actionInset:Dp=18.dp,
    val iconGap:Dp=9.dp,
    val actionVertical:Dp=10.dp,
    val actionHeight:Dp=56.dp,
    val compactPress:Float=.046f,
    val widePress:Float=.022f,
    val radius: Dp = 24.dp,
    val row: Dp = 64.dp,
    val compact: Boolean = false,
    val blurAvailable:Boolean = false
)
/** Neutral accent follows foreground polarity. Custom colors in light mode use darker tones. */
fun StudioTheme.lightVariant():StudioTheme=copy(
    canvas=Color(0xfff2f2f7),surface=Color.White,raised=Color(0xffededf0),ink=Color(0xff1c1c1e),
    dim=Color(0xff68686f),accent=if(accent==Color.White)Color(0xff1c1c1e)
        else lerp(accent,Color.Black,.56f),
    positive=Color(0xff1b794b),danger=Color(0xffb83742),
    lavender=Color(0xff6946ad),peach=Color(0xff885308)
)
val LocalStudio = staticCompositionLocalOf { StudioTheme() }
internal val t @Composable get()=LocalStudio.current
enum class TypeRole(val size:Int,val line:Int,val weight:Int) {
    Brand(27,34,700), Amount(36,44,700), Editor(44,56,600), Title(20,27,700), Heading(17,24,700),
    Name(15,21,600), Body(14,20,500), Value(14,20,700), Note(13,18,500), Small(12,16,500)
}
@Composable fun StudioText(
    text:String, role:TypeRole=TypeRole.Body, modifier:Modifier=Modifier, color:Color=t.ink,
    align:TextAlign=TextAlign.Start
) {
    val adjust=if(t.compact && role.size>=14)1 else 0
    BasicText(text,modifier,style=TextStyle(fontFamily=t.family,fontSize=(role.size-adjust).sp,
        lineHeight=(role.line-adjust).sp,fontWeight=FontWeight(role.weight),color=color,
        fontFeatureSettings="tnum",textAlign=align,
        letterSpacing=when(role){TypeRole.Amount,TypeRole.Editor,TypeRole.Brand->(-1.1).sp
            TypeRole.Heading,TypeRole.Title->(-.5).sp;else->(-.15).sp}))
}

enum class Symbol { Journal, Search, Brand, Eye, Closed, Tune, More, Back, Up, Down, Next, Plus, Close, Cup, Bag, Work, Home, Chart, Check, Train, Wallet }
@Composable fun StudioIcon(symbol:Symbol,color:Color=t.ink,side:Int=22) {
    Canvas(Modifier.size(side.dp)) {
        val s=size.width/24f
        scale(s,s,Offset.Zero) {
            val style=Stroke(1.8f,cap=StrokeCap.Round,join=StrokeJoin.Round)
            fun line(vararg p:Number) {
                val path=Path().apply {moveTo(p[0].toFloat(),p[1].toFloat())
                    for(i in 2 until p.size step 2)lineTo(p[i].toFloat(),p[i+1].toFloat())}
                drawPath(path,color,style=style)
            }
            fun rect(x:Int,y:Int,w:Int,h:Int,r:Int) = drawRoundRect(color,Offset(x.toFloat(),y.toFloat()),Size(w.toFloat(),h.toFloat()),CornerRadius(r.toFloat()),style=style)
            when(symbol){
                Symbol.Journal -> {rect(4,3,16,18,4);line(8,8,16,8);line(8,12,16,12);line(8,16,13,16)}
                Symbol.Search -> {drawCircle(color,6.5f,Offset(10f,10f),style=style);line(15,15,21,21)}
                Symbol.Brand -> for(i in 0..2) {
                    val x=1f+i*6.6f; val k=if(i==2)4f else 6.6f
                    drawPath(Path().apply{moveTo(x,20f);lineTo(x+k,20f-k*2.45f);relativeLineTo(4.4f,0f);lineTo(x+4.4f,20f);close()},color)
                }
                Symbol.Eye,Symbol.Closed -> {
                    drawPath(Path().apply{moveTo(1.6f,12f);cubicTo(7f,2.5f,17f,2.5f,22.4f,12f);cubicTo(17f,21.5f,7f,21.5f,1.6f,12f)},color,style=style)
                    drawCircle(color,3.1f,Offset(12f,12f),style=style)
                    if(symbol==Symbol.Closed)line(3,3,21,21)
                }
                Symbol.Tune -> {line(3,7,6,7);line(12,7,21,7);line(3,17,12,17);line(18,17,21,17)
                    drawCircle(color,2.8f,Offset(9f,7f),style=style);drawCircle(color,2.8f,Offset(15f,17f),style=style)}
                Symbol.More -> line(6,9,12,15,18,9)
                Symbol.Back -> line(15,5,8,12,15,19)
                Symbol.Next -> line(9,5,16,12,9,19)
                Symbol.Up -> {line(5,19,19,5);line(6,5,19,5,19,18)}
                Symbol.Down -> {line(5,19,19,5);line(5,6,5,19,18,19)}
                Symbol.Close -> {line(5,5,19,19);line(5,19,19,5)}
                Symbol.Plus -> {line(4,12,20,12);line(12,4,12,20)}
                Symbol.Cup -> {rect(15,8,7,6,3);drawRoundRect(color,Offset(3f,7f),Size(14f,11f),CornerRadius(3f));line(3,21,18,21);line(7,2,7,4);line(12,2,12,4)}
                Symbol.Bag -> {rect(4,7,16,14,3);drawArc(color,180f,180f,false,Offset(8f,2f),Size(8f,10f),style=style);line(8,9,8,11);line(16,9,16,11)}
                Symbol.Work -> {rect(2,7,20,14,3);rect(8,3,8,4,1);line(2,12,12,14,22,12);line(12,13,12,16)}
                Symbol.Home -> {line(3,10,12,3,21,10,21,20,15,20,15,14,9,14,9,20,3,20,3,10)}
                Symbol.Chart -> {line(4,19,4,12);line(12,19,12,4);line(20,19,20,9)}
                Symbol.Check -> line(4,12,10,18,20,6)
                Symbol.Train -> {rect(5,2,14,16,4);line(5,11,19,11);line(7,21,9,18);line(17,21,15,18)
                    for(x in listOf(9f,15f))drawCircle(color,1f,Offset(x,14.5f))}
                Symbol.Wallet -> {rect(3,6,18,14,3);line(5,6,16,3,16,6);rect(14,11,7,4,2)}
            }
        }
    }
}

@Composable fun StudioButton(label:String, icon:Symbol, onTap:()->Unit, fill:Color=t.surface, ink:Color=t.ink, size:Int=48) {
    Box(Modifier.size(size.dp).then(if(fill==t.surface || fill==t.raised) Modifier.pane(t,CircleShape,fill,true) else Modifier.clip(CircleShape).background(fill).glint(t)).semantics{contentDescription=label}
        .lajurClick(onClick=onTap),contentAlignment=Alignment.Center) { StudioIcon(icon,ink) }
}

@Composable fun Pill(label:String, selected:Boolean, tap:()->Unit, icon:Symbol?=null) {
    val fg=if(selected)t.canvas else t.ink
    Box(Modifier.heightIn(min=48.dp).clip(CircleShape).semantics { this.selected=selected }
        .lajurClick(onClick=tap),contentAlignment=Alignment.Center) {
        Row(Modifier.background(if(selected)t.accent else t.raised,CircleShape).padding(horizontal=15.dp,vertical=9.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            StudioText(label,TypeRole.Note,color=fg)
            if(icon!=null) StudioIcon(icon,fg,15)
        }
    }
}
