package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp

// Original vector scenes. The card, receipt and envelope carry no sample
// balances or account identifiers. Accessible labels belong to the content.
internal enum class BookScene { Pocket, Storage, Journal, Pass, NewPass, Mail, Key, Confirm, Allocation, Holdings }

private val ink = Color(0xff123d35)
private val jade = Color(0xff53cda0)
private val mint = Color(0xffb5f4d8)
private val ivory = Color(0xffeef4ed)
private val denim = Color(0xff5985ca)
private val gold = Color(0xffffcd79)
private fun DrawScope.tile(x:Float,y:Float,w:Float,h:Float,r:Float,c:Color) =
    drawRoundRect(c, Offset(x,y), Size(w,h), CornerRadius(r,r))
private fun DrawScope.line(x:Float,y:Float,u:Float,v:Float,w:Float,c:Color) =
    drawLine(c,Offset(x,y),Offset(u,v),w,StrokeCap.Round)
private fun DrawScope.glint(x:Float,y:Float,r:Float,c:Color) {
    drawPath(Path().apply {
        moveTo(x-r,y)
        quadraticBezierTo(x,y,x,y-r)
        quadraticBezierTo(x,y,x+r,y)
        quadraticBezierTo(x,y,x,y+r)
        quadraticBezierTo(x,y,x-r,y)
    },c)
}
private fun DrawScope.pass(x:Float,y:Float,c:Color,mark:Color) {
    tile(x,y+4,128f,82f,15f,Color.Black.copy(.24f))
    tile(x,y,128f,82f,15f,c)
    tile(x+14,y+14,23f,17f,5f,gold)
    line(x+15,y+22,x+36,y+22,1.5f,ink.copy(.4f))
    tile(x+21,y+17,9f,11f,3f,gold)
    drawCircle(mark,8f,Offset(x+98,y+22))
    drawCircle(mark.copy(.55f),8f,Offset(x+108,y+22))
    for(i in 0..3)tile(x+14+i*27,y+60,19f,4f,2f,mark)
}
private fun DrawScope.pocket() {
    tile(66f,55f,164f,93f,21f,ink)
    rotate(-17f,Offset(132f,65f)){pass(76f,25f,mint,ink)}
    rotate(9f,Offset(169f,79f)){pass(107f,41f,denim,ivory)}
    tile(66f,78f,164f,78f,20f,Color(0xff1e795e))
    tile(66f,75f,164f,78f,20f,Color(0xff329773))
    line(85f,88f,159f,88f,2f,mint.copy(.45f))
    for(i in 0..6)line(87f+i*11,141f,91f+i*11,141f,1.5f,mint.copy(.58f))
    tile(180f,97f,57f,36f,15f,ink)
    tile(180f,95f,57f,35f,15f,jade)
    drawCircle(ink,7f,Offset(196f,112f))
    drawCircle(mint,3f,Offset(196f,112f))
}
private fun DrawScope.lock(x:Float,y:Float) {
    drawArc(ink,180f,180f,false,Offset(x+12,y),Size(32f,36f),style=Stroke(8f))
    tile(x,y+16,56f,43f,11f,gold)
    drawCircle(ink,5f,Offset(x+28,y+34))
    line(x+28,y+35,x+28,y+43,5f,ink)
}
private fun DrawScope.post() {
    tile(74f,56f,152f,93f,15f,ink)
    rotate(-7f,Offset(150f,70f)) {
        tile(94f,23f,112f,108f,12f,ivory)
        for (i in 0..2) tile(111f,41f+i*14,if(i==2)44f else 72f,5f,2.5f,Color(0xff69938a))
    }
    drawPath(Path().apply{
        moveTo(74f,62f);lineTo(150f,110f);lineTo(226f,62f);lineTo(226f,135f)
        quadraticBezierTo(226f,149f,211f,149f);lineTo(89f,149f);quadraticBezierTo(74f,149f,74f,135f);close()
    },jade)
    drawPath(Path().apply{moveTo(78f,144f);lineTo(139f,100f);quadraticBezierTo(150f,94f,161f,100f);lineTo(222f,144f);quadraticBezierTo(218f,149f,211f,149f);lineTo(89f,149f);close()},mint)
}
private fun DrawScope.receipt() {
    rotate(-11f,Offset(139f,83f)){tile(82f,26f,115f,119f,17f,denim)}
    rotate(6f,Offset(155f,90f)) {
        tile(103f,20f,111f,132f,15f,ivory)
        tile(117f,35f,49f,7f,3.5f,ink)
        for(i in 0..2){
            val y=65f+i*27
            drawCircle(listOf(jade,gold,denim)[i],8f,Offset(125f,y))
            tile(141f,y-5,if(i==1)36f else 53f,4.5f,2f,ink.copy(.73f))
            tile(141f,y+4,27f,3.5f,1.75f,ink.copy(.28f))
        }
    }
    rotate(36f,Offset(213f,98f)){
        tile(206f,43f,14f,99f,5f,gold)
        tile(206f,44f,14f,12f,4f,Color(0xffdd8976))
        tile(206f,55f,14f,5f,1f,ink)
        drawPath(Path().apply{moveTo(206f,139f);lineTo(220f,139f);lineTo(213f,155f);close()},mint)
        line(213f,151f,213f,155f,3f,ink)
    }
}
private fun DrawScope.member(scene:BookScene) {
    rotate(-13f,Offset(125f,77f)){pass(70f,34f,denim,ivory)}
    rotate(6f,Offset(156f,88f)) {
        tile(86f,49f,143f,90f,17f,ink)
        tile(86f,45f,143f,90f,17f,mint)
        drawCircle(ink,12f,Offset(122f,79f))
        tile(102f,95f,40f,17f,8.5f,ink)
        tile(155f,74f,56f,6f,3f,ink)
        tile(155f,88f,35f,5f,2.5f,ink.copy(.46f))
    }
    if(scene==BookScene.Key) {
        drawCircle(gold,20f,Offset(177f,129f))
        drawCircle(ink,8f,Offset(177f,129f))
        line(193f,129f,238f,129f,12f,gold)
        line(222f,130f,222f,141f,8f,gold)
        line(239f,130f,239f,138f,8f,gold)
    } else if(scene==BookScene.Pass) lock(179f,95f)
    else {
        drawCircle(ink,29f,Offset(211f,129f))
        drawCircle(jade,25f,Offset(211f,129f))
        if(scene==BookScene.NewPass){
            line(200f,129f,222f,129f,5f,ink);line(211f,118f,211f,140f,5f,ink)
        } else {
            line(199f,129f,208f,137f,5f,ink);line(208f,137f,224f,120f,5f,ink)
        }
    }
}

