package lajur.studio

import androidx.compose.ui.text.platform.Font
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.*
import id.lajur.mobile.*

@OptIn(ExperimentalComposeUiApi::class)
class StudioTest {
    val res=File("../app/src/main/res")
    val fonts=FontFamily(listOf(400,500,600,700).map{Font(File(res,"font/jakarta$it.ttf"),FontWeight(it))})
    fun picture(name:String)=BitmapPainter(Image.makeFromEncoded(File(res,"drawable-nodpi/$name.png").readBytes()).toComposeImageBitmap())
    val toy=picture("kiri")
    val ink=picture("doodle")
    val travel=picture("travel")
    val catalog=sampleCards(listOf("paspor_blue","paspor_gold","paspor_platinum","mandiri_1","mandiri_2",
        "mandiri_3","mandiri_4","mandiri_5","mandiri_6").map {
        BitmapPainter(Image.makeFromEncoded(File(res,"drawable-nodpi/$it.webp").readBytes()).toComposeImageBitmap())
    })
    inner class Screen(val w:Int=390, val h:Int=844, fontSize:Float=1f, val scale:Float=2f, reduced:Boolean=false, blur:Boolean=true,initial:Destination=Destination.Accounts):AutoCloseable{
        val state=DashboardState().apply{navigate(initial)}
        val adapter=StudioAdapter(allowBackdrop=true)
        val scene=ImageComposeScene((w*scale).toInt(),(h*scale).toInt(),Density(scale,fontSize)){
            WithLajurStudio(adapter,StudioTheme(),reduced,state.motionStyle){
                StudioDashboard(state,fonts,toy,ink,travel,reduced,catalog,blur)
            }
        }
        var clock=0L
        fun frame(ms:Long=25):Image {
            clock+=ms
            Snapshot.sendApplyNotifications()
            return scene.render(clock*1000000)
        }
        fun settle(){repeat(3){frame()};repeat(4){frame(180)}}
        fun save(name:String){
            settle()
            File("build/$name.png").writeBytes(frame().encodeToData()!!.bytes)
        }
        fun send(type:PointerEventType,x:Float,y:Float){
            scene.sendPointerEvent(type,Offset(x*scale,y*scale),timeMillis=clock,type=PointerType.Touch)
            frame()
        }
        fun tap(x:Int,y:Int){
            send(PointerEventType.Press,x.toFloat(),y.toFloat())
            send(PointerEventType.Release,x.toFloat(),y.toFloat())
            settle()
        }
        fun swipe(start:Int,end:Int,y:Int=245){
            send(PointerEventType.Press,start.toFloat(),y.toFloat())
            for(step in 1..12)send(PointerEventType.Move,start+(end-start)*step/12f,y.toFloat())
            send(PointerEventType.Release,end.toFloat(),y.toFloat())
            settle()
        }
        override fun close(){scene.close()}
    }
    // Reproduce the demo with the same composables and pointer events as the interaction tests.
    private fun capture() {
        val dir=File("build/kaca").apply{mkdirs()}
        Screen().use { a->
            var n=0
            fun render(){
                a.frame(33).use { image->
                    image.encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG,97)!!.use { data->
                        File(dir,"${n++}.jpg").writeBytes(data.bytes)
                    }
                }
            }
            fun rest(count:Int)=repeat(count){render()}
            fun send(event:PointerEventType,x:Float,y:Float){
                a.scene.sendPointerEvent(event,Offset(x*a.scale,y*a.scale),timeMillis=a.clock,type=PointerType.Touch)
                render()
            }
            fun tap(x:Float,y:Float){
                send(PointerEventType.Press,x,y)
                rest(2)
                send(PointerEventType.Release,x,y)
            }
            fun slide(start:Float,end:Float){
                send(PointerEventType.Press,start,257f)
                for(i in 1..25){
                    val f=.5f-.5f*kotlin.math.cos(i*kotlin.math.PI.toFloat()/25)
                    send(PointerEventType.Move,start+(end-start)*f,257f)
                }
                send(PointerEventType.Release,end,257f)
                rest(17)
            }
            a.settle()
            rest(22)
            slide(330f,45f)
            assertEquals(1,a.state.page)
            slide(40f,326f)
            tap(350f,30f);rest(20)
            a.state.palette=Palette.Beam
            a.state.art=Art.Gem
            rest(12)
            a.state.back();rest(27)
            assertEquals(Palette.Beam,a.state.palette)
            assertEquals(Art.Gem,a.state.art)
            assertNull(a.state.panel)
            slide(320f,44f)
            tap(81f,446f);rest(33)
            assertEquals(Panel.Goal,a.state.panel)
            tap(34f,160f);rest(18)
            slide(50f,326f)
        }
    }
    @Test fun lighting(){
        if(System.getenv("LAJUR_FRAMES")=="1")capture()
        Screen().use { a->
            a.state.palette=Palette.Glass
            a.save("Glass")
            a.state.palette=Palette.Beam
            a.state.art=Art.Gem
            a.save("Beam")
            a.state.panel=Panel.Goal
            a.save("GemGoal")
            a.state.panel=Panel.Look
            a.save("LightSettings")
            a.state.panel=null
            a.state.navigate(Destination.Analysis)
            a.save("BeamChart")
        }
        Screen(scale=1f,blur=false).use { it.save("Fallback") }
    }
    @Test fun privacyRemovesArtworkAndReflection(){
        for(blurEnabled in listOf(false,true))Screen(scale=1f,blur=blurEnabled).use { a->
            a.state.privateMode=true
            a.settle()
            val hidden=a.frame().encodeToData()!!.bytes
            a.state.variants[0]=0
            a.state.variants[1]=2
            a.settle()
            assertContentEquals(hidden,a.frame().encodeToData()!!.bytes)
        }
    }
    @Test fun gallery(){
        Screen().use { a->
            a.state.palette=Palette.Neon
            for(art in Art.entries) {
                a.state.art=art
                a.save(art.name)
            }
            a.state.art=Art.Mix
            a.state.palette=Palette.Soft
            a.save("Soft")
            a.state.palette=Palette.Ink
            a.save("Ink")
            a.state.layout=ArrangementStyle.Stack
            a.save("Stack")
            a.state.layout=ArrangementStyle.Fan
            a.state.variants[0]=0
            a.state.variants[1]=1
            a.save("Blue")
            a.state.variants[0]=2
            a.state.variants[1]=3
            a.state.panel=Panel.Wallet
            a.save("BCA")
            a.state.bank=1
            a.save("Mandiri")
            a.state.panel=null
            a.state.art=Art.Graphic
            a.save("InkGraph")
            a.state.art=Art.Mix
            a.state.panel=Panel.Goal
            a.save("Goal")
            a.state.art=Art.Sketch
            a.save("GoalDoodle")
            a.state.art=Art.Mix
            a.state.panel=Panel.Look
            a.save("Options")
            a.state.panel=null
            a.state.navigate(Destination.Analysis)
            a.state.palette=Palette.Neon
            a.save("Summary")
            a.state.palette=Palette.Ink
            a.save("InkSummary")
            a.tap(194,293)
            a.save("Historic")
            assertEquals(3,a.state.month)
            a.swipe(200,348,293)
            assertEquals(6,a.state.month)
        }
        Screen(411,848,.85f,1.75f).use { it.save("MotoSize") }
    }
    @Test fun interactions(){
        Screen(scale=1f).use { a->
            a.settle()
            a.tap(350,31)
            assertEquals(Panel.Look,a.state.panel)
            a.state.back();a.settle()
            a.tap(294,31)
            assertTrue(a.state.privateMode)
            a.tap(294,31)
            assertFalse(a.state.privateMode)
            a.swipe(338,50)
            a.save("Swipe")
            assertEquals(1,a.state.page)
            a.swipe(40,334)
            assertEquals(0,a.state.page)
            a.tap(84,446)
            assertEquals(Panel.Goal,a.state.panel)
            a.tap(175,780)
            assertEquals(4000000L,a.state.saved)
            a.tap(30,200)
            assertNull(a.state.panel)
        }
    }
    @Test fun parallaxFollowsGestureAndRespectsReducedMotion() {
        for(reduced in listOf(false,true)) Screen(reduced=reduced).use { a->
            a.state.palette=Palette.Glass
            a.settle()
            a.send(PointerEventType.Press,318f,245f)
            for(i in 1..6) a.send(PointerEventType.Move,318f-i*19,245f)
            a.settle()
            val withMotion=a.frame().encodeToData()!!.bytes
            if(!reduced)File("build/Motion.png").writeBytes(withMotion)
            a.state.depth=false
            a.settle()
            val still=a.frame().encodeToData()!!.bytes
            assertEquals(reduced,withMotion.contentEquals(still))
            for(i in 6 downTo 0)a.send(PointerEventType.Move,318f-i*19,245f)
            a.send(PointerEventType.Release,318f,245f)
            a.settle()
            assertEquals(0,a.state.page)
        }
    }

    @Test fun paletteAndGraphicControls() {
        Screen(scale=1f).use { a->
            a.settle()
            assertEquals(Accent.Snow,a.state.accent)
            assertEquals(Palette.Ink,a.state.palette)
            a.tap(350,31)
            assertEquals(Panel.Look,a.state.panel)
            a.state.art=Art.Graphic
            a.state.palette=Palette.Beam
            a.state.back()
            a.settle()
            a.tap(273,797)
            assertTrue(a.state.summary)
            a.tap(40,293)
            assertEquals(0,a.state.month)
            a.tap(294,31)
            assertTrue(a.state.privateMode)
            a.tap(296,434)
            assertEquals(0,a.state.month)
        }
    }
    @Test fun walletGestures(){
        Screen(scale=1f).use { a->
            a.settle()
            a.tap(75,135)
            assertEquals(Panel.Wallet,a.state.panel)
            assertEquals(0,a.state.bank)
            a.tap(68,526)
            assertEquals(0,a.state.variants[0])
            a.tap(195,156)
            assertNull(a.state.panel)
            a.tap(282,136)
            assertEquals(Panel.Wallet,a.state.panel)
            assertEquals(1,a.state.bank)
            a.tap(313,611)
            assertEquals(ArrangementStyle.Stack,a.state.layout)
            a.tap(316,673)
            assertEquals(Figures.Regular,a.state.figures)
            a.tap(180,727)
            assertEquals(2,a.state.page)
            a.swipe(55,329,141)
            assertEquals(1,a.state.page)
            a.swipe(55,329,125)
            assertEquals(0,a.state.page)
            a.tap(344,209)
            assertEquals(Panel.Wallet,a.state.panel)
            a.state.back()
            a.settle()
            a.tap(294,31)
            assertTrue(a.state.privateMode)
            a.save("Private")
            a.tap(344,209)
            assertEquals(Panel.Wallet,a.state.panel)
            a.save("PrivatePanel")
        }
    }
    @Test fun linkedRecords(){
        val s=DashboardState()
        for(w in 0..6)for(account in 0..2) {
            s.month=w;s.source=account
            val all=s.expenses()
            for(icon in all.map { it.icon }.distinct()){
                s.drill(icon)
                assertEquals(all.filter{it.icon==icon},s.filtered())
                s.back()
                assertTrue(s.summary && !s.journal)
                assertEquals(w,s.month)
                assertEquals(account,s.source)
            }
        }
        s.add(-25000,1,"Teh",Symbol.Cup)
        s.drill(Symbol.Cup)
        s.query="teH"
        assertEquals("Teh",s.filtered().single().title)
        s.query="tidak ada"
        assertTrue(s.filtered().isEmpty())
    }
    @Test fun journey(){
        Screen(initial=Destination.Home).use { a->
            a.save("HomeUX")
            a.state.panel=Panel.Add;a.save("EntryUX")
            a.state.panel=Panel.Look;a.save("LookUX")
            a.state.panel=null;a.settle()
            a.tap(273,797)
            assertTrue(a.state.summary)
            a.save("AnalysisUX")
            a.tap(194,295)
            assertEquals(3,a.state.month)
            a.save("WeekUX")
            a.tap(120,566)
            assertTrue(a.state.journal && a.state.fromAnalysis)
            a.save("DrillUX")
            a.state.back();a.settle()
            assertTrue(a.state.summary && a.state.month==3)
            a.state.navigate(Destination.Home)
            a.state.navigate(Destination.Journal)
            a.save("JournalUX")
            a.state.query="kopi"
            a.save("SearchUX")
        }
    }
    @Test fun penPages(){
        Screen(initial=Destination.Home).use { a->
            fun show(name:String)=a.save("Pen"+name)
            show("Home")
            a.state.navigate(Destination.Accounts);show("Wallet")
            a.state.navigate(Destination.Journal);show("Journal")
            a.state.navigate(Destination.Analysis);show("Analysis")
            a.state.drill(Symbol.Cup);show("Food")
            a.state.selection=a.state.filtered().first()
            a.state.panel=Panel.Detail;show("Detail")
            a.state.panel=Panel.Add;show("Form")
            a.state.panel=Panel.Look;show("Look")
            a.state.panel=null;a.state.back()
            a.state.metric=2;show("Flow")
            a.state.navigate(Destination.Home)
            a.state.light=true;show("Light")
        }
        Screen(320,690,1.15f,1f,initial=Destination.Home).use {a->
            a.save("PenNarrow")
            a.state.navigate(Destination.Journal);a.save("PenSmallList")
            a.state.panel=Panel.Add;a.save("PenSmallEntry")
        }
    }
    @Test fun balancesAndTransfers(){
        val s=DashboardState()
        assertEquals(12430000L,s.total(0))
        assertEquals(8250000L,s.total(1))
        assertEquals(4180000L,s.total(2))
        assertEquals(3435000L,-s.expenses().sumOf{it.value})
        s.navigate(Destination.Analysis)
        s.drill(Symbol.Cup)
        assertEquals(4,s.filtered().size)
        assertEquals(-985000L,s.filtered().sumOf{it.value})
        s.month=3;s.source=2;s.back()
        assertTrue(s.summary && s.month==6 && s.source==0)
        s.add(-500000,1,transferTo=2)
        assertEquals(12430000L,s.total(0))
        assertEquals(7750000L,s.total(1))
        assertEquals(4680000L,s.total(2))
        assertEquals(3435000L,-s.expenses().sumOf{it.value})
        assertEquals(5000000L,s.income().sumOf{it.value})
        s.filter=3
        assertEquals(0L,s.filtered().single().signed(0))
        s.undo()
        assertTrue(s.filtered().isEmpty())
        assertEquals(8250000L,s.total(1))
        assertFailsWith<IllegalArgumentException>{s.add(-1,1,transferTo=1)}
    }
    @Test fun totals(){
        val s=DashboardState()
        val prev=s.total(0)
        s.add(-999999999,1)
        assertEquals(prev-999999999,s.total(0))
        assertEquals(s.total(0),s.total(1)+s.total(2))
        assertFailsWith<IllegalArgumentException>{s.add(0L,1)}
        assertEquals("−Rp9.223.372.036.854.775.808",money(Long.MIN_VALUE))
    }
}
