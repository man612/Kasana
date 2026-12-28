package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

class GarageMotionTest {
    @Test fun directionAndSettling(){
        assertEquals(0,studioDirection(11f,1800f,390f))
        assertEquals(0,studioDirection(-150f,810f,390f))
        assertEquals(1,studioDirection(-91f,0f,390f))
        assertEquals(-1,studioDirection(25f,850f,390f))
        val normal=StudioSpring(180f,-530f)
        val fast=StudioSpring(180f,-530f)
        repeat(12){ normal.advance(1f/60);fast.advance(1f/120);fast.advance(1f/120) }
        assertEquals(normal.x,fast.x,.01f)
        repeat(60){normal.advance(1f/60)}
        assertTrue(normal.advance(.01f))
    }
    @Test fun currency(){
        assertEquals("18000000",garageDigits("Rp18.000.000,00",false))
        assertEquals("0",garageDigits("0",false))
        assertNull(garageDigits("12,34",false))
        assertNull(garageDigits("1000000000000",false))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application=RenderBookApplication::class,sdk=[35],qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
class GarageTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val model get()=ui.activity.model
    private val book get()=requireNotNull(model.state.value.ledger)
    private fun hit(tag:String) {ui.onNodeWithTag(tag).performClick();ui.waitForIdle()}
    private fun shot(name:String) {
        ui.waitForIdle()
        ui.runOnIdle {
            val root=ui.activity.window.decorView
            val bitmap=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            val file=File(requireNotNull(System.getProperty("lajur.previews")),"garage-$name.png")
            file.parentFile!!.mkdirs()
            file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
    }
    private fun open(loadPack:Boolean=true){
        ui.waitUntil(20000){model.state.value.firstRun}
        val pack=System.getenv("GARAGE_CATALOG").takeIf{loadPack}
        if(pack!=null)File(pack).inputStream().use{installGarageCatalog(ui.activity,it)}
        ui.runOnIdle{model.exploreSample()}
        ui.waitUntil(20000){model.state.value.ledger!=null}
        ui.runOnIdle{model.update{copy(panel=Panel.Inventory,english=false)}}
        if(pack!=null)ui.waitUntil(10000){model.garageMedia.cached("vario")!=null && model.garageMedia.cached("y33")!=null}
        ui.waitForIdle()
    }
    /** Optional offline animation inspection. Only synthetic records and registered artwork. */
    @Test fun nativeFrames(){
        org.junit.Assume.assumeTrue(System.getenv("GARAGE_FRAMES")=="1" && System.getenv("GARAGE_CATALOG")!=null)
        open()
        var frame=0
        fun advance(count:Int){
            repeat(count){
                ui.mainClock.advanceTimeBy(32)
                shot("motion/"+(frame++).toString().padStart(4,'0'))
            }
        }
        fun press(tag:String,count:Int) {
            ui.onNodeWithTag(tag).performClick()
            advance(count)
        }
        ui.mainClock.autoAdvance=false
        try {
            advance(24)
            press("garage-scene-1",28)
            press("garage-scene-2",27)
            press("garage-scene-0",28)
            press("vehicle-cost",20)
            press("garage-now",17)
            press("studio-demo-bike",30)
            press("garage-palette",14)
            press("paint-2",21)
            press("paint-1",20)
            press("garage-color-cancel",16)
            repeat(12){press("garage-next",3)}
            press("garage-chart",26)
            press("garage-today",15)
            press("garage-chart",16)
            press("vehicle-override",22)
            for(k in listOf("1","8","000","000"))press("garage-key-$k",7)
            advance(12)
            ui.onNodeWithTag("vehicle-override-save").performClick()
            ui.waitUntil(20000){model.state.value.panel==Panel.VehicleDetail}
            advance(28)
            press("garage-undo",20)
            press("garage-history",28)
            val handle=ui.onNodeWithTag("garage-modal-handle")
            handle.performTouchInput { down(center) }
            repeat(7){
                handle.performTouchInput { moveBy(Offset(0f,9f),32) }
                advance(1)
            }
            handle.performTouchInput { cancel() }
            advance(20)
            press("garage-profile",24)
            press("garage-dismiss",14)
            press("garage-unit-demo-fazzio",25)
            press("garage-spin",70)
            press("garage-return",32)
            assertEquals(Panel.Inventory,model.state.value.panel)
            assertEquals(17250000L,book.vehicleBalance("demo-bike"))
        } finally {ui.mainClock.autoAdvance=true}
    }
    // High density synthetic crops. PixelCopy includes elevation and RenderEffect on supported hosts.
    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-night-xxhdpi")
    fun materialZoom(){
        org.junit.Assume.assumeTrue(System.getenv("GARAGE_ZOOM")=="1" && System.getenv("GARAGE_CATALOG")!=null)
        open()
        fun capture(name:String){
            ui.waitForIdle()
            val window=ui.activity.window
            val view=window.decorView
            val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            val result=java.util.concurrent.atomic.AtomicInteger(-1)
            ui.runOnIdle {
                android.view.PixelCopy.request(window,image,{result.set(it)},android.os.Handler(android.os.Looper.getMainLooper()))
            }
            ui.waitUntil(10000){result.get()!=-1}
            assertEquals(android.view.PixelCopy.SUCCESS,result.get())
            assertEquals(1170,image.width)
            val file=File(requireNotNull(System.getProperty("lajur.previews")),"zoom-$name.png")
            file.parentFile!!.mkdirs()
            file.outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
        capture("fleet")
        hit("vehicle-create");capture("add");hit("close")
        hit("studio-demo-bike");capture("detail")
        hit("garage-history");capture("history")
        hit("garage-profile");capture("profile")
        hit("garage-modal-photo");capture("photo")
        hit("garage-dismiss");hit("garage-method");capture("method")
        hit("garage-modal-action");hit("garage-palette");hit("paint-2");capture("paint")
        hit("garage-color-cancel");hit("vehicle-override")
        for(k in listOf("1","8","000","000"))hit("garage-key-$k")
        capture("editor")
    }

    @Test fun sheetGestureFollowsFingerAndCancelRestoresPosition(){
        open(false)
        val initial=book
        fun drag(tag:String){
            val handle=ui.onNodeWithTag(tag)
            val top=handle.fetchSemanticsNode().boundsInRoot.top
            handle.performTouchInput { down(center);moveBy(Offset(0f,46f),32) }
            ui.waitForIdle()
            assertTrue(tag,handle.fetchSemanticsNode().boundsInRoot.top>top+8f)
            handle.performTouchInput { cancel() }
            ui.waitForIdle()
            assertEquals(tag,top,handle.fetchSemanticsNode().boundsInRoot.top,1f)
            handle.performTouchInput { swipe(center,center+Offset(0f,114f),300) }
            ui.waitForIdle()
            ui.onNodeWithTag(tag).assertDoesNotExist()
        }
        hit("vehicle-create")
        drag("quick-handle")
        hit("studio-demo-bike")
        hit("garage-history")
        drag("garage-modal-handle")
        val tones=model.garageMedia.tones.toMap()
        hit("garage-palette")
        hit("paint-2")
        drag("garage-palette-handle")
        assertEquals(tones,model.garageMedia.tones.toMap())
        hit("vehicle-override")
        drag("sheet-handle")
        assertEquals(Panel.VehicleDetail,model.state.value.panel)
        assertSame(initial,book)
    }

    @Test fun lightweightDragDismissesWithoutTranslation(){
        open(false)
        ui.runOnIdle{model.update{copy(general=general.copy(lightweight=true))}}
        hit("studio-demo-bike")
        hit("garage-history")
        val handle=ui.onNodeWithTag("garage-modal-handle")
        val top=handle.fetchSemanticsNode().boundsInRoot.top
        handle.performTouchInput { down(center);moveBy(Offset(0f,110f),60) }
        ui.waitForIdle()
        assertEquals(top,handle.fetchSemanticsNode().boundsInRoot.top,1f)
        handle.performTouchInput { up() }
        ui.waitForIdle()
        ui.onNodeWithTag("garage-modal").assertDoesNotExist()
    }

    @Test fun valuationJourney(){
        open()
        val initial=book
        assertEquals(237950000L,book.catalog.vehicles.sumOf{book.vehicleBalance(it.id)})
        shot("fleet")
        hit("vehicle-cost")
        hit("vehicle-cost-demo-bike")
        shot("detail")
        hit("garage-history")
        shot("history")
        hit("garage-profile")
        shot("profile")
        hit("garage-modal-photo")
        shot("photo")
        hit("garage-dismiss")
        hit("garage-method")
        shot("method")
        hit("garage-modal-action")
        repeat(12){hit("garage-next")}
        hit("garage-chart")
        shot("chart")
        ui.onNodeWithText("13.800.000",substring=true).assertIsDisplayed()
        hit("garage-compare")
        hit("garage-compare")
        hit("garage-today")
        hit("garage-chart")
        hit("garage-palette")
        hit("paint-2")
        shot("paint")
        hit("garage-color-cancel")
        hit("vehicle-override")
        for(k in listOf("1","8","000","000"))hit("garage-key-$k")
        shot("editor")
        hit("vehicle-override-save")
        ui.waitUntil(20000){model.state.value.panel==Panel.VehicleDetail}
        assertEquals(18000000L,book.vehicleBalance("demo-bike"))
        assertEquals(238700000L,book.catalog.vehicles.sumOf{book.vehicleBalance(it.id)})
        assertEquals(14400000L,book.vehicle("demo-bike")!!.estimate(book.asOf.plusYears(1)))
        assertEquals(initial.months.first().income,book.months.first().income)
        assertEquals(initial.months.first().expense,book.months.first().expense)
        hit("garage-undo")
        assertSame(initial,book)
        hit("garage-privacy")
        shot("hidden")
        ui.onAllNodesWithText("17.250.000",substring=true).assertCountEquals(0)
        hit("garage-privacy")
        hit("garage-unit-demo-fazzio")
        shot("fazzio")
        if(model.garageMedia.ready){
            ui.onNodeWithTag("garage-hero").performTouchInput {
                swipe(Offset(190f,180f),Offset(268f,180f),400)
            }
            assertEquals("demo-fazzio",model.state.value.selectedVehicleId)
            hit("garage-spin")
            assertEquals("demo-fazzio",model.state.value.selectedVehicleId)
        }
        hit("garage-return")
        assertEquals(Panel.Inventory,model.state.value.panel)
    }
    @Test @Config(qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun compactWithoutCatalog(){
        open(false)
        ui.runOnIdle{model.update{copy(general=general.copy(lightweight=true))}}
        ui.onNodeWithTag("garage-import").assertIsDisplayed()
        shot("compact")
        hit("studio-demo-bike")
        ui.onNodeWithTag("garage-timeline").performTouchInput { swipeLeft() }
        ui.onNodeWithTag("garage-today").performScrollTo().performClick()
        ui.onNodeWithTag("vehicle-override").performScrollTo().performClick()
        ui.onNodeWithTag("garage-ruler").performTouchInput {
            swipe(center,center-Offset(45f,0f),400)
        }
        ui.onNodeWithTag("vehicle-override-amount").assertTextContains("17.750.000")
        hit("garage-reset")
        repeat(4) { hit("garage-key-9");hit("garage-key-9");hit("garage-key-9") }
        ui.onNodeWithTag("vehicle-override-amount").assertTextContains("999.999.999.999")
        ui.onNodeWithTag("vehicle-override-save").performScrollTo().assertIsEnabled()
        shot("compact-editor")
        hit("garage-reset")
        hit("close")
        assertEquals(Panel.VehicleDetail,model.state.value.panel)
    }
    @Test @Config(qualifiers="in-rID-w430dp-h932dp-port-night-mdpi")
    fun manualAndSearch(){
        open(false)
        val original=book
        val media=model.garageMedia
        val chosen=Bitmap.createBitmap(64,32,Bitmap.Config.ARGB_8888)
        for(i in 1..2){
            ui.onNodeWithTag("garage-list").performScrollToNode(hasTestTag("vehicle-create"))
            hit("vehicle-create")
            val change=VehicleChange.Save("custom-$i","Tambahan $i","Manual","City","",2024,"",null,
                5000000L,book.asOf.minusYears(1),VehicleMethod(VehicleType.Bicycle,VehiclePreset.Manual),true)
            ui.runOnIdle{model.applyVehicle(change,3500000L,chosen)}
            ui.waitUntil(20000){model.state.value.panel==Panel.VehicleDetail}
            assertSame(chosen,media.photos[change.id])
            assertEquals(3500000L,book.vehicleBalance(change.id))
            assertEquals(5000000L,book.vehicle(change.id)!!.purchasePrice)
            assertEquals(original.months.first().expense,book.months.first().expense)
            hit("garage-return")
        }
        ui.onNodeWithTag("garage-search").performTextInput("Tambahan 2")
        ui.onNodeWithTag("vehicle-row-custom-1").assertDoesNotExist()
        ui.onNodeWithTag("vehicle-row-custom-2").assertIsDisplayed()
        ui.onNodeWithText("244.950.000",substring=true).assertIsDisplayed()
        assertEquals(6,book.catalog.vehicles.size)
    }
    @Test fun quickEntryAndFullForm(){
        open()
        ui.onNodeWithTag("garage-list").performScrollToNode(hasTestTag("vehicle-create"))
        hit("vehicle-create")
        shot("add")
        ui.onNodeWithTag("quick-name").performTextInput("Kendaraan uji")
        ui.onNodeWithTag("quick-model").performTextInput("Honda Beat")
        ui.onNodeWithTag("quick-year").performTextInput("2023")
        ui.onNodeWithTag("quick-price").performTextInput("20000000")
        ui.onNodeWithTag("quick-value").performTextInput("19500000")
        hit("quick-save")
        ui.waitUntil(20000){model.state.value.panel==Panel.VehicleDetail}
        val new=book.vehicle(model.state.value.selectedVehicleId)!!
        assertEquals(VehiclePreset.Manual,new.method.preset)
        assertEquals(19500000L,book.vehicleBalance(new.id))
        assertEquals(20000000L,new.purchasePrice)
        hit("garage-return")
        ui.onNodeWithTag("garage-list").performScrollToNode(hasTestTag("vehicle-create"))
        hit("vehicle-create")
        ui.onNodeWithTag("quick-name").performTextInput("Tersimpan")
        hit("quick-full")
        ui.onNodeWithTag("vehicle-name").assertTextContains("Tersimpan")
    }
    @Test fun menuAndFilePicker(){
        ui.waitUntil(20000){model.state.value.firstRun}
        ui.onNodeWithTag("start-demo").performScrollTo().performClick()
        ui.waitUntil(20000){model.state.value.ledger!=null}
        hit("directory")
        ui.onNodeWithTag("menu-search").performTextReplacement("garasi")
        hit("feature-Inventory")
        assertEquals(Panel.Inventory,model.state.value.panel)
        val entered=book
        hit("garage-import")
        val activity=ui.activity
        val request=requireNotNull(org.robolectric.Shadows.shadowOf(activity).nextStartedActivityForResult)
        assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT,request.intent.action)
        val pack=System.getenv("GARAGE_CATALOG")
        val uri=android.net.Uri.parse("content://lajur.test/document/garage")
        org.robolectric.Shadows.shadowOf(activity.contentResolver).registerInputStreamSupplier(uri){
            if(pack==null)byteArrayOf(0).inputStream()else File(pack).inputStream()
        }
        ui.runOnIdle{
            assertTrue(activity.activityResultRegistry.dispatchResult(request.requestCode,
                android.app.Activity.RESULT_OK,android.content.Intent().setData(uri)))
        }
        if(pack!=null){
            ui.waitUntil(20000){model.garageMedia.cached("y33")!=null}
            ui.onNodeWithTag("garage-import").assertDoesNotExist()
            ui.onNodeWithTag("garage-scene-3").assertDoesNotExist()
            hit("studio-demo-bike")
            hit("garage-return")
            ui.onNodeWithTag("garage-import").assertDoesNotExist()
        }else ui.onNodeWithTag("garage-import").assertExists()
        assertSame(entered,book)
    }
    @Test fun incompletePackageNeverActivated(){
        val buffer=java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(buffer).use{zip->
            zip.putNextEntry(java.util.zip.ZipEntry("mpv.png"))
            zip.write(byteArrayOf(1,2,3))
            zip.closeEntry()
        }
        assertTrue(runCatching{installGarageCatalog(ui.activity,buffer.toByteArray().inputStream())}.isFailure)
        assertFalse(ui.activity.garageDir().exists())
    }
    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-xhdpi")
    fun swipeAndReturn(){
        open()
        shot("g45")
        ui.onNodeWithTag("garage-stage").performTouchInput{swipeLeft()}
        ui.waitForIdle()
        ui.onNodeWithTag("garage-scene-1").assertIsSelected()
        hit("studio-demo-mpv")
        shot("mpv")
        hit("garage-return")
        ui.onNodeWithTag("garage-scene-1").assertIsSelected()
    }
}
