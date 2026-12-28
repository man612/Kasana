package id.lajur.lab

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.*

// Product samples are bundled for offline lab display. Art does not determine an account tier.
internal enum class WalletArt(val key:String, val owner:String, val title:String,val resource:Int?=null) {
    Blue("paspor-blue","bca","Paspor Blue",R.drawable.paspor_blue),
    Gold("paspor-gold","bca","Paspor Gold",R.drawable.paspor_gold),
    Platinum("paspor-platinum","bca","Paspor Platinum",R.drawable.paspor_platinum),
    Archipelago("archipelago","mandiri","GPN Platinum",R.drawable.mandiri_2),
    Silver("gpn-silver","mandiri","GPN Silver",R.drawable.mandiri_3),
    GoldGpn("gpn-gold","mandiri","GPN Gold",R.drawable.mandiri_1),
    VisaGold("visa-gold","mandiri","Visa Gold",R.drawable.mandiri_4),
    VisaPlatinum("visa-platinum","mandiri","Visa Platinum",R.drawable.mandiri_5),
    Business("visa-business","mandiri","Visa Bisnis",R.drawable.mandiri_6),
    Tugu("tugu","bpd-diy","Tugu"),
    Cross("britama-x","bri","BritAma X"),
    Kawung("kawung","bni","Kawung"),
    Mosaic("mosaic","bsi","Mozaik"),
    Halo("purple-ring","ovo","Orbit OVO"),
    Basket("basket","shopeepay","Pita"),
    Pocket("pocket","jago","Jago"),
    Lagoon("lagoon","dana","DANA"),
    Pulse("pulse","gopay","GoPay"),
    Cash("cash-note",CASH_MARK,"Rupiah")
}

internal fun Account.artwork(): WalletArt? {
    val provider=markKey()
    return WalletArt.entries.firstOrNull { it.owner==provider && (cardStyle==null || cardStyle==it.key) }
}

private fun curve(data:String) = PathParser().parsePathString(data).toPath()

// Coordinates use a 360 x 227 view box. Build the intricate paths once.
private object Illustration {
    val tower=curve("M212 197 V185 H219 V175 H226 V168 H230 L234 151 V138 L236 134 L240 90 H237 V84 H241 V74 H246 L253 40 L260 74 H265 V84 H269 V90 H266 L270 134 L272 138 V151 L276 168 H280 V175 H287 V185 H294 V197 Z")
    val facade=curve("M219 185 H287 M226 175 H280 M230 168 H276 M234 151 H272 M234 143 H272 M236 134 H270 M240 90 H266 M237 84 H269 M241 74 H265 M247 99 L245 125 H261 L259 99 Z M239 155 H267 L269 165 H237 Z")
    val cross=curve("M70 -18 L133 -18 L233 84 L314 -20 H392 L278 113 L386 242 H313 L230 151 L146 246 H64 L188 112 Z")
    val shard=curve("M60 -18 H97 L211 111 L68 251 H21 L165 111 Z")
    val petal=curve("M0 0 C-32 -5 -31 -31 -23 -32 Q-3 -34 0 0 Z")
    val star=Path().apply {
        for (i in 0..15) {
            val t=PI*i/8
            val r=if (i%2==0) 24.0 else 13.2
            val x=(cos(t)*r).toFloat()
            val y=(sin(t)*r).toFloat()
            if (i==0) moveTo(x,y) else lineTo(x,y)
        }
        close()
    }
    val ribbon=curve("M108 260 Q88 132 166 95 Q209 74 241 111 Q266 140 242 162 Q216 185 197 159 Q167 112 235 74 Q301 38 384 78")
    val dana = curve("M-30 140 C116 9 187 193 376 54 L386 258 H-30 Z")
    val smile = curve("M-10 180 C117 45 225 240 380 105 L380 248 H-10 Z")
    val strip = curve("M-15 70 L110 -12 H199 L-12 159 Z")
    val triangle = curve("M162 227 L310 0 H363 V229 Z")
    val seal by lazy { makeSeal() }

    private fun makeSeal() = Path().apply {
        repeat(7) { i ->
            for (n in 0..600) {
                val a = n * PI / 300
                val r = (82+6*i+9*sin(a*18+i*.7)).toFloat()
                val x = 254f+r*cos(a).toFloat()
                val y = 132f+r*sin(a).toFloat()
                if (n==0) moveTo(x,y) else lineTo(x,y)
            }
        }
    }
}

@androidx.compose.runtime.Composable
internal fun Modifier.faceArt(art:WalletArt,light:()->Float={0f}):Modifier {
    val resource=art.resource
    if(resource!=null) return laminate(art,light,style).paint(androidx.compose.ui.graphics.painter.BitmapPainter(walletTexture(resource)),
        sizeToIntrinsics=false,alignment=androidx.compose.ui.Alignment.TopCenter,
        contentScale=androidx.compose.ui.layout.ContentScale.Fit)
    return localArt(art,light,style.switchThumb)
}

