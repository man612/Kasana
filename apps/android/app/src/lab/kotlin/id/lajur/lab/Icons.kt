package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

// Tab and panel clocks are shared. A settled menu schedules no icon frames.
internal val LocalIconProgress = staticCompositionLocalOf<State<Float>?> { null }
internal enum class LajurGlyph { Loan, Layers, Dial, Clock, Gauge, Cards, Activity, Tiles, Repeat, Home, Scan, Plus, Sliders, Calendar, Wallet, List, Chart, Target, Tag, Shield, Gear, Link, Person, Group, Trash, Box, Spark, Transfer, Globe, Vehicle, Motorcycle, Bicycle, Boat, Plane, Mobility, Bell, Search, Clear, Export, Checklist, Banknote, Bookmark }
@Composable internal fun LajurIcon(glyph: LajurGlyph, ink: Color, modifier: Modifier = Modifier): Unit = LajurSlot(UiPart.Icon) {
    val clock = if (LocalReducedMotion.current) null else LocalReveal.current ?: LocalIconProgress.current
    val pressure = LocalIconPressure.current
    val change = changePhase(glyph,Motion.EditorIconDuration)
    Canvas(modifier.size(22.dp).componentEntrance(1, emblem = true)) {
        val push = pressure?.value ?: 0f
        fun rest(i: Int = 0):Float {
            val p = change ?: clock
            return (if (p == null) 0f else 1f-Motion.revealGeometry(p.value,i)) + push*.68f
        }
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(ink, Offset(x,y), Offset(x2,y2), 1.8f, StrokeCap.Round)
            fun rect(x: Float, y: Float, w: Float, h: Float, r: Float = 2.5f) = drawRoundRect(ink, Offset(x,y), Size(w,h), CornerRadius(r), style = Stroke(1.8f))
            fun circle(x: Float, y: Float, r: Float) = drawCircle(ink,r,Offset(x,y),style=Stroke(1.8f))
            when(glyph) {
                LajurGlyph.Search -> {
                    val d=rest()*2f
                    circle(10f,10f,7f-d*.4f)
                    line(15f,15f,21f-d,21f-d)
                }
                LajurGlyph.Clear -> rotate(32f*rest(),Offset(12f,12f)) {
                    line(6f,6f,18f,18f)
                    line(18f,6f,6f,18f)
                }
                LajurGlyph.Export -> {
                    val d=rest()*3f
                    line(12f,14f,12f,3f+d)
                    line(7.5f,7.5f+d,12f,3f+d)
                    line(16.5f,7.5f+d,12f,3f+d)
                    line(4f,13f,4f,20f)
                    line(4f,20f,20f,20f)
                    line(20f,20f,20f,13f)
                }
                LajurGlyph.Checklist -> repeat(2) { i ->
                    val y=7f+10f*i
                    line(3f,y,5f,y+2f)
                    line(5f,y+2f,9f-2f*rest(i),y-2f+3f*rest(i))
                    line(13f,y,21f-3f*rest(i),y)
                }
                LajurGlyph.Banknote -> {
                    rect(2f,5f,20f,14f)
                    circle(12f,12f,3f-rest()*.65f)
                    line(5.5f,12f,6f,12f)
                    line(18f,12f,18.5f,12f)
                }
                LajurGlyph.Bookmark -> {
                    val tip=21f-3f*rest()
                    line(5f,tip,5f,3f)
                    line(5f,3f,19f,3f)
                    line(19f,3f,19f,tip)
                    line(5f,tip,12f,tip-5f)
                    line(12f,tip-5f,19f,tip)
                }
                LajurGlyph.Bell -> {
                    rotate(10f * rest(), Offset(12f, 3f)) {
                        drawArc(ink,180f,180f,false,Offset(6f,4f),Size(12f,12f),style=Stroke(1.8f))
                        line(12f,2f,12f,4f)
                        for (x in listOf(6f,18f)) {
                            line(x,10f,x,14f)
                            line(x,14f,if(x<12f)4f else 20f,17f)
                        }
                        line(4f,17f,20f,17f)
                        drawArc(ink,20f,140f,false,Offset(10f,17f),Size(4f,4f),style=Stroke(1.8f,cap=StrokeCap.Round))
                    }
                }
                LajurGlyph.Loan -> {
                    rect(3f,4f,18f,16f,4f); circle(8.5f,9f,1.35f); circle(15.5f,15f,1.35f)
                    line(8.5f,16f,15.5f,8f)
                }
                LajurGlyph.Layers -> {
                    line(3f,8f,12f,3f);line(12f,3f,21f,8f);line(21f,8f,12f,13f);line(12f,13f,3f,8f)
                    for (i in 1..2) {
                        val y = 8f + i*(4f - 2.6f*rest(i))
                        line(3f,y,12f,y+5f)
                        line(12f,y+5f,21f,y)
                    }
                }
                LajurGlyph.Dial -> {
                    drawArc(ink,0f,270f,false,Offset(2.5f,4.5f),Size(17f,17f),style=Stroke(1.7f))
                    line(11f,4.5f,11f,13f);line(11f,13f,19.5f,13f)
                    drawArc(ink,-90f,90f-55f*rest(),true,Offset(5.5f,2f),Size(16f,16f))
                }
                LajurGlyph.Clock -> { circle(12f,12f,9f);rotate(-55f*rest(), Offset(12f,12f)) { line(12f,6f,12f,12f) };line(12f,12f,16f,14f) }
                LajurGlyph.Gauge -> {
                    line(3f,19f,9f,12f);line(9f,12f,13f,15f)
                    val y=5f+7f*rest()
                    line(13f,15f,21f,y);line(15f,y,21f,y);line(21f,y,21f,y+6f)
                }
                LajurGlyph.Cards -> { rect(3f,5f,18f,14f);line(3f,10f,21f,10f);line(7f,15f,11f-3f*rest(1),15f) }
                LajurGlyph.Activity -> {
                    // The menu uses four outlines. Match the calendar's filled cells instead.
                    for (x in 0..3) for (y in 0..2) {
                        val level = (0x3d9 shr (y*4+x)) and 1
                        val strength=if (level==1) 1f else .40f
                        val rise=rest(x)*1.8f
                        drawRoundRect(ink.copy(alpha=ink.alpha*strength), Offset(1.5f+x*5.5f,4.3f+y*5.5f+rise),
                            Size(4.2f,4.2f), CornerRadius(1.05f))
                    }
                }
                LajurGlyph.Tiles -> {
                    for (i in 0..3) {
                        val d = 1.65f * rest(i)
                        rect(3f+(i%2)*10.5f+d, 3f+(i/2)*10.5f+d, 7.5f-2*d, 7.5f-2*d, 2f)
                    }
                }
                LajurGlyph.Repeat -> {
                    line(4f,12f,4f,7f);line(4f,7f,20f,7f);line(16f,3f,20f,7f);line(16f,11f,20f,7f)
                    line(20f,12f,20f,17f);line(4f,17f,20f,17f);line(8f,13f,4f,17f);line(8f,21f,4f,17f)
                }
                LajurGlyph.Home -> {
                    line(3f,11f,12f,3f);line(12f,3f,21f,11f);line(5f,10f,5f,20f);line(19f,10f,19f,20f)
                    line(5f,20f,19f,20f);rect(10f,13f,4f,7f,1f)
                }
                LajurGlyph.Scan -> {
                    rect(3f,3f,7f,7f,1f); rect(14f,3f,7f,7f,1f); rect(3f,14f,7f,7f,1f)
                    line(14f,14f,17f,14f); line(21f,14f,21f,17f); line(14f,17f,14f,21f)
                    line(17f,17f,17f,21f); line(17f,21f,21f,21f)
                }
                LajurGlyph.Plus -> rotate(-32f * rest(), Offset(12f,12f)) { line(12f,5f+3f*push,12f,19f-3f*push); line(5f-push,12f,19f+push,12f) }
                LajurGlyph.Sliders -> { listOf(5f,12f,19f).forEachIndexed { i,y -> line(3f,y,21f,y); val x=if(i==1) 15f-6f*rest(i) else 9f+6f*rest(i); drawCircle(ink,3f,Offset(x,y)) } }
                LajurGlyph.Calendar -> { rect(4f,5f,16f,16f); line(8f,3f,8f,7f);line(16f,3f,16f,7f);line(4f,10f+3f*rest(1),20f,10f+3f*rest(1)) }
                LajurGlyph.Wallet -> { rect(3f,5f,18f,15f);val dx=2f*rest();rect(14f+dx,10f,7f,5f,1.5f);drawCircle(ink,1f,Offset(17f+dx,12.5f)) }
                LajurGlyph.List -> { listOf(6f,12f,18f).forEach { y -> drawCircle(ink,1.4f,Offset(4f,y));line(9f,y,21f-(y/3f)*push,y) } }
                LajurGlyph.Chart -> { line(4f,20f,21f,20f);line(7f,17f,7f,11f+4f*rest());line(12f,17f,12f,5f+9f*rest(1));line(17f,17f,17f,8f+6f*rest(2)) }
                LajurGlyph.Target -> { circle(12f,12f,9f);circle(12f,12f,5f);drawCircle(ink,1.6f,Offset(12f,12f)) }
                LajurGlyph.Tag -> { line(3f,5f,12f,5f);line(3f,5f,3f,13f);line(12f,5f,21f,14f);line(3f,13f,11f,21f);line(11f,21f,21f,14f);circle(7f,9f,1.5f) }
                LajurGlyph.Shield -> { line(12f,3f,4f,6f);line(12f,3f,20f,6f);line(4f,6f,5f,16f);line(20f,6f,19f,16f);line(5f,16f,12f,21f);line(19f,16f,12f,21f);line(9f,12f,11f,14f);line(11f,14f,15f,10f) }
                LajurGlyph.Gear -> { circle(12f,12f,7f);circle(12f,12f,3f);listOf(0.0,1.57,3.14,4.71).forEach { a->val x=kotlin.math.cos(a).toFloat();val y=kotlin.math.sin(a).toFloat();line(12+7*x,12+7*y,12+10*x,12+10*y) } }
                LajurGlyph.Link -> { rect(3f,6f,9f,9f);rect(12f,10f,9f,9f);line(10f,13f,14f,11f) }
                LajurGlyph.Person -> { circle(12f,7f,3.5f);rect(5f,13f,14f,8f,4f) }
                LajurGlyph.Group -> { circle(8f,7f,3f);circle(17f,8f,2.5f);rect(2f,13f,12f,7f,3f);line(16f,14f,21f,14f);line(21f,14f,21f,20f) }
                LajurGlyph.Trash -> { line(4f,6f-4f*push,20f,6f-push);line(9f,3f-2f*push,15f,3f-push);rect(6f,6f,12f,15f);line(10f,10f,10f,17f);line(14f,10f,14f,17f) }
                LajurGlyph.Box -> { rect(4f,5f,16f,15f);line(4f,10f+3f*rest(1),20f,10f+3f*rest(1));line(10f,14f,14f,14f) }
                LajurGlyph.Spark -> { line(12f,3f,12f,21f);line(3f,12f,21f,12f);line(6f,6f,18f,18f);line(6f,18f,18f,6f) }
                LajurGlyph.Transfer -> { val d=rest()*4f
                    line(3f,8f,21f-d,8f);line(17f-d,4f,21f-d,8f);line(21f-d,8f,17f-d,12f)
                    line(21f,16f,3f+d,16f);line(7f+d,12f,3f+d,16f);line(3f+d,16f,7f+d,20f) }
                LajurGlyph.Vehicle -> { line(4f,14f,6f,8f);line(6f,8f,15f,8f);line(15f,8f,19f,12f);rect(3f,12f,18f,6f);circle(7f,18.5f,1.7f);circle(17f,18.5f,1.7f) }
                LajurGlyph.Motorcycle -> { circle(5.5f,17f,3.1f);circle(18.5f,17f,3.1f);line(5.5f,17f,9.5f,11f);line(9.5f,11f,14f,11f);line(14f,11f,12.5f,15.5f);line(12.5f,15.5f,8.5f,15.5f);line(18.5f,17f,15.5f,7.5f);line(15.5f,7.5f,19f,7.5f);line(7f,9f,11f,9f) }
                LajurGlyph.Bicycle -> { circle(5f,17f,3.1f);circle(19f,17f,3.1f);line(5f,17f,9f,9f);line(9f,9f,13f,17f);line(13f,17f,5f,17f);line(9f,9f,16f,9f);line(16f,9f,13f,17f);line(19f,17f,16f,6f);line(16f,6f,20f,6f);line(7f,7f,11f,7f) }
                LajurGlyph.Mobility -> { circle(10f,5f,2f);circle(9f,16f,5f);line(10f,8f,12f,13f);line(12f,13f,17f,13f);line(17f,13f,20f,19f);line(20f,19f,22f,19f);line(12f,10f,16f,10f) }
                LajurGlyph.Boat -> { line(12f,3f,12f,14f);line(12f,3f,19f,13f);line(19f,13f,12f,13f);line(11f,6f,5f,13f);line(5f,13f,10f,13f);line(3f,16f,21f,16f);line(3f,16f,6f,21f);line(21f,16f,18f,21f);line(6f,21f,18f,21f) }
                LajurGlyph.Plane -> { line(12f,3f,12f,21f);line(12f,7f,3f,14f);line(3f,14f,3f,16f);line(3f,16f,12f,12f);line(12f,7f,21f,14f);line(21f,14f,21f,16f);line(21f,16f,12f,12f);line(12f,18f,8f,21f);line(12f,18f,16f,21f) }
                LajurGlyph.Globe -> { circle(12f,12f,9f);line(3f,12f,21f,12f);line(12f,3f,12f,21f) }
            }
        }
    }
}
// Stable selection geometry: the icon slot never appears/disappears on tap.
// A single retargetable spring drives the fill and two-stroke checkmark.
@Composable internal fun SelectionGlyph(selected:Boolean,modifier:Modifier=Modifier,multiple:Boolean=false): Unit = LajurSlot(UiPart.Check) {
    val s=style
    val reduced=LocalReducedMotion.current
    val phase=animateFloatAsState(if(selected)1f else 0f,
        if(reduced)snap() else spring(dampingRatio=Motion.TravelDamping,stiffness=Motion.TravelStiffness),label="Selection glyph")
    Canvas(modifier.size(34.dp)){
        val p=phase.value.coerceIn(0f,1f)
        val r=minOf(size.width,size.height)*.31f*(1f+.15f*Motion.indicatorStretch(p))
        val c=center
        val fill=s.blue
        val outline=s.muted.copy(alpha=.52f*(1f-p))
        val edge=Stroke(1.5.dp.toPx())
        if(multiple) {
            val corner=androidx.compose.ui.geometry.CornerRadius(r*.32f)
            val origin=c-Offset(r,r)
            val box=androidx.compose.ui.geometry.Size(r*2,r*2)
            drawRoundRect(outline,origin,box,corner,style=edge)
            drawRoundRect(fill,origin,box,corner,alpha=p)
        } else {
            drawCircle(outline,r,c,style=edge)
            if(p>0f) drawCircle(fill,r*(.82f+.18f*p),c,alpha=p)
        }
        if(p>0f){
            val a=Offset(c.x-r*.48f,c.y)
            val b=Offset(c.x-r*.12f,c.y+r*.35f)
            val end=Offset(c.x+r*.54f,c.y-r*.40f)
            val one=(p/.43f).coerceIn(0f,1f)
            val two=((p-.43f)/.57f).coerceIn(0f,1f)
            val ink=s.selectionInk
            drawLine(ink,a,a+(b-a)*one,1.8.dp.toPx(),StrokeCap.Round,alpha=p)
            if(two>0f)drawLine(ink,b,b+(end-b)*two,1.8.dp.toPx(),StrokeCap.Round,alpha=p)
        }
    }
}

