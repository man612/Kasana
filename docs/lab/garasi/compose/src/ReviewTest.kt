package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.*

private val dir = File(requireNotNull(System.getenv("REVIEW")))
private val captures = File(requireNotNull(System.getProperty("lajur.previews")))

internal class Studio {
    val catalog=ZipFile(System.getenv("GARAGE_CATALOG"))
    val photos=mutableMapOf<String,ImageBitmap>()
    fun image(id:String)=photos.getOrPut(id){
        (if(id.startsWith("zoom-")) BitmapFactory.decodeFile(File(captures,"$id.png").path)
         else catalog.getInputStream(catalog.getEntry("$id.png")).use{BitmapFactory.decodeStream(it)}).asImageBitmap()
    }
    var frame by mutableIntStateOf(33)
    var mode by mutableStateOf("widget")
    var layer by mutableIntStateOf(4)
    var power by mutableFloatStateOf(3.5f)
    var hide by mutableStateOf(false)
    var choice by mutableIntStateOf(0)
    var tint by mutableStateOf(Color.Transparent)
    var tab by mutableIntStateOf(0)
    var show by mutableStateOf(true)
    var depth by mutableFloatStateOf(0f)
    @Composable fun Main(){
        CompositionLocalProvider(LocalStyle provides remember{Style(true,false)}){
            Box(Modifier.fillMaxSize().background(day)){
                when(mode){
                    "widget"->Home()
                    "sheet"->Sheet()
                    "controls"->Controls()
                    "keys"->Keys()
                    "list","empty","multi"->key(mode){VehicleListExample(mode,::image)}
                    "form","focus","menu","date","invalid","blank","confirm","discard"->key(mode){VehicleFormExample(mode,image("y33"))}
                    "settings","delete","undo"->key(mode){SettingsExample(mode,image("y33"))}
                    else->Image(image(mode),null,Modifier.fillMaxSize())
                }
            }
        }
    }
    @Composable fun Home(){
        Column(Modifier.fillMaxSize().padding(horizontal=19.dp)){
            Spacer(Modifier.height(29.dp))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Txt("Garasi",28,white,730)
                    Txt("4 kendaraan   /   15 Des 2026",13,ash,500)
                }
                GarageActionIcon(R.drawable.garage_plus,"Tambah",primary=true){}
            }
            Spacer(Modifier.height(23.dp))
            GarageAssetCard(image("y$frame"),"Motor kampus","Yamaha Fazzio",2025,
                "Rp18.750.000",82,power,layer,hide,onEdit={},onExpand={},onSpin={frame=frame%36+1}){hide=!hide}
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().clip(SoftCorner(43.dp)).background(graphite).weave(90.dp,.027f).padding(horizontal=15.dp,vertical=5.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.weight(1f)){Txt("Aset lain",15,snow,730)}
                    GaragePillTabs(listOf("Nilai kini","Sejak beli"),tab,"basis"){tab=it}
                }
                val values=listOf(Triple("vario","Motor harian","17.250.000"),Triple("mpv","Mobil keluarga","198.000.000"),Triple("bp1","Sepeda lipat","3.950.000"))
                values.forEachIndexed{i,(id,title,price)->
                    if(i>0)Box(Modifier.fillMaxWidth().height(.65.dp).background(white.copy(.1f)))
                    Row(Modifier.fillMaxWidth().height(52.dp),verticalAlignment=Alignment.CenterVertically){
                        Image(image(id),null,Modifier.size(56.dp,45.dp))
                        Spacer(Modifier.width(9.dp))
                        Box(Modifier.weight(1f)){Txt(title,13,white)}
                        Txt(if(hide)"••••••" else if(tab==1)when(id){"vario"->"−Rp6.750.000";"mpv"->"−Rp77.000.000";else->"−Rp1.250.000"} else "Rp$price",13,white,600,true)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                Txt("Total kendaraan",14,ash)
                Txt(if(hide)"••••••" else "Rp237.950.000",19,white,600,true)
            }
            Primary("Lihat detail",R.drawable.garage_arrow_up_right,true)
            Spacer(Modifier.height(26.dp))
        }
    }
    @Composable fun Sheet(){
        val progress by animateFloatAsState(if(show)1f else 0f,tween(320,easing=garageEase),label="Lembar")
        Image(image("zoom-detail"),null,Modifier.fillMaxSize().blur((6*progress).dp))
        Box(Modifier.fillMaxSize().background(ink.copy(.35f*progress)))
        GarageHistoryPreview(image("vario"),"Motor harian","Honda Vario 125",2024,
            17250000L,"28,1%","15 Des 2026","15 Mar 2025","Rp17.250.000","Rp24.000.000",
            progress,power,layer,tint,onDetail={},onDismiss={show=false},onEdit={})
    }
    @Composable fun Heading(t:String,s:String){
        Spacer(Modifier.height(35.dp));Txt(s,13,sky)
        Spacer(Modifier.height(3.dp));Txt(t,31,white,730);Spacer(Modifier.height(25.dp))
    }
    @Composable fun Controls(){
        Column(Modifier.fillMaxSize().background(Color(0xff0e1014)).padding(horizontal=19.dp)){
            Heading("Kontrol","Lajur.   /   01")
            Column(Modifier.fillMaxWidth().reviewSurface(42).padding(17.dp)){
                Txt("Aksi utama",13,fog)
                Spacer(Modifier.height(13.dp))
                Primary("Simpan nilai",R.drawable.garage_check)
                Spacer(Modifier.height(10.dp))
                Primary("Simpan nilai",R.drawable.garage_check,enabled=false)
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    GarageActionIcon(R.drawable.garage_x,"Tutup")
                    GarageActionIcon(R.drawable.garage_camera,"Foto")
                    GarageActionIcon(R.drawable.garage_undo_2,"Urungkan",enabled=false)
                    GarageActionIcon(R.drawable.garage_eye,"Lihat")
                    GarageActionIcon(R.drawable.garage_plus,"Tambah",true)
                }
            }
            Spacer(Modifier.height(13.dp))
            Column(Modifier.fillMaxWidth().reviewSurface(42).padding(17.dp)){
                Txt("Pilihan",13,fog)
                Spacer(Modifier.height(8.dp))
                listOf("Sembunyikan nominal","Tampilkan proyeksi","Ingat pilihan").forEachIndexed{i,title->
                    Row(Modifier.fillMaxWidth().height(53.dp),verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.weight(1f)){Txt(title,14,if(i==2)fog else white)}
                        Box(Modifier.alpha(if(i==2).4f else 1f)){SmallToggle(if(i==0)hide else i==1,i!=2,"opt$i",title){if(i==0)hide=!hide}}
                    }
                    if(i!=2)Box(Modifier.fillMaxWidth().height(.6.dp).background(white.copy(.12f)))
                }
            }
            Spacer(Modifier.height(13.dp))
            Column(Modifier.fillMaxWidth().reviewSurface(42,tint=garageTints[choice]).padding(16.dp)){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Txt("Warna studio",13,mist);Txt(garagePaintNames[choice],13,snow,730)
                }
                Spacer(Modifier.height(12.dp))
                PaintOptions(choice){choice=it}
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().clip(SoftCorner(31.dp)).background(graphite).padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.weight(1f)){Txt("4 kendaraan",15,snow,730)}
                GaragePillTabs(listOf("Nilai kini","Sejak beli"),tab,"basis"){tab=it}
            }
        }
    }
    @Composable fun Keys(){
        Column(Modifier.fillMaxSize().background(Color(0xff0e1014)).padding(horizontal=19.dp)){
            Heading("Input nominal","Lajur.   /   02")
            Column(Modifier.fillMaxWidth().reviewSurface(45).padding(17.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Txt("Penyesuaian nilai",13,fog)
                Spacer(Modifier.height(7.dp))
                GarageAmount(18000000L,40f,snow)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    GarageActionIcon(R.drawable.garage_minus,"Kurangi")
                    Canvas(Modifier.weight(1f).height(50.dp)){
                        for(i in -16..16){
                            val x=center.x+i*size.width/34
                            val dy=(if(i%5==0)12 else if(i%2==0)8 else 5).dp.toPx()
                            drawLine(fog.copy((1-abs(i)/17f)*.9f),Offset(x,center.y-dy),Offset(x,center.y+dy),1.dp.toPx(),StrokeCap.Round)
                        }
                        drawLine(sky,Offset(center.x,5.dp.toPx()),Offset(center.x,size.height-5.dp.toPx()),2.dp.toPx(),StrokeCap.Round)
                    }
                    GarageActionIcon(R.drawable.garage_plus,"Tambah")
                }
                Spacer(Modifier.height(12.dp))
                for(i in 0..3){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                        for(j in 0..2){
                            val k=i*3+j
                            val d=if(k==4)depth else 0f
                            Box(Modifier.weight(1f).height(53.dp).garageKey(sky,k==9||k==11,d>.3f,d),Alignment.Center){
                                if(k==11)GarageIcon(R.drawable.garage_delete,sky,21)
                                else Txt(if(k==9)"000" else if(k==10)"0" else (k+1).toString(),22,if(k==9)sky else if(d>.5f)ink else white,500,true)
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                }
                Spacer(Modifier.height(10.dp))
                Primary("Simpan nilai",R.drawable.garage_check)
            }
            Spacer(Modifier.height(13.dp))
            Column(Modifier.fillMaxWidth().reviewSurface(36).padding(17.dp)){
                Txt("Nominal disamarkan",12,fog)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Txt("••••••",19);GarageIcon(R.drawable.garage_eye_off,sky,22)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().reviewSurface(36).padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.size(40.dp).garageFace(sky.copy(.13f),.21f),Alignment.Center){GarageIcon(R.drawable.garage_circle_check,sky,21)}
                Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Txt("Nilai tersimpan",14);Txt("Kas tetap",12,fog,500)}
                Txt("Urungkan",13,sky,730)
            }
        }
    }
}
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application=RenderBookApplication::class,sdk=[35],qualifiers="in-rID-w390dp-h844dp-port-night-xxhdpi")
class ReviewTest {
    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-night-xhdpi") fun finishes(){
        var reduced by mutableStateOf(false)
        ui.runOnIdle {ui.activity.setContent {
            CompositionLocalProvider(LocalStyle provides remember{Style(true,false)},LocalReducedMotion provides reduced){FinishStudy()}
        }}
        capture("motionStart")
        val right=ui.onNodeWithTag("pair01")
        val left=ui.onNodeWithTag("pair00")
        val sw=ui.onNodeWithTag("example0")
        left.assertIsSelected().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        right.assertIsNotSelected()
        sw.assertIsOff().assertHeightIsAtLeast(48.dp)
        ui.onNodeWithTag("example2").assertIsNotEnabled()
        ui.mainClock.autoAdvance=false
        var index=0
        fun frames(n:Int){
            repeat(n){
                ui.mainClock.advanceTimeBy(32)
                capture("motion/"+(index++).toString().padStart(3,'0'))
            }
        }
        try {
            frames(1)
            right.performClick();frames(16)
            right.assertIsSelected();left.assertIsNotSelected()
            sw.performClick();frames(17);sw.assertIsOn()
            ui.onNodeWithTag("class2").performClick();frames(16)
            ui.onNodeWithTag("class2").assertIsSelected()
            capture("motionEnd")
            left.performClick();sw.performClick();frames(17)
            left.assertIsSelected();sw.assertIsOff()
        }finally{ui.mainClock.autoAdvance=true}
        ui.runOnIdle{reduced=true}
        right.performClick();sw.performClick()
        right.assertIsSelected();sw.assertIsOn()
        capture("reduced")
    }
    /** Exercise actual Compose callbacks. Only the synthetic ledger is simulated. */
    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
    fun componentMotion(){
        val studio=Studio().apply{mode="form"}
        ui.runOnIdle {ui.activity.setContent { studio.Main() }}
        ui.waitForIdle()
        var index=0
        fun advance(count:Int) {
            repeat(count) {
                ui.mainClock.advanceTimeBy(32)
                capture("interactions/"+(index++).toString().padStart(4,'0'))
            }
        }
        fun tap(tag:String,count:Int){
            val control=ui.onNodeWithTag(tag)
            control.performTouchInput{down(center)}
            advance(4)
            control.performTouchInput{up()}
            advance(count)
        }
        ui.mainClock.autoAdvance=false
        try {
            advance(17)
            tap("kind1",15)
            tap("kind0",14)
            tap("type",24)
            tap("type2",22)
            ui.onNodeWithText("Nilai manual").assertExists()
            tap("date",23)
            tap("day8",22)
            ui.onNodeWithText("8 Des 2026").assertExists()
            tap("action-Simpan perubahan",27)
            tap("answer0",14)
            ui.onNodeWithTag("answer1").assertDoesNotExist()
            tap("action-Simpan perubahan",16)
            tap("answer1",22)
            ui.onNodeWithText("Tersimpan").assertExists()
            ui.runOnIdle{studio.mode="settings"}
            advance(18)
            tap("method2",16)
            tap("toggle1",21)
            ui.onNodeWithTag("toggle1").assertIsOn()
            tap("erase",23)
            ui.onAllNodesWithText("Rp18.750.000",substring=true).assertCountEquals(0)
            ui.onNodeWithText("••••••").assertIsDisplayed()
            tap("answer1",19)
            tap("undo",16)
            ui.onNodeWithTag("erase").assertIsDisplayed()
        } finally {ui.mainClock.autoAdvance=true;studio.catalog.close()}
    }

    @Test fun identity(){
        val s=Studio()
        val bg=BitmapFactory.decodeFile(File(dir,"Garasi.png").path).asImageBitmap()
        val old=Identity("Motor kampus","Yamaha Fazzio","2025","12580")
        var result:Identity?=null
        var closed=0
        ui.runOnIdle {ui.activity.setContent {
            CompositionLocalProvider(LocalStyle provides remember{Style(true,false)}) {
                Box(Modifier.fillMaxSize().background(day)){
                    Image(bg,null,Modifier.fillMaxSize().blur(4.dp))
                    IdentitySheet(old,s.image("y33"),2026,{closed++}, {result=it})
                }
            }
        }}
        val button=ui.onNodeWithTag("action-Simpan perubahan")
        val name=ui.onNodeWithTag("nama")
        button.assertIsNotEnabled()
        val close=ui.onNodeWithContentDescription("Tutup")
        close.assertHasClickAction().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        capture("awal")
        name.performClick()
        name.performTextClearance()
        name.performTextInput("Fazzio kampus")
        name.assertIsFocused()
        button.assertIsEnabled()
        capture("aktif")
        val year=ui.onNodeWithTag("tahun")
        year.performClick()
        year.performTextReplacement("2030")
        button.assertIsNotEnabled()
        capture("koreksi")
        year.performTextReplacement("2027")
        button.assertIsEnabled()
        ui.onNodeWithTag("jarak").performTextReplacement("10000001")
        button.assertIsNotEnabled()
        year.performTextReplacement("2025")
        ui.onNodeWithTag("jarak").performClick().performTextReplacement("12860")
        capture("angka")
        button.performClick()
        close.performClick()
        ui.runOnIdle{assertEquals(1,closed)}
        s.catalog.close()
        ui.runOnIdle{assertEquals(Identity("Fazzio kampus","Yamaha Fazzio","2025","12860"),result)}
    }
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private fun capture(name:String) {
        ui.waitForIdle()
        val window=ui.activity.window
        val view=window.decorView
        val shot=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
        val done=java.util.concurrent.atomic.AtomicInteger(-1)
        ui.runOnIdle {android.view.PixelCopy.request(window,shot,{done.set(it)},android.os.Handler(android.os.Looper.getMainLooper()))}
        ui.waitUntil(10000){done.get()!=-1}
        assertEquals(android.view.PixelCopy.SUCCESS,done.get())
        assertTrue(shot.width in listOf(390,780,1170))
        val file=File(dir,"$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use{shot.compress(Bitmap.CompressFormat.PNG,100,it)}
        shot.recycle()
    }
    @Test fun vehicleJourney(){
        val studio=Studio()
        var recorded:JourneyDraft?=null
        var count=0
        var exited=false
        fun node(tag:String)=ui.onNodeWithTag(tag)
        fun tap(tag:String){node(tag).performClick();ui.waitForIdle()}
        fun shot(name:String){node("next").assertIsDisplayed();capture("journey/"+name)}
        try{
            ui.runOnIdle{ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides remember{Style(true,false)}){
                    VehicleJourney(studio::image,exit={exited=true}){recorded=it;count++}
                }
            }}
            shot("identity")
            tap("turn");shot("angle")
            repeat(5){tap("turn")}
            tap("kind");shot("types");tap("kind")
            node("year").performTextReplacement("2099")
            node("next").assertIsNotEnabled();shot("invalid")
            node("year").performTextReplacement("2025")
            tap("next");shot("value")
            ui.onNodeWithText("16.675.342",substring=true).assertIsDisplayed()
            tap("date")
            node("next").assertDoesNotExist()
            node("calendar-apply").assertIsDisplayed()
            val day=node("calendar-2025-03-15").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(day.bottom < node("calendar-apply").fetchSemanticsNode().boundsInRoot.top)
            capture("journey/calendar")
            tap("calendar-2025-03-15")
            node("cost").performTextReplacement("25000000")
            ui.onAllNodesWithText("16.675.342",substring=true).assertCountEquals(0)
            node("cost").performTextReplacement("23500000")
            tap("preset");shot("methods")
            node("choose-manual").performScrollTo().performClick()
            node("current").performTextInput("18750000")
            shot("manual")
            tap("next");shot("manual-review")
            tap("edit-money")
            node("current").assertTextContains("18.750.000")
            tap("preset");node("choose-class-default").performScrollTo().performClick()
            tap("next");shot("review")
            tap("next");shot("saved");tap("next")
            assertTrue(exited)
            assertEquals(1,count)
            val draft=requireNotNull(recorded)
            assertEquals(23500000L,draft.purchase.value)
            assertEquals(vehicleValue(draft.purchase,java.time.LocalDate.of(2026,12,15)),draft.current)
        }finally{studio.catalog.close()}
    }

    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
    fun vehicleJourneyNarrow(){
        val studio=Studio()
        try{
            ui.runOnIdle{ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides remember{Style(true,false)},LocalReducedMotion provides true,
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f,1.5f)){
                    Box(Modifier.size(320.dp,640.dp)){
                        VehicleJourney(studio::image,lite=true,exit={}){}
                    }
                }
            }}
            ui.onNodeWithTag("model").performScrollTo().performTextReplacement("Lain")
            ui.onNodeWithText("Belum ada foto katalog").performScrollTo().assertIsDisplayed()
            ui.onNodeWithTag("registration").performScrollTo().assertIsDisplayed()
            ui.onNodeWithTag("next").assertIsDisplayed().performClick()
            ui.onNodeWithTag("cost").performScrollTo().assertIsDisplayed()
            ui.onNodeWithTag("next").assertIsDisplayed()
        } finally{studio.catalog.close()}
    }

    @Test fun materialDirection(){
        val studio=Studio()
        var finish by mutableStateOf(GarageFinish.Original)
        var page by mutableStateOf("form")
        var light by mutableStateOf(false)
        try {
            ui.runOnIdle {ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides remember{Style(true,false)},LocalReducedMotion provides light){
                    Box(Modifier.fillMaxSize().garageGround(finish,light)){
                        key(page){VehicleFormExample(page,studio.image("y33"),finish,light)}
                    }
                }
            }}
            fun shot(state:String){
                ui.runOnIdle{page=state}
                ui.onNodeWithTag("name").assertIsDisplayed()
                capture("material/"+finish.name+"-"+state+if(light)"-light" else "")
            }
            for(candidate in GarageFinish.entries){
                ui.runOnIdle{finish=candidate}
                shot("form")
                ui.onNodeWithTag("action-Simpan perubahan").assertIsEnabled()
                shot("blank")
                ui.onNodeWithTag("action-Simpan perubahan").assertIsNotEnabled()
            }
            shot("focus")
            shot("invalid")
            ui.onNodeWithTag("action-Simpan perubahan").assertIsNotEnabled()
            shot("menu")
            ui.onNodeWithTag("type2").performClick()
            ui.onNodeWithText("Nilai manual").assertExists()
            ui.runOnIdle{light=true}
            shot("form")
        } finally {studio.catalog.close()}
    }

    @Test fun finishesZoom(){
        ui.runOnIdle{ui.activity.setContent{
            CompositionLocalProvider(LocalStyle provides remember{Style(true,false)}){FinishStudy()}
        }}
        capture("study")
        ui.onNodeWithTag("pair01").performClick()
        ui.onNodeWithTag("example0").performClick()
        ui.onNodeWithTag("class2").performClick()
        capture("study2")
    }
    @Test fun library(){
        val s=Studio()
        s.mode="list"
        ui.runOnIdle {ui.activity.setContent { s.Main() }}
        fun hit(t:String){ui.onNodeWithTag(t).performClick();ui.waitForIdle()}
        fun sample(page:String){ui.runOnIdle{s.mode=page};capture(page)}
        capture("list")
        hit("filter1")
        ui.onNodeWithTag("row2").assertDoesNotExist()
        capture("filter")
        sample("multi");hit("row2");ui.onNodeWithTag("row2").assertIsOn()
        sample("empty");hit("clear");ui.onNodeWithTag("row0").assertExists()
        sample("blank");ui.onNodeWithTag("action-Simpan perubahan").assertIsNotEnabled()
        ui.onNodeWithTag("name").performTextInput("Motor kampus")
        ui.onNodeWithTag("name").assertTextContains("Motor kampus")
        sample("form");hit("action-Simpan perubahan");capture("confirm")
        hit("answer0");hit("action-Simpan perubahan");hit("answer1")
        ui.onNodeWithText("Tersimpan").assertExists()
        capture("saved");sample("discard");hit("answer0")
        sample("focus");sample("form");hit("type");capture("menu");hit("type2")
        ui.onNodeWithText("Nilai manual").assertExists();hit("kind2");ui.onNodeWithTag("kind2").assertIsSelected();capture("category")
        sample("invalid");sample("focus");sample("date");hit("day8")
        ui.onNodeWithText("8 Des 2026").assertExists()
        sample("settings");hit("method2");ui.onNodeWithTag("method2").assertIsSelected()
        hit("erase");capture("delete");hit("answer0")
        hit("erase");hit("answer1");capture("undo");hit("undo")
        ui.onNodeWithTag("erase").assertExists()
        s.catalog.close()
    }
    @Test fun render(){
        val s=Studio()
        ui.runOnIdle { ui.activity.setContent { s.Main() } }
        capture("widget")
        ui.onNodeWithTag("basis1").performClick();ui.waitForIdle();capture("basis")
        ui.onNodeWithTag("basis0").performClick();ui.waitForIdle()
        s.power=2f;capture("round");s.power=3.5f
        for(i in 0..3){s.layer=i;capture("layer$i")};s.layer=4
        s.mode="sheet";capture("sheet")
        s.tint=garageTints[0];capture("blue")
        s.tint=garageTints[2];capture("copper")
        s.tint=garageTints[3];capture("iris")
        s.mode="controls";capture("controls")
        listOf("Tutup","Foto","Urungkan","Lihat","Tambah").forEach {
            val button=ui.onNodeWithContentDescription(it)
            button.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            if(it=="Urungkan") button.assertIsNotEnabled() else button.assertIsEnabled()
        }
        ui.onNodeWithTag("opt0").performClick()
        ui.onNodeWithTag("tone2").performClick()
        ui.onNodeWithTag("opt0").assertIsOn()
        ui.onNodeWithTag("opt2").assertIsNotEnabled()
        capture("active")
        s.mode="keys";capture("keys");s.depth=1f;capture("pressed")
        s.catalog.close()
    }

    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-night-xhdpi")
    fun frames(){
        val s=Studio()
        ui.runOnIdle {ui.activity.setContent { s.Main() }}
        ui.waitForIdle()
        var counter=0
        fun shoot(){
            ui.mainClock.advanceTimeByFrame()
            capture("frames/"+(counter++).toString().padStart(3,'0'))
        }
        ui.mainClock.autoAdvance=false
        try {
            repeat(37){s.frame=(32+it)%36+1;shoot()}
            s.show=false;s.mode="sheet";ui.mainClock.advanceTimeBy(48);shoot()
            s.show=true;repeat(24){shoot()}
            s.show=false;repeat(24){shoot()}
            s.mode="controls";ui.mainClock.autoAdvance=true;ui.waitForIdle()
            ui.onNodeWithTag("opt0").assertIsOff()
            ui.mainClock.autoAdvance=false;shoot()
            ui.onNodeWithTag("opt0").performClick()
            repeat(23){shoot()}
            s.choice=2
            repeat(25){shoot()}
            ui.onNodeWithTag("basis1").performClick()
            repeat(33){shoot()}
            s.mode="keys";ui.mainClock.autoAdvance=true;ui.waitForIdle();ui.mainClock.autoAdvance=false;repeat(13){s.depth=sin(it*PI/12).toFloat();shoot()}
            s.mode="form";ui.mainClock.autoAdvance=true;ui.waitForIdle();ui.mainClock.autoAdvance=false
            val save=ui.onNodeWithTag("action-Simpan perubahan")
            shoot()
            save.performTouchInput{down(center)}
            repeat(13){shoot()}
            save.performTouchInput{up()}
            repeat(16){shoot()}
            ui.onNodeWithTag("answer1").assertExists()
            assertEquals(211,counter)
        } finally {ui.mainClock.autoAdvance=true;s.catalog.close()}
    }
}
