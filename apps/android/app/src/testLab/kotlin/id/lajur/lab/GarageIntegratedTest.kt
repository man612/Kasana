package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application=RenderBookApplication::class,sdk=[35],qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
class GarageIntegratedTest {
    @get:Rule val ui=motionComposeRule()
    private val model get()=ui.activity.model
    private val book get()=requireNotNull(model.state.value.ledger)
    private fun node(tag:String)=ui.onNodeWithTag(tag)
    private fun hit(tag:String){node(tag).performClick();ui.waitForIdle()}
    private fun back(){ui.runOnIdle{ui.activity.onBackPressedDispatcher.onBackPressed()};ui.waitForIdle()}
    private fun start(large:Boolean=false,fontScale:Float=if(large)1.5f else 1f){
        ui.waitUntil(20000){model.state.value.firstRun}
        val pack=System.getenv("GARAGE_CATALOG")
        if(pack!=null)File(pack).inputStream().use{installGarageCatalog(ui.activity,it)}
        ui.runOnIdle{model.exploreSample()}
        ui.waitUntil(20000){model.state.value.ledger!=null}
        ui.runOnIdle{
            model.update{copy(panel=Panel.Inventory,english=false,general=general.copy(lightweight=large))}
            if(fontScale!=1f)ui.activity.setContent{
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,fontScale)){LabApp(model)}
            }
        }
        if(pack!=null)ui.waitUntil(10000){model.garageMedia.cached("vario")!=null}
        ui.waitForIdle()
    }
    private fun capture(name:String){
        ui.waitForIdle()
        ui.runOnIdle {
            val root=ui.activity.window.decorView
            val bitmap=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            val file=File(requireNotNull(System.getProperty("lajur.previews")),"integrated/$name.png")
            file.parentFile!!.mkdirs()
            file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
            bitmap.recycle()
        }
    }
    private fun add(){
        node("garage-list").performScrollToNode(hasTestTag("vehicle-create"))
        hit("vehicle-create")
    }
    private fun inspect(width:Int,large:Boolean=false){
        start(large)
        capture("studio-$width")
        add()
        node("quick-save").assertIsDisplayed().assertIsNotEnabled().assertHeightIsAtLeast(48.dp)
        capture("add-$width")
        node("quick-name").performTextInput("Jelajah")
        node("quick-model").performTextInput("Land Rover / Defender")
        node("quick-year").performTextInput("2024")
        node("quick-price").performScrollTo().performTextInput("999999999999")
        node("quick-save").assertIsEnabled()
        capture("cost-$width")
        node("quick-full").performScrollTo().assertIsDisplayed().performClick()
        node("vehicle-make").assertTextContains("Land Rover")
        node("vehicle-model").assertTextContains("Defender")
        node("vehicle-mileage").performScrollTo().performTextInput("10000001")
        node("vehicle-save").assertIsNotEnabled().assertIsDisplayed()
        ui.onNodeWithText("Maks. 10.000.000 km.").assertIsDisplayed()
        capture("invalid-$width")
        node("vehicle-mileage").performTextReplacement("12860")
        node("vehicle-date").performScrollTo().assertIsDisplayed().performClick()
        node("vehicle-date-"+book.asOf).performScrollTo().assertIsDisplayed()
        node("vehicle-new-photo").assertDoesNotExist()
        capture("calendar-$width")
        if(!large)node("vehicle-date-apply").assertIsDisplayed()
        node("vehicle-date-apply").performScrollTo().assertIsDisplayed()
        back()
        node("vehicle-price").performScrollTo()
        hit("garage-privacy")
        node("vehicle-price").assertDoesNotExist()
        ui.onAllNodesWithText("999.999",substring=true,useUnmergedTree=true).assertCountEquals(0)
        capture("private-$width")
        hit("garage-privacy")
        node("vehicle-price").assertExists()
        back()
        node("page-discard").assertIsDisplayed()
        capture("discard-$width")
        hit("page-discard-cancel")
        node("vehicle-save").assertIsDisplayed().assertIsEnabled()
        back()
        hit("page-discard")
        assertEquals(Panel.Inventory,model.state.value.panel)
    }
    @Test @Config(qualifiers="in-rID-w320dp-h640dp-port-night-mdpi") fun small(){inspect(320)}
    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi") fun largeText(){inspect(360,true)}
    @Test fun standard(){inspect(390)}
    @Test @Config(qualifiers="in-rID-w430dp-h932dp-port-night-mdpi") fun wide(){inspect(430)}
    @Test @Config(qualifiers="in-rID-w411dp-h914dp-port-night-280dpi")
    fun smallFont(){
        start(fontScale=.85f)
        add()
        for(tag in listOf("quick-name","quick-model","quick-year","quick-price","quick-value",
            "quick-full","vehicle-preset","vehicle-date","garage-privacy","quick-save")){
            node(tag).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        }
        capture("add-411")
        node("quick-name").performTextInput("Motor pagi")
        node("quick-model").performTextInput("Yamaha Fazzio")
        node("quick-year").performTextInput("2024")
        node("quick-price").performScrollTo().performTextInput("22000000")
        node("quick-save").assertIsDisplayed().assertIsEnabled()
        capture("cost-411")
        node("quick-full").performScrollTo().performClick()
        node("vehicle-make").assertTextContains("Yamaha")
        node("vehicle-model").assertTextContains("Fazzio")
        node("vehicle-name").performScrollTo()
        capture("expanded-411")
        node("vehicle-type").performScrollTo().performClick()
        node("vehicle-type-search").assertIsDisplayed()
        capture("type-411")
    }
    @Test fun selectAndRestore(){
        start()
        val original=book
        hit("garage-filter")
        hit("garage-check-demo-bike")
        hit("garage-check-demo-fazzio")
        node("garage-check-demo-bike").assertIsOn()
        capture("selection")
        hit("garage-apply")
        ui.onNodeWithText("36.000.000",substring=true).assertIsDisplayed()
        capture("filtered")
        hit("studio-demo-bike")
        node("vehicle-tab-2").performScrollTo().performClick()
        node("vehicle-delete").performScrollTo().performClick()
        node("vehicle-delete-confirm").assertIsEnabled()
        capture("delete")
        hit("vehicle-delete-confirm")
        ui.waitUntil(20000){model.state.value.panel==Panel.Inventory}
        assertNull(book.vehicle("demo-bike"))
        val restore=node("garage-restore").fetchSemanticsNode().boundsInRoot
        node("garage-list").performScrollToNode(hasTestTag("vehicle-create"))
        assertTrue(node("vehicle-create").fetchSemanticsNode().boundsInRoot.bottom<=restore.top)
        capture("undo")
        hit("garage-restore")
        assertSame(original,book)
    }
    @Test fun editorJourney(){
        start()
        hit("studio-demo-bike")
        hit("garage-history")
        hit("garage-profile")
        node("garage-edit").performScrollTo().assertIsDisplayed().performClick()
        node("vehicle-save").assertIsNotEnabled()
        capture("identity")
        node("vehicle-name").performTextReplacement("Motor pagi")
        capture("identity-focus")
        node("vehicle-year").performTextReplacement("2030")
        node("vehicle-save").assertIsNotEnabled()
        capture("identity-invalid")
        node("vehicle-year").performTextReplacement("2025")
        hit("vehicle-save")
        ui.waitUntil(20000){model.state.value.panel==Panel.VehicleDetail}
        assertEquals("Motor pagi",book.vehicleAccount("demo-bike").name)
        node("vehicle-edit").performScrollTo().performClick()
        capture("edit")
        node("vehicle-mileage").performScrollTo().performTextReplacement("12860")
        node("vehicle-preset").performScrollTo().assertIsDisplayed().performClick()
        node("vehicle-preset-custom").performScrollTo()
        capture("method")
        node("vehicle-preset-custom").performScrollTo().assertIsDisplayed().performClick()
        node("vehicle-rate").performScrollTo().performTextReplacement("17")
        node("vehicle-save").assertIsEnabled()
        capture("ready")
        hit("garage-review")
        capture("review")
        hit("garage-cancel")
        node("vehicle-save").assertIsEnabled()
        hit("garage-review")
        hit("garage-confirm-save")
        ui.waitUntil(20000){model.state.value.panel==Panel.VehicleDetail}
        val vehicle=requireNotNull(book.vehicle("demo-bike"))
        assertEquals(12860,vehicle.mileage)
        assertEquals(17.0,vehicle.method.rate)
        assertEquals(17250000L,book.vehicleBalance(vehicle.id))
    }
    @Test fun frames(){
        org.junit.Assume.assumeTrue(System.getenv("GARAGE_FRAMES")=="1")
        start()
        var index=0
        fun advance(n:Int){ repeat(n){
            ui.mainClock.advanceTimeBy(32)
            capture("sequence/"+(index++).toString().padStart(4,'0'))
        }}
        fun tap(tag:String,n:Int=20){node(tag).performClick();advance(n)}
        ui.mainClock.autoAdvance=false
        try{
            advance(15)
            tap("garage-filter")
            tap("garage-check-demo-bike",14)
            tap("garage-check-demo-fazzio",14)
            tap("garage-apply",26)
            tap("vehicle-create",25)
            tap("quick-sedan",16)
            tap("vehicle-date",29)
            val day="vehicle-date-"+book.asOf.minusDays(2)
            node(day).assertIsDisplayed()
            tap(day,22)
            tap("vehicle-preset",26)
            // Keep the capture clock frozen. The first visible choice actually
            // changes the manual preset and reveals its dependent salvage field.
            val standard="vehicle-preset-"+VehiclePreset.Default.key
            node(standard).assertIsDisplayed()
            tap(standard,23)
            node("vehicle-floor").assertExists()
            tap("close",24)
            tap("page-discard",22)
            assertEquals(Panel.Inventory,model.state.value.panel)
        }finally{ui.mainClock.autoAdvance=true}
    }
    @Test fun typeAndCancelCalendarWithoutLosingDraft(){
        start()
        add()
        node("quick-name").performTextInput("Uji")
        node("vehicle-date").performScrollTo().assertIsDisplayed().performClick()
        val input=node("vehicle-date-input")
        for(value in listOf("2025-02-29","1899-12-31",book.asOf.plusDays(1).toString())){
            input.performScrollTo().performTextReplacement(value)
            node("vehicle-date-apply").assertIsNotEnabled()
        }
        val leap="2024-02-29"
        input.performTextReplacement(leap)
        node("vehicle-date-apply").performScrollTo().assertIsDisplayed().performClick()
        node("vehicle-date").performScrollTo().assertIsDisplayed().performClick()
        input.assertTextContains(leap)
        node("vehicle-date-prev").performScrollTo().performClick()
        back()
        node("quick-name").assertTextContains("Uji")
        node("vehicle-date").performScrollTo().assertIsDisplayed().performClick()
        input.assertTextContains(leap)
    }
    @Test fun maskDuringSelectionAndCancel(){
        start()
        val original=book
        hit("garage-filter")
        hit("garage-check-demo-bike")
        ui.onNodeWithText("17.250.000",substring=true).assertIsDisplayed()
        node("garage-options").performScrollToNode(hasTestTag("garage-hide"))
        hit("garage-hide")
        ui.onAllNodesWithText("17.250.000",substring=true,useUnmergedTree=true).assertCountEquals(0)
        capture("private-selection")
        hit("garage-close-filter")
        assertSame(original,book)
        ui.onAllNodesWithText("17.250.000",substring=true,useUnmergedTree=true).assertCountEquals(0)
        hit("garage-privacy")
        hit("garage-filter")
        node("garage-check-demo-bike").assertIsOff()
        node("garage-query").performTextInput("pesawat")
        node("garage-clear").assertIsDisplayed()
        capture("no-results")
        hit("garage-clear")
        node("garage-check-demo-bike").assertIsDisplayed()
    }
    @Test fun resizeWithImeInsets(){
        start()
        add()
        node("quick-name").performClick().performTextInput("Motor")
        ui.runOnIdle {
            val view=ui.activity.window.decorView
            view.dispatchApplyWindowInsets(android.view.WindowInsets.Builder()
                .setInsets(android.view.WindowInsets.Type.ime(),android.graphics.Insets.of(0,0,0,322))
                .setVisible(android.view.WindowInsets.Type.ime(),true).build())
        }
        ui.waitForIdle()
        node("quick-save").assertIsDisplayed()
        val bottom=node("quick-save").fetchSemanticsNode().boundsInRoot.bottom
        capture("ime")
        assertTrue("Save bottom $bottom, IME top 522",bottom<=522f)
    }
    @Test fun catalogProgress(){
        val pack=System.getenv("GARAGE_CATALOG")
        org.junit.Assume.assumeNotNull(pack)
        val progress=mutableListOf<Float>()
        File(requireNotNull(pack)).inputStream().use{installGarageCatalog(ui.activity,it){part->progress.add(part)}}
        assertEquals(39,progress.size)
        assertTrue(progress.zipWithNext().all{it.first<it.second})
        assertEquals(1f,progress.last(),0f)
        ui.runOnIdle{ui.activity.setContent{
            CompositionLocalProvider(LocalStyle provides Style(true,false)){
                GarageFormCard{
                    GaragePhotoLoading()
                    GarageProgress(progress[18])
                    GarageAction("Memuat foto…","loading-action",enabled=false){}
                }
            }
        }}
        node("loading-action").assertIsNotEnabled()
        ui.onNodeWithContentDescription("Memuat foto").assertIsDisplayed()
        ui.onNode(hasProgressBarRangeInfo(androidx.compose.ui.semantics.ProgressBarRangeInfo(progress[18],0f..1f))).assertExists()
        capture("loading")
    }
    @Test fun motionCatalogPreview(){
        start()
        val before=book
        node("garage-list").performScrollToNode(hasTestTag("garage-motion-catalog"))
        node("garage-motion-catalog").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        capture("catalog-launch")
        hit("garage-motion-catalog")
        val launch=org.robolectric.Shadows.shadowOf(ui.activity).nextStartedActivity
        assertEquals(lajur.play.MainActivity::class.java.name,launch.component?.className)
        assertSame(before,book)
        val cues=lajur.motion.Cue.entries
        assertEquals(57,cues.size)
        val sample=androidx.compose.runtime.mutableStateOf(cues.first())
        ui.runOnIdle{ui.activity.setContent{
            lajur.motion.MotionStage(sample.value,Modifier.fillMaxSize(),blur=false){.5f}
        }}
        val frames=mutableSetOf<Int>()
        for(cue in cues){
            ui.runOnIdle{sample.value=cue}
            val path="motion/"+cue.name
            capture(path)
            val image=File(requireNotNull(System.getProperty("lajur.previews")),"integrated/$path.png")
            assertTrue("Duplicate frame for "+cue.name,frames.add(image.readBytes().contentHashCode()))
        }
    }
    @Test fun galleryDoesNotPost(){
        start()
        val before=book
        ui.runOnIdle{model.update{copy(panel=Panel.Lab)}}
        node("lab-open-Garage").performScrollTo().performClick()
        node("sample-pill-1").performClick().assertIsSelected()
        ui.onNodeWithText("−Rp 1.500.000").assertIsDisplayed()
        node("sample-enable").performClick().assertIsOff()
        node("sample-reset").assertIsNotEnabled()
        capture("gallery")
        node("sample-enable").performClick().assertIsOn()
        node("sample-method").performScrollTo().performClick()
        node("vehicle-preset-manual").performScrollTo().performClick()
        node("sample-mask").performClick()
        node("sample-amount").assertDoesNotExist()
        assertSame(before,book)
    }
}