private fun Modifier.localArt(art:WalletArt,light:()->Float,shine:Color) = drawWithCache {
    val w=size.width/360f
    val h=size.height/227f
    onDrawBehind {
        scale(w,h,pivot=Offset.Zero) {
            // Scale the coordinate system only. Explicit bounds keep fills
            // identical in a thumbnail and a full-size card.
            inset(0f,0f,size.width-360f,size.height-227f) {
                when (art) {
                    WalletArt.Tugu -> {
                        val gold=Color(0xffffd686)
                        drawRect(Brush.linearGradient(listOf(Color(0xff111219),Color(0xff342f29),Color(0xff100f10))))
                        for(i in 0..7) drawCircle(gold.copy(.14f),49f+i*10f,Offset(253f,122f),style=Stroke(.8f))
                        for(i in 0..71) rotate(5f*i,Offset(253f,122f)) {
                            drawLine(gold.copy(.38f),Offset(253f,17f),Offset(253f,if(i%3==0) 29f else 22f),1f)
                        }
                        drawPath(Illustration.tower,Brush.horizontalGradient(listOf(Color(0xffaa6d26),Color(0xffffe8ae),Color(0xffb57c34)),210f,294f))
                        drawPath(Illustration.facade,Color(0xff664421),style=Stroke(1.6f))
                        drawCircle(gold,4f,Offset(253f,36f))
                    }
                    WalletArt.Cross -> {
                        drawRect(Color(0xff101012))
                        drawPath(Illustration.cross,Brush.linearGradient(listOf(Color(0xffffc01a),Color(0xfffe6d07),Color(0xffb6250b)),Offset(175f,69f),Offset(248f,180f)))
                        drawPath(Illustration.shard,Color(0xff202127))
                        translate(47f,0f) { drawPath(Illustration.shard,Color(0xffffcf32),style=Stroke(1.8f)) }
                        for (n in 0..16) drawLine(Color.Black.copy(.29f),Offset(116f+4*n,-22f),Offset(341f+4*n,231f),1.25f)
                    }
                    WalletArt.Kawung -> {
                        drawRect(Brush.linearGradient(listOf(Color(0xff003c4c),Color(0xff016579),Color(0xff082638))))
                        for(y in -1..3) for (x in 0..5) translate(48f+x*69f,27f+y*69f) {
                            val gold=Color(0xffffdc95).copy(if(x<2) .16f else .74f)
                            for(i in 0..3) rotate(90f*i,Offset.Zero) {
                                drawPath(Illustration.petal,gold,style=Stroke(1.2f))
                                drawCircle(gold,3f,Offset(-14f,-18f))
                                drawLine(gold,Offset(-4f,-6f),Offset(-11f,-14f),1f)
                            }
                        }
                    }
                    WalletArt.Mosaic -> {
                        drawRect(Brush.linearGradient(listOf(Color(0xff014643),Color(0xff008783),Color(0xff034c52))))
                        for (y in -1..5) for (x in 0..7) translate(5f+48*x,17f+48*y) {
                            val gold=Color(0xffffc060).copy(if(x<3).14f else .75f)
                            drawPath(Illustration.star,gold,style=Stroke(1.2f))
                            rotate(22.5f,Offset.Zero) { drawPath(Illustration.star,Color.White.copy(.25f),style=Stroke(.75f)) }
                        }
                    }
                    WalletArt.Halo -> {
                        drawRect(Brush.radialGradient(listOf(Color(0xff996bec),Color(0xff3b1684),Color(0xff180c3d)),Offset(258f,138f),230f))
                        for (i in 0..14) drawCircle(Brush.linearGradient(listOf(Color(0xffd8b4ff),Color(0xff68daff),Color(0xff511090))),
                            43f+i*5.5f,Offset(264f-i*2,123f+i*2),style=Stroke(if(i==0) 8f else 1.35f))
                    }
                    WalletArt.Basket -> {
                        drawRect(Brush.verticalGradient(listOf(Color(0xff971d16),Color(0xffed4724),Color(0xffff8622))))
                        drawPath(Illustration.ribbon,Color(0xffbc2e1b),style=Stroke(51f))
                        drawPath(Illustration.ribbon,Brush.horizontalGradient(listOf(Color(0xffff7e49),Color(0xffffc55a),Color(0xffffebe6))),style=Stroke(30f))
                    }
                    WalletArt.Pocket -> {
                        drawRect(Color(0xffffbd15))
                        val t=light()
                        translate(-16f*t,5f*t) { drawPath(Illustration.triangle,Color(0xffea5b21)) }
                        drawCircle(Color(0xffff8322),125f,Offset(312f-24f*t,175f))
                        drawCircle(Color(0xff751e53),93f,Offset(334f+29f*t,189f-14f*t))
                        drawRoundRect(Color(0xffffdc43),Offset(-10f+11f*t,121f),Size(220f,150f),CornerRadius(63f))
                        drawCircle(Color(0xffffbc0f),42f,Offset(273f+39f*t,71f+9f*t),style=Stroke(18f))
                    }
                    WalletArt.Lagoon -> {
                        drawRect(Brush.linearGradient(listOf(Color(0xff064eac),Color(0xff0098ed)),Offset.Zero,Offset(280f,227f)))
                        drawCircle(Color(0xff8de9ff).copy(.18f),124f,Offset(304f,151f))
                        val t=light()
                        val crest=sin(t*PI).toFloat()
                        translate(0f,-21f*crest) { drawPath(Illustration.dana,Color(0xff42caff).copy(.71f)) }
                        rotate(10f*t,Offset(180f,145f)) {
                        drawPath(Illustration.smile,Color(0xffb6f3ff).copy(.62f))
                        translate(0f,19f+12f*crest) { drawPath(Illustration.smile,Color(0xff0775c7)) }
                        }
                        if(abs(t)>.01f) for(i in 1..3)drawCircle(shine.copy(.34f*abs(t)),(12+11*i)*abs(crest)+i*3f,
                            Offset(185f+134f*t,140f-28f*crest),style=Stroke(1.2f))
                    }
                    WalletArt.Pulse -> {
                        drawRect(Color(0xff042633))
                        val t=light()
                        translate(112f-28f*t,0f) { drawPath(Illustration.strip,Color(0xff093947)) }
                        for(j in 0..3) rotate(-25f,Offset(252f,127f)) {
                            drawRoundRect(if(j%2==0) Color(0xff00b5d5) else Color(0xff51e4e1),
                                Offset(151f+42*j+t*12f,if(j%2==0) 74f+t*21f else 34f-t*17f),Size(35f,202f),CornerRadius(22f))
                        }
                        drawRoundRect(Color(0xff122634),Offset(273f+24*t,92f),Size(104f,54f),CornerRadius(25f))
                        drawCircle(Color(0xff58e6ef),7f,Offset(300f+29*t,119f))
                    }
                    WalletArt.Cash -> {
                        drawRect(Brush.linearGradient(listOf(Color(0xff12443c),Color(0xff528b6c),Color(0xff133e39))))
                        drawPath(Illustration.seal,Color(0xffbdf6cd).copy(.5f),style=Stroke(.82f))
                        drawCircle(Color(0xffb9e4bd).copy(.48f),63f,Offset(254f,132f),style=Stroke(3f))
                        drawRoundRect(Color(0xffddedbd).copy(.46f),Offset(7f,7f),Size(346f,213f),CornerRadius(17f),style=Stroke(1f))
                    }
                    else -> error("Missing card image")
                }
                // Keep lettering legible across the bright illustration and foil.
                if(art!=WalletArt.Pocket) drawRect(Brush.horizontalGradient(
                    listOf(Color.Black.copy(.32f),Color.Transparent),endX=214f))
            }
        }
    }
}

