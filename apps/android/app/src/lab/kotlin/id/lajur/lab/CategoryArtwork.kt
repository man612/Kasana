package id.lajur.lab

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

// Keep the account/category palette, but separate small details from the fill
// even when the chosen swatch is close to the background.
internal fun categoryInk(color: Color, dark: Boolean): Color {
    val edge = if (dark) Color.White else Color.Black
    var ink = color
    repeat(10) {
        if (if (dark) ink.luminance() >= .235f else ink.luminance() <= .19f) return ink
        ink = lerp(ink, edge, .12f)
    }
    return edge
}

internal fun DrawScope.categoryArtwork(key: String, ink: Color, dark: Boolean) {
    val detail = if (dark) Color(0xff171716) else Color.White
    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, fill: Color = ink) =
        drawRoundRect(fill, Offset(x,y), Size(w,h), CornerRadius(r))
    fun line(x: Float, y: Float, u: Float, v: Float, color: Color = detail, width: Float = 1.8f) =
        drawLine(color, Offset(x,y), Offset(u,v), width, StrokeCap.Round)
    fun polygon(vararg xy: Float, fill: Color = ink) {
        drawPath(Path().apply {
            moveTo(xy[0],xy[1])
            for (i in 2 until xy.size step 2) lineTo(xy[i],xy[i+1])
            close()
        },fill)
    }
    when (key) {
        "food" -> {
            // Steaming bowl
            line(8f, 3f, 8f, 6f, ink)
            line(12f, 2f, 12f, 6f, ink)
            line(16f, 3f, 16f, 6f, ink)
            drawArc(ink, 0f, 180f, true, Offset(2f,-1f), Size(20f,20f))
            rect(8f,19f,8f,2.5f,1.25f)
        }
        "vehicle-car" -> {
            polygon(2f,12f,6f,4f,18f,4f,22f,12f)
            polygon(5f,10f,7.5f,6f,16.5f,6f,19f,10f,fill=detail)
            rect(2f,10f,20f,9f,3f)
            for (x in listOf(6f,18f)) {
                rect(x-2f,16f,4f,5f,1.5f)
                drawCircle(detail,1.5f,Offset(x,14.5f))
            }
        }
        "shopping-bag" -> {
            drawCircle(ink,4f,Offset(12f,8f),style=Stroke(2.2f))
            polygon(4f,8f,20f,8f,22f,21f,2f,21f)
            drawArc(detail,0f,180f,false,Offset(8f,7f),Size(8f,8f),style=Stroke(1.8f, cap=StrokeCap.Round))
        }
        "briefcase" -> {
            drawRoundRect(ink,Offset(8f,3f),Size(8f,7f),CornerRadius(2f),style=Stroke(2f))
            rect(2f,6f,20f,15f,3f)
            line(2f,12f,22f,12f)
            rect(10f,11f,4f,4.5f,1f,detail)
        }
        "people" -> {
            drawCircle(ink,3.8f,Offset(8f,7.5f))
            drawCircle(ink,3f,Offset(17f,8.5f))
            rect(1f,13f,14f,7.5f,3.75f)
            rect(16.5f,13.5f,6.5f,6.5f,3f)
        }
        "home" -> {
            polygon(1f,11f,12f,2f,23f,11f,21f,11f,21f,21f,3f,21f,3f,11f)
            rect(9f,13f,6f,10f,1f,detail)
        }
        "heart-pulse" -> {
            drawPath(Path().apply {
                moveTo(12f,21.5f)
                cubicTo(-10f,7f,7f,-2f,12f,6f)
                cubicTo(17f,-2f,34f,7f,12f,21.5f)
            },ink)
            rect(7.5f,10.5f,9f,2.5f,1f,detail)
            rect(10.75f,7.25f,2.5f,9f,1f,detail)
        }
        "movies-and-tv" -> {
            rect(1f,3f,22f,15f,3f)
            polygon(10f,6f,17f,10.5f,10f,15f,fill=detail)
            rect(7f,19.5f,10f,2f,1f)
        }
        "money" -> {
            rect(1f,4f,22f,14f,3f)
            drawCircle(detail,3.5f,Offset(12f,11f))
            for (x in listOf(5f,19f)) drawCircle(detail,1f,Offset(x,11f))
            rect(4f,19.5f,16f,2f,1f)
        }
        "arrow-swap" -> for (a in listOf(0f,180f)) rotate(a,Offset(12f,12f)) {
            rect(2f,6f,16f,3f,1.5f)
            polygon(15f,2f,22f,7.5f,15f,13f)
        }
        else -> {
            rect(2f,4f,19f,17f,4f)
            line(5f,7.5f,21f,7.5f)
            rect(12f,10f,11f,8f,4f,detail)
            rect(14f,11.5f,9f,5f,2.5f)
            drawCircle(detail,1f,Offset(17f,14f))
        }
    }
}