@Composable
internal fun BookArt(scene:BookScene, modifier:Modifier=Modifier): Unit = LajurSlot(UiPart.Artwork) {
    val s=style
    val ring=s.text.copy(if(s.dark).09f else .11f)
    val clock = LocalReveal.current ?: LocalIconProgress.current ?: rememberReveal(scene, Motion.ChartDuration)
    Canvas(modifier.revealAt(clock, 1, travel=10f, initialAlpha=.45f)) {
        val factor=minOf(size.width/300f,size.height/180f)
        if(factor<=0f)return@Canvas
        translate(center.x-150f*factor,center.y-90f*factor) {
            scale(factor,factor,Offset.Zero){
                rotate(-14f,Offset(150f,90f)){
                    drawOval(ring,Offset(12f,33f),Size(276f,114f),style=Stroke(1.3f))
                    drawOval(ring,Offset(30f,22f),Size(240f,136f),style=Stroke(1f))
                }
                glint(48f,61f,10f*Motion.revealGeometry(clock.value,2),jade)
                glint(248f,47f,12f*Motion.revealGeometry(clock.value,4),gold)
                glint(260f,120f,6f*Motion.revealGeometry(clock.value,5),denim);drawCircle(denim,3f,Offset(42f,124f))
                drawCircle(jade,3f,Offset(229f,22f))
                when(scene) {
                    BookScene.Allocation -> {
                        rotate(-10f,Offset(140f,80f)){tile(74f,36f,154f,108f,18f,denim)}
                        rotate(5f,Offset(150f,90f)){
                            tile(78f,39f,146f,110f,18f,ink)
                            tile(78f,35f,146f,110f,18f,ivory)
                            tile(94f,50f,50f,7f,3.5f,ink)
                            for (i in 0..2) {
                                val y=70f+i*22f
                                tile(94f,y,100f,10f,5f,ink.copy(.1f))
                                tile(94f,y,when(i){0->78f;1->45f;else->62f},10f,5f,
                                    when(i){0->jade;1->gold;else->denim})
                            }
                        }
                        drawCircle(ink,25f,Offset(212f,124f))
                        drawCircle(gold,21f,Offset(212f,124f))
                        line(203f,124f,221f,124f,4f,ink);line(212f,115f,212f,133f,4f,ink)
                    }
                    BookScene.Holdings -> {
                        rotate(-8f,Offset(152f,90f)){
                            tile(77f,38f,147f,114f,19f,ink)
                            tile(77f,33f,147f,114f,19f,mint)
                            tile(97f,96f,21f,31f,6f,denim)
                            tile(128f,78f,21f,49f,6f,jade)
                            tile(159f,55f,21f,72f,6f,ink)
                        }
                        for(i in 0..2) {
                            val y=140f-i*14f
                            tile(180f,y,51f,16f,8f,ink)
                            tile(180f,y-3f,51f,15f,7.5f,gold)
                        }
                    }
                    BookScene.Pocket -> pocket()
                    BookScene.Journal -> receipt()
                    BookScene.Mail -> post()
                    BookScene.Storage -> {
                        rotate(-12f,Offset(120f,86f)){pass(66f,47f,denim,ivory)}
                        rotate(8f,Offset(159f,87f)){
                            tile(116f,14f,85f,146f,18f,ink)
                            tile(121f,19f,75f,136f,14f,mint)
                            tile(144f,25f,29f,6f,3f,ink)
                            tile(144f,146f,29f,3f,1.5f,ink)
                            lock(131f,54f)
                        }
                        drawCircle(jade,21f,Offset(211f,125f))
                        line(202f,125f,209f,131f,4f,ink);line(209f,131f,221f,117f,4f,ink)
                    }
                    else -> member(scene)
                }
            }
        }
    }
}