// BCA uses a moving spectrum on the laminate. Mandiri catches a narrower
// brushed reflection with a second dark pass, like a pressed metal edge.
private fun Modifier.laminate(art:WalletArt,light:()->Float,s:Style)=drawWithCache {
    val w=size.width
    val h=size.height
    val spectrum=art.owner=="bca"
    val shadow=if(s.dark) s.actionText else s.text
    val colors=if(spectrum)listOf(Color.Transparent,Color(0xff66e9ff),Color(0xffae94ff),
        Color(0xffffc08b),Color(0xff89ffc6),Color.Transparent)
        else listOf(Color.Transparent,shadow,s.switchThumb,Color(0xffe2d5b6),Color.Transparent)
    val gloss=Brush.linearGradient(colors,Offset.Zero,Offset(w*.34f,h*.32f))
    val groove=Path()
    for(i in 1..60) {
        val y=h*i/61f
        groove.moveTo(0f,y)
        groove.lineTo(w,y)
    }
    val pattern=Path().apply {
        repeat(15) { i ->
            val r=w*(.027f+i*.0026f)
            addOval(Rect(center=Offset(w*.78f,h*.68f),radius=r))
        }
    }
    val line=Stroke(.6f*density)
    onDrawWithContent {
        drawContent()
        val tilt=light()
        val gain=abs(tilt)
        if(gain>.005f) {
            val x=w*(.33f+.83f*tilt)
            translate(x,0f) {
                drawRect(gloss,Offset(-x,0f),size,alpha=gain*(if(spectrum).54f else .42f))
            }
            if(spectrum) translate(tilt*w*.022f,0f) {
                drawPath(pattern,s.switchThumb.copy(.48f*gain),style=line)
            } else {
                drawPath(groove,s.switchThumb.copy(.085f*gain),style=line)
                translate(0f,1.1f*density) { drawPath(groove,shadow.copy(.14f*gain),style=line) }
            }
        }
    }
}