internal fun FeatureRoute.glyph(): LajurGlyph = when(this) {
    FeatureRoute.AccountList, FeatureRoute.Currencies -> LajurGlyph.Wallet
    FeatureRoute.Loans -> LajurGlyph.Loan
    FeatureRoute.Billing -> LajurGlyph.Cards
    FeatureRoute.Inventory -> LajurGlyph.Vehicle
    FeatureRoute.Venture -> LajurGlyph.Box
    FeatureRoute.Investments -> LajurGlyph.Chart
    FeatureRoute.Budget -> LajurGlyph.Dial
    FeatureRoute.Journal -> LajurGlyph.List
    FeatureRoute.Groups -> LajurGlyph.Layers
    FeatureRoute.Optimizations -> LajurGlyph.Sliders
    FeatureRoute.Automations, FeatureRoute.Ai -> LajurGlyph.Spark
    FeatureRoute.Trash -> LajurGlyph.Trash
    FeatureRoute.Goals -> LajurGlyph.Target
    FeatureRoute.Trackers -> LajurGlyph.Gauge
    FeatureRoute.Subscriptions -> LajurGlyph.Repeat
    FeatureRoute.Planned -> LajurGlyph.Clock
    FeatureRoute.Appearance, FeatureRoute.General, FeatureRoute.Administration -> LajurGlyph.Gear
    FeatureRoute.Language -> LajurGlyph.Globe
    FeatureRoute.Security -> LajurGlyph.Shield
    FeatureRoute.Categories -> LajurGlyph.Tiles
    FeatureRoute.Tags -> LajurGlyph.Tag
    FeatureRoute.Payees -> LajurGlyph.Person
    FeatureRoute.AccountGroups, FeatureRoute.Sharing -> LajurGlyph.Group
    FeatureRoute.Household -> LajurGlyph.Home
    FeatureRoute.ImportExport -> LajurGlyph.Transfer
    FeatureRoute.Connected -> LajurGlyph.Link
}