// A compact pair of cards for a secondary sheet. Keep space for its primary action.
@Composable
internal fun EmptyMark(glyph:LajurGlyph) {
    val tone=symbolColor(glyph)
    val surface=style.field
    val reduced=LocalReducedMotion.current
    val reveal=LocalReveal.current ?: rememberReveal(glyph,Motion.ContextChangeDuration)
    Box(Modifier.size(124.dp,72.dp),contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()){
            val f=size.width/124f
            scale(f,f,Offset.Zero){
                val left=if(reduced)1f else Motion.revealGeometry(reveal.value,1)
                val right=if(reduced)1f else Motion.revealGeometry(reveal.value,2)
                rotate(-13f*left,Offset(48f,35f)){tile(20f,11f,60f,47f,12f,tone.copy(.35f))}
                rotate(11f*right,Offset(78f,37f)){tile(47f,12f,60f,47f,12f,tone.copy(.58f))}
                tile(32f,14f,60f,54f,15f,surface)
                tile(32f,14f,60f,54f,15f,tone.copy(.1f))
                if(left>0f) glint(12f,47f,6f*left,tone)
                if(right>0f) glint(108f,11f,7f*right,tone)
            }
        }
        LajurIcon(glyph,tone,Modifier.offset(y=5.dp).size(27.dp))
    }
}
