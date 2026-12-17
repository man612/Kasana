package id.lajur.lab

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.*

// The lab draws these illustrations locally. There is no card number, identity,
// network affiliation or claim that a particular product is tied to the account.
internal enum class WalletArt(val key:String, val owner:String, val title:String) {
    Blue("paspor-blue","bca","Paspor Blue"),
    Gold("paspor-gold","bca","Paspor Gold"),
    Platinum("paspor-platinum","bca","Paspor Platinum"),
    Archipelago("archipelago","mandiri","Debit Platinum"),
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
    val body = curve("M-10 150 C28 152 25 112 64 115 S91 155 132 131 C164 112 172 68 221 79 C262 89 231 150 283 135 C303 129 306 108 293 85")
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
    val crest = curve("M235 117 Q219 60 253 41 L245 57 Q269 26 303 27 Q278 37 273 50 Q303 35 322 46 Q295 44 281 68 L296 65 L276 79 L294 80 L269 97 L281 108 L255 113 L249 139 Z")
    val snout = curve("M275 63 Q294 49 312 56 L299 61 Q303 71 297 76 L312 94 Q322 97 313 106 L302 106 L298 100 L279 96 L270 105 L283 91 L273 85 L258 91 L263 73 Z")
    val whorl = curve("M0 0 Q-4 -12 -23 -23 Q-4 -18 1 -9 L-2 -21 Q7 -12 6 -3")
    val dana = curve("M-30 140 C116 9 187 193 376 54 L386 258 H-30 Z")
    val smile = curve("M-10 180 C117 45 225 240 380 105 L380 248 H-10 Z")
    val strip = curve("M-15 70 L110 -12 H199 L-12 159 Z")
    val triangle = curve("M162 227 L310 0 H363 V229 Z")
    val islands = arrayOf(
        floatArrayOf(15f,74f,36f,76f,47f,89f,63f,95f,94f,121f,99f,147f,86f,145f,63f,126f,45f,105f,29f,93f),
        floatArrayOf(93f,151f,128f,155f,149f,161f,176f,161f,187f,169f,156f,170f,126f,163f,98f,160f),
        floatArrayOf(112f,102f,130f,103f,147f,91f,155f,73f,181f,68f,178f,87f,185f,98f,175f,110f,169f,126f,154f,141f,141f,135f,122f,135f),
        floatArrayOf(191f,110f,205f,93f,229f,96f,242f,87f,233f,101f,211f,100f,205f,111f,229f,108f,217f,119f,232f,139f,219f,145f,207f,121f,201f,146f,190f,148f),
        floatArrayOf(268f,110f,286f,101f,302f,118f,316f,106f,361f,132f,361f,174f,338f,160f,333f,145f,307f,127f,285f,129f),
        floatArrayOf(245f,124f,253f,121f,277f,127f,272f,134f,251f,130f),
        floatArrayOf(257f,84f,264f,96f,270f,92f,268f,112f,260f,103f),
        floatArrayOf(184f,167f,226f,162f,251f,156f,243f,166f,214f,170f,194f,174f),
        floatArrayOf(238f,177f,258f,167f,248f,177f,228f,185f)
    )
    val atlas = Path().apply {
        for (poly in islands) {
            for (v in 20..64) for (u in 3..124) {
                val x=u*2.9f
                val y=v*2.9f
                var inside=false
                var j=poly.size-2
                for (i in poly.indices step 2) {
                    val yi=poly[i+1]
                    val yj=poly[j+1]
                    if ((yi>y)!=(yj>y) && x < (poly[j]-poly[i])*(y-yi)/(yj-yi)+poly[i]) inside=!inside
                    j=i
                }
                if (inside) addOval(Rect(Offset(x,y),1.04f))
            }
        }
    }
    val seal=Path().apply {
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

private fun DrawScope.paspor(art:WalletArt) {
    val colors=when(art) {
        WalletArt.Gold -> listOf(Color(0xff715022),Color(0xffc2953a),Color(0xff8a5b21))
        WalletArt.Platinum -> listOf(Color(0xff151923),Color(0xff535f70),Color(0xff11141d))
        else -> listOf(Color(0xff024481),Color(0xff138fcd),Color(0xff015797))
    }
    drawRect(Brush.radialGradient(colors.reversed(),Offset(173f,119f),234f))
    val line=Color.White.copy(.64f)
    val pale=Color.White.copy(.26f)
    val fine=Stroke(1.25f,cap=StrokeCap.Round,join=StrokeJoin.Round)
    for (y in 0..9) for(x in 0..12) {
        val center=Offset(x*32f+(y%2)*16f,y*26f)
        drawArc(Color.White.copy(.095f),195f,155f,false,center-Offset(17f,14f),Size(34f,29f),style=Stroke(.7f))
    }
    drawPath(Illustration.body,Color.White.copy(.16f),style=Stroke(29f))
    for (i in -3..3) translate(0f,i*4.4f) { drawPath(Illustration.body,if (abs(i)==3) line else pale,style=fine) }
    listOf(54f to 105f,115f to 124f,150f to 101f,166f to 82f,190f to 70f,214f to 69f).forEach { (x,y) ->
        translate(x,y) { drawPath(Illustration.whorl,line,style=fine) }
    }
    drawPath(Illustration.crest,pale)
    drawPath(Illustration.crest,line,style=fine)
    for (i in 0..3) {
        val p=Path().apply { moveTo(246f+i*3,116f-i*4); quadraticTo(227f+9*i,75f,269f+i*5,44f) }
        drawPath(p,line,style=fine)
    }
    drawPath(Illustration.snout,colors[1])
    drawPath(Illustration.snout,line,style=Stroke(2f))
    drawCircle(line,3.2f,Offset(288f,72f))
    drawCircle(colors[0],1.4f,Offset(289f,72f))
    drawPath(curve("M301 97 C347 44 332 131 367 84 M302 100 Q347 131 327 156 M276 92 L279 116 L288 107 L301 110"),line,style=fine)
    drawPath(curve("M245 133 Q206 137 199 165 L183 159 M199 165 L196 179 M199 165 L211 176 M93 146 Q75 168 56 167 L44 160 M56 167 L50 179"),line,style=Stroke(3f))
}

internal fun Modifier.faceArt(art:WalletArt) = drawWithCache {
    val w=size.width/360f
    val h=size.height/227f
    onDrawBehind {
        scale(w,h,pivot=Offset.Zero) {
            // Scale the coordinate system only. Explicit bounds keep fills
            // identical in a thumbnail and a full-size card.
            inset(0f,0f,size.width-360f,size.height-227f) {
                when (art) {
                    WalletArt.Blue, WalletArt.Gold, WalletArt.Platinum -> paspor(art)
                    WalletArt.Archipelago -> {
                        drawRect(Brush.linearGradient(listOf(Color(0xff060608),Color(0xff373739),Color(0xff161618),Color(0xff08080a)),Offset.Zero,Offset(360f,135f)))
                        for (i in 0..112) drawLine(Color.White.copy(.038f),Offset(0f,2f*i),Offset(360f,2f*i),.7f)
                        drawPath(Illustration.atlas, Brush.horizontalGradient(listOf(Color(0xffc22a3a),Color(0xffff4042),Color(0xff9b1e35))))
                    }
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
                        drawPath(Illustration.triangle,Color(0xffea5b21))
                        drawCircle(Color(0xffff8322),125f,Offset(312f,175f))
                        drawCircle(Color(0xff751e53),93f,Offset(334f,189f))
                        drawRoundRect(Color(0xffffdc43),Offset(-10f,121f),Size(220f,150f),CornerRadius(63f))
                        drawCircle(Color(0xffffbc0f),42f,Offset(273f,71f),style=Stroke(18f))
                    }
                    WalletArt.Lagoon -> {
                        drawRect(Brush.linearGradient(listOf(Color(0xff064eac),Color(0xff0098ed)),Offset.Zero,Offset(280f,227f)))
                        drawCircle(Color(0xff8de9ff).copy(.18f),124f,Offset(304f,151f))
                        drawPath(Illustration.dana,Color(0xff42caff).copy(.71f))
                        drawPath(Illustration.smile,Color(0xffb6f3ff).copy(.62f))
                        translate(0f,19f) { drawPath(Illustration.smile,Color(0xff0775c7)) }
                    }
                    WalletArt.Pulse -> {
                        drawRect(Color(0xff042633))
                        translate(112f,0f) { drawPath(Illustration.strip,Color(0xff093947)) }
                        for(j in 0..3) rotate(-25f,Offset(252f,127f)) {
                            drawRoundRect(if(j%2==0) Color(0xff00b5d5) else Color(0xff51e4e1),
                                Offset(151f+42*j,if(j%2==0) 74f else 34f),Size(35f,202f),CornerRadius(22f))
                        }
                        drawRoundRect(Color(0xff122634),Offset(273f,92f),Size(104f,54f),CornerRadius(25f))
                        drawCircle(Color(0xff58e6ef),7f,Offset(300f,119f))
                    }
                    WalletArt.Cash -> {
                        drawRect(Brush.linearGradient(listOf(Color(0xff12443c),Color(0xff528b6c),Color(0xff133e39))))
                        drawPath(Illustration.seal,Color(0xffbdf6cd).copy(.5f),style=Stroke(.82f))
                        drawCircle(Color(0xffb9e4bd).copy(.48f),63f,Offset(254f,132f),style=Stroke(3f))
                        drawRoundRect(Color(0xffddedbd).copy(.46f),Offset(7f,7f),Size(346f,213f),CornerRadius(17f),style=Stroke(1f))
                    }
                }
                // Keep lettering legible across the bright illustration and foil.
                if(art!=WalletArt.Pocket) drawRect(Brush.horizontalGradient(
                    listOf(Color.Black.copy(.32f),Color.Transparent),endX=214f))
            }
        }
    }
}
