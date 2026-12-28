package id.lajur.lab

import androidx.activity.compose.setContent
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.*
import androidx.compose.ui.test.performClick as dispatchClick
import androidx.compose.ui.test.performScrollTo as dispatchScroll
import androidx.compose.ui.test.performTextReplacement as dispatchReplacement
import androidx.compose.ui.test.performTouchInput as dispatchTouch
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Host-only AES. Keep real AtomicFile, codec, gate and missing-key checks.
// The device implementation never falls back when its keystore is unavailable.
internal class RenderBookApplication:android.app.Application(),LocalBookKeys {
    private var secret:javax.crypto.SecretKey?=null
    override fun present()=secret!=null
    override fun removeKey(){secret=null}
    override fun resolve(create:Boolean):javax.crypto.SecretKey {
        secret?.let{return it}
        check(create)
        return javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey().also{secret=it}
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application=RenderBookApplication::class, sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-port-night-mdpi")
class LabRenderTest {
    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-mdpi")
    fun cp47DirectoryAndReports(){
        animationScale(0f)
        val book=signatureBook()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(ledger=book,english=false)}}
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-search").performTextReplacement("investasi")
        ui.onNodeWithTag("feature-Investments").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(Panel.Investments,model.state.value.panel)
        for(tag in listOf("investments-exposure","all-capital","returns-list")){
            cp42Tap(tag)
            cp42Show(when(tag){
                "investments-exposure" -> "all-capital"
                "all-capital" -> "returns-list"
                else -> "returns-list-date"
            })
            capture("cp47-"+tag)
            cp42Tap(tag)
        }
        androidBack()
        assertEquals(Panel.Directory,model.state.value.panel)
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="en-rUS-w320dp-h740dp-port-mdpi")
    fun cp47ImportedCorrection(){
        animationScale(0f)
        val book=signatureBook()
        val model=ui.activity.model
        val p=book.portfolio("pilot")!!
        val ref="b".repeat(64)
        val source=book.copy(catalog=book.catalog.copy(portfolios=listOf(p.copy(events=p.events.map{
            if(it.id=="buy-BBCA")it.copy(sourceRef=ref,note="Batch 1") else it
        }))))
        ui.runOnIdle{
            model.update{copy(ledger=source,english=true,portfolioId=p.id,panel=Panel.PortfolioDetail)}
            ui.activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,2f)){LabApp(model)}}
        }
        capture("cp47-english")
        cp42Tap("portfolio-tab-2")
        cp42Tap("portfolio-event-buy-BBCA")
        cp42Tap("portfolio-event-edit-buy-BBCA")
        cp43Input("portfolio-event-note","Correction")
        cp43Pinned("trade-cash-after")
        ui.onNodeWithTag("portfolio-event-review").assertIsEnabled().performClick()
        cp42Show("trade-edit")
        ui.onNodeWithText("CSV import").assertExists()
        ui.onNodeWithText("Correction").assertExists()
        capture("cp47-note")
        val old=model.state.value
        ui.runOnIdle{
            model.update{copy(dark=dark!=true)}
            model.changePortfolio({deletePortfolio(p.id)},Panel.Investments,null,old)
            assertFalse(model.state.value.saving)
            assertSame(source,model.state.value.ledger)
        }
        ui.onNodeWithTag("portfolio-event-save").assertIsEnabled().performClick()
        awaitReviewCompletion(model)
        ui.waitForIdle()
        val saved=model.state.value.ledger!!
        val next=saved.portfolio(p.id)!!
        assertEquals(p.events.size,next.events.size)
        val event=next.events.single{it.id=="buy-BBCA"}
        assertEquals("Correction",event.note)
        assertEquals(ref,event.sourceRef)
        assertEquals(p.balance(book.asOf),next.balance(book.asOf))
        assertEquals(book.balances,saved.balances)
        assertEquals(book.entries,saved.entries)
    }


    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-mdpi")
    fun cp47DiscPrivacyAndReversal(){
        animationScale(1f)
        val book=signatureBook()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(ledger=book,panel=Panel.PortfolioDetail,portfolioId="pilot")}}
        cp42Show("slice-BBCA")
        ui.onNodeWithTag("slice-BBCA").performTouchInput{down(center);cancel()}
        ui.onNodeWithTag("holding-symbol-BBCA").assertDoesNotExist()
        cp42Tap("slice-BBCA")
        ui.onNodeWithTag("holding-symbol-BBCA").assertIsDisplayed()
        capture("cp47-disc-focus")
        ui.runOnIdle{model.update{copy(walletHidden=true)}}
        ui.onNodeWithTag("investment-disc").assertDoesNotExist()
        ui.onNodeWithTag("asset-chart").assertDoesNotExist()
        ui.onNodeWithTag("holding-Buy").assertDoesNotExist()
        for(value in listOf("1000 unit","1.000 unit","Rp10.850","43,7%","Rp850.000")){
            ui.onAllNodes(hasText(value,substring=true) or hasContentDescription(value,substring=true),
                useUnmergedTree=true).assertCountEquals(0)
        }
        capture("cp47-private-holding")
        androidBack()
        ui.onNodeWithTag("portfolio-tab-0").assertIsSelected()
        ui.runOnIdle{model.update{copy(walletHidden=false)}}
        cp42Tap("portfolio-tab-2")
        cp42Tap("portfolio-event-buy-BBCA")
        cp42Tap("portfolio-event-delete-buy-BBCA")
        ui.onNodeWithTag("portfolio-event-delete-confirm").assertDoesNotExist()
        ui.onNodeWithTag("delete-problem").assertIsDisplayed()
        assertSame(book,model.state.value.ledger)
        androidBack()
        ui.onNodeWithTag("portfolio-event-back").assertIsDisplayed()
        androidBack()
        cp42Tap("portfolio-event-mark-EMAS")
        cp42Tap("portfolio-event-delete-mark-EMAS")
        capture("cp47-delete-mark")
        cp42Tap("portfolio-event-delete-confirm")
        awaitReviewCompletion(model)
        ui.waitForIdle()
        val next=model.state.value.ledger!!
        val p=next.portfolio("pilot")!!
        assertNull(p.balance(book.asOf).total)
        assertEquals(2000000L,p.balance(book.asOf).cash)
        assertEquals(book.portfolio(p.id)!!.events.filterNot{it.id=="mark-EMAS"},p.events)
        assertEquals(book.balances,next.balances)
        assertEquals(book.entries,next.entries)
        ui.onNodeWithTag("portfolio-tab-2").assertIsSelected()
        cp42Tap("portfolio-tab-0")
        capture("cp47-partial")
        cp42Tap("missing-price")
        ui.onNodeWithTag("holding-symbol-EMAS").assertIsDisplayed()
        ui.onNodeWithTag("investment-disc").assertDoesNotExist()
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-mdpi")
    fun cp47ScaleAndDraft(){
        animationScale(0f)
        val book=signatureBook()
        val model=ui.activity.model
        val p=book.portfolio("pilot")!!
        val extra=(1..120).flatMap{i->
            val code="KODE-$i"
            listOf(PortfolioEvent("b$i",PortfolioEventKind.Buy,book.asOf,symbol=code,units=1,price=10),
                PortfolioEvent("m$i",PortfolioEventKind.Price,book.asOf,symbol=code,price=i.toLong()))
        }
        val funds=(1..12).map{Portfolio("fund$it","Dana cadangan $it",enabled=it%2==0)}
        val many=book.copy(catalog=book.catalog.copy(portfolios=funds+p.copy(events=p.events+extra)))
        ui.runOnIdle{model.update{copy(ledger=many,panel=Panel.Investments)}}
        capture("cp47-many")
        cp43Input("portfolio-find","masa depan")
        cp42Tap("portfolio-pilot")
        capture("cp47-many-positions")
        cp42Tap("slice-others")
        ui.onNodeWithTag("portfolio-tab-1").assertIsSelected()
        cp43Input("portfolio-search","kode-120")
        cp42Tap("asset-KODE-120")
        capture("cp47-tiny")
        androidBack()
        ui.onNodeWithTag("portfolio-search").assertTextContains("kode-120")
        cp42Tap("portfolio-tab-0")
        cp42Tap("portfolio-edit")
        cp43Input("portfolio-name","Dana cadangan 1")
        ui.onNodeWithTag("portfolio-save").assertIsNotEnabled()
        capture("cp47-duplicate")
        androidBack()
        ui.onNodeWithTag("page-discard").performClick()
        cp42Tap("portfolio-edit")
        cp42Tap("portfolio-enabled")
        ui.onNodeWithTag("portfolio-save").performClick()
        awaitReviewCompletion(model)
        ui.waitForIdle()
        ui.onNodeWithTag("portfolio-add-event").assertDoesNotExist()
        ui.onNodeWithTag("portfolio-import").assertDoesNotExist()
        assertFalse(model.state.value.ledger!!.portfolio("pilot")!!.enabled)
        androidBack()
        ui.onNodeWithTag("portfolio-find").assertTextContains("masa depan")
        cp42Tap("portfolio-create")
        cp43Input("portfolio-name","Pensiun")
        cp42Tap("portfolio-type-Retirement")
        ui.activityRule.scenario.recreate()
        ui.onNodeWithTag("portfolio-name").assertTextContains("Pensiun")
        ui.onNodeWithTag("portfolio-type-Retirement").assertIsSelected()
        androidBack()
        ui.onNodeWithTag("page-discard").performClick()
        assertEquals(Panel.Investments,model.state.value.panel)
        assertEquals(book.entries,model.state.value.ledger!!.entries)
    }


    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-mdpi")
    fun cp47CashTradesAndMarks(){
        animationScale(0f)
        val book=signatureBook()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(ledger=book,panel=Panel.PortfolioDetail,portfolioId="pilot")}}
        cp42Tap("portfolio-add-event")
        cp42Tap("portfolio-event-date")
        ui.onNodeWithTag("portfolio-event-date-"+book.asOf.plusDays(1)).assertIsNotEnabled()
        capture("cp47-date")
        androidBack()
        for(kind in PortfolioEventKind.entries){
            cp42Tap("portfolio-event-kind")
            cp42Tap("portfolio-kind-"+kind.name)
            fun enter(field:String,value:String)=cp43Input("portfolio-event-"+field,value)
            fun blocked(name:String){
                cp43Pinned("trade-warning")
                ui.onNodeWithTag("portfolio-event-review").assertIsNotEnabled()
                capture("cp47-invalid-"+name)
                assertSame(book,model.state.value.ledger)
            }
            when(kind){
                PortfolioEventKind.Buy,PortfolioEventKind.Sell->{
                    enter("symbol","BBCA")
                    enter("price","10000")
                    enter("units","10")
                    enter("fee","2000")
                    if(kind==PortfolioEventKind.Sell){
                        enter("fee","100001")
                        blocked("fee")
                        enter("fee","2000")
                    }
                }
                PortfolioEventKind.Price->{
                    enter("symbol","OTHER")
                    enter("price","11000")
                    blocked("history")
                    enter("symbol","BBCA")
                    ui.onNodeWithTag("portfolio-event-units").assertDoesNotExist()
                }
                else->{
                    if(kind==PortfolioEventKind.Withdraw){
                        enter("amount","2000001")
                        blocked("cash")
                    }
                    enter("amount","150000")
                    ui.onNodeWithTag("portfolio-event-symbol").assertDoesNotExist()
                }
            }
            val cash=when(kind){
                PortfolioEventKind.Withdraw,PortfolioEventKind.Fee->1850000L
                PortfolioEventKind.Deposit,PortfolioEventKind.Dividend->2150000L
                PortfolioEventKind.Price->2000000L
                PortfolioEventKind.Buy->1898000L
                PortfolioEventKind.Sell->2098000L
            }
            cp43Pinned("trade-cash-after")
            cp43Amount("trade-cash-after",Style(true,false).money(cash))
            cp42Show("portfolio-event-kind")
            capture("cp47-input-"+kind.name)
            ui.onNodeWithTag("portfolio-event-review").assertIsEnabled().performClick()
            capture("cp47-review-"+kind.name)
            androidBack()
            ui.onNodeWithTag("portfolio-event-review").assertIsEnabled()
        }
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-mdpi")
    fun cp47Management(){
        animationScale(0f)
        val book=signatureBook()
        val model=ui.activity.model
        fun panel(next:Panel,beta:Boolean=false){
            ui.runOnIdle{model.update{copy(ledger=book,panel=next,portfolioId="pilot",previewBeta=beta)}}
        }
        panel(Panel.PortfolioDetail,true)
        ui.onNodeWithTag("portfolio-import").assertDoesNotExist()
        panel(Panel.PortfolioImport,true)
        ui.onNodeWithTag("portfolio-csv-read").assertDoesNotExist()
        capture("cp47-gate")
        panel(Panel.PortfolioDetail)
        cp42Tap("portfolio-edit")
        capture("cp47-settings")
        androidBack()
        cp42Tap("portfolio-delete")
        capture("cp47-delete")
        androidBack()
        panel(Panel.Investments)
        for(kind in listOf(ReportKind.InvestmentCalculator,ReportKind.Fire,ReportKind.Contributions)){
            cp42Tap(if(kind==ReportKind.Contributions)"portfolio-contrib" else "invest-plan-"+kind.name)
            assertEquals(kind,model.state.value.report)
            capture("cp47-report-"+kind.name)
            androidBack()
            assertEquals(Panel.Investments,model.state.value.panel)
        }
        panel(Panel.PortfolioDetail)
        cp42Tap("portfolio-tab-2")
        cp42Tap("portfolio-event-buy-BBCA")
        cp42Tap("portfolio-event-edit-buy-BBCA")
        cp43Input("portfolio-event-units","900")
        cp43Pinned("trade-cash-after")
        ui.onNodeWithTag("portfolio-event-review").performClick()
        capture("cp47-edit-review")
        ui.onNodeWithTag("portfolio-event-save").performClick()
        awaitReviewCompletion(model)
        val result=requireNotNull(model.state.value.ledger)
        val updated=result.portfolio("pilot")!!
        assertEquals(900L,updated.events.single{it.id=="buy-BBCA"}.units)
        assertEquals(3000000L,updated.balance(book.asOf).cash)
        assertEquals(book.entries,result.entries)
        assertEquals(book.balances,result.balances)
    }


    private fun signatureBook():Ledger {
        val source=startExampleBook()
        val day=source.asOf
        val events=buildList {
            add(PortfolioEvent("fund",PortfolioEventKind.Deposit,day.minusDays(60),24_000_000))
            for ((code,units,price) in listOf(Triple("BBCA",1000L,10000L),Triple("REKSA",800L,10000L),Triple("EMAS",4L,1000000L))) {
                add(PortfolioEvent("buy-$code",PortfolioEventKind.Buy,day.minusDays(50),symbol=code,units=units,price=price))
                if(code=="BBCA") listOf(10200L,10350L,10100L,10600L).forEachIndexed{i,v->
                    add(PortfolioEvent("history-$i",PortfolioEventKind.Price,day.minusDays(40L-i*10L),symbol=code,price=v))
                }
                add(PortfolioEvent("mark-$code",PortfolioEventKind.Price,day.minusDays(1),symbol=code,price=if(code=="BBCA")10850L else price))
            }
        }
        val fund=Portfolio("pilot","Dana masa depan",events=events)
        assertEquals(24_850_000L,fund.balance(day).total)
        return source.copy(catalog=source.catalog.copy(portfolios=listOf(fund)))
    }

    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-mdpi")
    fun cp47Regular()=signatureJourney("390")

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-mdpi")
    fun cp47Compact()=signatureJourney("360")

    private fun signatureJourney(width:String){
        animationScale(0f)
        val book=signatureBook()
        val model=ui.activity.model
        for(night in listOf(true,false)){
            val key="cp47-$width-"+(if(night)"dark-" else "light-")
            ui.runOnIdle{model.update{copy(ledger=book,tab=Tab.Accounts,walletMode=true,dark=night,panel=null,portfolioId=null)}}
            capture(key+"account")
            ui.runOnIdle{model.update{copy(panel=Panel.Investments)}}
            capture(key+"overview")
            cp42Tap("portfolio-pilot")
            capture(key+"portfolio")
            cp42Tap("portfolio-tab-1")
            capture(key+"assets")
            cp42Tap("asset-BBCA")
            capture(key+"holding")
            cp42Tap("holding-Buy")
            cp42Tap("portfolio-event-kind")
            capture(key+"picker")
            cp42Tap("portfolio-kind-Buy")
            cp43Input("portfolio-event-units","10")
            cp43Input("portfolio-event-price","10000")
            cp43Input("portfolio-event-fee","2000")
            cp43Pinned("trade-cash-after")
            cp43Amount("trade-cash-after",Style(night,false).money(1898000))
            cp42Show("portfolio-event-kind")
            capture(key+"buy")
            ui.onNodeWithTag("portfolio-event-review").assertIsEnabled().performClick()
            capture(key+"review")
            assertSame(book,model.state.value.ledger)
            ui.onNodeWithTag("portfolio-event-save").assertIsEnabled().performClick()
            awaitReviewCompletion(model)
            ui.waitForIdle()
            val result=requireNotNull(model.state.value.ledger)
            val balance=result.portfolio("pilot")!!.balance(book.asOf)
            assertEquals(1898000L,balance.cash)
            val bbca=balance.holdings.single{it.symbol=="BBCA"}
            assertEquals(1010L,bbca.units)
            assertEquals(10850L,bbca.price)
            assertEquals(10102000L,bbca.basis)
            assertEquals(24856500L,balance.total)
            assertEquals(book.balances,result.balances)
            assertEquals(book.entries,result.entries)
            cp42Show("holding-symbol-BBCA")
            capture(key+"return")
            androidBack()
            cp42Tap("portfolio-tab-2")
            capture(key+"activity")
            cp42Tap("portfolio-event-buy-BBCA")
            capture(key+"event")
            cp42Tap("portfolio-event-delete-buy-BBCA")
            capture(key+"blocked")
        }
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-mdpi")
    fun cp47States(){
        animationScale(0f)
        val book=signatureBook()
        val p=book.portfolio("pilot")!!
        val model=ui.activity.model
        ui.runOnIdle{
            model.update{copy(dark=false)}
            ui.activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
        }
        fun show(name:String, list:List<Portfolio>,panel:Panel=Panel.Investments,hide:Boolean=false){
            ui.runOnIdle{model.update{copy(panel=null)}}
            ui.waitForIdle()
            ui.runOnIdle{model.update{copy(panel=panel,portfolioId=list.firstOrNull()?.id,walletHidden=hide,
                ledger=book.copy(catalog=book.catalog.copy(portfolios=list)))}}
            capture("cp47-state-"+name)
        }
        val partial=p.copy(events=p.events.filterNot{it.id=="mark-EMAS"})
        val inactive=p.copy(id="disabled",name="Simpanan untuk pendidikan di luar kota tahun depan",enabled=false)
        val cash=Portfolio("cash","Kas cadangan",events=listOf(PortfolioEvent("initial",PortfolioEventKind.Deposit,book.asOf,999999999999L)))
        show("empty",emptyList())
        cp42Tap("portfolio-create")
        capture("cp47-state-create")
        show("missing",listOf(partial,inactive))
        show("cash",listOf(cash),Panel.PortfolioDetail)
        show("inactive",listOf(inactive),Panel.PortfolioDetail)
        show("multi",listOf(p,inactive,cash))
        show("masked",listOf(p),hide=true)
        cp42Tap("portfolio-pilot")
        cp42Tap("portfolio-tab-1")
        cp42Tap("asset-BBCA")
        capture("cp47-state-private")
        show("large",listOf(p),Panel.PortfolioDetail)
        cp42Tap("portfolio-tab-1")
        cp42Tap("asset-BBCA")
        cp42Tap("holding-Buy")
        cp43Input("portfolio-event-units","10")
        cp43Input("portfolio-event-price","10000")
        cp43Pinned("trade-cash-after")
        capture("cp47-state-large-form")
        ui.onNodeWithTag("portfolio-event-review").assertIsEnabled().performClick()
        capture("cp47-state-large-review")
    }


    @Test fun walletEyeReturnsToItsOriginalFaceAfterTouch() {
        animationScale(1f)
        start()
        ui.onNodeWithTag("Accounts").performClick()
        val eye = ui.onNodeWithTag("wallet-visibility")
        // Check the painted face. A stretched icon can still have a square hit target.
        fun face(): Bitmap {
            val rect = bounds("wallet-visibility")
            return ui.runOnIdle {
                val bitmap = Bitmap.createBitmap(rect.width.toInt(),rect.height.toInt(),Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.translate(-rect.left,-rect.top)
                ui.activity.window.decorView.draw(canvas)
                bitmap
            }
        }
        val initial = face()
        eye.performTouchInput { down(center); advanceEventTime(170); up() }
        ui.waitForIdle()
        assertTrue(ui.activity.model.state.value.walletHidden)
        assertFalse(initial.sameAs(face()))
        eye.performTouchInput { click() }
        ui.waitForIdle()
        assertFalse(ui.activity.model.state.value.walletHidden)
        assertTrue(initial.sameAs(face()))
    }

    @Test fun cp46VerticalScrollOnSummaryNeverOpensBalances() {
        animationScale(1f)
        start()
        ui.onNodeWithTag("Accounts").performClick()
        val account=AccountMix(ui.activity.model.state.value.ledger!!.activeBalances()).positive.first().key
        val share=ui.onNodeWithTag("share-"+account.id)
        val summary=ui.onNodeWithTag("portfolio-summary")
        summary.performTouchInput { swipeDown() }
        share.assertDoesNotExist()
        ui.onNodeWithTag("wallet-visibility").performClick()
        summary.performTouchInput { swipeUp() }
        share.assertDoesNotExist()
        ui.onNodeWithTag("workspace").performScrollToIndex(0)
        summary.performClick()
        share.assertIsDisplayed()
        ui.onAllNodes(hasText("Rp",substring=true),useUnmergedTree=true).assertCountEquals(0)
    }

    @Test fun accountScrollNeverTogglesTheBreakdown() {
        animationScale(1f)
        start()
        ui.onNodeWithTag("Accounts").performClick()
        val list=ui.onNodeWithTag("workspace")
        val account=AccountMix(ui.activity.model.state.value.ledger!!.activeBalances()).positive.first().key
        val share=ui.onNodeWithTag("share-"+account.id)
        share.assertDoesNotExist()
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f,58f) }
        share.assertDoesNotExist()
        capture("cp31-scroll-folded")
        ui.onNodeWithTag("portfolio-summary").performClick()
        share.assertIsDisplayed()
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f,15f) }
        share.assertIsDisplayed()
        ui.onNodeWithTag("portfolio-summary").performClick()
        share.assertDoesNotExist()
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f,-73f) }
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f,30f) }
        share.assertDoesNotExist()
    }

    @Test fun shortDeckFoldsBeforeItCanReachTheTop() {
        animationScale(1f)
        start()
        ui.onNodeWithTag("Accounts").performClick()
        ui.onNodeWithTag("wallet-toggle").performClick()
        val book=ui.activity.model.state.value.ledger!!
        val accounts=book.sortedAccounts(AccountSort.Auto)
        fun headers()=accounts.map { bounds("wallet-"+it.id) }
        val before=headers()
        val list=ui.onNodeWithTag("workspace")
        list.performScrollToIndex(0)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f,70f) }
        ui.waitForIdle()
        val after=headers()
        assertTrue(after[1].top-after[0].top < before[1].top-before[0].top-2f)
        after.zipWithNext().forEach { (a,b) -> assertTrue(a.height>=48 && a.bottom<=b.top+1f) }
        assertTrue(after.last().top-after.first().top < before.last().top-before.first().top-40f)
        assertTrue(after.first().width < before.first().width*.91f)
        assertTrue(bounds("account-folio").top < bounds("toolbar").bottom)
        capture("wallet-folded-390")
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f,235f) }
        ui.waitForIdle()
        capture("wallet-compact-390")
        val faces=accounts.map { bounds("face-"+it.id) }
        assertTrue(faces.last().top-faces.first().top < 42f)
        ui.onNodeWithTag("wallet-record-"+accounts.last().id).assertIsDisplayed()
        list.performScrollToIndex(0)
        assertEquals(before,headers())
        assertSame(book,ui.activity.model.state.value.ledger)
    }

    @Test fun pocketPullSettlesWithoutChangingTheBook() {
        animationScale(1f)
        start()
        val before = ui.activity.model.state.value.ledger
        val list = ui.onNodeWithTag("workspace")
        fun position() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        list.performTouchInput { swipe(Offset(center.x,350f),Offset(center.x,395f),400) }
        ui.waitForIdle()
        assertEquals(0f,position(),.001f)
        list.performTouchInput { swipe(Offset(center.x,290f),Offset(center.x,588f),530) }
        ui.waitForIdle()
        assertTrue("threshold should retire the wallet a short distance",position()>0f)
        list.performScrollToIndex(0)
        ui.waitForIdle()
        assertEquals(0f,position(),.001f)
        ui.onNodeWithTag("folio-front").assertIsDisplayed()
        assertSame(before,ui.activity.model.state.value.ledger)
        assertNull(ui.activity.model.state.value.panel)
    }

    @Test fun pocketDoesNotMoveTheListWithReducedMotion() {
        animationScale(0f)
        try {
            start()
            val list = ui.onNodeWithTag("workspace")
            list.performTouchInput { swipe(Offset(center.x,290f),Offset(center.x,588f),530) }
            ui.waitForIdle()
            assertEquals(0f,list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(),.001f)
        } finally { animationScale(1f) }
    }

    @Test fun interruptedEditorAndPocketStayBoundToCurrentState() {
        animationScale(1f)
        start()
        val before = ui.activity.model.state.value.ledger
        val list = ui.onNodeWithTag("workspace")
        ui.mainClock.autoAdvance = false
        try {
            fun frame(scene: String, i: Int) {
                ui.mainClock.advanceTimeBy(32)
                capture("tour-"+scene+"-"+i.toString().padStart(2,'0'))
            }
            list.performTouchInput { down(Offset(center.x,290f)) }
            for (i in 1..18) {
                list.performTouchInput { moveBy(Offset(0f,12f),32L) }
                frame("stretch",i)
            }
            list.performTouchInput { up() }
            for (i in 1..24) frame("spill",i)
            ui.mainClock.advanceTimeBy(700)
            list.performTouchInput { down(Offset(center.x,310f)) }
            for (i in 1..16) {
                list.performTouchInput { moveBy(Offset(0f,7f),32L) }
                frame("recover",i)
            }
            list.performTouchInput { up() }
            ui.mainClock.advanceTimeBy(1200)
            ui.onNodeWithTag("add").performClick()
            ui.mainClock.advanceTimeBy(1200)
            for (kind in listOf("Income","Transfer","Expense","Transfer","Income")) {
                ui.onNodeWithTag(kind).performClick()
                ui.mainClock.advanceTimeBy(64)
            }
            ui.mainClock.advanceTimeBy(1200)
            ui.onNodeWithTag("payment").assertExists()
            ui.onNodeWithTag("swap-accounts").assertDoesNotExist()
            for ((i,digits) in listOf("1","12","125","1250","12500","125000").withIndex()) {
                ui.onNodeWithTag("amount").performTextReplacement(digits)
                for (f in 1..4) frame("edit",4*i+f)
            }
            for (i in 25..34) frame("edit",i)
            assertEquals("125000",ui.activity.model.state.value.draft!!.digits)
        } finally { ui.mainClock.autoAdvance=true }
        assertSame(before,ui.activity.model.state.value.ledger)
    }

    @Test fun motionTourUsesRealViewsAndImmediatePrivacy() {
        animationScale(1f)
        start()
        val before=ui.activity.model.state.value.ledger
        ui.mainClock.autoAdvance=false
        try {
            fun view(tag:String,scene:String) {
                ui.onNodeWithTag(tag).performClick()
                for(i in 1..24) {
                    ui.mainClock.advanceTimeBy(32)
                    if(scene=="veil") ui.onAllNodes(hasText("Rp",substring=true),useUnmergedTree=true).assertCountEquals(0)
                    capture("tour-"+scene+"-"+i.toString().padStart(2,'0'))
                }
                ui.mainClock.advanceTimeBy(520)
            }
            view("Journal","journal")
            view("journal-map","activity")
            view("journal-map","list")
            view("Dashboard","pocket")
            view("Accounts","accounts")
            view("portfolio-summary","hero")
            ui.onNodeWithTag("portfolio-summary").performClick()
            ui.mainClock.advanceTimeBy(1400)
            view("wallet-toggle","deck")
            view("wallet-visibility","veil")
            view("wallet-visibility","unveil")
            view("directory","menu")
            view("close","dismiss")
            view("add","add")
            view("Transfer","transfer")
            view("Income","income")
        } finally { ui.mainClock.autoAdvance=true }
        assertSame(before,ui.activity.model.state.value.ledger)
    }

    @Test fun expandAccountCompositionAndTraceItsOwnJournal() {
        start()
        val model=ui.activity.model
        val ledger=model.state.value.ledger!!
        val account=AccountMix(ledger.balances).positive.first().key
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Accounts,dark=true) } }
        val summary=ui.onNodeWithTag("portfolio-summary")
        val line=ui.onNodeWithTag("share-"+account.id)
        line.assertDoesNotExist()
        summary.assertIsDisplayed().performClick()
        line.assertIsDisplayed()
        assertTrue(bounds("portfolio-summary").bottom<=bounds("share-"+account.id).top)
        capture("accounts-shares-id-390")
        summary.performClick()
        line.assertDoesNotExist()
        summary.performClick()
        line.performClick()
        ui.waitForIdle()
        val state=model.state.value
        assertEquals(Tab.Journal,state.tab)
        assertEquals(JournalFilter(accountId=account.id),state.filters)
        val entries=ledger.journalResult(state.journalQuery(ledger)).groups.values.flatten()
        assertTrue(entries.isNotEmpty())
        assertTrue(entries.all { it.account.id==account.id })
        assertEquals(ledger.balances.getValue(account),account.opening+entries.sumOf { it.signed })
        assertSame(ledger,state.ledger)
        capture("accounts-journal-id-390")
    }

    @Test fun chooseBarPairAndInspectOnlyItsExpenseOrIncomeEntries() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val view=book.months[2]
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Analysis) } }
        val bar=ui.onNodeWithTag("bar-"+view.month)
        bar.assertIsDisplayed().performTouchInput { click() }.assertIsSelected()
        ui.waitForIdle()
        assertEquals(2,model.state.value.offset)
        assertTrue(bounds("flow-Income").right<=bounds("flow-Expense").left)
        capture("analysis-choice-id-390")
        for (kind in listOf(Kind.Expense,Kind.Income)) {
            ui.onNodeWithTag("flow-"+kind.name).performClick()
            ui.waitForIdle()
            val state=model.state.value
            val result=book.journalResult(state.journalQuery(book))
            assertEquals(Tab.Journal,state.tab)
            assertEquals(JournalFilter(kind=kind,monthOnly=true,cashOnly=true),state.filters)
            assertEquals(if(kind==Kind.Income)view.income else 0L,result.income)
            assertEquals(if(kind==Kind.Expense)view.expense else 0L,result.expense)
            assertTrue(result.groups.keys.all { java.time.YearMonth.from(it)==view.month })
            if (kind==Kind.Expense) capture("analysis-expenses-id-390")
            ui.onNodeWithTag("Analysis").performClick()
            bar.assertIsSelected()
        }
        assertSame(book,model.state.value.ledger)
    }

    @Test fun customizePreviewKeepsNativeTilesAndCancelsUnsavedReorder() {
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,dark=true) } }
        ui.onNodeWithTag("balance-config").performClick()
        ui.onNodeWithTag("save-layout").assertIsDisplayed()
        capture("widgets-order-id-390")
        ui.onNodeWithTag("layout-browse").performClick()
        ui.onNodeWithTag("layout-search").performTextInput("anggaran")
        capture("widgets-browse-id-390")
        ui.onNodeWithTag("add-widget-budget").performClick()
        ui.onNodeWithTag("layout-list").performScrollToNode(hasTestTag("up-budget"))
        ui.onNodeWithTag("up-budget").performClick()
        ui.waitForIdle()
        assertEquals(WidgetId.Budget,model.state.value.widgetDraft!![3].id)
        assertEquals(defaultWidgets,model.state.value.widgets)
        ui.onNodeWithTag("save-layout").assertIsDisplayed().performClick()
        ui.onNodeWithTag("balance").assertIsDisplayed()
        ui.onNodeWithTag("insight-bills").assertIsDisplayed()
        ui.onNodeWithTag("insight-spending").assertIsDisplayed()
        capture("widgets-saved-id-390")
        ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag("widget-budget"))
        ui.onNodeWithTag("widget-budget").assertIsDisplayed()
        val saved=model.state.value.widgets
        ui.onNodeWithTag("balance-config").performClick()
        ui.onNodeWithTag("layout-reset").performClick()
        ui.waitForIdle()
        assertEquals(defaultWidgets,model.state.value.widgetDraft)
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertNull(model.state.value.widgetDraft)
        assertEquals(saved,model.state.value.widgets)
    }

    @Test fun inspectByTapDragAndDayButtonsThenOpenOnlyThatJournalDay() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val month=book.months.first()
        val s=Style(true,false)
        ui.runOnIdle { model.update { copy(english=false,panel=Panel.Trend) } }
        val chart=ui.onNodeWithTag("daily-chart")
        chart.assertIsDisplayed().performTouchInput { click(Offset(6f,center.y)) }
        ui.onNodeWithTag("day-label").assertTextEquals(s.day(month.points.first().date)+" "+month.month.year)
        ui.onNodeWithTag("day-prev").assertIsNotEnabled()
        ui.onNodeWithTag("day-next").performClick()
        ui.onNodeWithTag("day-balance").assertTextEquals(s.money(month.points[1].value))
        capture("balance-by-day-id-390")
        chart.performTouchInput { swipe(Offset(12f,center.y),Offset(width-7f,center.y),320L) }
        ui.onNodeWithTag("day-next").assertIsNotEnabled()
        val point=month.points.last { p -> month.entries.any { it.date==p.date } }
        chart.performSemanticsAction(SemanticsActions.SetProgress) { it(month.points.indexOf(point).toFloat()) }
        ui.onNodeWithTag("day-balance").assertTextEquals(s.money(point.value))
        ui.onNodeWithTag("day-journal").assertIsEnabled().performClick()
        ui.waitForIdle()
        val state=model.state.value
        assertEquals(Tab.Journal,state.tab)
        assertEquals(JournalFilter(from=point.date,until=point.date),state.filters)
        assertEquals(setOf(point.date),book.journalResult(state.journalQuery(book)).groups.keys)
        assertSame(book,state.ledger)
        capture("journal-day-id-390")
        ui.onNodeWithTag("remove-day").performClick()
        ui.waitForIdle()
        assertEquals(JournalFilter(),model.state.value.filters)
    }

    @Test fun directorySearchFindsToolsAndReportsAcrossLanguages() {
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,dark=true) } }
        ui.onNodeWithTag("directory").performClick()
        capture("directory-dark-id-390")
        val search=ui.onNodeWithTag("menu-search")
        search.performTextReplacement("passkey")
        ui.onNodeWithTag("feature-Security").assertIsDisplayed()
        capture("directory-auth-id-390")
        search.performTextReplacement("undangan")
        ui.onNodeWithTag("feature-Sharing").assertIsDisplayed()
        search.performTextReplacement("cicilan")
        ui.onNodeWithTag("feature-Loans").assertIsDisplayed()
        search.performTextReplacement("mutasi")
        ui.onNodeWithTag("feature-ImportExport").assertIsDisplayed()
        search.performTextReplacement("Pembayaran parkir bandara")
        ui.onNodeWithTag("menu-count").assertIsDisplayed()
        ui.onNodeWithText("Menu tidak ditemukan").assertIsDisplayed()
        ui.onNodeWithTag("menu-clear-empty").assertIsDisplayed()
        capture("directory-empty-id-390")
        ui.onNodeWithTag("menu-clear-empty").performClick()
        ui.onNodeWithTag("menu-clear-empty").assertDoesNotExist()
        search.performTextReplacement("uji")
        ui.onNodeWithTag("menu-search-clear").performClick()
        search.performTextReplacement("investasi")
        capture("directory-search-id-390")
        search.performTextReplacement("net worth")
        ui.onNodeWithTag("menu-report-NetWorth").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(Panel.Report,model.state.value.panel)
        assertEquals(ReportKind.NetWorth,model.state.value.report)
    }

    @Test fun changingPeriodClearsOnlyConflictingDateScopesAndChipsRemoveOneRule() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val criteria=JournalFilter(kind=Kind.Expense,minimum=50000,maximum=200000,window=JournalWindow.Quarter)
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal,filters=criteria,panel=Panel.Period) } }
        val first=book.months.first().month
        val next=book.months.indexOfFirst { it.month.year==first.year && it.month!=first }
        assertTrue(next>0)
        ui.onNodeWithTag("period-$first").assertIsSelected()
        capture("period-grid-id-390")
        ui.onNodeWithTag("period-"+book.months[next].month).performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(next,model.state.value.offset)
        val expected=criteria.copy(monthOnly=true,window=null)
        assertEquals(expected,model.state.value.filters)
        ui.onNodeWithTag("remove-min").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(expected.copy(minimum=null),model.state.value.filters)
        tap("journal-kinds")
        ui.onNodeWithTag("quick-Expense").assertIsSelected()
        assertTrue(bounds("toolbar").height<=60f)
        capture("journal-single-rule-id-390")
        assertSame(book,model.state.value.ledger)
    }

    @Test fun pickerChoicesKeepDraftAndDoNotRepeatSearchForThreePaymentTypes() {
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false) } }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").performTextInput("275000")
        ui.onNodeWithTag("payment").performClick()
        ui.onNodeWithTag("pickerSearch").assertDoesNotExist()
        capture("payment-choice-id-390")
        ui.onNodeWithTag("pick-qris").assertIsDisplayed().performClick()
        ui.onNodeWithTag("source").performClick()
        val draft=model.state.value.draft!!
        ui.onNodeWithTag("pick-"+draft.from.id).assertIsSelected()
        capture("account-choice-id-390")
        ui.onNodeWithTag("pickerSearch").performTextInput("xyz-no-account")
        ui.onNodeWithTag("picker-empty").assertIsDisplayed()
        ui.onNodeWithTag("pickerSearch-clear").performClick()
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("other").performClick()
        ui.onNodeWithTag("picker-category-create").assertIsDisplayed()
        capture("category-choice-id-390")
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertEquals("qris",model.state.value.draft!!.payment)
        assertEquals("275000",model.state.value.draft!!.digits)
    }

    @Test fun clockAcceptsDigitsAndPastedTimesWithoutMovingTheDraftUntilApply() {
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false) } }
        ui.onNodeWithTag("add").performClick()
        val draft=model.state.value.draft!!
        ui.onNodeWithTag("entry-date").performClick()
        val today=requireNotNull(model.state.value.ledger).asOf
        ui.onNodeWithTag("quick-date-"+today.plusDays(1)).performScrollTo().performClick()
        capture("calendar-tomorrow-id-390",dialog=true)
        ui.onNodeWithTag("date-"+today.plusDays(1)).assertIsSelected()
        assertEquals(draft,model.state.value.draft)
        ui.onNodeWithTag("quick-date-$today").performScrollTo().performClick()
        ui.onNodeWithTag("date-$today").assertIsSelected()
        val field=ui.onNodeWithTag("transaction-clock")
        field.performScrollTo().performTextReplacement("2360")
        ui.onNodeWithTag("date-apply").assertIsNotEnabled()
        field.performTextReplacement("0715")
        assertEquals(draft,model.state.value.draft)
        ui.onNodeWithTag("date-apply").assertIsEnabled()
        capture("calendar-clock-id-390")
        field.performTextReplacement("08:45")
        ui.onNodeWithTag("date-apply").performClick()
        ui.waitForIdle()
        assertEquals(java.time.LocalTime.of(8,45),model.state.value.draft!!.time)
        for (length in 0..4) {
            val raw="2359".take(length)
            val transformed=ClockDisplay.filter(androidx.compose.ui.text.AnnotatedString(raw))
            val map=transformed.offsetMapping
            for (i in 0..length) assertEquals(i,map.transformedToOriginal(map.originalToTransformed(i)))
            for (i in 0..transformed.text.length) assertTrue(map.transformedToOriginal(i) in 0..length)
        }
        assertNull(parseClockDigits("2400"))
        assertNull(parseClockDigits("09"))
        assertEquals(java.time.LocalTime.MIDNIGHT,parseClockDigits("0000"))
    }

    @Test fun reportTilesAndCatalogRowsReturnToTheSameBook() {
        start()
        val model = ui.activity.model
        val book = model.state.value.ledger
        ui.onNodeWithTag("Analysis").performClick()
        for (report in ReportKind.entries) {
            val tag = "report-" + report.name
            val list = ui.onNodeWithTag("workspace")
            list.performScrollToNode(hasTestTag(tag))
            // A node can intersect the viewport while still under the floating
            // dock. Scroll its whole row into the touchable portion first.
            val bottom = bounds("add").top
            val overlap = bounds(tag).bottom - bottom
            if (overlap >= 0f) {
                list.performSemanticsAction(SemanticsActions.ScrollBy) {
                    it(0f, overlap + 160f)
                }
                ui.waitForIdle()
            }
            assertTrue(tag, bounds(tag).center.y in bounds("toolbar").bottom..bottom)
            if (report == ReportKind.Pivot) capture("analysis-grid-scroll-390")
            ui.onNodeWithTag(tag).assertIsDisplayed().performTouchInput { click() }
            ui.waitForIdle()
            assertEquals(tag, Panel.Report, model.state.value.panel)
            assertEquals(report, model.state.value.report)
            ui.onNodeWithTag("close").performClick()
            ui.waitForIdle()
            assertNull(model.state.value.panel)
            assertEquals(Tab.Analysis, model.state.value.tab)
            assertSame(book, model.state.value.ledger)
        }
    }

    @Test fun localizedWorkspacesKeepToolsAndEditorInReach() {
        start()
        val model = ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,dark=true) } }
        for (tab in Tab.entries) {
            ui.onNodeWithTag(tab.name).performClick().assertIsSelected()
            ui.onNodeWithTag("directory").assertIsDisplayed().assertHasClickAction()
            assertTrue(bounds("toolbar").height <= 60f)
            assertTrue(bounds("workspace").top <= bounds("toolbar").top)
            capture("workspace-"+tab.name.lowercase()+"-id-390")
        }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").performTextInput("185000")
        ui.onNodeWithTag("note").performTextInput("Belanja mingguan")
        ui.onNodeWithTag("save").assertIsEnabled()
        capture("editor-filled-id-390")
        ui.onNodeWithTag("Transfer").performClick().assertIsSelected()
        ui.onNodeWithTag("payment").assertDoesNotExist()
        assertEquals("185000",model.state.value.draft!!.digits)
        assertEquals("Belanja mingguan",model.state.value.draft!!.note)
        capture("editor-transfer-id-390")
    }

    @Test fun namedJournalFiltersLoadIntoADraftAndRequireDeletionConfirmation() {
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal,panel=Panel.Filters) } }
        fun tap(tag:String) { ui.onNodeWithTag(tag).performScrollTo().performClick() }
        tap("filter-dates")
        tap("filter-window-Quarter")
        capture("journal-dates-id-390")
        ui.onNodeWithTag("filter-back").assertIsDisplayed().performClick()
        tap("filter-views")
        ui.onNodeWithTag("view-name").performScrollTo().performTextInput("Tiga bulan")
        tap("view-save")
        capture("journal-saved-view-id-390")
        ui.onNodeWithTag("filter-reset").assertIsDisplayed().performClick()
        tap("filter-views")
        tap("view-load-0")
        assertFalse(model.state.value.filters.active)
        ui.onNodeWithTag("filter-apply").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(JournalWindow.Quarter,model.state.value.filters.window)
        tap("journal-filters")
        tap("filter-views")
        tap("view-options-0")
        capture("cp40-view-options")
        tap("view-remove-0")
        capture("cp40-view-delete")
        assertEquals(1,model.state.value.journalViews.size)
        tap("view-confirm")
        ui.waitForIdle()
        assertTrue(model.state.value.journalViews.isEmpty())
        assertEquals(JournalWindow.Quarter,model.state.value.filters.window)
    }

    @Test fun drillThroughUsesTheExactPivotScopeAndExportClosesToTheSameResult() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        fun tap(tag:String) { ui.onNodeWithTag(tag).performScrollTo().performClick() }
        ui.runOnIdle { model.update { copy(english=false,panel=Panel.Report,report=ReportKind.Pivot) } }
        tap("pivot-row-0")
        tap("pivot-journal")
        ui.waitForIdle()
        val initial=model.state.value
        val row=book.pivot(book.months.first(),PivotAxis.Category).first()
        assertEquals(pivotFilter(PivotAxis.Category,row.key),initial.filters)
        assertEquals(Tab.Journal,initial.tab)
        ui.onNodeWithTag("journal-count",useUnmergedTree=true).assertTextEquals(row.count.toString())
        capture("journal-pivot-id-390")
        tap("journal-periods")
        tap("journal-export")
        ui.onNodeWithTag("export-from").assertDoesNotExist()
        tap("export-format-Csv")
        capture("journal-scoped-export-id-390")
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertFalse(model.state.value.journalExport)
        assertEquals(initial.filters,model.state.value.filters)
        tap("journal-filters")
        ui.onNodeWithTag("filter-reset").assertIsDisplayed().performClick()
        tap("filter-amount")
        ui.onNodeWithTag("filter-min").performScrollTo().performTextInput("50000")
        ui.onNodeWithTag("filter-max").performScrollTo().performTextInput("20000")
        ui.onNodeWithTag("filter-apply").assertIsNotEnabled()
        assertEquals(initial.filters,model.state.value.filters)
        capture("journal-invalid-range-id-390")
        ui.onNodeWithTag("filter-max").performTextReplacement("200000")
        ui.onNodeWithTag("filter-apply").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(JournalFilter(minimum=50000,maximum=200000),model.state.value.filters)
        tap("journal-kinds")
        tap("quick-Expense")
        ui.onNodeWithTag("quick-Expense").assertIsSelected()
        capture("journal-expenses-id-390")
        tap("journal-filters")
        ui.onNodeWithTag("filter-reset").assertIsDisplayed().performClick()
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertEquals(Kind.Expense,model.state.value.filters.kind)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun lowEffectPreferenceAndLocalStorageAreIndependentOfSimulatedLogin() {
        start()
        val model=ui.activity.model
        val initial=model.state.value
        ui.runOnIdle { model.update { copy(english=false,panel=Panel.General) } }
        ui.onNodeWithTag("general-lightweight").performScrollTo().assertIsOff().performClick()
        ui.onNodeWithTag("general-lightweight").assertIsOn()
        assertTrue(model.state.value.shell().opaqueDock)
        capture("general-lightweight-id-390")
        ui.runOnIdle { model.update { copy(panel=Panel.Security) } }
        ui.onNodeWithTag("storage-choice").performScrollTo().performClick()
        ui.onNodeWithTag("storage-cancel").performScrollTo().performClick()
        assertEquals(DiskStatus.Off,model.storage.state.value)
        assertEquals(initial.securityLab,model.state.value.securityLab)
        assertSame(initial.ledger,model.state.value.ledger)
    }

    @Test fun dualColumnReviewShowsDirectionAndBlocksAmbiguousRowsBeforeCommit() {
        start()
        val model=ui.activity.model
        val l=model.state.value.ledger!!
        val d=l.asOf
        ui.runOnIdle {
            model.update { copy(english=false,panel=Panel.StatementImport) }
            model.mapStatementText("Tanggal,Debit,Kredit,Keterangan\n$d,35000,,Buku uji\n$d,,19000,Bonus uji\n$d,10,20,Ganda")
        }
        ui.waitUntil(20000) { ui.activity.model.state.value.csv.stage==CsvStage.Map }
        ui.onNodeWithTag("csv-map-credit").performScrollTo().assertIsDisplayed()
        capture("statement-debit-credit-id-390")
        ui.onNodeWithTag("csv-review").performClick()
        ui.waitUntil(20000) { ui.activity.model.state.value.csv.stage==CsvStage.Review }
        assertEquals(setOf(1,2),model.state.value.csv.selected)
        assertEquals(1,model.state.value.csv.preview!!.invalid)
        ui.onNodeWithTag("csv-impact").assertExists()
        capture("statement-dual-review-id-390")
        ui.onNodeWithTag("csv-flagged").performScrollTo().performClick()
        ui.onNodeWithTag("csv-row-1").assertDoesNotExist()
        ui.onNodeWithTag("csv-row-3").assertIsNotEnabled()
        ui.onNodeWithText("Debit dan kredit terisi",substring=true,useUnmergedTree=true).assertExists()
        assertEquals(setOf(1,2),model.state.value.csv.selected)
        ui.onNodeWithTag("csv-hidden").assertTextEquals("2 baris terpilih di luar tampilan ini tetap diimpor.")
        capture("statement-flagged-id-390")
        assertSame(l,model.state.value.ledger)
    }

    @Test fun optionalInvestmentsRespectPeriodChangesAndBudgetUsesReadOnlyScenarios() {
        start()
        val model=ui.activity.model
        val l=model.state.value.ledger!!.withTestInvestments()
        ui.runOnIdle { model.update { copy(english=false,ledger=l,panel=Panel.Report,report=ReportKind.NetWorth) } }
        fun awaitMark() {
            ui.waitUntil(15_000) { ui.onAllNodesWithTag("worth-p:lab").fetchSemanticsNodes().isNotEmpty() }
        }
        fun tap(tag:String) { ui.onNodeWithTag(tag).performScrollTo().performClick() }
        awaitMark()
        tap("worth-p:lab")
        tap("worth-v:lab")
        ui.onNodeWithTag("worth-combined").performScrollTo().assertIsDisplayed()
        capture("investment-worth-id-390")
        tap("report-prev")
        awaitMark()
        ui.onNodeWithTag("worth-p:lab").assertIsNotEnabled()
        ui.onNodeWithTag("worth-combined").assertDoesNotExist()
        capture("investment-gap-id-390")
        ui.runOnIdle { model.update { copy(panel=Panel.Budget) } }
        tap("budget-compare")
        tap("budget-gap-3")
        ui.onNodeWithTag("budget-variance").performScrollTo().assertIsDisplayed()
        capture("budget-comparison-id-390")
        assertSame(l,model.state.value.ledger)
    }

    @Test fun journalSlipLandingAndToolbarPreserveReadingAndTargets() {
        animationScale(1f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle { model.update { copy(dark=true,english=false) } }
        ui.waitForIdle()
        val record="journal-record-"+book.allJournalRows.groups.values.first().first().id
        val day="journal-day-"+book.allJournalRows.groups.keys.first()
        val film=System.getenv("LAJUR_JOURNAL_CAPTURE")=="1"
        var frame=0
        fun advance(steps:Int) {
            repeat(steps) {
                ui.mainClock.advanceTimeBy(32)
                if(film) capture("slip-frame-"+(frame++).toString().padStart(3,'0'))
            }
        }
        ui.mainClock.autoAdvance=false
        try {
            tap("Journal")
            advance(5)
            val falling=bounds(day).top
            advance(27)
            val resting=bounds(day).top
            val calendar=ui.onNodeWithTag("journal-calendar-"+book.allJournalRows.groups.keys.first(),
                useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
            assertEquals(calendar.width,calendar.height,.1f)
            ui.onNodeWithTag("issuer-gopay",useUnmergedTree=true).assertIsDisplayed()
            assertTrue(falling<resting)
            val cells=listOf("search","journal-filters","journal-order","journal-kinds","journal-periods","journal-select").map(::bounds)
            cells.forEach { assertTrue(it.width>=47f && it.height>=47f) }
            cells.zipWithNext().forEach { (a,b) -> assertTrue(a.bottom<=b.top || (a.right<=b.left && a.top==b.top)) }
            ui.onNodeWithTag("quick-all").assertDoesNotExist()
            val top=bounds("journal-summary")
            tap("journal-kinds")
            advance(4)
            val expanding=bounds(day).top
            advance(19)
            assertTrue(expanding>resting && expanding<bounds(day).top)
            assertEquals(top,bounds("journal-summary"))
            tap("journal-kinds")
            advance(24)
            assertEquals(resting,bounds(day).top,1f)
            tap("search")
            advance(20)
            // The two-row toolbar starts with a wider search field. Focusing
            // it must release at least one full target of additional space.
            assertTrue(bounds("search").width>=cells.first().width+48f)
            ui.onNodeWithTag("journal-clear").assertIsDisplayed()
            tap("journal-clear")
            advance(24)
            assertEquals(cells.first(),bounds("search"))
            tap(record)
            advance(24)
            assertEquals(Panel.Receipt,model.state.value.panel)
            assertSame(book,model.state.value.ledger)
        } finally { ui.mainClock.autoAdvance=true }
    }

    @Test fun journalSlipFoldInterpolatesAndTheScheduleHasItsOwnTarget() {
        animationScale(1f)
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal) } }
        val start=bounds("journal-summary").height
        ui.mainClock.autoAdvance=false
        try {
            tap("journal-summary")
            ui.mainClock.advanceTimeBy(128L)
            val middle=bounds("journal-summary").height
            ui.mainClock.advanceTimeBy(800L)
            val end=bounds("journal-summary").height
            assertTrue("opening: $start $middle $end",middle>start && middle<end)
            ui.onNodeWithTag("journal-summary").performTouchInput { click(Offset(center.x,height*.73f)) }
            ui.mainClock.advanceTimeBy(96L)
            val closing=bounds("journal-summary").height
            ui.mainClock.advanceTimeBy(800L)
            assertTrue("closing: $end $closing $start",closing>start && closing<end)
            assertEquals(start,bounds("journal-summary").height,1f)
        } finally { ui.mainClock.autoAdvance=true }
        tap("journal-upcoming")
        ui.waitForIdle()
        assertEquals(Panel.Planned,model.state.value.panel)
    }

    @Test fun journalSlipPlanningLinksReturnWithTheirScheduleFilters() {
        start()
        val model=ui.activity.model
        val ledger=model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal,panel=Panel.Planned) } }
        fun press(tag:String) { ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick() }
        val cta=bounds("plan-record")
        val tool=bounds("plan-filter")
        assertTrue(tool.height>=47f && tool.width>=47f && cta.right<tool.left)
        press("plan-filter")
        press("plan-period-Week")
        ui.onNodeWithTag("plan-filtered").assertDoesNotExist()
        ui.onNodeWithTag("plan-period-Week").assertIsSelected()
        capture("schedule-filter-id-390")
        for((tag,panel) in listOf("budget" to Panel.Budget,"bills" to Panel.Bills,"trackers" to Panel.Trackers,"goals" to Panel.Goals)) {
            press("planning-"+tag)
            ui.waitForIdle()
            assertEquals(panel,model.state.value.panel)
            if(panel==Panel.Goals) ui.onNodeWithTag("close").performClick()
            else ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
            ui.waitForIdle()
            assertEquals(Panel.Planned,model.state.value.panel)
            ui.onNodeWithTag("plan-period-Week").assertIsSelected()
        }
        capture("schedule-planning-id-390")
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertEquals(Panel.Planned,model.state.value.panel)
        ui.onNodeWithTag("plan-period-Week").assertDoesNotExist()
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertNull(model.state.value.panel)
        assertSame(ledger,model.state.value.ledger)
    }

    @Test fun journalSlipFilterIdentityAndPeriodSummary() {
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal) } }
        fun press(tag:String) { ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick() }
        press("journal-periods")
        capture("journal-period-summary-id-390")
        press("journal-filters")
        press("filter-kind")
        capture("journal-filter-type-id-390")
        press("filter-kind-Income")
        press("filter-account")
        capture("journal-filter-account-id-390")
        ui.onNodeWithTag("filter-back").assertIsDisplayed().performClick()
        press("filter-category")
        capture("journal-filter-category-id-390")
        ui.onNodeWithTag("filter-apply").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(Kind.Income,model.state.value.filters.kind)
    }

    @Test fun journalSlipSelectionSpansPagesWithoutChangingTheBook() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal) } }
        fun tap(tag:String) { ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick() }
        tap("journal-select")
        tap("batch-row-0")
        tap("batch-page-next")
        ui.onNodeWithTag("batch-row-0").assertIsOff()
        tap("batch-row-0")
        tap("batch-only")
        ui.onNodeWithTag("batch-row-0").assertIsOn()
        ui.onNodeWithTag("batch-row-1").assertIsOn()
        ui.onNodeWithTag("batch-row-2").assertDoesNotExist()
        tap("batch-page")
        ui.onNodeWithTag("batch-next").assertIsNotEnabled()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun journalSlipSelectionSurvivesSearchAndReview() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal) } }
        fun tap(tag:String) { ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick() }
        tap("journal-select")
        tap("batch-row-0")
        ui.onNodeWithTag("batch-find").performScrollTo().performTextInput("zzzzzzzx")
        ui.onNodeWithTag("batch-row-0").assertDoesNotExist()
        tap("batch-only")
        ui.onNodeWithTag("batch-row-0").assertIsOn()
        ui.onNodeWithTag("batch-row-1").assertDoesNotExist()
        ui.onNodeWithTag("batch-next").assertIsDisplayed().performClick()
        capture("journal-actions-id-390")
        tap("batch-Category")
        capture("journal-batch-category-id-390")
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithTag("batch-edit-selection").assertIsDisplayed().performClick()
        ui.onNodeWithTag("batch-row-0").assertIsOn()
        ui.onNodeWithTag("batch-none").assertIsDisplayed().performClick()
        ui.onNodeWithTag("batch-next").assertIsNotEnabled()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun journalSlipDraftClearIsLocalAndSearchClearsIndependently() {
        start()
        val model=ui.activity.model
        val initial=JournalFilter(minimum=50000)
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal,filters=initial,panel=Panel.Filters) } }
        ui.onNodeWithTag("filter-clear-amount").performScrollTo().performClick()
        ui.onNodeWithTag("filter-clear-amount").assertDoesNotExist()
        assertEquals(initial,model.state.value.filters)
        ui.onNodeWithTag("filter-apply").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(JournalFilter(),model.state.value.filters)
        capture("journal-slip-id-390")
        ui.onNodeWithTag("search").performScrollTo().performTextInput("sabun")
        ui.waitForIdle()
        assertEquals("sabun",model.state.value.filter)
        capture("journal-slip-search-id-390")
        ui.onNodeWithTag("journal-clear").performClick()
        ui.waitForIdle()
        assertEquals("",model.state.value.filter)
    }

    @Test fun batchReviewRequiresConfirmationAndUndoRestoresTheJournal() {
        start()
        val model=ui.activity.model
        val ledger=model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal) } }
        fun tap(tag:String) { ui.onNodeWithTag(tag).performScrollTo().performClick() }
        tap("journal-select")
        tap("batch-row-0")
        tap("batch-row-1")
        ui.onNodeWithTag("batch-row-0").assertIsOn()
        capture("batch-selection-id-390")
        ui.onNodeWithTag("batch-next").assertIsDisplayed().performClick()
        tap("batch-Trash")
        capture("batch-review-id-390")
        assertSame(ledger,model.state.value.ledger)
        ui.onNodeWithTag("batch-confirm").assertIsDisplayed().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.saved }
        assertEquals(ledger.entries.size-2,model.state.value.ledger!!.entries.size)
        tap("undo")
        ui.waitForIdle()
        assertSame(ledger,model.state.value.ledger)
    }

    @Test fun periodReportsSwitchAxesAndNavigateHistoryWithoutPosting(){
        start()
        val model=ui.activity.model
        val ledger=model.state.value.ledger!!
        fun openReport(kind:ReportKind) {
            ui.runOnIdle { model.update { copy(english=false,panel=Panel.Report,report=kind,offset=0) } }
            ui.waitForIdle()
        }
        openReport(ReportKind.Pivot)
        for (axis in listOf("Account","Payment","Payee","Category")) {
            ui.onNodeWithTag("pivot-"+axis).performScrollTo().performClick()
            ui.onNodeWithTag("pivot-"+axis).assertIsSelected()
            ui.onNodeWithTag("pivot-row-0").assertExists()
        }
        capture("pivot-categories-id-390")
        ui.onNodeWithTag("pivot-row-0").performScrollTo().performClick()
        ui.onNodeWithTag("pivot-detail",useUnmergedTree=true).performScrollTo()
        capture("pivot-detail-id-390")
        openReport(ReportKind.NetWorth)
        ui.onNodeWithTag("report-prev").performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(1,model.state.value.offset)
        capture("net-worth-history-id-390")
        openReport(ReportKind.Trends)
        ui.onNodeWithTag("trend-gap-3").performScrollTo().performClick()
        ui.onNodeWithTag("trend-gap-3").assertIsSelected()
        capture("trends-comparison-id-390")
        openReport(ReportKind.Drivers)
        capture("balance-drivers-id-390")
        assertSame(ledger,model.state.value.ledger)
    }

    @Test fun localStorageRequiresExplicitOptInAndAllowsCancellation(){
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,panel=Panel.General) } }
        ui.onNodeWithTag("storage-choice").performScrollTo().performClick()
        ui.onNodeWithTag("storage-confirm").assertIsDisplayed()
        assertTrue(bounds("storage-confirm").bottom + 30f <= bounds("sheet").bottom)
        assertTrue(bounds("storage-cancel").bottom + 11f <= bounds("storage-confirm").top)
        capture("storage-opt-in-id-390")
        ui.onNodeWithTag("storage-cancel").performClick()
        ui.onNodeWithTag("storage-confirm").assertDoesNotExist()
        assertEquals(DiskStatus.Off,model.storage.state.value)
    }
    // Synchronize with Robolectric's main looper as well as the worker dispatcher.
    // A direct StateFlow read alone can leave a posted continuation queued.
    private fun awaitRefundWrite(expected: Long? = null, removed: Boolean = false) {
        ui.waitUntil(15_000) { !ui.activity.model.state.value.saving }
        ui.runOnIdle {
            val state = ui.activity.model.state.value
            assertFalse("Refund mutation rejected", state.saveFailed)
            val links = state.ledger!!.refunds
            if (removed) assertTrue("Removal did not commit", links.isEmpty())
            else {
                assertEquals("Expected exactly one committed link", 1, links.size)
                if (expected != null) assertEquals(expected, links.single().amount)
            }
        }
    }

    @Test fun linkFromCreditAndIsolateBothOriginalRowsInJournal(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val credit=book.entries.filter{it.refundable()&&it.signed>0}.maxBy{it.date}
        val purchase=book.refundCandidates(credit).first()
        ui.runOnIdle { model.update{copy(english=false,tab=Tab.Journal,panel=Panel.Receipt,receipt=credit)} }
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().performClick()}
        tap("refund-preview")
        tap("refund-row-"+purchase.id)
        ui.onNodeWithTag("refund-save").assertIsEnabled()
        tap("refund-save")
        awaitRefundWrite()
        val current=model.state.value.ledger!!
        assertEquals(purchase.id,current.refunds.single().original)
        assertEquals(credit.id,current.refunds.single().refund)
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        ui.onNodeWithTag("journal-refunds").performClick()
        ui.waitForIdle()
        ui.onNodeWithTag("journal-net-"+credit.id, useUnmergedTree=true).assertExists()
        ui.onNodeWithTag("journal-net-"+purchase.id, useUnmergedTree=true).assertExists()
        ui.onNodeWithTag("journal-refunds").assertIsOn()
        capture("refund-journal-id-390")
        ui.onNodeWithTag("journal-refunds").performClick()
        ui.onNodeWithTag("journal-refunds").assertIsOff()
        assertSame(current,model.state.value.ledger)
    }
    @Test fun linkRefundReopenChangeFromCreditAndConfirmRemoval(){
        start()
        val model=ui.activity.model
        val before=model.state.value.ledger!!
        val credit=before.entries.filter{it.refundable()&&it.signed>0}.maxBy{it.date}
        val purchase=before.entries.first{it.refundable()&&it.signed<0&&it.date<=credit.date}
        fun show(row:Entry) {
            ui.runOnIdle { model.update { copy(english=false,panel=Panel.Receipt,receipt=row) } }
            ui.waitForIdle()
        }
        fun tap(tag:String) { ui.onNodeWithTag(tag).performScrollTo().performClick() }
        show(purchase)
        capture("receipt-detail-id-390")
        tap("refund-preview")
        ui.onNodeWithTag("receipt-delete").assertDoesNotExist()
        ui.onNodeWithTag("outside-review").assertDoesNotExist()
        capture("cp29-refund")
        ui.onNodeWithTag("refund-search").performScrollTo().performTextReplacement("no_match_123456")
        ui.onNodeWithTag("refund-row-"+credit.id).assertDoesNotExist()
        ui.onNodeWithTag("refund-search").performTextReplacement(credit.signed.toString())
        tap("refund-row-"+credit.id)
        ui.onNodeWithTag("refund-amount").performScrollTo().performTextReplacement("12000")
        ui.onNodeWithTag("refund-save").assertIsEnabled()
        tap("refund-save")
        awaitRefundWrite(12000L)
        ui.onNodeWithTag("refund-saved").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("receipt-edit").assertDoesNotExist()
        capture("refund-saved-id-390")
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        show(credit)
        tap("refund-edit-"+purchase.id)
        ui.onNodeWithTag("refund-amount").performScrollTo().performTextReplacement("7000")
        ui.onNodeWithTag("refund-save").assertIsEnabled()
        tap("refund-save")
        awaitRefundWrite(7000L)
        val changed=model.state.value.ledger!!
        assertEquals(before.balances,changed.balances)
        assertEquals(before.entries,changed.entries)
        assertEquals(credit.signed-7000L,changed.refundIndex.net(credit).signed)
        tap("refund-unlink-"+purchase.id)
        tap("refund-cancel")
        assertSame(changed,model.state.value.ledger)
        tap("refund-unlink-"+purchase.id)
        ui.onNodeWithTag("refund-confirm").performScrollTo().assertIsDisplayed()
        capture("refund-unlink-id-390")
        tap("refund-confirm")
        awaitRefundWrite(removed=true)
        assertEquals(before,model.state.value.ledger)
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        ui.runOnIdle { model.undo() }
        assertEquals(changed,model.state.value.ledger)
    }

    @Test fun splitPickerGivesOnlySelectedCategoryRefundCredit(){
        start()
        val model=ui.activity.model
        val before=model.state.value.ledger!!
        val credit=before.entries.filter{it.refundable()&&it.signed>0}.maxBy{it.date}
        val source=before.entries.first{it.refundable()&&it.signed < -50000L&&it.date<=credit.date}
        val target=before.categories.first{it.id!=source.category.id && !it.protected}
        val row=source.copy(splits=listOf(SplitAllocation(target,25000L)))
        val book=before.copy(entries=before.entries.map{if(it.id==row.id)row else it})
        ui.runOnIdle { model.update { copy(english=false,ledger=book,panel=Panel.Receipt,receipt=row) } }
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().performClick()}
        tap("refund-preview")
        tap("refund-row-"+credit.id)
        tap("refund-part-"+target.id)
        ui.onNodeWithTag("refund-amount").performScrollTo().performTextReplacement("25001")
        ui.onNodeWithTag("refund-result").assertDoesNotExist()
        ui.onNodeWithTag("refund-amount").performTextReplacement("25000")
        ui.onNodeWithTag("refund-save").performScrollTo().assertIsDisplayed()
        capture("refund-split-id-390")
        ui.onNodeWithTag("refund-save").assertIsEnabled()
        tap("refund-save")
        awaitRefundWrite(25000L)
        val after=model.state.value.ledger!!
        assertEquals(target.id,after.refunds.single().splitCategory)
        assertTrue(after.refundIndex.net(row).splits.isEmpty())
        assertEquals(row.signed+25000L,after.refundIndex.net(row).signed)
        assertEquals(before.balances,after.balances)
    }
    @Test fun refundGraphRejectsOverAllocationAndMixedRoles(){
        val cat=Category("c","C","#ffffff","food")
        val account=Account("a","A","#ffffff","A",0L)
        val buy=Entry("b",java.time.LocalDate.of(2026,1,1),account,cat,"",-100L,"cash",null,
            splits=listOf(SplitAllocation(cat.copy(id="x"),40L)))
        val credit=buy.copy(id="r",signed=120L,splits=emptyList())
        val other=credit.copy(id="s",signed=20L)
        val rows=listOf(buy,credit,other,buy.copy(id="d"))
        fun checkLinks(vararg links:RefundShare)=refundRemainders(rows,links.toList())
        val part=RefundShare("r","b",30L,"x")
        assertEquals(mapOf("b" to -70L,"r" to 90L),checkLinks(part))
        assertEquals(0L,checkLinks(RefundShare("r",null))!!["r"]!!)
        assertNull(checkLinks(part,RefundShare("s","b",11L,"x")))
        assertNull(checkLinks(part,part.copy(splitCategory=null)))
        assertNull(checkLinks(part,RefundShare("r","d",91L)))
        assertNull(checkLinks(part,RefundShare("b","s",5L)))
        assertNull(checkLinks(part,RefundShare("r",null)))
        assertNull(checkLinks(RefundShare("r","b")))
        assertNull(checkLinks(RefundShare("r","b",90L),RefundShare("s","b")))
        assertNull(checkLinks(part.copy(amount=0L)))
        assertNull(checkLinks(part.copy(splitCategory="gone")))
        assertNull(checkLinks(part.copy(original="gone")))
        assertNull(checkLinks(RefundShare("r","s",1L)))
        assertNull(refundRemainders(listOf(buy,credit.copy(isPlanned=true)),listOf(part)))
        assertNull(refundRemainders(listOf(buy,credit.copy(transfer="pair")),listOf(part)))
        assertEquals(-60L,checkLinks(part,RefundShare("s","b",10L,"x"))!!["b"]!!)
    }

    @Test fun previewRefundWithoutPosting(){
        start()
        val ledger=ui.activity.model.state.value.ledger!!
        val credit=ledger.entries.filter{it.refundable()&&it.signed>0}.maxBy{it.date}
        val row=ledger.entries.first{it.refundable()&&it.signed<0&&it.date<=credit.date}
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Receipt,receipt=row)}}
        ui.onNodeWithTag("refund-preview").performScrollTo().performClick()
        ui.onNodeWithTag("refund-row-"+credit.id).performScrollTo().performClick()
        ui.onNodeWithTag("refund-result").performScrollTo().assertIsDisplayed()
        capture("refund-preview-id-390")
        ui.onNodeWithTag("refund-amount").performScrollTo().performTextReplacement("0")
        ui.onNodeWithTag("refund-result").assertDoesNotExist()
        assertSame(ledger,ui.activity.model.state.value.ledger)
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    @get:Rule val scenarioName = org.junit.rules.TestName()
    // Synthetic tests only. Never store text, values, coordinates or screenshots
    // of an external session. Passing XML is joined to these events by audit.py.
    private val auditFile by lazy {
        System.getenv("LAJUR_AUDIT_DIR")?.let { File(it, "interaction.tsv") }
    }
    private fun trace(kind: String, tag: String, state: Session, role: String = "-", flags: String = "-") {
        val file = auditFile ?: return
        val scope = state.panel?.name ?: "tab-" + state.tab.name
        val phase = if (ui.mainClock.autoAdvance) "auto" else "manual"
        val conditions = listOfNotNull(
            "saving".takeIf { state.saving }, "error".takeIf { state.failed || state.saveFailed },
            "masked".takeIf { state.walletHidden }, "lightweight".takeIf { state.general.lightweight },
            "empty".takeIf { state.ledger?.entries?.isEmpty() == true },
            "populated".takeIf { state.ledger?.entries?.isNotEmpty() == true }
        ).joinToString(",").ifEmpty { "-" }
        file.appendText(listOf("LabRenderTest." + scenarioName.methodName, scope, kind, tag, role,
            flags, conditions, phase, ui.mainClock.currentTime).joinToString("\t") + "\n")
    }

    // Capture a second view after Compose synchronization, independent of the
    // pre-draw visit observer. Never advance a gesture's manual clock here.
    private fun idlePanelView(origin: Session, render: File? = null) {
        val audit = auditFile ?: return
        val panel = origin.panel ?: return
        if (!ui.mainClock.autoAdvance || System.getenv("LAJUR_PANEL_VIEWS") != "1" ||
            System.getenv("LAJUR_PANEL_AUDIT") != "1" || ui.activity.application !is RenderBookApplication) return
        val folder = File(audit.parentFile, "panel-idle")
        val target = File(folder, panel.name + ".png")
        if (target.exists()) return
        folder.mkdirs()
        if (render != null) render.copyTo(target)
        else {
            val image = ui.runOnIdle {
                val root = ui.activity.window.decorView
                if (ui.activity.model.state.value.panel != panel || root.width <= 0 || root.height <= 0) null
                else Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
            } ?: return
            try { image.writeCapture(target) } finally { image.recycle() }
        }
        File(folder, panel.name + ".tsv").writeText(
            "LabRenderTest." + scenarioName.methodName + "\t" + (render?.name ?: "before-input") + "\n")
    }

    private fun <R> SemanticsNodeInteraction.audited(kind: String, dispatch: () -> R): R {
        if (auditFile == null) return dispatch()
        val before = fetchSemanticsNode().config
        val origin = ui.activity.model.state.value
        idlePanelView(origin)
        val result = dispatch()
        val tag = before.getOrNull(SemanticsProperties.TestTag)?.takeIf {
            it.matches(Regex("[A-Za-z0-9_-]{1,96}"))
        } ?: "-"
        val flags = when {
            before.contains(SemanticsProperties.Disabled) -> "disabled"
            before.contains(SemanticsProperties.ToggleableState) -> before[SemanticsProperties.ToggleableState].toString()
            before.contains(SemanticsProperties.Selected) -> "selected=" + before[SemanticsProperties.Selected]
            else -> "-"
        }
        trace(kind, tag, origin, before.getOrNull(SemanticsProperties.Role)?.toString() ?: "-", flags)
        return result
    }

    private fun SemanticsNodeInteraction.performClick() = audited("click") { dispatchClick() }
    private fun SemanticsNodeInteraction.performScrollTo() = audited("scroll-to") { dispatchScroll() }
    private fun SemanticsNodeInteraction.performTextReplacement(text: String) =
        audited("replace") { dispatchReplacement(text) }
    private fun SemanticsNodeInteraction.performTouchInput(block: TouchInjectionScope.() -> Unit) =
        audited("touch") { dispatchTouch(block) }

    @org.junit.Before fun trackSamplePanels() {
        if (System.getenv("LAJUR_AUDIT_DIR") != null)
            ui.runOnUiThread { ui.activity.recordPanelVisits(javaClass.simpleName+"."+scenarioName.methodName) }
    }

    private fun similarTransferFixture(large:Boolean=false):Ledger {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val from=book.manualAccounts().first()
        val target=book.manualAccounts().first{it!=from}
        val first=book.begin(from).copy(kind=Kind.Transfer,to=target,digits="12500",note="Tabungan",
            time=java.time.LocalTime.of(8,10))
        val prior=book.simulate(first)
        val draft=first.copy(key=java.util.UUID.randomUUID().toString(),time=java.time.LocalTime.of(8,12))
        assertNotNull(prior.similarEntry(draft))
        assertNull(prior.similarEntry(draft.copy(from=target,to=from)))
        val activity=ui.activity
        ui.runOnIdle {
            model.update { copy(ledger=prior,panel=Panel.Editor,draft=draft,original=draft,english=false,dark=true) }
            if(large)activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
            }
        }
        ui.onNodeWithTag("save").assertIsEnabled().performClick()
        ui.onNodeWithTag("review-back").assertIsDisplayed()
        ui.onNodeWithTag("review-continue").assertIsDisplayed()
        ui.onNodeWithTag("save").assertDoesNotExist()
        assertTrue(bounds("review-continue").bottom<=bounds("review-back").top)
        assertSame(prior,model.state.value.ledger)
        return prior
    }

    @Test fun reviewAllSimilarDebitsAndReturnToDraftWithoutPosting(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val first=book.begin().copy(kind=Kind.Transfer,to=book.manualAccounts()[1],
            digits="150000",note="Dana bulanan",reference="UJI-42",time=java.time.LocalTime.of(8,10))
        val second=first.copy(key="second",reference=null,time=java.time.LocalTime.of(9,20))
        val prior=book.simulate(first).simulate(second)
        val draft=first.copy(key="again",time=java.time.LocalTime.of(10,45))
        ui.runOnIdle{model.update{copy(ledger=prior,panel=Panel.Editor,draft=draft,original=draft,dark=true,english=false)}}
        ui.onNodeWithTag("save").performClick()
        // The live region merges its labels for accessibility. Verify both views.
        ui.onNodeWithTag("match-record").assertIsDisplayed().assertTextContains("Nomor referensi sama")
        ui.onNodeWithTag("match-reference",useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithTag("match-prev").assertIsNotEnabled()
        ui.onNodeWithTag("review-continue").assertIsDisplayed()
        capture("transfer-multiple-first-id-390",dialog=true)
        ui.onNodeWithTag("match-next").performScrollTo().performClick()
        ui.onNodeWithTag("match-reference",useUnmergedTree=true).assertDoesNotExist()
        ui.onNodeWithTag("match-next").assertIsNotEnabled()
        ui.onNodeWithText("09:20",useUnmergedTree=true).assertIsDisplayed()
        capture("transfer-multiple-other-id-390",dialog=true)
        ui.onNodeWithTag("match-prev").performClick()
        ui.onNodeWithTag("match-reference",useUnmergedTree=true).assertExists()
        ui.onNodeWithTag("review-back").performClick()
        assertSame(prior,model.state.value.ledger)
        assertSame(draft,model.state.value.draft)
    }

    @Test fun transferMatchNeedsExplicitFreshConsentAndKeepsExactlyOneAdditionalPair() {
        val prior=similarTransferFixture()
        val model=ui.activity.model
        val draft=model.state.value.draft!!
        val old=model.state.value.similar!!
        capture("transfer-match-id-390",dialog=true)
        ui.onNodeWithTag("review-back").performClick()
        assertSame(prior,model.state.value.ledger)
        assertEquals(draft,model.state.value.draft)
        ui.onNodeWithTag("save").performClick()
        ui.runOnIdle {
            model.confirmSimilar(old)
            model.save()
            assertFalse(model.state.value.saving)
            assertSame(prior,model.state.value.ledger)
            model.update { copy(dark=false,english=true) }
        }
        capture("transfer-match-light-en-390",dialog=true)
        val live=model.state.value.similar!!
        ui.onNodeWithTag("review-continue").assertIsEnabled().performClick()
        ui.runOnIdle {model.confirmSimilar(live)}
        ui.waitUntil(20000){ui.runOnIdle{!model.state.value.saving}}
        assertTrue(model.state.value.saved)
        val after=model.state.value.ledger!!
        assertEquals(prior.entries.size+2,after.entries.size)
        assertEquals(prior.balances.getValue(draft.from)-12500L,after.balances.getValue(draft.from))
        assertEquals(prior.balances.getValue(draft.to!!)+12500L,after.balances.getValue(draft.to!!))
        assertEquals(prior.balances.values.sum(),after.balances.values.sum())
        assertSame(after,after.simulate(draft))
        ui.onNodeWithTag("undo").performScrollTo().performClick()
        assertEquals(prior.balances,model.state.value.ledger!!.balances)
        assertEquals(prior.entries,model.state.value.ledger!!.entries)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun transferReviewLargeTextRetainsBothActionsAndTheDraft() {
        val prior=similarTransferFixture(true)
        val model=ui.activity.model
        ui.onNodeWithText("08:10",useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithText("08:12",useUnmergedTree=true).assertIsDisplayed()
        capture("transfer-match-large-id-320",dialog=true)
        ui.onNodeWithText("Catat lagi hanya jika ini transfer yang berbeda.").performScrollTo().assertIsDisplayed()
        capture("transfer-match-details-id-320",dialog=true)
        ui.onNodeWithTag("review-back").performClick()
        assertNull(model.state.value.similar)
        assertSame(prior,model.state.value.ledger)
        assertEquals("12500",model.state.value.draft!!.digits)
    }

    @Test fun transferProofExerciseCanOnlyReadAndNeverChangesBookOrStorage() {
        start()
        val model=ui.activity.model
        val prior=model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(panel=Panel.Lab,dark=true,english=false) } }
        ui.onNodeWithTag("lab-transfer-proof").performScrollTo().performClick()
        ui.onNodeWithTag("proof-pending").assertIsDisplayed()
        ui.onNodeWithTag("proof-check").assertIsDisplayed()
        capture("transfer-pending-id-390",dialog=true)
        ui.onNodeWithTag("proof-check").performClick()
        ui.onNodeWithTag("proof-matched").assertIsDisplayed()
        ui.onNodeWithTag("proof-check").assertDoesNotExist()
        capture("transfer-verified-id-390",dialog=true)
        ui.runOnIdle { model.update { copy(dark=false) } }
        capture("transfer-verified-light-id-390",dialog=true)
        ui.onNodeWithTag("proof-close").performClick()
        ui.onNodeWithTag("lab-transfer-proof").performScrollTo().performClick()
        ui.onNodeWithTag("proof-pending").assertIsDisplayed()
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("proof-check").assertDoesNotExist()
        assertSame(prior,model.state.value.ledger)
        assertEquals(DiskStatus.Off,model.storage.state.value)
    }

    private fun issueLab(large:Boolean=false):Ledger {
        start()
        val activity=ui.activity
        val model=activity.model
        ui.runOnIdle {
            model.update { copy(panel=Panel.Lab,dark=true,english=false) }
            if(large)activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
            }
        }
        return model.state.value.ledger!!
    }

    private fun issue(case:String) {
        ui.onNodeWithTag("proof-options").performScrollTo().performClick()
        ui.onNodeWithTag("scenario-"+case).performScrollTo().performClick()
        ui.onNodeWithTag("proof-pending").assertIsDisplayed()
        ui.onNodeWithTag("proof-check").assertIsDisplayed().performClick()
    }

    @Test fun lateValidReceiptIsRedactedWhenAccessChangesDuringReview(){
        val prior=issueLab()
        issue("AccessChanged")
        ui.onNodeWithTag("proof-Stale").assertIsDisplayed()
        ui.onNodeWithText("Izin berubah",useUnmergedTree=true).assertExists()
        ui.onNodeWithTag("proof-check").assertDoesNotExist()
        ui.onNodeWithTag("proof-matched").assertDoesNotExist()
        for(label in listOf("Tunai","Tabungan","Rp12.500"))
            ui.onNodeWithText(label,useUnmergedTree=true).assertDoesNotExist()
        capture("proof-stale-id-390",dialog=true)
        ui.onNodeWithTag("proof-close").assertIsDisplayed().performClick()
        assertSame(prior,ui.activity.model.state.value.ledger)
        assertEquals(DiskStatus.Off,ui.activity.model.storage.state.value)
    }

    @Test fun transferDenialsHideAccountsAndNeverOfferAnotherPost() {
        val prior=issueLab()
        val model=ui.activity.model
        for(case in listOf("Expired","Revoked","SignedOut","Missing","Conflict","Damaged")) {
            issue(case)
            val status=if(case=="Damaged")"Invalid" else case
            ui.onNodeWithTag("proof-"+status).assertIsDisplayed()
            if(case in listOf("Expired","Revoked","SignedOut")) {
                ui.onNodeWithText("Tunai",useUnmergedTree=true).assertDoesNotExist()
                ui.onNodeWithText("Tabungan",useUnmergedTree=true).assertDoesNotExist()
            }
            if(case!="Missing")ui.onNodeWithTag("proof-check").assertDoesNotExist()
            else ui.onNodeWithTag("proof-check").assertIsDisplayed()
            ui.onNodeWithTag("save").assertDoesNotExist()
            capture("proof-"+status.lowercase()+"-id-390",dialog=true)
            ui.onNodeWithTag("proof-close").assertIsDisplayed().performClick()
            assertSame(prior,model.state.value.ledger)
            assertEquals(DiskStatus.Off,model.storage.state.value)
        }
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun receiptTimeoutKeepsReadOnlyRetryVisibleAtLargeType() {
        val prior=issueLab(true)
        issue("Timeout")
        ui.onNodeWithTag("proof-Unavailable").assertIsDisplayed()
        ui.onNodeWithTag("proof-check").assertIsDisplayed()
        ui.onNodeWithTag("proof-close").assertIsDisplayed()
        assertTrue(bounds("proof-check").bottom<=bounds("proof-close").top)
        val target=ui.onNodeWithText("Tabungan",useUnmergedTree=true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(target.height>=20f && target.bottom+20f<=bounds("proof-check").top)
        assertTrue(bounds("proof-amount").bottom<target.top)
        capture("proof-timeout-large-id-320",dialog=true)
        ui.onNodeWithText("Tabungan",useUnmergedTree=true).performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("proof-check").performClick()
        ui.onNodeWithTag("proof-matched").assertIsDisplayed()
        ui.onNodeWithTag("proof-check").assertDoesNotExist()
        capture("proof-recovered-large-id-320",dialog=true)
        assertSame(prior,ui.activity.model.state.value.ledger)
    }

    @Test fun openingCashCanBeCancelledAndAppliedOnceFromTheStartScreen() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        ui.onNodeWithTag("start-empty").performClick()
        ui.onNodeWithTag("start-opening").performTextReplacement("75000")
        ui.onNodeWithTag("start-back").performScrollTo().performClick()
        ui.onNodeWithTag("start-empty").performScrollTo().performClick()
        val field = ui.onNodeWithTag("start-opening")
        assertEquals("", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        field.performTextReplacement("1000000000000")
        ui.onNodeWithTag("start-save").assertIsNotEnabled()
        ui.onNodeWithTag("start-once").assertIsNotEnabled()
        field.performTextReplacement("125000")
        ui.activityRule.scenario.recreate()
        ui.onNodeWithTag("start-opening").assertExists()
        assertEquals("125000", ui.activity.model.cashSetup.value)
        ui.onNodeWithTag("start-once").performScrollTo().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.ledger != null }
        val book = requireNotNull(ui.activity.model.state.value.ledger)
        assertNull(ui.activity.model.cashSetup.value)
        assertEquals(125000L, book.balances.values.single())
        assertTrue(book.entries.isEmpty())
        assertEquals(DiskStatus.Off, ui.activity.model.storage.state.value)
    }

    @Test fun newBookNeverOpensSampleAndTheFirstEntryReachesTheJournal() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        ui.onNodeWithText("Rp101.288.000").assertDoesNotExist()
        capture("start-id-390")
        ui.onNodeWithTag("start-empty").performClick()
        capture("start-options-id-390")
        ui.onNodeWithTag("start-save").assertIsDisplayed()
        ui.onNodeWithTag("start-once").performClick()
        ui.onNodeWithTag("first-zero").assertTextEquals("Rp0")
        assertTrue(ui.activity.model.state.value.startedEmpty)
        assertTrue(ui.activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0)
        ui.runOnIdle {
            ui.activity.model.exploreSample()
            ui.activity.model.chooseBook(true)
        }
        assertEquals(DiskStatus.Off, ui.activity.model.storage.state.value)
        capture("start-home-id-390")
        ui.onNodeWithTag("Journal").performClick()
        ui.onNodeWithTag("journal-empty").assertIsDisplayed()
        capture("start-journal-id-390")
        ui.onNodeWithTag("empty-add").performClick()
        ui.onNodeWithTag("amount").performTextInput("12500")
        ui.onNodeWithText("−Rp12.500", useUnmergedTree = true).assertIsDisplayed()
        ui.onNodeWithText("Catat pengeluaran", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(bounds("save").height >= 47f)
        assertTrue(bounds("save").bottom + 10f <= bounds("sheet").bottom)
        capture("start-expense-id-390", dialog = true)
        ui.onNodeWithTag("save").assertIsEnabled().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.saved }
        val posted = requireNotNull(ui.activity.model.state.value.ledger)
        assertEquals(-12500L, posted.entries.single().signed)
        assertEquals(-12500L, posted.balances.values.single())
        capture("start-posted-id-390")
        ui.onNodeWithTag("Dashboard").performClick()
        ui.onNodeWithTag("first-steps").assertDoesNotExist()
        capture("start-after-id-390")
    }

    @Test @Config(sdk = [36], qualifiers = "in-rID-w320dp-h740dp-port-night-mdpi")
    fun startOptionsRemainReachableAtLargeType() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        val model = ui.activity.model
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) { LabApp(model) }
            }
        }
        capture("start-large-id-320")
        ui.onNodeWithTag("start-empty").performScrollTo().performClick()
        ui.onNodeWithTag("start-save").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("start-once").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("start-back").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("start-once").bottom <= bounds("start-back").top)
        capture("start-options-large-id-320")
        ui.onNodeWithTag("start-back").performClick()
        ui.onNodeWithTag("start-demo").performScrollTo().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.ledger != null }
        assertFalse(model.state.value.startedEmpty)
        assertEquals(DiskStatus.Off, model.storage.state.value)
        assertTrue(requireNotNull(model.state.value.ledger).entries.isNotEmpty())
    }

    @Test @Config(qualifiers = "in-rID-w390dp-h844dp-port-notnight-mdpi")
    fun lightStartAndUncertainCreationOfferOnlySafeActions() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        capture("start-light-id-390")
        ui.onNodeWithTag("start-empty").performClick()
        ui.onNodeWithTag("start-once").performClick()
        capture("start-home-light-id-390")
        ui.onNodeWithTag("first-entry").performClick()
        ui.onNodeWithTag("save").assertIsNotEnabled()
        ui.runOnIdle { ui.activity.model.update { Session(failed = true, creationFailed = true) } }
        ui.onNodeWithTag("start-save").assertDoesNotExist()
        ui.onNodeWithTag("start-demo").assertDoesNotExist()
        capture("start-uncertain-id-390")
        ui.onNodeWithTag("create-check").performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
    }

    @Test @Config(sdk = [36])
    fun processExitBeforeFinishKeepsTheLastCommittedRevision() {
        val path = File(ui.activity.cacheDir, "atomic-" + java.util.UUID.randomUUID())
        val file = android.util.AtomicFile(path)
        val secret = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        fun reopen() = AtomicBookStore(android.util.AtomicFile(path), { secret }, {})
        val first = requireNotNull(emptySession(java.time.LocalDateTime.now()).committedBook())
        val second = first.copy(dark = true)
        try {
            reopen().save(first)
            val sealed = BookCodec.seal(second, secret)
            for (size in listOf(1, sealed.size / 2, sealed.size)) {
                // Simulate descriptors being closed by process exit. Neither
                // finishWrite nor failWrite is called before the cold read.
                file.startWrite().use { it.write(sealed, 0, size); it.fd.sync() }
                assertEquals(first, reopen().read())
            }
            reopen().save(second)
            assertEquals(second, reopen().read())
        } finally { file.delete() }
    }

    @Test @Config(sdk=[36])
    fun orphanedBookKeyOrSilentKeyDeletionMustNeverLookLikeAFreshInstall(){
        val file=android.util.AtomicFile(File(ui.activity.cacheDir,"key-"+java.util.UUID.randomUUID()))
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val first=emptySession(java.time.LocalDateTime.now()).committedBook()!!
        var present=false
        var deletes=0
        var requests=0
        fun disk()=AtomicBookStore(file,{create->
            requests++
            if(create)present=true
            key
        },{deletes++},keyPresent={present})
        try{
            assertNull(disk().read())
            disk().save(first)
            assertEquals(first,disk().read())
            assertTrue(runCatching{disk().remove()}.exceptionOrNull() is StaleBook)
            assertFalse(file.baseFile.exists())
            val before=requests
            assertTrue(runCatching{disk().read()}.exceptionOrNull() is StaleBook)
            assertTrue(runCatching{disk().save(first)}.exceptionOrNull() is StaleBook)
            assertTrue(runCatching{disk().remove()}.exceptionOrNull() is StaleBook)
            assertEquals(before,requests);assertEquals(1,deletes)
            assertFalse(file.baseFile.exists())
        }finally{file.delete()}
    }

    @Test @Config(sdk=[36])
    fun losingOrReplacingTheAliasBeforePublicationKeepsTheCommittedBook(){
        val file=android.util.AtomicFile(File(ui.activity.cacheDir,"key-race-"+java.util.UUID.randomUUID()))
        fun secret()=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val original=secret()
        val first=emptySession(java.time.LocalDateTime.now()).copy(dark=true).committedBook()!!
        val normal=AtomicBookStore(file,{original},{error("keep alias")})
        try{
            normal.save(first)
            val before=file.readFully()
            for(replacement in listOf(null,secret())){
                var current:javax.crypto.SecretKey?=original
                val raced=AtomicBookStore(file,{create->check(!create);requireNotNull(current)},{error("keep alias")}){out,data->
                    out.write(data)
                    current=replacement
                }
                assertTrue(runCatching{raced.save(first.copy(dark=false))}.isFailure)
                assertArrayEquals(before,file.readFully())
                assertEquals(first,normal.read())
            }
        }finally{file.delete()}
    }

    @Test @Config(sdk=[36])
    fun unreadableBaseDoesNotDiscardPendingEvidenceOrAllowReplacement(){
        val path=File(ui.activity.cacheDir,"recovery-"+java.util.UUID.randomUUID())
        val stage=File(path.path+".new")
        val file=android.util.AtomicFile(path)
        val secret=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val book=emptySession(java.time.LocalDateTime.now()).committedBook()!!
        val normal=AtomicBookStore(file,{secret},{error("keep alias")})
        try{
            normal.save(book)
            val prior=path.readBytes()
            val pending=BookCodec.seal(book.copy(english=book.english!=true),secret)
            stage.writeBytes(pending)
            val damaged=prior.copyOf().apply{this[lastIndex]=(last().toInt() xor 1).toByte()}
            path.writeBytes(damaged)
            assertTrue(runCatching{normal.read()}.isFailure)
            assertTrue(runCatching{normal.save(book)}.isFailure)
            assertTrue(runCatching{normal.remove()}.isFailure)
            assertArrayEquals(damaged,path.readBytes())
            assertArrayEquals(pending,stage.readBytes())
            path.writeBytes(prior)
            assertEquals(book,normal.read())
        }finally{file.delete()}
    }

    @Test @Config(sdk=[36])
    fun unavailableKeyCannotPromoteLegacyBackupOrDeleteItsContents(){
        val path=File(ui.activity.cacheDir,"recovery-"+java.util.UUID.randomUUID())
        val backup=File(path.path+".bak")
        val file=android.util.AtomicFile(path)
        val secret=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val book=emptySession(java.time.LocalDateTime.now()).committedBook()!!
        val bytes=BookCodec.seal(book,secret)
        try{
            backup.writeBytes(bytes)
            val locked=AtomicBookStore(file,{error("unavailable")},{error("keep alias")})
            assertTrue(runCatching{locked.read()}.isFailure)
            assertTrue(runCatching{locked.save(book)}.isFailure)
            assertTrue(runCatching{locked.remove()}.isFailure)
            assertFalse(path.exists())
            assertArrayEquals(bytes,backup.readBytes())
            assertEquals(book,AtomicBookStore(file,{secret},{}).read())
        }finally{file.delete()}
    }

    @Test fun changedCopyExplainsRecoveryWithoutOfferingUnsafeOperations(){
        val activity=ui.activity
        val initial=emptySession(java.time.LocalDateTime.now()).copy(dark=true,english=false).committedBook()!!
        var current:LocalBook?=initial
        val backing=object:BookStore{
            override fun read()=current
            override fun save(book:LocalBook){current=book}
            override fun remove(){error("No deletion")}
        }
        val gate=BookGate()
        val model=ui.runOnIdle{
            val next=LabModel(activity.application,gate.connect(backing))
            activity.setContent{LabApp(next)}
            next
        }
        try{
            ui.waitUntil(20000){ui.runOnIdle{model.storage.includes(model.state.value)}}
            val peer=gate.connect(backing)
            val changed=peer.read()!!.copy(dark=false)
            peer.save(changed)
            ui.runOnIdle{model.update{copy(panel=Panel.General,tuning=tuning.copy(radius=if(tuning.radius==24)25 else 24))}}
            ui.waitUntil(20000){ui.runOnIdle{model.storage.state.value==DiskStatus.Changed}}
            ui.onNodeWithTag("storage-protect").assertIsDisplayed()
            ui.onNodeWithTag("storage-choice").assertDoesNotExist()
            ui.onNodeWithTag("storage-confirm").assertDoesNotExist()
            capture("storage-protected-id-390",dialog=true)
            assertEquals(changed,peer.read())
        }finally{ui.runOnIdle{model.viewModelScope.cancel()}}
    }

    @Test @Config(sdk = [36])
    fun ambiguousLegacyBackupCannotRollBackOverwriteOrEraseANewerBook() {
        val path=File(ui.activity.cacheDir,"collision-"+java.util.UUID.randomUUID())
        val backup=File(path.path+".bak")
        val file=android.util.AtomicFile(path)
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val store=AtomicBookStore(file,{key},{error("Must keep key")})
        val prior=emptySession(java.time.LocalDateTime.now()).committedBook()!!
        val current=prior.copy(dark=prior.dark!=true)
        try {
            store.save(current)
            val published=path.readBytes()
            val older=BookCodec.seal(prior,key)
            backup.writeBytes(older)
            assertTrue(runCatching{store.read()}.isFailure)
            assertTrue(runCatching{store.save(prior)}.isFailure)
            assertTrue(runCatching{store.remove()}.isFailure)
            assertArrayEquals(published,path.readBytes())
            assertArrayEquals(older,backup.readBytes())
            assertTrue(backup.delete())
            assertEquals(current,store.read())
            assertTrue(path.renameTo(backup))
            assertEquals(current,store.read())
            assertFalse(backup.exists())
        } finally { file.delete() }
    }

    @Test @Config(sdk = [36])
    fun interruptedFirstWriteRemainsUntouchedEvenWithACompleteCiphertext() {
        val path = File(ui.activity.cacheDir, "orphan-" + java.util.UUID.randomUUID())
        val file = android.util.AtomicFile(path)
        val pending = File(path.path + ".new")
        val key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val first = emptySession(java.time.LocalDateTime.now()).committedBook()!!
        val bytes = BookCodec.seal(first, key)
        val store = AtomicBookStore(file, { error("Must not request a key") }, { error("No removal") })
        try {
            for (n in listOf(1, bytes.size / 2, bytes.size)) {
                pending.writeBytes(bytes.copyOf(n))
                assertTrue(runCatching { store.read() }.isFailure)
                assertTrue(runCatching { store.save(first) }.isFailure)
                assertTrue(runCatching { store.remove() }.isFailure)
                assertFalse(path.exists())
                assertArrayEquals(bytes.copyOf(n), pending.readBytes())
            }
        } finally { file.delete() }
    }

    @Test @Config(sdk = [36], qualifiers = "in-rID-w320dp-h740dp-port-night-mdpi")
    fun largeTextShowsProjectedBalanceAndKeepsTheDraftOnClockChange() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        val model = ui.activity.model
        ui.runOnIdle {
            model.chooseBook(false)
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) { LabApp(model) }
            }
        }
        ui.onNodeWithTag("first-storage").assertIsDisplayed()
        assertTrue(bounds("first-storage").bottom + 10f <= bounds("add").top)
        capture("fresh-wallet-large-id-320")
        ui.onNodeWithTag("first-storage").performScrollTo().performClick()
        assertEquals(Panel.General,model.state.value.panel)
        ui.onNodeWithTag("storage-choice").assertIsDisplayed()
        assertTrue(bounds("storage-choice").bottom + 30f <= bounds("sheet").bottom)
        capture("fresh-settings-large-id-320", dialog = true)
        ui.onNodeWithTag("storage-choice").performClick()
        ui.onNodeWithTag("storage-confirm").assertIsDisplayed()
        assertTrue(bounds("storage-confirm").bottom + 30f <= bounds("sheet").bottom)
        ui.onNodeWithTag("storage-cancel").performClick()
        assertEquals(DiskStatus.Off, model.storage.state.value)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("first-entry").performScrollTo().performClick()
        ui.onNodeWithTag("amount").performTextInput("12500")
        val draft = requireNotNull(model.state.value.draft)
        ui.runOnIdle { model.refreshClock(java.time.LocalDateTime.now().plusDays(1)) }
        assertSame(draft, model.state.value.draft)
        ui.onNodeWithTag("entry-balance").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("save").assertIsDisplayed().assertIsEnabled()
        assertTrue(bounds("save").height >= 47f)
        assertTrue(bounds("entry-balance").bottom <= bounds("save").top)
        capture("fresh-expense-large-id-320", dialog = true)
        ui.runOnIdle { model.save(); model.save() }
        ui.waitUntil(20_000) { ui.activity.model.state.value.saved }
        assertEquals(-12500L, model.state.value.ledger!!.entries.single().signed)
        ui.runOnIdle { model.refreshClock(java.time.LocalDateTime.now().minusDays(2)) }
        ui.onNodeWithTag("clock-conflict").assertIsDisplayed()
        ui.onNodeWithTag("save").assertDoesNotExist()
        ui.onNodeWithTag("clock-device").assertExists()
        ui.onNodeWithTag("clock-book").assertExists()
        assertNotEquals(model.bookCalendar.value.today,model.state.value.ledger!!.asOf)
        capture("clock-conflict-large-id-320")
        ui.onNodeWithTag("clock-review").performScrollTo().performClick()
        ui.onNodeWithTag("clock-history").assertIsDisplayed()
        ui.onNodeWithText("−Rp12.500", useUnmergedTree = true).assertIsDisplayed()
        ui.onNodeWithTag("save").assertDoesNotExist()
        capture("clock-history-large-id-320")
        ui.onNodeWithTag("clock-return").performClick()
        ui.onNodeWithTag("clock-recheck").performScrollTo().performClick()
        ui.onNodeWithTag("clock-conflict").assertDoesNotExist()
        assertEquals(-12500L, model.state.value.ledger!!.balances.values.single())
    }

    @Test @Config(qualifiers = "in-rID-w600dp-h960dp-port-notnight-mdpi")
    fun wideLightBookUsesTheSamePreviewAndRollsOverWhileOpen() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        val model = ui.activity.model
        ui.runOnIdle {
            model.chooseBook(false)
            model.refreshClock(java.time.LocalDateTime.of(2026, 12, 31, 23, 59))
            model.refreshClock(java.time.LocalDateTime.of(2027, 1, 1, 0, 0))
        }
        assertEquals(java.time.LocalDate.of(2027, 1, 1), model.state.value.ledger!!.asOf)
        ui.onNodeWithTag("first-entry").assertIsDisplayed().performClick()
        ui.onNodeWithTag("amount").performTextInput("999999999999")
        ui.onNodeWithText("−Rp999.999.999.999", useUnmergedTree = true).assertIsDisplayed()
        capture("fresh-expense-light-id-600", dialog = true)
    }

    @Test fun leavingSampleRequiresConfirmationAndCannotCarryOverAccountOrUndoState() {
        start()
        val model = ui.activity.model
        val previous = requireNotNull(model.state.value.ledger)
        ui.runOnIdle {
            model.update { copy(english = false, filter = "old", undoLedger = previous,
                selectedAccountId = previous.accounts.first().id, panel = Panel.General) }
        }
        ui.onNodeWithTag("demo-leave").performScrollTo().performClick()
        ui.onNodeWithTag("demo-stay").performScrollTo().performClick()
        assertSame(previous, model.state.value.ledger)
        ui.onNodeWithTag("demo-leave").performScrollTo().performClick()
        ui.onNodeWithTag("demo-end").performScrollTo().assertIsDisplayed()
        capture("start-leave-id-390", dialog = true)
        ui.onNodeWithTag("demo-end").performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        ui.onNodeWithTag("start-empty").performClick()
        ui.onNodeWithTag("start-once").performClick()
        ui.runOnIdle { model.leaveTemporarySample(previous) }
        val fresh = model.state.value
        assertTrue(fresh.startedEmpty)
        assertNull(fresh.selectedAccountId)
        assertNull(fresh.undoLedger)
        assertEquals("", fresh.filter)
        assertEquals(0L, fresh.ledger!!.balances.values.single())
        assertTrue(fresh.ledger!!.entries.isEmpty())
        assertTrue(fresh.ledger!!.accounts.none { it in previous.accounts })
    }

    @Test @Config(qualifiers = "in-rID-w390dp-h844dp-port-notnight-mdpi")
    fun savedCashJourneyReopensAndRestoresExactlyOneExpense() {
        val path = File(ui.activity.cacheDir, "journey-" + java.util.UUID.randomUUID())
        val key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val gate = BookGate()
        val app = ui.activity.application
        val models = mutableListOf<LabModel>()
        // The activity still owns its default ViewModel. Synchronize every
        // replacement with the Compose main thread, including first load.
        fun mount(): LabModel {
            val host = ui.activity
            return ui.runOnIdle {
                models.lastOrNull()?.viewModelScope?.cancel()
                val disk = AtomicBookStore(android.util.AtomicFile(path), { key }, {})
                val fresh = LabModel(app,gate.connect(disk))
                models.add(fresh)
                host.setContent { androidx.compose.runtime.key(fresh) { LabApp(fresh) } }
                fresh
            }
        }
        fun stored(model: LabModel, total: Long, count: Int): Ledger {
            ui.waitUntil(20_000) { ui.runOnIdle {
                val state = model.state.value
                !state.saving && state.ledger?.entries?.size == count && model.storage.includes(state)
            } }
            val ledger = requireNotNull(model.state.value.ledger)
            ledger.verifyBalances()
            assertEquals(total, ledger.balances.values.single())
            assertEquals(total, ledger.months.first().closing)
            assertEquals(0L, ledger.months.first().income)
            assertEquals(12500L * count, ledger.months.first().expense)
            return ledger
        }
        fun home(text: String) {
            ui.onNodeWithTag("Dashboard").performClick()
            ui.onNodeWithTag("home-closing", useUnmergedTree = true).assertTextEquals(text).assertIsDisplayed()
        }
        try {
            val temporary = mount()
            ui.waitUntil(20_000) { ui.runOnIdle { temporary.state.value.firstRun } }
            ui.onNodeWithTag("start-empty").performClick()
            ui.onNodeWithTag("start-opening").performTextReplacement("75000")
            ui.onNodeWithTag("start-once").performScrollTo().performClick()
            ui.waitUntil(20_000) { ui.runOnIdle { temporary.state.value.ledger != null } }
            assertEquals(75000L, requireNotNull(temporary.state.value.ledger).balances.values.single())
            assertEquals(DiskStatus.Off, temporary.storage.state.value)
            assertFalse(path.exists())
            val first = mount()
            ui.waitUntil(20_000) { ui.runOnIdle { first.state.value.firstRun } }
            assertNull(first.state.value.ledger)
            ui.onNodeWithTag("start-empty").performClick()
            ui.onNodeWithTag("start-opening").performTextReplacement("125000")
            ui.onNodeWithTag("start-save").performScrollTo().performClick()
            stored(first, 125000L, 0)
            ui.onNodeWithTag("add").performClick()
            ui.onNodeWithTag("amount").performTextInput("12500")
            ui.onNodeWithTag("save").assertIsEnabled().performClick()
            val entry = stored(first, 112500L, 1).entries.single()
            home("Rp112.500")
            val reopened = mount()
            assertEquals(entry, stored(reopened, 112500L, 1).entries.single())
            home("Rp112.500")
            ui.onNodeWithTag("Journal").performClick()
            ui.onNodeWithTag("journal-record-" + entry.id).performScrollTo().performClick()
            ui.onNodeWithTag("receipt-delete").performScrollTo().performClick()
            ui.onNodeWithTag("confirm-delete").performClick()
            val batch = stored(reopened, 125000L, 0).deleted.single()
            home("Rp125.000")
            ui.onNodeWithTag("Journal").performClick()
            ui.onNodeWithTag("journal-trash").performScrollTo().performClick()
            ui.onNodeWithTag("trash-row-" + batch.key).performScrollTo().performClick()
            ui.onNodeWithTag("trash-restore").performScrollTo().performClick()
            assertEquals(entry, stored(reopened, 112500L, 1).entries.single())
            val final = mount()
            val result = stored(final, 112500L, 1)
            assertTrue(result.deleted.isEmpty())
            assertEquals(entry, result.entries.single())
            home("Rp112.500")
        } finally {
            ui.runOnIdle { models.forEach { it.viewModelScope.cancel() } }
            android.util.AtomicFile(path).delete()
        }
    }

    @Test fun encryptedFirstBalanceReopensWithoutBecomingIncome() {
        val path = File(ui.activity.cacheDir, "first-" + java.util.UUID.randomUUID())
        val secret = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val app = ui.activity.application
        val gate = BookGate()
        val models = mutableListOf<LabModel>()
        fun mount(): LabModel {
            val activity = ui.activity
            return ui.runOnIdle {
                val disk = AtomicBookStore(android.util.AtomicFile(path), { secret }, {})
                val fresh = LabModel(app,gate.connect(disk))
                models.add(fresh)
                activity.setContent { androidx.compose.runtime.key(fresh) { LabApp(fresh) } }
                fresh
            }
        }
        try {
            val first = mount()
            ui.waitUntil(20_000) { ui.runOnIdle { first.state.value.firstRun } }
            ui.onNodeWithTag("start-empty").performClick()
            ui.onNodeWithTag("start-save").performClick()
            ui.waitUntil(20_000) { ui.runOnIdle { first.storage.includes(first.state.value) } }
            ui.onNodeWithTag("first-zero").assertTextEquals("Rp0")
            ui.onNodeWithTag("first-balance").performClick()
            ui.onNodeWithTag("adjust-target").performTextInput("250000")
            ui.onNodeWithTag("adjust-preview").assertTextEquals("Rp250.000")
            capture("start-balance-id-390", dialog = true)
            ui.onNodeWithTag("adjust-save").performClick()
            ui.waitUntil(20_000) { ui.runOnIdle {
                first.state.value.panel == Panel.AccountDetail && first.storage.includes(first.state.value)
            } }
            val previous = requireNotNull(first.state.value.ledger)
            assertTrue(previous.entries.single().balanceAdjustment)
            val bytes = path.readBytes()
            ui.runOnIdle { first.viewModelScope.cancel() }
            val next = mount()
            ui.waitUntil(20_000) { ui.runOnIdle { next.storage.includes(next.state.value) } }
            val book = requireNotNull(next.state.value.ledger)
            assertTrue(next.state.value.startedEmpty)
            assertEquals(previous.accounts, book.accounts)
            assertEquals(previous.entries, book.entries)
            assertEquals(250000L,book.balances.values.single())
            assertEquals(0L,book.months.first().income)
            assertEquals(0L,book.months.first().expense)
            assertArrayEquals(bytes,path.readBytes())
            ui.onNodeWithTag("start-empty").assertDoesNotExist()
            capture("start-reopen-id-390")
        } finally {
            ui.runOnIdle { models.forEach { it.viewModelScope.cancel() } }
            android.util.AtomicFile(path).delete()
        }
    }

    @Test fun cp30MenuGuideAndSettingsScenes() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false) } }
        ui.onNodeWithTag("directory").performClick()
        capture("cp30-menu")
        ui.onNodeWithTag("guide-open").performClick()
        capture("cp30-guide")
        ui.onNodeWithTag("guide-filter").performClick()
        capture("cp30-guide-filter")
        androidBack()
        ui.onNodeWithTag("menu-scope-Reports").performClick()
        capture("cp30-reports")
        ui.onNodeWithTag("menu-scope-Settings").performClick()
        capture("cp30-settings-tab")
        ui.onNodeWithTag("menu-search").performTextReplacement("semua pengaturan")
        ui.onNodeWithTag("settings-index-open").performClick()
        capture("cp30-settings")
        ui.onNodeWithTag("setting-general").performScrollTo().performClick()
        capture("cp30-general")
    }

    @Test fun cp30StartTasksOpenWithoutEditsAndRespectAvailability() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        val base=model.state.value.copy(english=false)
        val book=requireNotNull(base.ledger)
        for(task in StartTask.entries) {
            ui.runOnIdle { model.update { base } }
            ui.onNodeWithTag("directory").performClick()
            ui.onNodeWithTag("guide-open").performClick()
            val tag="guide-"+task.code
            ui.onNodeWithTag("guide-list").performScrollToNode(hasTestTag(tag))
            ui.onNodeWithTag(tag).assertIsDisplayed().performClick()
            ui.waitForIdle()
            val now=model.state.value
            assertTrue(task.code,task in now.guideVisited)
            assertNotEquals(task.code,Panel.Directory,now.panel)
            assertNotEquals(task.code,Panel.NotFound,now.panel)
            assertSame(book,now.ledger)
            if(now.panel!=null)ui.onNodeWithTag("sheet").assertIsDisplayed()
            capture("cp30-"+tag)
        }
        val beta=base.copy(previewBeta=true,panel=Panel.Directory)
        for(task in listOf(StartTask.Features,StartTask.Models))
            assertSame(beta,beta.startTask(book,task))
    }

    @Test fun cp30SettingsOpenFromMenuAndReturnToTheSameList() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-scope-Settings").performClick()
        ui.onNodeWithTag("settings-index-open").assertIsDisplayed().performClick()
        for(link in settingsLinks()){
            val tag="setting-"+link.suffix
            ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
            ui.waitForIdle()
            assertEquals(tag,link.page,model.state.value.panel)
            capture("cp30-"+tag)
            androidBack()
            ui.onNodeWithTag("settings-index").assertIsDisplayed()
            assertSame(book,model.state.value.ledger)
        }
        ui.onNodeWithTag("rail-help").performScrollTo().performClick()
        ui.onNodeWithTag("rail-guide").performScrollTo().assertIsDisplayed()
        androidBack()
        ui.onNodeWithTag("rail-guide").assertDoesNotExist()
        ui.onNodeWithTag("settings-index").assertIsDisplayed()
    }

    @Test fun cp30EveryDashboardShortcutOpensItsOwnDestination() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        val base=model.state.value.copy(english=false)
        for(id in WidgetId.entries) {
            ui.runOnIdle { model.update { base.copy(widgets=listOf(WidgetPlacement(id))) } }
            val tag=when(id) {
                WidgetId.Balance -> "balance"
                WidgetId.Spending -> "insight-spending"
                WidgetId.Latest -> "all-transactions"
                WidgetId.Subscriptions -> "insight-bills"
                else -> "widget-"+id.key
            }
            ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag(tag))
            ui.onNodeWithTag(tag).assertIsDisplayed().performClick()
            ui.waitForIdle()
            val now=model.state.value
            val expected=base.openWidget(id)
            assertEquals(tag,expected.panel,now.panel)
            assertEquals(tag,expected.tab,now.tab)
            if(now.panel==Panel.Report)assertEquals(tag,expected.report,now.report)
            if(now.panel==Panel.WidgetDetail)assertEquals(tag,id,now.widgetDetail)
            assertSame(base.ledger,now.ledger)
            capture("cp30-widget-"+id.name)
        }
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-night-mdpi")
    fun cp30PlainSearchBackClearsOnlyTheQueryAtLargeType() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        ui.runOnIdle {
            model.update { copy(english=false) }
            ui.activity.setContent { CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)} }
        }
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-scope-Reports").performClick()
        for((query,tag) in listOf("uang keluar" to "menu-report-Spending","pivot" to "menu-report-Pivot",
                "transaksi ganda" to "jump-reconcile","otomasi" to "feature-Automations","penggerak" to "menu-report-Drivers")){
            ui.onNodeWithTag("menu-search").performTextReplacement(query)
            ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag(tag))
            ui.onNodeWithTag(tag).assertIsDisplayed()
            if(tag=="jump-reconcile")capture("cp30-find-320")
            androidBack()
            ui.onNodeWithTag("menu-scope-Reports").assertIsSelected()
        }
        capture("cp30-reports-320")
        androidBack()
        assertNull(model.state.value.panel)
    }

    @Test fun cp30CashSectionsKeepCustomDatesAndBackUnwindsOneLevel() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle { model.update { copy(english=false,panel=Panel.Report,report=ReportKind.CashFlow) } }
        fun tap(tag:String){
            ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
            ui.waitForIdle()
        }
        tap("report-period")
        tap("flow-details")
        ui.onNodeWithTag("report-month-1").assertDoesNotExist()
        tap("flow-day")
        tap("range-open")
        ui.onNodeWithTag("flow-day").assertDoesNotExist()
        tap("range-periods")
        tap("range-custom")
        val field=ui.onNodeWithTag("range-from")
        field.performScrollTo().performTextReplacement("31/02/2026")
        ui.onNodeWithTag("range-run").assertIsNotEnabled()
        ui.onNodeWithTag("range-error").performScrollTo()
        capture("cp30-date-invalid")
        field.performTextReplacement("1/12/2026")
        ui.onNodeWithTag("range-to").performTextReplacement("10/12/2026")
        ui.onNodeWithTag("range-run").assertIsEnabled()
        tap("range-accounts")
        androidBack()
        ui.onNodeWithTag("range-all").assertDoesNotExist()
        field.assertExists()
        androidBack()
        field.assertDoesNotExist()
        assertEquals(Panel.Report,model.state.value.panel)
        tap("flow-details")
        ui.onNodeWithTag("flow-day").assertIsSelected()
        tap("range-open")
        field.assertTextContains("1/12/2026")
        ui.onNodeWithTag("range-run").performScrollTo()
        capture("cp30-date")
        tap("range-run")
        ui.waitUntil(15000){ui.onAllNodesWithTag("range-journal").fetchSemanticsNodes().isNotEmpty()}
        tap("range-journal")
        assertEquals(java.time.LocalDate.of(2026,12,1),model.state.value.filters.from)
        assertEquals(java.time.LocalDate.of(2026,12,10),model.state.value.filters.until)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp30DirectoryShortcutsAndMatchingLocalNames() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        val base=model.state.value.copy(english=false)
        val book=requireNotNull(base.ledger)
        fun open(tag:String,query:String) {
            ui.runOnIdle{model.update{base}}
            ui.onNodeWithTag("directory").performClick()
            ui.onNodeWithTag("menu-search").performTextReplacement(query)
            ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag(tag))
            ui.onNodeWithTag(tag).assertIsDisplayed().performClick()
            ui.waitForIdle()
            val after=model.state.value
            assertNotNull(tag,after.panel)
            assertNotEquals(tag,Panel.Directory,after.panel)
            assertNotEquals(tag,Panel.NotFound,after.panel)
            assertSame(book,after.ledger)
        }
        for((tag,term) in listOf("customize-dashboard" to "atur dasbor","lab" to "laboratorium desain",
            "trial" to "simulasi saldo","route-check" to "uji navigasi","jump-reconcile" to "transaksi ganda",
            "jump-transfer" to "pasangan transfer","jump-new-rule" to "buat aturan otomatis",
            "jump-payee" to "aturan penerima","jump-export" to "atur ekspor","jump-platforms" to "platform pendanaan",
            "jump-sessions" to "sesi aktif","jump-methods" to "metode masuk",
            "jump-connected" to "aplikasi terhubung","jump-models" to "profil model")) {
            open(tag,term)
            capture("cp30-"+tag)
        }
        for(hit in book.directoryIndex().filter{it.title.trim().length>=2}.distinctBy{it.route}){
            open("hit-"+hit.key,hit.title)
            assertEquals(hit.route,model.state.value.feature)
            capture("cp30-cari-"+hit.route.name)
        }
    }

    // Start from a populated parent, exercise its own control, and cancel without writing.
    private fun fromParent(state:Session,parent:Panel,tag:String,target:Panel,first:String?=null){
        val model=ui.activity.model
        ui.runOnIdle { model.update { state.copy(panel=parent,english=false,dark=true) } }
        ui.waitForIdle()
        fun tap(id:String){
            ui.onNodeWithTag(id).performScrollTo().assertIsDisplayed().performClick()
            ui.waitForIdle()
        }
        if(first!=null)tap(first)
        if(tag=="venture-event-delete-first")tap("venture-event-first")
        if(tag=="portfolio-event-delete-dep")tap("portfolio-event-dep")
        if(tag=="close")ui.onNodeWithTag(tag).assertIsDisplayed().performClick() else tap(tag)
        ui.waitForIdle()
        assertEquals(tag,target,model.state.value.panel)
        assertSame(tag,state.ledger,model.state.value.ledger)
        capture("cp30-parent-"+target.name)
        verifyPanelCancel(target,parent)
    }

    @Test fun cp30LoanAndPlanningControlsReturnToTheirParents(){
        animationScale(0f)
        start()
        val base=ui.activity.model.state.value
        val book=requireNotNull(base.ledger)
        val loan=book.changeLoan(LoanChange.Save("audit","Pinjaman contoh",LoanKind.Other,12000,10000,
            12.0,24,book.asOf.minusMonths(2),100,1000,31,"","",true))
        for((key,target) in listOf("edit" to Panel.LoanEdit,"note" to Panel.LoanNote,
            "correct" to Panel.LoanCorrect,"delete" to Panel.LoanDelete)){
            fromParent(base.copy(ledger=loan,selectedLoanId="audit"),Panel.LoanDetail,"loan-"+key,target)
        }
        val bill=base.copy(selectedBillId=book.bills.first().id)
        fromParent(bill,Panel.BillDetail,"bill-edit",Panel.BillEdit,"bill-tab-2")
        fromParent(bill,Panel.BillDetail,"bill-skip",Panel.BillSkip)
        fromParent(base.copy(selectedBudgetLineId=requireNotNull(book.catalog.budget).lines.first().id),
            Panel.BudgetLineDetail,"budget-edit",Panel.BudgetLineEdit)
        fromParent(base,Panel.Budget,"budget-rename",Panel.BudgetRename)
        fromParent(base.copy(selectedEntityId=book.catalog.trackers.first().id),
            Panel.TrackerDetail,"tracker-edit",Panel.TrackerEdit,"tracker-tab-2")
    }

    @Test fun cp30PayeeGroupsAndRuleControlsReturnToTheirParents(){
        animationScale(0f)
        start()
        val base=ui.activity.model.state.value
        val book=requireNotNull(base.ledger)
        val payee=base.copy(selectedEntityId=book.catalog.payees.first().id)
        fromParent(payee,Panel.PayeeDetail,"payee-aliases",Panel.MetadataAlias,"payee-manage")
        fromParent(payee,Panel.PayeeDetail,"merge-payee",Panel.MetadataMerge,"payee-manage")
        fromParent(base,Panel.PayeeSettings,"payee-bulk",Panel.PayeeBulkConfirm)
        val member=book.accounts.first()
        val accounts=base.copy(selectedAccountGroupId="audit",ledger=book
            .changeAccountGroup(AccountGroupChange.Create("audit","Contoh",null,"","#557FC5"))
            .changeAccountGroup(AccountGroupChange.Link("audit",setOf(member.id))))
        fromParent(accounts,Panel.AccountGroupDetail,"ag-edit",Panel.AccountGroupEdit)
        fromParent(accounts,Panel.AccountGroupDetail,"ag-unlink-"+member.id,Panel.AccountGroupUnlink)
        val group=base.copy(selectedGroupId=book.catalog.groups.first().id)
        fromParent(group,Panel.GroupDetail,"group-add",Panel.GroupAdd)
        fromParent(group,Panel.GroupDetail,"group-delete",Panel.GroupDelete,"group-manage")
        val rule=AutoRule("audit","Contoh",conditions=listOf(AutoCondition(text="teh")),
            actions=listOf(AutoAction(AutoActionKind.Note,note="Minum")))
        val saved=base.copy(ledger=book.saveRule(rule))
        fromParent(saved,Panel.Automations,"auto-delete-audit",Panel.AutomationDelete)
        fromParent(saved.copy(autoDraft=rule.copy(name="Baru"),autoOriginal=rule,autoId=rule.id),
            Panel.AutomationEditor,"close",Panel.AutomationDiscard)
    }

    @Test fun cp30InvestmentControlsReturnToTheirParents(){
        animationScale(0f)
        start()
        val base=ui.activity.model.state.value
        val book=requireNotNull(base.ledger)
        val day=book.asOf
        val portfolio=base.copy(portfolioId="audit",ledger=book.savePortfolio(Portfolio("audit","Portofolio contoh"))
            .savePortfolioEvent("audit",PortfolioEvent("dep",PortfolioEventKind.Deposit,day.minusDays(5),100_000)))
        fromParent(portfolio,Panel.PortfolioDetail,"portfolio-delete",Panel.PortfolioDelete)
        fromParent(portfolio,Panel.PortfolioDetail,"portfolio-event-delete-dep",Panel.PortfolioEventDelete,"portfolio-tab-2")
        val venture=base.copy(ventureDealId="audit",ledger=book.saveVenturePlatform(VenturePlatform("store","Platform contoh"))
            .saveVentureDeal(VentureDeal("audit","Usaha contoh",day.minusDays(8),principal=100000))
            .addVentureEvent("audit",VentureEvent("first",VentureEventKind.Initial,day.minusDays(8))))
        fromParent(venture,Panel.VenturePlatforms,"venture-platform-delete-store",Panel.VenturePlatformDelete)
        fromParent(venture,Panel.VentureDealDetail,"venture-delete",Panel.VentureDealDelete)
        fromParent(venture,Panel.VentureDealDetail,"venture-event-delete-first",Panel.VentureEventDelete)
    }

    @Test fun cp30SearchFindsAllFifteenKindsInAnExtendedSample() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=RouteBooks().book.changeAccountGroup(
            AccountGroupChange.Create("extra","Rekening liburan",null,"","#557FC5"))
        val base=model.state.value.copy(english=false,ledger=book)
        val hits=book.directoryIndex().filter{it.title.trim().length>=2}.distinctBy{it.route}
        assertEquals(15,hits.size)
        for(hit in hits){
            ui.runOnIdle{model.update{base}}
            ui.onNodeWithTag("directory").performClick()
            ui.onNodeWithTag("menu-search").performTextReplacement(hit.title)
            val tag="hit-"+hit.key
            ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag(tag))
            ui.onNodeWithTag(tag).assertIsDisplayed().performClick()
            ui.waitForIdle()
            val opened=model.state.value
            assertNotEquals(tag,Panel.Directory,opened.panel)
            assertNotEquals(tag,Panel.NotFound,opened.panel)
            assertEquals(tag,opened.panel,opened.directoryReturn)
            assertEquals(tag,hit.route,opened.feature)
            assertSame(book,opened.ledger)
            capture("extra-cari-"+hit.route.name)
            androidBack()
            assertEquals(tag,Panel.Directory,model.state.value.panel)
            assertSame(book,model.state.value.ledger)
        }
    }

    @Test fun cp30ConnectedSampleBrowseAndCancelNeverPosts(){
        animationScale(0f)
        start()
        val model=ui.activity.model
        val local=requireNotNull(model.state.value.ledger)
        val writes=java.util.concurrent.atomic.AtomicInteger()
        val account="""{"id":"a","name":"Tunai","type":"system","currencyCode":"IDR","accountCategory":"cash","status":"active","currentBalance":50000}"""
        val fake=BookTransport{method,path,_ ->
            if(method!="GET"){
                writes.incrementAndGet()
                throw BookRequestFailure(ServerProblem.Forbidden)
            }
            if(path=="/accounts") """{"response":[$account]}""" else """{"response":[]}"""
        }
        fun shown(tag:String){
            ui.waitUntil(15000){ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        }
        fun press(tag:String){
            shown(tag)
            ui.onNodeWithTag(tag).performClick()
            ui.waitForIdle()
        }
        fun tab(name:String){ui.onNodeWithTag(name).performClick().assertIsSelected();ui.waitForIdle()}
        try{
            ui.runOnIdle{model.update{copy(english=false)};model.connectDirectory(fake)}
            shown("cash-balance")
            tab("Journal")
            press("cash-trash")
            capture("extra-trash")
            androidBack()
            shown("journal-total")
            capture("extra-journal")
            press("period-toggle")
            ui.onNodeWithTag("period-from").performScrollTo().performTextReplacement("31/02/2026")
            ui.onNodeWithTag("filtered-net").assertDoesNotExist()
            ui.onNodeWithTag("period-from").performTextReplacement("01/02/2026")
            shown("filtered-net")
            press("period-recent")
            ui.onNodeWithTag("period-recent").assertIsSelected()
            press("period-type")
            press("period-type-pair")
            ui.onNodeWithTag("period-type-pair").assertDoesNotExist()
            shown("period-type")
            capture("extra-filter")
            press("period-type")
            androidBack()
            ui.onNodeWithTag("period-type-pair").assertDoesNotExist()
            androidBack()
            ui.onNodeWithTag("period-recent").assertDoesNotExist()
            shown("period-clear")
            capture("extra-filter-closed")
            press("period-clear")
            ui.onNodeWithTag("period-clear").assertDoesNotExist()
            tab("Analysis")
            shown("cash-flow-net")
            capture("extra-analysis")
            tab("Accounts")
            press("cash-create")
            shown("cash-name")
            capture("extra-account")
            press("cash-cancel")
            tab("Dashboard")
            for(kind in ServerDirectory.entries){
                press("book-directory-"+kind.name)
                shown("server-add")
                capture("extra-server-"+kind.name)
                androidBack()
                assertNull(model.state.value.panel)
            }
            assertSame(local,model.state.value.ledger)
            assertEquals(0,writes.get())
        }finally{
            ui.runOnIdle{model.connectDirectory(null)}
        }
    }

    @Test fun cp30LoadingShowsProgressAndWithholdsThePreviousBook() {
        start()
        val model=ui.activity.model
        val original=model.state.value
        ui.runOnIdle{model.update{Session(english=false,dark=true)}}
        ui.onNodeWithTag("workspace").assertDoesNotExist()
        ui.onNodeWithTag("balance").assertDoesNotExist()
        ui.onNodeWithTag("add").assertDoesNotExist()
        ui.onNodeWithTag("book-loading").assertIsDisplayed()
        capture("extra-loading")
        ui.runOnIdle{model.update{original}}
        ui.onNodeWithTag("balance").assertIsDisplayed()
        assertSame(original.ledger,model.state.value.ledger)
    }

    @Test fun cp31ToolbarAndJournalUnwindWithoutLosingFilters() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger
        ui.runOnIdle { model.update { copy(english=false,dark=true) } }
        fun tap(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.onNodeWithTag("period-picker").performClick()
        capture("cp31-year")
        androidBack()
        ui.onNodeWithTag("Journal").performClick()
        val area=bounds("journal-periods")
        assertTrue(area.width>=84f && area.height>=48f)
        ui.onNodeWithTag("journal-periods").performClick()
        ui.onNodeWithTag("journal-export").assertIsDisplayed()
        capture("cp31-period-summary")
        androidBack()
        ui.onNodeWithTag("journal-export").assertDoesNotExist()
        assertEquals(Tab.Journal,model.state.value.tab)
        ui.onNodeWithTag("journal-filters").performClick()
        tap("filter-dates")
        tap("filter-window-Quarter")
        capture("cp31-filter-clear")
        tap("filter-from")
        ui.onNodeWithTag("filter-until").assertDoesNotExist()
        ui.onNodeWithTag("filter-month").assertDoesNotExist()
        capture("cp31-filter-calendar")
        androidBack()
        ui.onNodeWithTag("filter-until").assertExists()
        androidBack()
        ui.onNodeWithTag("filter-from").assertDoesNotExist()
        ui.onNodeWithTag("filter-apply").performClick()
        ui.waitForIdle()
        assertEquals(JournalWindow.Quarter,model.state.value.filters.window)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp31AccountPagesReturnToDetailsAndBackCancelsTheReview(){
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        val account=book.manualAccounts().first()
        ui.runOnIdle { model.update { copy(english=false,dark=true,tab=Tab.Accounts,
            selectedAccountId=account.id,panel=Panel.AccountDetail) } }
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        capture("cp31-account")
        hit("account-movements")
        ui.onNodeWithTag("change-journal-"+account.id).assertExists()
        ui.onNodeWithTag("change-"+account.id).assertDoesNotExist()
        capture("cp31-changes")
        androidBack()
        hit("account-forecast")
        hit("forecast-window-90")
        capture("cp31-forecast")
        ui.onNodeWithTag("account-detail-back").assertIsDisplayed().performClick()
        hit("account-manage")
        capture("cp31-manage")
        hit("opening-edit")
        ui.onNodeWithTag("opening-revise").performScrollTo().performTextReplacement("17025")
        hit("opening-review")
        capture("cp31-review")
        androidBack()
        ui.onNodeWithTag("opening-revise").assertTextContains("17025")
        androidBack()
        ui.onNodeWithTag("opening-edit").assertExists()
        androidBack()
        hit("resource-share")
        capture("cp31-share")
        androidBack()
        ui.onNodeWithTag("account-record").assertExists()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp31ScheduleFiltersAndSimulationAreSeparate(){
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle { model.update { copy(english=false,dark=true,panel=Panel.Bills) } }
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        capture("cp31-schedules")
        hit("bill-type-filter")
        capture("cp31-types")
        hit("bill-window")
        ui.onNodeWithTag("bill-from").performScrollTo().performTextReplacement("01/12/2026")
        ui.onNodeWithTag("bill-through").performScrollTo().performTextReplacement("31/12/2026")
        ui.onNodeWithTag("bill-visible-total").performScrollTo().assertIsDisplayed()
        capture("cp31-bill-dates")
        androidBack()
        ui.onNodeWithTag("bill-from").assertDoesNotExist()
        hit("bill-calendar")
        hit("bill-simulation")
        hit("simulated-changes")
        ui.onNodeWithTag("simulated-changes").assertIsSelected()
        capture("cp31-simulation")
        androidBack()
        ui.onNodeWithTag("simulated-changes").assertDoesNotExist()
        assertEquals(Panel.Bills,model.state.value.panel)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp31ReportChoicesCloseBeforeGoingBackToOverview(){
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle { model.update { copy(english=false,dark=true,panel=Panel.Report,report=ReportKind.Trends) } }
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        hit("range-open")
        ui.onNodeWithTag("report-period").assertDoesNotExist()
        hit("range-run")
        ui.waitUntil(15000){ui.onAllNodesWithTag("range-balance").fetchSemanticsNodes().isNotEmpty()}
        hit("range-axes")
        ui.onNodeWithTag("range-axis-Payee").assertExists()
        hit("range-balance")
        ui.onNodeWithTag("range-axis-Payee").assertDoesNotExist()
        hit("series-Trends")
        hit("series-categories")
        ui.onNodeWithTag("series-back").performScrollTo()
        capture("cp31-trend-category")
        androidBack()
        ui.onNodeWithTag("series-categories").assertExists()
        androidBack()
        ui.onNodeWithTag("series-categories").assertDoesNotExist()
        ui.onNodeWithTag("range-return").assertIsDisplayed().performClick()
        ui.onNodeWithTag("report-period").assertExists()
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-mdpi")
    fun cp31NarrowJournalAndAccountAtLargeType() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle {
            model.update { copy(english=false,dark=false,tab=Tab.Journal) }
            ui.activity.setContent { CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)} }
        }
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        hit("journal-periods")
        ui.onNodeWithTag("journal-export").performScrollTo().assertIsDisplayed()
        capture("cp31-journal-320")
        ui.runOnIdle{model.update{copy(tab=Tab.Accounts,panel=Panel.AccountDetail,selectedAccountId=book.manualAccounts().first().id)}}
        hit("account-movements")
        ui.onNodeWithTag("account-detail-back").assertIsDisplayed()
        capture("cp31-account-320")
        androidBack()
        hit("account-manage")
        ui.onNodeWithTag("account-detail-back").assertIsDisplayed().performClick()
        ui.onNodeWithTag("account-manage").assertExists()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp32DisplayControlsAndAnalysisViewsKeepTheLedger(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(panel=Panel.Appearance,english=false,dark=true)}}
        hit("display-insight-tint")
        hit("leather-Slate")
        ui.onNodeWithTag("leather-Slate").assertIsSelected()
        ui.onNodeWithTag("leather-Slate").performScrollTo()
        capture("cp32-preferences")
        ui.runOnIdle{model.update{copy(panel=null,tab=Tab.Dashboard)}}
        assertFalse(model.state.value.general.insightTint)
        assertEquals(SurfaceTone.Slate,model.state.value.general.leather)
        capture("cp32-dashboard")
        ui.runOnIdle{model.update{copy(tab=Tab.Analysis)}}
        for(view in listOf(FlowView.Bars,FlowView.Distribution,FlowView.Summary)){
            ui.onNodeWithTag("analysis-view-"+view.name).assertIsDisplayed().performClick().assertIsSelected()
            assertEquals(view,model.state.value.general.analysisView)
            capture("cp32-analysis-"+view.name)
        }
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp39AccountAppearanceStaysInDraftAndCanBeCancelled(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val account=book.manualAccounts().first{it.markKey()=="bca"}
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(tab=Tab.Accounts,panel=Panel.AccountDetail,selectedAccountId=account.id)}}
        capture("cp39-detail")
        hit("account-edit")
        capture("cp39-form")
        recordTransition("cp39-open","card-style")
        ui.onNodeWithTag("finish-paspor-blue").assertExists()
        capture("cp39-bank")
        hit("finish-paspor-platinum")
        hit("logo-picker")
        ui.onNodeWithTag("logo-search").performTextReplacement("dana")
        hit("logo-choice-dana")
        ui.onNodeWithTag("account-design-reset").performScrollTo().assertIsDisplayed()
        capture("cp39-reset")
        hit("card-style")
        ui.onNodeWithTag("finish-auto").assertIsSelected()
        ui.onNodeWithTag("finish-lagoon").assertDoesNotExist()
        capture("cp39-single")
        ui.onNodeWithTag("finish-sun").performScrollTo().assertIsDisplayed()
        recordTransition("cp39-choose","finish-sun")
        ui.onNodeWithTag("account-name").assertIsDisplayed()
        capture("cp39-selected")
        hit("card-style")
        ui.onNodeWithTag("finish-sun").performScrollTo().assertIsSelected()
        capture("cp39-motif")
        androidBack()
        ui.onNodeWithTag("account-name").assertTextContains(account.name)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("page-discard").assertIsDisplayed()
        androidBack()
        ui.onNodeWithTag("account-name").assertTextContains(account.name)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("page-discard").performClick()
        ui.waitForIdle()
        assertSame(book,model.state.value.ledger)
        assertEquals(Panel.AccountDetail,model.state.value.panel)
        hit("account-edit")
        hit("card-style")
        hit("finish-paspor-platinum")
        hit("logo-picker")
        ui.onNodeWithTag("logo-search").performTextReplacement("dana")
        hit("logo-choice-dana")
        ui.onNodeWithTag("account-save").assertIsEnabled().performClick()
        awaitReviewCompletion(model)
        assertFalse(model.state.value.saveFailed)
        assertEquals(Panel.AccountDetail,model.state.value.panel)
        val after=requireNotNull(model.state.value.ledger)
        val saved=after.accounts.single{it.id==account.id}
        assertEquals("dana",saved.markKey())
        assertNull(saved.cardStyle)
        assertEquals(WalletArt.Lagoon,saved.artwork())
        assertEquals(book.balances[account],after.balances[saved])
        assertEquals(book.entries.map{it.signed},after.entries.map{it.signed})
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp39OpeningReviewBackAndHistoryRespectTheActiveAccount(){
        val book=startExampleBook()
        val model=ui.activity.model
        val a=book.manualAccounts().first{it.markKey()=="bca"}
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(panel=Panel.AccountDetail,tab=Tab.Accounts,selectedAccountId=a.id)}}
        hit("account-more")
        val row=book.entries.filter{it.account.id==a.id}[3]
        ui.onNodeWithTag("account-row-"+row.id).assertExists()
        hit("account-more")
        ui.onNodeWithTag("account-row-"+row.id).assertDoesNotExist()
        hit("account-manage")
        hit("opening-edit")
        ui.onNodeWithTag("opening-revise").performTextReplacement("1234567")
        hit("opening-review")
        capture("cp39-review")
        ui.onNodeWithTag("account-detail-back").performClick()
        ui.onNodeWithTag("opening-revise").assertTextContains("1234567")
        ui.onNodeWithTag("account-detail-back").performClick()
        hit("account-archive")
        capture("cp39-archive")
        hit("account-revision-cancel")
        ui.onNodeWithTag("account-detail-back").performClick()
        ui.onNodeWithTag("account-manage").assertIsDisplayed()
        capture("cp39-settings")
        hit("account-journal")
        ui.runOnIdle{
            assertEquals(Tab.Journal,model.state.value.tab)
            assertEquals(a.id,model.state.value.filters.accountId)
            assertSame(book,model.state.value.ledger)
        }
    }

    @Test fun cp39CancelDiagonalOrReverseGestureDoesNotRevealBalances(){
        animationScale(1f)
        start()
        ui.onNodeWithTag("Accounts").performClick()
        val a=AccountMix(ui.activity.model.state.value.ledger!!.activeBalances()).positive.first().key
        val share=ui.onNodeWithTag("share-"+a.id)
        val summary=ui.onNodeWithTag("portfolio-summary")
        summary.performTouchInput { down(center);moveBy(Offset(0f,32f));cancel() }
        share.assertDoesNotExist()
        summary.performTouchInput { down(center);moveBy(Offset(0f,32f));moveTo(center);up() }
        share.assertDoesNotExist()
        // A drag now scrolls the workspace, even when it starts on the disclosure.
        ui.onNodeWithTag("workspace").performScrollToIndex(0)
        ui.onNodeWithTag("portfolio-summary").performTouchInput { down(center);moveBy(Offset(34f,37f));up() }
        share.assertDoesNotExist()
        ui.onNodeWithTag("workspace").performScrollToIndex(0)
        ui.onNodeWithTag("portfolio-summary").performClick()
        share.assertIsDisplayed()
        summary.performClick()
        share.assertDoesNotExist()
    }

    @Test fun cp39RenameRevertsToOriginalCardAndKeepsSelectionOnBack(){
        val book=startExampleBook()
        val model=ui.activity.model
        val a=book.manualAccounts().first{it.markKey()=="bca"}
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(english=true,dark=false,panel=Panel.AccountEdit,selectedAccountId=a.id)}}
        hit("logo-picker")
        hit("logo-mode-auto")
        hit("card-style")
        hit("finish-paspor-platinum")
        ui.onNodeWithTag("account-name").performTextReplacement("DANA")
        ui.onNodeWithTag("account-design-reset").assertExists()
        ui.onNodeWithTag("account-name").performTextReplacement(a.name)
        ui.onNodeWithTag("account-design-reset").assertDoesNotExist()
        capture("cp39-light")
        hit("card-style")
        ui.onNodeWithTag("finish-paspor-platinum").assertIsSelected()
        ui.onNodeWithTag("account-return").performClick()
        hit("account-kind")
        capture("cp39-kind")
        ui.onNodeWithTag("account-save").assertDoesNotExist()
        androidBack()
        hit("account-payment")
        capture("cp39-payment")
        ui.onNodeWithTag("account-return").performClick()
        ui.onNodeWithTag("account-payment").assertIsDisplayed()
        hit("logo-picker")
        ui.onNodeWithTag("logo-search").performTextReplacement("unknown-wallet")
        ui.onNodeWithTag("logo-empty").assertIsDisplayed()
        capture("cp39-empty")
        androidBack()
        ui.onNodeWithTag("account-name").assertTextContains(a.name)
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp39ForecastAndCardChoiceRestAtTheSameValues(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val account=book.manualAccounts().first{it.markKey()=="bca"}
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(tab=Tab.Accounts,panel=Panel.AccountDetail,selectedAccountId=account.id)}}
        hit("account-forecast")
        hit("forecast-window-7")
        capture("cp39-week")
        hit("forecast-window-90")
        val last=book.forwardBalances(90)[account].orEmpty().lastOrNull()?.closing ?: book.balances.getValue(account).toBigInteger()
        ui.onNodeWithTag("account-forecast-closing").assertIsDisplayed()
        ui.onAllNodesWithText(Style(true,false).grossMoney(last),useUnmergedTree=true)
            .fetchSemanticsNodes().let{assertTrue(it.isNotEmpty())}
        capture("cp39-quarter")
        androidBack()
        hit("account-edit")
        hit("account-add-limit")
        ui.onNodeWithTag("account-credit-limit").performScrollTo().assertIsDisplayed()
        hit("account-hide-limit")
        hit("card-style")
        ui.waitForIdle()
        capture("cp39-idle")
        ui.mainClock.advanceTimeBy(1000)
        capture("cp39-still")
        val files=File(requireNotNull(System.getProperty("lajur.previews")))
        assertArrayEquals(File(files,"cp39-idle.png").readBytes(),File(files,"cp39-still.png").readBytes())
        ui.onNodeWithTag("account-return").performClick()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp39FixedLogoAndCardPickerSurviveQuickBackWithoutSaving(){
        animationScale(0f)
        val book=startExampleBook()
        val model=ui.activity.model
        val a=book.manualAccounts().first{it.markKey()=="mandiri"}
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(tab=Tab.Accounts,panel=Panel.AccountEdit,selectedAccountId=a.id)}}
        hit("card-style")
        capture("cp39-mandiri")
        hit("finish-visa-business")
        hit("logo-picker")
        ui.onNodeWithTag("logo-search").performTextReplacement("DANA")
        androidBack()
        hit("card-style")
        ui.onNodeWithTag("finish-visa-business").performScrollTo().assertIsSelected()
        androidBack()
        ui.onNodeWithTag("account-name").assertTextContains(a.name)
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp39GroupMemberReturnsToTheSameGroupAndCancelLeavesLinksIntact(){
        val book=startExampleBook()
        val model=ui.activity.model
        val group=book.catalog.accountGroups.first{it.accountIds.isNotEmpty()}
        val id=group.accountIds.first()
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(tab=Tab.Accounts,panel=Panel.AccountGroupDetail,selectedAccountGroupId=group.id)}}
        hit("ag-edit")
        ui.onNodeWithTag("ag-name").performTextReplacement("Perubahan sementara")
        capture("cp39-group-edit")
        androidBack()
        ui.onNodeWithTag("page-discard").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(Panel.AccountGroupDetail,model.state.value.panel)
        hit("ag-unlink-"+id)
        capture("cp39-group-unlink")
        androidBack()
        hit("ag-detail-account-"+id)
        assertEquals(Panel.AccountDetail,model.state.value.panel)
        assertEquals(id,model.state.value.selectedAccountId)
        hit("account-manage")
        ui.onNodeWithTag("account-remove-unused").assertDoesNotExist()
        androidBack()
        androidBack()
        assertEquals(Panel.AccountGroupDetail,model.state.value.panel)
        assertEquals(group.id,model.state.value.selectedAccountGroupId)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp39EmptyAccountIsRemovedOnlyAfterExplicitConfirmation(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(english=false,tab=Tab.Accounts,panel=Panel.AccountCreate)}}
        ui.onNodeWithTag("account-name").performTextReplacement("Dompet percobaan")
        ui.onNodeWithTag("account-save").performClick()
        awaitReviewCompletion(model)
        val saved=requireNotNull(model.state.value.ledger)
        val id=requireNotNull(model.state.value.selectedAccountId)
        assertTrue(saved.unusedAccount(id))
        hit("account-manage")
        hit("account-remove-unused")
        capture("cp39-empty-delete")
        hit("account-revision-cancel")
        assertSame(saved,model.state.value.ledger)
        hit("account-remove-unused")
        hit("account-revision-confirm")
        awaitReviewCompletion(model)
        val result=requireNotNull(model.state.value.ledger)
        assertFalse(result.accounts.any{it.id==id})
        assertEquals(book.balances,result.balances)
        assertEquals(book.entries,result.entries)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp39AllVisibleEdgesCanScrollClearOfThePinnedAction(){
        val book=startExampleBook()
        val model=ui.activity.model
        fun reveal(tag:String,footer:String){
            val node=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
            ui.waitForIdle()
            val rect=node.fetchSemanticsNode().boundsInRoot
            assertTrue("$tag visible $rect",rect.width>=48f && rect.height>=48f)
            assertTrue("$tag under footer",rect.bottom<=bounds(footer).top)
        }
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        for(issuer in listOf("bca","mandiri","dana")){
            val a=book.manualAccounts().first{it.markKey()==issuer}
            ui.runOnIdle{model.update{copy(panel=Panel.AccountEdit,tab=Tab.Accounts,selectedAccountId=a.id)}}
            if(issuer=="bca"){
                reveal("account-add-limit","account-save")
                hit("account-kind")
                ManualAccountKind.entries.forEach{reveal("account-kind-"+it.key,"account-return")}
                capture("cp39-kind-end")
                androidBack()
            }
            hit("card-style")
            if(issuer!="dana"){
                WalletArt.entries.filter{it.owner==issuer}.forEach{reveal("finish-"+it.key,"account-return")}
            }
            for(motif in listOf("tide","sky","pine","halo","silk","sun","frost","ink")){
                reveal("finish-"+motif,"account-return")
            }
            capture("cp39-end-"+issuer)
            hit("finish-ink")
            hit("card-style")
            ui.onNodeWithTag("finish-ink").performScrollTo().assertIsSelected()
            ui.onNodeWithTag("account-return").performClick()
            ui.onNodeWithTag("close").performClick()
            ui.onNodeWithTag("page-discard").assertIsDisplayed().performClick()
            ui.waitForIdle()
            assertEquals(Panel.AccountDetail,model.state.value.panel)
            assertSame(book,model.state.value.ledger)
        }
    }

    @Test fun cp32SeparateAccountPickersKeepUnsavedName(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        val base=book.manualAccounts().first()
        ui.runOnIdle{model.update{copy(panel=Panel.AccountEdit,selectedAccountId=base.id,english=false)}}
        ui.onNodeWithTag("account-name").performTextReplacement("DANA")
        hit("logo-picker")
        hit("logo-mode-auto")
        hit("logo-picker")
        ui.onNodeWithTag("logo-mode-auto").assertIsSelected()
        capture("cp32-dana-logo")
        ui.onNodeWithTag("account-return").performClick()
        hit("card-style")
        ui.onNodeWithTag("account-save").assertDoesNotExist()
        capture("cp32-dana-art")
        androidBack()
        ui.onNodeWithTag("account-name").assertTextContains("DANA")
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp32DailyChangesRiskAndChartCursors(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(panel=Panel.Trend,english=false)}}
        hit("trend-mode-1")
        hit("trend-low")
        ui.onNodeWithTag("trend-mode-1").assertIsSelected()
        capture("cp32-deltas")
        hit("daily-history")
        ui.onNodeWithTag("day-journal").assertDoesNotExist()
        ui.onNodeWithTag("history-journal").assertDoesNotExist()
        ui.onNodeWithTag("daily-history").assertIsSelected()
        capture("cp33-daily")
        hit("balance-day-0")
        assertEquals(Tab.Journal,model.state.value.tab)
        assertEquals(book.months.first().points.first().date,model.state.value.filters.from)
        assertEquals(model.state.value.filters.from,model.state.value.filters.until)
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.InvestmentCalculator)}}
        hit("projection-metric-2")
        ui.onNodeWithTag("projection-chart").performScrollTo().performTouchInput{click(Offset(6f,center.y))}
        ui.onNodeWithTag("projection-chart").performSemanticsAction(SemanticsActions.SetProgress){it(12f)}
        ui.onNodeWithText("1 th").assertExists()
        capture("cp32-capital")
        ui.runOnIdle{model.update{copy(report=ReportKind.Fire)}}
        ui.onNodeWithTag("fire-chart").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress){it(24f)}
        ui.onNodeWithText("2 th").assertExists()
        capture("cp32-fire-year")
        assertSame(book,model.state.value.ledger)
        val account=book.activeManual().first()
        val amount=book.balances.getValue(account).coerceAtLeast(0L)
        val plan=Entry("risk",book.asOf.plusDays(2),account,book.defaultCategory,"Cicilan",-amount-300000,"cash",null,isPlanned=true)
        ui.runOnIdle{model.update{copy(ledger=book.copy(planned=listOf(plan)),panel=null,tab=Tab.Accounts)}}
        val list=ui.onNodeWithTag("workspace")
        list.performScrollToNode(hasTestTag("account-risk"))
        ui.onNodeWithTag("account-risk").performClick()
        list.performScrollToNode(hasTestTag("risk-account-"+account.id))
        list.performSemanticsAction(SemanticsActions.ScrollBy){it(0f,106f)}
        capture("cp32-risk")
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-mdpi")
    fun cp32LargeTextFitsSmallScreen(){
        start()
        val model=ui.activity.model
        ui.runOnIdle{
            model.update{copy(english=false,dark=false,panel=Panel.Trend)}
            ui.activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
        }
        fun show(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        show("daily-chart")
        capture("cp32-trend-320")
        show("day-journal")
        ui.runOnIdle{model.update{copy(panel=Panel.Bills)}}
        show("bill-calendar")
        capture("cp32-schedules-320")
        show("bill-create")
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.Fire)}}
        show("fire-target-Regular")
        capture("cp32-fire-320")
        show("fire-configure")
        ui.runOnIdle{model.update{copy(report=ReportKind.InvestmentCalculator)}}
        show("projection-real")
        capture("cp32-investment-320")
        show("projection-configure").performClick()
        ui.onNodeWithTag("projection-results").assertIsDisplayed()
    }

    private fun startExampleBook():Ledger{
        ui.waitUntil(20_000){ui.activity.model.state.value.firstRun}
        val model=ui.activity.model
        ui.waitForIdle()
        ui.onNodeWithTag("start-demo").performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle { assertFalse(model.state.value.firstRun) }
        ui.waitUntil(20_000){ui.activity.model.state.value.let{it.ledger!=null || it.failed}}
        ui.runOnIdle{model.update{copy(english=false,dark=true)}}
        val session=model.state.value
        val book=requireNotNull(session.ledger)
        assertEquals(DiskStatus.Off,model.storage.state.value)
        assertTrue(book.catalog.portfolios.size>=2)
        assertTrue(book.catalog.portfolios.all{it.balance(book.asOf).total!=null && it.balance(book.asOf).holdings.isNotEmpty()})
        assertTrue(book.catalog.ventureDeals.all{it.metrics(book.asOf).nav!=null})
        assertTrue(book.catalog.venturePlatforms.isNotEmpty() && book.catalog.ventureDeals.isNotEmpty())
        assertTrue(book.catalog.vehicles.isNotEmpty() && book.catalog.loans.isNotEmpty())
        assertTrue(book.catalog.automations.isNotEmpty() && book.catalog.accountGroups.isNotEmpty())
        assertTrue(session.templates.isNotEmpty() && session.templates.all{it.issue(book,session.templates)==null})
        assertTrue(session.journalViews.all{it.available(book)})
        return book
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-night-mdpi")
    fun cp34NarrowReportAndDetailSweep(){
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle{
            ui.activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
        }
        fun inspect(name:String){
            ui.waitForIdle()
            ui.onNodeWithTag("sheet").assertIsDisplayed()
            capture("large-"+name)
            val nodes=ui.onAllNodes(hasAnyAncestor(hasTestTag("sheet")),useUnmergedTree=true)
                .fetchSemanticsNodes()
            val stats=ui.runOnIdle{
                val hints=mutableListOf<String>()
                var count=0
                for(node in nodes){
                    val action=node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?:continue
                    val layouts=mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                    if(!action(layouts))continue
                    for(layout in layouts){
                        count++
                        val lines=0 until layout.lineCount
                        val last=lines.lastOrNull()?:continue
                        val ellipsis=lines.any{layout.isLineEllipsized(it)}
                        val text=layout.layoutInput.text.text
                        val cut=layout.getLineEnd(last)<text.trimEnd().length
                        val excess=lines.maxOf{maxOf(layout.getLineRight(it)-layout.size.width,-layout.getLineLeft(it))}
                        if(ellipsis || cut || excess>1f){
                            // A missing digit changes the amount. Check actual layout, not just semantics.
                            val numeric=text.trimStart('+','−','-').startsWith("Rp")
                            assertFalse("Clipped amount on $name: $text (overflow $excess px)",numeric)
                            val sample=text.replace(Regex("\\s+")," ").take(65)
                            val reason=when{
                                ellipsis->"ellipsis"
                                cut->"end"
                                else->"bounds"
                            }
                            hints.add("$reason($excess px, ${layout.size.width} px) $sample")
                        }
                    }
                }
                listOf(name,count,hints.size,hints.joinToString(" | ")).joinToString("\t")
            }
            auditFile?.let{File(it.parentFile,"wrap.tsv").appendText(stats+"\n")}
        }
        fun press(key:String){
            ui.onNodeWithTag(key).performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
            inspect(key)
        }
        val tracker=book.catalog.trackers.maxBy{book.trackerRows(it).size}
        val goal=book.catalog.goals.first{it.status==GoalStatus.Active}
        for(screen in listOf(Panel.Investments,Panel.PortfolioDetail,Panel.Venture,Panel.VentureDealDetail,Panel.VenturePlatforms,
            Panel.Loans,Panel.LoanDetail,Panel.Inventory,Panel.VehicleDetail,Panel.AccountGroups,Panel.Automations,
            Panel.Budget,Panel.Goals,Panel.GoalDetail,Panel.Trackers,Panel.TrackerDetail,Panel.Bills,Panel.BillDetail,
            Panel.Planned,Panel.Groups,Panel.Trend,Panel.PayeeDirectory,Panel.PayeeDetail,Panel.TagDirectory,Panel.TagDetail)){
            val id=when(screen){
                Panel.GoalDetail->goal.id
                Panel.TrackerDetail->tracker.id
                Panel.TagDetail->book.catalog.tags.first().id
                Panel.PayeeDetail->book.catalog.payees.first().id
                else->null
            }
            ui.runOnIdle{model.update{copy(panel=screen,selectedEntityId=id,selectedBillId=book.activeBills().first().id,
                selectedVehicleId=book.catalog.vehicles.first().id,portfolioId="demo-equity",selectedLoanId=book.catalog.loans.first().id,
                ventureDealId=book.catalog.ventureDeals.first().id)}}
            inspect(screen.name)
            when(screen){
                Panel.AccountGroups->{
                    assertTrue(bounds("ag-create").bottom<=bounds("ag-search").top)
                }
                Panel.VehicleDetail->{
                    assertTrue(bounds("vehicle-override").bottom<=bounds("vehicle-edit").top)
                    ui.onNodeWithText("−Rp6.750.000").performScrollTo().assertIsDisplayed()
                    inspect("vehicle-change")
                }
                Panel.GoalDetail->{press("goal-scenario");press("goal-tab-2")}
                Panel.TrackerDetail->{press("tracker-tab-1");press("tracker-stats");press("tracker-tab-2")}
                Panel.PayeeDetail->press("payee-manage")
                Panel.TagDetail->press("tag-manage")
                Panel.BillDetail->{press("bill-tab-1");press("bill-tab-2")}
                Panel.PortfolioDetail->{press("portfolio-tab-1");press("asset-BBCA");press("asset-chart-prev")}
                Panel.Bills->{
                    press("bill-window")
                    assertTrue(bounds("bill-type-filter").bottom<=bounds("bill-window").top)
                    press("bill-type-filter")
                }
                else->Unit
            }
        }
        for(kind in ReportKind.entries){
            ui.runOnIdle{model.update{copy(panel=Panel.Report,report=kind)}}
            inspect("report-"+kind.name)
            if(kind==ReportKind.InvestmentCalculator){
                press("projection-configure")
                press("projection-step-1")
                press("projection-step-2")
                press("target-solver")
            }
        }
        assertSame(book,model.state.value.ledger)
    }


    private fun openDesignLab():Ledger{
        val book=startExampleBook()
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-search").performTextReplacement("laboratorium desain")
        ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag("lab"))
        ui.onNodeWithTag("lab").assertIsDisplayed().performClick()
        ui.onNodeWithTag("lab-catalog").assertIsDisplayed()
        return book
    }

    private fun labHit(tag:String){
        ui.onNodeWithTag("lab-"+tag).performScrollTo().assertIsDisplayed().performClick()
        ui.waitForIdle()
    }

    @Test fun cp35LabCatalogAndSafeActions(){
        val book=openDesignLab()
        capture("cp35-index")
        labHit("open-Glass")
        capture("cp35-glass")
        labHit("material-1")
        ui.onNodeWithTag("lab-material-1").assertIsSelected()
        labHit("material-2")
        ui.onNodeWithTag("lab-optics-status").assertTextContains("Permukaan solid")
        capture("cp35-solid")
        labHit("back")
        labHit("open-Actions")
        ui.onNodeWithTag("lab-reset").assertIsNotEnabled()
        capture("cp35-actions")
        labHit("save")
        ui.mainClock.advanceTimeBy(1200)
        ui.onNodeWithTag("lab-save").assertIsNotEnabled()
        labHit("reset")
        labHit("delete")
        capture("cp35-confirm")
        androidBack()
        labHit("delete")
        labHit("back")
        labHit("delete")
        labHit("confirm")
        capture("cp35-removed")
        labHit("restore")
        ui.onNodeWithTag("lab-delete").assertExists()
        androidBack()
        labHit("open-Options")
        labHit("daily")
        ui.onNodeWithTag("lab-daily").assertIsOn()
        ui.onNodeWithTag("lab-personal").assertIsOn()
        labHit("switch")
        ui.onNodeWithTag("lab-switch").assertIsOff()
        labHit("row")
        capture("cp35-options")
        androidBack()
        labHit("open-Calibration")
        capture("cp35-calibration")
        androidBack()
        ui.onNodeWithTag("lab-catalog").assertExists()
        androidBack()
        ui.runOnIdle{
            assertEquals(book,ui.activity.model.state.value.ledger)
            assertTrue(ui.activity.model.state.value.panel!=Panel.Lab)
        }
    }

    @Test fun cp35LabPickerAndMotion(){
        val book=openDesignLab()
        labHit("open-Picker")
        labHit("account")
        ui.onNodeWithTag("lab-option-0").assertIsSelected()
        capture("cp35-picker")
        ui.onNodeWithTag("lab-search").performTextReplacement("xyz")
        ui.onNodeWithTag("lab-none").assertIsDisplayed()
        capture("cp35-empty")
        labHit("search-clear")
        labHit("option-2")
        labHit("account")
        ui.onNodeWithTag("lab-option-2").assertIsSelected()
        labHit("cancel")
        labHit("account")
        androidBack()
        labHit("account")
        labHit("back")
        labHit("expand")
        ui.onNodeWithTag("lab-picked").assertTextContains("Tabungan")
        capture("cp35-expanded")
        androidBack()
        ui.onNodeWithTag("lab-picked").assertDoesNotExist()
        androidBack()
        labHit("open-Motion")
        labHit("slow")
        labHit("replay")
        labHit("change")
        labHit("chart-prev")
        ui.onNodeWithTag("lab-chart-label").assertTextContains("Hari 6")
        capture("cp35-chart")
        labHit("chart-next")
        ui.onNodeWithTag("lab-chart-label").assertTextContains("Hari 7")
        androidBack()
        labHit("quiet")
        labHit("open-Motion")
        ui.onNodeWithTag("lab-replay").assertIsNotEnabled()
        ui.onNodeWithTag("lab-slow").assertDoesNotExist()
        labHit("change")
        capture("cp35-reduced")
        ui.runOnIdle{assertEquals(book,ui.activity.model.state.value.ledger)}
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-night-mdpi")
    fun cp35LabLargeTextAndForm(){
        val book=openDesignLab()
        labHit("theme-0")
        labHit("large")
        ui.onNodeWithTag("lab-large").assertIsOn()
        capture("cp35-light")
        labHit("open-Form")
        ui.onNodeWithTag("lab-apply").assertIsNotEnabled()
        ui.onNodeWithTag("lab-amount").performTextReplacement("0")
        ui.onNodeWithTag("lab-amount-error").assertExists()
        ui.onNodeWithTag("lab-apply").assertIsNotEnabled()
        capture("cp35-error")
        labHit("long")
        labHit("apply")
        ui.onNodeWithTag("lab-apply").assertIsNotEnabled()
        labHit("hide")
        ui.onNodeWithTag("lab-amount").assertDoesNotExist()
        capture("cp35-hidden")
        labHit("hide")
        capture("cp35-form")
        labHit("back")
        labHit("open-Options")
        capture("cp35-narrow")
        androidBack()
        ui.onNodeWithTag("lab-theme-0").assertIsSelected()
        androidBack()
        ui.runOnIdle{
            assertTrue(ui.activity.model.state.value.dark==true)
            assertEquals(book,ui.activity.model.state.value.ledger)
        }
    }

    @Test fun cp35LabHonorsPrivacyAndResetsAfterExit(){
        val book=openDesignLab()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(english=true,walletHidden=true)}}
        labHit("theme-0")
        labHit("large")
        labHit("quiet")
        labHit("open-Form")
        ui.onNodeWithTag("lab-hide").assertIsOn().assertIsNotEnabled()
        ui.onNodeWithTag("lab-amount").assertDoesNotExist()
        capture("cp35-private")
        androidBack()
        labHit("open-Motion")
        ui.onNodeWithTag("lab-chart").assertDoesNotExist()
        labHit("change")
        ui.onNodeWithTag("lab-chart").assertDoesNotExist()
        androidBack()
        androidBack()
        ui.onNodeWithTag("lab-catalog").assertDoesNotExist()
        ui.runOnIdle{
            assertTrue(model.state.value.walletHidden)
            assertTrue(model.state.value.english==true)
            assertEquals(book,model.state.value.ledger)
            model.update{copy(panel=Panel.Lab)}
        }
        ui.onNodeWithTag("lab-large").assertIsOff()
        ui.onNodeWithTag("lab-quiet").assertIsOff()
        ui.onNodeWithTag("lab-theme-1").assertIsSelected()
        ui.onNodeWithText("Component examples").assertExists()
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-night-mdpi")
    fun cp35LabNarrowPickerAndConfirmation(){
        val book=openDesignLab()
        labHit("large")
        labHit("open-Actions")
        labHit("delete")
        ui.onNodeWithTag("lab-confirm").performScrollTo().assertIsDisplayed()
        capture("cp35-narrow-confirm")
        androidBack()
        androidBack()
        labHit("open-Picker")
        labHit("account")
        ui.onNodeWithTag("lab-search").performTextReplacement("utama")
        ui.onNodeWithTag("lab-option-2").assertDoesNotExist()
        ui.onNodeWithTag("lab-option-1").performScrollTo().assertIsDisplayed()
        capture("cp35-narrow-picker")
        labHit("option-1")
        labHit("expand")
        ui.onNodeWithTag("lab-picked").assertTextContains("Rekening utama")
        androidBack()
        androidBack()
        labHit("open-Glass")
        labHit("material-2")
        capture("cp35-narrow-glass")
        androidBack()
        labHit("open-Motion")
        labHit("chart-prev")
        capture("cp35-narrow-chart")
        ui.runOnIdle{assertEquals(book,ui.activity.model.state.value.ledger)}
    }

    @Test fun cp35LabTestingToolsAreReachableBelowTheFold(){
        val book=openDesignLab()
        val item=ui.onNodeWithTag("lab-open-Calibration")
        item.performScrollTo()
        ui.waitForIdle()
        val bounds=item.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        with(ui.density){
            assertTrue(bounds.height>=48.dp.toPx() && bounds.width>=48.dp.toPx())
        }
        checkSheetActions("cp35-after-scroll")
        item.performClick()
        ui.onNodeWithTag("lab-back").assertIsDisplayed()
        androidBack()
        ui.runOnIdle{assertEquals(book,ui.activity.model.state.value.ledger)}
    }

    @Test fun cp38WaterWaitsForARealChangeAndStopsAfterIt(){
        animationScale(1f)
        start()
        val current=AddCurrent(1f)
        val selected=androidx.compose.runtime.mutableStateOf(Tab.Dashboard)
        val mounted=androidx.compose.runtime.mutableStateOf(true)
        ui.mainClock.autoAdvance=false
        try{
            ui.runOnIdle{
                ui.activity.setContent{
                    val destination=androidx.compose.runtime.rememberUpdatedState(selected.value)
                    if(mounted.value) androidx.compose.runtime.LaunchedEffect(current){current.settle(destination)}
                }
            }
            fun advance(ms:Long){ui.mainClock.advanceTimeBy(ms);ui.waitForIdle()}
            advance(100)
            advance(560)
            assertEquals(0f,current.turns,.0001f)
            ui.runOnIdle{selected.value=Tab.Journal}
            advance(48)
            advance(250)
            assertTrue(current.turns>0f)
            advance(5200)
            val settled=current.turns
            assertEquals(1f,settled,.001f)
            ui.runOnIdle{mounted.value=false}
            advance(90)
            ui.runOnIdle{mounted.value=true}
            advance(220)
            ui.runOnIdle{selected.value=Tab.Journal}
            advance(360)
            assertEquals(settled,current.turns,.0001f)
        }finally{ui.mainClock.autoAdvance=true}
    }

    @Test fun cp38HeaderControlsShareHeightAndKeepTheSameMonthOnCancel(){
        val book=startExampleBook()
        val model=ui.activity.model
        val names=listOf("period-picker-back","period-picker","period-picker-next","balance-config","directory")
        val targets=names.map{bounds(it)}
        targets.forEach{
            assertTrue(it.width>=48f && it.height>=48f)
            assertEquals(targets.first().center.y,it.center.y,1f)
        }
        targets.zipWithNext().forEach{(l,r)->assertTrue(l.right<=r.left)}
        val index=model.state.value.offset
        capture("cp38-home")
        ui.onNodeWithTag("period-picker-back").performTouchInput{down(center);cancel()}
        ui.waitForIdle()
        assertEquals(index,model.state.value.offset)
        ui.onNodeWithTag("period-picker-back").assertIsEnabled().performClick()
        assertEquals(index+1,model.state.value.offset)
        ui.onNodeWithTag("period-picker").performClick()
        ui.onNodeWithTag("period-"+book.months[index+1].month).assertIsSelected()
        capture("cp38-period")
        androidBack()
        assertEquals(index+1,model.state.value.offset)
        ui.onNodeWithTag("period-picker-next").performClick()
        assertEquals(index,model.state.value.offset)
        ui.onNodeWithTag("Accounts").performClick()
        ui.waitForIdle()
        val switch=bounds("wallet-toggle")
        val sort=bounds("account-sort")
        assertTrue(switch.right<=sort.left && switch.height>=48f && sort.height>=48f)
        assertEquals(switch.center.y,sort.center.y,1f)
        capture("cp38-accounts")
        val mode=model.state.value.walletMode
        ui.onNodeWithTag("wallet-toggle").performClick()
        assertEquals(!mode,model.state.value.walletMode)
        ui.onNodeWithTag("account-sort").performClick()
        ui.onNodeWithTag("account-sort-Name").performClick()
        ui.onNodeWithTag("account-sort").performClick()
        ui.onNodeWithTag("account-sort-Name").assertIsSelected()
        capture("cp38-sort")
        androidBack()
        ui.runOnIdle{assertSame(book,model.state.value.ledger)}
    }

    @Test fun cp38TrackerCancelRestoresBothSetsAndDoneOnlyEditsTheDraft(){
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(panel=Panel.TrackerCreate)}}
        val cat="tracker-rule-category-"+book.orderedCategories().first{!it.protected}.id
        val tag="tracker-tag-"+book.catalog.tags.first().id
        fun hit(name:String)=chooseInsideSheet("tracker-"+name)
        ui.onNodeWithTag("tracker-name").performTextReplacement("Rumah")
        hit("kind-income_target")
        ui.onNodeWithTag("tracker-kind-income_target").assertIsSelected()
        hit("rules")
        ui.onNodeWithTag("tracker-rules").assertIsOn().assertContentDescriptionEquals("Aturan otomatis")
        hit("categories")
        ui.onNodeWithTag("tracker-save").assertDoesNotExist()
        chooseInsideSheet(cat)
        hit("tags")
        chooseInsideSheet(tag)
        ui.onNodeWithTag("tracker-rule-count").assertTextContains("1 kategori · 1 tag")
        ui.onNodeWithTag("tracker-rule-cancel").assertIsDisplayed().performClick()
        ui.onNodeWithTag("tracker-save").assertIsNotEnabled()
        hit("tags")
        ui.onNodeWithTag(tag).assertIsOff()
        hit("categories")
        ui.onNodeWithTag(cat).assertIsOff()
        ui.onNodeWithTag("tracker-rule-search").performTextReplacement("zzz-tidak-ada")
        ui.onNodeWithTag("tracker-rule-empty").assertIsDisplayed()
        capture("cp38-rule-empty")
        hit("rule-search-clear")
        chooseInsideSheet(cat)
        ui.onNodeWithTag("tracker-rule-done").assertIsDisplayed().performClick()
        ui.onNodeWithTag("tracker-save").assertIsEnabled()
        capture("cp38-rule-review")
        hit("tags")
        chooseInsideSheet(tag)
        androidBack()
        hit("categories")
        ui.onNodeWithTag(cat).assertIsOn()
        hit("tags")
        ui.onNodeWithTag(tag).assertIsOn()
        ui.onNodeWithTag("tracker-rule-back").assertIsDisplayed().performClick()
        ui.onNodeWithTag("tracker-name").performScrollTo().assertTextContains("Rumah")
        ui.onNodeWithTag("tracker-kind-income_target").assertIsSelected()
        ui.runOnIdle{assertSame(book,model.state.value.ledger)}
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-night-mdpi")
    fun cp38TrackerNarrowTextLeavesRoomForCancelAndDone(){
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle{
            ui.activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
            model.update{copy(panel=Panel.TrackerCreate)}
        }
        chooseInsideSheet("tracker-rules")
        chooseInsideSheet("tracker-categories")
        val a=bounds("tracker-rule-cancel")
        val b=bounds("tracker-rule-done")
        assertTrue(a.right<=b.left && a.height>=48f && b.height>=48f)
        capture("cp38-rule-large")
        chooseInsideSheet("tracker-rule-category-"+book.orderedCategories().last{!it.protected}.id)
        ui.onNodeWithTag("tracker-rule-count").assertTextContains("1 kategori · 0 tag")
        capture("cp38-rule-last")
        ui.onNodeWithTag("tracker-rule-done").assertIsDisplayed().performClick()
        ui.onNodeWithTag("tracker-save").assertIsDisplayed()
        ui.runOnIdle{assertSame(book,model.state.value.ledger)}
    }

    private fun checkTrackerTargets(large:Boolean){
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle{
            if(large)ui.activity.setContent{
                CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}
            }
            model.update{copy(panel=Panel.TrackerCreate)}
        }
        fun reveal(tag:String){
            val node=ui.onNodeWithTag(tag)
            node.performScrollTo()
            ui.waitForIdle()
            val visible=node.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            with(ui.density){
                assertTrue("$tag clipped after scrolling: $visible",visible.width>=48.dp.toPx() && visible.height>=48.dp.toPx())
            }
        }
        chooseInsideSheet("tracker-rules")
        reveal("tracker-cleanup")
        reveal("tracker-kind-spending")
        chooseInsideSheet("tracker-categories")
        book.orderedCategories().filterNot{it.protected}.forEach{
            reveal("tracker-rule-category-"+it.id)
        }
        chooseInsideSheet("tracker-tags")
        book.catalog.tags.forEach{reveal("tracker-tag-"+it.id)}
        ui.onNodeWithTag("tracker-rule-cancel").assertIsDisplayed().performClick()
        ui.onNodeWithTag("tracker-save").assertIsNotEnabled()
        ui.runOnIdle{assertSame(book,model.state.value.ledger)}
    }

    @Test fun cp38EveryRuleTargetIsReachableAfterScrolling()=checkTrackerTargets(false)

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-night-mdpi")
    fun cp38EveryRuleTargetIsReachableInLargeType()=checkTrackerTargets(true)

    @Test fun cp34InspectAndCancelSecondaryActions(){
        val book=startExampleBook()
        val model=ui.activity.model
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        fun enter(tag:String,text:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performTextReplacement(text)
        fun unchanged()=assertSame(book,model.state.value.ledger)
        ui.runOnIdle{model.update{copy(panel=Panel.Groups)}}
        enter("group-search","Tidak ditemukan")
        ui.onNodeWithText("Tidak ada grup transaksi").assertExists()
        enter("group-search","")
        hit("group-sort")
        capture("cp34-group-order")
        hit("group-sort")
        unchanged()
        ui.runOnIdle{model.update{copy(panel=Panel.Bills)}}
        hit("bill-calendar")
        ui.onNodeWithTag("bill-list").assertIsDisplayed().performClick()
        hit("bill-estimate")
        capture("cp34-bill-estimate")
        hit("bill-estimate")
        enter("bill-search","Tidak ada")
        hit("bill-reset")
        val bill=book.activeBills().first()
        hit("bill-row-"+bill.id)
        hit("bill-tab-2")
        hit("bill-edit")
        enter("bill-name","Internet uji")
        enter("bill-amount","123000")
        hit("bill-category")
        val category=book.orderedCategories().first{!it.protected}
        hit("bill-category-"+category.id)
        hit("bill-category")
        ui.onNodeWithTag("bill-category-"+category.id).assertIsSelected()
        hit("bill-category")
        androidBack()
        ui.onNodeWithTag("page-discard").assertIsDisplayed().performClick()
        unchanged()
        ui.runOnIdle{model.update{copy(panel=Panel.PortfolioDetail,portfolioId="demo-equity")}}
        hit("portfolio-tab-1")
        enter("portfolio-search","bbca")
        ui.onNodeWithTag("asset-ASII").assertDoesNotExist()
        hit("asset-BBCA")
        ui.onNodeWithTag("asset-back").assertIsDisplayed().performClick()
        ui.onNodeWithTag("portfolio-search").assertTextContains("bbca")
        hit("portfolio-tab-0")
        hit("portfolio-edit")
        enter("portfolio-name","Portofolio sementara")
        hit("portfolio-type-Savings")
        ui.onNodeWithTag("portfolio-type-Savings").assertIsSelected()
        enter("portfolio-description","Tidak disimpan")
        hit("portfolio-enabled")
        capture("cp34-portfolio-edit")
        androidBack()
        ui.onNodeWithTag("page-discard").assertIsDisplayed().performClick()
        unchanged()
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.InvestmentCalculator)}}
        hit("projection-configure")
        hit("projection-use-current")
        hit("projection-step-1")
        hit("projection-term-5")
        hit("projection-return-preset")
        ui.onNodeWithTag("projection-return-back").assertIsDisplayed().performClick()
        hit("projection-return-preset")
        hit("projection-preset-djia")
        ui.onNodeWithTag("projection-rate").assertTextContains("7.5")
        ui.onNodeWithTag("projection-term-5").assertIsSelected()
        capture("cp34-projection-choice")
        ui.onNodeWithTag("projection-results").assertIsEnabled().performClick()
        ui.onNodeWithTag("projection-real").assertExists()
        unchanged()
    }

    @Test fun cp34ReadingAndManagementStaySeparate(){
        val book=startExampleBook()
        val model=ui.activity.model
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        fun show(panel:Panel,id:String){
            ui.runOnIdle{model.update{copy(panel=panel,selectedEntityId=id,selectedBillId=if(panel==Panel.BillDetail)id else null)}}
            ui.waitForIdle()
        }
        fun absent(tag:String)=ui.onNodeWithTag(tag).assertDoesNotExist()
        val tracker=book.catalog.trackers.maxBy{book.trackerRows(it).size}
        show(Panel.TrackerDetail,tracker.id)
        absent("tracker-delete")
        capture("cp34-tracker")
        hit("tracker-tab-1")
        capture("cp34-analysis")
        hit("tracker-tab-2")
        ui.onNodeWithTag("tracker-delete").assertExists()
        capture("cp34-tracker-manage")
        show(Panel.GoalDetail,book.catalog.goals.first{it.status==GoalStatus.Active}.id)
        absent("goal-delete")
        capture("cp34-goal")
        hit("goal-scenario")
        capture("cp34-simulation")
        hit("goal-tab-2")
        ui.onNodeWithTag("goal-delete").assertExists()
        capture("cp34-goal-manage")
        show(Panel.BillDetail,book.activeBills().maxBy{it.periods.size}.id)
        absent("bill-delete")
        hit("bill-tab-1")
        capture("cp34-bill-history")
        hit("bill-tab-2")
        ui.onNodeWithTag("bill-delete").assertExists()
        capture("cp34-bill-manage")
        show(Panel.TagDetail,book.catalog.tags.maxBy{tag->book.entries.count{tag.id in it.tagIds}}.id)
        absent("delete-tag")
        capture("cp34-tag")
        hit("tag-manage")
        capture("cp34-tag-manage")
        val payee=book.catalog.payees.maxBy{p->book.entries.count{it.payeeId==p.id}}
        show(Panel.PayeeDetail,payee.id)
        absent("delete-payee")
        capture("cp34-payee")
        hit("payee-manage")
        ui.onNodeWithTag("delete-payee").assertExists()
        capture("cp34-payee-manage")
        hit("payee-entries")
        hit("payee-journal")
        assertEquals(Tab.Journal,model.state.value.tab)
        assertEquals(payee.id,model.state.value.filters.payeeId)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp33GoalAndScheduleFiltersOnlyChangeWhatIsShown(){
        val book=startExampleBook()
        val model=ui.activity.model
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(panel=Panel.Goals)}}
        hit("goal-status")
        hit("goal-order")
        hit("goal-status-1")
        ui.onNodeWithTag("goal-status-1").assertIsSelected()
        capture("cp33-goal-filter")
        hit("goal-status")
        hit("goal-archived")
        ui.onNodeWithTag("goal-archived").assertIsSelected()
        hit("goal-current")
        ui.onNodeWithTag("goal-current").assertIsSelected()
        ui.runOnIdle{model.update{copy(panel=Panel.Bills)}}
        hit("bill-type-filter")
        hit("bill-filter-done")
        hit("bill-window")
        hit("bill-next-30")
        capture("cp33-bill-window")
        hit("bill-any")
        hit("bill-window-done")
        hit("bill-row-"+book.activeBills().first().id)
        assertEquals(Panel.BillDetail,model.state.value.panel)
        capture("cp33-bill-detail")
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp33ReviewInstallmentsAndPaymentWithoutPosting(){
        val book=startExampleBook()
        val model=ui.activity.model
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(panel=Panel.Loans)}}
        hit("loan-calendar")
        val first="instalment-"+book.loanCalendar().months.keys.first()
        hit(first)
        capture("cp33-instalment")
        ui.onNodeWithTag("instalment-back").assertIsDisplayed().performClick()
        hit("loan-row-demo-loan")
        hit("loan-pay")
        hit("loan-fill")
        capture("cp33-loan-fill")
        androidBack()
        ui.onNodeWithTag("page-discard").assertIsDisplayed().performClick()
        assertEquals(Panel.LoanDetail,model.state.value.panel)
        hit("loan-payment-"+book.loanPayments("demo-loan").single().id)
        hit("loan-payment-edit")
        capture("cp33-edit-payment")
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp33SavedInvestmentRecordsAndQuarterlyReports(){
        val book=startExampleBook()
        val model=ui.activity.model
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(panel=Panel.Investments)}}
        hit("portfolio-demo-equity")
        hit("portfolio-income")
        capture("cp33-earnings")
        hit("portfolio-income")
        hit("portfolio-tab-2")
        hit("portfolio-event-fee")
        ui.onNodeWithTag("portfolio-event-back").assertIsDisplayed().performClick()
        hit("portfolio-event-fee")
        hit("portfolio-event-edit-fee")
        capture("cp33-edit-fee")
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.Contributions)}}
        hit("capital-quarterly")
        ui.onNodeWithTag("capital-quarterly").assertIsSelected()
        capture("cp33-quarterly")
        hit("capital-monthly")
        ui.onNodeWithTag("capital-monthly").assertIsSelected()
        ui.runOnIdle{model.update{copy(panel=Panel.Venture)}}
        hit("venture-exits")
        hit("venture-date-demo-coffee")
        hit("venture-add-event")
        hit("venture-event-kind")
        hit("venture-kind-NavUpdate")
        hit("venture-event-date")
        hit("venture-event-date-"+book.asOf)
        capture("cp33-valuation")
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp33ExampleInvestmentActionsKeepTheirOrigin(){
        val book=startExampleBook()
        val model=ui.activity.model
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle{model.update{copy(panel=Panel.Investments)}}
        hit("portfolio-demo-equity")
        hit("portfolio-tab-1")
        ui.onNodeWithTag("asset-BBCA").assertExists()
        capture("cp33-holdings")
        hit("asset-BBCA")
        ui.onNodeWithTag("portfolio-mark-BBCA").assertExists()
        capture("cp34-stock")
        hit("asset-chart-prev")
        capture("cp34-price")
        hit("asset-chart-next")
        androidBack()
        ui.onNodeWithTag("portfolio-tab-1").assertIsSelected()
        hit("portfolio-tab-2")
        hit("portfolio-event-fee")
        ui.onNodeWithTag("portfolio-event-delete-fee").assertExists()
        capture("cp33-fee")
        androidBack()
        ui.onNodeWithTag("portfolio-tab-2").assertIsSelected()
        hit("portfolio-add-event")
        hit("portfolio-event-kind")
        hit("portfolio-kind-Buy")
        hit("portfolio-event-date")
        hit("portfolio-event-date-"+book.asOf.minusDays(1))
        ui.onNodeWithTag("portfolio-event-date-"+book.asOf).assertDoesNotExist()
        capture("cp33-buy")
        ui.runOnIdle{model.update{copy(panel=Panel.Venture)}}
        hit("venture-demo-coffee")
        hit("venture-event-yield")
        capture("cp33-yield")
        androidBack()
        ui.onNodeWithTag("venture-event-yield").assertExists()
        ui.runOnIdle{model.update{copy(panel=Panel.CsvHistory)}}
        hit("csv-batch-demo-meals")
        capture("cp33-import")
        hit("csv-batch-delete")
        capture("cp33-import-cancel")
        androidBack()
        assertEquals(Panel.CsvBatchDetail,model.state.value.panel)
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-night-mdpi")
    fun cp33SmallScreenCalculatorAndHoldings(){
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle{
            model.update{copy(panel=Panel.PortfolioDetail,portfolioId="demo-equity")}
            ui.activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
        }
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        hit("portfolio-tab-1")
        hit("asset-BBCA")
        ui.onNodeWithTag("holding-symbol-BBCA").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("holding-units-BBCA").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("holding-symbol-BBCA").bottom<=bounds("holding-units-BBCA").top)
        ui.onNodeWithTag("portfolio-mark-BBCA").performScrollTo().assertIsDisplayed()
        capture("cp33-holdings-320")
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.Fire)}}
        ui.onNodeWithTag("milestone-value-0").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("milestone-percent-0").bottom<=bounds("milestone-value-0").top)
        capture("cp33-milestones-320")
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.InvestmentCalculator)}}
        capture("cp33-calculator-320")
        hit("projection-configure")
        capture("cp33-settings-320")
        hit("projection-step-1")
        capture("cp34-rates-320")
        hit("projection-return-preset")
        capture("cp33-preset-320")
        androidBack()
        ui.onNodeWithTag("projection-results").assertIsDisplayed().performClick()
        ui.onNodeWithTag("projection-configure").assertExists()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp33ExamplesReachAssetsReportsAndPlanning(){
        val book=startExampleBook()
        val model=ui.activity.model
        ui.onNodeWithText("Rp99.538.000").assertExists()
        capture("cp33-dashboard")
        for(panel in listOf(Panel.Investments,Panel.PortfolioDetail,Panel.Venture,Panel.VentureDealDetail,Panel.VenturePlatforms,
            Panel.Loans,Panel.LoanDetail,Panel.Inventory,Panel.VehicleDetail,Panel.AccountGroups,Panel.Automations,
            Panel.Budget,Panel.Goals,Panel.Trackers,Panel.Bills,Panel.Planned,Panel.Groups,Panel.Trend)){
            ui.runOnIdle{model.update{copy(panel=panel,selectedVehicleId=book.catalog.vehicles.first().id,
                portfolioId=book.catalog.portfolios.first().id,selectedLoanId=book.catalog.loans.first().id,
                ventureDealId=book.catalog.ventureDeals.first().id)}}
            ui.onNodeWithTag("sheet").assertIsDisplayed()
            capture("cp33-"+panel.name)
        }
        for(report in ReportKind.entries){
            ui.runOnIdle{model.update{copy(panel=Panel.Report,report=report)}}
            ui.onNodeWithTag("sheet").assertIsDisplayed()
            capture("cp33-report-"+report.name)
        }
        assertSame(book,model.state.value.ledger)
    }

    private fun start() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.let{it.firstRun || it.failed} }
        assertTrue("Host book discovery failed before sample selection",ui.activity.model.state.value.firstRun)
        ui.runOnIdle { ui.activity.model.exploreSample(includeExamples=false) }
        ui.waitUntil(20_000) { ui.activity.model.state.value.ledger != null }
        ui.runOnIdle { ui.activity.model.update { copy(english = true) } }
        ui.onNodeWithTag("balance").assertIsDisplayed()
        ui.onNodeWithText("Rp101,288,000").assertExists()
    }

    // Examine sibling click targets in every settled sheet capture. Use clipped
    // bounds so a scrolled-off field is not counted. Exclude parent/child
    // actions, the backdrop, and in-flight samples deliberately held mid-frame.
    private fun checkSheetActions(name: String) {
        val actions = ui.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag("sheet")))
            .fetchSemanticsNodes().filterNot { it.boundsInRoot.isEmpty }
        auditFile?.let { audit ->
            val rows=actions.joinToString("") { action ->
                val bounds=action.boundsInRoot
                listOf(scenarioName.methodName,name,action.id,action.parent?.id,action.config.getOrNull(SemanticsProperties.TestTag),
                    action.config.getOrNull(SemanticsProperties.Role),bounds.left,bounds.top,bounds.right,bounds.bottom)
                    .joinToString("\t",postfix="\n")
            }
            File(audit.parentFile,"geometry.tsv").appendText(rows)
        }
        for ((index, first) in actions.withIndex()) for (j in 0 until index) {
            val second = actions[j]
            if (first.parent?.id != second.parent?.id) continue
            val a = first.boundsInRoot
            val b = second.boundsInRoot
            val overlap = a.intersect(b)
            if (overlap.width > 1f && overlap.height > 1f) {
                val tag = SemanticsProperties.TestTag
                fail("$name overlapping actions: ${first.config.getOrNull(tag)} $a and ${second.config.getOrNull(tag)} $b")
            }
        }
    }

    // Run-length encode only byte-identical samples from the same sequence.
    // The filename retains the inclusive interval. No sample or assertion is skipped.
    private var previousFrame:File?=null
    private var previousTime=-1
    private fun retainFrame(file:File) {
        val prefix=file.nameWithoutExtension.substringBeforeLast("-")
        val ms=file.nameWithoutExtension.substringAfterLast("-").toIntOrNull() ?: return
        val previous=previousFrame
        if(previous!=null && previous.name.startsWith("$prefix-") && ms==previousTime+32 &&
            previous.length()==file.length() && previous.readBytes().contentEquals(file.readBytes())) {
            val name=previous.nameWithoutExtension.substringBefore("-hold-")+"-hold-"+ms.toString().padStart(3,'0')+".png"
            val range=File(file.parentFile,name)
            check(previous.renameTo(range))
            check(file.delete())
            previousFrame=range
        } else previousFrame=file
        previousTime=ms
    }

    // Software capture of the actual activity content. Not physical pixels or an optical shader test.
    private fun capture(name: String, dialog: Boolean = false) {
        ui.waitForIdle()
        if (ui.mainClock.autoAdvance && ui.activity.model.state.value.panel != null) checkSheetActions(name)
        val bitmap = ui.runOnIdle {
            val root = ui.activity.window.decorView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        val colors = mutableSetOf<Int>()
        for (y in 0 until bitmap.height step 4) for (x in 0 until bitmap.width step 4) colors.add(bitmap.getPixel(x, y))
        assertTrue("Empty render: $name", colors.size >= 16)
        if(name in setOf("proof-expired-id-390","proof-revoked-id-390","proof-signedout-id-390","proof-stale-id-390")){
            // Check real pixels over the dashboard, not just node visibility.
            // This privacy mask uses the canonical current canvas, asserted independently in ThemeContrastTest.
            val canvas=Style(true,false).canvas.toArgb()
            for(y in 18 until 160 step 3)for(x in 18 until bitmap.width-18 step 3)
                assertEquals("Backdrop leaked at $x,$y for $name",canvas,bitmap.getPixel(x,y))
        }
        val target = File(requireNotNull(System.getProperty("lajur.previews")), "$name.png")
        target.parentFile?.mkdirs()
        bitmap.writeCapture(target)
        if (auditFile != null) {
            val scene = ui.activity.model.state.value
            idlePanelView(scene, target)
            trace("render", name, scene)
        }
        if(name.startsWith("motion-")) retainFrame(target)
        bitmap.recycle()
    }

    @Test fun postedTransactionCannotBecomePlanAndCalendarExplainsInvalidClock(){
        start()
        val ledger=ui.activity.model.state.value.ledger!!
        val entry=ledger.entries.first{it.isCashFlow&&!it.category.protected&&ledger.canDuplicateReceipt(it)}
        val draft=ledger.edit(entry).copy(date=ledger.asOf,time=ledger.asOfTime)
        assertFalse(ledger.canToggleDraftPlan(draft))
        val invalid=draft.copy(date=ledger.asOf.plusDays(1),isPlanned=true)
        assertEquals(DraftDateIssue.PostedPlan,ledger.draftDateIssue(invalid))
        assertFalse(ledger.accepts(invalid))
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Editor,draft=draft,original=draft,receipt=entry)}}
        ui.onNodeWithTag("planned-toggle").assertDoesNotExist()
        ui.onNodeWithTag("entry-date").performScrollTo().performClick()
        if(ledger.asOf.month==ledger.asOf.plusDays(1).month)
            ui.onNodeWithTag("date-${ledger.asOf.plusDays(1)}").assertIsNotEnabled()
        ui.onNodeWithTag("transaction-clock").performScrollTo().performTextReplacement("99:99")
        ui.onNodeWithTag("calendar-date-error").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("date-apply").assertIsDisplayed().assertIsNotEnabled()
        capture("calendar-invalid-clock-id-390")
        ui.onNodeWithTag("transaction-clock").performScrollTo().performTextReplacement(
            ledger.asOfTime.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")))
        ui.onNodeWithTag("date-apply").assertIsDisplayed().assertIsEnabled().performClick()
        assertFalse(ui.activity.model.state.value.draft!!.isPlanned)
        assertEquals(ledger,ui.activity.model.state.value.ledger)
    }

    @Test fun explicitPlanPostingClampsClockAndRespectsAccountOpeningDate(){
        start()
        val ledger=ui.activity.model.state.value.ledger!!
        val plan=ledger.begin().copy(digits="12000",isPlanned=true,date=ledger.asOf.plusDays(1),time=java.time.LocalTime.of(23,59))
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Editor,draft=plan,original=plan)}}
        ui.onNodeWithTag("more-options").performScrollTo().performClick()
        ui.onNodeWithTag("planned-toggle").performScrollTo().performClick()
        val posted=ui.activity.model.state.value.draft!!
        assertEquals(ledger.asOf,posted.date)
        assertEquals(ledger.asOfTime,posted.time)
        assertFalse(posted.isPlanned)
        ui.onNodeWithTag("save").assertIsEnabled()
        assertEquals(ledger,ui.activity.model.state.value.ledger)

        val laterAccount=Account("opening-date-test","Rekening uji","#456789","RU",0,ledger.asOf.minusDays(2))
        val isolated=ledger.copy(accounts=ledger.accounts+laterAccount)
        val current=isolated.begin(laterAccount).copy(digits="1000")
        assertEquals(laterAccount.openingDate,isolated.draftDateBounds(current).first)
        assertNull(isolated.selectDraftDate(current,ledger.asOf.minusDays(3),ledger.asOfTime))
        assertFalse(isolated.accepts(current.copy(date=ledger.asOf.minusDays(3))))
        val future=isolated.selectDraftDate(current,ledger.asOf.plusDays(2),ledger.asOfTime)!!
        assertTrue(future.isPlanned)
        assertTrue(isolated.accepts(future))
        val savedPlan=isolated.simulate(future)
        val edit=savedPlan.edit(savedPlan.planned.single{it.id==future.key})
        assertNull(savedPlan.selectDraftDate(edit,ledger.asOf,ledger.asOfTime))
        assertTrue(savedPlan.canToggleDraftPlan(edit))
        assertTrue(savedPlan.accepts(savedPlan.setDraftPlan(edit,false)))
    }

    @Test fun duplicateReceiptAndUnsavedEditsCreateNewDatedDraftOnlyAfterConfirmation(){
        start()
        val ledger=ui.activity.model.state.value.ledger!!
        val row=ledger.entries.first{it.isCashFlow&&it.date<ledger.asOf&&ledger.canDuplicateReceipt(it)}
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Receipt,receipt=row)}}
        ui.onNodeWithTag("receipt-duplicate").performScrollTo().performClick()
        ui.onNodeWithTag("duplicate-confirm").assertIsDisplayed()
        capture("duplicate-confirm-id-390")
        ui.onNodeWithTag("close").performClick()
        assertEquals(Panel.Receipt,ui.activity.model.state.value.panel)
        assertNull(ui.activity.model.state.value.draft)
        ui.onNodeWithTag("receipt-edit").performScrollTo().performClick()
        ui.onNodeWithTag("note").performScrollTo().performTextReplacement("Salinan revisi")
        val source=ui.activity.model.state.value.draft!!
        ui.onNodeWithTag("editor-duplicate").performScrollTo().performClick()
        ui.onNodeWithTag("duplicate-confirm").performClick()
        val result=ui.activity.model.state.value.draft!!
        assertNotEquals(source.key,result.key)
        assertNull(result.editingId)
        assertEquals(ledger.asOf,result.date)
        assertEquals(ledger.asOfTime,result.time)
        assertEquals("Salinan revisi",result.note)
        assertEquals(source.digits,result.digits)
        assertEquals(row.account,result.from)
        assertEquals(ledger,ui.activity.model.state.value.ledger)
        capture("duplicate-new-draft-id-390")
    }

    @Test fun optionalDraftClearConfirmsAndInvalidLinkIsVisibleBeforeSave(){
        start()
        val ledger=ui.activity.model.state.value.ledger!!
        val tag=ledger.catalog.tags.first().id
        val draft=ledger.begin().copy(digits="25000",reference="REFERENCE",url="file:///private",
            tagIds=setOf(tag),autoCategoryTags=setOf(tag),autoPayeeTags=setOf(tag))
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Editor,draft=draft,original=draft)}}
        ui.onNodeWithTag("url-error").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("save").assertIsNotEnabled()
        capture("editor-invalid-link-id-390")
        ui.onNodeWithTag("optional-clear-url").performScrollTo().performClick()
        ui.onNodeWithTag("optional-remove-confirm").assertIsDisplayed()
        capture("editor-optional-remove-id-390")
        ui.onNodeWithTag("close").performClick()
        assertEquals(draft,ui.activity.model.state.value.draft)
        ui.onNodeWithTag("optional-clear-url").performScrollTo().performClick()
        ui.onNodeWithTag("optional-remove-confirm").performClick()
        assertNull(ui.activity.model.state.value.draft!!.url)
        ui.onNodeWithTag("save").assertIsEnabled()
        ui.onNodeWithTag("optional-clear-tags").performScrollTo().performClick()
        ui.onNodeWithTag("optional-remove-confirm").performClick()
        val cleared=ui.activity.model.state.value.draft!!
        assertTrue(cleared.tagIds.isEmpty())
        assertTrue(cleared.autoCategoryTags.isEmpty())
        assertTrue(cleared.autoPayeeTags.isEmpty())
        assertEquals("REFERENCE",cleared.reference)
        ui.onNodeWithTag("optional-clear-reference").performScrollTo().performClick()
        ui.onNodeWithTag("optional-remove-confirm").performClick()
        assertNull(ui.activity.model.state.value.draft!!.reference)
        assertEquals(ledger,ui.activity.model.state.value.ledger)
    }

    @Test fun duplicateTransferPairAndPlannedDraftRetainDirectionAndFutureFlag(){
        start()
        val ledger=ui.activity.model.state.value.ledger!!
        val positive=ledger.entries.first{it.transfer!=null&&it.signed>0&&ledger.canDuplicateReceipt(it)}
        val original=ledger.edit(positive)
        val copy=ledger.duplicateDraft(original)
        assertEquals(Kind.Transfer,copy.kind)
        assertEquals(original.from,copy.from)
        assertEquals(original.to,copy.to)
        assertNull(copy.editingId)
        assertNotEquals(original.key,copy.key)
        val planned=ledger.begin().copy(digits="100",isPlanned=true,date=ledger.asOf.plusMonths(3))
        val copiedPlan=ledger.duplicateDraft(planned)
        assertTrue(copiedPlan.isPlanned)
        assertEquals(ledger.asOf.plusDays(1),copiedPlan.date)
        assertTrue(ledger.accepts(copiedPlan))
    }

    @Test fun transactionTemplateLifecycleLeavesLedgerUntouchedUntilActualSave(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle { ui.activity.model.update{copy(english=false)} }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("template-open").performClick()
        ui.onNodeWithTag("template-save-current").assertIsDisplayed().assertIsNotEnabled()
        capture("template-empty-id-390")
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("amount").performTextInput("42000")
        ui.onNodeWithTag("note").performScrollTo().performTextInput("Kopi")
        ui.onNodeWithTag("template-open").assertIsDisplayed().performClick()
        ui.onNodeWithTag("template-save-current").assertIsDisplayed().performClick()
        ui.onNodeWithTag("template-name").performTextReplacement("Kopi rutin")
        ui.onNodeWithTag("template-save").assertIsDisplayed().assertIsEnabled()
        capture("template-editor-id-390")
        ui.onNodeWithTag("template-save").performClick()
        val saved=ui.activity.model.state.value.templates.single()
        assertEquals("Kopi rutin",saved.name)
        assertEquals(42000L,saved.amount)
        assertEquals(original,ui.activity.model.state.value.ledger)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("template-detach").performScrollTo().performClick()
        assertNull(ui.activity.model.state.value.appliedTemplateId)
        assertEquals("42000",ui.activity.model.state.value.draft!!.digits)
        // Applying replaces draft fields but does not create or modify a journal row.
        ui.onNodeWithTag("amount").performTextReplacement("999")
        ui.onNodeWithTag("template-open").assertIsDisplayed().performClick()
        ui.onNodeWithTag("template-detail-${saved.id}").performScrollTo().performClick()
        capture("template-preview-id-390")
        ui.onNodeWithTag("template-use-${saved.id}").performScrollTo().performClick()
        assertEquals(saved.id,ui.activity.model.state.value.appliedTemplateId)
        assertEquals("42000",ui.activity.model.state.value.draft!!.digits)
        assertEquals(original,ui.activity.model.state.value.ledger)
        ui.onNodeWithTag("template-open").assertIsDisplayed().performClick()
        ui.onNodeWithTag("template-edit-${saved.id}").performScrollTo().performClick()
        val alternate = original.manualAccounts().first { it.id != saved.accountId }
        ui.onNodeWithTag("template-field-account").performScrollTo().performClick()
        ui.onNodeWithTag("template-option-" + alternate.id).performScrollTo().performClick()
        assertEquals(alternate.id, ui.activity.model.state.value.templateEdit?.value?.accountId)
        assertEquals(saved, ui.activity.model.state.value.templates.single())
        ui.onNodeWithTag("template-field-tags").performScrollTo().performClick()
        val tagId=ui.activity.model.state.value.ledger!!.catalog.tags.first().id
        val option=ui.onNodeWithTag("template-option-"+tagId)
        val wasSelected=tagId in ui.activity.model.state.value.templateEdit!!.value.tagIds
        option.performScrollTo().performClick()
        if(wasSelected)option.assertIsOff() else option.assertIsOn()
        capture("cp31-template-tags")
        ui.onNodeWithTag("template-tags-done").assertIsDisplayed().performClick()
        assertEquals(!wasSelected,tagId in ui.activity.model.state.value.templateEdit!!.value.tagIds)
        assertEquals(saved,ui.activity.model.state.value.templates.single())
        ui.onNodeWithTag("template-name").performScrollTo().performTextReplacement("Kopi pagi")
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("template-discard-confirm").assertIsDisplayed()
        capture("template-discard-id-390")
        ui.onNodeWithTag("template-discard-confirm").performClick()
        assertEquals("Kopi rutin",ui.activity.model.state.value.templates.single().name)
        assertEquals(saved, ui.activity.model.state.value.templates.single())
        ui.onNodeWithTag("template-edit-${saved.id}").performScrollTo().performClick()
        ui.onNodeWithTag("template-delete").performScrollTo().performClick()
        capture("template-delete-id-390")
        ui.onNodeWithTag("template-delete-confirm").performClick()
        assertTrue(ui.activity.model.state.value.templates.isEmpty())
        assertNull(ui.activity.model.state.value.appliedTemplateId)
        assertEquals("42000",ui.activity.model.state.value.draft!!.digits)
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun templateApplyRequiresConfirmationBeforeDroppingSplitsAndPreservesPlan(){
        start()
        val ledger=ui.activity.model.state.value.ledger!!
        val cat=ledger.categories.first{it!=ledger.defaultCategory&&!it.protected}
        val draft=ledger.begin().copy(digits="100000",note="Original",isPlanned=true,date=ledger.asOf.plusDays(2),
            splits=listOf(SplitDraft(category=cat,digits="30000")),reference="old",url="https://example.invalid")
        val template=draft.toTemplate(ledger).copy(id="template-guard",name="Sample",amountDigits="25000",note="Template")
        ui.runOnIdle {
            ui.activity.model.update{copy(english=false,panel=Panel.Templates,draft=draft,original=draft,templates=listOf(template))}
        }
        ui.onNodeWithTag("template-detail-template-guard").performScrollTo().performClick()
        ui.onNodeWithTag("template-use-template-guard").performScrollTo().performClick()
        ui.onNodeWithTag("template-apply-confirm").assertIsDisplayed()
        capture("template-apply-confirm-id-390")
        assertEquals(draft,ui.activity.model.state.value.draft)
        ui.onNodeWithTag("template-apply-confirm").performClick()
        val next=ui.activity.model.state.value.draft!!
        assertEquals(draft.key,next.key)
        assertEquals(draft.date,next.date)
        assertTrue(next.isPlanned)
        assertTrue(next.splits.isEmpty())
        assertNull(next.reference)
        assertNull(next.url)
        assertEquals("25000",next.digits)
        assertEquals(ledger,ui.activity.model.state.value.ledger)
        assertTrue(ledger.accepts(next))
    }

    @Test fun templateContractRejectsStaleReferencesDuplicateNamesAndUnpinnedAmounts(){
        start()
        val ledger=ui.activity.model.state.value.ledger!!
        val d=ledger.begin().copy(digits="20000",note="Sample")
        val t=d.toTemplate(ledger).copy(name="Pagi")
        assertNull(t.issue(ledger,emptyList()))
        assertEquals(TemplateIssue.Duplicate,t.copy(id="other",name=" pagi ").issue(ledger,listOf(t)))
        assertEquals(TemplateIssue.Reference,t.copy(accountId="missing").issue(ledger,listOf(t)))
        assertEquals(TemplateIssue.Reference,t.copy(categoryId="missing").issue(ledger,listOf(t)))
        assertEquals(TemplateIssue.Reference,t.copy(payeeId="missing").issue(ledger,listOf(t)))
        assertEquals(TemplateIssue.Reference,t.copy(tagIds=setOf("missing")).issue(ledger,listOf(t)))
        assertEquals(TemplateIssue.Amount,t.copy(accountId=null).issue(ledger,listOf(t)))
        assertEquals(TemplateIssue.Amount,t.copy(amountDigits="abc").issue(ledger,listOf(t)))
        val flexible=t.copy(accountId=null,amountDigits=null)
        val current=d.copy(categoryUserTouched=true)
        val applied=flexible.applyTo(current,ledger)
        assertEquals(current.from,applied.from)
        assertEquals("",applied.digits)
        assertFalse(ledger.accepts(applied))
        val stale=Session(ledger=ledger,panel=Panel.Templates,draft=d,original=d,templates=listOf(t.copy(accountId="missing")))
        assertEquals(stale,stale.chooseTemplate(t.id))
        val kindSwitch=d.copy(kind=Kind.Transfer)
        assertFalse(kindSwitch.templateVisible())
        assertFalse(d.copy(editingId="existing").templateVisible())
    }

    @Test fun sampleBankConnectionRenameExpireDisconnectPreservesLedger(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false).openFeature(FeatureRoute.Connected)}}
        ui.onNodeWithTag("bank-open-sample-bank").performScrollTo().performClick()
        capture("bank-connection-detail-id-390")
        ui.onNodeWithTag("bank-rename").performScrollTo().performClick()
        ui.onNodeWithTag("bank-name").performTextClearance()
        ui.onNodeWithTag("bank-name").performTextInput("Rekening contoh")
        ui.onNodeWithTag("bank-save-name").performScrollTo().performClick()
        assertEquals("Rekening contoh",ui.activity.model.state.value.bankConnection!!.name)
        ui.onNodeWithTag("bank-consent-scenario").performScrollTo().performClick()
        ui.onNodeWithText("Izin akses contoh berakhir").assertExists()
        assertEquals(id.lajur.mobile.BankConnectionState.ConsentExpired,
            ui.activity.model.state.value.bankConnection!!.stateAt(original.sampleServiceTime()))
        ui.onNodeWithTag("bank-sync").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithTag("bank-disconnect").performScrollTo().performClick()
        capture("bank-disconnect-confirm-id-390")
        ui.onNodeWithTag("bank-disconnect-confirm").performScrollTo().performClick()
        assertTrue(ui.activity.model.state.value.bankConnection!!.disconnected)
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun betaShowsFreeStatusBlocksDocumentLaunchAndKeepsCsvAndManualTools() {
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        fun visit(path: String) {
            ui.runOnIdle { model.update { copy(english = false, previewBeta = true, panel = null).openInternalPath(path) } }
            ui.waitForIdle()
        }
        visit("/settings/plan-billing")
        ui.onNodeWithTag("beta-limit").assertIsDisplayed()
        capture("beta-free-id-390")
        ui.onNodeWithTag("beta-back").performScrollTo().performClick()
        ui.runOnIdle { assertNull(model.state.value.panel) }
        visit("/settings/data-management/import/ofx")
        ui.onNodeWithTag("beta-limit").assertIsDisplayed()
        ui.onNodeWithTag("csv-pick").assertDoesNotExist()
        ui.runOnIdle { assertFalse(model.prepareImport(Panel.CsvImport)) }
        visit("/settings/data-management/import")
        ui.onNodeWithTag("import-csv").assertExists()
        ui.onNodeWithTag("import-history").assertExists()
        for (tag in listOf("import-ynab", "import-wallet", "import-ofx", "import-money", "import-statement"))
            ui.onNodeWithTag(tag).assertDoesNotExist()
        visit("/transactions/optimizations")
        ui.onNodeWithTag("opt-ai-cat").assertDoesNotExist()
        for (tag in listOf("opt-auto", "opt-transfers", "opt-reconcile")) ui.onNodeWithTag(tag).assertExists()
        assertSame(book, model.state.value.ledger)
    }

    @Test fun billingScenarioDoesNotAuthorizeCheckoutOrChangeEntitlements(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Billing)}}
        capture("billing-unverified-id-390")
        ui.onNodeWithTag("billing-manage").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithTag("billing-scenario").performScrollTo().performClick()
        ui.onNodeWithTag("billing-scenario-PastDue").performScrollTo().performClick()
        ui.onNodeWithTag("billing-status").assertTextEquals("Pembayaran tertunda")
        capture("billing-past-due-id-390")
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun adminPreviewNeverGrantsAuthorityOrSends(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Administration)}}
        capture("admin-unverified-id-390")
        ui.onNodeWithTag("admin-sample").performScrollTo().performClick()
        ui.onNodeWithTag("admin-price-sync").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithTag("admin-notifications").performScrollTo().performClick()
        ui.onNodeWithTag("admin-review").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithTag("admin-title").performScrollTo().performTextInput("Notifikasi contoh")
        ui.onNodeWithTag("admin-recipients").performScrollTo().performTextInput("sample@example.invalid")
        ui.onNodeWithTag("admin-review").performScrollTo().performClick()
        ui.onNodeWithTag("admin-send").performScrollTo().assertIsNotEnabled()
        capture("admin-broadcast-preview-id-390")
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun savingWhatIfAndNearestDeadlineDoNotMutateThePlan(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val need=book.savingPlan().items.first()
        ui.runOnIdle{model.update{copy(panel=Panel.Goals,english=false,dark=false)}}
        ui.onNodeWithTag("saving-capacity").performScrollTo().performClick()
        ui.onNodeWithTag("saving-plan").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("saving-item-"+need.goal.id).performScrollTo().performClick()
        ui.onNodeWithTag("goal-scenario").performScrollTo().performClick()
        ui.onNodeWithTag("scenario-amount").performScrollTo().performTextReplacement("1")
        ui.onNodeWithTag("scenario-result").performScrollTo().assertTextContains("Lebih dari 100 tahun")
        ui.onNodeWithTag("scenario-use").performScrollTo().performClick()
        val months=monthsToSave(need.remaining,need.monthly)!!
        ui.onNodeWithTag("scenario-result").performScrollTo().assertTextContains("· "+months+" bulan",substring=true)
        assertSame(book,model.state.value.ledger)
        ui.runOnIdle{model.update{back()}}
        assertEquals(Panel.Goals,model.state.value.panel)
    }

    @Test fun trackerBreakdownOpensOnlyMatchingTransactions(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val t=book.catalog.trackers.first{book.trackerStats(it).categories.isNotEmpty()}
        val category=book.trackerStats(t).categories.first().first
        ui.runOnIdle{model.update{openInternalPath("/planned/trackers/"+t.id)}}
        ui.onNodeWithTag("tracker-tab-1").performScrollTo().performClick()
        ui.onNodeWithTag("tracker-stats").performScrollTo().performClick()
        ui.onNodeWithTag("tracker-pace").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("tracker-category-"+category.id).performScrollTo().assertHasClickAction().performClick()
        ui.waitForIdle()
        assertEquals(Tab.Journal,model.state.value.tab)
        assertEquals(JournalSource.Tracker(t.id),model.state.value.filters.source)
        assertEquals(category.id,model.state.value.filters.categoryId)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun switchBillProjectionAccountTermAndIncomeWithoutPosting(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(panel=Panel.Bills,english=false)}}
        for(tag in listOf("bill-calendar","bill-simulation","simulate-"+book.manualAccounts().last().id,
            "horizon-90","simulate-income","simulated-changes")){
            ui.onNodeWithTag(tag).performScrollTo().performClick()
        }
        ui.onNodeWithTag("horizon-90").assertIsSelected()
        ui.onNodeWithTag("horizon-30").assertIsNotSelected()
        ui.onNodeWithTag("simulate-income").assertIsOff()
        ui.onNodeWithText("Sertakan pemasukan").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Saldo akhir · "+book.asOf.plusDays(89)).performScrollTo().assertIsDisplayed()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun filterPlansAndPreviewBillsWithoutRecordingThem(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(panel=Panel.Planned,english=false)}}
        ui.onNodeWithTag("plan-filter").performScrollTo().performClick()
        ui.onNodeWithTag("plan-period-Week").performScrollTo().performClick()
        ui.onNodeWithTag("plan-search").performScrollTo().performTextReplacement("NoResultZZ")
        ui.onNodeWithTag("plan-filtered").performScrollTo().assertTextContains("Tidak ada jadwal yang cocok")
        ui.onNodeWithTag("plan-reset").performScrollTo().performClick()
        ui.onNodeWithTag("plan-filtered").assertDoesNotExist()
        ui.runOnIdle{model.update{copy(panel=Panel.Bills)}}
        ui.onNodeWithTag("bill-calendar").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("bill-search").assertDoesNotExist()
        capture("cp29-agenda")
        ui.onNodeWithTag("due-item-0").performScrollTo().performClick()
        assertEquals(book.billWindow().first().bill.id,model.state.value.selectedBillId)
        ui.onNodeWithTag("bill-future").performScrollTo().performClick()
        ui.onNodeWithTag("bill-date-0").performScrollTo().assertIsDisplayed()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun drillIntoCashDaysAccountsAndPivotFromReport(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val month=book.months.first()
        fun report(kind:ReportKind){
            ui.runOnIdle{model.update{copy(panel=Panel.Report,report=kind,offset=0,english=false)}}
            ui.waitForIdle()
        }
        report(ReportKind.CashFlow)
        ui.onNodeWithTag("flow-details").performScrollTo().performClick()
        ui.onNodeWithTag("flow-day").performScrollTo().performClick()
        val intervals=book.flowIntervals(month,1)
        val index=intervals.indexOfFirst{it.income>0||it.expense>0}
        ui.onNodeWithTag("flow-range-"+index).performScrollTo().performClick()
        assertEquals(intervals[index].criteria,model.state.value.filters)
        report(ReportKind.NetWorth)
        ui.onNodeWithTag("account-movements").performScrollTo().performClick()
        val a=book.periodAccounts(month).first()
        ui.onNodeWithTag("change-"+a.account.id).performScrollTo().performClick()
        ui.onNodeWithTag("change-journal-"+a.account.id).performScrollTo().performClick()
        assertEquals(a.criteria,model.state.value.filters)
        report(ReportKind.Pivot)
        ui.onNodeWithTag("pivot-row-0").performScrollTo().performClick()
        ui.onNodeWithTag("pivot-months").performScrollTo().performClick()
        ui.onNodeWithTag("pivot-month-"+month.month).performScrollTo().performClick()
        assertEquals(month.month.atDay(1),model.state.value.filters.from)
        assertEquals(book.asOf,model.state.value.filters.until)
        report(ReportKind.Trends)
        val earlier=book.months[1].month
        ui.onNodeWithTag("trend-journal-"+earlier).performScrollTo().performClick()
        assertEquals(earlier.atDay(book.asOf.dayOfMonth),model.state.value.filters.until)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun structuralRedirectsReachTheActualSurfacesThroughTextInput(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        fun open(path:String){
            ui.runOnIdle{model.update{copy(panel=Panel.RouteCheck,identityLab=null,tab=Tab.Journal,english=false)}}
            ui.onNodeWithTag("route-check-value").performTextReplacement(path)
            ui.onNodeWithTag("route-check-open").performScrollTo().performClick()
            ui.waitForIdle()
            assertSame(book,model.state.value.ledger)
        }
        for(path in listOf("/","/app")){
            open(path)
            ui.onNodeWithTag("balance").assertIsDisplayed()
            assertEquals(Tab.Dashboard,model.state.value.tab)
            assertNull(model.state.value.panel)
        }
        open("/accounts/integrations")
        assertEquals(Tab.Accounts,model.state.value.tab)
        ui.onNodeWithTag("portfolio-summary").assertExists()
        open("/planned/subscriptions")
        ui.onNodeWithTag("bill-create").performScrollTo().assertIsDisplayed()
        val billId=book.bills.first().id
        open("/planned/subscriptions/"+billId)
        ui.onNodeWithTag("bill-tab-2").performScrollTo().performClick()
        ui.onNodeWithTag("bill-edit").performScrollTo().assertIsDisplayed()
        assertEquals(billId,model.state.value.selectedBillId)
        ui.runOnIdle{model.update{back()}}
        ui.onNodeWithTag("bill-create").performScrollTo().assertIsDisplayed()
        open("/planned/subscriptions/gone")
        ui.onNodeWithTag("route-notfound-back").performScrollTo().performClick()
        assertNull(model.state.value.selectedBillId)
        for(path in listOf("/settings/ai/keys","/settings/ai/endpoints")){
            open(path)
            ui.onNodeWithTag("ai-profile-add").performScrollTo().assertIsDisplayed()
        }
        open("/settings/ai-integrations")
        ui.onNodeWithTag("consent-open").performScrollTo().assertIsDisplayed()
        open("/auth")
        ui.onNodeWithTag("identity-screen").assertIsDisplayed()
        ui.onNodeWithTag("balance").assertDoesNotExist()
        assertNull(model.state.value.identityLab!!.pending)
        assertEquals(id.lajur.mobile.IdentityPage.SignIn,model.state.value.identityLab!!.page)
    }

    @Test fun searchNestedActionsAndReturnWithoutChangingAnySession(){
        start()
        val model=ui.activity.model
        val state=model.state.value
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-search").performTextReplacement("devices")
        ui.onNodeWithTag("jump-sessions").assertIsDisplayed().performClick()
        ui.onNodeWithTag("security-revoke-all").performScrollTo().assertIsDisplayed()
        ui.runOnIdle{model.update{back()}}
        ui.onNodeWithTag("menu-search").assertExists()
        ui.onNodeWithTag("menu-search").performTextReplacement("new rule")
        ui.onNodeWithTag("jump-new-rule").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(Panel.AutomationEditor,model.state.value.panel)
        ui.runOnIdle{model.update{back()}}
        assertEquals(Panel.Directory,model.state.value.panel)
        assertSame(state.ledger,model.state.value.ledger)
        assertSame(state.securityLab,model.state.value.securityLab)
    }

    @Test fun internalLegacyPathsAndUnknownRecoveryNeverExposeExternalUrl(){
        start()
        val current=ui.activity.model.state.value
        val original=current.ledger!!
        assertEquals(Panel.AiModels,current.openInternalPath("/settings/ai/endpoints").panel)
        assertEquals(Panel.AiConnectedApps,current.openInternalPath("/settings/ai-integrations").panel)
        assertEquals(Panel.Bills,current.openInternalPath("/planned/subscriptions").panel)
        val bill=original.bills.first()
        assertEquals(bill.id,current.openInternalPath("/planned/subscriptions/"+bill.id).selectedBillId)
        assertEquals(Tab.Accounts,current.openInternalPath("/accounts/integrations").tab)
        assertEquals(id.lajur.mobile.IdentityPage.SignIn,current.openInternalPath("/auth").identityLab?.page)
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.RouteCheck)}}
        ui.onNodeWithTag("route-check-value").performTextInput("/rute-uji-tidak-ada")
        ui.onNodeWithTag("route-check-open").performScrollTo().performClick()
        capture("not-found-id-390")
        ui.onNodeWithTag("route-notfound-back").performScrollTo().performClick()
        assertEquals(Panel.RouteCheck,ui.activity.model.state.value.panel)
        ui.runOnIdle{ui.activity.model.update{openInternalPath("/unknown")}}
        ui.onNodeWithTag("route-notfound-home").performScrollTo().performClick()
        assertEquals(Tab.Dashboard,ui.activity.model.state.value.tab)
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun statementTextUsesExistingCsvMappingWithoutAutomaticCommit(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.DataImport)}}
        ui.onNodeWithTag("import-statement").performScrollTo().performClick()
        capture("statement-source-id-390")
        ui.onNodeWithTag("statement-extract").performScrollTo().assertIsNotEnabled()
        ui.runOnIdle{ui.activity.model.mapStatementText("date,amount,note\n"+original.asOf.minusDays(1)+",-25000,Mutasi uji")}
        ui.waitUntil(20000){ui.activity.model.state.value.csv.stage==CsvStage.Map}
        assertEquals(Panel.CsvImport,ui.activity.model.state.value.panel)
        assertTrue(ui.activity.model.state.value.csvFromStatement)
        capture("statement-text-map-id-390")
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun moneyPreflightCannotPretendToDecodeOrImport(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        val preflight=id.lajur.mobile.checkImportFile(id.lajur.mobile.ImportSource.Money,"sample.mny",4,byteArrayOf(1,2,3,4))
            as id.lajur.mobile.PreflightResult.Accepted
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.MoneyImport,sourceFiles=listOf(preflight.file))}}
        ui.onNodeWithTag("money-parse").performScrollTo().assertIsNotEnabled()
        capture("money-preflight-id-390")
        ui.onNodeWithTag("source-remove-0").performScrollTo().performClick()
        assertTrue(ui.activity.model.state.value.sourceFiles.isEmpty())
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun aiCategorizationReviewsRealLocalCandidatesWithoutDispatch(){
        start()
        val ledger=ui.activity.model.state.value.ledger!!
        val entry=ledger.entries.first{ledger.optimizationEligible(it)}
        val sample=ledger.copy(entries=ledger.entries.map{if(it.id==entry.id)it.copy(category=ledger.defaultCategory)else it})
        ui.runOnIdle{ui.activity.model.update{copy(ledger=sample,english=false,panel=Panel.Optimizations)}}
        ui.onNodeWithTag("opt-ai-cat").performScrollTo().performClick()
        capture("ai-categorization-candidates-id-390")
        ui.onNodeWithTag("ai-cat-all").performScrollTo().performClick()
        ui.onNodeWithText("Tinjau cakupan").assertExists()
        ui.onNodeWithTag("ai-cat-run").assertIsDisplayed().assertIsNotEnabled()
        capture("ai-categorization-review-id-390")
        ui.onNodeWithTag("ai-cat-cancel").performScrollTo().performClick()
        ui.onNodeWithTag("ai-cat-history").performScrollTo().performClick()
        capture("ai-categorization-history-id-390")
        androidBack()
        val option=ui.onNodeWithTag("ai-cat-row-"+entry.id)
        option.performScrollTo().assertIsOff().performClick().assertIsOn()
        ui.onNodeWithTag("ai-cat-review").assertIsEnabled().performClick()
        androidBack()
        option.assertIsOn()
        ui.onNodeWithTag("ai-cat-history").performScrollTo().performClick()
        ui.onNodeWithTag("ai-cat-candidates").performScrollTo().performClick()
        option.performScrollTo().assertIsOn()
        capture("cp31-categorization")
        assertEquals(sample,ui.activity.model.state.value.ledger)
    }

    @Test fun aiConfigurationResolvesPrivateProfilesAndClearsDeletedPins(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.AiModels)}}
        capture("ai-models-empty-id-390")
        ui.onNodeWithTag("ai-profile-add").performScrollTo().performClick()
        ui.onNodeWithTag("ai-profile-name").performScrollTo().performTextInput("Profil uji")
        ui.onNodeWithTag("ai-profile-model").performScrollTo().performTextInput("model-uji")
        ui.onNodeWithTag("ai-profile-save").performScrollTo().performClick()
        ui.onNodeWithTag("ai-profile-health-sample-ai-1").performScrollTo().performClick()
        capture("ai-models-configured-id-390")
        ui.runOnIdle{ui.activity.model.update{copy(panel=Panel.AiFeatures)}}
        ui.onNodeWithTag("ai-feature-Categorization").performScrollTo().performClick()
        ui.onNodeWithTag("ai-pick-sample-ai-1").performScrollTo().performClick()
        assertEquals(id.lajur.mobile.AiPick.Connection("sample-ai-1"),ui.activity.model.state.value.aiConfiguration.picks[id.lajur.mobile.AiFeature.Categorization])
        capture("ai-feature-configured-id-390")
        ui.runOnIdle{ui.activity.model.update{copy(panel=Panel.AiModels)}}
        ui.onNodeWithTag("ai-profile-health-sample-ai-1").performScrollTo().performClick()
        ui.onNodeWithTag("ai-profile-delete-sample-ai-1").performScrollTo().performClick()
        ui.onNodeWithTag("ai-profile-delete-confirm").performScrollTo().performClick()
        assertTrue(ui.activity.model.state.value.aiConfiguration.picks.isEmpty())
        assertTrue(ui.activity.model.state.value.aiConfiguration.profiles.isEmpty())
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun aiAutomaticNeverShowsServerFallbackForInvalidPrivateConnection(){
        start()
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.AiFeatures,
            aiConfiguration=id.lajur.mobile.AiConfiguration().add("Koneksi uji",id.lajur.mobile.AiProvider.Custom,"model-uji")!!)}}
        ui.onAllNodesWithText("Diblokir: semua koneksi pribadi gagal").assertCountEquals(6)
        capture("ai-features-blocked-id-390")
        assertTrue(ui.activity.model.state.value.aiConfiguration.resolve(id.lajur.mobile.AiFeature.Categorization,true) is id.lajur.mobile.AiResolution.AllConnectionsDown)
    }

    @Test fun sharingInboxGuardsCurrencyAndSupportsAcceptLeaveWithoutLedgerChanges(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.SharedWithMe)}}
        capture("shared-with-me-id-390")
        ui.onNodeWithTag("share-review-invite-tracker").performScrollTo().performClick()
        ui.onNodeWithTag("share-accept-invite-tracker").assertIsNotEnabled()
        ui.onNodeWithTag("share-review-invite-house").performScrollTo().performClick()
        capture("share-invitation-review-id-390")
        ui.onNodeWithTag("share-accept-invite-house").performScrollTo().performClick()
        assertTrue(ui.activity.model.state.value.sharingLab.received.any{it.id=="accepted-invite-house"})
        ui.onNodeWithTag("share-leave-accepted-invite-house").performScrollTo().performClick()
        ui.onNodeWithTag("share-leave-confirm").performScrollTo().performClick()
        assertFalse(ui.activity.model.state.value.sharingLab.received.any{it.id=="accepted-invite-house"})
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun householdInvitationAndPermissionFlowsAreLocalAndGuarded(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Household)}}
        capture("household-overview-id-390")
        ui.onNodeWithTag("house-member-edit-member-1").performScrollTo().performClick()
        ui.onNodeWithTag("house-member-Read").performScrollTo().performClick()
        ui.onNodeWithTag("house-member-save").performScrollTo().performClick()
        assertEquals(id.lajur.mobile.SharePermission.Read,ui.activity.model.state.value.sharingLab.members.single().access.permission)
        ui.onNodeWithTag("house-invite-email").performScrollTo().performTextInput("friend@example.invalid")
        ui.onNodeWithTag("house-invite-Write").performScrollTo().performClick()
        ui.onNodeWithTag("house-invite-Own").performScrollTo().performClick()
        capture("household-invite-id-390")
        ui.onNodeWithTag("house-invite-create").performScrollTo().performClick()
        assertEquals("friend@example.invalid",ui.activity.model.state.value.sharingLab.sent.single().recipientEmail)
        ui.onNodeWithTag("house-invite-cancel-sent-1").performScrollTo().performClick()
        ui.onNodeWithTag("house-invite-cancel-confirm").performScrollTo().performClick()
        assertEquals(id.lajur.mobile.ShareInvitationStatus.Revoked,ui.activity.model.state.value.sharingLab.sent.single().status)
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun consentSelectionGrantsOnlyChosenSyntheticScopesThenRevokes(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.AiSettings)}}
        ui.onNodeWithTag("ai-connected-apps").performScrollTo().performClick()
        capture("connected-apps-empty-id-390")
        ui.onNodeWithTag("consent-open").performClick()
        capture("oauth-permissions-id-390")
        ui.onNodeWithTag("consent-scope-finance:delete").performScrollTo().performClick()
        ui.onNodeWithTag("consent-next").performScrollTo().performClick()
        ui.onNodeWithTag("consent-all").performScrollTo().performClick()
        ui.onNodeWithText("Pilihan melampaui batas kompatibilitas klien.").assertExists()
        capture("oauth-toolsets-over-cap-id-390")
        ui.onNodeWithTag("consent-core").performScrollTo().performClick()
        ui.onNodeWithTag("consent-tool-investments").performScrollTo().performClick()
        ui.onNodeWithTag("consent-review").performScrollTo().performClick()
        capture("oauth-review-id-390")
        ui.onNodeWithTag("consent-approve").performScrollTo().performClick()
        val app=ui.activity.model.state.value.sampleApps.single()
        assertEquals(listOf("finance:read","finance:delete","profile:read","offline_access","toolset:investments"),app.scopes)
        capture("connected-apps-granted-id-390")
        ui.onNodeWithTag("consent-revoke-sample-mcp").performScrollTo().performClick()
        ui.onNodeWithTag("consent-revoke-confirm").performScrollTo().performClick()
        assertTrue(ui.activity.model.state.value.sampleApps.isEmpty())
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun oauthCallbackResultIsTypedAndCannotGrantRealSession(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Security)}}
        ui.onNodeWithTag("callback-open").performScrollTo().performClick()
        ui.onNodeWithTag("callback-origin-SignUp").performScrollTo().performClick()
        ui.onNodeWithTag("callback-Denied").performScrollTo().performClick()
        ui.onNodeWithTag("callback-result").assertTextEquals("Daftar")
        ui.onNodeWithTag("callback-VerifiedReady").assertIsNotEnabled()
        capture("oauth-callback-denied-id-390")
        assertNull(ui.activity.model.state.value.identityLab)
        ui.onNodeWithTag("callback-restart").performScrollTo().performClick()
        ui.onNodeWithTag("callback-VerifiedNeedsCurrency").performScrollTo().performClick()
        ui.onNodeWithTag("callback-result").assertTextEquals("Onboarding")
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun securityMethodsProtectLastMethodAndPermitOnlySyntheticPasswordSetup(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Security)}}
        capture("security-overview-id-390")
        ui.onNodeWithTag("security-fixture-oauth").performScrollTo().performClick()
        ui.onNodeWithTag("security-methods").performScrollTo().performClick()
        ui.onNodeWithTag("security-remove-sample-oauth").assertIsNotEnabled()
        capture("security-methods-id-390")
        ui.runOnIdle{ui.activity.onBackPressedDispatcher.onBackPressed()}
        ui.onNodeWithTag("security-password").performScrollTo().performClick()
        ui.onNodeWithTag("security-password-fill").performScrollTo().performClick()
        capture("security-password-id-390")
        ui.onNodeWithTag("security-password-submit").performScrollTo().performClick()
        assertTrue(ui.activity.model.state.value.securityLab.hasPassword)
        ui.runOnIdle{ui.activity.onBackPressedDispatcher.onBackPressed()}
        ui.onNodeWithTag("security-methods").performScrollTo().performClick()
        ui.onNodeWithTag("security-remove-sample-oauth").performScrollTo().performClick()
        ui.onNodeWithTag("security-remove-confirm").performScrollTo().performClick()
        assertTrue(ui.activity.model.state.value.securityLab.hasPassword)
        assertEquals(1,ui.activity.model.state.value.securityLab.methods.size)
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun securityRevokesOnlyOtherSyntheticSessions(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Security)}}
        ui.onNodeWithTag("security-sessions").performClick()
        capture("security-sessions-id-390")
        ui.onNodeWithTag("security-revoke-current").assertDoesNotExist()
        ui.onNodeWithTag("security-revoke-browser").performScrollTo().performClick()
        ui.onNodeWithTag("security-revoke-confirm").performScrollTo().performClick()
        assertEquals(listOf("current","tablet"),ui.activity.model.state.value.securityLab.sessions.map{it.id})
        ui.onNodeWithTag("security-revoke-all").performScrollTo().performClick()
        ui.onNodeWithTag("security-revoke-confirm").performScrollTo().performClick()
        assertEquals(listOf("current"),ui.activity.model.state.value.securityLab.sessions.map{it.id})
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun dangerZoneRequiresExactTextAndSharingAcknowledgementButNeverDeletes(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Security)}}
        ui.onNodeWithTag("security-danger").performScrollTo().performClick()
        ui.onNodeWithTag("security-wipe").performScrollTo().performClick()
        ui.onNodeWithTag("security-danger-review").assertIsNotEnabled()
        ui.onNodeWithTag("security-danger-confirm").performScrollTo().performTextInput("WIPE MY DATA")
        ui.onNodeWithTag("security-danger-review").performScrollTo().performClick()
        capture("security-danger-review-id-390")
        ui.onNodeWithTag("security-danger-review").assertIsNotEnabled()
        ui.onNodeWithTag("security-sharing-ack").performScrollTo().performClick()
        ui.onNodeWithTag("security-danger-review").performScrollTo().performClick()
        ui.onNodeWithText("Konfirmasi uji lolos. Tidak ada akun, transaksi, sesi atau data yang dihapus.").assertExists()
        assertEquals(original,ui.activity.model.state.value.ledger)
        assertEquals(sampleSecurity(),ui.activity.model.state.value.securityLab)
    }

    @Test @Config(sdk=[36], qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
    fun firstRunCanTryIdentityButCannotStartOrWriteABookUntilExit() {
        val model=ui.activity.model
        ui.waitUntil(20000){model.state.value.firstRun}
        ui.onNodeWithTag("start-identity").assertIsDisplayed().performClick()
        ui.onNodeWithTag("identity-screen").assertIsDisplayed()
        ui.onNodeWithTag("book-start").assertDoesNotExist()
        ui.onNodeWithTag("main").assertDoesNotExist()
        ui.runOnIdle {
            model.chooseBook(true)
            model.chooseBook(false)
            model.exploreSample()
        }
        assertNull(model.state.value.ledger)
        assertTrue(model.state.value.firstRun)
        assertEquals(DiskStatus.Off,model.storage.state.value)
        ui.onNodeWithTag("identity-submit").performScrollTo().performClick()
        ui.onNodeWithTag("identity-error").assertIsDisplayed()
        capture("identity-invalid-id-390")
        ui.onNodeWithTag("identity-fill").performScrollTo().performClick()
        ui.onNodeWithTag("identity-error").assertDoesNotExist()
        ui.onNodeWithTag("identity-password").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        ui.onNodeWithTag("identity-submit").performScrollTo().performClick()
        ui.onNodeWithTag("identity-complete").assertIsEnabled()
        assertNull(model.state.value.ledger)
        capture("identity-ready-id-390")
        ui.onNodeWithTag("identity-complete").performScrollTo().performClick()
        ui.onNodeWithTag("start-empty").assertIsDisplayed()
        assertNull(model.state.value.identityLab)
        assertNull(model.state.value.panel)
        assertNull(model.state.value.ledger)
        assertEquals(DiskStatus.Off,model.storage.state.value)
    }

    @Test @Config(sdk=[36], qualifiers="in-rID-w320dp-h740dp-port-night-mdpi")
    fun narrowIdentityRejectsMismatchAndClearsFieldsBetweenPages() {
        val model=ui.activity.model
        ui.waitUntil(20000){model.state.value.firstRun}
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
            }
        }
        ui.onNodeWithTag("start-identity").performScrollTo().performClick()
        ui.onNodeWithTag("identity-title").assertIsDisplayed()
        capture("identity-signin-large-id-320")
        ui.onNodeWithTag("identity-sign-up").performScrollTo().performClick()
        ui.onNodeWithTag("identity-title").assertIsDisplayed()
        ui.onNodeWithTag("identity-fill").performScrollTo().performClick()
        ui.onNodeWithTag("identity-confirm").performScrollTo().performTextReplacement("not-a-match")
        ui.onNodeWithTag("identity-submit").performScrollTo().performClick()
        assertEquals(id.lajur.mobile.IdentityIssue.Mismatch,model.state.value.identityLab!!.issue)
        ui.onNodeWithTag("identity-error").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("identity-submit").performScrollTo().assertIsEnabled()
        assertTrue(bounds("identity-submit").height>=47f)
        capture("identity-mismatch-large-id-320")
        ui.onNodeWithTag("identity-sign-in").performScrollTo().performClick()
        ui.onNodeWithTag("identity-title").assertIsDisplayed()
        ui.onNodeWithTag("identity-confirm").assertDoesNotExist()
        ui.onNodeWithTag("identity-error").assertDoesNotExist()
        ui.onNodeWithTag("identity-submit").performScrollTo().performClick()
        assertEquals(id.lajur.mobile.IdentityIssue.InvalidEmail,model.state.value.identityLab!!.issue)
        assertNull(model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-notnight-mdpi")
    fun lightIdentityAndDeniedLinkOfferRecoveryWithoutOpeningTheLedger() {
        val model=ui.activity.model
        ui.waitUntil(20000){model.state.value.firstRun}
        ui.onNodeWithTag("start-identity").performClick()
        capture("identity-signin-light-id-390")
        ui.onNodeWithTag("identity-sign-up").performScrollTo().performClick()
        capture("identity-signup-light-id-390")
        ui.runOnIdle {
            model.update{ copy(identityLab=identityLab!!.navigate(id.lajur.mobile.IdentityPage.Reset)) }
        }
        ui.onNodeWithTag("identity-reset-submit").assertDoesNotExist()
        ui.onNodeWithTag("identity-error").assertIsDisplayed()
        capture("identity-denied-light-id-390")
        ui.onNodeWithTag("identity-new-link").performScrollTo().performClick()
        ui.onNodeWithTag("identity-open-reset").assertDoesNotExist()
        ui.onNodeWithTag("identity-reset-email").assertIsDisplayed()
        capture("identity-request-light-id-390")
        assertNull(model.state.value.ledger)
        assertEquals(DiskStatus.Off,model.storage.state.value)
    }

    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
    fun emptyCollectionsNeverSupplyFakeFiguresOrPostDuringNavigation() {
        val model=ui.activity.model
        ui.waitUntil(20000){model.state.value.firstRun}
        ui.runOnIdle { model.chooseBook(false) }
        val book=requireNotNull(model.state.value.ledger)
        ui.onNodeWithTag("Analysis").performClick()
        ui.onNodeWithTag("analysis-first-entry").assertIsDisplayed()
        capture("fresh-analysis-id-390")
        ui.onNodeWithTag("analysis-first-entry").performClick()
        ui.onNodeWithTag("amount").assertIsDisplayed()
        ui.onNodeWithTag("close").performClick()
        for((panel,name) in listOf(Panel.Planned to "plans",Panel.Bills to "bills",Panel.CsvHistory to "imports",
            Panel.Trackers to "trackers",Panel.Goals to "goals",Panel.Groups to "groups")){
            ui.runOnIdle{model.update{copy(panel=panel)}}
            ui.onNodeWithTag("empty-title").assertExists()
            capture("fresh-"+name+"-id-390",dialog=true)
            ui.onNodeWithTag("close").performClick()
            assertSame(book,model.state.value.ledger)
        }
        for ((kind,name) in listOf(ReportKind.Pivot to "pivot",ReportKind.Contributions to "contributions")) {
            ui.runOnIdle { model.update{ copy(panel=Panel.Report,report=kind) } }
            ui.onNodeWithTag("empty-title").assertExists()
            capture("fresh-"+name+"-id-390",dialog=true)
            ui.onNodeWithTag("close").performClick()
        }
        ui.runOnIdle { model.update { copy(panel=Panel.AccountDetail,selectedAccountId=book.accounts.single().id) } }
        ui.onNodeWithTag("account-record").assertIsDisplayed()
        capture("fresh-account-id-390",dialog=true)
        ui.onNodeWithTag("account-record").performClick()
        assertEquals(book.accounts.single(),model.state.value.draft!!.from)
        assertSame(book,model.state.value.ledger)
        assertTrue(book.entries.isEmpty())
        assertEquals(0L,book.balances.values.single())
        assertEquals(DiskStatus.Off,model.storage.state.value)
    }

    @Test fun sampleIdentitySignupVerificationAndCurrencyNeverExposeOrMutateLedger(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Security)}}
        ui.onNodeWithTag("identity-open").performClick()
        ui.onNodeWithTag("main").assertDoesNotExist()
        capture("identity-signin-id-390")
        ui.onNodeWithTag("identity-sign-up").performScrollTo().performClick()
        capture("identity-signup-id-390")
        ui.onNodeWithTag("identity-fill").performScrollTo().performClick()
        ui.onNodeWithTag("identity-submit").performScrollTo().performClick()
        ui.onNodeWithTag("identity-check").assertExists()
        capture("identity-verification-id-390")
        ui.onNodeWithTag("identity-check").performScrollTo().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.identityLab?.page==id.lajur.mobile.IdentityPage.Welcome}
        capture("identity-welcome-id-390")
        ui.onNodeWithTag("identity-currency").performScrollTo().performClick()
        assertTrue(ui.activity.model.state.value.identityLab!!.canComplete)
        ui.onNodeWithTag("identity-complete").performScrollTo().performClick()
        assertNull(ui.activity.model.state.value.identityLab)
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun sampleIdentityResetRequiresIssuedLinkAndReturnsToSignIn(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Security,identityLab=id.lajur.mobile.IdentityFlow())}}
        ui.onNodeWithTag("identity-forgot").performScrollTo().performClick()
        ui.onNodeWithTag("identity-open-reset").assertDoesNotExist()
        ui.onNodeWithTag("identity-fill").performScrollTo().performClick()
        ui.onNodeWithTag("identity-request-reset").performScrollTo().performClick()
        capture("identity-forgot-id-390")
        ui.onNodeWithTag("identity-open-reset").performScrollTo().performClick()
        capture("identity-reset-id-390")
        ui.onNodeWithTag("identity-fill").performScrollTo().performClick()
        ui.onNodeWithTag("identity-reset-submit").performScrollTo().performClick()
        ui.onNodeWithTag("identity-submit").assertExists()
        assertEquals(id.lajur.mobile.IdentityAccess.Guest,ui.activity.model.state.value.identityLab!!.access)
        assertEquals(original,ui.activity.model.state.value.ledger)
        ui.onNodeWithTag("identity-exit").performScrollTo().performClick()
        assertNull(ui.activity.model.state.value.identityLab)
    }

    @Test fun payeeSettingsChangesFutureImportOnlyAndManagesIgnoredNames(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.PayeeDirectory)}}
        ui.onNodeWithTag("payee-settings").performClick()
        capture("payee-settings-id-390",dialog=true)
        ui.onNodeWithTag("payee-description-toggle").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.ledger!!.catalog.payeeDetection.description}
        ui.onNodeWithTag("payee-ignore-name").performScrollTo().performTextInput("Warung Uji")
        ui.onNodeWithTag("payee-ignore-add").performScrollTo().performClick()
        ui.waitUntil(20000){"warung uji" in ui.activity.model.state.value.ledger!!.catalog.payeeDetection.ignored}
        assertEquals(original.entries,ui.activity.model.state.value.ledger!!.entries)
        capture("payee-settings-ignored-id-390",dialog=true)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun registerDateChoicesStackAtDoubleSizeAndOnlyChangeTheOrder(){
        start()
        val activity=ui.activity
        val model=activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{
            model.update{copy(panel=Panel.RegisterImport,english=false,dark=false)}
            activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,2f)){LabApp(model)}}
        }
        val day=ui.onNodeWithTag("date-order-DayFirst")
        val month=ui.onNodeWithTag("date-order-MonthFirst")
        month.performScrollTo().assertIsDisplayed()
        val first=day.fetchSemanticsNode().boundsInRoot
        val second=month.fetchSemanticsNode().boundsInRoot
        assertTrue(first.height>=47f && first.bottom<=second.top && second.height>=47f)
        month.performClick()
        ui.waitForIdle()
        month.assertIsSelected()
        day.assertIsNotSelected()
        assertEquals(CsvDateOrder.MonthFirst,model.state.value.registerDateOrder)
        assertSame(book,model.state.value.ledger)
        val heading=ui.onNodeWithTag("register-compact-source").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(heading.height>=28f && heading.bottom<=bounds("import-use-file").top)
        assertTrue(bounds("date-order-MonthFirst").bottom<=bounds("register-file").top)
        capture("register-order-200-light-id-320",dialog=true)
    }

    @Test fun registerSourceSwitchKeepsDraftWithoutSubmittingOrOpeningPicker(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(panel=Panel.RegisterImport,english=false,dark=false)}}
        ui.onNodeWithTag("register-file").assertIsEnabled()
        ui.onNodeWithTag("register-paste").assertDoesNotExist()
        ui.onNodeWithTag("import-notes").performClick()
        ui.onNodeWithTag("import-guide").assertExists()
        ui.onNodeWithTag("import-notes").performClick()
        ui.onNodeWithTag("import-use-text").performClick().assertIsSelected()
        ui.onNodeWithTag("register-read").assertIsNotEnabled()
        ui.onNodeWithTag("register-file").assertDoesNotExist()
        ui.onNodeWithTag("register-paste").performTextInput("Account,Date,Payee,Outflow,Inflow")
        ui.onNodeWithTag("import-use-file").performClick()
        ui.onNodeWithTag("register-paste").assertDoesNotExist()
        ui.onNodeWithTag("import-use-text").performClick()
        ui.onNodeWithTag("register-paste").assertTextContains("Account,Date,Payee,Outflow,Inflow")
        ui.onNodeWithTag("register-read").assertIsEnabled()
        assertSame(book,model.state.value.ledger)
        assertNull(model.state.value.importRequest)
        capture("register-paste-light-id-390",dialog=true)
    }

    // Drain the paused host main queue while waiting for background parse
    // results and completion handlers. Reading StateFlow alone cannot do it.
    @Test fun fixingPastedRegisterDoesNotRequireRepastingOrReusingConsent(){
        start()
        val model=ui.activity.model
        val ledger=model.state.value.ledger!!
        val raw="Account,Date,Payee,Outflow,Inflow\nCash (USD),2026-12-01,Bus,4000,0"
        ui.runOnIdle{model.update{copy(panel=Panel.RegisterImport,english=false)}}
        ui.onNodeWithTag("import-use-text").performClick()
        ui.onNodeWithTag("register-paste").performTextReplacement(raw)
        ui.onNodeWithTag("register-read").assertIsEnabled().assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.register.preview!=null}}
        ui.onNodeWithTag("register-retry").performClick()
        ui.onNodeWithTag("register-paste").assertTextContains(raw).performTextReplacement(raw.replace("USD","IDR"))
        ui.onNodeWithTag("register-read").assertIsEnabled().assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.register.preview?.ready==true}}
        ui.onNodeWithTag("register-confirm").assertExists()
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
        assertSame(ledger,model.state.value.ledger)
    }

    @Test fun statementModeSwitchKeepsTextAndRequiresExplicitMapping(){
        start()
        val model=ui.activity.model
        val ledger=model.state.value.ledger!!
        val raw="date,amount,note\n2026-12-01,-7500,Bus"
        ui.runOnIdle{model.update{copy(panel=Panel.StatementImport,english=false)}}
        ui.onNodeWithTag("statement-text-mode").performClick()
        ui.onNodeWithTag("statement-map").assertIsNotEnabled()
        ui.onNodeWithTag("statement-paste").performTextReplacement(raw)
        ui.onNodeWithTag("statement-file-mode").performClick()
        ui.onNodeWithTag("statement-paste").assertDoesNotExist()
        ui.onNodeWithTag("statement-text-mode").performClick()
        ui.onNodeWithTag("statement-paste").assertTextContains(raw)
        ui.onNodeWithTag("statement-map").performScrollTo().assertIsEnabled().assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.csv.stage==CsvStage.Map}}
        assertSame(ledger,model.state.value.ledger)
    }

    @Test fun rejectedRegisterNamesTheProblemAndReturnsToAnUnconfirmedSource(){
        start()
        val model=ui.activity.model
        val ledger=model.state.value.ledger!!
        ui.runOnIdle{
            model.update{copy(panel=Panel.RegisterImport,english=false,dark=true)}
            model.pasteRegister("Account,Date,Payee,Outflow,Inflow\nCash (USD),2026-12-01,Bus,4000,0")
        }
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.register.preview!=null}}
        ui.onNodeWithTag("register-blocked").assertIsDisplayed()
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
        ui.onNodeWithText("Mata uang",substring=true).assertIsDisplayed()
        capture("register-rejected-id-390",dialog=true)
        ui.onNodeWithTag("register-retry").performClick()
        ui.onNodeWithTag("register-file").assertIsEnabled()
        assertSame(ledger,model.state.value.ledger)
        assertNull(model.state.value.registerConsent)
        assertNull(model.state.value.register.preview)
    }

    @Test fun walletUsesFixedDateOrderAndHasNoYnabDateControl(){
        start()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(panel=Panel.RegisterImport,english=true,dark=false,register=RegisterWizard(RegisterFormat.Wallet))}}
        ui.onNodeWithTag("date-order-DayFirst").assertDoesNotExist()
        ui.onNodeWithTag("register-file").assertIsDisplayed().assertIsEnabled()
        capture("wallet-source-light-en-390",dialog=true)
    }

    @Test fun twoBlockedOpensRejectAdditionalReadsAndReleaseSlotsOnExit(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val resolver=org.robolectric.Shadows.shadowOf(ui.activity.application.contentResolver)
        val gate=java.util.concurrent.CountDownLatch(1)
        val entered=java.util.concurrent.atomic.AtomicInteger()
        val closed=java.util.concurrent.atomic.AtomicInteger()
        val opened=java.util.concurrent.atomic.AtomicInteger()
        val uri=android.net.Uri.parse("content://lajur.test/document/stuck")
        val next=android.net.Uri.parse("content://lajur.test/document/next")
        resolver.registerInputStreamSupplier(uri){
            entered.incrementAndGet()
            while(gate.count>0){
                try{gate.await(40,java.util.concurrent.TimeUnit.SECONDS);break}catch(_:InterruptedException){}
            }
            object:java.io.ByteArrayInputStream(byteArrayOf()){
                override fun close(){closed.incrementAndGet()}
            }
        }
        resolver.registerInputStreamSupplier(next){opened.incrementAndGet();throw SecurityException("access withdrawn")}
        fun read(u:android.net.Uri)=ui.runOnIdle{
            assertTrue(model.prepareImport(Panel.RegisterImport))
            model.completeImport(model.state.value.importRequest!!,u)
        }
        try{
            ui.runOnIdle{model.update{copy(panel=Panel.RegisterImport)}}
            for(i in 1..2){
                read(uri)
                ui.waitUntil(20000){entered.get()==i}
                ui.runOnIdle{model.cancelDocumentRead(model.state.value.readingImport!!)}
            }
            read(next)
            ui.waitUntil(20000){ui.runOnIdle{!model.state.value.saving}}
            ui.onNodeWithTag("document-busy").assertExists()
            assertEquals(0,opened.get())
        }finally{gate.countDown()}
        ui.waitUntil(20000){ui.runOnIdle{closed.get()==2 && model.idleDocumentReaders()}}
        read(next)
        ui.waitUntil(20000){ui.runOnIdle{!model.state.value.saving}}
        assertEquals(1,opened.get())
        assertFalse(model.state.value.documentBusy)
        assertEquals(CsvIssue.File,model.state.value.register.issue)
        assertSame(book,model.state.value.ledger)
        assertNull(model.state.value.register.preview)
    }

    @Test fun coldModelDoesNotResumeAnImportOrAcceptThePriorModelsCallback(){
        start()
        val owner=ui.activity.model
        val app=ui.activity.application
        val file=android.util.AtomicFile(File(ui.activity.cacheDir,"cold-"+java.util.UUID.randomUUID()))
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        fun disk()=AtomicBookStore(file,{key},{error("keep key")})
        val previous=ui.runOnIdle{
            owner.update{copy(panel=Panel.RegisterImport)}
            assertTrue(owner.prepareImport(Panel.RegisterImport))
            val pending=owner.state.value
            owner.completeImport(pending.importRequest!!,null)
            pending
        }
        val original=previous.committedBook()!!
        disk().save(original)
        val bytes=file.readFully()
        val next=ui.runOnIdle{LabModel(app,disk())}
        try{
            ui.waitUntil(20000){ui.runOnIdle{next.state.value.ledger!=null}}
            ui.runOnIdle{
                val cold=next.state.value
                assertFalse(cold.saving)
                assertNull(cold.importRequest)
                assertNull(cold.readingImport)
                assertNull(cold.registerConsent)
                assertEquals(original,cold.committedBook())
                next.update{copy(panel=Panel.RegisterImport)}
                assertTrue(next.prepareImport(Panel.RegisterImport))
                val active=next.state.value
                next.completeImport(previous.importRequest!!,android.net.Uri.parse("content://lajur.test/document/old"))
                assertSame(active,next.state.value)
                next.completeImport(active.importRequest!!,null)
                assertEquals(original,next.state.value.committedBook())
            }
            assertArrayEquals(bytes,file.readFully())
        }finally{
            ui.runOnIdle{next.viewModelScope.cancel()}
            file.delete()
        }
    }

    @Test fun restoredPickerAcceptsTheOriginalResultOnceWithoutLaunchingAgain(){
        start()
        val before=ui.activity
        val model=before.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(panel=Panel.RegisterImport,english=false,dark=true)}}
        ui.onNodeWithTag("register-file").assertIsDisplayed().performClick()
        ui.waitForIdle()
        val opened=requireNotNull(org.robolectric.Shadows.shadowOf(before).nextStartedActivityForResult)
        assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT,opened.intent.action)
        val pending=requireNotNull(model.state.value.importRequest)
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        val after=ui.activity
        assertNotSame(before,after)
        assertSame(model,after.model)
        assertSame(pending,after.model.state.value.importRequest)
        ui.runOnIdle{assertFalse(pending.claimLaunch())}
        assertNull(org.robolectric.Shadows.shadowOf(after).nextStartedActivityForResult)
        val uri=android.net.Uri.parse("content://lajur.test/document/resume")
        val count=java.util.concurrent.atomic.AtomicInteger()
        val text="Account,Date,Payee,Outflow,Inflow\nBus (IDR),"+book.asOf.minusDays(1)+",Tiket,8300,0"
        org.robolectric.Shadows.shadowOf(after.application.contentResolver).registerInputStreamSupplier(uri){
            count.incrementAndGet()
            java.io.ByteArrayInputStream(text.toByteArray())
        }
        ui.runOnIdle{
            assertTrue(after.activityResultRegistry.dispatchResult(opened.requestCode,
                android.app.Activity.RESULT_OK,android.content.Intent().setData(uri)))
        }
        ui.waitUntil(20000){!ui.activity.model.state.value.saving}
        assertEquals(1,count.get())
        assertEquals(-8300L,model.state.value.register.preview!!.total)
        assertSame(book,model.state.value.ledger)
        assertNull(model.state.value.registerConsent)
    }

    @Test fun cancellationClosesAnOpenBlockingReadExactlyOnceAwayFromTheUiThread(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val uri=android.net.Uri.parse("content://lajur.test/document/blocked")
        val entered=java.util.concurrent.atomic.AtomicBoolean()
        val exited=java.util.concurrent.atomic.AtomicBoolean()
        val gate=java.util.concurrent.CountDownLatch(1)
        val closes=java.util.concurrent.atomic.AtomicInteger()
        val mainClose=java.util.concurrent.atomic.AtomicBoolean()
        org.robolectric.Shadows.shadowOf(ui.activity.application.contentResolver).registerInputStreamSupplier(uri){
            object:java.io.InputStream(){
                override fun read():Int=error("use block read")
                override fun read(b:ByteArray,off:Int,len:Int):Int{
                    entered.set(true)
                    try{
                        while(gate.count>0){
                            try{gate.await(45,java.util.concurrent.TimeUnit.SECONDS);break}
                            catch(_:InterruptedException){}
                        }
                        throw java.io.IOException("closed")
                    }finally{exited.set(true)}
                }
                override fun close(){
                    mainClose.set(android.os.Looper.myLooper()===android.os.Looper.getMainLooper())
                    closes.incrementAndGet()
                    gate.countDown()
                }
            }
        }
        try{
            ui.runOnIdle{
                model.update{copy(panel=Panel.CsvImport)}
                assertTrue(model.prepareImport(Panel.CsvImport))
                model.completeImport(model.state.value.importRequest!!,uri)
            }
            ui.waitUntil(20000){entered.get()}
            ui.runOnIdle{
                val pending=model.state.value.readingImport!!
                model.cancelDocumentRead(pending)
                model.cancelDocumentRead(pending)
                assertFalse(model.state.value.saving)
            }
            ui.waitUntil(20000){exited.get()}
            assertEquals(1,closes.get())
            assertFalse(mainClose.get())
            assertSame(book,model.state.value.ledger)
            assertNull(model.state.value.csv.issue)
        }finally{gate.countDown()}
    }

    @Test fun cancellingASlowProviderAllowsFreshReviewBeforeTheOldStreamCloses(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val resolver=org.robolectric.Shadows.shadowOf(ui.activity.application.contentResolver)
        val slow=android.net.Uri.parse("content://lajur.test/document/slow")
        val fresh=android.net.Uri.parse("content://lajur.test/document/fast")
        val gate=java.util.concurrent.CountDownLatch(1)
        val entered=java.util.concurrent.atomic.AtomicBoolean()
        val closed=java.util.concurrent.atomic.AtomicBoolean()
        val staleReads=java.util.concurrent.atomic.AtomicInteger()
        val text="Account,Date,Payee,Outflow,Inflow\nUji (IDR),"+book.asOf.minusDays(1)+",Tiket,"
        resolver.registerInputStreamSupplier(slow){
            entered.set(true)
            // Simulate a non-cooperative provider. Never leave a worker blocked on test failure.
            while(gate.count>0){
                try{gate.await(45,java.util.concurrent.TimeUnit.SECONDS);break}
                catch(_:InterruptedException){}
            }
            object:java.io.ByteArrayInputStream((text+"1000,0").toByteArray()){
                override fun read(b:ByteArray,off:Int,len:Int):Int{
                    staleReads.incrementAndGet()
                    return super.read(b,off,len)
                }
                override fun close(){super.close();closed.set(true)}
            }
        }
        resolver.registerInputStreamSupplier(fresh){java.io.ByteArrayInputStream((text+"6400,0").toByteArray())}
        try{
            ui.runOnIdle{
                model.update{copy(panel=Panel.RegisterImport,english=false,dark=true)}
                assertTrue(model.prepareImport(Panel.RegisterImport))
                model.completeImport(model.state.value.importRequest!!,slow)
            }
            ui.waitUntil(20000){entered.get()}
            val old=requireNotNull(model.state.value.readingImport)
            ui.onNodeWithTag("cancel-read").assertIsDisplayed()
            capture("register-reading-id-390",dialog=true)
            ui.onNodeWithTag("cancel-read").performClick()
            assertFalse(model.state.value.saving)
            assertNull(model.state.value.register.preview)
            assertSame(book,model.state.value.ledger)
            ui.runOnIdle{
                assertTrue(model.prepareImport(Panel.RegisterImport))
                model.completeImport(model.state.value.importRequest!!,fresh)
                model.cancelDocumentRead(old)
            }
            ui.waitUntil(20000){!ui.activity.model.state.value.saving}
            assertFalse(closed.get())
            val preview=requireNotNull(model.state.value.register.preview)
            assertEquals(-6400L,preview.total)
            gate.countDown()
            ui.waitUntil(20000){closed.get()}
            assertEquals(0,staleReads.get())
            ui.runOnIdle{
                assertSame(preview,model.state.value.register.preview)
                assertSame(book,model.state.value.ledger)
            }
        }finally{gate.countDown()}
    }

    @Test fun documentCallbacksAreScopedAcrossEveryImportAndConsumedBeforeReading(){
        start()
        val model=ui.activity.model
        val original=model.state.value.ledger!!
        val book=original.savePortfolio(Portfolio("scope-p","Uji dokumen"))
        val resolver=org.robolectric.Shadows.shadowOf(ui.activity.application.contentResolver)
        val uri=android.net.Uri.parse("content://lajur.test/document/register")
        val count=java.util.concurrent.atomic.AtomicInteger()
        val text="Account,Date,Payee,Outflow,Inflow\nTes (IDR),"+book.asOf.minusDays(1)+",Belanja,12000,0"
        resolver.registerInputStreamSupplier(uri){
            count.incrementAndGet()
            java.io.ByteArrayInputStream(text.toByteArray())
        }
        ui.runOnIdle{
            for(panel in listOf(Panel.CsvImport,Panel.PortfolioImport,Panel.MoneyImport,Panel.StatementImport,Panel.RegisterImport)){
                model.update{copy(panel=panel,ledger=book,portfolioId="scope-p",english=false,dark=true)}
                assertTrue(model.prepareImport(panel))
                val old=model.state.value.importRequest!!
                assertFalse(model.prepareImport(panel))
                assertFalse(old.matches(model.state.value.copy(ledger=book.copy())))
                model.completeImport(old,null)
                assertFalse(model.state.value.saving)
                assertTrue(model.prepareImport(panel))
                val fresh=model.state.value.importRequest!!
                model.completeImport(old,uri)
                model.completeImport(old,null,launchFailed=true)
                assertSame(fresh,model.state.value.importRequest)
                assertEquals(0,count.get())
                model.completeImport(fresh,android.net.Uri.parse("file:///denied"))
                assertFalse(model.state.value.saving)
                assertNull(model.state.value.importRequest)
                assertSame(book,model.state.value.ledger)
                assertTrue(model.prepareImport(panel))
                model.completeImport(model.state.value.importRequest!!,null,launchFailed=true)
                assertFalse(model.state.value.saving)
            }
            assertTrue(model.prepareImport(Panel.RegisterImport))
            val selected=model.state.value.importRequest!!
            model.completeImport(selected,uri)
            model.completeImport(selected,uri)
        }
        ui.waitUntil(20000){!ui.activity.model.state.value.saving}
        assertEquals(1,count.get())
        assertEquals(-12000L,model.state.value.register.preview!!.total)
        assertNull(model.state.value.importRequest)
        assertSame(book,model.state.value.ledger)
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
    }

    @Test fun registerConsentCannotSurviveRetoggleReparseOrDestinationChange(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val text="Account,Date,Payee,Outflow,Inflow\nDana (IDR),"+book.asOf.minusDays(1)+",Bus,1000,0"
        val first=book.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        val fresh=book.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        ui.runOnIdle{
            model.update{copy(panel=Panel.RegisterImport,register=RegisterWizard(preview=first),registerConsent=null)}
            model.confirmRegister(first,null)
            val old=model.state.value.registerConsent!!
            model.confirmRegister(first,old)
            model.confirmRegister(first,null)
            val latest=model.state.value.registerConsent!!
            model.commitRegister(old)
            assertFalse(model.state.value.saving)
            model.update{copy(register=RegisterWizard(preview=fresh),registerConsent=null)}
            model.confirmRegister(fresh,null)
            model.commitRegister(latest)
            assertFalse(model.state.value.saving)
            val valid=model.state.value.registerConsent!!
            model.update{copy(registerDateOrder=CsvDateOrder.MonthFirst)}
            model.commitRegister(valid)
            assertFalse(model.state.value.saving)
            assertSame(book,model.state.value.ledger)
        }
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun migratedRegisterWarnsBeforeAnySecondWriteAtLargeType(){
        start()
        val activity=ui.activity
        val model=activity.model
        val book=model.state.value.ledger!!
        val date=book.asOf.minusDays(1)
        val head="Account,Date,Payee,Outflow,Inflow\n"
        val x="Dana (IDR),"+date+",Bus,1000,0"
        val y="Dana (IDR),"+date+",Kopi,5000,0"
        val first=book.previewRegister(head+x+"\n"+y,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        val next=book.importRegister(first,true,"host").first
        val repeat=next.previewRegister(head+y+"\n"+x,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        ui.runOnIdle{
            model.update{copy(panel=Panel.RegisterImport,ledger=next,english=false,dark=true,
                register=RegisterWizard(preview=repeat),registerConsent=null)}
            activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
        }
        val note=ui.onNodeWithTag("register-blocked").assertIsDisplayed().assertTextContains("sudah diimpor",substring=true)
        val action=ui.onNodeWithTag("register-commit").assertIsDisplayed().assertIsNotEnabled()
        ui.onNodeWithTag("register-confirm").assertDoesNotExist()
        assertTrue(note.fetchSemanticsNode().boundsInRoot.bottom<=action.fetchSemanticsNode().boundsInRoot.top)
        capture("register-replay-150-id-320",dialog=true)
        assertSame(next,model.state.value.ledger)
    }

    @Test fun registerRetryAfterShortWriteSavesOneCopyAndUndoSurvivesColdRead(){
        val activity=ui.activity
        val path=File(activity.cacheDir,"import-write-"+java.util.UUID.randomUUID())
        val secret=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        fun disk()=AtomicBookStore(android.util.AtomicFile(path),{secret},{error("never erase")})
        val before=emptySession(java.time.LocalDateTime.now()).copy(english=false,dark=false).committedBook()!!
        val writes=java.util.concurrent.atomic.AtomicInteger()
        val broken=object:BookStore by disk(){
            override fun save(book:LocalBook){
                when(writes.incrementAndGet()){
                    1->AtomicBookStore(android.util.AtomicFile(path),{secret},{}) { out,bytes ->
                        out.write(bytes,0,bytes.size/2)
                        throw java.io.IOException("synthetic short write")
                    }.save(book)
                    2->{disk().save(book);throw java.io.IOException("synthetic lost acknowledgement")}
                    else->disk().save(book)
                }
            }
        }
        disk().save(before)
        val bytes=path.readBytes()
        val model=ui.runOnIdle{
            LabModel(activity.application,BookGate().connect(broken)).also { owner->
                activity.setContent { androidx.compose.runtime.key(owner) { LabApp(owner) } }
            }
        }
        try {
            ui.waitUntil(20000){ui.runOnIdle{model.storage.includes(model.state.value)}}
            val original=model.state.value.ledger!!
            val text="Account,Date,Payee,Outflow,Inflow\nDana (IDR),"+original.asOf.minusDays(1)+",Bus,12000,0"
            ui.runOnIdle{
                model.update{copy(panel=Panel.RegisterImport)}
                model.pasteRegister(text)
            }
            ui.waitUntil(20000){ui.runOnIdle{model.state.value.register.preview?.ready==true}}
            ui.onNodeWithTag("register-confirm").performClick()
            ui.onNodeWithTag("register-commit").performClick()
            ui.waitUntil(20000){ui.runOnIdle{model.storage.state.value==DiskStatus.WriteFailed}}
            ui.onNodeWithTag("import-storage-warning").assertIsDisplayed()
            ui.onNodeWithTag("import-stored").assertDoesNotExist()
            assertArrayEquals(bytes,path.readBytes())
            assertEquals(before,disk().read())
            assertEquals(1,model.state.value.ledger!!.entries.size)
            capture("register-storage-retry-light-id-390",dialog=true)
            ui.onNodeWithTag("import-storage-retry").performClick()
            ui.waitUntil(20000){ui.runOnIdle{model.storage.includes(model.state.value)}}
            ui.onNodeWithTag("import-stored").assertIsDisplayed()
            ui.onNodeWithTag("import-storage-retry").assertDoesNotExist()
            assertEquals(2,writes.get())
            val reopened=disk().read()!!.session().ledger!!
            assertEquals(-12000L,reopened.entries.single().signed)
            assertTrue(reopened.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst).replay)
            ui.onNodeWithTag("register-undo").performScrollTo().performClick()
            ui.waitUntil(20000){ui.runOnIdle{model.state.value.panel==null && model.storage.includes(model.state.value)}}
            val restored=disk().read()!!.session().ledger!!
            assertEquals(original.balances,restored.balances)
            assertTrue(restored.entries.isEmpty())
            assertTrue(restored.catalog.registerFingerprints.isEmpty())
            assertTrue(restored.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst).ready)
            assertEquals(3,writes.get())
        } finally {
            ui.runOnIdle { model.viewModelScope.cancel() }
            android.util.AtomicFile(path).delete()
        }
    }

    @Test fun importConflictCannotOfferRetryAgainstAReplacedCopy(){
        val activity=ui.activity
        val before=emptySession(java.time.LocalDateTime.now()).copy(english=false,dark=true).committedBook()!!
        val changed=before.copy(english=true)
        val writes=java.util.concurrent.atomic.AtomicInteger(0)
        val current=java.util.concurrent.atomic.AtomicReference(before)
        val store=object:BookStore {
            override fun read()=current.get()
            override fun save(book:LocalBook){writes.incrementAndGet();current.set(book)}
            override fun remove(){error("unexpected removal")}
        }
        val model=ui.runOnIdle{
            LabModel(activity.application,BookGate().connect(store)).also{owner->
                activity.setContent { androidx.compose.runtime.key(owner){LabApp(owner)} }
            }
        }
        try {
            ui.waitUntil(20000){ui.runOnIdle{model.storage.includes(model.state.value)}}
            val book=model.state.value.ledger!!
            val text="Account,Date,Payee,Outflow,Inflow\nCash (IDR),"+book.asOf.minusDays(1)+",Bus,4000,0"
            val preview=book.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
            ui.runOnIdle{
                model.update{copy(panel=Panel.RegisterImport,register=RegisterWizard(preview=preview))}
                model.confirmRegister(preview,null)
                current.set(changed)
                model.commitRegister(model.state.value.registerConsent!!)
            }
            ui.waitUntil(20000){ui.runOnIdle{model.storage.state.value==DiskStatus.Changed}}
            ui.onNodeWithTag("import-storage-warning").assertIsDisplayed()
            ui.onNodeWithTag("import-storage-retry").assertDoesNotExist()
            ui.onNodeWithTag("import-stored").assertDoesNotExist()
            ui.runOnIdle { model.storage.enable();model.storage.remove() }
            assertEquals(DiskStatus.Changed,model.storage.state.value)
            assertEquals(0,writes.get())
            assertSame(changed,current.get())
            assertEquals(-4000L,model.state.value.ledger!!.entries.single().signed)
        } finally { ui.runOnIdle { model.viewModelScope.cancel() } }
    }

    @Test fun temporaryRegisterNeverPromisesDeviceStorage(){
        val model=ui.activity.model
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.firstRun}}
        ui.runOnIdle{model.chooseBook(false)}
        val initial=model.state.value.ledger!!
        val text="Account,Date,Payee,Outflow,Inflow\nCash,"+initial.asOf.minusDays(1)+",Bus,4000,0"
        val preview=initial.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        ui.runOnIdle{
            model.update{copy(panel=Panel.RegisterImport,register=RegisterWizard(preview=preview),english=false)}
        }
        ui.onNodeWithText("Semua nominal",substring=true,useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
        ui.onNodeWithTag("register-confirm").performClick()
        ui.onNodeWithTag("register-commit").performClick()
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.register.result!=null}}
        ui.onNodeWithTag("import-temporary").assertIsDisplayed()
        ui.onNodeWithTag("import-stored").assertDoesNotExist()
        ui.onNodeWithTag("import-storage-retry").assertDoesNotExist()
        assertEquals(DiskStatus.Off,model.storage.state.value)
        ui.onNodeWithTag("register-undo").performScrollTo().performClick()
        assertSame(initial,model.state.value.ledger)
    }

    @Test fun checkingAnAmbiguousDateRecomputesThePreviewAndRetiresTheOldApproval(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val text="Account,Date,Payee,Outflow,Inflow\nTunai (IDR),03/04/2026,Bus,7000,0"
        ui.runOnIdle{
            model.update{copy(panel=Panel.RegisterImport,english=false,dark=true)}
            model.pasteRegister(text)
        }
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.register.preview!=null}}
        val first=model.state.value.register
        assertTrue(first.preview!!.ready)
        assertEquals(java.time.LocalDate.of(2026,4,3),first.preview!!.firstDate)
        ui.onNodeWithTag("register-date-reading").assertTextContains("3 Apr 2026",substring=true)
        ui.onNodeWithTag("register-confirm").performClick()
        val approved=model.state.value.registerConsent!!
        ui.onNodeWithTag("register-switch-date").performScrollTo().performClick()
        ui.onNodeWithTag("register-date-reading").assertTextContains("4 Mar 2026",substring=true)
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
        val next=model.state.value.register
        assertSame(first.alternate,next.preview)
        assertNotEquals(first.preview!!.fingerprint,next.preview!!.fingerprint)
        assertEquals(CsvDateOrder.MonthFirst,model.state.value.registerDateOrder)
        ui.runOnIdle{
            model.switchRegisterDates(first)
            model.commitRegister(approved)
            assertSame(next,model.state.value.register)
            assertSame(book,model.state.value.ledger)
            assertNull(model.state.value.registerConsent)
            assertFalse(model.state.value.saving)
        }
        capture("register-date-review-id-390",dialog=true)
        ui.onNodeWithTag("register-switch-date").performScrollTo().performClick()
        assertSame(first.preview,model.state.value.register.preview)
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
    }

    private fun readyRegisterForReview(book:Ledger):RegisterPreview {
        val d=book.asOf.minusDays(1)
        val text="Account,Date,Payee,Outflow,Inflow,Memo\n"+
            "Tunai (IDR),$d,Kedai Kopi,18000,0,Es kopi susu\n"+
            "Jago (IDR),$d,Gaji,0,2500000,\n"+
            "Jago (IDR),$d,Transfer : Tunai (IDR),200000,0,Tarik tunai\n"+
            "Tunai (IDR),$d,Transfer : Jago (IDR),0,200000,ATM\n"+
            "Tunai (IDR),$d,Bus,5000,0,"
        return book.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
    }

    @Test fun registerDrillDownFiltersBothLegsAndForgetsConsentWithoutChangingTheLedger(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val p=readyRegisterForReview(book)
        ui.runOnIdle{model.update{copy(panel=Panel.RegisterImport,english=false,dark=false,register=RegisterWizard(preview=p))}}
        ui.onNodeWithTag("register-confirm").performClick()
        val prior=model.state.value.registerConsent!!
        ui.onNodeWithTag("register-details").performScrollTo().assertIsDisplayed().performClick()
        ui.onNodeWithTag("register-commit").assertDoesNotExist()
        ui.onNodeWithTag("register-search").assertIsDisplayed()
        ui.onNodeWithTag("register-count").assertTextContains("4 dari 4")
        ui.onNodeWithTag("register-row-1").performClick()
        ui.onNodeWithText("Es kopi susu",useUnmergedTree=true).assertIsDisplayed()
        capture("register-items-light-id-390",dialog=true)
        ui.onNodeWithTag("register-search").performTextReplacement("#4")
        ui.onNodeWithTag("register-count").assertTextContains("1 dari 4")
        ui.onNodeWithTag("register-row-3").assertIsDisplayed()
        ui.onNodeWithTag("register-row-4").assertDoesNotExist()
        ui.onNodeWithTag("register-kind-Expense").performScrollTo().performClick()
        ui.onNodeWithTag("register-no-match").assertIsDisplayed()
        ui.onNodeWithTag("register-search-clear").performClick()
        ui.onNodeWithTag("register-count").assertTextContains("2 dari 4")
        ui.runOnIdle{
            model.commitRegister(prior)
            model.confirmRegister(p,null)
            assertNull(model.state.value.registerConsent)
            assertSame(book,model.state.value.ledger)
        }
        ui.onNodeWithTag("register-summary").performClick()
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
        ui.runOnIdle{
            model.commitRegister(prior)
            assertSame(book,model.state.value.ledger)
            assertFalse(model.state.value.saving)
            assertSame(p,model.state.value.register.preview)
        }
        ui.onNodeWithTag("register-confirm").performClick()
        ui.onNodeWithTag("register-commit").performClick()
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.register.result!=null}}
        assertEquals(2477000L,model.state.value.register.result!!.total)
        assertEquals(1,model.state.value.register.result!!.transfers)
        assertEquals(3,model.state.value.register.result!!.transactions)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun smallRegisterCanInspectOneTransferAndReturnWithSystemBack(){
        start()
        val activity=ui.activity
        val model=activity.model
        val book=model.state.value.ledger!!
        val p=readyRegisterForReview(book)
        ui.runOnIdle{
            model.update{copy(panel=Panel.RegisterImport,english=false,dark=true,register=RegisterWizard(preview=p))}
            activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
        }
        ui.onNodeWithTag("register-details").performScrollTo().performClick()
        ui.onNodeWithTag("register-search").performTextReplacement("ATM")
        ui.onNodeWithTag("register-row-3").assertIsDisplayed()
        ui.onNodeWithTag("register-summary").assertIsDisplayed()
        assertTrue(bounds("register-list").bottom<=bounds("register-summary").top)
        ui.onNodeWithTag("register-picker").assertIsDisplayed().performClick()
        ui.onNodeWithTag("register-kind-Transfer").performScrollTo().performClick()
        ui.onNodeWithTag("register-options").assertDoesNotExist()
        ui.onNodeWithTag("register-count").assertTextContains("1 dari 4")
        ui.onNodeWithTag("register-search").assertTextContains("ATM")
        ui.onNodeWithTag("register-row-3").assertIsDisplayed()
        capture("register-pair-large-id-320",dialog=true)
        ui.runOnIdle{model.update{back()}}
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
        assertSame(p,model.state.value.register.preview)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun providerDeadlineRestoresInputEvenWhenOpenIgnoresCancellation(){
        val activity=ui.activity
        val timer=kotlinx.coroutines.CompletableDeferred<Unit>()
        val store=object:BookStore{
            override fun read():LocalBook?=null
            override fun save(book:LocalBook){error("no writes")}
            override fun remove(){error("no delete")}
        }
        val model=ui.runOnIdle{
            LabModel(activity.application,store){timer.await()}.also{owner->
                activity.setContent{androidx.compose.runtime.key(owner){LabApp(owner)}}
            }
        }
        val entered=java.util.concurrent.atomic.AtomicBoolean()
        val release=java.util.concurrent.CountDownLatch(1)
        val closes=java.util.concurrent.atomic.AtomicInteger()
        val reads=java.util.concurrent.atomic.AtomicInteger()
        val uri=android.net.Uri.parse("content://lajur.test/document/deadline")
        org.robolectric.Shadows.shadowOf(activity.application.contentResolver).registerInputStreamSupplier(uri){
            entered.set(true)
            while(release.count>0){
                try{release.await(45,java.util.concurrent.TimeUnit.SECONDS);break}catch(_:InterruptedException){}
            }
            object:java.io.ByteArrayInputStream(byteArrayOf()){
                override fun read(b:ByteArray,off:Int,len:Int):Int{reads.incrementAndGet();return -1}
                override fun close(){closes.incrementAndGet()}
            }
        }
        try {
            ui.waitUntil(20000){ui.runOnIdle{model.state.value.firstRun}}
            ui.runOnIdle{
                model.chooseBook(false)
                model.update{copy(panel=Panel.RegisterImport,english=false,dark=false)}
                assertTrue(model.prepareImport(Panel.RegisterImport))
                model.completeImport(model.state.value.importRequest!!,uri)
            }
            val book=model.state.value.ledger!!
            ui.waitUntil(20000){entered.get()}
            timer.complete(Unit)
            ui.waitUntil(20000){ui.runOnIdle{model.state.value.documentTimedOut}}
            ui.onNodeWithTag("document-timeout").assertIsDisplayed()
            ui.onNodeWithTag("register-file").assertIsEnabled()
            ui.onNodeWithTag("cancel-read").assertDoesNotExist()
            ui.onNodeWithTag("import-use-text").performScrollTo().performClick()
            ui.onNodeWithTag("document-timeout").assertDoesNotExist()
            val txt="Account,Date,Payee,Outflow,Inflow\nCash (IDR),"+book.asOf.minusDays(1)+",Bus,6000,0"
            ui.onNodeWithTag("register-paste").performTextReplacement(txt)
            ui.onNodeWithTag("register-read").performClick()
            ui.waitUntil(20000){ui.runOnIdle{model.state.value.register.preview?.ready==true}}
            val p=model.state.value.register.preview!!
            assertEquals(-6000L,p.total)
            release.countDown()
            ui.waitUntil(20000){ui.runOnIdle{closes.get()==1 && model.idleDocumentReaders()}}
            assertEquals(0,reads.get())
            assertSame(book,model.state.value.ledger)
            assertSame(p,model.state.value.register.preview)
        } finally {release.countDown();ui.runOnIdle{model.viewModelScope.cancel()}}
    }

    @Test fun pendingCloseRetainsAdmissionUntilBothSidesHaveFinished(){
        for(workerFirst in listOf(false,true)){
            var slots=0
            var closes=0
            val owner=DocumentStream{slots++}
            val scheduled=mutableListOf<Runnable>()
            val executor=java.util.concurrent.Executor{scheduled.add(it)}
            owner.consume(object:java.io.ByteArrayInputStream(byteArrayOf()){
                override fun close(){closes++;throw java.io.IOException("retired close")}
            }){
                owner.closeAsync(executor)
                owner.closeAsync(executor)
            }
            assertEquals(1,scheduled.size)
            if(workerFirst)owner.workerFinished() else scheduled.single().run()
            assertEquals(0,slots)
            if(workerFirst)scheduled.single().run() else owner.workerFinished()
            owner.workerFinished()
            assertEquals(1,slots)
            assertEquals(1,closes)
        }
    }

    @Test fun registerCompletionCannotUndoAnotherBookOrCloseTheWrongScreen(){
        start()
        val model=ui.activity.model
        val before=model.state.value.ledger!!
        val text="Account,Date,Payee,Outflow,Inflow\nDana (IDR),"+before.asOf.minusDays(1)+",Bus,12000,0"
        val preview=before.previewRegister(text,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        val (after,result)=before.importRegister(preview,true,"undo")
        val wizard=RegisterWizard(result=result,undo=RegisterUndo(before,after))
        ui.runOnIdle{
            model.update{copy(panel=Panel.RegisterImport,register=wizard,ledger=after,undoLedger=before,saved=true)}
            model.finishRegister(wizard.copy(),true)
            assertSame(after,model.state.value.ledger)
            val replacement=after.copy(asOfTime=after.asOfTime.minusMinutes(1))
            model.update{copy(ledger=replacement)}
            model.finishRegister(wizard,true)
            assertSame(replacement,model.state.value.ledger)
            model.update{copy(ledger=after,panel=Panel.DataImport)}
            model.finishRegister(wizard,false)
            assertEquals(Panel.DataImport,model.state.value.panel)
            model.update{copy(panel=Panel.RegisterImport)}
        }
        ui.onNodeWithTag("register-undo").performScrollTo().performClick()
        assertSame(before,model.state.value.ledger)
        assertNull(model.state.value.undoLedger)
        assertNull(model.state.value.panel)
        ui.runOnIdle{
            model.update{copy(ledger=after,undoLedger=before,saved=true)}
            model.finishRegister(wizard,true)
            assertSame(after,model.state.value.ledger)
            assertSame(before,model.state.value.undoLedger)
        }
    }

    @Test fun ambiguousRegisterExplainsHowToCorrectTheExactPastedRow(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val text="Account,Date,Payee,Outflow,Inflow\nDana (IDR),"+book.asOf.minusDays(1)+",Bus,12.000,0"
        ui.runOnIdle{model.update{copy(panel=Panel.RegisterImport,english=false,dark=false)}}
        ui.onNodeWithTag("import-use-text").performClick()
        ui.onNodeWithTag("register-paste").performTextReplacement(text)
        ui.onNodeWithTag("register-read").performClick()
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.register.preview!=null}}
        ui.onNodeWithText("Pemisah angka",substring=true,useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
        capture("register-amount-light-id-390",dialog=true)
        ui.onNodeWithTag("register-retry").performClick()
        ui.onNodeWithTag("register-paste").assertTextContains(text).performTextReplacement(text.replace("12.000","12000"))
        ui.onNodeWithTag("register-read").performClick()
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.register.preview?.ready==true}}
        ui.onNodeWithTag("register-period").assertExists()
        assertEquals(-12000L,model.state.value.register.preview!!.total)
        ui.onNodeWithTag("register-commit").assertIsNotEnabled()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun ynabRegisterCreatesNewAccountAndKeepsExistingBalances(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.DataImport)}}
        ui.onNodeWithTag("import-ynab").performClick()
        ui.onNodeWithTag("date-order-DayFirst").assertIsSelected()
        ui.onNodeWithText("Hari dulu",useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithText("12/31/2026",useUnmergedTree=true).assertIsDisplayed()
        capture("ynab-register-upload-id-390",dialog=true)
        ui.runOnIdle{ui.activity.model.pasteRegister("Account,Date,Payee,Outflow,Inflow\nUji (IDR),"+original.asOf.minusDays(1)+",Starting Balance,0,100000\nUji (IDR),"+original.asOf+",Warung,5000,0")}
        ui.waitUntil(20000){ui.activity.model.state.value.register.preview!=null}
        ui.onNodeWithTag("register-confirm").assertIsDisplayed().performClick()
        capture("ynab-register-review-id-390",dialog=true)
        ui.onNodeWithTag("register-commit").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.register.result!=null}
        val l=ui.activity.model.state.value.ledger!!
        val a=l.accounts.single{it.name=="YNAB · Uji (IDR)"}
        assertEquals(95000L,l.balances.getValue(a));assertTrue(original.accounts.all{l.balances[it]==original.balances[it]})
        capture("ynab-register-done-id-390",dialog=true)
        ui.onNodeWithTag("register-done").performClick()
        assertEquals(Tab.Accounts,ui.activity.model.state.value.tab)
        assertNull(ui.activity.model.state.value.panel)
        assertSame(l,ui.activity.model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
    fun newBookStartsWithPrivateSharingAndOnlyCreatesBudgetOnSave() {
        val model=ui.activity.model
        ui.waitUntil(20000){model.state.value.firstRun}
        ui.runOnIdle { model.chooseBook(false);model.update{copy(panel=Panel.SharedWithMe,english=false)} }
        val original=model.state.value.ledger!!
        assertEquals(emptySharing(),model.state.value.sharingLab)
        ui.onNodeWithTag("share-review-invite-house").assertDoesNotExist()
        capture("private-inbox-id-390",dialog=true)
        ui.onNodeWithTag("sharing-household").assertIsDisplayed().performClick()
        ui.onNodeWithTag("house-invite-email").assertExists()
        capture("private-household-id-390",dialog=true)
        ui.runOnIdle { model.update { copy(panel=Panel.Budget) } }
        ui.onNodeWithTag("budget-create").assertIsDisplayed()
        capture("monthly-start-id-390",dialog=true)
        ui.onNodeWithTag("budget-create").performClick()
        ui.onNodeWithTag("budget-line-save").assertIsNotEnabled()
        val cancelled=requireNotNull(model.state.value.selectedBudgetLineId)
        ui.onNodeWithTag("budget-category-food").performScrollTo().performClick()
        ui.onNodeWithTag("budget-category-food").assertIsOn().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Checkbox))
        ui.onNodeWithTag("budget-line-save").assertIsDisplayed().assertIsEnabled()
        ui.runOnIdle { model.update { back() } }
        ui.onNodeWithTag("budget-create").assertIsDisplayed()
        assertSame(original,model.state.value.ledger)
        ui.onNodeWithTag("budget-create").performClick()
        ui.onNodeWithTag("budget-line-save").assertIsNotEnabled()
        val live=requireNotNull(model.state.value.selectedBudgetLineId)
        assertNotEquals(cancelled,live)
        ui.runOnIdle {
            model.applyBudget(BudgetChange.SaveLine(cancelled,"Cancelled",setOf("food"),null,true,
                java.time.YearMonth.from(original.asOf)),original)
            assertFalse(model.state.value.saving)
            assertSame(original,model.state.value.ledger)
        }
        ui.onNodeWithTag("budget-first-amount").performScrollTo().performTextReplacement("200000")
        ui.onNodeWithTag("budget-category-food").performScrollTo().assertIsOff().performClick()
        ui.onNodeWithTag("budget-category-food").assertIsOn().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Checkbox))
        ui.onNodeWithTag("budget-line-save").assertIsEnabled().assertIsDisplayed()
        capture("monthly-category-id-390",dialog=true)
        ui.onNodeWithTag("budget-line-save").performClick()
        fun awaitDetail() {
            ui.waitForIdle()
            ui.waitUntil(20000){ui.runOnIdle{!model.state.value.saving}}
            val state=model.state.value
            assertEquals("budget issue ${state.budgetIssue}, clock ${state.clockConflict}", Panel.BudgetLineDetail,state.panel)
            assertEquals(live,state.selectedBudgetLineId)
        }
        awaitDetail()
        assertEquals(200000L,model.state.value.ledger!!.catalog.budget!!.lines.single().assigned)
        ui.onNodeWithTag("budget-assign").assertIsDisplayed().performClick()
        ui.onNodeWithTag("budget-assign-amount").performTextReplacement("250000")
        ui.onNodeWithTag("budget-assign-save").assertIsDisplayed().assertIsEnabled().performClick()
        awaitDetail()
        capture("monthly-limit-id-390",dialog=true)
        ui.runOnIdle { model.update { back() } }
        ui.onNodeWithTag("budget-compare").assertExists()
        capture("monthly-summary-id-390",dialog=true)
        val saved=model.state.value.ledger!!
        assertEquals(250000L,saved.catalog.budget!!.lines.single().assigned)
        assertTrue(saved.entries.isEmpty())
        assertEquals(original.balances,saved.balances)
        assertEquals(DiskStatus.Off,model.storage.state.value)
    }

    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
    fun carryForwardRequiresConfirmationAndKeepsTheFirstWalletActions() {
        val model=ui.activity.model
        ui.waitUntil(20000){model.state.value.firstRun}
        val start=java.time.LocalDateTime.of(2026,12,31,23,59)
        val first=emptySession(start)
        val original=first.ledger!!.changeBudget(BudgetChange.SaveLine("demo-line","Makan & minum",setOf("food"),null,true,
            java.time.YearMonth.from(start),250000L))
        ui.runOnIdle {
            model.chooseBook(false)
            model.update { first.copy(ledger=original,english=false) }
        }
        ui.onNodeWithTag("first-storage").assertIsDisplayed()
        ui.onNodeWithTag("first-entry").assertIsDisplayed()
        ui.onNodeWithTag("first-budget").assertIsDisplayed()
        capture("period-wallet-id-390")
        ui.onNodeWithTag("first-storage").performClick()
        ui.onNodeWithTag("storage-choice").assertIsDisplayed()
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        ui.runOnIdle { model.refreshClock(start.plusMinutes(1)) }
        ui.onNodeWithTag("first-budget").performClick()
        ui.onNodeWithTag("budget-next").assertIsDisplayed()
        capture("period-offer-id-390",dialog=true)
        ui.onNodeWithTag("budget-next").performClick()
        ui.onNodeWithTag("budget-next-cancel").assertIsDisplayed().performClick()
        ui.onNodeWithTag("budget-next").assertIsDisplayed()
        assertTrue(model.state.value.ledger!!.catalog.budgetHistory.isEmpty())
        ui.onNodeWithTag("budget-next").performClick()
        capture("period-review-id-390",dialog=true)
        ui.onNodeWithTag("budget-rename").assertDoesNotExist()
        ui.runOnIdle { model.update { copy(dark=false) } }
        capture("period-light-id-390",dialog=true)
        ui.runOnIdle { model.update { copy(english=true) } }
        capture("period-light-en-390",dialog=true)
        ui.runOnIdle { model.update { copy(english=false,dark=true) } }
        ui.onNodeWithTag("budget-next-confirm").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        ui.waitForIdle()
        ui.waitUntil(20000){ui.runOnIdle{!model.state.value.saving}}
        val after=model.state.value
        assertNull("period submission rejected",after.budgetIssue)
        assertEquals(Panel.Budget,after.panel)
        assertEquals(java.time.LocalDate.of(2027,1,1),after.ledger!!.asOf)
        assertEquals(1,after.ledger!!.catalog.budgetHistory.size)
        ui.onNodeWithTag("budget-next").assertDoesNotExist()
        ui.onNodeWithTag("history-monthly-2026-12").performScrollTo().performClick()
        ui.onNodeWithTag("history-line-demo-line").performScrollTo().assertIsDisplayed()
        capture("period-history-id-390",dialog=true)
        val result=model.state.value.ledger!!
        assertEquals(original.catalog.budget,result.catalog.budgetHistory.single())
        assertEquals(original.balances,result.balances)
        assertTrue(result.entries.isEmpty())
        assertEquals(DiskStatus.Off,model.storage.state.value)
    }


    @Test @Config(sdk=[36])
    fun unpublishedFirstArchiveNeverReplacesV1EvenWithACompleteCiphertext() {
        val path=File(ui.activity.cacheDir,"unpublished-"+java.util.UUID.randomUUID())
        val file=android.util.AtomicFile(path)
        val secret=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        fun reopen()=AtomicBookStore(android.util.AtomicFile(path),{secret},{})
        val whenSaved=java.time.LocalDateTime.of(2026,12,31,23,59)
        val start=emptySession(whenSaved)
        val plan=start.ledger!!.changeBudget(BudgetChange.SaveLine("old","Food",setOf("food"),null,true,
            java.time.YearMonth.from(whenSaved),250000L))
        val previous=start.copy(ledger=plan)
        val v1=previous.committedBook()!!
        val january=previous.atLocalTime(whenSaved.plusMinutes(1))
        val next=january.ledger!!.changeBudget(BudgetChange.NextMonth("monthly-2026-12",java.time.YearMonth.of(2027,1)))
        val v2=january.copy(ledger=next).committedBook()!!
        try {
            reopen().save(v1)
            val original=path.readBytes()
            val candidate=BookCodec.seal(v2,secret)
            for(length in listOf(0,1,candidate.size/2,candidate.size-1,candidate.size)) {
                file.startWrite().use { it.write(candidate,0,length);it.fd.sync() }
                assertEquals(v1,reopen().read())
                assertArrayEquals(original,path.readBytes())
            }
            val out=file.startWrite()
            out.write(candidate)
            out.fd.sync()
            file.finishWrite(out)
            assertEquals(v2,reopen().read())
            assertEquals(plan.catalog.budget,reopen().read()!!.catalog.budgetHistory.single())
            assertArrayEquals(candidate,path.readBytes())
        } finally { file.delete() }
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w390dp-h844dp-port-notnight-mdpi")
    fun savedPeriodSurvivesShortWriteRetryLostAcknowledgementAndColdOpen() {
        val path=File(ui.activity.cacheDir,"first-archive-"+java.util.UUID.randomUUID())
        val secret=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        fun disk()=AtomicBookStore(android.util.AtomicFile(path),{secret},{})
        val prior=java.time.LocalDateTime.now().minusMonths(1).withDayOfMonth(1)
        val first=emptySession(prior)
        val plan=first.ledger!!.changeBudget(BudgetChange.SaveLine("saved","Makan & minum",setOf("food"),
            null,true,java.time.YearMonth.from(prior),250000L))
        val book=first.copy(ledger=plan,english=false,dark=false).committedBook()!!
        val writes=java.util.concurrent.atomic.AtomicInteger()
        val broken=object : BookStore by disk() {
            override fun save(book:LocalBook) {
                if(writes.incrementAndGet()==1){
                    AtomicBookStore(android.util.AtomicFile(path),{secret},{}) { out,bytes ->
                        out.write(bytes,0,bytes.size/2)
                        throw java.io.IOException("synthetic full disk")
                    }.save(book)
                } else {
                    disk().save(book)
                    throw java.io.IOException("synthetic acknowledgement loss after rename")
                }
            }
        }
        val activity=ui.activity
        val models=mutableListOf<LabModel>()
        fun mount(store:BookStore,gate:BookGate=BookGate())=ui.runOnIdle {
            val model=LabModel(activity.application,gate.connect(store))
            models.add(model)
            activity.setContent { androidx.compose.runtime.key(model) { LabApp(model) } }
            model
        }
        try {
            disk().save(book)
            val bytes=path.readBytes()
            assertEquals(1,book.version)
            val model=mount(broken)
            ui.waitUntil(20000){ui.runOnIdle { model.storage.includes(model.state.value) }}
            ui.onNodeWithTag("first-budget").performScrollTo().performClick()
            repeat(2) {
                ui.onNodeWithTag("budget-next").performScrollTo().performClick()
                ui.onNodeWithTag("budget-next-cancel").performScrollTo().performClick()
            }
            assertEquals(0,writes.get())
            assertArrayEquals(bytes,path.readBytes())
            ui.onNodeWithTag("budget-next").performScrollTo().performClick()
            ui.onNodeWithTag("budget-format-warning").assertIsDisplayed()
            ui.onNodeWithTag("budget-next-confirm").performScrollTo().performClick()
            ui.waitUntil(20000){ui.runOnIdle { model.storage.state.value==DiskStatus.WriteFailed }}
            assertEquals(book,disk().read())
            assertArrayEquals(bytes,path.readBytes())
            assertFalse(model.storage.includes(model.state.value))
            assertEquals(1,model.state.value.ledger!!.catalog.budgetHistory.size)
            ui.onNodeWithTag("budget-disk-error").assertIsDisplayed()
            ui.onNodeWithTag("budget-next-confirm").assertDoesNotExist()
            capture("period-retry-id-390",dialog=true)
            ui.onNodeWithTag("budget-disk-retry").performScrollTo().assertIsEnabled().performClick()
            ui.waitUntil(20000){ui.runOnIdle { model.storage.includes(model.state.value) }}
            ui.onNodeWithTag("budget-disk-error").assertDoesNotExist()
            val published=path.readBytes()
            assertEquals(2,writes.get())
            assertEquals(2,disk().read()!!.version)
            assertEquals(model.state.value.committedBook(),disk().read())
            ui.runOnIdle { model.viewModelScope.cancel() }
            val unavailable=AtomicBookStore(android.util.AtomicFile(path),{error("key locked")},{})
            val locked=mount(unavailable)
            ui.waitUntil(20000){ui.runOnIdle { locked.storage.state.value==DiskStatus.ReadFailed }}
            assertNull(locked.state.value.ledger)
            ui.onNodeWithTag("start-empty").assertDoesNotExist()
            assertArrayEquals(published,path.readBytes())
            ui.runOnIdle { locked.viewModelScope.cancel() }
            val nextGate=BookGate()
            val next=mount(disk(),nextGate)
            ui.waitUntil(20000){ui.runOnIdle { next.storage.includes(next.state.value) }}
            val saved=next.state.value.ledger!!
            assertEquals(plan.catalog.budget,saved.catalog.budgetHistory.single())
            assertEquals(plan.balances,saved.balances)
            assertEquals(plan.entries,saved.entries)
            assertArrayEquals(published,path.readBytes())
            ui.onNodeWithTag("first-budget").performScrollTo().performClick()
            ui.onNodeWithTag("budget-next").assertDoesNotExist()
            // Simulate a replacement session winning the same file. The stale
            // session must not be offered a retry even if its changes are valid.
            val peer=nextGate.connect(disk())
            val newer=peer.read()!!.copy(dark=true)
            peer.save(newer)
            val newerBytes=path.readBytes()
            ui.runOnIdle { next.update { copy(english=true) } }
            ui.waitUntil(20000){ui.runOnIdle { next.storage.state.value==DiskStatus.Changed }}
            ui.onNodeWithTag("budget-disk-error").assertIsDisplayed()
            ui.onNodeWithTag("budget-disk-retry").assertDoesNotExist()
            ui.onNodeWithTag("budget-create").assertDoesNotExist()
            capture("period-blocked-en-390",dialog=true)
            assertEquals(newer,disk().read())
            assertArrayEquals(newerBytes,path.readBytes())
        } finally {
            ui.runOnIdle { models.forEach { it.viewModelScope.cancel() } }
            android.util.AtomicFile(path).delete()
        }
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun largePeriodReviewCanScrollAndRejectsThePreviousMonthAfterMidnight() {
        val model=ui.activity.model
        ui.waitUntil(20000){model.state.value.firstRun}
        val start=java.time.LocalDateTime.of(2027,1,31,23,59)
        val first=emptySession(start.minusMonths(1))
        val original=first.ledger!!.changeBudget(BudgetChange.SaveLine("before","Makan & minum",setOf("food"),
            null,true,java.time.YearMonth.from(start.minusMonths(1)),250000L))
        val atMidnight=first.copy(ledger=original).atLocalTime(start)
        val activity=ui.activity
        ui.runOnIdle {
            model.chooseBook(false)
            model.update { atMidnight.copy(panel=Panel.Budget,english=false,dark=true) }
            activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
            }
        }
        ui.onNodeWithTag("budget-next").performScrollTo().performClick()
        ui.onNodeWithTag("budget-review-amount").performScrollTo().assertIsDisplayed()
        capture("period-large-top-id-320",dialog=true)
        ui.onNodeWithTag("budget-next-cancel").performScrollTo().assertIsDisplayed()
        capture("period-large-actions-id-320",dialog=true)
        ui.runOnIdle {
            model.refreshClock(start.plusMinutes(1))
            model.applyBudget(BudgetChange.NextMonth("monthly-2026-12",java.time.YearMonth.from(start)),atMidnight.ledger)
        }
        assertFalse(model.state.value.saving)
        assertTrue(model.state.value.ledger!!.catalog.budgetHistory.isEmpty())
        ui.onNodeWithTag("budget-next-confirm").assertDoesNotExist()
        ui.onNodeWithTag("budget-next").performScrollTo().performClick()
        ui.onNodeWithTag("budget-next-confirm").performScrollTo().assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.runOnIdle { !model.state.value.saving }}
        assertEquals(java.time.LocalDate.of(2027,2,1),model.state.value.ledger!!.catalog.budget!!.start)
        ui.onNodeWithTag("history-monthly-2026-12").performScrollTo().performClick()
        ui.onNodeWithTag("history-line-before").performScrollTo().assertIsDisplayed()
        capture("period-large-history-id-320",dialog=true)
        ui.runOnIdle { model.refreshClock(start.plusMonths(2)) }
        ui.onNodeWithTag("budget-next").performScrollTo().performClick()
        ui.onNodeWithTag("budget-format-warning").assertDoesNotExist()
        ui.onNodeWithTag("budget-next-cancel").performScrollTo().performClick()
        assertEquals(1,model.state.value.ledger!!.catalog.budgetHistory.size)
    }

    @Test fun manualPriceCompletesPositionWithoutTouchingAccountBalances() {
        start()
        val model=ui.activity.model
        val original=model.state.value.ledger!!
        val day=original.asOf
        val id="holding-demo"
        val lot=original.savePortfolio(Portfolio(id,"Investasi jangka panjang"))
            .savePortfolioEvent(id,PortfolioEvent("seed",PortfolioEventKind.Deposit,day.minusDays(2),2500000L))
            .savePortfolioEvent(id,PortfolioEvent("buy",PortfolioEventKind.Buy,day.minusDays(1),symbol="TEST",units=100,price=15000,fee=2500))
        assertNull(lot.portfolio(id)!!.balance(day).total)
        ui.runOnIdle { model.update { copy(english=false,dark=true,ledger=lot,panel=Panel.PortfolioDetail,portfolioId=id) } }
        ui.onNodeWithTag("portfolio-tab-1").performScrollTo().performClick()
        ui.onNodeWithTag("asset-TEST").performScrollTo().performClick()
        ui.onNodeWithTag("portfolio-mark-TEST").performScrollTo().assertIsDisplayed()
        capture("portfolio-unpriced-id-390")
        androidBack()
        ui.onNodeWithTag("portfolio-search").performScrollTo().performTextInput("NONE")
        ui.onNodeWithTag("portfolio-clear").performScrollTo().assertIsDisplayed()
        capture("holding-filter-id-390",dialog=true)
        ui.onNodeWithTag("portfolio-clear").performClick()
        ui.onNodeWithTag("asset-TEST").performScrollTo().performClick()
        ui.onNodeWithTag("portfolio-mark-TEST").performScrollTo().assertIsDisplayed()
        assertSame(lot,model.state.value.ledger)
        androidBack()
        val valued=lot.savePortfolioEvent(id,PortfolioEvent("price",PortfolioEventKind.Price,day,symbol="TEST",price=16000))
        assertEquals(2597500L,valued.portfolio(id)!!.balance(day).total!!)
        ui.runOnIdle { model.update{copy(ledger=valued)} }
        ui.onNodeWithTag("portfolio-tab-1").performScrollTo().performClick()
        ui.onNodeWithTag("asset-TEST").performScrollTo().performClick()
        ui.onNodeWithTag("portfolio-mark-TEST").performScrollTo().assertIsDisplayed()
        capture("portfolio-valued-id-390")
        ui.onNodeWithTag("portfolio-mark-TEST").performClick()
        ui.onNodeWithTag("portfolio-event-review").assertExists()
        assertEquals(original.balances,model.state.value.ledger!!.balances)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun largeHistoryWarningNamesTheAffectedTradeWithoutEnablingImport(){
        start()
        val activity=ui.activity
        val model=activity.model
        val base=model.state.value.ledger!!
        val day=base.asOf
        val book=base.savePortfolio(Portfolio("p","Investasi",events=listOf(
            PortfolioEvent("dep",PortfolioEventKind.Deposit,day.minusDays(3),100000),
            PortfolioEvent("buy",PortfolioEventKind.Buy,day,symbol="SARI",units=10,price=9000))))
        val table=parseCsv("date,symbol,side,quantity,price\n"+day.minusDays(1)+",NUSA,buy,2,6000")
        val map=defaultPortfolioImportMap(table)
        val preview=book.previewPortfolioImport("p",table,map)
        val draft=PortfolioImportWizard(CsvStage.Review,table,map,preview,preview.recommended)
        val reviewed=draft.copy(review=book.projectTrades("p",draft))
        ui.runOnIdle{
            model.update{copy(ledger=book,panel=Panel.PortfolioImport,portfolioId="p",english=false,dark=true,portfolioImport=reviewed)}
            activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
        }
        val warning=ui.onNodeWithTag("trade-history").assertIsDisplayed()
            .assertTextContains(day.toString(),substring=true).assertTextContains("SARI",substring=true)
        val button=ui.onNodeWithTag("portfolio-import-commit").assertIsDisplayed().assertIsNotEnabled()
        assertTrue(warning.fetchSemanticsNode().boundsInRoot.bottom<=button.fetchSemanticsNode().boundsInRoot.top)
        warning.assertTextContains("Beli SARI",substring=true)
        capture("trade-history-150-id-320",dialog=true)
        ui.onNode(hasScrollAction() and hasAnyDescendant(hasTestTag("trade-history")))
            .performSemanticsAction(SemanticsActions.ScrollBy){it(0f,240f)}
        ui.onNodeWithTag("trade-feedback").assertIsDisplayed().performClick()
        warning.assertIsDisplayed()
        button.assertIsNotEnabled()
        assertSame(book,model.state.value.ledger)
    }

    private fun openUnfundedSelection(large:Boolean=false):Ledger{
        start()
        val activity=ui.activity
        val model=activity.model
        val original=model.state.value.ledger!!
        val l=original.savePortfolio(Portfolio("demo-p","Investasi")).savePortfolioEvent("demo-p",
            PortfolioEvent("dep",PortfolioEventKind.Deposit,original.asOf.minusDays(1),100000))
        ui.runOnIdle{
            model.update{copy(english=false,dark=true,ledger=l,panel=Panel.PortfolioImport,portfolioId="demo-p")}
            if(large)activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
            model.pastePortfolioCsv("date,symbol,side,quantity,price,fee,currency\n"+
                l.asOf+",NUSA,buy,10,5000,100,IDR\n"+l.asOf+",SARI,buy,10,6000,200,IDR")
        }
        ui.waitUntil(20000){ui.activity.model.state.value.portfolioImport.stage==CsvStage.Map}
        ui.onNodeWithTag("portfolio-import-review").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.portfolioImport.stage==CsvStage.Review}
        return l
    }
    @Test fun deselectUnaffordableBuyAndRejectStaleReviewWhenRestored(){
        val l=openUnfundedSelection()
        val model=ui.activity.model
        ui.onNodeWithTag("trade-feedback").assertIsDisplayed().assertTextContains("Baris 2",substring=true)
        assertEquals(10300L,model.state.value.portfolioImport.review!!.shortage)
        ui.onNodeWithTag("portfolio-import-commit").assertIsNotEnabled()
        capture("trade-shortfall-id-390",dialog=true)
        ui.onNodeWithTag("portfolio-import-row-2").assertIsOn().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.portfolioImport.review?.after==49900L}
        ui.onNodeWithTag("portfolio-import-commit").assertIsEnabled()
        ui.onNodeWithTag("trade-after").assertTextEquals(Style(true,false).money(49900L))
        ui.onNodeWithTag("portfolio-import-row-2").assertIsOff()
        capture("trade-ready-id-390",dialog=true)
        val stale=model.state.value.portfolioImport.review!!
        ui.onNodeWithTag("trade-all").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.portfolioImport.review?.problem==TradeProblem.Cash}
        ui.runOnIdle{model.commitPortfolioImport(stale)}
        ui.onNodeWithTag("portfolio-import-commit").assertIsNotEnabled()
        assertSame(l,model.state.value.ledger)
        assertFalse(model.state.value.saving)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun shortfallKeepsTheActionAndExplanationSeparateAtLargeType(){
        openUnfundedSelection(true)
        val feedback=ui.onNodeWithTag("trade-feedback").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val action=ui.onNodeWithTag("portfolio-import-commit").assertIsDisplayed().assertIsNotEnabled().fetchSemanticsNode().boundsInRoot
        assertTrue(action.height>=47f && feedback.bottom<=action.top)
        capture("trade-shortfall-150-id-320",dialog=true)
        ui.onNodeWithTag("trade-feedback").assertHasClickAction().performClick()
        val current=ui.onNodeWithTag("portfolio-import-row-2").assertIsDisplayed().assertIsOn()
        assertTrue(current.fetchSemanticsNode().boundsInRoot.bottom<=feedback.top)
        capture("trade-located-150-id-320",dialog=true)
        current.performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.portfolioImport.review?.after==49900L}
        ui.onNodeWithTag("portfolio-import-commit").assertIsEnabled()
    }

    @Test fun exportResultIsBoundToOneRequestAndInvalidDestinationsAreRejected(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{
            model.update{copy(english=false,dark=true,panel=Panel.DataExportConfigure)}
            assertTrue(model.prepareExport(ExportSpec()))
            val old=requireNotNull(model.state.value.exportRequest)
            model.completeExport(old,null)
            assertTrue(model.prepareExport(ExportSpec()))
            val current=requireNotNull(model.state.value.exportRequest)
            model.completeExport(old,android.net.Uri.parse("content://example/late"))
            model.failExport(old)
            assertSame(current,model.state.value.exportRequest)
            model.completeExport(current,android.net.Uri.parse("file:///invalid"))
            assertEquals(ExportStatus.Failed,model.state.value.exportStatus)
            assertFalse(model.state.value.saving)
            assertSame(book,model.state.value.ledger)
        }
    }

    @Test fun documentReadBackDrivesTheActualExportFooter(){
        start()
        val activity=ui.activity
        val model=activity.model
        val book=model.state.value.ledger!!
        val resolver=org.robolectric.Shadows.shadowOf(activity.application.contentResolver)
        ui.runOnIdle{model.update{copy(english=false,dark=true,panel=Panel.DataExportConfigure)}}
        fun export(expected:ExportStatus){
            val uri=android.net.Uri.parse("content://lajur.test/document/"+expected.name)
            val sink=java.io.ByteArrayOutputStream()
            val reads=java.util.concurrent.atomic.AtomicInteger()
            val writes=java.util.concurrent.atomic.AtomicInteger()
            resolver.registerOutputStreamSupplier(uri){writes.incrementAndGet();sink}
            resolver.registerInputStreamSupplier(uri){
                reads.incrementAndGet()
                if(expected==ExportStatus.Unverified)throw SecurityException()
                val bytes=sink.toByteArray()
                if(expected==ExportStatus.Mismatch)bytes[0]=(bytes[0].toInt() xor 1).toByte()
                java.io.ByteArrayInputStream(bytes)
            }
            ui.runOnIdle{
                assertTrue(model.prepareExport(ExportSpec()))
                val request=requireNotNull(model.state.value.exportRequest)
                model.completeExport(request,uri)
                model.completeExport(request,uri)
            }
            ui.waitUntil(20000){!ui.activity.model.state.value.saving}
            assertEquals(expected,model.state.value.exportStatus)
            assertSame(book,model.state.value.ledger)
            assertTrue(sink.size()>0)
            assertEquals(1,writes.get());assertEquals(1,reads.get())
            ui.onNodeWithTag("export-outcome").assertIsDisplayed()
            ui.onNodeWithTag("export-save").assertIsDisplayed().assertIsEnabled()
        }
        export(ExportStatus.Mismatch)
        ui.onNodeWithTag("export-outcome").assertTextContains("berbeda",substring=true)
        capture("export-mismatch-id-390",dialog=true)
        export(ExportStatus.Unverified)
        ui.onNodeWithTag("export-outcome").assertTextContains("belum",substring=true)
        capture("export-unverified-id-390",dialog=true)
        export(ExportStatus.Saved)
        ui.onNodeWithTag("export-outcome").assertTextContains("diverifikasi",substring=true)
        capture("export-verified-id-390",dialog=true)
        ui.onNodeWithTag("export-groups-all").performScrollTo().performClick()
        ui.onNodeWithTag("export-outcome").assertDoesNotExist()
        ui.onNodeWithTag("export-group-Transactions").performScrollTo().performClick()
        ui.onNodeWithTag("export-save").assertIsEnabled()
        ui.onNodeWithTag("export-outcome").assertDoesNotExist()
    }

    @Test fun portfolioImportMapsAndCommitsRealTrades(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        val l=original.savePortfolio(Portfolio("import-p","Uji impor")).savePortfolioEvent("import-p",PortfolioEvent("dep",PortfolioEventKind.Deposit,original.asOf.minusDays(1),100000))
        ui.runOnIdle{ui.activity.model.update{copy(english=false,ledger=l,panel=Panel.PortfolioDetail,portfolioId="import-p")}}
        ui.onNodeWithTag("portfolio-import").performScrollTo().performClick()
        capture("portfolio-import-upload-id-390",dialog=true)
        ui.runOnIdle{ui.activity.model.pastePortfolioCsv("date,symbol,side,quantity,price,fee,currency\n"+l.asOf+",TEST,buy,10,5000,100,IDR")}
        ui.waitUntil(20000){ui.activity.model.state.value.portfolioImport.stage==CsvStage.Map}
        capture("portfolio-import-map-id-390",dialog=true)
        ui.onNodeWithTag("portfolio-import-review").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.portfolioImport.stage==CsvStage.Review}
        ui.onNodeWithTag("portfolio-import-row-1").assertExists()
        capture("portfolio-import-review-id-390",dialog=true)
        ui.onNodeWithTag("portfolio-import-commit").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.portfolioImport.stage==CsvStage.Done}
        assertEquals(49_900L,ui.activity.model.state.value.ledger!!.portfolio("import-p")!!.balance(l.asOf).cash)
        assertEquals(original.balances,ui.activity.model.state.value.ledger!!.balances)
        capture("portfolio-import-done-id-390",dialog=true)
    }

    @Test fun ventureCreatesPlatformDealAndInitialEvent(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Venture)}}
        capture("venture-list-id-390",dialog=true)
        ui.onNodeWithTag("venture-platforms").performClick()
        ui.onNodeWithTag("venture-platform-create").performClick()
        ui.onNodeWithTag("venture-platform-name").performTextInput("Platform uji")
        capture("venture-platform-form-id-390",dialog=true)
        ui.onNodeWithTag("venture-platform-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.VenturePlatforms}
        capture("venture-platforms-id-390",dialog=true)
        ui.runOnIdle{ui.activity.model.update{back()}}
        ui.onNodeWithTag("venture-create").performClick()
        ui.onNodeWithTag("venture-name").performTextInput("Venture uji")
        ui.onNodeWithTag("venture-principal").performScrollTo().performTextInput("250000")
        capture("venture-deal-form-id-390",dialog=true)
        ui.onNodeWithTag("venture-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.VentureDealDetail}
        ui.onNodeWithTag("venture-add-event").performScrollTo().performClick()
        capture("venture-event-form-id-390",dialog=true)
        ui.onNodeWithTag("venture-event-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.VentureDealDetail}
        val l=ui.activity.model.state.value.ledger!!
        assertEquals(250000L,l.catalog.ventureDeals.single().metrics(l.asOf).capital)
        assertEquals(original.balances,l.balances)
        capture("venture-deal-id-390",dialog=true)
    }

    @Test fun portfolioCreatesAndRecordsCashWithoutChangingJournal(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Investments)}}
        capture("investment-list-id-390",dialog=true)
        ui.onNodeWithTag("portfolio-create").performClick()
        ui.onNodeWithTag("portfolio-name").performTextInput("Portofolio uji")
        capture("portfolio-edit-id-390",dialog=true)
        ui.onNodeWithTag("portfolio-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.PortfolioDetail}
        ui.onNodeWithTag("portfolio-tab-2").performScrollTo().performClick()
        capture("holding-history-empty-id-390",dialog=true)
        ui.onNodeWithTag("portfolio-tab-0").performScrollTo().performClick()
        ui.onNodeWithTag("portfolio-add-event").performScrollTo().performClick()
        ui.onNodeWithTag("portfolio-event-amount").performScrollTo().performTextInput("250000")
        capture("portfolio-event-id-390",dialog=true)
        cp43Pinned("trade-cash-after")
        ui.onNodeWithTag("portfolio-event-review").assertIsDisplayed().performClick()
        capture("cp46-deposit-review")
        ui.onNodeWithTag("portfolio-event-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.PortfolioDetail}
        val l=ui.activity.model.state.value.ledger!!
        assertEquals(250000L,l.catalog.portfolios.single().balance(l.asOf).cash)
        assertEquals(original.balances,l.balances)
        capture("portfolio-detail-id-390",dialog=true)
        ui.runOnIdle{ui.activity.model.update{copy(panel=Panel.Report,report=ReportKind.Contributions)}}
        capture("investment-contributions-id-390",dialog=true)
        ui.runOnIdle { ui.activity.model.update { copy(panel=Panel.Investments) } }
        capture("investment-funded-id-390")
        ui.onNodeWithTag("portfolio-"+l.catalog.portfolios.single().id).performScrollTo().performClick()
        ui.onNodeWithTag("portfolio-tab-1").performScrollTo().performClick()
        capture("portfolio-positions-id-390")
        ui.onNodeWithTag("portfolio-tab-2").performScrollTo().performClick()
        capture("portfolio-history-id-390")
    }

    private fun assertImportResultLayout() {
        ui.waitForIdle()
        val summary = bounds("csv-summary")
        val balances = bounds("csv-balances")
        val button = bounds("csv-journal")
        assertTrue(summary.height > 0 && balances.height > 0 && button.height >= 48f)
        assertTrue("Summary overlaps balances", summary.bottom <= balances.top)
        assertTrue("Action covers balances", balances.bottom <= button.top)
    }

    @Test fun ofxImportUsesFixedMappingReviewAndHistory(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        val t=parseOfx("<OFX><STMTRS><CURDEF>IDR<ACCTID>synthetic<BANKTRANLIST><STMTTRN><DTPOSTED>20261201<TRNAMT>-8943<FITID>ui-ofx<NAME>OFX Uji</STMTTRN></BANKTRANLIST></STMTRS></OFX>")
        val map=defaultCsvMap(t,original,GeneralPrefs(original.manualAccounts().first().id))
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.DataImport)}}
        ui.onNodeWithTag("import-ofx").performClick()
        capture("ofx-upload-id-390",dialog=true)
        ui.runOnIdle{ui.activity.model.update{copy(csv=CsvWizard(CsvStage.Map,t,map,format=ImportFormat.Ofx))}}
        capture("ofx-map-id-390",dialog=true)
        ui.onNodeWithTag("csv-review").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.csv.stage==CsvStage.Review}
        capture("ofx-review-id-390",dialog=true)
        ui.onNodeWithTag("csv-commit").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.csv.stage==CsvStage.Done}
        assertEquals(ImportFormat.Ofx,ui.activity.model.state.value.csv.result!!.format)
        assertImportResultLayout()
        capture("ofx-result-id-390")
    }

    @Test fun optimizationReconciliationRequiresSurvivorAndRestoresBalance(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        val account=original.manualAccounts().first()
        val row=Entry("ui-duplicate-a",original.asOf,account,original.defaultCategory,"Rekonsiliasi UI unik",-91234,"bankTransfer",null)
        val duplicate=row.copy(id="ui-duplicate-b")
        val fixture=original.copy(entries= listOf(row,duplicate)+original.entries)
        val group=fixture.duplicateSets().indexOfFirst{it.rows.any{e->e.id==row.id}}
        assertTrue(group>=0)
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Optimizations,feature=FeatureRoute.Optimizations,ledger=fixture)}}
        capture("optimization-menu-id-390",dialog=true)
        ui.onNodeWithTag("opt-reconcile").performClick()
        capture("reconcile-list-id-390",dialog=true)
        ui.onNodeWithTag("reconcile-group-"+group).performScrollTo().performClick()
        ui.onNodeWithTag("reconcile-confirm").assertIsNotEnabled()
        ui.onNodeWithTag("reconcile-keep-"+row.id).performClick()
        capture("reconcile-confirm-id-390",dialog=true)
        ui.onNodeWithTag("reconcile-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Reconciliation}
        assertEquals(fixture.balances.getValue(account)-duplicate.signed,ui.activity.model.state.value.ledger!!.balances.getValue(account))
        ui.onNodeWithTag("reconcile-tab-2").performClick()
        val id=ui.activity.model.state.value.ledger!!.catalog.reconciliation.single().id
        capture("reconcile-history-id-390",dialog=true)
        ui.onNodeWithTag("reconcile-restore-"+id).performScrollTo().performClick()
        ui.onNodeWithTag("reconcile-restore-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.ledger!!.catalog.reconciliation.isEmpty()}
        assertEquals(fixture.balances,ui.activity.model.state.value.ledger!!.balances)
    }

    @Test fun fireIncludesPortfolioOnlyAfterExplicitBalanceSourceSelection(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        val l=original.savePortfolio(Portfolio("fire-p","Uji FIRE")).savePortfolioEvent("fire-p",PortfolioEvent("dep",PortfolioEventKind.Deposit,original.asOf,500000))
        ui.runOnIdle{ui.activity.model.update{copy(english=false,ledger=l,panel=Panel.Report,report=ReportKind.Fire,fireDraft=null)}}
        ui.onNodeWithTag("fire-configure").performScrollTo().performClick()
        ui.onNodeWithTag("fire-source-choice").performScrollTo().performClick()
        ui.onNodeWithTag("fire-source-Portfolio").performScrollTo().performClick()
        capture("fire-sources-id-390",dialog=true)
        ui.onNodeWithTag("fire-use-balance").performScrollTo().performClick()
        val state=ui.activity.model.state.value
        assertEquals((original.fireSources().cashAssets+500000).toString(),state.fireDraft!!.assets)
        assertEquals(original.balances,state.ledger!!.balances)
    }

    @Test fun firePlannerUsesLocalAssumptionsAndLeavesLedgerUntouched(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Report,report=ReportKind.Fire,
            fireDraft=FireDraft("120000000","0","48000000","5000000",returnPct="3",inflation="3"))}}
        assertEquals(1200000000.0,id.lajur.mobile.estimateFire(ui.activity.model.state.value.fireDraft!!.params()!!)!!.target,0.0)
        capture("fire-planner-id-390",dialog=true)
        ui.onNodeWithTag("fire-target-Lean").performScrollTo().performClick()
        assertEquals(id.lajur.mobile.FireTarget.Lean,ui.activity.model.state.value.fireDraft!!.target)
        ui.onNodeWithTag("fire-configure").performScrollTo().performClick()
        ui.onNodeWithTag("fire-annual").performScrollTo().assertExists()
        capture("fire-assumptions-id-390",dialog=true)
        fun hit(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.onNodeWithTag("fire-target-Lean").assertDoesNotExist()
        hit("fire-source-choice")
        hit("fire-history")
        ui.onNodeWithTag("fire-source-Portfolio").assertDoesNotExist()
        hit("fire-lookback-6")
        androidBack()
        ui.onNodeWithTag("fire-lookback-6").assertDoesNotExist()
        ui.onNodeWithTag("fire-return-overview").assertIsDisplayed().performClick()
        hit("fire-configure")
        hit("fire-history")
        ui.onNodeWithTag("fire-lookback-6").assertIsSelected()
        androidBack()
        androidBack()
        ui.onNodeWithTag("fire-configure").assertExists()
        assertEquals(id.lajur.mobile.FireTarget.Lean,ui.activity.model.state.value.fireDraft!!.target)
        assertEquals(original,ui.activity.model.state.value.ledger)
    }

    @Test fun automationRuleEditorAndHistoryAreInteractive(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        val t=parseCsv("date,amount,note\n2026-12-01,-8765,Kopi uji layar")
        val map=defaultCsvMap(t,original,GeneralPrefs(original.manualAccounts().first().id))
        val imported=original.importCsv(t,map,setOf(1),"ui-auto").first
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Automations,ledger=imported)}}
        capture("automation-list-empty-id-390",dialog=true)
        ui.onNodeWithTag("auto-create").performClick()
        ui.onNodeWithTag("auto-name").performTextInput("Kopi otomatis")
        ui.onNodeWithTag("auto-c-0-text").performScrollTo().performTextInput("Kopi uji layar")
        ui.onNodeWithTag("auto-preview").performScrollTo().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.autoPreview!=null}
        capture("automation-editor-id-390",dialog=true)
        ui.onNodeWithTag("auto-a-0-kind").performScrollTo().performClick()
        ui.onNodeWithTag("auto-a-0-kind-3").performScrollTo().performClick()
        ui.onNodeWithTag("auto-a-0-note").performScrollTo().performTextInput("Catatan uji otomatis")
        ui.onNodeWithTag("auto-save").assertIsDisplayed().performClick()
        val id=ui.activity.model.state.value.ledger!!.catalog.automations.single().id
        capture("automation-list-id-390",dialog=true)
        ui.onNodeWithTag("auto-history-"+id).performScrollTo().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.autoPreview!=null}
        capture("automation-history-id-390",dialog=true)
        ui.onNodeWithTag("auto-history-apply").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.autoResult!=null}
        assertEquals(1,ui.activity.model.state.value.autoResult!!.first)
        assertEquals(imported.balances,ui.activity.model.state.value.ledger!!.balances)
        ui.onNodeWithTag("auto-undo").performScrollTo().performClick()
        assertEquals(imported.entries,ui.activity.model.state.value.ledger!!.entries)
    }

    @Test fun accountGroupsAreNavigableAndDoNotMoveBalances(){
        start()
        val original=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.AccountGroups)}}
        capture("account-groups-empty-id-390",dialog=true)
        ui.onNodeWithTag("ag-create").performClick()
        ui.onNodeWithTag("ag-name").performTextInput("Rekening kerja")
        capture("account-group-create-id-390",dialog=true)
        ui.onNodeWithTag("ag-save").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.AccountGroupDetail}
        val root=ui.activity.model.state.value.selectedAccountGroupId!!
        ui.onNodeWithTag("ag-link").performClick()
        val account=original.accounts.first()
        val choice=ui.onNodeWithTag("ag-account-"+account.id).performScrollTo()
        choice.assertIsOff()
        val before=choice.fetchSemanticsNode().boundsInRoot
        choice.performClick().assertIsOn()
        assertEquals(before.width,choice.fetchSemanticsNode().boundsInRoot.width)
        capture("account-group-link-id-390",dialog=true)
        ui.onNodeWithTag("ag-link-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.AccountGroupDetail}
        assertEquals(setOf(account.id),ui.activity.model.state.value.ledger!!.accountGroup(root)!!.accountIds)
        capture("account-group-detail-id-390",dialog=true)
        ui.onNodeWithTag("ag-detail-account-"+account.id).performScrollTo().performClick()
        assertEquals(account.id,ui.activity.model.state.value.selectedAccountId)
        ui.onNodeWithTag("close").performClick()
        assertEquals(Panel.AccountGroupDetail,ui.activity.model.state.value.panel)
        ui.onNodeWithTag("ag-subgroup").performClick()
        ui.onNodeWithTag("ag-name").performTextInput("Cadangan")
        ui.onNodeWithTag("ag-save").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.AccountGroupDetail}
        val child=ui.activity.model.state.value.selectedAccountGroupId!!
        assertEquals(root,ui.activity.model.state.value.ledger!!.accountGroup(child)!!.parentId)
        ui.onNodeWithTag("ag-parent").assertIsDisplayed().performClick()
        assertEquals(root,ui.activity.model.state.value.selectedAccountGroupId)
        androidBack()
        ui.onNodeWithTag("ag-search").performScrollTo().performTextReplacement("Cadangan")
        ui.onNodeWithTag("ag-row-"+root).assertDoesNotExist()
        capture("cp31-group-search")
        ui.onNodeWithTag("ag-row-"+child).performScrollTo().performClick()
        androidBack()
        assertEquals(root,ui.activity.model.state.value.selectedAccountGroupId)
        ui.onNodeWithTag("ag-child-"+child).performScrollTo().performClick()
        ui.onNodeWithTag("ag-move").performScrollTo().performClick()
        ui.onNodeWithTag("ag-move-root").performClick()
        capture("account-group-move-id-390",dialog=true)
        ui.onNodeWithTag("ag-move-save").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.AccountGroupDetail}
        assertNull(ui.activity.model.state.value.ledger!!.accountGroup(child)!!.parentId)
        ui.runOnIdle{ui.activity.model.update{copy(tab=Tab.Accounts,panel=null)}}
        ui.onNodeWithTag("accounts-group-"+root).performScrollTo().performClick()
        ui.onNodeWithTag("ag-delete").performScrollTo().performClick()
        capture("account-group-delete-id-390",dialog=true)
        ui.onNodeWithTag("ag-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.AccountGroups}
        val after=ui.activity.model.state.value.ledger!!
        assertNull(after.groupForAccount(account.id))
        assertEquals(original.balances,after.balances)
        assertEquals(original.entries,after.entries)
    }

    @Test fun importHistoryDeletesOnlyItsBatchAndRestoresOpeningOffset(){
        start()
        val initial=ui.activity.model.state.value.ledger!!
        val table=parseCsv("date,amount,note\n"+initial.asOf+",-12000,Impor histori uji")
        val map=defaultCsvMap(table,initial,GeneralPrefs())
        val (imported,batch)=initial.importCsv(table,map,setOf(1),"history-lab")
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.DataImport,ledger=imported)}}
        ui.onNodeWithTag("import-history").performClick()
        capture("csv-history-id-390",dialog=true)
        ui.onNodeWithTag("csv-batch-"+batch.id).performClick()
        capture("csv-batch-detail-id-390",dialog=true)
        ui.onNodeWithTag("csv-batch-delete").performScrollTo().performClick()
        capture("csv-batch-delete-id-390",dialog=true)
        ui.onNodeWithTag("csv-batch-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.CsvHistory}
        val after=ui.activity.model.state.value.ledger!!
        assertEquals(initial.balances,after.balances)
        assertEquals(initial.entries,after.entries)
        assertTrue(after.catalog.csvBatches.isEmpty())
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @Test fun keyboardCanCheckReceiptAndDismissWithoutMutatingLedger() {
        start()
        val activity=ui.activity
        val model=activity.model
        val before=requireNotNull(model.state.value.ledger)
        // Robolectric starts in touch mode. Set only the input mode for this
        // composition. The real focus request, key dispatch and button action
        // must still succeed without a touch fallback.
        val keyboard=object:InputModeManager {
            override val inputMode=InputMode.Keyboard
            override fun requestInputMode(inputMode:InputMode)=inputMode==InputMode.Keyboard
        }
        ui.runOnIdle {
            model.update { copy(panel=Panel.Lab,dark=true,english=false) }
            activity.setContent {
                CompositionLocalProvider(LocalInputModeManager provides keyboard) { LabApp(model) }
            }
        }
        ui.onNodeWithTag("lab-transfer-proof").performScrollTo().performClick()
        fun press(tag:String) {
            val action=ui.onNodeWithTag(tag).assertIsDisplayed()
            action.performSemanticsAction(SemanticsActions.RequestFocus)
            action.assertIsFocused().performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Enter) }
        }
        press("proof-check")
        ui.onNodeWithTag("proof-matched").assertIsDisplayed()
        press("proof-close")
        ui.onNodeWithTag("proof-matched").assertDoesNotExist()
        assertSame(before,ui.activity.model.state.value.ledger)
    }

    @Test fun journalTransferScopeCannotLookLikeAZeroBalance() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english=false,dark=true,tab=Tab.Journal) } }
        ui.onNodeWithTag("journal-summary").performClick()
        capture("journal-flow-id-390")
        tap("journal-kinds")
        ui.onNodeWithTag("quick-Transfer").performClick()
        ui.onNodeWithTag("journal-net",useUnmergedTree=true).assertDoesNotExist()
        ui.onNodeWithTag("journal-transfer-note").assertIsDisplayed()
        capture("journal-transfer-id-390")
        ui.runOnIdle { model.update { copy(filter="nonexistent-synthetic-record") } }
        ui.onNodeWithTag("journal-transfer-note").assertDoesNotExist()
        ui.onNodeWithTag("journal-net",useUnmergedTree=true).assertDoesNotExist()
        ui.onNodeWithTag("clear-query").performScrollTo().performClick()
        assertEquals(Kind.Transfer,model.state.value.filters.kind)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun exportMonthAndInvalidRangeNeverSilentlyWidenSelection() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val month=book.months.first().month
        ui.runOnIdle { model.update { copy(english=false,dark=true,panel=Panel.DataExportConfigure,offset=0) } }
        ui.onNodeWithTag("export-format-Csv").performClick().assertIsSelected()
        ui.onNodeWithTag("export-month").performClick()
        ui.onNodeWithTag("export-from").assertTextContains(month.atDay(1).toString())
        ui.onNodeWithTag("export-to").assertTextContains(month.atEndOfMonth().toString())
        ui.onNodeWithTag("export-save").assertIsEnabled()
        capture("export-month-id-390",dialog=true)
        ui.onNodeWithTag("export-to").performTextReplacement(month.atDay(1).minusDays(1).toString())
        ui.onNodeWithTag("export-date-error").assertIsDisplayed().assertTextEquals("Tanggal akhir mendahului tanggal mulai.")
        assertTrue(bounds("export-date-error").bottom+8f<=bounds("export-save").top)
        ui.onNodeWithTag("export-save").assertIsNotEnabled()
        capture("export-invalid-id-390",dialog=true)
        ui.onNodeWithTag("export-all-dates").performScrollTo().performClick()
        ui.onNodeWithTag("export-date-error").assertDoesNotExist()
        ui.onNodeWithTag("export-save").assertIsEnabled()
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun largeAccountCorrectionKeepsChoiceLabelsAndSaveSeparated() {
        start()
        val activity=ui.activity
        val model=activity.model
        val book=model.state.value.ledger!!
        val account=book.manualAccounts().first()
        ui.runOnIdle {
            model.update { copy(english=false,dark=true,panel=Panel.AccountAdjust,selectedAccountId=account.id) }
            activity.setContent { CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) } }
        }
        ui.onNodeWithTag("adjust-before").assertTextEquals(Style(true,false).money(book.balances.getValue(account)))
        ui.onNodeWithTag("adjust-mode-1").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("adjust-mode-0").bottom<=bounds("adjust-mode-1").top)
        capture("account-adjust-large-id-320",dialog=true)
        ui.onNodeWithTag("adjust-mode-1").performClick()
        ui.onNodeWithTag("adjust-amount").performScrollTo().performTextReplacement("10000")
        ui.onNodeWithTag("adjust-preview").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("adjust-preview").bottom<=bounds("adjust-save").top)
        ui.onNodeWithTag("adjust-save").assertIsDisplayed()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun similarImportNeedsFreshConsentAndOnlyCommitsOneBatch(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val table=parseCsv("date,amount,note\n"+book.asOf+",-32000,Kedai Nusa\n"+book.asOf+",-32000,Kedai Nusa")
        val mapping=defaultCsvMap(table,book,GeneralPrefs(book.manualAccounts().first().id))
        ui.runOnIdle{model.update{copy(english=false,dark=true,panel=Panel.DataManagement)}}
        ui.onNodeWithTag("manage-data-import").performClick()
        ui.onNodeWithTag("import-csv").performClick()
        ui.runOnIdle{model.update{copy(csv=CsvWizard(CsvStage.Map,table,mapping))}}
        ui.onNodeWithTag("csv-review").assertIsEnabled().performClick()
        // Read via ActivityScenario, as in the CSV and OFX flows below.
        // A cached model alone does not drive the host main looper.
        ui.waitUntil(20000){ui.activity.model.state.value.csv.stage==CsvStage.Review}
        assertEquals(setOf(1),model.state.value.csv.selected)
        ui.onNodeWithTag("csv-row-2").assertIsOff().performClick().assertIsOn()
        ui.onNodeWithTag("csv-commit").performClick()
        ui.onNodeWithTag("csv-warning").assertIsDisplayed()
        val old=requireNotNull(model.state.value.csv.consent)
        assertSame(book,model.state.value.ledger)
        assertTrue(bounds("csv-revise").bottom<bounds("csv-confirm").top)
        capture("csv-similar-id-390",dialog=true)
        ui.onNodeWithTag("csv-revise").performClick()
        ui.onNodeWithTag("csv-row-2").assertIsOn()
        ui.onNodeWithTag("csv-commit").performClick()
        ui.runOnIdle{model.commitCsv(old);model.commitCsv()}
        assertFalse(model.state.value.saving)
        assertSame(book,model.state.value.ledger)
        val current=requireNotNull(model.state.value.csv.consent)
        assertNotSame(old,current)
        ui.onNodeWithTag("csv-confirm").performClick()
        ui.runOnIdle{model.commitCsv(current)}
        ui.waitUntil(20000){ui.activity.model.state.value.csv.stage==CsvStage.Done}
        assertEquals(2,model.state.value.csv.result!!.imported)
        assertEquals(book.entries.size+2,model.state.value.ledger!!.entries.size)
        assertEquals(book.catalog.csvBatches.size+1,model.state.value.ledger!!.catalog.csvBatches.size)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun dateErrorsAndAdaptiveCorrectionPickerNeverAuthorizeAnInvalidTime(){
        start()
        val activity=ui.activity
        val model=activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{
            model.update{copy(english=false,dark=true,panel=Panel.AccountAdjust,selectedAccountId=book.manualAccounts().first().id)}
            activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
        }
        ui.onNodeWithTag("adjust-mode-1").performScrollTo().performClick()
        ui.onNodeWithTag("adjust-amount").performScrollTo().performTextReplacement("10000")
        ui.onNodeWithTag("adjust-save").assertIsEnabled()
        ui.onNodeWithTag("adjust-clock").performScrollTo().performTextReplacement("25:70")
        ui.onNodeWithTag("adjust-clock").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("adjust-time-error").assertIsDisplayed().assertTextEquals("Gunakan jam 00:00–23:59.")
        assertTrue(bounds("adjust-time-error").bottom+6f<=bounds("adjust-save").top)
        ui.onNodeWithTag("adjust-save").assertIsNotEnabled()
        capture("adjust-clock-error-large-id-320",dialog=true)
        ui.onNodeWithTag("adjust-date").performScrollTo().performClick()
        val today="adjust-day-"+book.asOf
        ui.onNodeWithTag(today).performScrollTo().assertIsDisplayed()
        assertTrue(bounds(today).bottom<=bounds("adjust-save").top)
        capture("adjust-calendar-large-id-320",dialog=true)
        ui.onNodeWithTag(today).performClick()
        ui.onNodeWithTag("adjust-clock").performScrollTo().performTextReplacement("00:00")
        ui.onNodeWithTag("adjust-time-error").assertDoesNotExist()
        ui.onNodeWithTag("adjust-save").assertIsEnabled()
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun exportDatesHaveDistinctLabelsAndStackAtDoubleTextSize(){
        start()
        val activity=ui.activity
        val model=activity.model
        ui.runOnIdle{
            model.update{copy(english=false,dark=true,panel=Panel.DataExportConfigure)}
            activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,2f)){LabApp(model)}}
        }
        ui.onNodeWithTag("export-month").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("export-from").assertContentDescriptionEquals("Mulai, TTTT-BB-HH")
        ui.onNodeWithTag("export-to").performScrollTo().assertContentDescriptionEquals("Sampai, TTTT-BB-HH")
        assertTrue(bounds("export-to").bottom<=bounds("export-save").top)
        ui.onNodeWithTag("export-to").performTextReplacement("2026-02-29")
        ui.onNodeWithTag("export-to").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("export-date-error").assertIsDisplayed().assertTextEquals("Tanggal akhir tidak valid.")
        assertTrue(bounds("export-date-error").bottom+8f<=bounds("export-save").top)
        ui.onNodeWithTag("export-save").assertIsNotEnabled()
        capture("export-invalid-double-id-320",dialog=true)
        for(raw in listOf(" ", "31/12/2026", "+10000-01-01")){
            ui.onNodeWithTag("export-to").performScrollTo().performTextReplacement(raw)
            ui.onNodeWithTag("export-date-error").assertIsDisplayed().assertTextEquals("Tanggal akhir harus TTTT-BB-HH.")
            ui.onNodeWithTag("export-save").assertIsNotEnabled()
        }
        ui.onNodeWithTag("export-to").performScrollTo().performTextReplacement("2028-02-29")
        ui.onNodeWithTag("export-date-error").assertDoesNotExist()
        ui.onNodeWithTag("export-save").assertIsEnabled()
        ui.onNodeWithTag("export-all-dates").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("export-save").assertIsEnabled()
    }

    @Test fun csvImportReviewAndCommitAreNativeAndKeepBalanceByDefault(){
        start()
        val initial=ui.activity.model.state.value.ledger!!
        val account=initial.manualAccounts().first()
        val table=parseCsv("date,amount,note\n"+initial.asOf+",-12000,Uji impor\n"+initial.asOf+",-12000,Uji impor\n"+initial.asOf+",25000,Uji masuk\n"+initial.asOf+",abc,Uji tidak valid")
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.DataManagement)}}
        ui.onNodeWithTag("manage-data-import").performClick()
        capture("data-import-id-390",dialog=true)
        ui.onNodeWithTag("import-csv").performClick()
        capture("csv-upload-id-390",dialog=true)
        ui.runOnIdle{ui.activity.model.update{copy(csv=CsvWizard(CsvStage.Map,table,defaultCsvMap(table,initial,GeneralPrefs(account.id))))}}
        capture("csv-map-id-390",dialog=true)
        ui.onNodeWithTag("csv-review").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.csv.stage==CsvStage.Review}
        assertEquals(setOf(1,3),ui.activity.model.state.value.csv.selected)
        ui.onNodeWithTag("csv-row-1").assertIsOn().performClick().assertIsOff().performClick().assertIsOn()
        ui.onNodeWithTag("csv-row-2").assertIsOff()
        capture("csv-review-id-390",dialog=true)
        ui.onNodeWithTag("csv-commit").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.csv.stage==CsvStage.Done}
        val state=ui.activity.model.state.value
        assertEquals(2,state.csv.result!!.imported)
        assertEquals(1,state.csv.result!!.invalid)
        assertEquals(state.csv.result!!.before,state.csv.result!!.after)
        assertEquals(initial.entries.size+2,state.ledger!!.entries.size)
        assertImportResultLayout()
        capture("csv-result-id-390",dialog=true)
        ui.onNodeWithTag("csv-journal").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==null}
        ui.onNodeWithTag("undo").performScrollTo().performClick()
        assertEquals(initial.balances,ui.activity.model.state.value.ledger!!.balances)
        assertEquals(initial.entries,ui.activity.model.state.value.ledger!!.entries)
    }

    @Test fun dataExportConfigurationControlsRealSpecAndCancellation(){
        start()
        val initial=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.DataManagement)}}
        capture("data-management-id-390",dialog=true)
        ui.onNodeWithTag("manage-data-export").performClick()
        ui.onNodeWithTag("configure-export").performClick()
        capture("data-export-configure-id-390",dialog=true)
        ui.onNodeWithTag("export-format-Xlsx").performScrollTo().assertIsNotSelected().performClick().assertIsSelected()
        ui.onNodeWithTag("export-from").performScrollTo().performTextInput("2026-12-01")
        ui.onNodeWithTag("export-to").performScrollTo().performTextInput("2026-12-15")
        ui.onNodeWithTag("export-accounts").performScrollTo().performClick()
        val a=initial.accounts.first()
        ui.onNodeWithTag("export-account-"+a.id).performScrollTo().assertIsOff().performClick().assertIsOn()
        ui.onNodeWithTag("export-account-"+a.id).performScrollTo().performClick().assertIsOff()
        ui.onNodeWithTag("export-account-custom").assertIsSelected()
        ui.onNodeWithTag("export-account-all").assertIsNotSelected()
        ui.onNodeWithTag("export-save").assertIsNotEnabled()
        ui.onNodeWithTag("export-scope").assertIsDisplayed()
        capture("export-empty-scope-id-390")
        ui.onNodeWithTag("export-account-all").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("export-account-custom").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("export-save").assertIsNotEnabled()
        ui.onNodeWithTag("export-account-all").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("export-save").assertIsEnabled()
        ui.onNodeWithTag("export-search").performScrollTo().performTextInput(a.name)
        ui.onNodeWithTag("export-account-"+a.id).performScrollTo().performClick().assertIsOn()
        ui.onNodeWithTag("export-group-Budgets").assertDoesNotExist()
        ui.onNodeWithTag("export-group-Investments").assertDoesNotExist()
        ui.onNodeWithTag("export-groups-all").performScrollTo()
        ui.onNodeWithTag("export-limited").assertIsDisplayed()
        assertTrue(bounds("export-limited").bottom + 32f <= bounds("export-scope").top)
        capture("export-account-limited-id-390")
        val check = ExportSpec(from = initial.asOf.withDayOfMonth(1), to = initial.asOf, accounts = setOf(a.id))
        val rows = initial.exportBundle(check).tables.single { it.name == "transactions" }.rows
        val planned = rows.count { it[13] == true }
        ui.onNodeWithTag("export-scope").assertTextEquals("1 rekening · "+(rows.size-planned)+" catatan · "+planned+" terencana")
        ui.onNodeWithTag("export-groups-all").performScrollTo().performClick()
        ui.onNodeWithTag("export-save").assertIsNotEnabled()
        ui.onNodeWithTag("export-group-Transactions").performScrollTo().assertIsOff().performClick().assertIsOn()
        ui.onNodeWithTag("export-save").assertIsEnabled()
        capture("data-export-configure-selected-id-390",dialog=true)
        ui.runOnIdle{
            assertTrue(ui.activity.model.prepareExport(ExportSpec(ExportFormat.Xlsx,setOf(ExportGroup.Transactions),
                initial.asOf.withDayOfMonth(1),initial.asOf,setOf(a.id))))
            ui.activity.model.completeExport(requireNotNull(ui.activity.model.state.value.exportRequest),null)
        }
        ui.waitUntil(20000){ui.activity.model.state.value.exportStatus==ExportStatus.Cancelled}
        assertFalse(ui.activity.model.state.value.saving)
        assertEquals(initial.entries,ui.activity.model.state.value.ledger!!.entries)
        ui.onNodeWithTag("export-save").assertIsEnabled()
    }

    @Test fun generalSettingsDriveActualEditorAndJournal(){
        start()
        val initial=ui.activity.model.state.value.ledger!!
        val account=initial.manualAccounts().last()
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.General)}}
        capture("general-settings-id-390",dialog=true)
        ui.onNodeWithTag("general-account").performClick()
        ui.onNodeWithTag("general-account-"+account.id).performScrollTo().performClick()
        ui.onNodeWithTag("general-payment").performScrollTo().performClick()
        ui.onNodeWithTag("general-payment-cash").performScrollTo().performClick()
        ui.onNodeWithTag("general-upcoming").performScrollTo().performClick()
        capture("general-settings-selected-id-390",dialog=true)
        ui.runOnIdle{
            ui.activity.model.update{copy(panel=null,tab=Tab.Journal)}
            ui.activity.model.openEditor()
        }
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Editor}
        val current=ui.activity.model.state.value
        assertEquals(account,current.draft!!.from)
        assertEquals("cash",current.draft!!.payment)
        assertFalse(current.general.showUpcoming)
        assertEquals(initial.entries,current.ledger!!.entries)
        ui.runOnIdle{ui.activity.model.update{cancelDraft()}}
        ui.onNodeWithTag("journal-upcoming").assertDoesNotExist()
        ui.onNodeWithTag("journal-planned").performScrollTo().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Planned}
    }

    private fun chooseInsideSheet(tag:String){
        ui.onNodeWithTag(tag).performScrollTo().performClick()
        ui.waitForIdle()
    }

    private fun backToForm(panel:Panel){
        ui.runOnIdle{ui.activity.onBackPressedDispatcher.onBackPressed()}
        ui.waitForIdle()
        assertEquals(panel,ui.activity.model.state.value.panel)
    }

    @Test fun billPickersShareOneDisclosureAndCheckDatesBeforeSaving(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle{model.update{copy(english=false,panel=Panel.BillCreate,selectedBillId=null)}}
        ui.onNodeWithTag("bill-name").performTextInput("Internet rumah")
        chooseInsideSheet("bill-type")
        ui.onNodeWithTag("bill-type-Bill").assertIsSelected()
        chooseInsideSheet("bill-frequency")
        ui.onNodeWithTag("bill-type-Bill").assertDoesNotExist()
        ui.onNodeWithTag("bill-frequency-Monthly").performScrollTo().assertIsSelected()
        capture("cp27-frequency",dialog=true)
        chooseInsideSheet("bill-frequency-Weekly")
        val account="bill-account-"+book.manualAccounts().first().id
        chooseInsideSheet("bill-account")
        chooseInsideSheet(account)
        chooseInsideSheet("bill-account")
        ui.onNodeWithTag(account).performScrollTo().assertIsSelected()
        capture("cp27-account",dialog=true)
        backToForm(Panel.BillCreate)
        ui.onNodeWithTag(account).assertDoesNotExist()
        chooseInsideSheet("bill-start")
        chooseInsideSheet("bill-due")
        ui.onNodeWithTag("bill-start-"+book.asOf).assertDoesNotExist()
        ui.onNodeWithTag("bill-due-"+book.asOf.plusDays(2)).performScrollTo()
        capture("cp27-calendar",dialog=true)
        chooseInsideSheet("bill-due-"+book.asOf.plusDays(2))
        chooseInsideSheet("bill-end")
        chooseInsideSheet("bill-end-"+book.asOf.plusDays(1))
        ui.onNodeWithTag("bill-date-order").assertIsDisplayed()
        ui.onNodeWithTag("bill-save").assertIsNotEnabled()
        capture("cp27-order",dialog=true)
        chooseInsideSheet("bill-end")
        chooseInsideSheet("bill-end-"+book.asOf.plusDays(4))
        ui.onNodeWithTag("bill-date-order").assertDoesNotExist()
        ui.onNodeWithTag("bill-save").assertIsEnabled()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun trackerPickersKeepSelectionsAcrossSwitchAndBack(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle{model.update{copy(english=false,panel=Panel.TrackerCreate)}}
        chooseInsideSheet("tracker-rules")
        chooseInsideSheet("tracker-categories")
        val category="tracker-rule-category-"+book.orderedCategories().first{!it.protected}.id
        chooseInsideSheet(category)
        chooseInsideSheet("tracker-tags")
        ui.onNodeWithTag(category).assertDoesNotExist()
        val tag="tracker-tag-"+book.catalog.tags.first().id
        chooseInsideSheet(tag)
        ui.onNodeWithTag(tag).assertIsOn()
        capture("cp27-tags",dialog=true)
        chooseInsideSheet("tracker-categories")
        ui.onNodeWithTag(tag).assertDoesNotExist()
        ui.onNodeWithTag(category).performScrollTo().assertIsOn()
        capture("cp27-categories",dialog=true)
        backToForm(Panel.TrackerCreate)
        ui.onNodeWithTag(category).assertDoesNotExist()
        chooseInsideSheet("tracker-tags")
        ui.onNodeWithTag(tag).assertIsOn()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun selectingSameVehicleTypePreservesCustomDepreciation(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle{model.update{copy(english=false,panel=Panel.VehicleCreate)}}
        fun scooter(){
            chooseInsideSheet("vehicle-type")
            ui.onNodeWithTag("vehicle-type-search").assertIsDisplayed().performTextInput("scooter")
            chooseInsideSheet("vehicle-type-scooter")
        }
        scooter()
        chooseInsideSheet("vehicle-preset")
        chooseInsideSheet("vehicle-preset-custom")
        ui.onNodeWithTag("vehicle-rate").performScrollTo().performTextReplacement("20")
        scooter()
        ui.onNodeWithTag("vehicle-rate").performScrollTo().assertTextContains("20")
        chooseInsideSheet("vehicle-preset")
        ui.onNodeWithTag("vehicle-preset-custom").performScrollTo().assertIsSelected()
        capture("cp27-preset",dialog=true)
        ui.onNodeWithTag("vehicle-date").assertDoesNotExist()
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("vehicle-rate").performScrollTo().assertTextContains("20")
        chooseInsideSheet("vehicle-date")
        ui.onNodeWithTag("vehicle-preset-custom").assertDoesNotExist()
        backToForm(Panel.VehicleCreate)
        ui.onNodeWithTag("vehicle-date-"+book.asOf).assertDoesNotExist()
        ui.onNodeWithTag("vehicle-rate").performScrollTo().assertTextContains("20")
        assertSame(book,model.state.value.ledger)
    }

    @Test fun portfolioMapBlocksDuplicateAndRecoversBeforeReview(){
        start()
        val model=ui.activity.model
        val original=requireNotNull(model.state.value.ledger)
        val book=original.savePortfolio(Portfolio("import-p","Uji impor"))
        ui.runOnIdle{model.update{copy(english=false,ledger=book,panel=Panel.PortfolioDetail,portfolioId="import-p")}}
        chooseInsideSheet("portfolio-import")
        capture("cp27-upload",dialog=true)
        assertEquals(Panel.PortfolioImport,model.state.value.panel)
        ui.runOnIdle{model.pastePortfolioCsv("date,symbol,side,quantity,price,fee,currency\n"+book.asOf+",TEST,buy,10,5000,100,IDR")}
        ui.waitUntil(20000){ui.activity.model.state.value.portfolioImport.stage==CsvStage.Map}
        chooseInsideSheet("portfolio-map-price")
        ui.onNodeWithTag("portfolio-map-price-price").performScrollTo().assertIsSelected()
        capture("cp27-map",dialog=true)
        backToForm(Panel.PortfolioImport)
        ui.onNodeWithTag("portfolio-map-price-price").assertDoesNotExist()
        chooseInsideSheet("portfolio-map-price")
        chooseInsideSheet("portfolio-map-price-quantity")
        ui.onNodeWithTag("portfolio-map-warning").assertIsDisplayed()
        ui.onNodeWithTag("portfolio-import-review").assertIsNotEnabled()
        capture("cp27-duplicate",dialog=true)
        chooseInsideSheet("portfolio-map-price")
        chooseInsideSheet("portfolio-map-price-price")
        ui.onNodeWithTag("portfolio-map-warning").assertDoesNotExist()
        ui.onNodeWithTag("portfolio-import-review").assertIsEnabled()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun loanSourceReturnsToDraftWithoutPosting(){
        start()
        val model=ui.activity.model
        val initial=requireNotNull(model.state.value.ledger)
        val book=initial.changeLoan(LoanChange.Save("loan","Pinjaman uji",LoanKind.Personal,12_000_000,10_000_000,12.0,24,
            initial.asOf.minusMonths(2),900_000,1_000_000,31,"Pemberi uji","123",true))
        ui.runOnIdle{model.update{copy(ledger=book,english=false,panel=Panel.LoanPay,selectedLoanId="loan")}}
        ui.onNodeWithTag("loan-amount").performTextReplacement("1000000")
        val source="loan-source-"+book.manualAccounts()[1].id
        chooseInsideSheet("loan-source")
        chooseInsideSheet(source)
        chooseInsideSheet("loan-source")
        ui.onNodeWithTag(source).performScrollTo().assertIsSelected()
        capture("cp27-loan",dialog=true)
        backToForm(Panel.LoanPay)
        ui.onNodeWithTag(source).assertDoesNotExist()
        ui.onNodeWithTag("loan-after").assertExists()
        ui.onNodeWithTag("loan-pay-save").assertIsEnabled()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun missingIdentityPageReturnsToSignInWithoutOpeningAnyBook(){
        val model=ui.activity.model
        ui.waitUntil(20000){ui.activity.model.state.value.firstRun}
        ui.onNodeWithTag("start-identity").performClick()
        ui.runOnIdle{model.update{copy(identityLab=requireNotNull(identityLab).navigate(id.lajur.mobile.IdentityPage.NotFound))}}
        ui.onNodeWithTag("identity-sign-in").performScrollTo().assertIsDisplayed()
        capture("cp28-identity-missing")
        ui.onNodeWithTag("identity-sign-in").performClick()
        ui.onNodeWithTag("identity-submit").assertExists()
        assertNull(model.state.value.ledger)
        assertEquals(DiskStatus.Off,model.storage.state.value)
    }

    @Test fun categoryChoicesKeepTheDraftWhenSwitchingOrGoingBack(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle{model.update{copy(english=false,dark=true,panel=Panel.Categories)}}
        chooseInsideSheet("category-add")
        ui.onNodeWithTag("category-name").performTextInput("Perjalanan")
        chooseInsideSheet("category-parent")
        ui.onNodeWithTag("category-parent-root").performScrollTo().assertIsSelected()
        capture("cp28-parent",dialog=true)
        chooseInsideSheet("category-icons")
        ui.onNodeWithTag("category-parent-root").assertDoesNotExist()
        ui.onNodeWithTag("category-icon-wallet").assertIsSelected()
        chooseInsideSheet("category-tags")
        ui.onNodeWithTag("category-icon-wallet").assertDoesNotExist()
        val tag="category-tag-"+book.catalog.tags.first().id
        chooseInsideSheet(tag)
        ui.onNodeWithTag(tag).assertIsOn()
        capture("cp28-category-tags",dialog=true)
        backToForm(Panel.CategoryCreate)
        ui.onNodeWithTag(tag).assertDoesNotExist()
        chooseInsideSheet("category-tags")
        ui.onNodeWithTag(tag).assertIsOn()
        ui.onNodeWithTag("category-name").performScrollTo().assertTextContains("Perjalanan")
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-notnight-mdpi")
    fun generalChoicesExposeExpansionAndKeepLightLargeTypeInBounds(){
        start()
        val model=ui.activity.model
        val before=model.state.value.general
        ui.runOnIdle{
            model.update{copy(english=false,dark=false,panel=Panel.General)}
            ui.activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
        }
        chooseInsideSheet("general-account")
        ui.onNodeWithTag("general-account").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"Terbuka"))
        ui.onNodeWithTag("general-account-auto").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("general-account-auto").height>=48f)
        assertTrue(bounds("general-account-auto").width<bounds("general-account").width)
        capture("cp28-general-light",dialog=true)
        chooseInsideSheet("general-payment")
        ui.onNodeWithTag("general-account-auto").assertDoesNotExist()
        ui.onNodeWithTag("general-payment-cash").performScrollTo().assertIsDisplayed()
        capture("cp28-payment-light",dialog=true)
        backToForm(Panel.General)
        ui.onNodeWithTag("general-payment-auto").assertDoesNotExist()
        ui.onNodeWithTag("general-payment").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"Tertutup"))
        assertEquals(before,model.state.value.general)
    }

    @Test fun bankColumnChoicesDismissWithoutLeavingMapping(){
        start()
        val model=ui.activity.model
        val before=requireNotNull(model.state.value.ledger)
        ui.runOnIdle{
            model.update{copy(panel=Panel.StatementImport,english=false)}
            model.mapStatementText("date,posted,amount,note\n2026-12-01,2026-12-02,40000,Pengembalian")
        }
        ui.waitUntil(20000){ui.activity.model.state.value.csv.stage==CsvStage.Map}
        val mapping=model.state.value.csv.mapping
        chooseInsideSheet("csv-map-date")
        ui.onNodeWithTag("csv-map-date-date").performScrollTo().assertIsSelected()
        capture("cp28-bank-date",dialog=true)
        chooseInsideSheet("csv-map-amount")
        ui.onNodeWithTag("csv-map-date-date").assertDoesNotExist()
        ui.onNodeWithTag("csv-map-amount-amount").performScrollTo().assertIsSelected()
        backToForm(Panel.CsvImport)
        ui.onNodeWithTag("csv-map-amount-amount").assertDoesNotExist()
        assertEquals(CsvStage.Map,model.state.value.csv.stage)
        assertEquals(mapping,model.state.value.csv.mapping)
        assertSame(before,model.state.value.ledger)
    }

    @Test fun billingAndModelChoicesCancelWithoutChangingConfiguration(){
        start()
        val model=ui.activity.model
        val initial=model.state.value
        ui.runOnIdle{model.update{copy(panel=Panel.Billing,english=false)}}
        chooseInsideSheet("billing-scenario")
        ui.onNodeWithTag("billing-scenario-PastDue").performScrollTo().assertIsDisplayed()
        capture("cp28-billing",dialog=true)
        backToForm(Panel.Billing)
        ui.onNodeWithTag("billing-scenario-PastDue").assertDoesNotExist()
        ui.onNodeWithTag("billing-manage").assertIsNotEnabled()
        ui.runOnIdle{model.update{copy(panel=Panel.AiFeatures)}}
        chooseInsideSheet("ai-feature-Categorization")
        ui.onNodeWithTag("ai-pick-auto").performScrollTo().assertIsSelected()
        capture("cp28-ai",dialog=true)
        backToForm(Panel.AiFeatures)
        ui.onNodeWithTag("ai-pick-auto").assertDoesNotExist()
        assertEquals(initial.aiConfiguration,model.state.value.aiConfiguration)
        assertSame(initial.ledger,model.state.value.ledger)
    }

    @Test fun vehicleInventoryAndValuationUseNativeLedger(){
        start()
        val initial=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Inventory)}}
        capture("inventory-empty-id-390",dialog=true)
        ui.onNodeWithTag("vehicle-create").performClick()
        ui.onNodeWithTag("page-VehicleCreate").assertIsDisplayed()
        ui.onNodeWithTag("sheet-handle").assertDoesNotExist()
        ui.onNodeWithTag("backdrop").assertDoesNotExist()
        capture("vehicle-create-id-390",dialog=true)
        ui.onNodeWithTag("vehicle-name").performTextInput("Motor uji")
        ui.onNodeWithTag("vehicle-type").performScrollTo().performClick()
        ui.onNodeWithTag("vehicle-type-search").assertIsDisplayed().performTextInput("scooter")
        capture("cp46-vehicle-type")
        ui.onNodeWithTag("vehicle-type-scooter").performScrollTo().performClick()
        ui.onNodeWithTag("vehicle-make").performScrollTo().performTextReplacement("Honda")
        ui.onNodeWithTag("vehicle-model").performScrollTo().performTextReplacement("Scoopy")
        ui.onNodeWithTag("vehicle-price").performScrollTo().performTextReplacement("20000000")
        capture("vehicle-acquisition-id-390",dialog=true)
        ui.onNodeWithTag("vehicle-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.VehicleDetail}
        val id=ui.activity.model.state.value.selectedVehicleId!!
        val created=ui.activity.model.state.value.ledger!!
        assertEquals(20000000L,created.vehicleBalance(id))
        assertEquals(initial.entries,created.entries)
        capture("vehicle-detail-id-390",dialog=true)
        ui.onNodeWithTag("vehicle-chart-next").performScrollTo().performClick()
        ui.onNodeWithTag("vehicle-chart-prev").assertIsEnabled().performClick()
        ui.onNodeWithTag("vehicle-edit").performScrollTo()
        ui.onNodeWithTag("vehicle-edit").performClick()
        ui.onNodeWithTag("vehicle-mileage").performScrollTo().performTextReplacement("8500")
        ui.onNodeWithTag("vehicle-preset").performScrollTo().performClick()
        ui.onNodeWithTag("vehicle-preset-custom").performScrollTo().performClick()
        ui.onNodeWithTag("vehicle-rate").performScrollTo().performTextReplacement("20")
        capture("vehicle-edit-id-390",dialog=true)
        ui.onNodeWithTag("vehicle-save").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.VehicleDetail}
        val revised=ui.activity.model.state.value.ledger!!
        assertEquals(created.vehicleBalance(id),revised.vehicleBalance(id))
        assertEquals(8500,revised.vehicle(id)!!.mileage)
        assertEquals(VehiclePreset.Custom,revised.vehicle(id)!!.method.preset)
        assertEquals(created.vehicle(id)!!.purchasePrice,revised.vehicle(id)!!.purchasePrice)
        ui.onNodeWithTag("vehicle-override").performClick()
        ui.onNodeWithTag("vehicle-override-amount").performTextReplacement("18000000")
        capture("vehicle-override-id-390",dialog=true)
        ui.onNodeWithTag("vehicle-override-save").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.VehicleDetail}
        val adjusted=ui.activity.model.state.value.ledger!!
        assertEquals(18000000L,adjusted.vehicleBalance(id))
        assertEquals(initial.months.first().income,adjusted.months.first().income)
        assertEquals(initial.months.first().expense,adjusted.months.first().expense)
        ui.onNodeWithTag("vehicle-tab-1").performScrollTo().performClick()
        capture("vehicle-activity-id-390",dialog=true)
        ui.onNodeWithTag("vehicle-tab-2").performScrollTo().performClick()
        capture("vehicle-info-id-390",dialog=true)
        ui.runOnIdle{ui.activity.model.update{copy(dark=false)}}
        capture("vehicle-info-light-id-390",dialog=true)
        ui.onNodeWithTag("vehicle-tab-0").performScrollTo().performClick()
        capture("vehicle-detail-light-id-390",dialog=true)
        ui.onNodeWithTag("vehicle-tab-2").performScrollTo().performClick()
        ui.runOnIdle{ui.activity.model.update{copy(dark=true)}}
        ui.onNodeWithTag("vehicle-delete").performScrollTo().performClick()
        capture("vehicle-delete-id-390",dialog=true)
        ui.onNodeWithTag("vehicle-delete-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Inventory}
        assertEquals(initial.balances,ui.activity.model.state.value.ledger!!.balances)
        assertEquals(initial.entries,ui.activity.model.state.value.ledger!!.entries)
    }

    @Test fun loanCreationAndPaymentUseNativeLedger(){
        start()
        val initial=ui.activity.model.state.value.ledger!!
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Loans)}}
        capture("loans-empty-id-390",dialog=true)
        ui.onNodeWithTag("loan-create").performClick()
        capture("loan-create-top-id-390",dialog=true)
        ui.onNodeWithTag("loan-name").performTextInput("Pinjaman uji")
        ui.onNodeWithTag("loan-original").performScrollTo().performTextReplacement("12000000")
        ui.onNodeWithTag("loan-same").performScrollTo().performClick()
        ui.onNodeWithTag("loan-rate").performScrollTo().performTextReplacement("12")
        ui.onNodeWithTag("loan-planned").performScrollTo().performTextReplacement("1000000")
        capture("loan-create-id-390",dialog=true)
        ui.onNodeWithTag("loan-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.LoanDetail}
        val created=ui.activity.model.state.value.ledger!!
        val id=ui.activity.model.state.value.selectedLoanId!!
        assertEquals(12000000L,created.outstanding(id))
        assertEquals(initial.entries,created.entries)
        capture("loan-detail-id-390",dialog=true)
        ui.onNodeWithText("12%",useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithText("%%",substring=true,useUnmergedTree=true).assertDoesNotExist()
        ui.onNodeWithTag("loan-chart-prev").assertIsNotEnabled()
        ui.onNodeWithTag("loan-chart-next").performScrollTo().performClick()
        ui.onNodeWithTag("loan-chart-label").assertTextEquals("Bulan 1")
        ui.onNodeWithTag("loan-chart-prev").performClick()
        ui.onNodeWithTag("loan-chart-label").assertTextEquals("Sekarang")
        assertEquals(created,ui.activity.model.state.value.ledger)
        ui.onNodeWithTag("loan-pay").performScrollTo()
        ui.onNodeWithTag("loan-pay").performClick()
        ui.onNodeWithTag("loan-amount").performTextReplacement("1000000")
        ui.onNodeWithTag("loan-after").assertExists()
        capture("loan-pay-id-390",dialog=true)
        ui.onNodeWithTag("loan-pay-save").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.LoanDetail}
        val paid=ui.activity.model.state.value.ledger!!
        assertEquals(11000000L,paid.outstanding(id))
        assertEquals(initial.entries.size+2,paid.entries.size)
        assertEquals(created.months.first().closing,paid.months.first().closing)
        val row=paid.loanPayments(id).single()
        ui.onNodeWithTag("loan-payment-"+row.id).performScrollTo().performClick()
        capture("loan-payment-detail-id-390",dialog=true)
        ui.onNodeWithTag("loan-payment-delete").performScrollTo().performClick()
        capture("loan-payment-delete-id-390",dialog=true)
        ui.onNodeWithTag("loan-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.LoanDetail}
        assertEquals(created.balances,ui.activity.model.state.value.ledger!!.balances)
    }

    @Test fun linkedLoanPaymentCanBeRestoredFromNativeReceipt(){
        start()
        val initial=ui.activity.model.state.value.ledger!!
        val ledger=initial.changeLoan(LoanChange.Save("link-loan","Pinjaman tautan",LoanKind.Personal,10000000,10000000,0.0,12,
            initial.asOf,500000,1000000,15,"","",true))
        val made=ledger.simulate(ledger.begin().copy(key="loan-expense-ui",digits="150000",note="Cicilan uji"))
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.LoanDetail,selectedLoanId="link-loan",ledger=made)}}
        ui.onNodeWithTag("loan-link").performScrollTo().performClick()
        val choice=ui.onNodeWithTag("loan-link-loan-expense-ui").performScrollTo()
        choice.assertIsOff()
        val before=choice.fetchSemanticsNode().boundsInRoot
        choice.performClick().assertIsOn()
        assertEquals(before.width,choice.fetchSemanticsNode().boundsInRoot.width)
        capture("loan-link-id-390",dialog=true)
        ui.onNodeWithTag("loan-link-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.LoanDetail}
        val linked=ui.activity.model.state.value.ledger!!
        assertEquals(9850000L,linked.outstanding("link-loan"))
        val item=linked.entries.single{it.id=="loan-expense-ui"}
        ui.runOnIdle{ui.activity.model.update{copy(panel=Panel.Receipt,receipt=item,receiptOrigin=Panel.LoanDetail)}}
        ui.onNodeWithTag("receipt-duplicate").assertDoesNotExist()
        ui.onNodeWithTag("receipt-edit").assertDoesNotExist()
        ui.onNodeWithTag("receipt-loan").performScrollTo().performClick()
        ui.onNodeWithTag("loan-unlink").performScrollTo().performClick()
        capture("loan-unlink-id-390",dialog=true)
        ui.onNodeWithTag("loan-unlink-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.LoanDetail}
        val after=ui.activity.model.state.value.ledger!!
        assertEquals(made.balances,after.balances)
        assertEquals(made.entries.single{it.id=="loan-expense-ui"},after.entries.single{it.id=="loan-expense-ui"})
        ui.runOnIdle{ui.activity.model.update{copy(dark=false)}}
        capture("loan-detail-light-id-390",dialog=true)
    }

    @Test fun budgetDetailAssignmentAndCreationPreserveCash(){
        start()
        val initial=ui.activity.model.state.value.ledger!!
        val ledger=initial.changeCategory(CategoryChange.Save("budget-new","Kategori uji","#4384ce","food-20-filled",null,emptySet(),false,true))
        val plan=ledger.catalog.budget!!
        val line=plan.lines.first()
        ui.runOnIdle { ui.activity.model.update{copy(english=false,panel=Panel.Budget,ledger=ledger)} }
        capture("budget-overview-id-390",dialog=true)
        ui.onNodeWithTag("budget-"+line.id).performScrollTo().performClick()
        capture("budget-line-detail-id-390",dialog=true)
        ui.onNodeWithTag("budget-assign").performClick()
        ui.onNodeWithTag("budget-assign-amount").performTextReplacement("1200000")
        capture("budget-assign-id-390",dialog=true)
        ui.onNodeWithTag("budget-assign-save").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.BudgetLineDetail}
        val assigned=ui.activity.model.state.value.ledger!!
        assertEquals(1200000L,assigned.catalog.budget!!.lines.first().assigned)
        assertEquals(ledger.balances,assigned.balances)
        ui.runOnIdle{ui.activity.model.update{back()}}
        ui.onNodeWithTag("budget-create").performScrollTo().performClick()
        ui.onNodeWithTag("budget-line-name").performTextInput("Alokasi uji")
        ui.onNodeWithTag("budget-category-budget-new").performScrollTo().performClick()
        capture("budget-line-create-id-390",dialog=true)
        ui.onNodeWithTag("budget-line-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.BudgetLineDetail}
        val created=ui.activity.model.state.value.ledger!!
        val id=ui.activity.model.state.value.selectedBudgetLineId!!
        assertEquals(setOf("budget-new"),created.catalog.budget!!.lines.single{it.id==id}.categoryIds)
        ui.onNodeWithTag("budget-delete").performScrollTo().performClick()
        capture("budget-delete-id-390",dialog=true)
        ui.onNodeWithTag("budget-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Budget}
        val after=ui.activity.model.state.value.ledger!!
        assertEquals(assigned.catalog.budget,after.catalog.budget)
        assertEquals(ledger.balances,after.balances)
        assertEquals(ledger.entries,after.entries)
    }

    @Test fun recurringScheduleDetailAndMarkOnlyDoNotMoveMoney() {
        start()
        val original=ui.activity.model.state.value.ledger!!
        val bill=original.bills.first()
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Bills)}}
        ui.onNodeWithTag("bill-row-"+bill.id).performScrollTo().performClick()
        capture("bill-detail-id-390",dialog=true)
        ui.onNodeWithTag("bill-pay").performScrollTo().performClick()
        ui.onNodeWithTag("bill-pay-mark").assertIsSelected()
        capture("bill-pay-id-390",dialog=true)
        ui.onNodeWithTag("bill-pay-confirm").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.BillDetail}
        val after=ui.activity.model.state.value.ledger!!
        assertEquals(original.balances,after.balances)
        assertEquals(original.entries,after.entries)
        assertEquals(bill.frequency.after(requireNotNull(bill.due),bill.anchorDay),after.bills.single{it.id==bill.id}.due)
        ui.runOnIdle{ui.activity.model.update{copy(panel=Panel.Bills,selectedBillId=null)}}
        ui.onNodeWithTag("bill-create").performScrollTo().performClick()
        ui.onNodeWithTag("bill-name").performTextInput("Jadwal uji")
        ui.onNodeWithTag("bill-amount").performScrollTo().performTextInput("120000")
        capture("bill-create-id-390",dialog=true)
        ui.onNodeWithTag("bill-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.BillDetail}
        val created=ui.activity.model.state.value.ledger!!
        val id=ui.activity.model.state.value.selectedBillId!!
        assertEquals(120000L,created.bills.single{it.id==id}.amount)
        ui.onNodeWithTag("bill-tab-2").performScrollTo().performClick()
        ui.onNodeWithTag("bill-delete").performScrollTo().performClick()
        capture("bill-delete-id-390",dialog=true)
        ui.onNodeWithTag("bill-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Bills}
        assertEquals(original.balances,ui.activity.model.state.value.ledger!!.balances)
        assertEquals(after.bills,ui.activity.model.state.value.ledger!!.bills)
    }

    @Test fun trashDetailRestoreAndPermanentDeleteUseAtomicBatches() {
        start()
        val original=ui.activity.model.state.value.ledger!!
        val transfer=original.entries.first{it.transfer!=null}
        val expense=original.entries.first{it.isCashFlow}
        val inTrash=original.trash(transfer.id).trash(expense.id)
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Trash,ledger=inTrash)}}
        capture("trash-list-id-390",dialog=true)
        ui.onNodeWithTag("trash-restore-all").performClick()
        val heading=ui.onNodeWithText("Pulihkan semua?").fetchSemanticsNode().boundsInRoot
        val body=ui.onNodeWithText("2 item dipulihkan ke status awal; saldo aktual dihitung kembali.").fetchSemanticsNode().boundsInRoot
        assertTrue(body.top>=heading.bottom)
        capture("trash-restore-all-confirm-id-390",dialog=true)
        ui.onNodeWithText("Batal").performClick()
        val batch=inTrash.deleted.first()
        ui.onNodeWithTag("trash-row-"+batch.key).performScrollTo().performClick()
        capture("trash-transfer-detail-id-390",dialog=true)
        ui.onNodeWithTag("trash-restore").performScrollTo().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Trash}
        val restored=ui.activity.model.state.value.ledger!!
        assertEquals(2,restored.entries.count{it.transfer==transfer.transfer})
        assertEquals(1,restored.deleted.size)
        ui.onNodeWithTag("trash-purge-all").performClick()
        capture("trash-purge-confirm-id-390",dialog=true)
        ui.onNodeWithTag("trash-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Trash}
        val after=ui.activity.model.state.value.ledger!!
        assertTrue(after.deleted.isEmpty())
        assertEquals(restored.balances,after.balances)
        assertEquals(restored.entries,after.entries)
    }

    @Test fun trackerRulesAllowIndependentSelectionWithoutPosting(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(panel=Panel.Trackers)}}
        ui.onNodeWithTag("tracker-create").performClick()
        ui.onNodeWithTag("tracker-rules").performScrollTo().assertIsOff().performClick().assertIsOn()
        ui.onNodeWithTag("tracker-categories").performScrollTo().performClick()
        val picks=book.orderedCategories().filterNot{it.protected}.take(2).map{
            ui.onNodeWithTag("tracker-rule-category-"+it.id)
        }
        assertEquals(2,picks.size)
        for(pick in picks)pick.performScrollTo().assertIsOff().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Checkbox)
        ).performClick().assertIsOn()
        picks.first().performScrollTo().assertIsOn().performClick().assertIsOff()
        picks.last().assertIsOn()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun trackerCreatesLinksRejectsAndDeletesWithoutChangingTransactions() {
        start()
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Trackers)}}
        val before=ui.activity.model.state.value.ledger!!
        val row=before.entries.first()
        ui.onNodeWithTag("tracker-create").performClick()
        ui.onNodeWithTag("tracker-name").performTextInput("Pelacak uji")
        ui.onNodeWithTag("tracker-limit").performScrollTo().performTextInput("750000")
        capture("tracker-create-id-390",dialog=true)
        ui.onNodeWithTag("tracker-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.TrackerDetail}
        val id=ui.activity.model.state.value.selectedEntityId!!
        ui.onNodeWithTag("tracker-link").performScrollTo().performClick()
        ui.onNodeWithTag("tracker-link-row-"+row.id).performScrollTo().performClick()
        ui.onNodeWithTag("tracker-link-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.TrackerDetail}
        assertTrue(row.id in ui.activity.model.state.value.ledger!!.catalog.trackers.single{it.id==id}.manualLinks)
        capture("tracker-managed-id-390",dialog=true)
        ui.onNodeWithTag("tracker-unlink-mode").performScrollTo().performClick()
        ui.onNodeWithTag("tracker-unlink-"+row.id).performScrollTo().performClick()
        ui.onNodeWithTag("tracker-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.TrackerDetail}
        assertTrue(row.id in ui.activity.model.state.value.ledger!!.catalog.trackers.single{it.id==id}.rejected)
        ui.onNodeWithTag("tracker-tab-2").performScrollTo().performClick()
        ui.onNodeWithTag("tracker-delete").performScrollTo().performClick()
        capture("tracker-delete-id-390",dialog=true)
        ui.onNodeWithTag("tracker-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Trackers}
        val after=ui.activity.model.state.value.ledger!!
        assertEquals(before.entries,after.entries);assertEquals(before.balances,after.balances)
    }

    @Test fun goalCreateEditArchiveRestoreAndDeleteNeverMovesMoney() {
        start()
        ui.runOnIdle{ui.activity.model.update{copy(english=false,panel=Panel.Goals)}}
        val before=ui.activity.model.state.value.ledger!!
        ui.onNodeWithTag("goal-create").performClick()
        ui.onNodeWithTag("goal-name").performTextInput("Dana uji")
        ui.onNodeWithTag("goal-target").performTextInput("10000000")
        ui.onNodeWithTag("goal-monthly").performScrollTo().performTextInput("500000")
        capture("goal-create-id-390",dialog=true)
        ui.onNodeWithTag("goal-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.GoalDetail}
        val id=ui.activity.model.state.value.selectedEntityId!!
        ui.onNodeWithTag("goal-tab-2").performScrollTo().performClick()
        ui.onNodeWithTag("goal-edit").performScrollTo().performClick()
        ui.onNodeWithTag("goal-name").performTextReplacement("Dana uji baru")
        ui.onNodeWithTag("goal-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.GoalDetail}
        assertEquals("Dana uji baru",ui.activity.model.state.value.ledger!!.catalog.goals.single{it.id==id}.name)
        capture("goal-managed-id-390",dialog=true)
        ui.onNodeWithTag("goal-tab-2").performScrollTo().performClick()
        ui.onNodeWithTag("goal-archive").performScrollTo().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.ledger!!.catalog.goals.single{it.id==id}.status==GoalStatus.Archived}
        ui.onNodeWithTag("goal-archive").performScrollTo().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.ledger!!.catalog.goals.single{it.id==id}.status==GoalStatus.Active}
        ui.onNodeWithTag("goal-delete").performScrollTo().performClick()
        capture("goal-delete-id-390",dialog=true)
        ui.onNodeWithTag("goal-confirm").performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Goals}
        val after=ui.activity.model.state.value.ledger!!
        assertFalse(after.catalog.goals.any{it.id==id})
        assertEquals(before.balances,after.balances)
        assertEquals(before.entries,after.entries)
    }

    @Test fun categoryCreateHierarchyEditDeleteAndInlineDraftPreserveBalances() {
        start()
        ui.runOnIdle { ui.activity.model.update { copy(english=false,panel=Panel.Categories) } }
        val before=ui.activity.model.state.value.ledger!!
        ui.onNodeWithTag("category-add").performClick()
        ui.onNodeWithTag("category-name").performTextInput("Kategori Uji")
        capture("category-create-id-390",dialog=true)
        ui.onNodeWithTag("category-icons").performScrollTo().performClick()
        ui.onNodeWithTag("category-icon-wallet").performScrollTo().assertIsSelected()
        capture("category-icons-id-390")
        val work = ui.onNodeWithTag("category-icon-briefcase")
        work.assertContentDescriptionEquals("Kerja")
        val target = bounds("category-icon-briefcase")
        assertTrue(target.width >= 48 && target.height >= 48)
        work.performScrollTo().performClick()
        ui.onNodeWithText("Kerja").assertExists()
        ui.onNodeWithTag("category-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.CategoryDetail}
        val id=ui.activity.model.state.value.selectedEntityId!!
        assertEquals("briefcase-20-filled", ui.activity.model.state.value.ledger!!.categories.single { it.id == id }.icon)
        ui.onNodeWithTag("category-child").performClick()
        ui.onNodeWithTag("category-name").performTextInput("Subkategori Uji")
        ui.onNodeWithTag("category-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.CategoryDetail}
        val child=ui.activity.model.state.value.selectedEntityId!!
        assertEquals(id,ui.activity.model.state.value.ledger!!.categories.single{it.id==child}.parentId)
        ui.onNodeWithTag("category-edit").performClick()
        ui.onNodeWithTag("category-name").performTextReplacement("Subkategori Baru")
        ui.onNodeWithTag("category-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.CategoryDetail}
        assertEquals("Subkategori Baru",ui.activity.model.state.value.ledger!!.categories.single{it.id==child}.name)
        capture("category-detail-id-390",dialog=true)
        ui.onNodeWithTag("category-delete").performScrollTo().performClick()
        capture("category-delete-id-390",dialog=true)
        ui.onNodeWithTag("category-confirm").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Categories}
        assertFalse(ui.activity.model.state.value.ledger!!.categories.any{it.id==child})
        ui.runOnIdle{ui.activity.model.update{copy(panel=null)}}
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").performTextInput("42000")
        ui.runOnIdle{ui.activity.model.update{copy(panel=Panel.Category)}}
        val draft=ui.activity.model.state.value.draft!!
        ui.onNodeWithTag("picker-category-create").performClick()
        ui.onNodeWithTag("category-name").performTextInput("Kategori dari transaksi")
        ui.onNodeWithTag("category-save").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.activity.model.state.value.panel==Panel.Editor}
        val after=ui.activity.model.state.value
        assertEquals("Kategori dari transaksi",after.draft!!.category.name)
        assertEquals(draft.key,after.draft!!.key)
        assertEquals(draft.digits,after.draft!!.digits)
        assertEquals(before.balances,after.ledger!!.balances)
    }

    @Test fun accountCreateEditSortAndReconciliationPreserveHistory() {
        start()
        ui.runOnIdle { ui.activity.model.update {copy(english=false,tab=Tab.Accounts)} }
        val before=ui.activity.model.state.value.ledger!!
        ui.onNodeWithContentDescription("Tambah akun").performClick()
        ui.onNodeWithTag("account-name").performTextInput("Dompet Uji")
        ui.onNodeWithTag("account-opening").performScrollTo().performTextReplacement("250000")
        ui.onNodeWithTag("account-kind").performScrollTo().performClick()
        ui.onNodeWithTag("account-kind-cash").performScrollTo().performClick()
        ui.onNodeWithTag("account-payment").performScrollTo().performClick()
        ui.onNodeWithTag("account-payment-cash").performScrollTo().performClick()
        capture("account-create-id-390",dialog=true)
        ui.onNodeWithTag("account-save").assertIsDisplayed().performClick()
        ui.waitUntil(20_000){ui.activity.model.state.value.panel==Panel.AccountDetail}
        val created=ui.activity.model.state.value
        val id=created.selectedAccountId!!
        assertEquals(250000L,created.ledger!!.balances.entries.single{it.key.id==id}.value)
        assertEquals(before.months.drop(1).map{it.closing},created.ledger!!.months.drop(1).map{it.closing})
        capture("account-detail-id-390",dialog=true)
        ui.onNodeWithTag("account-edit").performClick()
        ui.onNodeWithTag("account-name").performTextReplacement("Dompet Uji Baru")
        ui.onNodeWithTag("account-save").assertIsDisplayed().performClick()
        ui.waitUntil(20_000){ui.activity.model.state.value.panel==Panel.AccountDetail}
        assertEquals("Dompet Uji Baru",ui.activity.model.state.value.ledger!!.accounts.single{it.id==id}.name)
        ui.onNodeWithTag("account-adjust").performClick()
        ui.onNodeWithTag("adjust-target").performTextInput("300000")
        ui.onNodeWithTag("adjust-mode-1").performClick()
        ui.onNodeWithTag("adjust-amount").performTextInput("50000")
        ui.onNodeWithTag("adjust-direction-1").performClick()
        ui.onNodeWithTag("adjust-preview").assertTextEquals("Rp200.000")
        ui.onNodeWithTag("adjust-mode-0").performClick()
        ui.onNodeWithTag("adjust-target").assertExists()
        ui.onNodeWithTag("adjust-preview").assertTextEquals("Rp300.000")
        capture("account-adjust-id-390",dialog=true)
        ui.onNodeWithTag("adjust-save").assertIsDisplayed().performClick()
        ui.waitUntil(20_000){ui.activity.model.state.value.panel==Panel.AccountDetail}
        val revised=ui.activity.model.state.value.ledger!!
        assertEquals(300000L,revised.balances.entries.single{it.key.id==id}.value)
        assertEquals(before.months.map{it.income to it.expense},revised.months.map{it.income to it.expense})
        assertEquals(50000L,revised.entries.single{it.balanceAdjustment}.signed)
        ui.onNodeWithTag("account-undo-adjustment").performScrollTo().performClick()
        val undone=ui.activity.model.state.value
        assertEquals(250000L,undone.ledger!!.balances.entries.single{it.key.id==id}.value)
        assertTrue(undone.ledger!!.entries.none{it.balanceAdjustment})
        assertNull(undone.correctionUndoAccountId)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("account-sort").performScrollTo().performClick()
        ui.onNodeWithTag("account-sort-Balance").performClick()
        assertEquals(AccountSort.Balance,ui.activity.model.state.value.accountSort)
    }

    @Test fun transactionGroupCreateEditAndDissolveKeepLedgerUnchanged() {
        start()
        ui.runOnIdle { ui.activity.model.update {copy(english=false,panel=Panel.Groups)} }
        val before=ui.activity.model.state.value.ledger!!
        val grouped=before.catalog.groups.flatMap{it.transactionIds}.toSet()
        val candidates=(before.entries+before.planned).filter{it.id !in grouped}
        val rows=candidates.take(12).filter{it.transfer==null}.take(2)
        assertEquals(2,rows.size)
        ui.onNodeWithTag("group-create").performClick()
        ui.onNodeWithTag("group-name").performTextInput("Grup uji")
        rows.forEach{ui.onNodeWithTag("group-pick-"+it.id).performScrollTo().assertIsOff().performClick().assertIsOn()}
        ui.onNodeWithTag("group-count").assertTextEquals("2/50 anggota")
        capture("group-create-id-390",dialog=true)
        ui.onNodeWithTag("group-save").assertIsDisplayed().performClick()
        ui.waitUntil(20_000){ui.activity.model.state.value.panel==Panel.GroupDetail}
        val id=ui.activity.model.state.value.selectedGroupId!!
        assertEquals(rows.map{it.id}.toSet(),ui.activity.model.state.value.ledger!!.catalog.groups.single{it.id==id}.transactionIds)
        capture("group-detail-id-390",dialog=true)
        ui.onNodeWithTag("group-manage").performScrollTo().performClick()
        capture("cp34-group-manage")
        ui.onNodeWithTag("group-edit").performScrollTo().performClick()
        ui.onNodeWithTag("group-name").performTextReplacement("Grup nama baru")
        ui.onNodeWithTag("group-save").assertIsDisplayed().performClick()
        ui.waitUntil(20_000){ui.activity.model.state.value.panel==Panel.GroupDetail}
        ui.onNodeWithText("Grup nama baru").assertIsDisplayed()
        ui.onNodeWithTag("group-manage").performScrollTo().performClick()
        ui.onNodeWithTag("group-remove-"+rows[0].id).performScrollTo().performClick()
        ui.onNodeWithText("Bubarkan").assertIsDisplayed()
        capture("group-dissolve-id-390",dialog=true)
        ui.onNodeWithTag("group-confirm").performClick()
        ui.waitUntil(20_000){ui.activity.model.state.value.panel==Panel.Groups}
        val after=ui.activity.model.state.value.ledger!!
        assertEquals(before.entries,after.entries)
        assertEquals(before.planned,after.planned)
        assertEquals(before.balances,after.balances)
        assertEquals(before.catalog.groups,after.catalog.groups)
    }

    @Test fun investmentProjectionShowsRealInputsAndInteractiveChart() {
        start()
        ui.runOnIdle { ui.activity.model.update { copy(panel=Panel.Report,report=ReportKind.InvestmentCalculator,english=false) } }
        ui.onNodeWithText("Kalkulator investasi").assertIsDisplayed()
        ui.onNodeWithTag("projection-real").assertExists()
        capture("investment-calculator-id-390", dialog=true)
        assertTrue("Nominal projection must fit one legible line", bounds("projection-amount-Nilai nominal").height <= 34f)
        ui.onNodeWithTag("projection-configure").performClick()
        ui.onNodeWithTag("projection-initial").performScrollTo().assertIsDisplayed()
        capture("investment-config-id-390", dialog=true)
        ui.onNodeWithTag("projection-seed-3").performScrollTo().performClick()
        ui.onNodeWithTag("projection-seed-3").assertIsSelected()
        ui.onNodeWithTag("projection-step-1").performScrollTo().performClick()
        ui.onNodeWithTag("projection-years").performScrollTo().performTextReplacement("0")
        ui.onNodeWithTag("projection-years").assertTextContains("0")
        ui.onNodeWithTag("projection-results").assertIsDisplayed().performClick()
        ui.onNodeWithTag("projection-chart").performScrollTo().assertIsDisplayed()
            .performTouchInput { click(center) }
        ui.onNodeWithText("Bulan 0").assertExists()
        capture("investment-chart-zero-id-390", dialog=true)
        ui.onNodeWithTag("close").performClick()
    }

    @Test fun defaultIndonesianAndCapturePolicy() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        // This capture uses the six-account comparison fixture. The start-demo journey tests the extended book.
        ui.runOnIdle { ui.activity.model.exploreSample(includeExamples=false) }
        ui.waitUntil(20_000) { ui.activity.model.state.value.ledger != null }
        assertEquals(false, ui.activity.model.state.value.english)
        assertEquals(0, ui.activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE)
        ui.onNodeWithText("Rp101.288.000").assertExists()
        ui.runOnIdle { ui.activity.model.update { copy(dark = false) } }
        capture("dashboard-light-id-390")
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("sheet").assertIsDisplayed()
        capture("directory-light-id-390", dialog = true)
        ui.onNodeWithTag("close").performClick()
    }

    @Test fun entityDetailsRemainReachableAndBackRestoresList() {
        start()
        val ledger = requireNotNull(ui.activity.model.state.value.ledger)
        ui.runOnIdle { ui.activity.model.update { copy(english = false, panel = Panel.Goals) } }
        val goal = ledger.catalog.goals.first()
        ui.onNodeWithTag("goal-" + goal.id).performClick()
        ui.onNodeWithText("Detail tujuan").assertIsDisplayed()
        capture("goal-detail-id-390", dialog = true)
        val account = goal.shares.first().accountId
        ui.onNodeWithTag("goal-account-"+account).performScrollTo().performClick()
        assertEquals(Panel.AccountDetail, ui.activity.model.state.value.panel)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithText("Detail tujuan").assertIsDisplayed()
        assertEquals(goal.id, ui.activity.model.state.value.selectedEntityId)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("goal-" + goal.id).assertExists()
        ui.runOnIdle { ui.activity.model.update { copy(panel = Panel.Trackers) } }
        val tracker = ledger.catalog.trackers.first()
        ui.onNodeWithTag("tracker-" + tracker.id).performClick()
        ui.onNodeWithText("Detail pelacak").assertIsDisplayed()
        capture("tracker-detail-id-390", dialog = true)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("tracker-" + tracker.id).assertExists()
        ui.runOnIdle { ui.activity.model.update { copy(panel = Panel.PayeeDirectory) } }
        val payee = ledger.catalog.payees.first()
        ui.onNodeWithTag("payee-" + payee.id).performClick()
        ui.onNodeWithText("Detail penerima / pengirim").assertIsDisplayed()
        capture("payee-detail-id-390", dialog = true)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("payee-" + payee.id).assertExists()
    }

    @Test fun sheetRetargetsHeightAndCaptureIncludesUnderlyingApp() {
        animationScale(1f)
        start()
        ui.runOnIdle { ui.activity.model.openEditor() }
        ui.mainClock.autoAdvance = false
        try {
            ui.mainClock.advanceTimeBy(1000)
            val before = bounds("sheet").height
            capture("sheet-editor-height-start")
            ui.runOnIdle { ui.activity.model.update { copy(panel = Panel.Payment) } }
            val shrinking = mutableListOf<Float>()
            repeat(5) {
                ui.mainClock.advanceTimeBy(32)
                shrinking += bounds("sheet").height
                if (it == 2) {
                    val gap = bounds("close").top - bounds("sheet").top
                    assertTrue("Header left the moving sheet edge: $gap", gap in 0f..24f)
                    capture("sheet-height-travel-96ms")
                }
            }
            ui.mainClock.advanceTimeBy(1000)
            val end = bounds("sheet").height
            capture("sheet-payment-height-end")
            assertTrue("Different content must produce different measured heights: $before → $end",
                kotlin.math.abs(before - end) > 32f)
            assertTrue("Shrinking optical surface must occupy multiple intermediate heights: $before → $shrinking → $end",
                shrinking.filter { it > minOf(before, end) + 1f && it < maxOf(before, end) - 1f }.distinct().size >= 2)
            ui.runOnIdle { ui.activity.model.update { copy(panel = Panel.Editor) } }
            val growing = mutableListOf<Float>()
            repeat(5) {
                ui.mainClock.advanceTimeBy(32)
                growing += bounds("sheet").height
            }
            ui.mainClock.advanceTimeBy(1000)
            val restored = bounds("sheet").height
            assertTrue("Growing optical surface must occupy multiple intermediate heights: $end → $growing → $restored",
                growing.filter { it > minOf(end, restored) + 1f && it < maxOf(end, restored) - 1f }.distinct().size >= 2)
            assertEquals("Returning to editor must restore its measured height", before, restored, 2f)
        } finally { ui.mainClock.autoAdvance = true }
    }

    @Test fun inlineMetadataCreationPreservesTransactionDraftAndBalances() {
        start()
        ui.runOnIdle { ui.activity.model.update { copy(english = false) } }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").performTextInput("42000")
        ui.runOnIdle { ui.activity.model.update { copy(panel = Panel.Payee) } }
        val original = requireNotNull(ui.activity.model.state.value.draft)
        val before = requireNotNull(ui.activity.model.state.value.ledger).balances
        ui.onNodeWithTag("picker-add-payee").performScrollTo().performClick()
        ui.onNodeWithTag("metadata-name").performTextInput("Kopi Uji Lokal")
        capture("payee-create-id-390")
        ui.onNodeWithTag("metadata-save").assertIsDisplayed().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.panel == Panel.Editor }
        val session = ui.activity.model.state.value
        val payee = requireNotNull(session.ledger).catalog.payee(session.draft?.payeeId)
        assertEquals("Kopi Uji Lokal",payee?.name)
        assertEquals(original.digits,session.draft?.digits)
        assertEquals(original.key,session.draft?.key)
        assertEquals(before,session.ledger!!.balances)
        ui.runOnIdle { ui.activity.model.update { copy(panel = Panel.Tags) } }
        ui.onNodeWithTag("picker-add-tag").performScrollTo().performClick()
        ui.onNodeWithTag("metadata-name").performTextInput("Tag Uji Lokal")
        capture("tag-create-id-390")
        ui.onNodeWithTag("metadata-save").assertIsDisplayed().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.panel == Panel.Tags }
        val after=ui.activity.model.state.value
        val tag=after.ledger!!.catalog.tags.single{it.name=="Tag Uji Lokal"}
        assertTrue(tag.id in after.draft!!.tagIds)
        assertEquals(original.digits,after.draft!!.digits)
        assertEquals(before,after.ledger!!.balances)
        ui.onNodeWithTag("tags-done").performScrollTo().performClick()
        assertEquals(Panel.Editor,ui.activity.model.state.value.panel)
    }

    @Test fun payeeManagementUsesNativeFormAndConfirmation() {
        start()
        ui.runOnIdle { ui.activity.model.update { copy(english=false,panel=Panel.PayeeDirectory) } }
        val ledger = requireNotNull(ui.activity.model.state.value.ledger)
        ui.onNodeWithTag("add-payee-directory").performClick()
        ui.onNodeWithTag("metadata-name").performTextInput("Penerima Uji")
        ui.onNodeWithTag("metadata-save").assertIsDisplayed().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.panel==Panel.PayeeDetail }
        ui.onNodeWithTag("payee-manage").performScrollTo().performClick()
        ui.onNodeWithTag("edit-payee").performScrollTo().performClick()
        ui.onNodeWithTag("metadata-name").performTextReplacement("Penerima Uji Baru")
        ui.onNodeWithTag("metadata-save").assertIsDisplayed().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.panel==Panel.PayeeDetail }
        val after=ui.activity.model.state.value
        val created=after.ledger!!.catalog.payee(after.selectedEntityId)!!
        assertEquals("Penerima Uji Baru",created.name)
        assertTrue("Penerima Uji" in created.aliases)
        ui.onNodeWithTag("payee-manage").performScrollTo().performClick()
        ui.onNodeWithTag("delete-payee").performScrollTo().performClick()
        capture("metadata-delete-id-390")
        ui.onNodeWithTag("metadata-confirm-delete").performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.panel==Panel.PayeeDirectory }
        assertNull(ui.activity.model.state.value.ledger!!.catalog.payee(created.id))
        assertEquals(ledger.balances,ui.activity.model.state.value.ledger!!.balances)
    }

    // Exercise the real cancel action and require a stable ledger after return.
    private fun verifyPanelCancel(panel: Panel, parent: Panel?) {
        val model = ui.activity.model
        val before = model.state.value
        assertEquals(panel, before.panel)
        ui.onNodeWithTag("close").assertIsDisplayed().assertIsEnabled().performClick()
        ui.waitForIdle()
        val after = model.state.value
        assertEquals("Cancel from $panel", parent, after.panel)
        assertSame("Cancel must not post or delete in $panel", before.ledger, after.ledger)
        assertFalse(after.saving)
        if (parent == null) ui.onNodeWithTag("sheet").assertDoesNotExist()
        else ui.onNodeWithTag("sheet").assertIsDisplayed()
        if (panel == Panel.Discard) assertEquals(before.draft, after.draft)
        auditFile?.let { File(it.parentFile, "returns.tsv").appendText(
            "LabRenderTest." + scenarioName.methodName + "\t" + panel.name + "\t" +
                (after.panel?.name ?: "tab-" + after.tab.name) + "\n") }
    }

    // Direct setup is still a fixture even after a successful cancel/return.
    @Test fun cloudDependentPanelLayouts() {
        start()
        val model=ui.activity.model
        val initial=model.state.value
        val book=requireNotNull(initial.ledger)
        fun show(state:Session,vararg panels:Panel) {
            for(panel in panels) {
                ui.runOnIdle { model.update { state.copy(panel=panel,english=false,dark=true) } }
                ui.waitForIdle()
                assertEquals(panel,model.state.value.panel)
                ui.onNodeWithTag("sheet").assertIsDisplayed()
                val contents=ui.onAllNodes(hasAnyAncestor(hasTestTag("sheet")),useUnmergedTree=true)
                    .fetchSemanticsNodes().filterNot { it.boundsInRoot.isEmpty }
                assertTrue("Empty $panel",contents.size>3)
                checkSheetActions(panel.name)
                if(System.getenv("LAJUR_PANEL_AUDIT")=="1") capture("dependent-"+panel.name)
                verifyPanelCancel(panel, when(panel) {
                    Panel.AccountGroupEdit, Panel.AccountGroupUnlink -> Panel.AccountGroupDetail
                    Panel.LoanEdit, Panel.LoanCorrect, Panel.LoanNote, Panel.LoanDelete -> Panel.LoanDetail
                    Panel.BillEdit, Panel.BillSkip -> Panel.BillDetail
                    Panel.BudgetLineEdit -> Panel.BudgetLineDetail
                    Panel.BudgetRename -> Panel.Budget
                    Panel.TrackerEdit -> Panel.TrackerDetail
                    Panel.AutomationDelete -> Panel.Automations
                    Panel.AutomationDiscard -> Panel.AutomationEditor
                    Panel.GroupAdd, Panel.GroupDelete -> Panel.GroupDetail
                    Panel.Delete -> Panel.Receipt
                    Panel.TrashPurge -> Panel.TrashDetail
                    Panel.TemplateField -> Panel.TemplateEditor
                    Panel.MetadataAlias, Panel.MetadataMerge -> Panel.PayeeDirectory
                    Panel.PayeeBulkConfirm -> Panel.PayeeSettings
                    Panel.TransferScan -> Panel.Optimizations
                    Panel.TransferConfirm -> Panel.TransferScan
                    Panel.PortfolioEventDelete, Panel.PortfolioDelete -> Panel.PortfolioDetail
                    Panel.VenturePlatformDelete -> Panel.VenturePlatforms
                    Panel.VentureEventDelete, Panel.VentureDealDelete -> Panel.VentureDealDetail
                    Panel.WidgetDetail, Panel.Feature -> null
                    else -> error("Specify the expected return destination for $panel")
                })
            }
        }
        val day=book.asOf
        val member=book.accounts.first()
        val accounts=book.changeAccountGroup(AccountGroupChange.Create("audit","Contoh",null,"","#557FC5"))
            .changeAccountGroup(AccountGroupChange.Link("audit",setOf(member.id)))
        show(initial.copy(ledger=accounts,selectedAccountGroupId="audit",selectedAccountGroupMember=member.id),
            Panel.AccountGroupEdit,Panel.AccountGroupUnlink)
        val loan=book.changeLoan(LoanChange.Save("audit","Pinjaman contoh",LoanKind.Other,12000,10000,12.0,24,
            day.minusMonths(2),100,1000,31,"","",true))
        show(initial.copy(ledger=loan,selectedLoanId="audit"),Panel.LoanEdit,Panel.LoanCorrect,Panel.LoanNote,Panel.LoanDelete)
        show(initial.copy(selectedBillId=book.bills.first().id),Panel.BillEdit,Panel.BillSkip)
        show(initial.copy(selectedBudgetLineId=requireNotNull(book.catalog.budget).lines.first().id),
            Panel.BudgetLineEdit,Panel.BudgetRename)
        show(initial.copy(selectedEntityId=book.catalog.trackers.first().id),Panel.TrackerEdit)
        val rule=AutoRule("audit","Contoh",conditions=listOf(AutoCondition(text="teh")),
            actions=listOf(AutoAction(AutoActionKind.Note,note="Minum")))
        show(initial.copy(ledger=book.saveRule(rule),autoDraft=rule.copy(name="Baru"),autoOriginal=rule,autoId=rule.id),
            Panel.AutomationDelete,Panel.AutomationDiscard)
        val grouped=book.catalog.groups.flatMap { it.transactionIds }.toSet()
        val rows=book.entries.filter { it.isCashFlow && it.id !in grouped }
        val group=book.changeGroup(GroupChange.Create("audit","Contoh","",null,rows.take(2).map { it.id }.toSet()))
        show(initial.copy(ledger=group,selectedGroupId="audit"),Panel.GroupAdd,Panel.GroupDelete)
        show(initial.copy(receipt=rows.first()),Panel.Delete)
        val trash=DeletedBatch(listOf(rows.first().copy(id="deleted-sample")),false)
        show(initial.copy(ledger=book.copy(deleted=listOf(trash)),selectedTrashId=trash.key),Panel.TrashPurge)
        val tmpl=TransactionTemplate("audit","Contoh",Kind.Expense,member.id,null,null,null,emptySet(),null,"")
        show(initial.copy(templateEdit=TemplateEdit(tmpl),templateField=TemplateField.Account),Panel.TemplateField)
        val meta=MetadataContext(MetadataKind.Payee,Panel.PayeeDirectory,book.catalog.payees.first().id)
        show(initial.copy(metadata=meta),Panel.MetadataAlias,Panel.MetadataMerge)
        show(initial,Panel.PayeeBulkConfirm,Panel.TransferScan)
        val outgoing=rows.first { it.signed<0 }
        val incoming=rows.first { it.signed>0 && it.account!=outgoing.account }
            .copy(signed=-outgoing.signed,date=outgoing.date)
        val scan=book.copy(entries=book.entries.map{ if(it.id==incoming.id) incoming else it })
        show(initial.copy(ledger=scan,optimizeScan=TransferScanResult(listOf(TransferCandidate(outgoing,incoming))),
            optimizeSelection=setOf(outgoing.id,incoming.id)),Panel.TransferConfirm)
        val portfolio=book.savePortfolio(Portfolio("audit","Portofolio contoh"))
            .savePortfolioEvent("audit",PortfolioEvent("dep",PortfolioEventKind.Deposit,day.minusDays(5),100_000))
        show(initial.copy(ledger=portfolio,portfolioId="audit",portfolioEventId="dep"),
            Panel.PortfolioEventDelete,Panel.PortfolioDelete)
        val venture=book.saveVenturePlatform(VenturePlatform("store","Platform contoh"))
            .saveVentureDeal(VentureDeal("audit","Usaha contoh",day.minusDays(8),principal=100000))
            .addVentureEvent("audit",VentureEvent("first",VentureEventKind.Initial,day.minusDays(8)))
        show(initial.copy(ledger=venture,venturePlatformId="store",ventureDealId="audit",ventureEventId="first"),
            Panel.VenturePlatformDelete,Panel.VentureEventDelete,Panel.VentureDealDelete)
        show(initial.copy(widgetDetail=WidgetId.Pace),Panel.WidgetDetail)
        // Legacy fallback has no current directory link.
        show(initial.copy(feature=FeatureRoute.AccountList),Panel.Feature)
    }

    @Test fun cloudDirectoryPairsDestinationsAndKeepsSearchOnOneTrack() {
        start()
        ui.onNodeWithTag("directory").performClick()
        val title=ui.onNodeWithTag("sheet-title",true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val sheet=ui.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot
        val back=ui.onNodeWithTag("close").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(sheet.left+with(ui.density){ LajurSpacing.inset.toPx() },back.left,1f)
        assertTrue(back.right <= title.left && title.right <= sheet.right)
        val account=ui.onNodeWithTag("feature-AccountList").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val loans=ui.onNodeWithTag("feature-Loans").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(account.right<=loans.left && account.top==loans.top)
        capture("directory-paired-390")
        ui.onNodeWithTag("menu-scope-Book").performClick().assertIsSelected()
        ui.onNodeWithTag("feature-AccountList").assertIsDisplayed()
        ui.onNodeWithTag("menu-scope-Settings").performClick().assertIsSelected()
        ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag("feature-Appearance"))
        ui.onNodeWithTag("feature-Appearance").assertIsDisplayed()
        ui.onNodeWithTag("menu-scope-Reports").performClick().assertIsSelected()
        ui.onNodeWithTag("menu-report-CashFlow").assertIsDisplayed()
        ui.onNodeWithTag("feature-AccountList").assertDoesNotExist()
        capture("directory-reports-390")
        ui.onNodeWithTag("menu-search").performTextReplacement("loans")
        val result=ui.onNodeWithTag("feature-Loans").assertIsDisplayed()
        assertTrue(result.fetchSemanticsNode().boundsInRoot.width>loans.width)
        result.performClick()
        assertEquals(Panel.Loans,ui.activity.model.state.value.panel)
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-night-mdpi")
    fun cloudDirectoryStacksDestinationsOnNarrowScreens() {
        start()
        ui.onNodeWithTag("directory").performClick()
        val a=ui.onNodeWithTag("feature-AccountList").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val b=ui.onNodeWithTag("feature-Loans").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(a.left==b.left && a.bottom<=b.top)
        capture("directory-stack-320")
    }

    @Test @Config(qualifiers="en-rUS-w320dp-h740dp-port-night-mdpi")
    fun cloudDirectoryKeepsScopeAndMonthTargetsAtDoubleType() {
        animationScale(0f)
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        ui.runOnIdle {
            model.update { copy(offset = 0, walletHidden = true) }
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) { LabApp(model) }
            }
        }
        val steps = listOf("period-picker-back", "period-picker", "period-picker-next")
        val cells = steps.map { bounds(it) }
        assertTrue(cells.all { it.width >= 48f && it.height >= 48f })
        assertTrue(cells.zipWithNext().all { (a, b) -> a.right <= b.left })
        ui.onNodeWithTag(steps.last()).assertIsNotEnabled()
        ui.onNodeWithTag(steps.first()).performClick()
        ui.onNodeWithTag(steps.last()).assertIsEnabled().performClick()
        ui.waitForIdle()
        assertEquals(0, model.state.value.offset)
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-scope-Reports").performClick().assertIsSelected()
        ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag("menu-report-CashFlow"))
        ui.onNodeWithTag("menu-report-CashFlow").assertIsDisplayed()
        capture("directory-reports-double-320")
        ui.onNodeWithTag("menu-search").performTextReplacement("no-such-synthetic-item")
        ui.onNodeWithTag("menu-clear-empty").performScrollTo().performClick()
        ui.onNodeWithTag("menu-scope-Reports").assertIsSelected()
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertTrue(model.state.value.walletHidden)
        assertSame(book, model.state.value.ledger)
    }

    @Test fun cloudDirectoryVisitsEveryFeatureAndReport() {
        start()
        val model=ui.activity.model
        val map=mutableListOf<String>()
        val opened=mutableSetOf(Panel.Directory)
        fun visit(tag:String,term:String,panel:Panel?,tab:Tab?=null,report:ReportKind?=null) {
            ui.onNodeWithTag("directory").performClick()
            ui.onNodeWithTag("menu-search").performTextReplacement(term)
            ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag(tag))
            ui.onNodeWithTag(tag).assertIsDisplayed().performClick()
            ui.waitForIdle()
            val state=model.state.value
            assertEquals(tag,panel,state.panel)
            if(report!=null) assertEquals(tag,report,state.report)
            if(panel!=null) {
                ui.onNodeWithTag("sheet").assertIsDisplayed()
                checkSheetActions(tag)
                if(System.getenv("LAJUR_PANEL_AUDIT")=="1") capture("directory-"+tag)
                opened+=panel
                ui.onNodeWithTag("page-"+panel.name).assertIsDisplayed()
                ui.onNodeWithTag("sheet-handle").assertDoesNotExist()
                ui.onNodeWithTag("close").assertHasClickAction().performClick()
                ui.waitForIdle()
                assertEquals(Panel.Directory,model.state.value.panel)
                ui.onNodeWithTag("menu-search").assertTextContains(term)
                androidBack()
                ui.onNodeWithTag("menu-search").assert(SemanticsMatcher.expectValue(
                    SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("")))
                ui.onNodeWithTag("close").performClick()
            } else {
                assertEquals(tag,tab,state.tab)
                ui.onNodeWithTag(requireNotNull(tab).name).assertIsSelected()
            }
            ui.waitForIdle()
            assertNull(tag,model.state.value.panel)
            map+="$tag\t$term\t${panel?.name ?: tab?.name}"
        }
        for(route in FeatureRoute.entries) {
            val tab=when(route) {
                FeatureRoute.Journal -> Tab.Journal
                FeatureRoute.AccountList -> Tab.Accounts
                else -> null
            }
            visit("feature-"+route.name,route.en,if(tab==null)route.target ?: Panel.Feature else null,tab)
        }
        for(report in ReportKind.entries)
            visit("menu-report-"+report.name,report.en,Panel.Report,report=report)
        System.getenv("LAJUR_AUDIT_DIR")?.let { dir ->
            val inventory=Tab.entries.map { "tab\t"+it.name }+map+
                Panel.entries.map { "panel\t"+it.name+"\t"+if(it in opened)"opened" else "inventory" }
            File(dir,"routes.tsv").writeText(inventory.joinToString("\n",postfix="\n"))
        }
    }

    @Test fun actualDestinationsAndTheme() {
        start()
        ui.runOnIdle { ui.activity.model.update { copy(dark = true) } }
        capture("dashboard-dark-390")
        for (tab in listOf(Tab.Accounts, Tab.Journal, Tab.Analysis)) {
            ui.onNodeWithTag(tab.name).performClick().assertIsSelected()
            capture(tab.name + "-dark-390")
        }
        ui.onNodeWithTag("Dashboard").performClick()
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("theme").performClick()
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("balance").assertIsDisplayed()
        assertEquals(false, ui.activity.model.state.value.dark)
        capture("dashboard-light-390")
        for (tab in listOf(Tab.Accounts, Tab.Journal, Tab.Analysis)) {
            ui.onNodeWithTag(tab.name).performClick().assertIsSelected()
            capture(tab.name + "-light-390")
        }
    }

    @Test fun dashboardReadingOrderPreservesPeriodTrendAndJournal() {
        start()
        ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag("insight-spending"))
        ui.onNodeWithTag("insight-spending").assertIsDisplayed()
        ui.onNodeWithTag("workspace").performScrollToIndex(0)
        ui.onNodeWithContentDescription("Previous month").performClick()
        ui.onNodeWithText("Nov 2026").assertIsDisplayed()
        ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag("insight-spending"))
        ui.onNodeWithTag("insight-spending").assertIsDisplayed()
        ui.onNodeWithText("This month").assertDoesNotExist()
        ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag("balance"))
        ui.onNodeWithTag("balance").performClick()
        ui.onNodeWithText("Balance trend", substring = false).assertIsDisplayed()
        assertEquals(Panel.Trend, ui.activity.model.state.value.panel)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("workspace").performScrollToIndex(0)
        ui.onNodeWithText("Nov 2026").assertIsDisplayed()
        ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag("all-transactions"))
        ui.onNodeWithTag("all-transactions").performClick()
        ui.onNodeWithTag("Journal").assertIsSelected()
        ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag("journal-summary"))
        ui.onNodeWithText("Net cash flow").assertIsDisplayed()
        val session = ui.activity.model.state.value
        val ledger = requireNotNull(session.ledger)
        assertTrue(session.filter.isBlank())
        assertFalse(session.filters.active)
        val all = ledger.journalResult(JournalQuery(session.filter, session.filters, ledger.months[session.offset].month))
        assertSame(ledger.allJournalRows, all)
        assertEquals(572, all.count)
        ui.onNodeWithText(Style(dark = true, english = true).money(all.net)).assertIsDisplayed()
    }

    private fun bounds(tag: String): Rect = ui.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    private fun tap(tag: String) = ui.onNodeWithTag(tag).performTouchInput { click() }
    private fun animationScale(value: Float) {
        ui.runOnIdle {
            assertTrue(Settings.Global.putFloat(ui.activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, value))
        }
        ui.waitForIdle()
    }

    private fun assertDisjointDockTouchTargets() {
        val tabs = Tab.entries.map { bounds(it.name) }
        tabs.forEach { assertTrue(it.width >= 47f) }
        tabs.zipWithNext().forEach { (left, right) -> assertTrue(left.right <= right.left + .01f) }
        assertTrue(tabs.last().right < bounds("add").left)
    }

    @Test fun dashboardPairUsesEqualWidthHeightAndGutter() {
        animationScale(0f)
        start()
        try {
            val spend = bounds("insight-spending")
            val bills = bounds("insight-bills")
            assertEquals(spend.width, spend.height, 1f)
            assertEquals(spend.width, bills.width, 1f)
            assertEquals(spend.height, bills.height, 1f)
            assertEquals(spend.top, bills.top, 1f)
            assertEquals(spend.bottom, bills.bottom, 1f)
            assertEquals(12f, bills.left - spend.right, 1f)
        } finally {
            animationScale(1f)
        }
    }

    private fun checkDashboardInsets() {
        fun region(id:String)=ui.onNodeWithTag(id,useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        val highlights=listOf("spending","bills").map { id ->
            val card=region("insight-$id")
            val bottom=region("highlight-$id")
            val mark=region("mark-$id")
            assertTrue("Keep highlight inside $id: $card $bottom",
                bottom.left-card.left>=11f && card.right-bottom.right>=11f && card.bottom-bottom.bottom>=11f)
            assertTrue("No clipped $id visual: $mark",mark.height>=39f && mark.width>=39f)
            assertEquals(card.width,card.height,1f)
            mark
        }
        assertEquals(highlights.first().center.y,highlights.last().center.y,1f)
        assertTrue(bounds("insight-spending").top-bounds("widget-balance-trend").bottom>=11f)
        assertTrue(bounds("widget-latest-records").top-bounds("insight-spending").bottom>=11f)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h780dp-port-night-mdpi")
    fun compactDashboardLeavesRoomForTheHighlightAndItsNeighbour() {
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,dark=true) } }
        checkDashboardInsets()
        capture("home-pair-id-360")
    }

    @Test @Config(qualifiers="in-rID-w412dp-h900dp-port-night-mdpi")
    fun largeLabelsReflowInsteadOfClippingInsideDashboardSquares() {
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,dark=true) } }
        checkDashboardInsets()
        capture("home-pair-id-412")
        ui.runOnIdle { ui.activity.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
        } }
        ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag("insight-bills"))
        ui.onNodeWithTag("insight-spending").assertIsDisplayed()
        val spend=bounds("insight-spending")
        val bills=bounds("insight-bills")
        assertTrue(bills.top-spend.bottom>=11f)
        assertEquals(spend.width,bills.width,1f)
        capture("home-large-id-412")
    }

    @Test fun dashboardHighlightsOpenTheirReportsAndHandleMissingData() {
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle { model.update { copy(english=false,dark=true) } }
        checkDashboardInsets()
        ui.onNodeWithTag("insight-spending").performClick()
        ui.waitForIdle()
        assertEquals(Panel.Report,model.state.value.panel)
        assertEquals(ReportKind.Spending,model.state.value.report)
        capture("home-spending-id-390")
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("insight-bills").performClick()
        ui.waitForIdle()
        assertEquals(Panel.Bills,model.state.value.panel)
        capture("home-schedules-id-390")
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertEquals(book,model.state.value.ledger)
        val empty=book.copy(entries=emptyList(),bills=emptyList(),planned=emptyList())
        ui.runOnIdle { model.update { copy(ledger=empty) } }
        ui.onNodeWithText("Belum ada pengeluaran").assertExists()
        ui.onNodeWithText("Belum ada tagihan").assertExists()
        capture("home-empty-id-390")
    }

    @Test fun closingCleanEditorRetainsNoActionableDraft() {
        animationScale(1f)
        start()
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").assertExists()
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        ui.onNodeWithTag("sheet").assertDoesNotExist()
        assertNull(ui.activity.model.state.value.panel)
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").assertExists()
        ui.onNodeWithTag("save").assertIsNotEnabled()
    }

    // Sample Compose's test clock, not device frame times. Keep motion observable
    // without interpolation and let reviewers scrub through the actual layers.
    @Test fun sampleNavigationAndEntryAtKnownClockOffsets() {
        animationScale(1f)
        start()
        ui.runOnIdle { ui.activity.model.update { copy(dark=true,english=false) } }
        ui.waitForIdle()
        ui.mainClock.autoAdvance=false
        try {
            fun sample(prefix:String,tag:String) {
                capture("motion-"+prefix+"-000")
                tap(tag)
                repeat(16) { index ->
                    ui.mainClock.advanceTimeBy(32L)
                    val at=((index+1)*32).toString().padStart(3,'0')
                    if (tag=="Analysis" && index==2) {
                        // Unmerged nodes include inaccessible outgoing layouts.
                        ui.onNodeWithTag("balance",useUnmergedTree=true).assertDoesNotExist()
                        ui.onNodeWithTag("analysis-net").assertExists()
                        ui.onNodeWithTag("Analysis").assertIsSelected()
                        assertDisjointDockTouchTargets()
                    }
                    capture("motion-"+prefix+"-"+at)
                }
            }
            sample("analysis","Analysis")
            ui.onNodeWithTag("Analysis").assertIsSelected()
            assertDisjointDockTouchTargets()
            ui.mainClock.advanceTimeBy(800)
            sample("editor","add")
            ui.onNodeWithTag("amount").assertIsDisplayed()
            ui.onNodeWithTag("save").assertIsDisplayed().assertIsNotEnabled()
        } finally {
            ui.mainClock.autoAdvance=true
        }
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp45DockRimIsVisibleWithoutFillingTheLens()=checkDockRim(1)

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-xhdpi")
    fun cp45DockRimAt720By1600()=checkDockRim(2)

    private fun checkDockRim(scale:Int){
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger
        val original=bounds("dock-tabs")
        val add=bounds("add")
        // The 5 dp inset around the hit targets belongs to the capsule.
        // At 1x and 2x, keep the line within the first dp on the software canvas.
        fun sample(dark:Boolean, navigation:NavigationStyle){
            ui.runOnIdle{model.update{copy(dark=dark,english=false,general=general.copy(navigationStyle=navigation))}}
            ui.waitForIdle()
            ui.mainClock.advanceTimeBy(2000)
            val tabs=bounds("dock-tabs")
            assertEquals(original,tabs)
            assertEquals(add,bounds("add"))
            assertDisjointDockTouchTargets()
            val label=(if(scale==1)"cp45-" else "cp45-2x-")+navigation.name+if(dark)"-dark" else "-light"
            capture(label)
            val frame=ui.runOnIdle{
                val root=ui.activity.window.decorView
                Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888).also{root.draw(Canvas(it))}
            }
            try{
                assertEquals(360*scale,frame.width)
                assertEquals(800*scale,frame.height)
                val x=tabs.center.x.toInt()
                val top=tabs.top.toInt()-5*scale
                val bottom=tabs.bottom.toInt()+5*scale-1
                fun green(x:Int,y:Int)=android.graphics.Color.green(frame.getPixel(x,y))
                for((y,step) in listOf(top to 1,bottom to -1)){
                    val inside=green(x,y+step*3*scale)
                    val edge=green(x,y)
                    assertTrue("$label y=$y edge=$edge inside=$inside",
                        (if(dark)edge-inside else inside-edge)>=40)
                    for(i in scale until 3*scale)assertTrue("$label band at $y",
                        kotlin.math.abs(green(x,y+i*step)-inside)<=3)
                }
                // The catchlights on the two curves should face opposite ways.
                val shift=(tabs.width*.35f).toInt()
                assertTrue("$label top",green(x-shift,top)>green(x+shift,top)+24)
                assertTrue("$label bottom",green(x+shift,bottom)>green(x-shift,bottom)+24)
            }finally{frame.recycle()}
        }
        try{
            for(navigation in NavigationStyle.entries)for(dark in listOf(true,false))sample(dark,navigation)
            assertSame(book,model.state.value.ledger)
        }finally{animationScale(1f)}
    }

    @Test fun actualDockRetargetsBeforeFirstTravelSettles() {
        animationScale(1f)
        start()
        val home = bounds("dock-indicator").left
        ui.mainClock.autoAdvance = false
        try {
            tap("Analysis")
            ui.mainClock.advanceTimeBy(48)
            ui.onNodeWithTag("Analysis").assertIsSelected()
            val moving = bounds("dock-indicator").left
            assertTrue("The glyphs are in transit, not at either terminal position", moving in (home + 1f)..(home + 142f))
            assertDisjointDockTouchTargets()
            capture("dock-travel-48ms")
            tap("Dashboard")
            ui.mainClock.advanceTimeBy(32)
            ui.onNodeWithTag("Dashboard").assertIsSelected()
            ui.onNodeWithTag("balance").assertIsDisplayed()
            assertDisjointDockTouchTargets()
            capture("dock-retarget-32ms")
            ui.mainClock.advanceTimeBy(1000)
            assertEquals(home, bounds("dock-indicator").left, 1f)
            tap("add")
            ui.mainClock.advanceTimeBy(64)
            ui.onNodeWithTag("amount").assertExists()
        } finally {
            ui.mainClock.autoAdvance = true
        }
    }

    @Test fun glassAddRestsAsSoonAsTheDestinationSettles() =
        checkAddMotion(NavigationStyle.Clear)

    @Test fun dockAddWaterKeepsMovingAfterArrivalAndRestsWithoutShiftingHitBox() =
        checkAddMotion(NavigationStyle.Water)

    private fun useWater() {
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(general=general.copy(navigationStyle=NavigationStyle.Water)) } }
        ui.waitForIdle()
    }

    private fun checkAddMotion(navigation: NavigationStyle) {
        animationScale(1f)
        start()
        if(navigation==NavigationStyle.Water) useWater()
        assertEquals(navigation,ui.activity.model.state.value.shell().navigationStyle)
        val prefix=if(navigation==NavigationStyle.Water) "add-current" else "add-glass"
        val initial = bounds("add")
        fun face(): Bitmap = ui.runOnIdle {
            val frame = Bitmap.createBitmap(initial.width.toInt(), initial.height.toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frame)
            canvas.translate(-initial.left, -initial.top)
            ui.activity.window.decorView.draw(canvas)
            frame
        }
        ui.mainClock.autoAdvance = false
        try {
            tap("Journal")
            ui.mainClock.advanceTimeBy(1900)
            val first = face()
            capture("$prefix-1900")
            ui.mainClock.advanceTimeBy(760)
            capture("$prefix-2660")
            if(navigation==NavigationStyle.Water) assertFalse(first.sameAs(face()))
            else assertTrue(first.sameAs(face()))
            ui.mainClock.advanceTimeBy(2300)
            val settled = face()
            ui.mainClock.advanceTimeBy(360)
            assertTrue(settled.sameAs(face()))
            assertEquals(initial, bounds("add"))
            assertDisjointDockTouchTargets()
        } finally { ui.mainClock.autoAdvance = true }
    }

    @Test fun dockWakeOutlastsTabTravelAndSettlesWithoutMovingTargets() {
        animationScale(1f)
        start()
        useWater()
        val home=bounds("dock-indicator")
        ui.mainClock.autoAdvance=false
        try {
            tap("Analysis")
            ui.mainClock.advanceTimeBy(352)
            capture("dock-bubbles-352")
            ui.mainClock.advanceTimeBy(560)
            val resting=bounds("Analysis")
            assertDisjointDockTouchTargets()
            capture("dock-wave-912")
            ui.mainClock.advanceTimeBy(800)
            assertEquals(resting,bounds("Analysis"))
            assertEquals(home.top,bounds("dock-indicator").top,1f)
            ui.onNodeWithTag("Analysis").assertIsSelected()
            capture("dock-rest-1712")
        } finally { ui.mainClock.autoAdvance=true }
    }

    @Test fun dockTouchPressDoesNotChangeSelectionUntilRelease() {
        animationScale(1f)
        start()
        ui.mainClock.autoAdvance = false
        try {
            val target = ui.onNodeWithTag("Accounts")
            target.performTouchInput { down(center) }
            ui.mainClock.advanceTimeBy(48)
            ui.onNodeWithTag("Dashboard").assertIsSelected()
            capture("dock-pressed-390")
            target.performTouchInput { up() }
            ui.mainClock.advanceTimeBy(32)
            target.assertIsSelected()
            ui.onNodeWithText("Net balance").assertIsDisplayed()
        } finally {
            ui.mainClock.autoAdvance = true
        }
    }

    @Test fun dockScrubMovesBeforeReleaseWithoutPrematureNavigation() {
        animationScale(1f)
        start()
        val rail = ui.onNodeWithTag("dock-tabs")
        val home = bounds("dock-indicator").left
        ui.mainClock.autoAdvance = false
        try {
            rail.performTouchInput {
                down(Offset(width * .23f, height / 2f))
                moveTo(Offset(width * .60f, height / 2f))
            }
            ui.mainClock.advanceTimeBy(80)
            ui.onNodeWithTag("Dashboard").assertIsSelected()
            assertTrue(bounds("dock-indicator").left > home + 5f)
            rail.performTouchInput {
                moveTo(Offset(width * .81f, height / 2f))
                up()
            }
            ui.mainClock.advanceTimeBy(800)
            ui.onNodeWithTag("Analysis").assertIsSelected()
            assertDisjointDockTouchTargets()
        } finally {
            ui.mainClock.autoAdvance = true
        }
    }

    @Test fun actualDockSnapsWhenAndroidAnimatorScaleIsZero() {
        animationScale(0f)
        start()
        ui.mainClock.autoAdvance = false
        try {
            tap("Analysis")
            ui.mainClock.advanceTimeByFrame()
            ui.onNodeWithTag("Analysis").assertIsSelected()
            assertEquals(bounds("Analysis").left, bounds("dock-indicator").left, 1f)
            val finalPosition = bounds("dock-indicator").left
            ui.mainClock.advanceTimeBy(64)
            assertEquals(finalPosition, bounds("dock-indicator").left, .01f)
            assertDisjointDockTouchTargets()
            capture("dock-reduced-motion")
        } finally {
            ui.mainClock.autoAdvance = true
            animationScale(1f)
        }
    }

    @Test fun localizedPracticeSheetRetainsTheRealBalance() {
        start()
        val model=ui.activity.model
        val original=model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english=false,dark=true,panel=Panel.Trial) } }
        ui.onNodeWithTag("trial-amount").performTextInput("12500")
        capture("practice-id-390")
        ui.onNodeWithTag("trial-apply").performClick()
        ui.onNodeWithTag("trial-balance").assertTextEquals("Rp1.237.500")
        capture("practice-saved-id-390")
        assertSame(original,model.state.value.ledger)
    }

    @Test fun sharedBalanceExerciseIsIsolated() {
        start()
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag("trial"))
        ui.onNodeWithTag("trial").assertIsDisplayed().performClick()
        ui.onNodeWithTag("trial-balance").assertTextEquals("Rp1.250.000")
        ui.onNodeWithTag("trial-apply").assertIsNotEnabled()
        capture("lajur-shared-before", dialog = true)
        ui.onNodeWithTag("trial-amount").performTextInput("12500")
        ui.onNodeWithTag("trial-apply").assertIsEnabled().performClick()
        ui.onNodeWithTag("trial-balance").assertTextEquals("Rp1.237.500")
        capture("lajur-shared-after", dialog = true)
        ui.onNodeWithTag("trial-apply").assertIsNotEnabled()
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithText("Rp101,288,000").assertExists()
    }

    @Test fun amountRunStaysCenteredAsDigitsGrow() {
        start()
        ui.onNodeWithTag("add").performClick()
        val field = ui.onNodeWithTag("amount").fetchSemanticsNode().boundsInRoot
        fun verify() {
            val run = ui.onNodeWithTag("amount-run", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(field.center.x, run.center.x, 2f)
            assertTrue(run.width <= field.width + 1f)
        }
        verify()
        ui.onNodeWithTag("amount").performTextInput("125000")
        verify()
        ui.onNodeWithTag("amount").performTextReplacement("123456789012")
        verify()
        assertEquals("123456789012",ui.activity.model.state.value.draft!!.digits)
        capture("editor-amount-long", dialog = true)
    }

    @Test fun splitRemainderCanBeDistributedOrCancelledWithoutPublishing() {
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,dark=true) } }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").performTextInput("100001")
        ui.onNodeWithTag("more-options").performScrollTo().performClick()
        capture("editor-tools-id-390")
        val initial=model.state.value
        ui.onNodeWithTag("split-editor").performScrollTo().performClick()
        ui.onNodeWithTag("add-split").performScrollTo().performClick()
        ui.onNodeWithTag("split-amount-0").performScrollTo().performTextInput("25000")
        ui.onNodeWithTag("add-split").performScrollTo().performClick()
        ui.onNodeWithTag("split-even").performScrollTo()
        capture("split-even-id-390",dialog=true)
        ui.onNodeWithTag("split-even").performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(listOf("25000","37500"),requireNotNull(model.state.value.draft).splits.map{it.digits})
        ui.onNodeWithTag("split-done").assertIsNotEnabled()
        ui.onNodeWithTag("split-amount-1").performScrollTo().performTextReplacement("90000")
        ui.onNodeWithTag("split-done").assertIsNotEnabled()
        ui.onNodeWithTag("split-remainder").performScrollTo()
        capture("split-over-id-390",dialog=true)
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertEquals(initial.draft,model.state.value.draft)
        assertEquals(initial.ledger,model.state.value.ledger)
    }

    @Test fun splitEditorPublishesOneEntryAndShowsAllocation() {
        start()
        ui.runOnIdle { ui.activity.model.update { copy(english=false,dark=true) } }
        val seed = requireNotNull(ui.activity.model.state.value.ledger)
        val category = seed.categories.first { it.name=="Belanja rumah" }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").performTextInput("100000")
        ui.onNodeWithTag("more-options").performScrollTo().performClick()
        ui.onNodeWithTag("split-editor").performScrollTo().performClick()
        ui.onNodeWithTag("add-split").performScrollTo().performClick()
        ui.onNodeWithTag("split-category-0").performScrollTo().performClick()
        capture("split-choices-id-390")
        ui.onNodeWithText(category.name, substring = false).performScrollTo().performClick()
        ui.onNodeWithTag("split-amount-0").performScrollTo().performTextInput("35000")
        ui.onNodeWithTag("split-done").assertIsDisplayed().assertIsEnabled()
        capture("split-editor-390", dialog = true)
        ui.onNodeWithTag("split-done").performClick()
        ui.onNodeWithTag("save").assertIsEnabled().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.saved }
        val updated = requireNotNull(ui.activity.model.state.value.ledger)
        assertEquals(seed.balances.values.sum() - 100000L, updated.balances.values.sum())
        val row = updated.entries.first { candidate -> seed.entries.none { it.id == candidate.id } }
        assertEquals(35000L, row.splits.single().amount)
        assertEquals(100000L, -row.categoryAllocations().sumOf { it.second })
    }

    @Test fun pickerPreservesAmountAndSavePublishesOnce() {
        start()
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("save").assertIsNotEnabled()
        capture("editor-amount", dialog = true)
        ui.onNodeWithTag("amount").performTextInput("12500")
        ui.onNodeWithTag("source").performClick()
        ui.onNodeWithTag("pickerSearch").performTextInput("Jago")
        capture("account-picker", dialog = true)
        ui.onNodeWithText("Jago - Dana darurat").performClick()
        assertEquals("12500",ui.activity.model.state.value.draft!!.digits)
        ui.onNodeWithTag("save").assertIsEnabled().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.saved }
        val ledger = requireNotNull(ui.activity.model.state.value.ledger)
        assertEquals(573, ledger.entries.size)
        assertEquals(101275500L, ledger.balances.values.sum())
        assertEquals(32487500L, ledger.balances[ledger.accounts[1]])
        ui.onNodeWithTag("saved").assertIsDisplayed()
    }

    @Test fun groupedPasteCancelSplitAndSaveAnotherOnlyOnce() {
        start()
        val model = ui.activity.model
        val book = model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english = false, dark = false) } }
        ui.onNodeWithTag("add").performClick()
        val amount = ui.onNodeWithTag("amount")
        for (bad in listOf("0", "12.34", "-500", "1234567890123", "Rp 25.000,50")) {
            amount.performTextReplacement(bad)
            ui.onNodeWithTag("save").assertIsNotEnabled()
        }
        for (n in listOf("1", "123456789", "1234567890", "123456789012")) {
            amount.performTextReplacement(n)
            assertEquals(n, model.state.value.draft!!.digits)
            ui.onNodeWithTag("save").assertIsEnabled()
        }
        amount.performTextReplacement("Rp 25.000")
        val draft = model.state.value.draft!!
        assertEquals("25000", draft.digits)
        capture("entry-light-id-390")
        ui.onNodeWithTag("more-options").performClick()
        ui.onNodeWithTag("split-editor").performScrollTo().performClick()
        ui.onNodeWithTag("add-split").performScrollTo().performClick()
        ui.onNodeWithTag("split-fill-0").performScrollTo().performClick()
        assertEquals(25000L, model.state.value.draft!!.splits.single().amount)
        ui.onNodeWithTag("split-amount-0").performScrollTo().performTextReplacement("1234567890123")
        assertNull(model.state.value.draft!!.splits.single().amount)
        ui.onNodeWithTag("close").performClick()
        assertEquals(draft, model.state.value.draft)
        ui.onNodeWithTag("tags").performScrollTo().performClick()
        ui.onNodeWithTag("tag-"+book.catalog.tags.first().id).performScrollTo().performClick()
        ui.onNodeWithTag("close").performClick()
        assertEquals(draft, model.state.value.draft)
        ui.onNodeWithTag("create-more").performClick().assertIsOn()
        ui.onNodeWithTag("save").assertIsEnabled().performTouchInput { doubleClick() }
        ui.waitForIdle()
        ui.waitUntil(20_000) { ui.activity.model.state.value.let { it.saved || it.saveFailed } }
        assertTrue("Save must complete successfully", model.state.value.saved)
        val next = model.state.value
        assertEquals(book.entries.size + 1, next.ledger!!.entries.size)
        assertEquals(book.balances.values.sum() - 25000L, next.ledger!!.balances.values.sum())
        assertNotEquals(draft.key, next.draft!!.key)
        assertEquals("", next.draft!!.digits)
        ui.onNodeWithTag("amount").assertIsDisplayed()
        ui.onNodeWithTag("save").assertIsNotEnabled()
        capture("entry-next-id-390")
    }

    @Test fun swapTransferRetainsDraftAndPostsExactlyTwoOppositeLegs() {
        animationScale(1f)
        start()
        val model = ui.activity.model
        val book = model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english = false) } }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").performTextInput("25000")
        ui.onNodeWithTag("Transfer").performClick()
        ui.onNodeWithTag("save").assertIsNotEnabled()
        val from = model.state.value.draft!!.from
        val to = book.manualAccounts().first { it != from }
        ui.onNodeWithTag("other").performClick()
        ui.onNodeWithTag("pick-"+from.id).assertDoesNotExist()
        ui.onNodeWithTag("pick-"+to.id).performScrollTo().performClick()
        ui.waitForIdle()
        ui.mainClock.autoAdvance = false
        try {
            capture("motion-swap-000")
            val save = bounds("save")
            tap("swap-accounts")
            repeat(16) { frame ->
                ui.mainClock.advanceTimeBy(32L)
                assertEquals(save.bottom, bounds("save").bottom, 1f)
                assertSame(book, model.state.value.ledger)
                capture("motion-swap-"+((frame+1)*32).toString().padStart(3,'0'))
            }
        } finally { ui.mainClock.autoAdvance = true }
        ui.waitForIdle()
        assertSame(book, model.state.value.ledger)
        assertEquals(to, model.state.value.draft!!.from)
        assertEquals(from, model.state.value.draft!!.to)
        capture("entry-swap-id-390")
        ui.onNodeWithTag("save").performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.let { it.saved || it.saveFailed } }
        assertTrue("Save must complete successfully", model.state.value.saved)
        val after = model.state.value.ledger!!
        assertEquals(book.entries.size + 2, after.entries.size)
        assertEquals(book.balances.getValue(from) + 25000L, after.balances.getValue(from))
        assertEquals(book.balances.getValue(to) - 25000L, after.balances.getValue(to))
    }

    @Test fun sampleBalanceTransferAndDiscardRespectWalletPrivacy() {
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        ui.runOnIdle { model.update { copy(english = false, dark = true) } }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").performTextInput("25000")
        val source = requireNotNull(model.state.value.draft).from
        val after = Style(true, false).money(book.balances.getValue(source) - 25000L)
        ui.onNodeWithTag("entry-balance").assertTextContains(after)
        capture("posting-balance-id-390",dialog=true)
        ui.onNodeWithTag("Transfer").performClick()
        ui.onNodeWithTag("entry-balance").assertDoesNotExist()
        ui.onNodeWithTag("other").performClick()
        ui.onNodeWithTag("picker-counterpart").assertIsDisplayed()
        val to = book.manualAccounts().first { it != source }
        ui.onNodeWithTag("pick-"+to.id).performScrollTo().performClick()
        ui.onNodeWithTag("entry-balance").assertTextContains(after)
        ui.runOnIdle { model.update { copy(walletHidden=true) } }
        ui.onNodeWithText(after).assertDoesNotExist()
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("discard-subject").assertTextContains(MASKED_AMOUNT,substring=true)
        ui.onNodeWithText("25.000",substring=true).assertDoesNotExist()
        capture("discard-private-id-390",dialog=true)
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertEquals(to,model.state.value.draft?.to)
        assertEquals(book.balances,model.state.value.ledger?.balances)
    }

    @Test fun sampleEditorPickersOptionsAndDiscard() {
        animationScale(1f)
        start()
        ui.runOnIdle { ui.activity.model.update { copy(english = false, dark = true) } }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").performTextInput("25000")
        ui.waitForIdle()
        ui.mainClock.autoAdvance = false
        try {
            fun sample(prefix: String, tag: String) {
                capture("motion-"+prefix+"-000")
                val fixed = if (prefix == "options") bounds("save") else null
                tap(tag)
                repeat(16) { i ->
                    ui.mainClock.advanceTimeBy(32L)
                    if (fixed != null) {
                        val live = bounds("save")
                        assertEquals("Save moved at sample $i", fixed.bottom, live.bottom, 1f)
                        assertTrue("Save clipped at sample $i: $live", live.height >= 48f)
                    }
                    if (prefix == "discard" && i >= 1) assertTrue(bounds("sheet").height < 400f)
                    capture("motion-"+prefix+"-"+((i+1)*32).toString().padStart(3,'0'))
                }
                ui.mainClock.advanceTimeBy(600L)
            }
            sample("category", "other")
            sample("return", "close")
            sample("method", "payment")
            sample("paid", "pick-qris")
            sample("options", "more-options")
            sample("discard", "close")
            assertEquals(Panel.Discard, ui.activity.model.state.value.panel)
        } finally { ui.mainClock.autoAdvance = true }
        ui.waitForIdle()
        verifyPanelCancel(Panel.Discard, Panel.Editor)
        ui.onNodeWithTag("amount").assertIsDisplayed()
        val before = ui.activity.model.state.value
        assertEquals("25000", requireNotNull(before.draft).digits)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("discard").assertIsEnabled().performClick()
        ui.waitForIdle()
        val after = ui.activity.model.state.value
        assertNull(after.panel)
        assertNull(after.draft)
        assertNull(after.original)
        assertSame(before.ledger, after.ledger)
    }

    @Test fun searchLocalAccountRecordCancelAndResumeSameQuery() {
        start()
        val model = ui.activity.model
        val book = model.state.value.ledger!!
        val account = book.manualAccounts().first()
        ui.runOnIdle { model.update { copy(english=false) } }
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-search").performTextReplacement(account.name)
        val hit = "hit-AccountList-"+account.id
        ui.onNodeWithTag(hit).assertIsDisplayed()
        capture("entry-search-account-id-390")
        ui.onNodeWithTag(hit).performClick()
        ui.onNodeWithTag("account-record").performScrollTo().performClick()
        assertEquals(account, model.state.value.draft!!.from)
        ui.onNodeWithTag("close").performClick()
        assertEquals(Panel.AccountDetail, model.state.value.panel)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag(hit).assertIsDisplayed()
        assertSame(book, model.state.value.ledger)
    }

    @Test fun scheduleFromPlanAndValidateIncomeBeforeUndo() {
        start()
        val model = ui.activity.model
        val book = model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english = false, panel = Panel.Planned) } }
        capture("entry-plan-list-id-390")
        ui.onNodeWithTag("plan-record").performClick()
        ui.onNodeWithTag("Income").performClick()
        ui.onNodeWithTag("amount").performTextReplacement("Rp 42.000")
        assertTrue(model.state.value.draft!!.isPlanned)
        capture("entry-planned-income-id-390")
        ui.onNodeWithTag("more-options").performScrollTo().performClick()
        ui.onNodeWithTag("planned-toggle").performScrollTo().performClick()
        ui.onNodeWithTag("save").assertIsEnabled().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.let { it.saved || it.saveFailed } }
        assertTrue("Save must complete successfully", model.state.value.saved)
        assertEquals(book.balances.values.sum() + 42000L, model.state.value.ledger!!.balances.values.sum())
        ui.onNodeWithTag("undo").performScrollTo().performClick()
        assertSame(book, model.state.value.ledger)
    }

    @Test @Config(qualifiers = "in-rID-w360dp-h780dp-port-night-mdpi")
    fun entryGeometry360() = entryGeometry(360)

    @Test @Config(qualifiers = "in-rID-w412dp-h900dp-port-night-mdpi")
    fun entryGeometry412() = entryGeometry(412)

    private fun entryGeometry(width: Int) {
        start()
        val model = ui.activity.model
        assertEquals(width, ui.activity.window.decorView.width)
        ui.runOnIdle { model.update { copy(english = false) } }
        for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
            ui.runOnIdle {
                ui.activity.setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, scale)) { LabApp(model) }
                }
            }
            if (model.state.value.panel == null) ui.onNodeWithTag("add").performClick()
            ui.onNodeWithTag("amount").performScrollTo().performTextReplacement("123456789012")
            for (dark in listOf(true, false)) {
                ui.runOnIdle { model.update { copy(dark = dark) } }
                capture("entry-"+width+"-"+(scale*100).toInt()+"-"+if (dark) "dark" else "light")
            }
            for (tag in listOf("amount","entry-date","Expense","Income","Transfer","source","other","payment","note","more-options")) {
                ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
                val box = bounds(tag)
                assertTrue("$tag on $width at $scale: $box", box.width >= 48f && box.height >= 48f)
                assertTrue(box.bottom <= bounds("save").top)
            }
            val shortcut = bounds("template-open")
            assertEquals(48f, shortcut.width, .1f)
            assertEquals(shortcut.width,shortcut.height,.1f)
            assertTrue(shortcut.right <= bounds("close").left)
            for (tag in listOf("save","close","template-open","create-more")) {
                val box = bounds(tag)
                assertTrue("$tag on $width at $scale: $box", box.width >= 48f && box.height >= 48f)
            }
        }
    }

    @Test fun retryFromFailedStateKeepsPayeeUntilConfirmed() {
        start()
        val model = ui.activity.model
        val book = model.state.value.ledger!!
        val payee = book.catalog.payees.first()
        val d = book.begin().choosePayee(payee, book).copy(digits = "25000", note = "Kopi")
        ui.runOnIdle {
            model.update { copy(panel = Panel.Editor, english = false, draft = d, original = d, saveFailed = true) }
        }
        ui.onNodeWithTag("Transfer").performClick()
        ui.onNodeWithTag("save").assertIsNotEnabled()
        capture("entry-confirm-transfer-id-390")
        ui.onNodeWithTag("keep-payee").performScrollTo().performClick()
        assertEquals(d, model.state.value.draft)
        assertSame(book, model.state.value.ledger)
        capture("entry-retry-id-390")
        ui.onNodeWithTag("save").assertIsEnabled().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.saved }
        val row = model.state.value.ledger!!.entries.single { it.id == d.key }
        assertEquals(payee.id, row.payeeId)
        assertEquals(-25000L, row.signed)
    }

    @Test fun receiptExplainsAllocationAndOpensItsExactJournal() {
        start()
        val model = ui.activity.model
        val initial = requireNotNull(model.state.value.ledger)
        val plan = requireNotNull(initial.catalog.budget)
        val entry = initial.entries.first { initial.receiptBudgetAmounts(it).isNotEmpty() }
        val id = initial.receiptBudgetAmounts(entry).keys.first()
        val tracker = initial.catalog.trackers.first().copy(manualLinks = setOf(entry.id), ruleLinks = emptySet())
        val book = initial.copy(catalog = initial.catalog.copy(trackers = listOf(tracker)))
        fun show() {
            ui.runOnIdle { model.update { copy(ledger = book, panel = Panel.Receipt, receipt = entry, english = false) } }
            ui.onNodeWithTag("receipt-links").performScrollTo().performClick()
        }
        show()
        ui.onNodeWithTag("receipt-tracker-"+tracker.id).performScrollTo().assertIsDisplayed()
        capture("receipt-links-id-390")
        ui.onNodeWithTag("receipt-budget-"+id).performScrollTo().performClick()
        val result = model.state.value
        assertEquals(Tab.Journal, result.tab)
        assertNull(result.receipt)
        assertNull(result.panel)
        assertEquals(JournalSource.Budget(id), result.filters.source)
        assertEquals(book.budgetNet(plan.lines.single { it.id == id }, plan), book.journalResult(result.journalQuery(book)).net)
        ui.waitForIdle()
        capture("receipt-budget-journal-id-390")
        show()
        ui.onNodeWithTag("receipt-tracker-"+tracker.id).performScrollTo().performClick()
        assertEquals(JournalSource.Tracker(tracker.id), model.state.value.filters.source)
        assertEquals(setOf(entry.id), book.journalResult(model.state.value.journalQuery(book)).contributions.keys)
        assertSame(book, model.state.value.ledger)
    }

    @Test fun selectWalletFilterFindRegionalBankAndSwitchBackToInitials() {
        start()
        val model = ui.activity.model
        fun choose(tag: String) = ui.onNodeWithTag(tag).performScrollTo().performClick()
        ui.runOnIdle { model.update { copy(english = false, tab = Tab.Accounts, dark = true) } }
        capture("institutions-dark-id-390")
        ui.runOnIdle { model.update { copy(dark = false) } }
        capture("institutions-light-id-390")
        ui.runOnIdle { model.update { copy(dark = true) } }
        ui.onNodeWithContentDescription("Tambah akun").performClick()
        fun saveAccount() {
            ui.onNodeWithTag("account-save").assertIsEnabled().assertIsDisplayed().performClick()
            // The worker posts its result to Main after the initial Compose
            // idle. Synchronize with the activity on each poll so a paused
            // Robolectric looper can deliver that continuation.
            ui.waitUntil(20_000) {
                ui.runOnIdle { !ui.activity.model.state.value.saving }
            }
            assertFalse("Account validation failed", model.state.value.saveFailed)
            assertEquals(Panel.AccountDetail, model.state.value.panel)
        }
        ui.onNodeWithTag("account-name").performTextInput("Dana darurat")
        choose("logo-picker")
        choose("logo-next")
        ui.onNodeWithTag("logo-choice-gopay").assertExists()
        choose("logo-group-2")
        ui.onNodeWithTag("logo-choice-bca").assertDoesNotExist()
        ui.onNodeWithTag("logo-choice-linkaja").performScrollTo()
        capture("logo-wallets-id-390")
        val search = ui.onNodeWithTag("logo-search").performScrollTo()
        search.performTextInput("qqqq")
        ui.onNodeWithTag("logo-empty").assertExists()
        search.performTextReplacement("bpd diy")
        ui.onNodeWithTag("logo-choice-bpd-diy").performScrollTo()
        capture("logo-search-id-390")
        choose("logo-choice-bpd-diy")
        ui.onNodeWithTag("account-name").performScrollTo()
        ui.onNodeWithTag("logo-search").assertDoesNotExist()
        ui.onNodeWithTag("account-name").assertTextEquals("Dana darurat")
        ui.onNodeWithTag("issuer-bpd-diy",useUnmergedTree=true).assertIsDisplayed()
        capture("logo-preview-id-390")
        saveAccount()
        val id = model.state.value.selectedAccountId!!
        fun saved() = model.state.value.ledger!!.accounts.single { it.id == id }
        assertEquals(Institution.Diy, saved().institution())
        assertEquals(0L, saved().opening)
        capture("logo-detail-id-390")
        choose("account-record")
        ui.onNodeWithText("Bank BPD DIY").assertIsDisplayed()
        ui.onNodeWithTag("source").performClick()
        ui.onNodeWithTag("pickerSearch").performTextReplacement("Yogyakarta")
        ui.onNodeWithTag("pick-"+id).assertIsDisplayed().performClick()
        assertEquals(id, model.state.value.draft!!.from.id)
        capture("logo-entry-id-390")
        ui.onNodeWithTag("close").performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.panel == Panel.AccountDetail }
        ui.onNodeWithTag("account-edit").performClick()
        choose("logo-picker")
        choose("logo-mode-initials")
        ui.onNodeWithTag("account-name").performScrollTo().performTextReplacement("BCA")
        saveAccount()
        assertEquals(INITIALS, saved().logoKey)
        assertNull(saved().institution())
    }

    @Test fun inspectEveryBundledLogoAtPickerScale() {
        start()
        ui.runOnIdle {
            ui.activity.setContent {
                Column(Modifier.fillMaxSize().background(Color(0xff15171a)),
                    verticalArrangement = Arrangement.SpaceEvenly) {
                    Institution.entries.chunked(4).forEach { batch ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            batch.forEach { IssuerLogo(it, 66.dp, 40.dp, "") }
                        }
                    }
                }
            }
        }
        Institution.entries.forEach { ui.onNodeWithTag("issuer-" + it.key).assertIsDisplayed() }
        capture("logo-catalog-id-390")
    }

    private fun recordTransition(prefix: String, tag: String) {
        ui.waitForIdle()
        ui.mainClock.autoAdvance=false
        try {
            capture("motion-"+prefix+"-000")
            tap(tag)
            repeat(16) { frame ->
                ui.mainClock.advanceTimeBy(32L)
                capture("motion-"+prefix+"-"+((frame+1)*32).toString().padStart(3,'0'))
            }
            ui.mainClock.advanceTimeBy(650L)
        } finally { ui.mainClock.autoAdvance=true }
    }

    @Test fun walletPrivacyRemovesOnlyAmountsAndPreservesCardOrder() {
        animationScale(1f)
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val accounts=book.sortedAccounts(AccountSort.Auto)
        val first=accounts.first()
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Accounts,dark=true,walletMode=true) } }
        ui.onNodeWithTag("wallet-"+first.id).performClick()
        ui.waitForIdle()
        ui.mainClock.autoAdvance=false
        try {
            ui.onNodeWithTag("wallet-visibility").performClick()
            for (ms in 32..224 step 32) {
                ui.mainClock.advanceTimeBy(32L)
                capture("privacy-eye-"+ms.toString().padStart(3,'0'))
            }
            ui.mainClock.advanceTimeBy(600L)
        } finally { ui.mainClock.autoAdvance=true }
        ui.onNodeWithTag("wallet-record-"+first.id).assertIsDisplayed()
        ui.onNodeWithTag("wallet-detail-"+first.id).assertIsDisplayed()
        ui.onAllNodes(hasText("Rp",substring=true),useUnmergedTree=true).assertCountEquals(0)
        capture("wallet-hidden-id-390")
        ui.onNodeWithTag("wallet-visibility").performClick()
        ui.onNodeWithTag("wallet-record-"+first.id).assertIsDisplayed()
        val a=bounds("wallet-detail-"+first.id)
        val b=bounds("wallet-record-"+first.id)
        assertTrue(a.height>=48f && b.height>=48f && a.right<=b.left && a.height<=52f)
        assertEquals(book,model.state.value.ledger)
    }

    @Test fun switchWalletOpenFirstCardAndRecordWithThatAccount() {
        animationScale(1f)
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val accounts=book.sortedAccounts(AccountSort.Auto)
        val first=accounts.first().id
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Accounts,dark=true) } }
        assertTrue(bounds("workspace").bottom >= bounds("dock-tabs").bottom)
        ui.onNodeWithTag("wallet-toggle").performClick()
        capture("wallet-stack-id-390")
        accounts.map { bounds("wallet-"+it.id) }.zipWithNext().forEach { (a,b) ->
            assertTrue(a.height>=48 && a.bottom <= b.top)
        }
        val sizes=accounts.map { bounds("face-"+it.id) }
        sizes.forEach { frame ->
            assertEquals(sizes.first().height,frame.height,1f)
            assertEquals(1.586f,frame.width/frame.height,.02f)
        }
        sizes.zipWithNext().forEach { (a,b) -> assertTrue(a.bottom>b.top+120f) }
        recordTransition("wallet","wallet-"+first)
        capture("wallet-open-id-390")
        assertTrue(bounds("wallet-"+accounts.last().id).bottom<=bounds("wallet-"+first).top)
        assertTrue(bounds("wallet-record-"+first).bottom<=bounds("dock-tabs").top)
        assertEquals(sizes.first().height,bounds("face-"+first).height,1f)
        ui.onNodeWithTag("wallet-record-"+first).performClick()
        ui.waitForIdle()
        assertEquals(first,model.state.value.draft!!.from.id)
        assertEquals(Panel.Editor,model.state.value.panel)
        capture("wallet-entry-id-390")
    }

    @Test fun cardArtIsBoundToTheRightInstitutionAndKeepsItsAspect() {
        start()
        val base=ui.activity.model.state.value.ledger!!.accounts.first()
        val variants=WalletArt.entries
        assertEquals(variants.size,variants.map { it.key }.distinct().size)
        for (art in variants) {
            assertTrue(validAccountMark(art.owner))
            assertTrue(validCardStyle(art.key))
            assertEquals(art,base.copy(logoKey=art.owner,cardStyle=art.key).artwork())
            assertNull(base.copy(logoKey=INITIALS,cardStyle=art.key).artwork())
        }
        val pages=variants.partition { it.resource!=null }
        assertEquals(9,pages.first.size)
        for (page in listOf(pages.first,pages.second)) {
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides Style(true,false)) {
                    Column(Modifier.fillMaxSize().background(style.canvas),verticalArrangement=Arrangement.SpaceEvenly) {
                        page.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                                pair.forEach { art ->
                                    Column(Modifier.width(154.dp)) {
                                        ArtSample(art,Modifier.testTag("art-"+art.key))
                                        Label(art.title,11,true)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        for(art in page) {
            val face=bounds("art-"+art.key)
            assertEquals(1.586f,face.width/face.height,.015f)
        }
        capture(if(page===pages.first) "wallet-art-id-390" else "wallet-local-id-390")
        }
    }

    @Test fun openEachCardWithoutChangingBalancesOrOrder() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val accounts=book.sortedAccounts(AccountSort.Auto)
        ui.runOnIdle { model.update { copy(english=false,dark=true,tab=Tab.Accounts,walletMode=true) } }
        for (account in accounts.drop(1).dropLast(1)) {
            ui.onNodeWithTag("wallet-"+account.id).performClick()
            ui.onNodeWithTag("wallet-record-"+account.id).assertIsDisplayed()
            assertTrue(bounds("wallet-record-"+account.id).bottom <= bounds("dock-tabs").top)
            capture("wallet-front-"+account.markKey()+"-id-390")
            assertSame(book,model.state.value.ledger)
            assertEquals(accounts,book.sortedAccounts(AccountSort.Auto))
        }
    }

    @Test fun chooseCardFaceFromAccountAndReturnToList() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val first=book.sortedAccounts(AccountSort.Auto).first().id
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Accounts,walletMode=true,dark=true) } }
        fun click(tag:String) = ui.onNodeWithTag(tag).performScrollTo().performClick()
        click("wallet-"+first)
        click("wallet-detail-"+first)
        click("account-edit")
        click("card-style")
        ui.onNodeWithTag("finish-paspor-platinum").performScrollTo()
        capture("wallet-bank-design-id-390")
        ui.onNodeWithTag("finish-ink").performScrollTo()
        assertTrue(bounds("finish-ink").bottom <= bounds("account-return").top)
        capture("wallet-picker-id-390")
        click("finish-sun")
        ui.onNodeWithTag("account-save").assertIsEnabled().performClick()
        ui.waitUntil(20_000) { ui.runOnIdle { !ui.activity.model.state.value.saving } }
        val updated=model.state.value.ledger!!
        assertEquals("sun",updated.accounts.first { it.id==first }.cardStyle)
        assertEquals(book.balances.mapKeys{it.key.id},updated.balances.mapKeys{it.key.id})
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("wallet-"+first).assertIsDisplayed()
        capture("wallet-changed-id-390")
        click("wallet-toggle")
        ui.onNodeWithTag("account-"+first).assertIsDisplayed()
    }

    @Test fun journalAmountShowsOnlyTheCurrentValueMidTransition() {
        animationScale(1f)
        start()
        val model = ui.activity.model
        val ledger = requireNotNull(model.state.value.ledger)
        val s = Style(true, false)
        val latest = ledger.journalResult(JournalQuery("", JournalFilter(kind = Kind.Income), ledger.months.first().month))
        val previous = s.money(ledger.allJournalRows.net)
        val current = s.money(latest.income)
        assertNotEquals(previous, current)
        ui.runOnIdle { model.update { copy(tab = Tab.Journal, dark = true, english = false) } }
        tap("journal-kinds")
        ui.onNodeWithTag("journal-net", useUnmergedTree = true).assertTextEquals(previous)
        ui.mainClock.autoAdvance = false
        try {
            tap("quick-Income")
            ui.mainClock.advanceTimeBy(96L)
            ui.onNodeWithTag("journal-net", useUnmergedTree = true).assertTextEquals(current)
            val underAmount = hasAnyAncestor(hasTestTag("journal-net"))
            ui.onAllNodes(underAmount and hasText(previous), useUnmergedTree = true).assertCountEquals(0)
            ui.onAllNodes(underAmount and hasText(current), useUnmergedTree = true).assertCountEquals(1)
        } finally { ui.mainClock.autoAdvance = true }
    }

    @Test fun filterJournalWithoutCoveringControls() {
        animationScale(1f)
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal,dark=true) } }
        assertTrue(bounds("workspace").bottom >= bounds("dock-tabs").bottom)
        tap("journal-kinds")
        recordTransition("journal","quick-Income")
        ui.onNodeWithTag("quick-Income").assertIsSelected()
        assertTrue(bounds("search").right < bounds("journal-filters").left)
        capture("journal-income-id-390")
        ui.onNodeWithTag("journal-filters").performClick()
        capture("journal-filter-open-id-390")
    }

    @Test fun compactBankSymbolsAreSquareAndLabeled() {
        start()
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides Style(true,false)) {
                    Column(Modifier.fillMaxSize().background(style.canvas),verticalArrangement=Arrangement.SpaceEvenly) {
                        Institution.entries.chunked(4).forEach { batch ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceEvenly) {
                                batch.forEach { issuer ->
                                    Column(Modifier.width(88.dp),horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally) {
                                        CompactMark(issuer,36.dp,"")
                                        Label(issuer.title,11)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Institution.entries.forEach {
            val box = bounds("issuer-"+it.key)
            assertEquals(36f,box.width,.01f)
            assertEquals(box.width,box.height,.01f)
        }
        capture("wallet-marks-id-390")
    }

    @Test @Config(qualifiers = "in-rID-w320dp-h740dp-port-night-mdpi")
    fun walletAndJournalAtNarrowWidthWithLargeType() {
        start()
        val model=ui.activity.model
        animationScale(0f)
        try {
            ui.runOnIdle {
                model.update { copy(english=false,dark=true,walletMode=true,tab=Tab.Accounts) }
                ui.activity.setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
                }
            }
            val first=model.state.value.ledger!!.sortedAccounts(AccountSort.Auto).first().id
            assertTrue(bounds("wallet-toggle").right < bounds("account-sort").left)
            ui.onNodeWithTag("wallet-"+first).performClick()
            ui.onNodeWithTag("wallet-record-"+first).assertIsDisplayed()
            assertTrue(bounds("wallet-record-"+first).bottom <= bounds("dock-tabs").top)
            assertTrue(bounds("wallet-detail-"+first).right < bounds("wallet-record-"+first).left)
            capture("wallet-large-id-320")
            ui.onNodeWithTag("wallet-detail-"+first).performClick()
            ui.onNodeWithTag("account-edit").performScrollTo().performClick()
            ui.onNodeWithTag("card-style").performScrollTo().performClick()
            ui.onNodeWithTag("finish-halo").performScrollTo()
            assertTrue(bounds("finish-halo").bottom <= bounds("account-return").top)
            capture("wallet-design-large-id-320")
            ui.runOnIdle { model.update { copy(tab=Tab.Journal,panel=null) } }
            assertTrue(bounds("search").right < bounds("journal-filters").left)
            tap("journal-kinds")
            val quick = listOf("all","Expense","Income","Transfer").map { name ->
                val tag = "quick-"+name
                ui.onNodeWithTag(tag).assertIsDisplayed()
                bounds(tag)
            }
            quick.forEach { assertTrue(it.height >= 48f && it.width >= 48f) }
            assertTrue(quick[0].right<=quick[1].left && quick[1].bottom<=quick[3].top)
            assertTrue(quick[0].bottom<=quick[2].top && quick[2].right<=quick[3].left)
            capture("journal-large-id-320")
            ui.onNodeWithTag("journal-map").performClick()
            capture("activity-large-id-320")
            ui.onNodeWithTag("journal-map").performClick()
            ui.onNodeWithTag("quick-Transfer").performClick().assertIsSelected()
        } finally { animationScale(1f) }
    }

    @Test fun inspectContributionsAndFollowARealDate() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val latest=book.allJournalRows.groups.keys.maxOrNull()!!
        val month=java.time.YearMonth.from(latest)
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal,dark=true) } }
        ui.onNodeWithTag("journal-map").performClick()
        capture("activity-map-id-390")
        ui.onNodeWithTag("activity-day-prev").performClick()
        ui.onNodeWithTag("activity-day-next").performClick()
        ui.onNodeWithTag("activity-month-prev").performClick()
        capture("activity-previous-id-390")
        ui.onNodeWithTag("activity-today").performClick()
        ui.onNodeWithTag("activity-day-next").assertIsNotEnabled()
        ui.onNodeWithTag("activity-month-prev").performClick()
        ui.onNodeWithTag("activity-month-next").performClick()
        val block=ActivityMonth(month)
        val day=book.allJournalRows.groups.keys.filter { it!=latest && java.time.YearMonth.from(it)==month }.minOrNull()!!
        ui.onNodeWithTag("activity-"+month).performTouchInput {
            val offset=block.lead+day.dayOfMonth-1
            click(Offset(width*(offset/7+.5f)/block.weeks,height*(offset%7+.5f)/7f))
        }
        ui.onNodeWithTag("activity-open").performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(day,model.state.value.filters.from)
        assertEquals(day,model.state.value.filters.until)
        ui.onNodeWithTag("journal-count",useUnmergedTree=true).assertTextEquals(book.allJournalRows.groups.getValue(day).size.toString())
        capture("activity-day-id-390")
    }

    @Test fun dailyReceiptsShareOneDashboardSheetAndKeepPicksIndependent() {
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle { model.update { copy(english=false,dark=true) } }
        val list=ui.onNodeWithTag("workspace")
        list.performScrollToNode(hasTestTag("all-transactions"))
        ui.onNodeWithTag("widget-latest-records").performScrollTo()
        val first=book.months.first().entries.first()
        val sheet=bounds("recent-receipt")
        val recent=book.months.first().entries.take(5)
        assertTrue(recent.map { it.date }.distinct().size>1)
        recent.forEach { entry ->
            ui.onNodeWithTag("journal-day-"+entry.date).assertDoesNotExist()
            val row=bounds("journal-record-"+entry.id)
            assertTrue(row.top>=sheet.top && row.bottom<=sheet.bottom)
        }
        val rows=recent.map { bounds("journal-record-"+it.id) }
        for((a,b) in rows.zipWithNext()) assertTrue(b.top-a.bottom in 0f..2f)
        ui.onNodeWithTag("journal-record-"+recent.last().id).performScrollTo()
        list.performTouchInput { swipeUp() }
        ui.waitForIdle()
        assertTrue("Recent items must clear the dock",bounds("journal-record-"+recent.last().id).bottom<=bounds("dock-tabs").top)
        ui.onNodeWithTag("journal-record-"+first.id).performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(first.id,model.state.value.receipt?.id)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("all-transactions").performScrollTo().performClick()
        ui.onNodeWithTag("journal-select").performClick()
        val pick=ui.onNodeWithTag("batch-row-0")
        pick.performScrollTo().assertIsOff().performClick()
        pick.assertIsOn()
        assertEquals(Panel.Batch,model.state.value.panel)
        pick.performClick().assertIsOff()
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-night-mdpi")
    fun dailyReceiptsSeparateSelectionFromCategoryAtLargeType() {
        start()
        val model=ui.activity.model
        ui.runOnIdle {
            model.update { copy(english=false,dark=true,tab=Tab.Journal,panel=Panel.Batch) }
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
            }
        }
        val row=ui.onNodeWithTag("batch-row-0")
        row.performScrollTo().assertIsDisplayed().performClick().assertIsOn()
        val check=ui.onNodeWithTag("batch-check-0",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        val category=ui.onNodeWithTag("batch-category-0",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        assertTrue(check.width>0 && category.width>0 && check.right<category.left)
        assertTrue(bounds("batch-row-0").bottom<=bounds("batch-next").top)
        ui.onNodeWithTag("batch-next").assertIsEnabled()
    }

    @Test fun dailyReceiptsUnrollCordBeforePaperWithStationaryPrint() {
        animationScale(1f)
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,dark=true,tab=Tab.Journal) } }
        ui.waitForIdle()
        val list=ui.onNodeWithTag("workspace")
        val day=requireNotNull(model.state.value.ledger).allJournalRows.groups.keys.elementAt(3)
        val tag="journal-day-"+day
        fun advance() {
            ui.mainClock.advanceTimeBy(32)
            ui.waitForIdle()
        }
        ui.mainClock.autoAdvance=false
        try {
            list.performTouchInput { down(Offset(center.x,height*.78f)) }
            repeat(2) { advance() }
            // Offset the second controls row so the paper sample stays above the dock.
            val extra=(bounds("journal-kinds").top-bounds("search").top).coerceAtLeast(0f)
            repeat(6) {
                list.performTouchInput { moveBy(Offset(0f,-30f-extra/6f),32L) }
                advance()
            }
            val fixed=bounds(tag)
            val row="journal-record-"+requireNotNull(model.state.value.ledger).allJournalRows.groups.getValue(day).first().id
            val printed=bounds(row)
            // Sample only the joining cord, the empty center of the heading
            // and the left paper margin below it. No snapshots are written.
            val trace=List(20) {
                assertEquals(fixed,bounds(tag))
                assertEquals(printed,bounds(row))
                val colors=ui.runOnIdle {
                    val strip=Bitmap.createBitmap(120,140,Bitmap.Config.ARGB_8888)
                    val canvas=Canvas(strip)
                    canvas.translate(-fixed.left,20f-fixed.top)
                    ui.activity.window.decorView.draw(canvas)
                    val sample=listOf(strip.getPixel(26,6),strip.getPixel(110,40),strip.getPixel(5,100))
                    strip.recycle()
                    sample
                }
                advance()
                colors
            }
            val end=trace.last()
            val order=end.indices.map { i -> trace.indexOfFirst { it[i]==end[i] } }
            assertTrue("order=$order trace=$trace",order[0]<order[1] && order[1]<order[2])
            assertEquals(end,trace[trace.lastIndex-1])
            list.performTouchInput { up() }
        } finally { ui.mainClock.autoAdvance=true }
    }

    @Test fun dailyReceiptsRespectDisabledAnimationsAtTheLowerEdge() {
        animationScale(0f)
        try {
            start()
            val model=ui.activity.model
            ui.runOnIdle { model.update { copy(tab=Tab.Journal) } }
            ui.waitForIdle()
            val day=requireNotNull(model.state.value.ledger).allJournalRows.groups.keys.elementAt(3)
            val list=ui.onNodeWithTag("workspace")
            ui.mainClock.autoAdvance=false
            list.performTouchInput { down(Offset(center.x,height*.78f)) }
            // Offset the second controls row so the paper sample stays above the dock.
            val extra=(bounds("journal-kinds").top-bounds("search").top).coerceAtLeast(0f)
            repeat(6) {
                list.performTouchInput { moveBy(Offset(0f,-30f-extra/6f),32L) }
                ui.mainClock.advanceTimeBy(32)
                ui.waitForIdle()
            }
            val atRest=bounds("journal-day-"+day)
            ui.mainClock.advanceTimeBy(144)
            assertEquals(atRest,bounds("journal-day-"+day))
            list.performTouchInput { up() }
        } finally {
            ui.mainClock.autoAdvance=true
            animationScale(1f)
        }
    }

    @Test fun journalCanScrollBehindDockAndEndClearOfIt() {
        start()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,tab=Tab.Journal,dark=true) } }
        val list=ui.onNodeWithTag("workspace")
        assertTrue(bounds("workspace").bottom >= bounds("dock-tabs").bottom)
        val last=model.state.value.ledger!!.allJournalRows.groups.keys.minOrNull()!!
        list.performScrollToNode(hasTestTag("journal-day-"+last))
        list.performTouchInput { swipeUp() }
        ui.waitForIdle()
        assertTrue(bounds("journal-day-"+last).bottom < bounds("dock-tabs").top)
        capture("journal-end-id-390")
    }

    @Test fun activityMonthIsBijectiveAndNeverCountsASplitTwice() {
        for (year in 2023..2028) for(m in 1..12) {
            val month=java.time.YearMonth.of(year,m)
            val grid=ActivityMonth(month)
            val days=(0 until grid.weeks).flatMap { week -> (0..6).mapNotNull { grid.dateAt(week,it) } }
            assertEquals((1..month.lengthOfMonth()).map { month.atDay(it) },days)
            days.forEachIndexed { i,date -> assertEquals((grid.lead+i)%7+1,date.dayOfWeek.value) }
            assertNull(grid.dateAt(0,7))
            assertNull(grid.dateAt(grid.weeks,0))
        }
        start()
        val book=ui.activity.model.state.value.ledger!!
        book.months.forEach { view ->
            val result=book.journalResult(JournalQuery("",JournalFilter(monthOnly=true),view.month))
            val actual=book.allJournalRows.activityTotals(view.month)
            assertEquals(ActivityTotals(result.count,result.income,result.expense),actual)
        }
    }

    @Test fun inspectSimilarBeforeWritingAndUndoOnlyTheNewEntry() {
        start()
        val model = ui.activity.model
        val original = requireNotNull(model.state.value.ledger)
        val first = original.begin().copy(note = "Makan siang", digits = "34500", time = java.time.LocalTime.of(12, 10))
        val ledger = original.simulate(first)
        val draft = ledger.begin().copy(note = "Makan siang", digits = "34500", time = java.time.LocalTime.of(12, 15))
        ui.runOnIdle { model.update { copy(english = false, dark = true, ledger = ledger, panel = Panel.Editor,
            draft = draft, original = ledger.begin()) } }
        fun checkSave() {
            assertSame(ledger, model.state.value.ledger)
            assertEquals(draft, model.state.value.draft)
            assertNotNull(ledger.similarEntry(draft))
            ui.onNodeWithTag("save").assertIsEnabled().performClick()
            ui.waitForIdle()
            assertNotNull("Matching a draft must precede a write", model.state.value.similar)
            ui.onNodeWithTag("review-continue").assertIsDisplayed()
            ui.onNodeWithTag("save").assertDoesNotExist()
            assertSame(ledger, model.state.value.ledger)
            assertTrue(bounds("review-continue").bottom <= bounds("review-back").top)
        }
        checkSave()
        capture("review-match-id-390")
        val previous = requireNotNull(model.state.value.similar)
        ui.runOnIdle { model.save() }
        assertSame(previous, model.state.value.similar)
        ui.onNodeWithTag("close").performClick()
        assertEquals(draft, model.state.value.draft)
        checkSave()
        ui.onNodeWithTag("review-back").performClick()
        assertEquals(draft, model.state.value.draft)
        capture("review-return-id-390")
        checkSave()
        ui.runOnIdle { model.confirmSimilar(previous) }
        assertFalse(model.state.value.saving)
        assertSame(ledger, model.state.value.ledger)
        ui.onNodeWithTag("review-continue").assertIsEnabled().performClick()
        // Synchronize with the Robolectric main looper like awaitRefundWrite.
        // A cached StateFlow alone does not run the posted save continuation.
        ui.waitUntil(20_000) { !ui.activity.model.state.value.saving }
        assertFalse("Confirmed entry rejected", model.state.value.saveFailed)
        assertTrue("Explicit confirmation must commit", model.state.value.saved)
        assertNull(model.state.value.similar)
        assertEquals(ledger.entries.size + 1, model.state.value.ledger!!.entries.size)
        assertEquals(ledger.balances.values.sum() - 34500L, model.state.value.ledger!!.balances.values.sum())
        ui.onNodeWithText("Hanya di sesi ini", useUnmergedTree = true).assertIsDisplayed()
        capture("journal-session-id-390")
        ui.onNodeWithTag("undo").performScrollTo().performClick()
        assertSame(ledger, model.state.value.ledger)
        ui.onNodeWithTag("undo").assertDoesNotExist()
        capture("journal-reverted-id-390")
    }

    @Test fun emptyAndFilteredJournalOfferDifferentWaysOut() {
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        ui.runOnIdle { model.update { copy(tab = Tab.Journal, english = false, dark = true, filter = "Tiket kapal feri") } }
        ui.onNodeWithTag("clear-query").assertIsDisplayed()
        ui.onNodeWithTag("empty-add").assertDoesNotExist()
        capture("journal-no-results-id-390")
        ui.onNodeWithTag("clear-query").performClick()
        ui.onNodeWithTag("clear-query").assertDoesNotExist()
        assertEquals("", model.state.value.filter)
        ui.runOnIdle { model.update { copy(ledger = book.copy(entries = emptyList(), planned = emptyList(), bills = emptyList())) } }
        ui.onNodeWithTag("empty-add").assertIsDisplayed()
        assertTrue(bounds("empty-add").bottom + 11f <= bounds("journal-planned").top)
        capture("journal-first-id-390")
        ui.onNodeWithTag("empty-add").performClick()
        ui.onNodeWithTag("amount").assertIsDisplayed()
        ui.onNodeWithTag("save").assertIsNotEnabled()
    }

    @Test @Config(qualifiers = "in-rID-w320dp-h740dp-port-night-mdpi")
    fun similarEntryHasReachableActionsWithLongNotesAndLargeType() {
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        val first = book.begin().copy(digits = "73600", note = "Belanja bahan makanan untuk keluarga ".repeat(8))
        val ledger = book.simulate(first)
        val draft = first.copy(key = "again")
        ui.runOnIdle {
            model.update { copy(ledger = ledger, panel = Panel.Editor, draft = draft, original = draft, english = false, dark = true) }
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) { LabApp(model) }
            }
        }
        ui.waitForIdle()
        assertSame(ledger, model.state.value.ledger)
        assertTrue(ledger.accepts(draft))
        assertNotNull(ledger.similarEntry(draft))
        ui.onNodeWithTag("save").assertIsEnabled().performClick()
        ui.waitForIdle()
        assertNotNull("Review missing on small device", model.state.value.similar)
        ui.onNodeWithTag("review-continue").assertIsDisplayed()
        ui.onNodeWithTag("review-back").assertIsDisplayed()
        assertTrue(bounds("review-continue").bottom <= bounds("review-back").top)
        assertTrue(bounds("review-back").bottom <= 740f)
        capture("review-long-id-320")
        ui.onNodeWithTag("review-back").performClick()
        assertSame(ledger, model.state.value.ledger)
        assertEquals(draft, model.state.value.draft)
    }

    @Test fun balanceInspectionIsReadOnly() {
        start()
        val model = ui.activity.model
        val before = model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english = false, dark = true, panel = Panel.General) } }
        ui.onNodeWithTag("general-end").performScrollTo()
        ui.onNodeWithTag("check-start").assertIsDisplayed()
        assertTrue(bounds("check-start").bottom + 18f <= bounds("general-end").bottom)
        capture("check-start-id-390")
        ui.onNodeWithTag("check-start").performClick()
        ui.waitUntil(20_000) { ui.onAllNodesWithTag("check-result").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("general-end").performScrollTo()
        ui.onNodeWithTag("check-hide").assertIsDisplayed()
        assertTrue(bounds("check-hide").bottom + 18f <= bounds("general-end").bottom)
        ui.onNodeWithTag("check-result").assertIsDisplayed()
        capture("check-result-id-390")
        ui.onNodeWithTag("check-hide").performClick()
        ui.onNodeWithTag("check-result").assertDoesNotExist()
        assertSame(before, model.state.value.ledger)
        assertEquals(DiskStatus.Off, model.storage.state.value)
    }

    @Test @Config(qualifiers = "in-rID-w320dp-h740dp-port-night-mdpi")
    fun firstJournalEntryAtLargeType() {
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        ui.runOnIdle {
            model.update { copy(english = false, dark = true, tab = Tab.Journal,
                ledger = book.copy(entries = emptyList(), planned = emptyList(), bills = emptyList())) }
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) { LabApp(model) }
            }
        }
        ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag("empty-add"))
        ui.onNodeWithTag("empty-add").assertIsDisplayed()
        ui.onNodeWithTag("journal-planned").assertIsDisplayed()
        assertTrue(bounds("empty-add").bottom + 13f <= bounds("journal-planned").top)
        assertTrue(bounds("empty-title").bottom + 15f <= bounds("empty-detail").top)
        assertTrue(bounds("empty-detail").bottom + 23f <= bounds("empty-add").top)
        capture("journal-first-large-id-320")
        ui.onNodeWithTag("empty-add").performClick()
        ui.onNodeWithTag("save").assertIsNotEnabled()
    }

    @Test fun recoveryRequiresAnExplicitChoice() {
        start()
        var retried = 0
        var opened = 0
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides Style(true,false), LocalReducedMotion provides true) {
                    Box(Modifier.fillMaxSize().background(Color(0xff080809)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        BookUnavailable(true, { retried++ }, { opened++ })
                    }
                }
            }
        }
        ui.onNodeWithTag("book-retry").assertIsDisplayed()
        ui.onNodeWithTag("book-example").assertIsDisplayed()
        assertEquals(0, opened)
        capture("book-recovery-id-390")
        ui.onNodeWithTag("book-retry").performClick()
        assertEquals(1, retried)
        assertEquals(0, opened)
        ui.onNodeWithTag("book-example").performClick()
        assertEquals(1, opened)
    }

    @Test fun interruptedEncryptedWriteKeepsPreviousBook() {
        start()
        val book = requireNotNull(ui.activity.model.state.value.committedBook())
        val key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cipher = BookCodec.seal(book, key)
        val file = android.util.AtomicFile(File.createTempFile("book", ".test", ui.activity.cacheDir))
        try {
            val out = file.startWrite()
            out.write(cipher)
            file.finishWrite(out)
            val incomplete = file.startWrite()
            incomplete.write(cipher, 0, cipher.size / 2)
            file.failWrite(incomplete)
            assertEquals(book, BookCodec.open(file.readFully(), key))
        } finally { file.delete() }
    }

    @Test fun storageRejectsMissingKeyAndRecoversFromPartialWriteWithoutReplacingCopy() {
        start()
        val original = requireNotNull(ui.activity.model.state.value.committedBook())
        val revised = original.copy(dark = original.dark != true)
        val secret = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val path = File.createTempFile("atomic-book", ".test", ui.activity.cacheDir)
        check(path.delete())
        val file = android.util.AtomicFile(path)
        var missing = false
        var generated = 0
        val resolve: (Boolean) -> javax.crypto.SecretKey = { create ->
            if (create) generated++
            check(!missing || create)
            secret
        }
        val normal = AtomicBookStore(file, resolve, {})
        try {
            normal.save(original)
            val first = file.readFully()
            missing = true
            assertTrue(runCatching { normal.save(revised) }.isFailure)
            assertEquals(1, generated)
            assertArrayEquals(first, file.readFully())
            missing = false
            val interrupted = AtomicBookStore(file, resolve, {}) { out, data ->
                out.write(data, 0, data.size / 2)
                throw java.io.IOException("Simulated storage full")
            }
            assertTrue(runCatching { interrupted.save(revised) }.exceptionOrNull() is java.io.IOException)
            assertArrayEquals(first, file.readFully())
            assertEquals(original, normal.read())
            val short = AtomicBookStore(file, resolve, {}) { out, data ->
                out.write(data, 0, data.size - 1)
            }
            assertTrue(runCatching { short.save(revised) }.exceptionOrNull() is IllegalStateException)
            assertArrayEquals(first, file.readFully())
            assertEquals(original, normal.read())
            val altered = AtomicBookStore(file, resolve, {}) { out, data ->
                val wrong = data.copyOf()
                wrong[wrong.lastIndex] = (wrong.last().toInt() xor 1).toByte()
                out.write(wrong)
            }
            assertTrue(runCatching { altered.save(revised) }.exceptionOrNull() is IllegalStateException)
            assertArrayEquals(first, file.readFully())
            assertEquals(original, normal.read())
            normal.save(revised)
            assertEquals(revised, normal.read())
            assertEquals(1, generated)
        } finally { file.delete() }
    }

    @Test fun emptyFilteredJournalCanResetWithoutChangingAnyPosting() {
        start()
        val model = ui.activity.model
        val before = requireNotNull(model.state.value.ledger)
        ui.runOnIdle {
            model.update { copy(tab = Tab.Journal, english = false, dark = true,
                filters = JournalFilter(from = before.asOf.plusDays(1))) }
        }
        ui.onNodeWithTag("empty-reset").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("empty-filters").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("empty-reset").bottom + 13f <= bounds("empty-filters").top)
        capture("journal-empty-range-id-390")
        ui.onNodeWithTag("empty-reset").performScrollTo().performClick()
        ui.onNodeWithTag("journal-count",useUnmergedTree=true).assertExists()
        assertFalse(model.state.value.filters.active)
        assertSame(before, model.state.value.ledger)
    }

    @Test fun conflictingDraftKeyNeverShowsASuccessOrDropsTheDraft() {
        start()
        val model = ui.activity.model
        val before = requireNotNull(model.state.value.ledger)
        val draft = before.begin().copy(key = before.entries.first().id, digits = "916237", note = "Key collision")
        ui.runOnIdle {
            model.update { copy(draft = draft, original = draft, panel = Panel.Editor, saved = false) }
            model.save()
        }
        ui.waitUntil(20_000) { !ui.activity.model.state.value.saving }
        val after = model.state.value
        assertTrue(after.saveFailed)
        assertFalse(after.saved)
        assertSame(before, after.ledger)
        assertSame(draft, after.draft)
        assertEquals(Panel.Editor, after.panel)
    }

    @Test @Config(qualifiers = "in-rID-w320dp-h740dp-port-night-mdpi")
    fun expandedStorageActionsClearTheSheetFadeWithLargeType() {
        start()
        val model = ui.activity.model
        ui.runOnIdle {
            model.update { copy(english = false, dark = true, panel = Panel.General) }
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) { LabApp(model) }
            }
        }
        ui.onNodeWithTag("storage-choice").performScrollTo().performClick()
        ui.onNodeWithTag("storage-confirm").assertIsDisplayed()
        ui.onNodeWithTag("storage-cancel").assertIsDisplayed()
        assertTrue(bounds("storage-confirm").height >= 47f)
        assertTrue(bounds("storage-confirm").bottom + 30f <= bounds("sheet").bottom)
        assertTrue(bounds("storage-cancel").bottom + 11f <= bounds("storage-confirm").top)
        capture("storage-opt-in-large-id-320")
        ui.onNodeWithTag("storage-cancel").performClick()
        ui.onNodeWithTag("storage-confirm").assertDoesNotExist()
        assertEquals(DiskStatus.Off, model.storage.state.value)
    }

    @Test fun payingShowsActualPostingDayAndBalanceBeforeCommit() {
        start()
        val model = ui.activity.model
        val ledger = requireNotNull(model.state.value.ledger)
        val bill = ledger.bills.first { it.due != null && it.accountId != null && it.direction == Kind.Expense && it.expectedAmount != null }
        val account = ledger.accounts.single { it.id == bill.accountId }
        val after = Math.subtractExact(ledger.balances.getValue(account), bill.amount)
        ui.runOnIdle { model.update { copy(english=false,dark=true,panel=Panel.BillPay,selectedBillId=bill.id) } }
        ui.onNodeWithTag("bill-pay-record").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("bill-next-balance").performScrollTo().assertTextEquals(Style(true,false).money(after))
        ui.onNodeWithTag("bill-posting-date").assertIsDisplayed()
        assertSame(ledger,model.state.value.ledger)
        ui.onNodeWithTag("bill-pay-confirm").assertIsDisplayed().assertIsEnabled()
        assertTrue(bounds("bill-pay-confirm").height >= 47f)
        assertTrue(bounds("bill-pay-confirm").bottom <= bounds("sheet").bottom - 8f)
        capture("bill-pay-record-id-390")
        ui.onNodeWithTag("bill-pay-confirm").performClick()
        ui.waitForIdle()
        val pending = model.state.value
        assertTrue("Tap did not submit. Panel=${pending.panel} issue=${pending.billIssue} draft=${pending.draft!=null}",
            pending.saving || pending.panel==Panel.BillDetail || pending.billIssue!=null)
        ui.waitUntil(20_000) { ui.runOnIdle { !ui.activity.model.state.value.saving } }
        assertNull(model.state.value.billIssue)
        assertEquals(Panel.BillDetail,model.state.value.panel)
        val next = requireNotNull(model.state.value.ledger)
        assertEquals(after, next.balances.getValue(account))
        assertEquals(ledger.entries.size + 1, next.entries.size)
        val link = next.bills.single { it.id == bill.id }.periods.last()
        assertEquals(ledger.asOf, next.entries.single { it.id == link.transactionId }.date)
    }

    @Test @Config(sdk = [36], qualifiers = "in-rID-w390dp-h844dp-port-night-mdpi")
    fun android16PaymentPreviewBackAndPostAreSeparate() {
        start()
        assertEquals(36, android.os.Build.VERSION.SDK_INT)
        assertEquals(36, ui.activity.applicationInfo.targetSdkVersion)
        val model = ui.activity.model
        val before = requireNotNull(model.state.value.ledger)
        val bill = before.bills.first()
        val owner = before.accounts.single { it.id == bill.accountId }
        ui.runOnIdle { model.update { copy(english=false, dark=true, panel=Panel.BillDetail, selectedBillId=bill.id) } }
        ui.onNodeWithTag("bill-pay").performScrollTo().performClick()
        ui.onNodeWithTag("bill-pay-record").performScrollTo().performClick()
        ui.onNodeWithTag("bill-next-balance").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("bill-pay-confirm").assertIsDisplayed().assertIsEnabled()
        capture("bill-review-api36-id-390")
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
        assertEquals(Panel.BillDetail,model.state.value.panel)
        assertSame(before,model.state.value.ledger)
        ui.onNodeWithTag("bill-pay").performScrollTo().performClick()
        ui.onNodeWithTag("bill-pay-mark").assertIsSelected()
        ui.onNodeWithTag("bill-pay-record").performScrollTo().performClick()
        ui.onNodeWithTag("bill-pay-confirm").assertIsDisplayed().performClick()
        ui.waitUntil(20_000) { ui.runOnIdle { !ui.activity.model.state.value.saving } }
        assertEquals(Panel.BillDetail,model.state.value.panel)
        val result = requireNotNull(model.state.value.ledger)
        assertEquals(before.entries.size + 1, result.entries.size)
        assertEquals(before.balances.getValue(owner) - bill.amount,result.balances.getValue(owner))
        assertEquals(1,result.bills.single { it.id == bill.id }.periods.size)
    }

    @Test @Config(sdk = [36], qualifiers = "in-rID-w320dp-h740dp-port-night-mdpi")
    fun android16ExportScopeWithLargeTextAndBack() {
        start()
        val model = ui.activity.model
        val before = requireNotNull(model.state.value.ledger)
        ui.runOnIdle {
            model.update { copy(english=false,dark=true,panel=Panel.DataExportConfigure) }
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
            }
        }
        ui.onNodeWithTag("export-accounts").performScrollTo().performClick()
        val tag = "export-account-"+before.accounts.first().id
        ui.onNodeWithTag(tag).performScrollTo().performClick().assertIsOn()
        ui.onNodeWithTag("export-group-Investments").assertDoesNotExist()
        ui.onNodeWithTag("export-groups-all").performScrollTo()
        ui.onNodeWithTag("export-limited").assertIsDisplayed()
        assertTrue(bounds("export-limited").bottom + 32f <= bounds("export-scope").top)
        ui.onNodeWithText("Operasional",useUnmergedTree=true).assertExists()
        val heading = bounds("export-groups-heading")
        assertTrue(heading.width >= 210f)
        assertTrue(heading.height in 20f..42f)
        assertTrue(heading.bottom <= bounds("export-groups-all").top)
        val action = ui.onNodeWithTag("export-save")
        action.assertIsDisplayed().assertIsEnabled()
        assertTrue(bounds("export-save").height >= 47f)
        assertTrue(bounds("export-scope").bottom <= bounds("export-save").top)
        capture("export-limited-api36-large-id-320")
        ui.onNodeWithTag(tag).performScrollTo().performClick().assertIsOff()
        action.assertIsNotEnabled()
        backToForm(Panel.DataExportConfigure)
        ui.onNodeWithTag(tag).assertDoesNotExist()
        action.assertIsNotEnabled()
        assertNull(model.state.value.exportRequest)
        assertSame(before,model.state.value.ledger)
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
        assertEquals(Panel.DataExport, model.state.value.panel)
        assertNull(model.state.value.exportRequest)
        assertSame(before, model.state.value.ledger)
    }

    @Test fun ofxCorrectionExplainsTheBlockAndTheNextValidDocumentClearsIt(){
        start()
        val model=ui.activity.model
        val before=model.state.value.ledger!!
        val clean="<OFX><STMTRS><CURDEF>IDR<ACCTID>synthetic<BANKTRANLIST><STMTTRN><DTPOSTED>20261201<TRNAMT>-4200<FITID>bank-1</STMTTRN></BANKTRANLIST></STMTRS></OFX>"
        var data=clean.replace("<FITID>","<CORRECTACTION>REPLACE<CORRECTFITID>old<FITID>")
        val uri=android.net.Uri.parse("content://lajur.test/document/bank")
        org.robolectric.Shadows.shadowOf(ui.activity.application.contentResolver).registerInputStreamSupplier(uri){
            java.io.ByteArrayInputStream(data.toByteArray())
        }
        fun attempt(){
            ui.runOnIdle{
                assertTrue(model.prepareImport(Panel.CsvImport))
                model.completeImport(model.state.value.importRequest!!,uri)
            }
            ui.waitUntil(20000){ui.runOnIdle{!model.state.value.saving}}
        }
        ui.runOnIdle{model.update{copy(panel=Panel.CsvImport,english=false,csv=CsvWizard(format=ImportFormat.Ofx))}}
        attempt()
        ui.onNodeWithTag("ofx-problem").assertTextContains("koreksi bank",substring=true).assertIsDisplayed()
        assertNull(model.state.value.csv.table)
        assertSame(before,model.state.value.ledger)
        data=clean
        attempt()
        ui.onNodeWithTag("ofx-problem").assertDoesNotExist()
        ui.onNodeWithTag("csv-review").assertIsEnabled()
        assertEquals(CsvStage.Map,model.state.value.csv.stage)
        assertSame(before,model.state.value.ledger)
    }

    @Test fun debitOnlyBankStatementDisclosesDirectionBeforeReviewAndNeverCommitsAutomatically(){
        start()
        val model=ui.activity.model
        val l=model.state.value.ledger!!
        ui.runOnIdle{
            model.update{copy(panel=Panel.StatementImport,english=false)}
            model.mapStatementText("Tanggal,Debet,Keterangan\n"+l.asOf+",13500,Parkir")
        }
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.csv.stage==CsvStage.Map}}
        ui.onNodeWithTag("csv-direction").assertTextContains("pengeluaran",substring=true).assertIsDisplayed()
        ui.onNodeWithTag("csv-review").performClick()
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.csv.stage==CsvStage.Review}}
        assertEquals(-13500L,model.state.value.csv.preview!!.valid.single().amount)
        assertSame(l,model.state.value.ledger)
    }
    @Test fun bankDateExampleUsesTheSelectedColumnAndResetsWhenItChanges(){
        start()
        val model=ui.activity.model
        val ledger=model.state.value.ledger!!
        ui.runOnIdle{
            model.update{copy(panel=Panel.StatementImport,english=false)}
            model.mapStatementText("date,posted,amount\n03/04/2026,05/06/2026,40000")
        }
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.csv.stage==CsvStage.Map}}
        ui.onNodeWithTag("csv-review").assertIsNotEnabled()
        ui.onNodeWithTag("csv-date-month").performScrollTo().performClick()
        ui.onNodeWithTag("mapped-date").performScrollTo().assertTextContains("4 Mar 2026",substring=true)
        ui.onNodeWithTag("csv-review").assertIsEnabled()
        ui.onNodeWithTag("csv-map-date").performScrollTo().performClick()
        ui.onNodeWithTag("csv-map-date-posted").performScrollTo().performClick()
        ui.onNodeWithTag("csv-review").assertIsNotEnabled()
        ui.onNodeWithTag("mapped-date").performScrollTo().assertTextContains("05/06/2026",substring=true)
        ui.onNodeWithTag("csv-date-day").performScrollTo().performClick()
        ui.onNodeWithTag("csv-review").performClick()
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.csv.stage==CsvStage.Review}}
        assertEquals("2026-06-05",model.state.value.csv.preview!!.rows.single().date.toString())
        assertSame(ledger,model.state.value.ledger)
    }
    @Test fun nativeSectionHostsSwitchAllChildrenAndReturnFromBothPlannedDetails(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        fun open(path:String) {
            ui.runOnIdle{ model.update { copy(panel=null,english=false).openInternalPath(path) } }
            ui.waitForIdle()
        }
        fun tab(target:Panel)=ui.onNodeWithTag(if(target==Panel.PayeeSettings)"payee-settings" else "section-"+target.name)
        val groups=mapOf("/planned" to Panel.Bills,"/settings/payees" to Panel.PayeeDirectory,
            "/settings/ai" to Panel.AiFeatures,"/settings/data-management" to Panel.DataImport,
            "/settings/security" to Panel.SecurityMethods)
        for((path,first) in groups){
            open(path)
            tab(first).assertIsSelected()
            for(link in sectionLinks(first).drop(1)+sectionLinks(first).take(1)){
                tab(link.target).performScrollTo().assertIsNotSelected().performClick()
                ui.waitForIdle()
                tab(link.target).assertIsSelected()
                assertEquals(link.target,model.state.value.panel)
                assertSame(book,model.state.value.ledger)
            }
        }
        for((path,parent) in listOf("/planned/recurring-payments/"+book.bills.first().id to Panel.Bills,
                "/planned/trackers/"+book.catalog.trackers.first().id to Panel.Trackers)){
            open(path)
            tab(parent).assertDoesNotExist()
            ui.onNodeWithTag("close").performClick()
            tab(parent).assertIsSelected()
            assertEquals(parent,model.state.value.panel)
        }
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun largeSectionChoicesRemainReadableWithConnectionWarning(){
        start()
        val activity=ui.activity
        val model=activity.model
        ui.runOnIdle{
            model.update{copy(panel=Panel.AiFeatures,english=false)}
            activity.setContent{CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)){LabApp(model)}}
        }
        ui.onNodeWithTag("section-model-warning").assertDoesNotExist()
        ui.runOnIdle{model.update{copy(aiConfiguration=aiConfiguration.add("Demo",id.lajur.mobile.AiProvider.OpenAi,"demo")!!)}}
        ui.onNodeWithTag("section-model-warning").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("section-AiModels").performScrollTo().performClick()
        ui.onNodeWithTag("section-AiModels").assertIsSelected()
        ui.runOnIdle{model.update{copy(panel=Panel.SecurityMethods)}}
        for(link in sectionLinks(Panel.SecurityMethods)){
            val node=ui.onNodeWithTag("section-"+link.target.name).performScrollTo().assertIsDisplayed()
            assertTrue(node.fetchSemanticsNode().boundsInRoot.height>=47f)
            node.performClick()
            node.assertIsSelected()
            checkSheetActions("section-"+link.target.name)
        }
    }

    @Test fun cloudDirectoryTransferReviewKeepsFiltersAndSkippedRowsUntilRescan() {
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        val source = book.activeManual().first()
        val target = book.activeManual().last()
        val out = Entry("out", book.asOf, source, book.defaultCategory, "A", -200, "cash", null)
        val incoming = out.copy(id = "in", account = target, signed = 200)
        val sample = book.copy(entries = listOf(out, incoming,
            out.copy(id = "next-out", signed = -300), incoming.copy(id = "next-in", signed = 300)),
            planned = emptyList(), catalog = book.catalog.copy(groups = emptyList(), trackers = emptyList()))
        ui.runOnIdle { model.update { copy(panel = Panel.Optimizations, english = false, ledger = sample) } }
        fun click(tag: String) = ui.onNodeWithTag(tag).performScrollTo().assertIsEnabled().performClick()
        fun ready(tag: String) = ui.waitUntil(20_000) {
            ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() && !model.state.value.saving
        }
        click("opt-transfers")
        click("transfer-scope")
        click("scan-true-" + source.id)
        click("scan-false-" + target.id)
        ui.onNodeWithTag("scan-since").performScrollTo().performTextReplacement(book.asOf.toString())
        click("transfer-scope")
        click("transfer-scan")
        ready("transfer-pair-1")
        click("scan-skip-0")
        click("transfer-pair-0")
        assertEquals(setOf("next-out", "next-in"), model.state.value.optimizeSelection)
        capture("transfer-confirm-id-390")
        click("close")
        assertSame(sample, model.state.value.ledger)
        assertTrue(model.state.value.optimizeSelection.isEmpty())
        ui.onNodeWithTag("scan-reset-skipped").assertExists()
        ui.onNodeWithTag("transfer-pair-1").assertDoesNotExist()
        click("transfer-scope")
        ui.onNodeWithTag("scan-since").assertTextContains(book.asOf.toString())
        ui.onNodeWithTag("scan-true-" + source.id).assertIsSelected()
        ui.onNodeWithTag("scan-false-" + target.id).assertIsSelected()
        click("transfer-scope")
        click("transfer-pair-0")
        click("transfer-confirm")
        ready("transfer-scan")
        val after = requireNotNull(model.state.value.ledger)
        assertEquals(sample.balances, after.balances)
        assertEquals(listOf(out, incoming), after.entries.filter { it.isCashFlow })
        assertEquals(setOf("next-out", "next-in"), after.entries.filter { it.isTransfer }.map { it.id }.toSet())
        assertSame(sample, model.state.value.undoLedger)
        ui.onNodeWithTag("transfer-pair-0").assertDoesNotExist()
        click("transfer-scan")
        ready("transfer-pair-0")
        ui.onNodeWithTag("scan-reset-skipped").assertDoesNotExist()
        click("transfer-pair-0")
        assertEquals(setOf("out", "in"), model.state.value.optimizeSelection)
        // A stale review must fail without posting or calling it a deletion.
        val stale = after.copy(entries = after.entries.map {
            if (it.id == "in") it.copy(note = "Edited after review") else it
        })
        ui.runOnIdle { model.update { copy(ledger = stale) } }
        click("transfer-confirm")
        ui.waitUntil(20_000) { ui.runOnIdle { model.state.value.optimizeError } }
        ui.onNodeWithText("Transfer gagal ditautkan.").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Gagal menghapus").assertDoesNotExist()
        assertSame(stale, model.state.value.ledger)
        click("close")
        assertNull(model.state.value.optimizeScan)
        ui.onNodeWithTag("transfer-pair-0").assertDoesNotExist()
    }

    @Test @Config(qualifiers="en-rUS-w320dp-h740dp-port-night-mdpi")
    fun cloudDirectoryTransferAtDoubleTypeKeepsReviewActionsReachable() {
        animationScale(0f)
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        val out = Entry("out", book.asOf, book.activeManual().first(), book.defaultCategory,
            "Outgoing", -123456789, "cash", null)
        val incoming = out.copy(id = "in", account = book.activeManual().last(), note = "Incoming", signed = -out.signed)
        val sample = book.copy(entries = listOf(out, incoming))
        ui.runOnIdle {
            model.update { copy(panel = Panel.TransferScan, ledger = sample, english = true) }
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) { LabApp(model) }
            }
        }
        ui.onNodeWithTag("transfer-scan").performScrollTo().performClick()
        ui.waitUntil(20_000) { ui.onAllNodesWithTag("transfer-pair-0").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("transfer-pair-0").performScrollTo().performClick()
        for (amount in listOf("−Rp123,456,789", "Rp123,456,789")) {
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            ui.onNodeWithText(amount).performScrollTo().assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertEquals("Split amount $amount", 1, layout.lineCount)
            assertFalse(layout.hasVisualOverflow)
        }
        capture("transfer-amount-en-320-large")
        val cancel = ui.onNodeWithTag("close").performScrollTo().assertIsDisplayed()
        val link = ui.onNodeWithTag("transfer-confirm").performScrollTo().assertIsDisplayed()
        val lower = link.fetchSemanticsNode().boundsInRoot
        val upper = cancel.fetchSemanticsNode().boundsInRoot
        assertTrue(upper.bottom <= lower.top && upper.height >= 48f && lower.height >= 48f)
        capture("transfer-actions-en-320-large")
        cancel.performClick()
        assertSame(sample, model.state.value.ledger)
        assertTrue(model.state.value.optimizeSelection.isEmpty())
    }

    @Test fun cloudDirectoryDeleteTransferKeepsBothLegsTogetherAndUndoRestoresBook() {
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        val transfer = book.entries.first { it.transfer != null }
        val legs = book.entries.filter { it.transfer == transfer.transfer }
        assertEquals(2, legs.size)
        ui.runOnIdle { model.update { copy(panel = Panel.Receipt, receipt = transfer, english = false) } }
        ui.onNodeWithTag("receipt-delete").performScrollTo().performClick()
        ui.onNodeWithTag("close").performClick()
        assertEquals(Panel.Receipt, model.state.value.panel)
        assertSame(book, model.state.value.ledger)
        ui.onNodeWithTag("receipt-delete").performScrollTo().performClick()
        ui.onNodeWithTag("confirm-delete").assertIsEnabled().performClick()
        ui.waitUntil(20_000) { ui.onAllNodesWithTag("undo").fetchSemanticsNodes().isNotEmpty() }
        val removed = requireNotNull(model.state.value.ledger)
        assertEquals(book.entries - legs.toSet(), removed.entries)
        assertEquals(book.deleted + DeletedBatch(legs, false), removed.deleted)
        ui.onNodeWithTag("undo").performScrollTo().performClick()
        assertSame(book, model.state.value.ledger)
        assertNull(model.state.value.undoLedger)
    }

    @Test fun cloudDirectoryPurgeOnlySelectedTransferAndKeepOtherTrash() {
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        val transfer = book.entries.first { it.isTransfer }
        val sample = book.trash(transfer.id).trash(book.entries.first { it.isCashFlow }.id)
        val pair = sample.deleted.single { it.entries.size == 2 }
        ui.runOnIdle { model.update { copy(panel = Panel.Trash, ledger = sample, english = false) } }
        ui.onNodeWithTag("trash-row-" + pair.key).performScrollTo().performClick()
        ui.onNodeWithTag("trash-purge").performScrollTo().performClick()
        ui.onNodeWithTag("close").performClick()
        assertSame(sample, model.state.value.ledger)
        assertEquals(Panel.TrashDetail, model.state.value.panel)
        ui.onNodeWithTag("trash-purge").performScrollTo().performClick()
        ui.onNodeWithTag("trash-confirm").assertIsEnabled().performClick()
        ui.waitUntil(20_000) { ui.runOnIdle { model.state.value.panel == Panel.Trash } }
        val after = requireNotNull(model.state.value.ledger)
        assertEquals(sample.deleted - pair, after.deleted)
        assertEquals(sample.balances, after.balances)
        assertEquals(sample.entries, after.entries)
        assertNull(model.state.value.undoLedger)
        ui.onNodeWithTag("trash-row-" + pair.key).assertDoesNotExist()
    }

    @Test fun cloudDirectoryConnectedBookLoadsRetriesAndReturnsWithoutWriting() {
        start()
        val model = ui.activity.model
        val local = model.state.value.ledger!!
        val gate = java.util.concurrent.CountDownLatch(1)
        val attempts = java.util.concurrent.atomic.AtomicInteger()
        val writes = java.util.concurrent.atomic.AtomicInteger()
        val account = """{"id":"a","name":"Tunai","type":"system","currencyCode":"IDR","accountCategory":"cash","status":"active","currentBalance":50000}"""
        val fake = BookTransport { method, path, _ ->
            if (method != "GET") {
                writes.incrementAndGet()
                throw BookRequestFailure(ServerProblem.Forbidden)
            }
            if (path != "/accounts") """{"response":[]}"""
            else when (attempts.incrementAndGet()) {
                1 -> {
                    check(gate.await(45, java.util.concurrent.TimeUnit.SECONDS))
                    throw BookRequestFailure(ServerProblem.Unavailable)
                }
                2 -> """{"response":[]}"""
                else -> """{"response":[$account]}"""
            }
        }
        try {
            ui.runOnIdle {
                model.update { copy(tab=Tab.Dashboard,english=false,dark=true) }
                model.connectDirectory(fake)
            }
            val session = requireNotNull(model.directorySession.value)
            ui.onNodeWithText("Memuat data…").assertIsDisplayed()
            ui.onNodeWithTag("cash-balance").assertDoesNotExist()
            capture("connected-loading-390")
            gate.countDown()
            // Let Compose and Android's main looper deliver the IO continuation.
            // Poll the rendered semantics just like IsolatedBookTest, then check state.
            ui.waitUntil(20_000) { ui.onAllNodesWithTag("cash-error").fetchSemanticsNodes().isNotEmpty() }
            ui.runOnIdle {
                assertEquals(ServerProblem.Unavailable, session.cash.error)
                assertFalse(session.cash.busy)
            }
            ui.onNodeWithTag("cash-error").assertIsDisplayed()
            ui.onNodeWithTag("cash-balance").assertDoesNotExist()
            capture("connected-error-390")
            ui.onNodeWithTag("cash-retry").assertIsEnabled().performClick()
            ui.waitUntil(20_000) { ui.onAllNodesWithTag("cash-refresh").fetchSemanticsNodes().isNotEmpty() }
            ui.runOnIdle {
                assertTrue(requireNotNull(session.cash.data).accounts.isEmpty())
                assertFalse(session.cash.busy)
            }
            ui.onNodeWithText("Belum ada rekening yang sesuai.").assertIsDisplayed()
            ui.onNodeWithTag("cash-error").assertDoesNotExist()
            capture("connected-empty-390")
            ui.onNodeWithTag("cash-refresh").performScrollTo().performClick()
            ui.waitUntil(20_000) { ui.onAllNodesWithTag("cash-balance").fetchSemanticsNodes().isNotEmpty() }
            ui.runOnIdle {
                assertEquals(1, requireNotNull(session.cash.data).accounts.size)
                assertFalse(session.cash.busy)
            }
            ui.onNodeWithTag("cash-balance").performScrollTo().assertIsDisplayed()
            ui.onNodeWithTag("Accounts").performClick().assertIsSelected()
            ui.onNodeWithTag("cash-account-a").performScrollTo().assertIsDisplayed()
            capture("connected-accounts-390")
            ui.onNodeWithTag("cash-account-a").performClick()
            ui.onNodeWithTag("cash-accounts").performScrollTo().performClick()
            ui.onNodeWithTag("cash-account-a").assertExists()
            assertEquals(0, writes.get())
            assertSame(local, model.state.value.ledger)
        } finally {
            gate.countDown()
            ui.runOnIdle { model.connectDirectory(null) }
        }
        ui.onNodeWithTag("cash-account-a").assertDoesNotExist()
        ui.onNodeWithTag("Accounts").assertIsSelected()
        assertSame(local, model.state.value.ledger)
    }

    @Test fun cloudDirectoryAnchorsKeepReceiptAndSleeveIndependent() {
        start()
        val model = ui.activity.model
        val ledger = model.state.value.ledger!!
        val entry = ledger.entries.first { it.refundable() && it.signed < 0 }
        for (corner in SheetCorners.entries) {
            ui.runOnIdle {
                model.update { copy(english=false, dark=true, panel=null, tab=Tab.Accounts,
                    walletMode=false, general=general.copy(sheetCorners=corner)) }
            }
            capture("sleeve-" + corner.name)
            ui.runOnIdle { model.update { copy(panel=Panel.Receipt, receipt=entry) } }
            capture("paper-" + corner.name)
            val sheet = bounds("sheet")
            assertEquals(bounds("backdrop").bottom, sheet.bottom, 1f)
            ui.onNodeWithTag("close").performClick()
            ui.onNodeWithTag("sheet").assertDoesNotExist()
            assertSame(ledger, model.state.value.ledger)
        }
    }

    @Test fun navigationPreviewSwitchesWithoutLeavingTheSheetOrChangingTheBook() {
        start()
        val model=ui.activity.model
        val ledger=model.state.value.ledger
        ui.runOnIdle { model.update { copy(panel=Panel.Appearance, english=false, dark=true) } }
        ui.onNodeWithTag("navigation-Clear").performScrollTo().assertIsSelected()
        for(choice in listOf(NavigationStyle.Water,NavigationStyle.Clear,NavigationStyle.Water)) {
            ui.onNodeWithTag("navigation-"+choice.name).performScrollTo().performClick().assertIsSelected()
            ui.onNodeWithTag("navigation-preview").performScrollTo().assertIsDisplayed()
            assertEquals(choice,model.state.value.shell().navigationStyle)
            assertEquals(Panel.Appearance,model.state.value.panel)
            assertSame(ledger,model.state.value.ledger)
        }
        capture("navigation-water-390")
        assertEquals(SheetCorners.Soft,model.state.value.general.sheetCorners)
        for (choice in listOf(SheetCorners.Classic,SheetCorners.Round,SheetCorners.Soft)) {
            ui.onNodeWithTag("corners-"+choice.name).performScrollTo().performClick().assertIsSelected()
            ui.onNodeWithTag("corners-preview").performScrollTo().assertIsDisplayed()
            assertEquals(choice,model.state.value.general.sheetCorners)
            assertSame(ledger,model.state.value.ledger)
            capture("sheet-corners-"+choice.name+"-390")
        }
        ui.onNodeWithTag("close").performClick()
        val rail=ui.onNodeWithTag("dock-tabs")
        rail.performTouchInput {
            down(Offset(width*.15f,center.y))
            moveTo(Offset(width*.85f,center.y))
            cancel()
        }
        ui.onNodeWithTag("Dashboard").assertIsSelected()
        ui.onNodeWithTag("workspace").performTouchInput { swipeUp() }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").assertIsDisplayed()
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertEquals(NavigationStyle.Water,model.state.value.shell().navigationStyle)
        assertSame(ledger,model.state.value.ledger)
    }

    @Test fun walletKeepsClosingAndSignedChangeForEmptyAndNegativeMonths() {
        start()
        val model=ui.activity.model
        val ledger=requireNotNull(model.state.value.ledger)
        val style=Style(true,false,tone=SurfaceTone.Ink)
        for ((opening,closing) in listOf(0L to 0L, 80_000L to -125_000L, 93_490_000L to 101_288_000L)) {
            val month=MonthView(ledger.months.first().month,opening,listOf(DayPoint(ledger.asOf,closing)),emptyList())
            ui.runOnIdle {
                ui.activity.setContent {
                    CompositionLocalProvider(LocalStyle provides style,LocalReducedMotion provides true) {
                        BalanceFolio(month,ledger,AccountSort.Auto,model)
                    }
                }
            }
            ui.onNodeWithTag("folio-trend",true).assertDoesNotExist()
            ui.onNodeWithTag("home-closing",true).assertTextEquals(style.money(closing))
            ui.onNodeWithTag("balance").assertTextContains(style.money(opening))
                .assertTextContains(style.money(closing-opening,true))
        }
    }

    @Test fun surfacePickerUpdatesJournalAndPreservesAccentAndBook() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english=false,dark=true,tab=Tab.Journal,panel=Panel.Directory) } }
        ui.onNodeWithTag("menu-search").performTextReplacement("warna kartu")
        ui.onNodeWithTag("feature-Appearance").assertIsDisplayed().performClick()
        ui.onNodeWithTag("surface-Ink").assertIsSelected()
        capture("surface-picker-dark")
        for(tone in SurfaceTone.entries) {
            ui.onNodeWithTag("surface-"+tone.name).performScrollTo().performClick().assertIsSelected()
            val hex="#"+(tone.colors(true).card.toArgb() and 0xffffff).toString(16).uppercase()
            ui.onNodeWithTag("surface-hex").assertTextEquals(hex)
            ui.onNodeWithTag("close").performClick()
            ui.waitForIdle()
            if(model.state.value.panel==Panel.Directory) {
                ui.onNodeWithTag("menu-search").assertTextContains("warna kartu")
                ui.onNodeWithTag("menu-search-clear").performClick()
                ui.onNodeWithTag("close").performClick()
            }
            ui.onNodeWithTag("journal-filters").assertIsDisplayed()
            capture("surface-journal-"+tone.name)
            assertEquals(tone,model.state.value.shell().surfaceTone)
            assertEquals(InterfaceAccent.Blue,model.state.value.general.accent)
            assertSame(book,model.state.value.ledger)
            ui.runOnIdle { model.update { copy(panel=Panel.Appearance) } }
        }
        ui.onNodeWithTag("surface-Slate").performScrollTo().performClick()
        ui.onNodeWithTag("theme-light").performScrollTo().performClick()
        ui.onNodeWithTag("surface-Slate").assertIsSelected()
        ui.onNodeWithTag("surface-hex").assertTextEquals("#F6FAFF")
        capture("surface-picker-light")
    }

    @Test @Config(qualifiers = "in-rID-w320dp-h740dp-port-night-mdpi")
    fun surfacePickerWorksWithLargeTypeAndReducedMotion() {
        start()
        val model=ui.activity.model
        ui.runOnIdle {
            model.update { copy(english=true,dark=true,panel=Panel.Appearance,general=general.copy(lightweight=true)) }
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
            }
        }
        for(tone in SurfaceTone.entries)
            ui.onNodeWithTag("surface-"+tone.name).performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
        capture("surface-picker-large")
        ui.onNodeWithTag("navigation-Water").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("navigation-hint").performScrollTo().assertTextContains("Solid",substring=true)
        ui.onNodeWithTag("navigation-Clear").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("navigation-preview").performScrollTo().assertIsDisplayed()
        capture("navigation-clear-large-320")
        assertTrue(model.state.value.general.lightweight)
    }

    @Test fun languageThemeAccentAndSwipePreferencesChangeTheLiveWorkspace(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(panel=Panel.Language)}}
        ui.onNodeWithTag("language-en").assertIsSelected()
        ui.onNodeWithTag("display-example").assertTextEquals("Rp1,250,000")
        ui.onNodeWithTag("language-id").performClick().assertIsSelected()
        ui.onNodeWithTag("display-example").assertTextEquals("Rp1.250.000")
        ui.onNodeWithTag("language-system").performClick().assertIsSelected()
        ui.onNodeWithTag("display-example").assertTextEquals("Rp1,250,000")
        ui.runOnIdle{model.update{copy(panel=Panel.Appearance)}}
        for(tag in listOf("light","dark","system"))ui.onNodeWithTag("theme-"+tag).performScrollTo().performClick().assertIsSelected()
        for(accent in InterfaceAccent.entries){
            ui.onNodeWithTag("accent-"+accent.name).performScrollTo().performClick().assertIsSelected()
            assertEquals(accent,model.state.value.shell().accent)
        }
        ui.onNodeWithTag("appearance-swipe").performScrollTo().assertIsOn().performClick().assertIsOff()
        ui.runOnIdle{model.update{copy(panel=null,tab=Tab.Dashboard)}}
        ui.onNodeWithTag("workspace-swipe").performTouchInput{swipe(Offset(width*.62f,2f),Offset(width*.14f,2f),320L)}
        ui.waitForIdle()
        assertEquals(Tab.Dashboard,model.state.value.tab)
        ui.onNodeWithTag(Tab.Accounts.name).performClick().assertIsSelected()
        ui.runOnIdle{model.update{copy(panel=Panel.Appearance)}}
        ui.onNodeWithTag("appearance-swipe").performScrollTo().performClick().assertIsOn()
        ui.runOnIdle{model.update{copy(panel=null)}}
        ui.onNodeWithTag("workspace-swipe").performTouchInput{swipe(Offset(width*.62f,2f),Offset(width*.14f,2f),320L)}
        ui.waitForIdle()
        assertEquals(Tab.entries[Tab.Accounts.ordinal+1],model.state.value.tab)
        assertSame(book,model.state.value.ledger)
    }

    // Worker results are posted back to the host main looper. Synchronize it
    // on every poll, including when a captured model already exists.
    private fun awaitReviewCompletion(model: LabModel) {
        ui.waitUntil(20_000) { ui.runOnIdle { !model.state.value.saving } }
    }

    @Test fun optimizationPickerReviewsDifferencesAndOnlyUpdatesSelectedRows() {
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val table=parseCsv("date,amount,note\n2026-12-01,-8765,Kopi pagi\n2026-12-02,-7321,Kopi siang")
        val map=defaultCsvMap(table,book,GeneralPrefs(book.manualAccounts().first().id))
        val loaded=book.importCsv(table,map,setOf(1,2),"picker").first
        val rule=AutoRule("demo","Minuman",conditions=listOf(AutoCondition(text="Kopi")),
            actions=listOf(AutoAction(AutoActionKind.Note,note="Kedai")))
        val base=loaded.saveRule(rule)
        ui.runOnIdle{ model.update{copy(ledger=base,panel=null,english=false).openInternalPath("/transactions/optimizations")} }
        ui.onNodeWithTag("opt-help").performScrollTo().performClick()
        ui.onNodeWithTag("opt-auto").performScrollTo().performClick()
        ui.onNodeWithTag("opt-rule-search").performTextInput("Air")
        ui.onNodeWithTag("opt-rule-demo").assertDoesNotExist()
        ui.onNodeWithTag("opt-rule-search").performTextReplacement("minu")
        val button=ui.onNodeWithTag("opt-rule-demo").performScrollTo().assertIsDisplayed().assertIsEnabled()
        ui.waitForIdle()
        button.performClick()
        ui.runOnIdle {
            assertEquals(Panel.AutomationHistory,model.state.value.panel)
            assertEquals("demo",model.state.value.autoId)
        }
        awaitReviewCompletion(model)
        assertFalse(model.state.value.autoError)
        assertNotNull(model.state.value.autoPreview)
        assertSame(base,model.state.value.ledger)
        assertEquals(2,model.state.value.autoSelected.size)
        val id=model.state.value.autoPreview!!.matches.first().id
        ui.onNodeWithTag("history-clear").performScrollTo().performClick()
        ui.onNodeWithTag("auto-history-apply").assertIsNotEnabled()
        ui.onNodeWithTag("auto-history-row-"+id).assertTextContains("Catatan baru · Kedai",substring=true).performClick()
        assertEquals(setOf(id),model.state.value.autoSelected)
        assertTrue(model.state.value.historyStillCurrent())
        ui.onNodeWithTag("auto-history-apply").assertIsDisplayed().assertIsEnabled().performClick()
        awaitReviewCompletion(model)
        assertFalse(model.state.value.autoError)
        assertEquals(1 to 0,model.state.value.autoResult)
        assertEquals(Panel.Automations,model.state.value.panel)
        val next=model.state.value.ledger!!
        assertEquals("Kedai",next.entries.single{it.id==id}.note)
        assertEquals(base.entries.filterNot{it.id==id},next.entries.filterNot{it.id==id})
        assertEquals(base.balances,next.balances)
        ui.onNodeWithTag("auto-undo").performScrollTo().performClick()
        assertSame(base,model.state.value.ledger)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("opt-auto").assertExists()
    }

    @Test fun baseCurrencyDisplaysUsageAndExplainsTheIdrLockInBothLanguages(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{openInternalPath("/settings/currencies")}}
        for(en in listOf(true,false)){
            ui.runOnIdle{model.update{copy(english=en)}}
            ui.onNodeWithTag("currency-example").performScrollTo().assertTextContains(
                if(en)"Rp1,250,000" else "Rp1.250.000",substring=true)
            ui.onNodeWithTag("currency-add").performScrollTo().assertIsNotEnabled()
            val usage=ui.onNodeWithTag("currency-usage").performScrollTo()
            usage.assertTextContains(book.accounts.size.toString(),substring=true).performClick()
            val tag="currency-account-"+book.accounts.first().id
            ui.onNodeWithTag(tag).assertExists()
            usage.performScrollTo().performClick()
            ui.onNodeWithTag(tag).assertDoesNotExist()
            ui.onNodeWithTag("currency-help").performScrollTo().performClick()
            ui.onNodeWithTag("currency-explanation").performScrollTo().assertIsDisplayed()
            ui.onNodeWithTag("currency-help").performScrollTo().performClick()
            assertSame(book,model.state.value.ledger)
        }
    }

    @Test fun comparePortfolioPeriodsAndOpenFinancialIndependenceFromCalculator(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val p=Portfolio("demo","Deposits",events=listOf(PortfolioEvent("fund",PortfolioEventKind.Deposit,book.asOf,9000)))
        val funded=book.savePortfolio(p)
        ui.runOnIdle{model.update{copy(ledger=funded,panel=null).openInternalPath("/analytics/investment-contributions")}}
        ui.onNodeWithTag("capital-span-3").performScrollTo().performClick()
        ui.onNodeWithTag("capital-quarterly").performScrollTo().performClick()
        val period=funded.capitalReport(emptySet(),3,true).periods.last()
        ui.onNodeWithTag("capital-"+period.from).performScrollTo().performClick()
        ui.onNodeWithTag("capital-source-demo").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("capital-monthly").performScrollTo().performClick()
        ui.runOnIdle{model.update{copy(panel=null).openInternalPath("/analytics/investment-calculator")}}
        ui.onNodeWithTag("calculator-fire").performScrollTo().performClick()
        ui.onNodeWithTag("fire-configure").performScrollTo().assertIsDisplayed()
        assertSame(funded,model.state.value.ledger)
        assertEquals(book.balances,funded.balances)
    }

    @Test fun journalGroupIsReviewedBeforeCommitAndCanBeUndone() = reviewJournalGroup(false)
    @Test fun accessibleGroupConfirmationPreservesBalancesAndUndo() = reviewJournalGroup(true)
    private fun reviewJournalGroup(accessibility:Boolean){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(tab=Tab.Journal,english=false)}}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().performClick()}
        for(tag in listOf("journal-select","batch-row-0","batch-row-1"))tap(tag)
        ui.onNodeWithTag("batch-next").assertIsDisplayed().performClick()
        tap("batch-more")
        tap("batch-CreateGroup")
        ui.onNodeWithTag("batch-group-name").performScrollTo().performTextInput("Perjalanan")
        tap("batch-group-review")
        assertSame(book,model.state.value.ledger)
        ui.onNodeWithText("Perjalanan").assertExists()
        val confirm=ui.onNodeWithTag("batch-confirm").assertIsDisplayed().assertIsEnabled()
        if(accessibility)confirm.performSemanticsAction(SemanticsActions.OnClick) else confirm.performClick()
        awaitReviewCompletion(model)
        assertFalse(model.state.value.saveFailed)
        assertTrue(model.state.value.saved)
        assertNull(model.state.value.panel)
        val changed=model.state.value.ledger!!
        assertEquals(2,changed.catalog.groups.last().transactionIds.size)
        assertEquals("Perjalanan",changed.catalog.groups.last().name)
        assertEquals(book.entries,changed.entries)
        assertEquals(book.balances,changed.balances)
        tap("undo")
        ui.waitForIdle()
        assertEquals(book.catalog.groups,model.state.value.ledger!!.catalog.groups)
    }

    @Test fun budgetPaceOpensOnBothPlanAndLineWithoutPostingPlans(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val line=book.catalog.budget!!.lines.first()
        ui.runOnIdle{model.update{copy(english=false).openInternalPath("/budget")}}
        fun show(){
            ui.onNodeWithTag("budget-pace").performScrollTo().performClick()
            ui.onNodeWithTag("budget-outlook").performScrollTo().assertIsDisplayed()
            assertSame(book,model.state.value.ledger)
        }
        show()
        capture("budget-outlook-id-390",dialog=true)
        ui.onNodeWithTag("budget-pace").performScrollTo().performClick()
        ui.onNodeWithTag("budget-"+line.id).performScrollTo().performClick()
        show()
        assertEquals(Panel.BudgetLineDetail,model.state.value.panel)
    }

    @Test fun paydayPreferenceOpensAnInclusiveJournalAndIsAvailableFromDateFilters(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(panel=Panel.General)}}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().performClick()}
        tap("payday-choice")
        tap("payday-28")
        ui.onNodeWithTag("payday-28").assertIsSelected()
        tap("payday-journal")
        ui.waitForIdle()
        assertEquals(Tab.Journal,model.state.value.tab)
        val range=model.state.value.filters
        assertEquals(GeneralPrefs(payday=28).cycle(book.asOf).start,range.from)
        assertEquals(book.asOf,range.until)
        ui.runOnIdle{model.update{copy(panel=Panel.Filters,filters=JournalFilter())}}
        tap("filter-dates")
        tap("filter-payday")
        ui.onNodeWithTag("filter-apply").performClick()
        ui.waitForIdle()
        assertEquals(range,model.state.value.filters)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun manualAccountCanUpdateCreditDetailsAndInspectBothConventions(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val account=book.manualAccounts().first()
        ui.runOnIdle{model.update{copy(panel=Panel.AccountEdit,selectedAccountId=account.id)}}
        ui.onNodeWithTag("account-kind").performScrollTo().performClick()
        ui.onNodeWithTag("account-kind-credit-card").performScrollTo().performClick()
        ui.onNodeWithTag("account-credit-limit").performScrollTo().performTextReplacement("1000000")
        ui.onNodeWithTag("account-save").assertIsDisplayed().assertIsEnabled().performClick()
        awaitReviewCompletion(model)
        assertFalse(model.state.value.saveFailed)
        assertEquals(Panel.AccountDetail,model.state.value.panel)
        val updated=model.state.value.ledger!!
        assertEquals("credit-card",updated.catalog.accounts.getValue(account.id).kind)
        assertEquals(1000000L,updated.catalog.accounts.getValue(account.id).creditLimit)
        ui.onNodeWithTag("credit-usage").performScrollTo().performClick()
        capture("cp39-credit")
        ui.onNodeWithTag("credit-basis-"+account.id).performScrollTo().assertIsOff().performClick().assertIsOn()
        capture("cp39-available")
        ui.onNodeWithTag("credit-used-"+account.id).performScrollTo().assertIsDisplayed()
        assertSame(updated,model.state.value.ledger)
        assertEquals(book.balances.mapKeys{it.key.id},updated.balances.mapKeys{it.key.id})
    }

    private fun sectionNode(panel:Panel) = ui.onNodeWithTag(
        if(panel==Panel.PayeeSettings)"payee-settings" else "section-"+panel.name)

    private fun androidBack(){
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    @Test fun sectionHistorySurvivesActivityRecreationAndAndroidBackVisitsPriorTabs(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        for(path in listOf("/planned","/settings/payees","/settings/data-management","/settings/security","/settings/ai")){
            ui.runOnIdle { model.update {
                val opened=copy(panel=null).openInternalPath(path)
                opened.copy(directoryReturn=opened.panel)
            } }
            val targets=sectionLinks(model.state.value.panel).map{it.target}
            assertTrue(targets.size>=2)
            ui.onNodeWithTag("section-tabs").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))
            for(target in targets){
                val node=sectionNode(target).performScrollTo().assertIsDisplayed()
                node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role,androidx.compose.ui.semantics.Role.Tab))
                node.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))
                node.performClick()
                ui.waitForIdle()
                sectionNode(target).assertIsSelected()
                assertEquals(target,model.state.value.panel)
            }
            val original=ui.activity
            ui.activityRule.scenario.recreate()
            ui.waitForIdle()
            assertNotSame(original,ui.activity)
            assertSame(model,ui.activity.model)
            sectionNode(targets.last()).assertIsSelected()
            for(previous in targets.dropLast(1).asReversed()){
                androidBack()
                sectionNode(previous).assertIsSelected()
                assertSame(book,model.state.value.ledger)
            }
            androidBack()
            assertEquals(Panel.Directory,model.state.value.panel)
            assertTrue(model.state.value.sectionTrail.isEmpty())
            ui.onNodeWithTag("menu-search").assertExists()
        }
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @Test fun keyboardTabsWrapRestoreFocusAndShareBackHistory(){
        start()
        val activity=ui.activity
        val model=activity.model
        val keyboard=object:InputModeManager {
            override val inputMode=InputMode.Keyboard
            override fun requestInputMode(inputMode:InputMode)=inputMode==InputMode.Keyboard
        }
        ui.runOnIdle {
            model.update { copy(panel=Panel.SecurityMethods,directoryReturn=Panel.SecurityMethods) }
            activity.setContent {
                CompositionLocalProvider(LocalInputModeManager provides keyboard) { LabApp(model) }
            }
        }
        val first=Panel.SecurityMethods
        val last=Panel.SecurityDanger
        sectionNode(first).performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus)
        fun move(from:Panel,key:androidx.compose.ui.input.key.Key,to:Panel){
            sectionNode(from).assertIsFocused().performKeyInput { pressKey(key) }
            ui.waitForIdle()
            sectionNode(to).assertIsSelected().assertIsFocused()
        }
        move(first,androidx.compose.ui.input.key.Key.DirectionLeft,last)
        move(last,androidx.compose.ui.input.key.Key.DirectionRight,first)
        move(first,androidx.compose.ui.input.key.Key.MoveEnd,last)
        move(last,androidx.compose.ui.input.key.Key.MoveHome,first)
        val trail = model.state.value.sectionTrail
        assertEquals(listOf(first,last,first,last),trail)
        trail.asReversed().forEachIndexed { index, expected ->
            if(index%2==0) ui.onNodeWithTag("close").assertIsDisplayed().performClick() else androidBack()
            ui.waitForIdle()
            assertEquals(expected,model.state.value.panel)
            sectionNode(expected).assertIsSelected()
        }
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertEquals(Panel.Directory,model.state.value.panel)
        assertTrue(model.state.value.sectionTrail.isEmpty())
    }

    @Test fun bothPlannedDetailsReturnToTheirListBeforeTraversingTabHistory(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        for(first in listOf(Panel.Bills,Panel.Trackers)){
            val other=if(first==Panel.Bills) Panel.Trackers else Panel.Bills
            ui.runOnIdle { model.update { copy(panel=first,directoryReturn=first) } }
            sectionNode(other).performScrollTo().performClick()
            ui.runOnIdle { model.update {
                if(other==Panel.Bills)copy(panel=Panel.BillDetail,selectedBillId=book.bills.first().id)
                else copy(panel=Panel.TrackerDetail,selectedEntityId=book.catalog.trackers.first().id)
            } }
            ui.activityRule.scenario.recreate()
            ui.waitForIdle()
            androidBack()
            sectionNode(other).assertIsSelected()
            androidBack()
            sectionNode(first).assertIsSelected()
            androidBack()
            assertEquals(Panel.Directory,model.state.value.panel)
            assertSame(book,model.state.value.ledger)
        }
    }

    @Test fun authLanguageStaysLocalAndSystemBackReturnsWithoutGrantingAccess(){
        start()
        val model=ui.activity.model
        val before=model.state.value
        ui.runOnIdle { model.update { copy(panel=Panel.RouteCheck).openInternalPath("/auth") } }
        ui.onNodeWithTag("identity-language").performScrollTo().performClick()
        ui.onNodeWithTag("identity-title").assertTextEquals("Masuk")
        ui.onNodeWithTag("identity-sign-up").performScrollTo().performClick()
        ui.onNodeWithTag("identity-title").assertTextEquals("Buat akun")
        ui.onNodeWithTag("identity-fill").performScrollTo().performClick()
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        ui.onNodeWithTag("identity-title").assertTextEquals("Buat akun")
        ui.onNodeWithText("new@example.invalid").assertDoesNotExist()
        ui.onNodeWithTag("balance").assertDoesNotExist()
        androidBack()
        ui.onNodeWithTag("identity-title").assertTextEquals("Masuk")
        androidBack()
        assertEquals(Panel.RouteCheck,model.state.value.panel)
        assertEquals(before.english,model.state.value.english)
        assertNull(model.state.value.identityEnglish)
        assertSame(before.ledger,model.state.value.ledger)
        ui.runOnIdle { model.update { openInternalPath("/app") } }
        ui.onNodeWithTag("balance").assertIsDisplayed()
        assertNull(model.state.value.identityLab)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun unknownPageRecoveryIsPrivateAndOnlyOffersRealExits(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle { model.update { copy(english=false).openInternalPath("/unknown") } }
        ui.onNodeWithTag("route-notfound-back").assertDoesNotExist()
        ui.onNodeWithTag("route-notfound-list").assertDoesNotExist()
        ui.onNodeWithTag("route-notfound-home").performScrollTo().performClick()
        ui.runOnIdle { model.update { copy(panel=Panel.Directory).openInternalPath("/loans/noSuchLoan") } }
        ui.onNodeWithTag("route-notfound-hint").assertTextEquals("/loans/:id")
        ui.onNodeWithText("noSuchLoan",substring=true).assertDoesNotExist()
        ui.onNodeWithTag("route-notfound-list").performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(Panel.Loans,model.state.value.panel)
        assertNull(model.state.value.missingRoute)
        ui.runOnIdle { model.update { copy(panel=Panel.Directory).openInternalPath("/unknown?private=test") } }
        ui.onNodeWithTag("route-notfound-hint").assertDoesNotExist()
        ui.onNodeWithText("private=test",substring=true).assertDoesNotExist()
        androidBack()
        assertEquals(Panel.Directory,model.state.value.panel)
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w1000dp-h720dp-land-night-mdpi")
    fun expandedReportsSelectEveryPageAndKeepIndependentRail(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(english=false).openInternalPath("/analytics")}}
        ui.waitForIdle()
        assertEquals(Panel.Report,model.state.value.panel)
        assertEquals(ReportKind.Trends,model.state.value.report)
        fun choose(tag:String)=ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        val initial=bounds("section-rail")
        assertTrue(initial.right<=bounds("section-content").left)
        for(kind in originalReports+ReportKind.Spending){
            val tag="rail-report-"+kind.name
            choose(tag)
            ui.waitForIdle()
            ui.onNodeWithTag(tag).assertIsSelected()
            assertEquals(kind,model.state.value.report)
            assertSame(book,model.state.value.ledger)
            ui.onNodeWithTag("section-content").assertIsDisplayed()
            checkSheetActions(tag)
        }
        choose("rail-help")
        ui.onNodeWithTag("rail-guide").performScrollTo().assertIsDisplayed()
        choose("rail-toggle")
        ui.waitForIdle()
        assertTrue(bounds("section-rail").width<initial.width)
        choose("rail-report-CashFlow")
        ui.onNodeWithTag("rail-report-CashFlow").assertIsSelected()
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        ui.onNodeWithTag("rail-report-CashFlow").assertIsSelected()
        assertTrue(model.state.value.reportRailCollapsed)
        assertFalse(model.state.value.settingsRailCollapsed)
        choose("rail-home")
        ui.waitForIdle()
        assertEquals(Tab.Dashboard,model.state.value.tab)
        assertNull(model.state.value.panel)
    }

    @Test @Config(sdk=[36],qualifiers="en-rUS-w960dp-h680dp-land-night-mdpi")
    fun expandedSettingsShowEveryAllowedDestinationAndRespectTabGroups(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle { model.update{openInternalPath("/settings")} }
        ui.waitForIdle()
        ui.onNodeWithTag("setting-appearance").assertIsSelected()
        ui.onNodeWithTag("setting-admin").assertDoesNotExist()
        ui.onNodeWithTag("setting-plan-billing").assertDoesNotExist()
        for(link in settingsLinks()){
            val node=ui.onNodeWithTag("setting-"+link.suffix)
            node.performScrollTo().assertIsDisplayed().performClick()
            ui.waitForIdle()
            node.assertIsSelected()
            assertEquals(link.page,model.state.value.panel)
            assertSame(book,model.state.value.ledger)
            assertTrue(bounds("section-rail").right<=bounds("section-content").left)
            val tabs=sectionLinks(link.page)
            if(tabs.isNotEmpty()){
                sectionNode(tabs.last().target).performScrollTo().performClick()
                node.assertIsSelected()
                sectionNode(tabs.last().target).assertIsSelected()
            }
        }
        ui.onNodeWithTag("rail-toggle").performScrollTo().performClick()
        ui.waitForIdle()
        assertTrue(model.state.value.settingsRailCollapsed)
        assertFalse(model.state.value.reportRailCollapsed)
        ui.onNodeWithTag("setting-language").performScrollTo().performClick()
        ui.onNodeWithTag("language-id").performScrollTo().performClick()
        ui.onNodeWithTag("setting-language").assertIsSelected()
        assertEquals(false,model.state.value.english)
        ui.onNodeWithTag("rail-home").performScrollTo().performClick()
        ui.waitForIdle()
        assertNull(model.state.value.panel)
        assertFalse(model.state.value.settingsIndex)
    }

    @Test fun compactSettingsAreReachableFromSearchAndBackReturnsToTheIndex(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-search").performTextReplacement("all settings")
        ui.onNodeWithTag("settings-index-open").assertIsDisplayed().performClick()
        ui.onNodeWithTag("settings-index").assertIsDisplayed()
        ui.onNodeWithTag("section-rail").assertDoesNotExist()
        ui.onNodeWithTag("setting-currencies").performScrollTo().performClick()
        ui.onNodeWithTag("currency-add").performScrollTo().assertIsNotEnabled()
        androidBack()
        ui.onNodeWithTag("settings-index").assertIsDisplayed()
        ui.onNodeWithTag("setting-security").performScrollTo().performClick()
        sectionNode(Panel.SecuritySessions).performScrollTo().performClick()
        androidBack()
        sectionNode(Panel.SecurityMethods).assertIsSelected()
        androidBack()
        ui.onNodeWithTag("settings-index").assertIsDisplayed()
        androidBack()
        assertSame(book,model.state.value.ledger)
        assertNull(model.state.value.panel)
        assertFalse(model.state.value.settingsIndex)
    }

    @Test fun idrUsageTracksARealLocalAccountChangeAndHelpIsDismissible(){
        start()
        val model=ui.activity.model
        val base=emptySession(java.time.LocalDateTime.of(2026,12,19,9,0))
        val book=requireNotNull(base.ledger)
        ui.runOnIdle { model.update{ base.openInternalPath("/settings/currencies") } }
        val usage=ui.onNodeWithTag("currency-usage")
        usage.performScrollTo().assertTextContains("1 rekening",substring=true).performClick()
        ui.onNodeWithTag("currency-account-"+book.accounts.first().id).assertExists()
        val next=book.changeAccount(AccountChange.Create("second","Rekening kedua","#32775f","RK",
            ManualAccountKind.Current,null,12345L,0L))
        ui.runOnIdle { model.update { copy(ledger=next) } }
        usage.performScrollTo().assertTextContains("2 rekening",substring=true).performClick()
        ui.onNodeWithTag("currency-account-second").assertExists()
        ui.onNodeWithTag("currency-add").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithTag("currency-help").performScrollTo().performClick()
        ui.onNodeWithTag("currency-explanation").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("currency-more").performScrollTo().performClick()
        ui.onNodeWithTag("currency-guide").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("currency-help").performScrollTo().performClick()
        ui.onNodeWithTag("currency-guide").assertDoesNotExist()
        ui.onNodeWithTag("currency-explanation").assertDoesNotExist()
        assertSame(next,model.state.value.ledger)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun guestUnknownPathCanExitOrRequestSignInWithoutOpeningABook(){
        val model=ui.activity.model
        ui.waitUntil(20_000){model.state.value.firstRun}
        fun missing(){
            ui.runOnIdle{model.update { copy(english=false).openInternalPath("/unexpected/privateName") }}
            ui.onNodeWithTag("identity-title").assertTextEquals("Halaman tidak ditemukan")
            ui.onNodeWithText("privateName",substring=true).assertDoesNotExist()
            ui.onNodeWithTag("balance").assertDoesNotExist()
        }
        missing()
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        ui.onNodeWithTag("identity-title").assertTextEquals("Halaman tidak ditemukan")
        androidBack()
        ui.onNodeWithTag("start-empty").performScrollTo().assertIsDisplayed()
        missing()
        ui.onNodeWithTag("identity-sign-in").performScrollTo().performClick()
        ui.onNodeWithTag("identity-title").assertTextEquals("Masuk")
        androidBack()
        assertTrue(model.state.value.firstRun)
        assertNull(model.state.value.ledger)
    }

    @Test fun billingReviewDropsHeldResultsOnRoleChangeExitAndRecreation(){
        start()
        val model=ui.activity.model
        val initial=model.state.value
        fun click(tag:String){
            ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
            ui.waitForIdle()
        }
        fun review(path:String){
            ui.runOnIdle{model.update{copy(panel=Panel.RouteCheck,tab=Tab.Journal)}}
            ui.onNodeWithTag("route-check-value").performTextReplacement(path)
            click("route-review")
            ui.onNodeWithTag("access-Guest").assertIsSelected()
            click("access-Billing")
            click("access-hold")
            assertEquals(Panel.RouteCheck,model.state.value.panel)
        }
        review("/settings/plan-billing")
        click("access-Member")
        ui.onNodeWithTag("access-apply").assertDoesNotExist()
        ui.onNodeWithTag("access-status").assertTextContains("discarded",substring=true)
        click("access-hold")
        click("access-apply")
        ui.onNodeWithTag("settings-index").assertIsDisplayed()
        assertEquals(Panel.Directory,model.state.value.panel)
        androidBack()
        review("/settings/plan-billing")
        click("access-apply")
        assertEquals(Panel.Billing,model.state.value.panel)
        androidBack()
        review("/account/privateRecord")
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        ui.onNodeWithTag("access-apply").assertDoesNotExist()
        ui.onNodeWithText("privateRecord",substring=true).assertDoesNotExist()
        ui.onNodeWithTag("route-check-open").assertIsNotEnabled()
        review("/app")
        click("access-cancel")
        ui.onNodeWithTag("route-check-open").assertIsNotEnabled()
        assertSame(initial.ledger,model.state.value.ledger)
        assertNull(model.state.value.identityLab)
    }

    @Test fun currencyRequirementInterceptsTheAppWithoutGrantingPersistentAccess(){
        start()
        val model=ui.activity.model
        val before=model.state.value
        ui.runOnIdle{model.update{copy(panel=Panel.RouteCheck,tab=Tab.Journal)}}
        ui.onNodeWithTag("route-check-value").performTextReplacement("/app")
        for(tag in listOf("route-review","access-Currency","access-hold","access-apply","identity-currency","identity-complete")){
            ui.onNodeWithTag(tag).performScrollTo().performClick()
            ui.waitForIdle()
        }
        assertEquals(Panel.RouteCheck,model.state.value.panel)
        assertEquals(Tab.Journal,model.state.value.tab)
        assertNull(model.state.value.identityLab)
        assertSame(before.ledger,model.state.value.ledger)
        assertEquals(before.committedBook(),model.state.value.committedBook())
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h680dp-port-night-mdpi")
    fun everyMissingRecordOffersItsRealParentOnSmallScreens(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val targets=mapOf(
            "/account/missingRow" to null,
            "/accounts/vehicles/missingRow" to Panel.Inventory,
            "/accounts/integrations/missingRow" to null,
            "/loans/missingRow" to Panel.Loans,
            "/portfolios/missingRow" to Panel.Investments,
            "/portfolios/missingRow/import-transactions" to Panel.Investments,
            "/venture/deals/missingRow" to Panel.Venture,
            "/budget/missingRow" to Panel.Budget,
            "/planned/recurring-payments/missingRow" to Panel.Bills,
            "/planned/subscriptions/missingRow" to Panel.Bills,
            "/planned/trackers/missingRow" to Panel.Trackers,
            "/goals/missingRow" to Panel.Goals,
            "/transactions/automations/missingRow" to Panel.Automations,
            "/settings/payees/missingRow" to Panel.PayeeDirectory)
        for((path,target) in targets){
            ui.runOnIdle{model.update{copy(panel=Panel.RouteCheck,english=false).openInternalPath(path)}}
            ui.onNodeWithTag("route-notfound-hint").performScrollTo().assertIsDisplayed()
            ui.onNodeWithText("missingRow",substring=true).assertDoesNotExist()
            ui.onNodeWithTag("route-notfound-list").performScrollTo().assertIsDisplayed().performClick()
            ui.waitForIdle()
            val after=model.state.value
            assertEquals(path,target,after.panel)
            if(target==null){
                assertEquals(Tab.Accounts,after.tab)
                ui.onNodeWithTag("portfolio-summary").assertExists()
            }else ui.onNodeWithTag("close").assertIsDisplayed()
            assertNull(after.missingRoute)
            assertSame(book,after.ledger)
            assertNull(after.draft)
            assertNull(after.importRequest)
        }
    }

    @Test @Config(sdk=[36],qualifiers="en-rUS-w960dp-h680dp-land-night-mdpi")
    fun largestTypeKeepsEveryReportOnASinglePaneAndReturnsToAnalysis(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{
            ui.activity.setContent{
                CompositionLocalProvider(LocalDensity provides Density(1f,2f)){ LabApp(model) }
            }
        }
        val paths=listOf("trends-comparison","cash-flow","net-worth-history","pivot-report",
            "net-worth-drivers","investment-contributions","investment-calculator","fire")
        for((path,kind) in paths.zip(originalReports)){
            ui.runOnIdle{model.update{copy(tab=Tab.Journal).openInternalPath("/analytics/"+path)}}
            ui.onNodeWithTag("close").assertIsDisplayed()
            ui.onNodeWithTag("section-rail").assertDoesNotExist()
            assertEquals(kind,model.state.value.report)
            androidBack()
            assertEquals(Tab.Analysis,model.state.value.tab)
            assertNull(model.state.value.panel)
            ui.onNodeWithTag("workspace").assertIsDisplayed()
            assertSame(book,model.state.value.ledger)
        }
        ui.runOnIdle{model.update{openInternalPath("/settings")}}
        ui.onNodeWithTag("settings-index").assertIsDisplayed()
        ui.onNodeWithTag("section-rail").assertDoesNotExist()
        for(link in settingsLinks()){
            ui.onNodeWithTag("setting-"+link.suffix).performScrollTo().assertIsDisplayed()
        }
    }

    @Test fun settingsPreviewShowsOnlyTheChosenSampleRoleAndForgetsItOnExit(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        fun tap(tag:String){
            ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
            ui.waitForIdle()
        }
        for(profile in listOf(RouteProfile.Admin,RouteProfile.Billing)){
            ui.runOnIdle{model.update{copy(panel=Panel.RouteCheck)}}
            ui.onNodeWithTag("route-check-value").performTextReplacement("/settings")
            for(tag in listOf("route-review","access-"+profile.name,"access-hold","access-apply"))tap(tag)
            val admin=profile==RouteProfile.Admin
            ui.onNodeWithTag(if(admin)"setting-plan-billing" else "setting-admin").assertDoesNotExist()
            tap(if(admin)"setting-admin" else "setting-plan-billing")
            assertEquals(if(admin)Panel.Administration else Panel.Billing,model.state.value.panel)
            androidBack()
            tap("end-preview")
            ui.onNodeWithTag("setting-admin").assertDoesNotExist()
            ui.onNodeWithTag("setting-plan-billing").assertDoesNotExist()
            assertNull(model.state.value.settingsPreview)
            androidBack()
            assertSame(book,model.state.value.ledger)
        }
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @Test @Config(sdk=[36],qualifiers="en-rUS-w1000dp-h720dp-land-night-mdpi")
    fun verticalMenusMoveFocusBeforeActivationAndExposePositionEvenWhenCollapsed(){
        start()
        val activity=ui.activity
        val model=activity.model
        val original=model.state.value.ledger
        val keyboard=object:InputModeManager {
            override val inputMode=InputMode.Keyboard
            override fun requestInputMode(inputMode:InputMode)=inputMode==InputMode.Keyboard
        }
        ui.runOnIdle {
            model.update { openInternalPath("/analytics") }
            activity.setContent {
                CompositionLocalProvider(LocalInputModeManager provides keyboard) { LabApp(model) }
            }
        }
        fun move(from:String,key:androidx.compose.ui.input.key.Key,to:String){
            ui.onNodeWithTag(from).assertIsFocused().performKeyInput{pressKey(key)}
            ui.waitForIdle()
            ui.onNodeWithTag(to).assertIsFocused()
        }
        for(reports in listOf(true,false)){
            if(!reports)ui.runOnIdle{model.update{copy(panel=null,tab=Tab.Dashboard).openInternalPath("/settings")}}
            ui.waitForIdle()
            val tags=if(reports)(originalReports+ReportKind.Spending).map{"rail-report-"+it.name}
                else settingsLinks().map{"setting-"+it.suffix}
            val first=tags.first()
            val last=tags.last()
            val info=ui.onNodeWithTag("section-destinations").fetchSemanticsNode().config[SemanticsProperties.CollectionInfo]
            assertEquals(tags.size,info.rowCount)
            assertEquals(1,info.columnCount)
            ui.onNodeWithTag("rail-toggle").performScrollTo().performClick()
            ui.waitForIdle()
            for((row,tag) in tags.withIndex()){
                val props=ui.onNodeWithTag(tag).fetchSemanticsNode().config
                assertEquals(row,props[SemanticsProperties.CollectionItemInfo].rowIndex)
                assertTrue(props[SemanticsProperties.ContentDescription].any{it.isNotBlank()})
            }
            ui.onNodeWithTag(first).performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus)
            move(first,androidx.compose.ui.input.key.Key.DirectionUp,last)
            move(last,androidx.compose.ui.input.key.Key.DirectionDown,first)
            move(first,androidx.compose.ui.input.key.Key.MoveEnd,last)
            move(last,androidx.compose.ui.input.key.Key.MoveHome,first)
            move(first,androidx.compose.ui.input.key.Key.DirectionDown,tags[1])
            ui.onNodeWithTag(first).assertIsSelected()
            ui.onNodeWithTag(tags[1]).assertIsNotSelected().performKeyInput{pressKey(androidx.compose.ui.input.key.Key.Enter)}
            ui.waitForIdle()
            ui.onNodeWithTag(tags[1]).assertIsSelected()
            assertSame(original,model.state.value.ledger)
        }
    }

    @Test fun systemBackCancelsTheReviewBeforeClosingItsParent(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger
        ui.runOnIdle{model.update{copy(panel=Panel.RouteCheck)}}
        ui.onNodeWithTag("route-check-value").performTextReplacement("/account/privateName")
        for(tag in listOf("route-review","access-Admin","access-hold")){
            ui.onNodeWithTag(tag).performScrollTo().performClick()
            ui.waitForIdle()
        }
        androidBack()
        ui.onNodeWithTag("access-apply").assertDoesNotExist()
        ui.onNodeWithTag("route-check-open").assertIsNotEnabled()
        ui.onNodeWithText("privateName",substring=true).assertDoesNotExist()
        assertEquals(Panel.RouteCheck,model.state.value.panel)
        androidBack()
        assertEquals(Panel.Directory,model.state.value.panel)
        assertNull(model.state.value.settingsPreview)
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h680dp-port-night-mdpi")
    fun adjustableReportRangeAcrossSixScreensOpensMatchingJournalAndExport(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        val month=book.months.first()
        val span=ReportSpan(month.month.atDay(1),month.points.last().date)
        for(kind in listOf(ReportKind.Trends,ReportKind.Drivers,ReportKind.NetWorth,ReportKind.CashFlow,ReportKind.Spending,ReportKind.Pivot)){
            ui.runOnIdle{model.update{copy(panel=Panel.Report,report=kind,offset=0,english=false)}}
            tap("range-open")
            tap("range-run")
            ui.waitUntil(15000){ui.onAllNodesWithTag("range-net").fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithTag("range-net").assertTextEquals(Style(true,false).money(month.income-month.expense))
            tap("range-balance")
            tap("range-axes")
            tap("range-axis-Payee")
            ui.waitUntil(15000){ui.onAllNodesWithTag("range-row-0").fetchSemanticsNodes().isNotEmpty()}
            if(kind==ReportKind.Pivot){
                tap("range-export")
                ui.onNodeWithTag("export-save").assertIsEnabled()
                assertTrue(model.state.value.journalExport)
                androidBack()
            }else tap("range-journal")
            val expectedScope=if(kind==ReportKind.Spending)span.filter().copy(kind=Kind.Expense) else span.filter()
            assertEquals(expectedScope,model.state.value.filters)
            assertEquals(Tab.Journal,model.state.value.tab)
            assertSame(book,model.state.value.ledger)
        }
    }

    @Test fun reviewedLayoutDiscardsFirstThenCommitsWithoutMovingCash(){
        start()
        val model=ui.activity.model
        val initial=model.state.value.ledger!!
        val p=initial.catalog.budget!!
        val a=p.lines.first{it.movable(initial.budgetNet(it,p))>500}
        val b=p.lines.first{it!=a}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        ui.runOnIdle{model.update{copy(panel=Panel.Budget)}}
        for(commit in listOf(false,true)){
            tap("layout-open")
            ui.onNodeWithTag("layout-name").performScrollTo().performTextReplacement("Weekend")
            tap("layout-name-apply")
            tap("layout-line-"+a.id)
            tap("layout-target-"+b.id)
            ui.onNodeWithTag("layout-amount").performScrollTo().performTextReplacement("500")
            tap("layout-move")
            tap("layout-review")
            assertSame(initial,model.state.value.ledger)
            if(!commit){
                tap("layout-cancel")
                assertSame(initial,model.state.value.ledger)
            }else tap("layout-save")
        }
        ui.waitUntil(15000){ui.runOnIdle{!model.state.value.saving}}
        val next=model.state.value.ledger!!
        assertEquals(initial.balances,next.balances)
        assertEquals(initial.entries,next.entries)
        assertEquals(a.assigned-500,next.catalog.budget!!.lines.single{it.id==a.id}.assigned)
        assertEquals("Weekend",next.catalog.budget!!.groups.last().name)
    }

    @Test fun existingPaymentCanBeLinkedReopenedAndLinkedAgainWithoutASecondDebit(){
        start()
        val model=ui.activity.model
        val source=model.state.value.ledger!!
        val entry=source.entries.first{it.signed<0L && source.optimizationEligible(it)}
        val b=Bill("lab","Lunch",entry.date,-entry.signed,BillType.Bill,BillFrequency.Monthly,
            Kind.Expense,true,entry.date,null,entry.date.dayOfMonth,entry.account.id,entry.category.id)
        val book=source.copy(bills=listOf(b))
        ui.runOnIdle{model.update{copy(ledger=book,panel=Panel.BillDetail,selectedBillId=b.id)}}
        fun tap(tag:String){
            ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
            ui.waitUntil(15000){ui.runOnIdle{!model.state.value.saving}}
            ui.waitForIdle()
        }
        for(i in 1..2){
            tap("bill-match")
            tap("bill-candidate-0")
            tap("bill-match-confirm")
            val posted=model.state.value.ledger!!
            assertEquals(book.billMatches(b).first().id,posted.bills.single().periods.single().transactionId)
            assertEquals(book.entries,posted.entries)
            assertEquals(book.balances,posted.balances)
            if(i==1){
                tap("bill-reopen")
                tap("bill-reopen-confirm")
                assertEquals(b,model.state.value.ledger!!.bills.single())
            }
        }
    }

    @Test fun trackerCategoryEditorSupportsCreateRenameAndConfirmedRemoval(){
        start()
        val model=ui.activity.model
        val initial=model.state.value.ledger!!
        val t=initial.catalog.trackers.first()
        val c=initial.categories.first{!it.protected}
        ui.runOnIdle{model.update{copy(panel=Panel.TrackerDetail,selectedEntityId=t.id)}}
        fun tap(tag:String){
            ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
            ui.waitUntil(15000){ui.runOnIdle{!model.state.value.saving}}
            ui.waitForIdle()
        }
        tap("tracker-tab-1")
        tap("tracker-lines")
        tap("tracker-line-new")
        ui.onNodeWithTag("tracker-line-name").performScrollTo().performTextReplacement("Test")
        ui.onNodeWithTag("tracker-line-amount").performScrollTo().performTextReplacement("65000")
        ui.onNodeWithTag("tracker-line-save").assertIsNotEnabled()
        tap("tracker-line-category-"+c.id)
        tap("tracker-line-save")
        fun current()=model.state.value.ledger!!.catalog.trackers.first()
        assertEquals(65000L,current().lines.single().limit)
        tap("tracker-line-edit-0")
        ui.onNodeWithTag("tracker-line-name").performScrollTo().performTextReplacement("Meals")
        tap("tracker-line-save")
        assertEquals("Meals",current().lines.single().name)
        tap("tracker-line-drop-0")
        assertEquals(1,current().lines.size)
        tap("tracker-line-confirm")
        assertEquals(t,current())
        assertEquals(initial.entries,model.state.value.ledger!!.entries)
    }

    @Test fun aSavingsSimulationOnlyAppliesOnConfirmation(){
        start()
        val model=ui.activity.model
        val initial=model.state.value.ledger!!
        val goal=Goal("device","New",800000,initial.asOf.plusDays(90),"#326798",0,emptyList())
        val book=initial.copy(catalog=initial.catalog.copy(goals=listOf(goal)))
        ui.runOnIdle{model.update{copy(ledger=book,panel=Panel.Goals)}}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        tap("goals-funding")
        ui.onNodeWithTag("funding-amount").performScrollTo().performTextReplacement("350000")
        tap("funding-line-0")
        tap("goal-scenario")
        ui.onNodeWithTag("scenario-amount").performScrollTo().performTextReplacement("310000")
        tap("goal-adopt")
        assertSame(book,model.state.value.ledger)
        tap("goal-adopt-save")
        ui.waitUntil(15000){ui.runOnIdle{!model.state.value.saving}}
        val updated=model.state.value.ledger!!
        assertEquals(310000L,updated.catalog.goals.single().plannedMonthly)
        assertEquals(initial.balances,updated.balances)
        assertEquals(initial.entries,updated.entries)
    }

    @Test fun debtReviewCancellationAndSavedPlanAreSeparatedFromPayments(){
        start()
        val model=ui.activity.model
        val source=model.state.value.ledger!!
        val book=source.changeLoan(LoanChange.Save("loan-sim","Debt",LoanKind.Other,12000,12000,0.0,
            12,source.asOf,100,1000,31,"","",true))
        ui.runOnIdle{model.update{copy(ledger=book,panel=Panel.Loans,english=false)}}
        fun tap(tag:String){
            ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
            ui.waitUntil(15000){ui.runOnIdle{!model.state.value.saving}}
            ui.waitForIdle()
        }
        ui.onNodeWithText("Lainnya · 0%",useUnmergedTree=true).assertExists()
        ui.onNodeWithText("%%",substring=true,useUnmergedTree=true).assertDoesNotExist()
        tap("debt-summary")
        tap("debt-order")
        tap("debt-open-loan-sim")
        tap("debt-sim")
        ui.onNodeWithTag("debt-months").performScrollTo().performTextReplacement("6")
        tap("debt-suggest")
        tap("debt-review")
        tap("debt-cancel")
        assertSame(book,model.state.value.ledger)
        tap("debt-review")
        tap("debt-save")
        val final=model.state.value.ledger!!
        assertEquals(2000L,final.loan("loan-sim")!!.plannedPayment)
        assertEquals(book.entries,final.entries)
        assertEquals(book.balances,final.balances)
    }

    @Test fun manualReturnCutoffChangesTheResultWithoutUpdatingTheBook(){
        start()
        val model=ui.activity.model
        val source=model.state.value.ledger!!
        val date=source.asOf
        val p=Portfolio("growth","Growth",events=listOf(
            PortfolioEvent("opening",PortfolioEventKind.Deposit,date.minusYears(1),10000),
            PortfolioEvent("coupon",PortfolioEventKind.Dividend,date,2000)))
        val book=source.copy(catalog=source.catalog.copy(portfolios=listOf(p)))
        ui.runOnIdle{model.update{copy(ledger=book,panel=Panel.PortfolioDetail,portfolioId=p.id)}}
        ui.onNodeWithTag("returns-detail").performScrollTo().performClick()
        fun waitForResult(){
            ui.waitUntil(20000){ui.onAllNodesWithTag("returns-detail-result").fetchSemanticsNodes().size==1}
            ui.onNodeWithTag("returns-detail-result").performScrollTo().assertIsDisplayed()
        }
        waitForResult()
        val field=ui.onNodeWithTag("returns-detail-date")
        field.performScrollTo().performTextReplacement(date.plusDays(1).toString())
        ui.onNodeWithTag("returns-detail-result").assertDoesNotExist()
        field.performScrollTo().performTextReplacement(date.minusDays(1).toString())
        waitForResult()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun appendedBatchNotesPreviewAndUndoAcrossTwoPostedRows(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(tab=Tab.Journal)}}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().performClick()}
        for(tag in listOf("journal-select","batch-row-0","batch-row-1"))tap(tag)
        ui.onNodeWithTag("batch-next").assertIsDisplayed().performClick()
        tap("batch-AppendNote")
        ui.onNodeWithTag("batch-note").performScrollTo().performTextInput("Trip2026")
        tap("batch-note-review")
        assertSame(book,model.state.value.ledger)
        ui.onNodeWithTag("batch-confirm").assertIsDisplayed().performClick()
        ui.waitUntil(20000){ui.runOnIdle{model.state.value.saved}}
        assertEquals(2,model.state.value.ledger!!.entries.count{it.note.endsWith("Trip2026")})
        tap("undo")
        ui.waitForIdle()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun selectiveRestoreReviewDoesNotIncludeHiddenItems(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val plan=book.planned.first()
        val removed=book.trash(plan.id).trash(book.entries.first{it.isCashFlow}.id)
        ui.runOnIdle{model.update{copy(panel=Panel.Trash,ledger=removed)}}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()}
        tap("bin-start")
        tap("bin-filter")
        tap("bin-kind-Planned")
        tap("bin-all")
        tap("bin-purge")
        tap("bin-cancel")
        assertSame(removed,model.state.value.ledger)
        tap("bin-restore")
        tap("bin-confirm")
        ui.waitUntil(15000){ui.runOnIdle{!model.state.value.saving}}
        val restored=model.state.value.ledger!!
        assertEquals(1,restored.deleted.size)
        assertEquals(book.planned.toSet(),restored.planned.toSet())
        assertEquals(removed.balances,restored.balances)
    }

    @Test fun recordDetailCanBeSavedRenamedAndApplied(){
        start()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(panel=Panel.Filters,tab=Tab.Journal)}}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()}
        tap("filter-detail")
        tap("filter-detail-NoTags")
        tap("filter-views")
        ui.onNodeWithTag("view-name").performScrollTo().performTextReplacement("Missing")
        tap("view-save")
        tap("view-options-0")
        ui.onNodeWithTag("view-title-0").performScrollTo().performTextReplacement("Review")
        tap("view-rename-0")
        ui.waitForIdle()
        assertEquals("Review",model.state.value.journalViews.single().name)
        tap("view-load-0")
        ui.onNodeWithTag("filter-apply").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(RecordDetail.NoTags,model.state.value.filters.detail)
        ui.onNodeWithTag("remove-detail").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertFalse(model.state.value.filters.active)
    }

    @Test fun journalResetsAcrossTabsMapAndDoubleTap(){
        start()
        val model=ui.activity.model
        ui.onNodeWithTag(Tab.Journal.name).performClick()
        val list=ui.onNodeWithTag("workspace")
        fun position()=list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        list.performScrollToIndex(42)
        ui.waitForIdle()
        val original=position()
        assertTrue(original>0f)
        ui.onNodeWithTag(Tab.Accounts.name).performClick()
        ui.onNodeWithTag(Tab.Journal.name).performClick()
        ui.waitForIdle()
        assertEquals(0f,position(),.001f)
        list.performScrollToIndex(35)
        ui.onNodeWithTag("journal-map").performClick()
        ui.onNodeWithTag("journal-map").performClick()
        ui.waitForIdle()
        assertEquals(0f,position(),.001f)
        list.performScrollToIndex(24)
        val tab = ui.onNodeWithTag("Journal")
        tab.performTouchInput { doubleClick() }
        ui.waitForIdle()
        assertEquals(0f,position(),.001f)
        list.performScrollToIndex(15)
        ui.runOnIdle{model.update{copy(filters=JournalFilter(kind=Kind.Expense))}}
        ui.waitForIdle()
        assertEquals(0f,position(),0.001f)
    }

    @Test fun quickStartCanReturnToMenuAndOpenRealCashFlowWithoutPosting(){
        start()
        val model=ui.activity.model
        val before=model.state.value
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("guide-open").performClick()
        ui.onNodeWithTag("guide-filter").performClick()
        ui.onNodeWithTag("guide-create-account").assertDoesNotExist()
        androidBack()
        ui.onNodeWithTag("guide-open").performClick()
        ui.onNodeWithTag("guide-list").performScrollToNode(hasTestTag("guide-view-cash-flow"))
        ui.onNodeWithTag("guide-view-cash-flow").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(Panel.Report,model.state.value.panel)
        assertEquals(ReportKind.CashFlow,model.state.value.report)
        assertSame(before.ledger,model.state.value.ledger)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h640dp-port-night-mdpi")
    fun languageIsScopedToEachAuthChildIncludingCallbackAndConsent(){
        start()
        val model=ui.activity.model
        val before=model.state.value
        for(path in listOf("/auth","/sign-in","/sign-up","/forgot-password","/reset-password","/verify-email","/welcome")){
            ui.runOnIdle{model.update{copy(panel=Panel.RouteCheck).openInternalPath(path)}}
            ui.onNodeWithTag("identity-language").performScrollTo().performClick()
            ui.waitForIdle()
            assertEquals(false,model.state.value.identityEnglish)
            ui.onNodeWithTag("identity-exit").performScrollTo().performClick()
            ui.waitForIdle()
            assertNull(model.state.value.identityEnglish)
            assertEquals(Panel.RouteCheck,model.state.value.panel)
        }
        for(path in listOf("/auth/callback","/oauth/authorize")){
            ui.runOnIdle{model.update{copy(panel=Panel.RouteCheck).openInternalPath(path)}}
            val toggle=ui.onNodeWithTag("identity-panel-language")
            toggle.performScrollTo().assertTextContains("Bahasa Indonesia").performClick()
            toggle.performScrollTo().assertTextContains("English")
            if(path=="/auth/callback")ui.onNodeWithText("Callback OAuth · uji").assertExists()
            else ui.onNodeWithTag("consent-deny").performScrollTo().assertTextContains("Tolak permintaan")
            androidBack()
            ui.onNodeWithTag("identity-panel-language").assertDoesNotExist()
            assertEquals(before.english,model.state.value.english)
            assertSame(before.ledger,model.state.value.ledger)
        }
    }

    @Test fun tagAlertsAllowPreviewPauseEditAndConfirmedRemoval(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val tag=book.catalog.tags.first()
        ui.runOnIdle{model.update{copy(panel=Panel.TagDetail,selectedEntityId=tag.id)}}
        fun hit(name:String){ui.onNodeWithTag(name).performScrollTo().performClick();ui.waitForIdle()}
        hit("tag-alerts")
        hit("tag-alert-add")
        hit("tag-period-Monthly")
        ui.onNodeWithTag("tag-alert-day").performScrollTo().performTextReplacement("31")
        hit("tag-alert-amount")
        ui.onNodeWithTag("tag-alert-limit").performScrollTo().performTextReplacement("15000")
        hit("tag-alert-save")
        assertEquals(TagAlert(tag.id,TagCadence.Monthly,31,15000L),model.state.value.tagAlerts.single())
        hit("tag-alert-toggle-0")
        assertFalse(model.state.value.tagAlerts.single().enabled)
        hit("tag-alert-edit-0")
        hit("tag-period-Weekly")
        hit("tag-alert-save")
        assertEquals(TagCadence.Weekly,model.state.value.tagAlerts.single().cadence)
        hit("tag-alert-delete-0")
        assertEquals(1,model.state.value.tagAlerts.size)
        hit("tag-alert-confirm")
        assertTrue(model.state.value.tagAlerts.isEmpty())
        assertSame(book,model.state.value.ledger)
    }

    @Test fun accountInvitationRequiresReviewAndCancelsOnlyTheChosenOffer(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(panel=Panel.AccountDetail,selectedAccountId=book.manualAccounts().first().id)}}
        fun hit(name:String){ui.onNodeWithTag(name).performScrollTo().performClick();ui.waitForIdle()}
        hit("resource-share")
        ui.onNodeWithTag("resource-email").performScrollTo().performTextReplacement("sample@example.invalid")
        hit("resource-permission-Write")
        hit("resource-scope-Own")
        hit("resource-review")
        assertTrue(model.state.value.resourceInvites.isEmpty())
        hit("resource-back")
        hit("resource-review")
        hit("resource-confirm")
        val offer=model.state.value.resourceInvites.single()
        assertEquals(id.lajur.mobile.ShareWriteScope.Own,offer.access.scope)
        hit("resource-cancel-"+offer.id)
        assertEquals(offer,model.state.value.resourceInvites.single())
        hit("resource-stop-"+offer.id)
        assertEquals(id.lajur.mobile.ShareInvitationStatus.Revoked,model.state.value.resourceInvites.single().status)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp29CashFlowKeepsOneRuleWhenDatesCoincide(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle { model.update { copy(english=false,dark=true,panel=Panel.Report,report=ReportKind.CashFlow) } }
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        capture("cp29-cash")
        tap("report-period")
        tap("report-month-1")
        assertEquals(1,model.state.value.offset)
        tap("report-next")
        assertEquals(0,model.state.value.offset)
        tap("range-open")
        tap("range-periods")
        tap("period-choice-Twelve")
        val current=ui.onNodeWithTag("range-active-period").fetchSemanticsNode().config[SemanticsProperties.Text]
        tap("range-periods")
        ui.onNodeWithTag("period-choice-Twelve").assertIsSelected()
        ui.onNodeWithTag("period-choice-All").assertIsNotSelected()
        ui.onNodeWithTag("period-choice-All").performScrollTo()
        capture("cp29-period")
        tap("period-choice-All")
        assertEquals(current,ui.onNodeWithTag("range-active-period").fetchSemanticsNode().config[SemanticsProperties.Text])
        tap("range-periods")
        ui.onNodeWithTag("period-choice-Twelve").assertIsNotSelected()
        ui.onNodeWithTag("period-choice-All").assertIsSelected()
        tap("range-accounts")
        ui.onNodeWithTag("period-choice-All").assertDoesNotExist()
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithTag("range-all").assertDoesNotExist()
        tap("range-periods")
        tap("range-custom")
        ui.onNodeWithTag("range-from").performScrollTo().performTextReplacement("2027-01-01")
        ui.onNodeWithTag("range-run").assertIsNotEnabled()
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w320dp-h740dp-port-mdpi")
    fun cp29SpendingWeeksOpenExpenseOnlyAtLargeType(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle {
            model.update { copy(english=false,dark=false,panel=Panel.Report,report=ReportKind.Spending) }
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
            }
        }
        val month=book.months[model.state.value.offset]
        val weeks=book.flowIntervals(month,7)
        assertEquals(month.expense,weeks.sumOf{it.expense})
        val i=weeks.indexOfFirst{it.expense>0}
        ui.onNodeWithTag("spending-weeks").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("spending-week-$i").performScrollTo().assertIsDisplayed()
        capture("cp29-spending-week-320")
        ui.onNodeWithTag("spending-week-$i").performClick()
        ui.waitForIdle()
        assertEquals(Tab.Journal,model.state.value.tab)
        assertEquals(weeks[i].criteria.copy(kind=Kind.Expense),model.state.value.filters)
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp40DateAccountAndTagReviewPreservePicksAndUndo() {
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(tab=Tab.Journal,panel=Panel.Batch)}}
        fun hit(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        fun footer(tag:String){ui.onNodeWithTag(tag).assertIsDisplayed().performClick();ui.waitForIdle()}
        val rows=book.allJournalRows.groups.values.flatten().filter{book.optimizationEligible(it)}.take(3)
        val ids=rows.map{it.id}.toSet()
        repeat(3){hit("batch-row-$it")}
        capture("cp40-selection")
        recordTransition("cp40-actions","batch-next")
        capture("cp40-actions")
        hit("batch-totals")
        capture("cp40-totals")
        ui.onNodeWithTag("batch-AddTag").assertDoesNotExist()
        androidBack()
        hit("batch-AddTag")
        hit("batch-target-0")
        capture("cp40-tag")
        footer("batch-edit-selection")
        androidBack()
        hit("batch-more")
        capture("cp40-more")
        androidBack()
        hit("batch-Account")
        capture("cp40-accounts")
        hit("batch-target-0")
        capture("cp40-account-review")
        ui.onNodeWithTag("batch-confirm").assertIsDisplayed().assertIsEnabled()
        androidBack()
        androidBack()
        hit("batch-Date")
        capture("cp40-date")
        val day=book.asOf.minusDays(2)
        hit("batch-date-$day")
        capture("cp40-date-review")
        assertSame(book,model.state.value.ledger)
        androidBack()
        ui.onNodeWithTag("batch-date-$day").assertIsDisplayed()
        androidBack()
        footer("batch-edit-selection")
        repeat(3){ui.onNodeWithTag("batch-row-$it").assertIsOn()}
        footer("batch-next")
        hit("batch-Date")
        hit("batch-date-$day")
        footer("batch-confirm")
        ui.waitUntil(20_000){ui.runOnIdle{model.state.value.saved}}
        assertEquals(book.applyJournalChange(JournalChange(ids,BatchKind.Date,day.toString())),model.state.value.ledger)
        hit("undo")
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp40LightFilterPagesKeepDraftUntilConfirmation() {
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(tab=Tab.Journal,dark=false,panel=Panel.Filters)}}
        fun hit(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        capture("cp40-light")
        for(field in listOf("account","category","tag","payee","payment","kind","detail")){
            hit("filter-$field")
            ui.onNodeWithTag("filter-back").assertIsDisplayed()
            ui.onNodeWithTag("filter-$field-all").assertIsSelected()
            capture("cp40-light-$field")
            hit("filter-$field-all")
            assertFalse(model.state.value.filters.active)
        }
        hit("filter-dates")
        hit("filter-from")
        hit("filter-from-"+book.months.first().month.atDay(1))
        ui.onNodeWithTag("filter-back").performClick()
        hit("filter-account")
        val account=book.entries.first{it.date>=book.months.first().month.atDay(1)}.account
        hit("filter-account-"+account.id)
        hit("filter-kind")
        hit("filter-kind-Expense")
        assertFalse(model.state.value.filters.active)
        capture("cp40-light-draft")
        ui.onNodeWithTag("filter-apply").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(JournalFilter(accountId=account.id,kind=Kind.Expense,from=book.months.first().month.atDay(1)),
            model.state.value.filters)
        hit("journal-reset")
        assertFalse(model.state.value.filters.active)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp40OtherBatchOptionsReturnToTheRightMenu() {
        animationScale(0f)
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(tab=Tab.Journal,panel=Panel.Batch,dark=false)}}
        fun hit(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        hit("batch-row-0")
        hit("batch-row-1")
        ui.onNodeWithTag("batch-next").performClick()
        for(field in listOf("Category","Payment","Payee")){
            hit("batch-$field")
            hit("batch-target-0")
            ui.onNodeWithTag("batch-confirm").assertIsDisplayed()
            capture("cp40-check-$field")
            androidBack()
            ui.onNodeWithTag("batch-target-0").assertExists()
            androidBack()
        }
        hit("batch-more")
        for(field in listOf("ClearTags","ClearPayee","ClearReference")){
            hit("batch-$field")
            ui.onNodeWithTag("batch-confirm").assertIsDisplayed()
            capture("cp40-check-$field")
            androidBack()
            ui.onNodeWithTag("batch-ReplaceTag").assertExists()
        }
        hit("batch-ReplaceTag")
        hit("batch-target-0")
        ui.onNodeWithTag("batch-confirm").assertIsDisplayed()
        capture("cp40-replace")
        androidBack()
        androidBack()
        androidBack()
        androidBack()
        repeat(2){ui.onNodeWithTag("batch-row-$it").assertIsOn()}
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp40AccountCommitChecksOnlyChangedRowsAndUndo() {
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(english=false,tab=Tab.Journal,panel=Panel.Batch)}}
        fun hit(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        val rows=book.allJournalRows.groups.values.flatten().filter{book.optimizationEligible(it)}.take(3)
        repeat(3){hit("batch-row-$it")}
        ui.onNodeWithTag("batch-next").performClick()
        hit("batch-Account")
        val dest=book.activeManual().first { a->rows.any{it.account!=a} && (a.openingDate==null || a.openingDate<=rows.minOf{it.date}) }
        hit("batch-target-0")
        val same=rows.count{it.account==dest}
        ui.onNodeWithTag("batch-impact").assertTextEquals("${3-same} berubah · $same tetap")
        ui.onNodeWithTag("batch-confirm").assertIsDisplayed().performClick()
        ui.waitUntil(20_000){ui.runOnIdle{model.state.value.saved}}
        val expected=book.applyJournalChange(JournalChange(rows.map{it.id}.toSet(),BatchKind.Account,dest.id))
        assertEquals(expected,model.state.value.ledger)
        hit("undo")
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp40RangeReturnsToOriginalResultsAndFilterPagesNeverOverlap() {
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val original=JournalFilter(kind=Kind.Expense)
        ui.runOnIdle { model.update { copy(tab=Tab.Journal,filters=original) } }
        fun hit(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        val icon=ui.onNodeWithTag("journal-period-icon",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        assertEquals(icon.width,icon.height,.1f)
        recordTransition("cp40-summary","journal-periods")
        capture("cp40-summary")
        val first=book.journalResult(model.state.value.journalQuery(book)).periods(GridPeriod.Month).first()
        hit("journal-bucket-row-0")
        ui.onNodeWithTag("journal-export").assertDoesNotExist()
        assertEquals(first.total,book.journalResult(model.state.value.journalQuery(book)).net.toBigInteger())
        capture("cp40-scope")
        hit("journal-return")
        assertEquals(original,model.state.value.filters)
        hit("journal-filters")
        hit("filter-account")
        ui.onNodeWithTag("filter-category").assertDoesNotExist()
        capture("cp40-account-filter")
        androidBack()
        hit("filter-category")
        capture("cp40-category")
        ui.onNodeWithTag("filter-back").performClick()
        hit("filter-dates")
        hit("filter-window-Quarter")
        capture("cp40-filter-period")
        ui.onNodeWithTag("filter-back").performClick()
        assertEquals(original,model.state.value.filters)
        ui.onNodeWithTag("filter-apply").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(original.copy(window=JournalWindow.Quarter),model.state.value.filters)
    }

    @Test fun cp40ReceiptsIdentifyBothTransferLegsAndIsolateOtherActions() {
        val book=startExampleBook()
        val model=ui.activity.model
        val pair=book.entries.first{it.transfer!=null && !book.isLinkedLoanPayment(it)}.transfer
        fun show(row:Entry){
            ui.runOnIdle{model.update{copy(tab=Tab.Journal,panel=Panel.Receipt,receipt=row)}}
            ui.waitForIdle()
        }
        fun hit(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        for(row in book.entries.filter{it.transfer==pair}){
            show(row)
            ui.onNodeWithTag("receipt-pair").assertIsDisplayed()
            capture(if(row.signed<0)"cp40-transfer-out" else "cp40-transfer-in")
            hit("receipt-delete")
            capture("cp40-confirm-transfer")
            androidBack()
            assertEquals(Panel.Receipt,model.state.value.panel)
            assertSame(book,model.state.value.ledger)
        }
        val normal=book.entries.filter{book.optimizationEligible(it)}
        show(normal.first{it.signed>0})
        capture("cp40-income")
        show(normal.first{it.signed<0})
        capture("cp40-expense")
        hit("outside-review")
        ui.onNodeWithTag("receipt-delete").assertDoesNotExist()
        capture("cp40-outside")
        androidBack()
        ui.onNodeWithTag("receipt-edit").assertExists()
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp40RestingScreensPrivacyAndScrollTargets(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val files=File(requireNotNull(System.getProperty("lajur.previews")))
        fun hit(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        fun checkControl(tag:String) {
            ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
            ui.waitForIdle()
            val area=bounds(tag)
            assertTrue("$tag $area",area.height>=48f && area.width>=48f)
            capture("cp40-shown-$tag")
        }
        fun still(key:String) {
            ui.waitForIdle()
            ui.mainClock.advanceTimeBy(1200)
            capture("cp40-idle-$key")
            ui.mainClock.advanceTimeBy(1000)
            capture("cp40-still-$key")
            assertArrayEquals(key,File(files,"cp40-idle-$key.png").readBytes(),File(files,"cp40-still-$key.png").readBytes())
        }
        ui.runOnIdle{model.update{copy(tab=Tab.Journal,panel=Panel.Filters)}}
        for(field in listOf("detail","payment","views"))checkControl("filter-$field")
        ui.runOnIdle{model.update{copy(panel=null,walletHidden=true)}}
        hit("journal-periods")
        still("periods")
        ui.onAllNodes(hasText("Rp",substring=true),useUnmergedTree=true).assertCountEquals(0)
        androidBack()
        hit("journal-select")
        checkControl("batch-find")
        ui.onNodeWithTag("batch-row-0").performTouchInput { down(center);cancel() }
        ui.onNodeWithTag("batch-row-0").assertIsOff()
        ui.onNodeWithTag("batch-next").assertIsNotEnabled()
        hit("batch-row-0")
        hit("batch-row-1")
        ui.onNodeWithTag("batch-next").assertIsDisplayed().performClick()
        still("actions")
        hit("batch-Account")
        hit("batch-target-0")
        still("review")
        ui.onNodeWithTag("batch-confirm").performTouchInput { down(center);cancel() }
        ui.runOnIdle { assertSame(book,model.state.value.ledger);assertFalse(model.state.value.saving) }
        ui.onAllNodes(hasText("Rp",substring=true),useUnmergedTree=true).assertCountEquals(0)
        androidBack()
        androidBack()
        androidBack()
        repeat(2){ui.onNodeWithTag("batch-row-$it").assertIsOn()}
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp44AppearanceUndoSurvivesRecreationAndReopeningKeepsSelection(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val initial=model.state.value.displayChoices()
        ui.runOnIdle{model.update{copy(panel=Panel.Appearance)}}
        cp42Show("appearance-undo")
        ui.onNodeWithTag("appearance-undo").assertIsNotEnabled()
        capture("cp44-appearance")
        cp42Tap("theme-light")
        cp42Show("navigation-Water")
        ui.mainClock.autoAdvance=false
        try {
            ui.onNodeWithTag("navigation-Water").performClick()
            for(i in 0..16){
                if(i>0)ui.mainClock.advanceTimeBy(32)
                capture("motion-cp44-navigation-"+(32*i).toString().padStart(3,'0'))
            }
        } finally { ui.mainClock.autoAdvance=true }
        ui.waitForIdle()
        cp42Tap("display-insight-tint")
        cp42Tap("leather-Slate")
        val changed=initial.copy(dark=false,navigation=NavigationStyle.Water,tint=false,leather=SurfaceTone.Slate)
        assertEquals(changed,model.state.value.displayChoices())
        ui.mainClock.advanceTimeBy(1500)
        capture("cp44-idle-wallet")
        ui.mainClock.advanceTimeBy(1000)
        capture("cp44-still-wallet")
        val dir=File(requireNotNull(System.getProperty("lajur.previews")))
        assertArrayEquals(File(dir,"cp44-idle-wallet.png").readBytes(),File(dir,"cp44-still-wallet.png").readBytes())
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        assertEquals(changed,ui.activity.model.state.value.displayChoices())
        cp42Tap("appearance-undo")
        assertEquals(initial,ui.activity.model.state.value.displayChoices())
        cp42Tap("leather-Slate")
        androidBack()
        ui.runOnIdle{ui.activity.model.update{copy(panel=Panel.Appearance)}}
        cp42Show("appearance-undo")
        ui.onNodeWithTag("appearance-undo").assertIsNotEnabled()
        assertEquals(initial.copy(leather=SurfaceTone.Slate),ui.activity.model.state.value.displayChoices())
        assertEquals(book,ui.activity.model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp44DirectoryReturnsToSettingsPositionAndSearch(){
        animationScale(0f)
        start()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(english=false)}}
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-scope-Settings").performClick()
        ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag("settings-index-open"))
        ui.onNodeWithTag("settings-index-open").performClick()
        cp42Show("setting-household")
        fun top()=ui.onNodeWithTag("setting-household").assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        val before=top()
        ui.onNodeWithTag("setting-household").performClick()
        ui.waitForIdle()
        assertEquals(Panel.Household,model.state.value.panel)
        androidBack()
        assertEquals(before,top(),1f)
        capture("cp44-settings-return")
        androidBack()
        assertNull(model.state.value.panel)
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-scope-Settings").performClick()
        ui.onNodeWithTag("menu-scope-Settings").assertIsSelected()
        ui.onNodeWithTag("menu-search").performTextReplacement("warna kulit dompet")
        ui.onNodeWithTag("feature-Appearance").assertIsDisplayed().performClick()
        ui.waitForIdle()
        assertEquals(Panel.Appearance,model.state.value.panel)
        androidBack()
        ui.onNodeWithTag("feature-Appearance").assertIsDisplayed()
        ui.onNodeWithTag("menu-search").assertTextContains("warna kulit dompet")
        capture("cp44-search-return")
        androidBack()
        ui.onNodeWithTag("menu-scope-Settings").assertIsSelected()
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp44DangerEditsResetConsentAndCancelClearsInput(){
        animationScale(0f)
        start()
        val model=ui.activity.model
        val original=model.state.value
        ui.runOnIdle{model.update{copy(english=false,panel=Panel.Security)}}
        cp42Tap("security-danger")
        cp42Tap("security-wipe")
        ui.onNodeWithTag("security-delete").assertDoesNotExist()
        val field="security-danger-confirm"
        val review="security-danger-review"
        cp43Input(field,"WIPE MY DATA")
        cp42Tap(review)
        cp42Tap("security-sharing-ack")
        cp43Input(field,"WIPE MY DATA ")
        ui.onNodeWithTag(review).assertIsNotEnabled()
        ui.onNodeWithTag("security-sharing-ack").assertDoesNotExist()
        cp43Input(field,"WIPE MY DATA")
        cp42Tap(review)
        ui.onNodeWithTag(review).assertIsNotEnabled()
        capture("cp44-wipe-reset")
        androidBack()
        cp42Tap("security-delete")
        ui.onNodeWithTag(review).assertIsNotEnabled()
        cp43Input(field,"demo@example.invalid")
        cp42Tap(review)
        ui.onNodeWithText("Konfirmasi simulasi").assertExists()
        capture("cp44-delete-review")
        cp42Tap("security-danger-close")
        cp42Tap("security-delete")
        ui.onNodeWithTag(review).assertIsNotEnabled()
        cp43Input(field,"demo@example.invalid")
        cp42Tap(review)
        cp42Tap(review)
        ui.onNodeWithTag(field).assertDoesNotExist()
        ui.onNodeWithText("Konfirmasi uji lolos",substring=true).assertExists()
        capture("cp44-delete-done")
        assertSame(original.ledger,model.state.value.ledger)
        assertEquals(original.securityLab,model.state.value.securityLab)
    }

    @Test @Config(qualifiers="en-rUS-w320dp-h700dp-port-mdpi")
    fun cp44RevokeCancelAndBackLeaveAllSessionsIntact(){
        animationScale(0f)
        start()
        val model=ui.activity.model
        val original=model.state.value
        ui.runOnIdle{model.update{copy(panel=Panel.SecuritySessions,dark=false)}}
        ui.onNodeWithTag("security-revoke-"+original.securityLab.currentId).assertDoesNotExist()
        cp42Tap("security-revoke-all")
        cp42Show("security-revoke-cancel")
        capture("cp44-devices-320")
        androidBack()
        ui.onNodeWithTag("security-revoke-confirm").assertDoesNotExist()
        cp42Tap("security-revoke-all")
        cp42Tap("security-revoke-cancel")
        ui.onNodeWithTag("security-revoke-confirm").assertDoesNotExist()
        assertSame(original.ledger,model.state.value.ledger)
        assertEquals(original.securityLab,model.state.value.securityLab)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp44RestoreSummaryAndCancelledPurgeRespectReviewedBook(){
        animationScale(0f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        val deleted=book.trash(book.entries.first{it.transfer!=null}.id)
            .trash(book.planned.first().id).trash(book.entries.first{it.isCashFlow}.id)
        ui.runOnIdle{model.update{copy(panel=Panel.Trash,ledger=deleted,english=false)}}
        cp42Tap("trash-restore-all")
        ui.onNodeWithText("Saldo setelah dipulihkan",substring=true).assertExists()
        ui.onNodeWithText("3 baris aktual · 1 terencana",substring=true).assertExists()
        val visible=Style(dark=true,english=false)
        val impact=deleted.restoreSummary(deleted.deleted,visible)
        for((account,delta) in deleted.deleted.restoreDeltas())if(delta.signum()!=0){
            assertTrue(impact.contains(account.name+" · "+visible.money(book.balances.getValue(account))))
        }
        val hidden=deleted.restoreSummary(deleted.deleted,Style(dark=true,english=false,masked=true))
        assertTrue(hidden.contains(MASKED_AMOUNT))
        assertFalse(hidden.contains("Rp"))
        capture("cp44-restore")
        ui.runOnIdle{model.applyTrash(TrashChange(TrashAction.RestoreAll),book)}
        assertSame(deleted,model.state.value.ledger)
        ui.onNodeWithText("Batal").performClick()
        cp42Tap("trash-purge-all")
        ui.onNodeWithTag("trash-confirm").assertIsDisplayed().performTouchInput{down(center);cancel()}
        ui.waitForIdle()
        assertSame(deleted,model.state.value.ledger)
        capture("cp44-purge")
        androidBack()
        cp42Tap("trash-restore-all")
        ui.onNodeWithTag("trash-confirm").performClick()
        awaitReviewCompletion(model)
        assertEquals(Panel.Trash,model.state.value.panel)
        assertTrue(model.state.value.ledger!!.deleted.isEmpty())
        assertEquals(book.balances,model.state.value.ledger!!.balances)
        assertEquals(book.planned.toSet(),model.state.value.ledger!!.planned.toSet())
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp44PaidOffLoanCannotBeRestoredTwice(){
        animationScale(0f)
        start()
        val model=ui.activity.model
        val original=requireNotNull(model.state.value.ledger)
        val account=original.manualAccounts().first().id
        val paid=original.changeLoan(LoanChange.Save("loan","Pinjaman uji",LoanKind.Personal,12_000_000,10_000_000,12.0,24,
            original.asOf.minusMonths(2),900_000,1_000_000,31,"Pemberi uji","123",true))
            .changeLoan(LoanChange.Pay("loan",account,1_000_000,"pay",null))
            .changeLoan(LoanChange.DeletePayment("loan","pay"))
            .changeLoan(LoanChange.Pay("loan",account,10_000_000,"full",null))
        ui.runOnIdle{model.update{copy(panel=Panel.Trash,ledger=paid,english=false)}}
        cp42Tap("trash-restore-all")
        ui.onNodeWithTag("restore-blocked").assertIsDisplayed()
        ui.onNodeWithTag("trash-confirm").assertDoesNotExist()
        capture("cp44-blocked")
        androidBack()
        cp42Tap("trash-row-"+paid.deleted.single().key)
        cp42Show("restore-blocked")
        ui.onNodeWithTag("trash-restore").assertIsNotEnabled()
        assertSame(paid,model.state.value.ledger)
        assertEquals(0L,paid.outstanding("loan"))
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp46AccountJournalBackPreservesAccountAndCancelsFilterDraft() {
        animationScale(0f)
        val book = startExampleBook()
        val model = ui.activity.model
        val account = book.manualAccounts().first { a -> book.entries.any { it.account.id == a.id } }
        val original = JournalFilter(kind=Kind.Income)
        ui.runOnIdle { model.update { copy(tab=Tab.Accounts, filters=original, panel=Panel.AccountDetail,
            selectedAccountId=account.id, filter="awal") } }
        capture("cp46-account-detail")
        cp42Tap("account-journal")
        val applied = JournalFilter(accountId=account.id)
        assertEquals(applied,model.state.value.filters)
        capture("cp46-account-journal")
        val dates = book.journalResult(JournalQuery("",applied,book.months[0].month)).groups.keys
        cp42Tap("journal-order")
        ui.onNodeWithTag("journal-calendar-"+dates.minOrNull(),useUnmergedTree=true).assertIsDisplayed()
        capture("cp46-journal-oldest")
        cp42Tap("journal-order")
        ui.onNodeWithTag("journal-calendar-"+dates.maxOrNull(),useUnmergedTree=true).assertIsDisplayed()
        cp42Tap("journal-filters")
        cp42Tap("filter-kind")
        cp42Tap("filter-kind-Expense")
        cp42Tap("filter-category")
        val search=ui.onNodeWithTag("filter-search-category")
        search.performTextReplacement("zzzzzz")
        ui.onNodeWithTag("filter-search-category-clear").performClick()
        ui.onNodeWithTag("filter-options-category").performScrollToIndex(book.orderedCategories().size)
        capture("cp46-category-end")
        androidBack()
        androidBack()
        assertEquals(applied,model.state.value.filters)
        androidBack()
        assertEquals(Panel.AccountDetail,model.state.value.panel)
        assertEquals(original,model.state.value.filters)
        assertEquals("awal",model.state.value.filter)
        assertEquals(account.id,model.state.value.selectedAccountId)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp46AcquisitionDateRejectsInvalidInputAndReturnsToDraft() {
        animationScale(0f)
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,panel=Panel.Inventory) } }
        cp42Tap("vehicle-create")
        // Exercise acquisition in the expanded form on a populated book.
        ui.onNodeWithTag("quick-name").performTextInput("Draf")
        cp42Tap("quick-full")
        assertEquals(Panel.VehicleCreate,model.state.value.panel)
        ui.onNodeWithTag("vehicle-name").assertTextContains("Draf")
        ui.onNodeWithTag("vehicle-name").performTextReplacement("Motor uji")
        cp42Tap("vehicle-date")
        val typed=ui.onNodeWithTag("vehicle-date-input")
        val apply=ui.onNodeWithTag("vehicle-date-apply")
        for(value in listOf("2025-02-29","1899-12-31",book.asOf.plusDays(1).toString())) {
            typed.performScrollTo().performTextReplacement(value)
            apply.performScrollTo().assertIsNotEnabled()
        }
        capture("cp46-vehicle-date-error")
        val chosen=book.asOf.minusDays(2).toString()
        typed.performScrollTo().performTextReplacement(chosen)
        cp42Tap("vehicle-date-apply")
        cp42Tap("vehicle-date")
        typed.assertTextContains(chosen)
        androidBack()
        ui.onNodeWithTag("vehicle-name").performScrollTo().assertTextContains("Motor uji")
        androidBack()
        ui.onNodeWithTag("page-discard").performClick()
        ui.waitForIdle()
        assertEquals(Panel.Inventory,model.state.value.panel)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp46EditReviewRecomputesCashAndDoesNotPostOnDiscard() {
        animationScale(0f)
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle { model.update { copy(english=false,panel=Panel.Investments) } }
        cp42Tap("portfolio-demo-equity")
        cp42Tap("portfolio-add-event")
        val amount=ui.onNodeWithTag("portfolio-event-amount")
        val cash=book.portfolio("demo-equity")!!.balance(book.asOf).cash
        for(value in listOf(250000L,75000L)) {
            amount.performScrollTo().performTextReplacement(value.toString())
            ui.onNodeWithTag("portfolio-event-review").assertIsEnabled().performClick()
            cp43Pinned("trade-cash-after")
            cp43Amount("trade-cash-after",Style(false,false).money(cash+value))
            assertSame(book,model.state.value.ledger)
            if(value==250000L) cp42Tap("trade-edit")
        }
        capture("cp46-edited-review")
        cp42Tap("trade-edit")
        androidBack()
        ui.onNodeWithTag("page-discard").performClick()
        ui.waitForIdle()
        assertEquals(Panel.PortfolioDetail,model.state.value.panel)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp46RecreatedAccountDraftAndValueSheetShareExitProtection() {
        animationScale(0f)
        val book = startExampleBook()
        val model = ui.activity.model
        val account = book.manualAccounts().first()
        ui.runOnIdle { model.update { copy(tab=Tab.Accounts, selectedAccountId=account.id, panel=Panel.AccountEdit) } }
        ui.onNodeWithTag("account-name").performTextReplacement("Nama belum disimpan")
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        ui.onNodeWithTag("account-name").assertTextContains("Nama belum disimpan")
        androidBack()
        ui.onNodeWithTag("discard-review").assertIsDisplayed()
        capture("cp46-draft-review")
        androidBack()
        ui.onNodeWithTag("account-name").assertTextContains("Nama belum disimpan")
        ui.onNodeWithTag("account-name").performTextReplacement(account.name)
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertEquals(Panel.AccountDetail,model.state.value.panel)
        val vehicle = book.catalog.vehicles.first()
        ui.runOnIdle { model.update { copy(panel=Panel.VehicleOverride,selectedVehicleId=vehicle.id) } }
        ui.onNodeWithTag("vehicle-override-amount").performTextReplacement("7200000")
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("page-discard").assertIsDisplayed()
        androidBack()
        ui.onNodeWithTag("vehicle-override-amount").assertIsDisplayed()
        androidBack()
        ui.onNodeWithTag("page-discard").performClick()
        ui.waitForIdle()
        assertEquals(Panel.VehicleDetail,model.state.value.panel)
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w390dp-h844dp-port-mdpi")
    fun cp46DayWorkspaces() = cp46Workspaces("390")

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-mdpi")
    fun cp46CompactWorkspaces() = cp46Workspaces("360")

    private fun cp46Workspaces(size:String) {
        animationScale(0f)
        val book=startExampleBook()
        val model=ui.activity.model
        for(dark in listOf(true,false)){
            val key="cp46-"+size+if(dark)"-night-" else "-day-"
            for(tab in Tab.entries){
                ui.runOnIdle { model.update { copy(tab=tab,dark=dark,panel=null) } }
                ui.onNodeWithTag(tab.name).assertIsSelected()
                capture(key+tab.name)
            }
            ui.runOnIdle { model.openEditor() }
            ui.onNodeWithTag("sheet-handle").assertIsDisplayed()
            capture(key+"Add")
            androidBack()
            for(panel in listOf(Panel.Directory,Panel.Inventory,Panel.Investments,Panel.Loans,Panel.Budget)){
                ui.runOnIdle { model.update { copy(panel=panel) } }
                ui.onNodeWithTag("page-"+panel.name).assertIsDisplayed()
                ui.onNodeWithTag("sheet-handle").assertDoesNotExist()
                capture(key+panel.name)
                androidBack()
            }
        }
        assertSame(book,model.state.value.ledger)
    }

    private fun cp43Pinned(tag:String){
        ui.waitUntil(15_000){ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithTag(tag).assertIsDisplayed()
        ui.waitForIdle()
    }

    private fun cp43Input(tag:String,value:String){
        cp42Show(tag)
        ui.onNodeWithTag(tag).performTextReplacement(value)
        ui.waitForIdle()
    }
    private fun cp43Still(name:String){
        val dir=File(requireNotNull(System.getProperty("lajur.previews")))
        ui.mainClock.advanceTimeBy(1500)
        capture("cp43-idle-$name")
        ui.mainClock.advanceTimeBy(1000)
        capture("cp43-still-$name")
        assertArrayEquals(name,File(dir,"cp43-idle-$name.png").readBytes(),File(dir,"cp43-still-$name.png").readBytes())
    }
    private fun cp43Amount(tag:String,amount:String){
        ui.onNode(hasText(amount) and hasAnyAncestor(hasTestTag(tag)),useUnmergedTree=true).assertExists()
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp43HoldingTradePreviewRejectsOversellAndPreservesAccountCash(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val id="demo-equity"
        val s=Style(true,false)
        fun position(l:Ledger)=l.portfolio(id)!!.balance(book.asOf)
        val before=position(book)
        ui.runOnIdle{model.update{copy(panel=Panel.Investments)}}
        cp42Tap("portfolio-"+id)
        cp42Tap("portfolio-tab-1")
        cp42Tap("asset-BBCA")
        ui.onNodeWithTag("holding-price-date").assertTextContains("8 Des 2026",substring=true)
        capture("cp43-stock")
        cp42Show("holding-trade-buy-b")
        capture("cp43-trades")
        cp42Tap("holding-trade-sale")
        capture("cp43-sale-detail")
        androidBack()
        cp42Show("holding-Sell")
        ui.onNodeWithTag("holding-Sell").performTouchInput{down(center);cancel()}
        ui.waitForIdle()
        assertEquals(Panel.PortfolioDetail,model.state.value.panel)
        cp42Tap("holding-Sell")
        ui.onNodeWithTag("portfolio-event-symbol").assertTextContains("BBCA")
        cp43Input("portfolio-event-units","701")
        cp43Input("portfolio-event-price","10000")
        cp43Pinned("trade-warning")
        ui.onNodeWithTag("portfolio-event-review").assertIsNotEnabled()
        capture("cp43-oversell")
        assertSame(book,model.state.value.ledger)
        cp43Input("portfolio-event-units","100")
        cp43Input("portfolio-event-fee","2500")
        cp43Pinned("trade-cash-after")
        cp43Amount("trade-cash-after",s.money(before.cash+997500L))
        ui.onNodeWithTag("trade-units-after").assertTextContains("600 unit",substring=true)
        ui.activityRule.scenario.recreate()
        cp43Pinned("trade-cash-after")
        cp43Amount("trade-cash-after",s.money(before.cash+997500L))
        cp42Show("portfolio-event-note")
        capture("cp43-sell")
        androidBack()
        ui.onNodeWithTag("page-discard").performClick()
        cp42Show("holding-Buy")
        assertSame(book,model.state.value.ledger)
        fun save():Ledger{
            assertSame(model,ui.activity.model)
            val original = model.state.value.ledger
            ui.onNodeWithTag("portfolio-event-review").assertIsDisplayed().assertIsEnabled().performClick()
            assertSame(original, model.state.value.ledger)
            capture("cp46-review-" + original!!.portfolio(id)!!.events.size)
            ui.onNodeWithTag("portfolio-event-save").assertIsDisplayed().assertIsEnabled().performClick()
            ui.waitForIdle()
            awaitReviewCompletion(model)
            val status=model.state.value
            assertFalse("Portfolio event was rejected",status.portfolioError)
            assertEquals(Panel.PortfolioDetail,status.panel)
            ui.waitForIdle()
            val result=requireNotNull(model.state.value.ledger)
            assertEquals(book.balances,result.balances)
            assertEquals(book.entries,result.entries)
            return result
        }
        cp42Tap("holding-Buy")
        cp43Input("portfolio-event-units","100")
        cp43Input("portfolio-event-price","10000")
        cp43Input("portfolio-event-fee","2500")
        cp43Pinned("trade-cash-after")
        cp43Amount("trade-cash-after",s.money(before.cash-1002500L))
        cp42Show("portfolio-event-note")
        capture("cp43-buy")
        val bought=save()
        assertEquals(before.cash-1002500L,position(bought).cash)
        assertEquals(800L,position(bought).holdings.first{it.symbol=="BBCA"}.units)
        cp42Tap("holding-Sell")
        cp43Input("portfolio-event-units","100")
        cp43Input("portfolio-event-price","10000")
        cp43Input("portfolio-event-fee","2500")
        cp43Pinned("trade-cash-after")
        cp43Amount("trade-cash-after",s.money(before.cash-5000L))
        val sold=save()
        assertEquals(before.cash-5000L,position(sold).cash)
        assertEquals(700L,position(sold).holdings.first{it.symbol=="BBCA"}.units)
        assertEquals(book.portfolio(id)!!.events.size+2,sold.portfolio(id)!!.events.size)
        cp42Tap("portfolio-mark-BBCA")
        cp43Input("portfolio-event-price","10100")
        cp43Pinned("trade-cash-after")
        val marked=position(save())
        assertEquals(position(sold).cash,marked.cash)
        assertEquals(7070000L,marked.holdings.first{it.symbol=="BBCA"}.market)
        cp42Show("holding-price-date")
        ui.onNodeWithTag("holding-price-date").assertTextContains("15 Des 2026",substring=true)
        capture("cp43-marked")
    }

    @Test fun cp43ProjectionGoalBreakdownLossAndCancellation(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val s=Style(false,false)
        ui.runOnIdle{model.update{copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.InvestmentCalculator,dark=false)}}
        capture("cp43-calc")
        cp42Tap("projection-goal")
        cp43Input("target-value","2000000000")
        cp42Show("target-use")
        capture("cp43-target")
        cp42Tap("target-use")
        ui.onNodeWithTag("projection-seed-6").assertIsNotSelected()
        cp42Tap("projection-cancel")
        cp42Tap("projection-configure")
        ui.onNodeWithTag("projection-seed-6").assertIsSelected()
        cp43Input("projection-initial","10000000")
        cp43Input("projection-contribution","500000")
        cp42Tap("projection-step-1")
        cp42Tap("projection-term-5")
        cp43Input("projection-rate","-10")
        capture("cp43-rates")
        ui.onNodeWithTag("projection-results").assertIsEnabled().performClick()
        cp42Show("projection-chart-prev")
        ui.onNodeWithTag("projection-chart-next").assertIsNotEnabled()
        cp42Tap("projection-chart-prev")
        ui.onNodeWithTag("projection-chart-time").assertTextEquals("4 th")
        cp42Tap("projection-chart-next")
        ui.onNodeWithTag("projection-chart-time").assertTextEquals("5 th")
        cp42Show("projection-chart")
        ui.onNodeWithTag("projection-chart").performSemanticsAction(SemanticsActions.SetProgress){it(24f)}
        cp42Tap("projection-metric-0")
        ui.onNodeWithTag("projection-chart-time").assertTextEquals("2 th")
        cp42Show("projection-gain")
        val params=id.lajur.mobile.InvestmentProjectionParams(10000000.0,500000.0,5,-10.0,3.0)
        val point=id.lajur.mobile.projectInvestment(params)!!.points[24]
        cp43Amount("projection-paid",s.money(12000000L))
        cp43Amount("projection-gain",s.money(Math.round(point.nominal)-22000000L,true))
        cp42Show("projection-real")
        cp43Still("loss")
        cp42Tap("projection-configure")
        cp42Tap("projection-step-1")
        cp43Input("projection-rate","101")
        ui.onNodeWithTag("projection-results").assertIsNotEnabled()
        capture("cp43-rate-error")
        cp42Tap("projection-reset")
        ui.onNodeWithTag("projection-seed-6").assertIsSelected()
        androidBack()
        cp42Tap("projection-configure")
        cp42Tap("projection-step-1")
        ui.onNodeWithTag("projection-rate").assertTextContains("-10")
        cp42Tap("projection-reset")
        ui.onNodeWithTag("projection-results").performClick()
        cp42Show("projection-chart-time")
        ui.onNodeWithTag("projection-chart-time").assertTextEquals("10 th")
        ui.runOnIdle{model.update{copy(walletHidden=true)}}
        ui.onNodeWithTag("projection-chart").assertDoesNotExist()
        ui.onNodeWithTag("projection-goal").assertDoesNotExist()
        ui.onAllNodes(hasText("Rp",substring=true),useUnmergedTree=true).assertCountEquals(0)
        capture("cp43-private")
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp43LivingCostsChangeWithScenarioAndSavingsNeverPost(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val s=Style(true,false)
        val initial=FireDraft("120000000","0","48000000","5000000",returnPct="3",inflation="3")
        ui.runOnIdle{model.update{copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Fire,fireDraft=initial)}}
        ui.onNodeWithTag("fire-eta").assertTextEquals("18 th")
        ui.onNodeWithTag("fire-monthly").assertTextEquals(s.money(4000000))
        capture("cp43-regular")
        cp42Show("fire-target-Lean")
        ui.mainClock.autoAdvance=false
        try{
            ui.onNodeWithTag("fire-target-Lean").performClick()
            for(i in 0..16){
                if(i>0)ui.mainClock.advanceTimeBy(32)
                capture("motion-cp43-lean-"+(32*i).toString().padStart(3,'0'))
            }
        }finally{ui.mainClock.autoAdvance=true}
        ui.waitForIdle()
        ui.onNodeWithTag("fire-monthly").assertTextEquals(s.money(3000000))
        ui.onNodeWithTag("fire-eta").assertTextEquals("13 th")
        cp43Still("lean")
        cp42Tap("fire-target-Fat")
        ui.onNodeWithTag("fire-eta").assertTextEquals("28 th")
        ui.onNodeWithTag("fire-monthly").assertTextEquals(s.money(6000000))
        cp42Show("fire-compare-Fat")
        capture("cp43-fat")
        cp42Tap("fire-configure")
        cp43Input("fire-withdrawal","0")
        ui.onNodeWithTag("fire-results").assertIsNotEnabled()
        cp43Pinned("fire-error")
        capture("cp43-invalid")
        cp42Tap("fire-cancel")
        val selected=initial.copy(target=id.lajur.mobile.FireTarget.Fat)
        assertEquals(selected,model.state.value.fireDraft)
        cp42Tap("fire-configure")
        cp42Tap("fire-reset")
        assertEquals(book.fireDraft(),model.state.value.fireDraft)
        androidBack()
        assertEquals(selected,model.state.value.fireDraft)
        cp42Tap("fire-configure")
        cp42Show("fire-direction-1")
        // The invalid-rate screenshot only catches the top edge of these controls.
        for(i in 0..1){
            val bounds=ui.onNodeWithTag("fire-direction-$i").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            with(ui.density){
                assertTrue("Monthly flow option $i: $bounds",bounds.width>=48.dp.toPx() && bounds.height>=48.dp.toPx())
            }
        }
        capture("cp43-flow")
        cp42Tap("fire-direction-1")
        ui.onNodeWithTag("fire-results").assertIsEnabled().performClick()
        cp42Show("fire-eta")
        ui.onNodeWithTag("fire-eta").assertTextEquals("Belum tercapai dalam 50 tahun")
        capture("cp43-depleted")
        cp42Show("fire-chart")
        cp42Tap("fire-chart-prev")
        ui.onNodeWithTag("fire-chart-time").assertTextEquals("1 th")
        cp42Tap("fire-configure")
        cp42Tap("fire-history-details")
        cp42Tap("fire-month-"+book.months[1].month)
        assertEquals(Tab.Journal,model.state.value.tab)
        androidBack()
        cp42Show("fire-month-"+book.months[1].month)
        androidBack()
        cp42Tap("fire-cancel")
        ui.runOnIdle{model.update{copy(walletHidden=true)}}
        ui.onNodeWithTag("fire-chart").assertDoesNotExist()
        ui.onNodeWithTag("fire-configure").assertDoesNotExist()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp43EmptyAndDuplicateImportCannotChangeThePosition(){
        animationScale(0f)
        start()
        val model=ui.activity.model
        val original=model.state.value.ledger!!
        val id="example-prices"
        val day=original.asOf
        val book=original.savePortfolio(Portfolio(id,"Portofolio uji",events=listOf(
            PortfolioEvent("fund",PortfolioEventKind.Deposit,day.minusDays(1),100000L),
            PortfolioEvent("lot",PortfolioEventKind.Buy,day,symbol="TEST",units=10,price=5000))))
        ui.runOnIdle{model.update{copy(panel=Panel.PortfolioDetail,portfolioId=id,ledger=book,english=false,dark=false)}}
        cp42Tap("portfolio-tab-1")
        cp42Tap("asset-TEST")
        ui.onNodeWithTag("holding-unpriced").assertIsDisplayed()
        ui.onNodeWithTag("holding-price-date").assertDoesNotExist()
        ui.onNodeWithTag("asset-chart").assertDoesNotExist()
        capture("cp43-unpriced")
        androidBack()
        cp42Tap("portfolio-tab-0")
        cp42Tap("portfolio-import")
        val header="date,symbol,side,quantity,price\n"
        assertEquals(Panel.PortfolioImport,model.state.value.panel)
        ui.onNodeWithTag("import-use-text").assertIsDisplayed().performClick()
        fun read(text:String){
            ui.onNodeWithTag("portfolio-csv-paste").performScrollTo().performTextReplacement(text)
            ui.onNodeWithTag("portfolio-csv-read").assertIsDisplayed().assertIsEnabled().performClick()
            ui.waitForIdle()
            awaitReviewCompletion(model)
        }
        read(header)
        assertEquals(CsvIssue.Format,model.state.value.portfolioImport.issue)
        assertEquals(CsvStage.Upload,model.state.value.portfolioImport.stage)
        ui.onNodeWithText("CSV tidak valid",substring=true).performScrollTo().assertIsDisplayed()
        capture("cp43-empty")
        read(header+"$day,TEST,buy,10,5000")
        assertEquals(CsvStage.Map,model.state.value.portfolioImport.stage)
        ui.onNodeWithTag("portfolio-import-review").assertIsDisplayed().performClick()
        ui.waitForIdle()
        awaitReviewCompletion(model)
        assertEquals(CsvStage.Review,model.state.value.portfolioImport.stage)
        ui.onNodeWithTag("trade-feedback").assertTextContains("Semua transaksi sudah tercatat",substring=true)
        ui.onNodeWithTag("portfolio-import-commit").assertIsNotEnabled()
        assertTrue(model.state.value.portfolioImport.selected.isEmpty())
        capture("cp43-duplicate")
        androidBack()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp43ReachedAndZeroYearsHaveNoFalsePeriodSteps(){
        animationScale(0f)
        val book=startExampleBook()
        val model=ui.activity.model
        val draft=FireDraft("1200000000","0","48000000","0")
        ui.runOnIdle{model.update{copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Fire,fireDraft=draft,english=true,dark=false)}}
        ui.onNodeWithTag("fire-eta").assertTextEquals("Reached")
        ui.onNodeWithTag("fire-chart-prev").assertDoesNotExist()
        ui.onNodeWithTag("fire-chart-next").assertDoesNotExist()
        capture("cp43-reached")
        ui.runOnIdle{model.update{copy(report=ReportKind.InvestmentCalculator)}}
        cp42Tap("projection-configure")
        cp43Input("projection-initial","999999999999")
        cp42Tap("projection-step-1")
        cp43Input("projection-years","100")
        cp43Input("projection-rate","100")
        ui.onNodeWithTag("projection-results").assertIsNotEnabled()
        cp43Input("projection-years","0")
        ui.onNodeWithTag("projection-results").assertIsEnabled().performClick()
        ui.onNodeWithTag("projection-chart-prev").assertDoesNotExist()
        ui.onNodeWithTag("projection-chart-next").assertDoesNotExist()
        cp43Amount("projection-paid",Style(false,true).money(0))
        cp43Amount("projection-gain",Style(false,true).money(0,true))
        capture("cp43-zero")
        assertSame(book,model.state.value.ledger)
    }

    private fun cp42Show(tag:String){
        ui.waitUntil(15_000){ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        ui.waitForIdle()
    }
    private fun cp42Tap(tag:String){
        cp42Show(tag)
        ui.onNodeWithTag(tag).assertIsEnabled().performClick()
        ui.waitForIdle()
    }
    private fun cp42Still(scene:String){
        val folder=File(requireNotNull(System.getProperty("lajur.previews")))
        ui.mainClock.advanceTimeBy(1500)
        capture("cp42-idle-$scene")
        ui.mainClock.advanceTimeBy(1000)
        capture("cp42-still-$scene")
        assertArrayEquals(scene,File(folder,"cp42-idle-$scene.png").readBytes(),File(folder,"cp42-still-$scene.png").readBytes())
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp42SpendingComparesMatchedDaysAndReturnsFromBothMonths(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val month=book.months.first()
        val pairs=requireNotNull(book.compareSpending(month))
        val index=pairs.rows.indexOfFirst{it.current>0 && it.previous>0}
        val row=pairs.rows[index]
        ui.runOnIdle{model.update{copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Spending)}}
        capture("cp42-spending")
        cp42Tap("spending-compare")
        capture("cp42-compare")
        cp42Tap("spending-change-$index")
        cp42Show("spending-before")
        cp42Still("category")
        for(now in listOf(false,true)){
            cp42Tap(if(now)"spending-now" else "spending-before")
            val state=model.state.value
            assertEquals(Tab.Journal,state.tab)
            assertEquals(pairs.criteria(row.category,now),state.filters)
            val journal=book.journalResult(state.journalQuery(book))
            assertEquals(if(now)row.current else row.previous,journal.expense)
            assertEquals(0L,journal.income)
            if(!now){
                capture("cp42-category-source")
                cp42Tap("journal-report-back")
            }else androidBack()
            assertEquals(Panel.Report,model.state.value.panel)
            assertEquals(Tab.Analysis,model.state.value.tab)
            ui.onNodeWithTag("spending-compare").assertIsSelected()
            cp42Show("spending-now")
        }
        androidBack()
        ui.onNodeWithTag("spending-now").assertDoesNotExist()
        cp42Tap("spending-weeks")
        cp42Tap("spending-week-0")
        assertEquals(book.flowIntervals(month,7).first().criteria.copy(kind=Kind.Expense),model.state.value.filters)
        androidBack()
        ui.onNodeWithTag("spending-weeks").assertIsSelected()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp42CashFlowScopeMatchesJournalAndExportThenResets(){
        animationScale(0f)
        val book=startExampleBook()
        val model=ui.activity.model
        val month=book.months.first()
        val a=month.entries.first{it.isCashFlow && book.refundIndex.net(it).signed<0}.account
        ui.runOnIdle{model.update{copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.CashFlow,dark=false)}}
        capture("cp42-cash")
        for(kind in listOf(Kind.Income,Kind.Expense)){
            cp42Tap("cash-"+kind.name)
            val state=model.state.value
            assertEquals(JournalFilter(kind=kind,cashOnly=true,monthOnly=true),state.filters)
            val rows=book.journalResult(state.journalQuery(book))
            assertEquals(if(kind==Kind.Income)month.income else -month.expense,rows.net)
            androidBack()
        }
        cp42Tap("range-open")
        cp42Tap("range-backward")
        val prior=month.month.minusMonths(1)
        ui.onNodeWithTag("range-active-period").assertTextContains("1 Nov – 30 Nov 2026")
        cp42Tap("range-forward")
        cp42Tap("range-accounts")
        cp42Tap("range-account-"+a.id)
        cp42Tap("range-metric-Expense")
        capture("cp42-choices")
        cp42Tap("range-run")
        cp42Show("range-export")
        capture("cp42-filtered")
        cp42Tap("range-axes")
        cp42Tap("range-axis-Payment")
        cp42Show("range-row-0")
        capture("cp42-groups")
        val span=ReportSpan(prior.plusMonths(1).atDay(1),book.asOf,a.id)
        val r=book.rangeReport(span,PivotAxis.Payment)
        val line=r.rows.first{it.expense>0}
        cp42Tap("range-row-0")
        val session=model.state.value
        assertEquals(span.filterBy(PivotAxis.Payment,line.key).copy(kind=Kind.Expense),session.filters)
        assertEquals(line.expense,book.journalResult(session.journalQuery(book)).expense)
        androidBack()
        ui.onNodeWithTag("range-metric-Expense").assertIsSelected()
        cp42Tap("range-export")
        ui.onNodeWithTag("export-save").assertIsEnabled()
        val exporting=model.state.value
        assertTrue(exporting.journalExport)
        assertEquals(span.filter().copy(kind=Kind.Expense),exporting.filters)
        val selection=book.journalResult(exporting.journalQuery(book))
        assertEquals(r.expense,selection.expense)
        assertEquals(r.countFor(FlowMetric.Expense),selection.count)
        cp42Show("export-journal-dates")
        capture("cp42-export")
        androidBack()
        assertEquals(Tab.Journal,model.state.value.tab)
        assertNull(model.state.value.panel)
        capture("cp42-journal")
        androidBack()
        cp42Tap("range-axes")
        ui.onNodeWithTag("range-axis-Payment").assertIsSelected()
        cp42Tap("range-reset")
        ui.onNodeWithTag("range-net").assertDoesNotExist()
        ui.onNodeWithTag("range-metric-Net").assertIsSelected()
        cp42Tap("range-accounts")
        ui.onNodeWithTag("range-all").assertIsSelected()
        androidBack()
        capture("cp42-reset")
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp42ScrubStepExtremaDailyJournalAndPrivacy(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val days=book.months.first().points
        ui.runOnIdle{model.update{copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Trends)}}
        val chart=ui.onNodeWithTag("daily-chart")
        cp42Show("daily-chart")
        val s=Style(true,false)
        fun point(i:Int){
            val p=days[i]
            ui.onNodeWithTag("day-label").assertTextEquals(s.day(p.date)+" "+p.date.year)
            ui.onNodeWithTag("day-balance").assertTextEquals(s.money(p.value))
        }
        chart.performTouchInput{swipe(Offset(width-12f,center.y),Offset(5f,center.y),durationMillis=460)}
        point(0)
        ui.onNodeWithTag("day-prev").assertIsNotEnabled()
        cp42Tap("day-next")
        point(1)
        cp42Tap("day-prev")
        point(0)
        cp42Tap("trend-low")
        point(days.indices.minByOrNull{days[it].value}!!)
        cp42Tap("trend-high")
        point(days.indices.maxByOrNull{days[it].value}!!)
        chart.performSemanticsAction(SemanticsActions.SetProgress){it(5f)}
        point(5)
        cp42Still("trend")
        cp42Show("trend-mode-1")
        ui.mainClock.autoAdvance=false
        try{
            ui.onNodeWithTag("trend-mode-1").performClick()
            for(i in 0..16){
                if(i>0)ui.mainClock.advanceTimeBy(32)
                capture("motion-cp42-change-"+(32*i).toString().padStart(3,'0'))
            }
        }finally{ui.mainClock.autoAdvance=true}
        ui.waitForIdle()
        cp42Tap("trend-low")
        cp42Show("day-journal")
        capture("cp42-movement")
        val date=days.indices.minByOrNull{days[it].value-(days.getOrNull(it-1)?.value?:book.months.first().opening)}!!
        cp42Tap("day-journal")
        assertEquals(days[date].date,model.state.value.filters.from)
        assertEquals(days[date].date,model.state.value.filters.until)
        androidBack()
        ui.onNodeWithTag("trend-mode-1").assertIsSelected()
        cp42Tap("daily-history")
        ui.onNodeWithTag("day-journal").assertDoesNotExist()
        capture("cp42-history")
        cp42Tap("balance-day-0")
        androidBack()
        ui.onNodeWithTag("daily-history").assertIsSelected()
        androidBack()
        cp42Tap("trend-mode-0")
        point(0)
        ui.runOnIdle{model.update{copy(walletHidden=true)}}
        ui.onNodeWithTag("daily-chart").assertDoesNotExist()
        ui.onAllNodes(hasText("Rp",substring=true),useUnmergedTree=true).assertCountEquals(0)
        capture("cp42-hidden")
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp42SinglePointFlatEmptyAndNegativeMonthInEnglish(){
        animationScale(0f)
        val source=startExampleBook()
        val model=ui.activity.model
        val a=source.activeManual().first().copy(opening=-890123456789L,openingDate=null)
        val single=source.copy(asOf=source.asOf.withDayOfMonth(1),accounts=listOf(a),entries=emptyList(),refunds=emptyList(),planned=emptyList())
        ui.runOnIdle{model.update{copy(ledger=single,tab=Tab.Analysis,panel=Panel.Trend,dark=false,english=true)}}
        ui.onNodeWithTag("day-prev").assertIsNotEnabled()
        ui.onNodeWithTag("day-next").assertIsNotEnabled()
        ui.onNodeWithTag("day-journal").assertIsNotEnabled()
        ui.onNodeWithTag("trend-high").assertDoesNotExist()
        capture("cp42-one")
        val flat=single.copy(asOf=source.asOf)
        ui.runOnIdle{model.update{copy(ledger=flat)}}
        ui.onNodeWithTag("trend-caption").assertTextEquals("Same closing balance each day.")
        ui.onNodeWithTag("trend-low").assertDoesNotExist()
        capture("cp42-flat")
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.Spending)}}
        capture("cp42-spend-empty")
        cp42Tap("spending-compare")
        ui.onNodeWithText("No spending in either period.").assertExists()
        ui.runOnIdle{model.update{copy(report=ReportKind.CashFlow)}}
        ui.onNodeWithTag("flow-journal").assertDoesNotExist()
        ui.onNodeWithTag("cash-Income").assertIsNotEnabled()
        capture("cp42-empty")
        ui.runOnIdle{model.update{copy(panel=null)}}
        capture("cp42-analysis-empty")
    }

    @Test fun cp42GroupedAndAccountReportsKeepSourceWhenGoingBack(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        val month=book.months.first()
        ui.runOnIdle{model.update{copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Pivot)}}
        cp42Tap("pivot-Account")
        cp42Tap("pivot-row-0")
        cp42Show("pivot-journal")
        capture("cp42-pivot")
        ui.onNodeWithTag("pivot-journal").performTouchInput{down(center);cancel()}
        ui.waitForIdle()
        assertEquals(Panel.Report,model.state.value.panel)
        assertNull(model.state.value.reportReturn)
        cp42Tap("pivot-journal")
        val row=book.pivot(month,PivotAxis.Account).first()
        assertEquals(pivotFilter(PivotAxis.Account,row.key),model.state.value.filters)
        androidBack()
        ui.onNodeWithTag("pivot-Account").assertIsSelected()
        cp42Show("pivot-journal")
        ui.runOnIdle{model.update{copy(report=ReportKind.NetWorth)}}
        val a=month.entries.first().account
        cp42Show("worth-account-"+a.id)
        capture("cp42-worth")
        cp42Tap("worth-account-"+a.id)
        assertEquals(JournalFilter(accountId=a.id,from=month.month.atDay(1),until=book.asOf),model.state.value.filters)
        androidBack()
        assertEquals(ReportKind.NetWorth,model.state.value.report)
        ui.runOnIdle{model.update{copy(report=ReportKind.Contributions)}}
        cp42Tap("capital-quarterly")
        cp42Show("contrib-chart")
        capture("cp42-quarters")
        ui.runOnIdle{model.update{copy(walletHidden=true)}}
        ui.onNodeWithTag("contrib-chart").assertDoesNotExist()
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp42JournalRecreationKeepsReportAndDailyRowsScrollClear(){
        animationScale(1f)
        val book=startExampleBook()
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Trends)}}
        cp42Tap("daily-history")
        cp42Show("balance-day-10")
        val day=ui.onNodeWithTag("balance-day-6").assertIsDisplayed()
        day.assertHeightIsAtLeast(48.dp)
        capture("cp42-scrolled")
        cp42Tap("balance-day-0")
        val original=ui.activity
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        assertNotSame(original,ui.activity)
        assertSame(model,ui.activity.model)
        assertEquals(Tab.Journal,model.state.value.tab)
        cp42Tap("journal-report-back")
        assertEquals(ReportKind.Trends,model.state.value.report)
        ui.onNodeWithTag("daily-history").assertIsSelected()
        cp42Show("balance-day-0")
        assertSame(book,model.state.value.ledger)
    }

    private fun cp41Tap(tag:String){
        ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        ui.waitForIdle()
        ui.waitUntil(20_000){!ui.activity.model.state.value.saving}
        ui.waitForIdle()
    }

    private fun cp41Still(name:String){
        val files=File(requireNotNull(System.getProperty("lajur.previews")))
        ui.mainClock.advanceTimeBy(1200)
        capture("cp41-idle-$name")
        ui.mainClock.advanceTimeBy(1000)
        capture("cp41-still-$name")
        assertArrayEquals(name,File(files,"cp41-idle-$name.png").readBytes(),File(files,"cp41-still-$name.png").readBytes())
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp41PostponeCancelRestoreSkipPauseAndStop(){
        animationScale(1f)
        val source=startExampleBook()
        val model=ui.activity.model
        val bill=source.bills.first{it.name=="Internet rumah"}
        val due=requireNotNull(bill.due)
        val newDate=due.plusDays(2)
        fun current()=model.state.value.ledger!!.bills.single{it.id==bill.id}
        ui.runOnIdle{model.update{copy(panel=Panel.Bills)}}
        cp41Tap("bill-calendar")
        capture("cp41-agenda")
        cp41Tap("due-item-0")
        assertEquals(bill.id,model.state.value.selectedBillId)
        capture("cp41-open")
        ui.onNodeWithTag("bill-postpone").performScrollTo().assertIsDisplayed()
        ui.mainClock.autoAdvance=false
        try{
            ui.onNodeWithTag("bill-postpone").performClick()
            for(i in 0..16){
                if(i>0)ui.mainClock.advanceTimeBy(32)
                capture("motion-cp41-postpone-"+(32*i).toString().padStart(3,'0'))
            }
        }finally{ui.mainClock.autoAdvance=true}
        ui.waitForIdle()
        cp41Tap("postpone-date")
        ui.onNodeWithTag("postpone-date-"+due).assertIsNotEnabled()
        ui.onNodeWithTag("postpone-date-"+due.withDayOfMonth(due.lengthOfMonth())).performScrollTo()
        capture("cp41-calendar")
        cp41Tap("postpone-date-"+newDate)
        ui.onNodeWithTag("postpone-save").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("postpone-save").height>=48f)
        cp41Still("postpone")
        ui.onNodeWithTag("postpone-save").performTouchInput{down(center);cancel()}
        assertSame(source,model.state.value.ledger)
        androidBack()
        assertSame(source,model.state.value.ledger)
        cp41Tap("bill-postpone")
        cp41Tap("postpone-date")
        cp41Tap("postpone-date-"+newDate)
        cp41Tap("postpone-save")
        assertEquals(newDate,current().due)
        assertEquals(due,current().originalDue)
        assertEquals(bill.upcomingDates(2).last(),current().upcomingDates(2).last())
        ui.onNodeWithText("Ditunda ke").performScrollTo().assertIsDisplayed()
        capture("cp41-delayed")
        cp41Tap("bill-postpone")
        cp41Tap("postpone-restore")
        assertEquals(bill,current())
        cp41Tap("bill-skip")
        capture("cp41-skip")
        androidBack()
        assertEquals(bill,current())
        cp41Tap("bill-skip")
        cp41Tap("bill-confirm")
        assertEquals(BillPeriodStatus.Skipped,current().periods.last().status)
        cp41Tap("bill-tab-1")
        capture("cp41-history")
        val linked=source.paymentTimeline(bill).mapNotNull{it.entry?.id}
        val middle="bill-paid-"+linked[3]
        ui.onNodeWithTag(middle).performScrollTo().assertIsDisplayed()
        assertTrue(bounds(middle).height>=48f)
        capture("cp41-history-middle")
        ui.onNodeWithTag("bill-paid-"+linked.last()).performScrollTo().assertIsDisplayed()
        capture("cp41-receipts")
        cp41Tap("bill-tab-2")
        cp41Tap("bill-toggle")
        assertFalse(current().active)
        cp41Tap("bill-toggle")
        assertTrue(current().active)
        cp41Tap("bill-stop")
        cp41Tap("bill-stop-cancel")
        assertTrue(current().active)
        cp41Tap("bill-stop")
        ui.onNodeWithTag("bill-stop-confirm").performScrollTo()
        capture("cp41-stop")
        cp41Tap("bill-stop-confirm")
        assertTrue(current().stopped)
        assertEquals(source.entries,model.state.value.ledger!!.entries)
        assertEquals(source.balances,model.state.value.ledger!!.balances)
    }

    @Test fun cp41DuplicateRequiresReviewAndMatchKeepsCash(){
        val source=startExampleBook()
        val model=ui.activity.model
        val row=source.entries.first{it.signed<0 && source.optimizationEligible(it)}
        val b=Bill("match","Belanja",row.date,-row.signed,BillType.Bill,BillFrequency.Monthly,
            Kind.Expense,true,row.date,null,row.date.dayOfMonth,row.account.id,row.category.id)
        val before=source.copy(bills=listOf(b))
        ui.runOnIdle{model.update{copy(ledger=before,panel=Panel.BillDetail,selectedBillId=b.id,dark=false)}}
        cp41Tap("bill-pay")
        cp41Tap("bill-pay-record")
        ui.onNodeWithTag("bill-pay-confirm").assertIsNotEnabled()
        ui.onNodeWithTag("bill-not-duplicate").performScrollTo().assertIsOff()
        capture("cp41-duplicate")
        cp41Tap("bill-not-duplicate")
        ui.onNodeWithTag("bill-pay-confirm").assertIsEnabled()
        androidBack()
        assertSame(before,model.state.value.ledger)
        cp41Tap("bill-match")
        cp41Tap("bill-candidate-0")
        ui.onNodeWithTag("bill-match-confirm").performScrollTo()
        capture("cp41-match")
        ui.onNodeWithTag("bill-match-confirm").assertIsEnabled().performTouchInput { doubleClick() }
        ui.waitUntil(20_000){ui.runOnIdle{!model.state.value.saving}}
        ui.waitForIdle()
        val after=requireNotNull(model.state.value.ledger)
        assertEquals(before.entries,after.entries)
        assertEquals(before.balances,after.balances)
        assertEquals(before.billMatches(b).first().id,after.bills.single().periods.single().transactionId)
        cp41Tap("bill-tab-1")
        capture("cp41-matched")
    }

    @Test @Config(qualifiers="in-rID-w360dp-h800dp-port-night-mdpi")
    fun cp41RiskAndTrialOnlyAffectProjectedBalances(){
        val source=startExampleBook()
        val model=ui.activity.model
        val a=source.activeManual().first()
        val expense=Entry("cp41",source.asOf.plusDays(1),a,source.defaultCategory,"Perbaikan atap",
            -source.balances.getValue(a)-350000,"cash",null,isPlanned=true)
        val income=expense.copy(id="wage",signed=700000,note="Upah proyek",date=source.asOf.plusDays(2))
        val book=source.copy(planned=listOf(expense,income))
        ui.runOnIdle{model.update{copy(ledger=book,tab=Tab.Accounts)}}
        ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag("account-risk"))
        ui.onNodeWithTag("account-risk").performScrollTo()
        capture("cp41-risk")
        cp41Tap("account-risk")
        ui.onNodeWithTag("risk-trial-"+a.id).performScrollTo()
        // Bring the action above the bottom navigation before tapping.
        val list=ui.onNodeWithTag("workspace")
        list.performSemanticsAction(SemanticsActions.ScrollBy){it(0f,175f)}
        ui.waitForIdle()
        assertTrue(bounds("risk-trial-"+a.id).bottom<710f)
        capture("cp41-causes")
        cp41Tap("risk-trial-"+a.id)
        ui.onNodeWithTag("trial-result").performScrollTo().assertIsDisplayed()
        list.performSemanticsAction(SemanticsActions.ScrollBy){it(0f,125f)}
        ui.waitForIdle()
        capture("cp41-inline")
        cp41Tap("risk-trial-"+a.id)
        ui.runOnIdle{model.update{copy(panel=Panel.AccountDetail,selectedAccountId=a.id)}}
        cp41Tap("account-forecast")
        cp41Tap("trial-"+a.id)
        ui.onNodeWithTag("trial-result").performScrollTo()
        capture("cp41-short")
        cp41Tap("trial-date")
        cp41Tap("trial-date-"+income.date)
        ui.onNodeWithTag("trial-result").performScrollTo()
        ui.onNodeWithText("Saldo cukup pada semua tanggal rencana.").assertExists()
        cp41Still("covered")
        cp41Tap("trial-reset")
        ui.onNodeWithTag("trial-amount").performScrollTo().performTextReplacement("100000")
        ui.onNodeWithText("Saldo cukup pada semua tanggal rencana.").assertExists()
        assertSame(book,model.state.value.ledger)
        ui.runOnIdle{model.update{copy(walletHidden=true)}}
        ui.onNodeWithTag("trial-result").performScrollTo()
        capture("cp41-masked")
        ui.onAllNodes(hasText("Rp",substring=true),useUnmergedTree=true).assertCountEquals(0)
        androidBack()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp41DailyEnglishReducedMotionAndEmpty(){
        animationScale(0f)
        val book=startExampleBook().copy(bills=emptyList())
        val model=ui.activity.model
        ui.runOnIdle{model.update{copy(ledger=book,english=true,dark=false,panel=Panel.Bills)}}
        capture("cp41-empty")
        cp41Tap("bill-create")
        ui.onNodeWithTag("bill-name").performTextInput("Lunch")
        cp41Tap("bill-frequency")
        cp41Tap("bill-frequency-Daily")
        cp41Tap("bill-due")
        cp41Tap("bill-due-"+book.asOf)
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        ui.onNodeWithText("Lunch").assertExists()
        ui.onNodeWithTag("bill-save").assertIsEnabled()
        capture("cp41-daily")
        ui.onNodeWithTag("bill-category").performScrollTo().assertIsDisplayed()
        capture("cp41-category")
        ui.onNodeWithTag("bill-save").assertIsDisplayed().performClick()
        ui.waitUntil(20_000){ui.runOnIdle{!model.state.value.saving}}
        ui.waitForIdle()
        assertNull(model.state.value.billIssue)
        assertEquals(Panel.BillDetail,model.state.value.panel)
        assertEquals(BillFrequency.Daily,model.state.value.ledger!!.bills.single().frequency)
        cp41Tap("bill-pay")
        ui.onNodeWithTag("bill-pay-record").assertIsNotEnabled()
        capture("cp41-unknown")
        androidBack()
        androidBack()
        cp41Tap("bill-calendar")
        capture("cp41-daily-agenda")
        ui.onNodeWithTag("due-item-5").performScrollTo().assertIsDisplayed()
        capture("cp41-day-six")
        assertEquals(book.balances,model.state.value.ledger!!.balances)
    }

    @Test fun cp41BudgetAndRecurringShortfallsNeverPost(){
        val source=startExampleBook()
        val model=ui.activity.model
        val account=source.activeManual().first()
        val row=source.planned.first{it.signed<0 && it.isCashFlow}
        val plan=initialBudget(java.time.YearMonth.from(source.asOf)).copy(lines=listOf(
            BudgetLine("test","Transportasi",setOf(row.category.id),200000)))
        val due=source.asOf.plusDays(1)
        val b=Bill("rental","Sewa tempat",due,source.balances.getValue(account)+200000,BillType.Bill,
            BillFrequency.Monthly,Kind.Expense,true,source.asOf,null,due.dayOfMonth,account.id,row.category.id)
        val book=source.copy(bills=listOf(b),planned=listOf(row.copy(signed=-700000)),
            catalog=source.catalog.copy(budget=plan))
        ui.runOnIdle{model.update{copy(ledger=book,panel=Panel.Budget)}}
        cp41Tap("budget-pace")
        ui.onNodeWithTag("budget-outlook").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Kurang setelah rencana").assertIsDisplayed()
        capture("cp41-budget")
        ui.onNodeWithTag("budget-create").performScrollTo().assertIsDisplayed()
        capture("cp41-actions")
        androidBack()
        assertEquals(Panel.Budget,model.state.value.panel)
        ui.onNodeWithTag("budget-outlook").assertDoesNotExist()
        ui.runOnIdle{model.update{copy(panel=Panel.Bills)}}
        cp41Tap("bill-calendar")
        cp41Tap("bill-simulation")
        cp41Tap("simulate-"+account.id)
        capture("cp41-accounts")
        ui.onNodeWithText("Siapkan dana",substring=true).performScrollTo().assertIsDisplayed()
        capture("cp41-bill-short")
        assertEquals((-200000).toBigInteger(),book.projectBills(account,30,true).shortfall!!.closing)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun cp29BatchBackAlwaysVisibleAndKeepsSelectedRows(){
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        ui.runOnIdle{model.update{copy(english=false,dark=true,tab=Tab.Journal,panel=Panel.Batch)}}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        fun previous(){ui.onNodeWithTag("batch-edit-selection").assertIsDisplayed().performClick();ui.waitForIdle()}
        repeat(3){tap("batch-row-$it")}
        ui.onNodeWithTag("batch-next").performClick()
        tap("batch-totals")
        capture("cp29-batch-totals")
        ui.onNodeWithTag("batch-close-totals").assertIsDisplayed().performClick()
        tap("batch-AddTag")
        capture("cp29-batch-tag")
        tap("batch-target-0")
        ui.onNodeWithTag("batch-confirm").assertIsDisplayed()
        previous()
        ui.onNodeWithTag("batch-target-0").assertExists()
        previous()
        previous()
        repeat(3){ui.onNodeWithTag("batch-row-$it").assertIsOn()}
        assertSame(book,model.state.value.ledger)
    }

    @Test fun outsideWalletReviewCanBeCancelledAndUndone(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val row=book.entries.first{book.optimizationEligible(it)}
        ui.runOnIdle{model.update{copy(panel=Panel.Receipt,receipt=row,tab=Tab.Journal,english=false)}}
        fun hit(name:String){ui.onNodeWithTag(name).performScrollTo().performClick();ui.waitForIdle()}
        hit("outside-review")
        ui.onNodeWithTag("receipt-edit").assertDoesNotExist()
        ui.onNodeWithTag("receipt-delete").assertDoesNotExist()
        ui.onNodeWithTag("refund-preview").assertDoesNotExist()
        capture("cp29-outside")
        hit("outside-cancel")
        ui.onNodeWithTag("receipt-delete").assertExists()
        assertSame(book,model.state.value.ledger)
        hit("outside-review")
        hit("outside-apply")
        assertTrue(model.state.value.ledger!!.entries.single{it.id==row.id}.outsideWallet)
        hit("undo")
        assertSame(book,model.state.value.ledger)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h680dp-port-night-mdpi")
    fun balanceBreakdownOpensOnlyTheExternalTransferInItsMonth(){
        start()
        val model=ui.activity.model
        val sample=model.state.value.ledger!!
        val row=sample.entries.first{sample.optimizationEligible(it) && it.date>=sample.months.last().month.atDay(1)}
        val book=Session(ledger=sample,panel=Panel.Receipt,receipt=row).classifyOutside(sample,row).ledger!!
        val index=book.months.indexOfFirst{it.month==java.time.YearMonth.from(row.date)}
        val month=book.months[index]
        ui.runOnIdle{model.update{copy(ledger=book,panel=Panel.Report,report=ReportKind.CashFlow,offset=index)}}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().performClick();ui.waitForIdle()}
        tap("range-open")
        tap("range-run")
        ui.waitUntil(15000){ui.onAllNodesWithTag("range-net").fetchSemanticsNodes().isNotEmpty()}
        tap("range-balance")
        tap("range-outside")
        val current=model.state.value
        assertEquals(Tab.Journal,current.tab)
        assertEquals(ReportSpan(month.month.atDay(1),month.points.last().date).movements(RecordDetail.OutsideWallet),current.filters)
        assertEquals(mapOf(row.id to 0L),book.journalResult(current.journalQuery(book)).contributions)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h680dp-port-night-mdpi")
    fun cashFlowPresetAndDeltaFromTheSheetOpenTheExactJournalSlice(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val prefs=GeneralPrefs(payday=25)
        val chosen=ReportPreset.Three.select(book,prefs,null)!!
        val span=chosen.observed(book.asOf,null)!!
        val before=chosen.shift(false,book.asOf)!!.observed(book.asOf,null)!!
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.CashFlow,general=prefs)}}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        fun period(expected:ReportSpan){
            val s=Style(true,true)
            val year=if(expected.from.year!=expected.through.year)" "+expected.from.year else ""
            ui.onNodeWithTag("range-active-period").assertTextEquals(s.day(expected.from)+year+" – "+s.day(expected.through)+" "+expected.through.year)
        }
        tap("range-open")
        tap("range-periods")
        tap("period-choice-Three")
        period(span)
        ui.onNodeWithTag("range-forward").assertIsNotEnabled()
        tap("range-backward")
        period(before)
        tap("range-forward")
        period(span)
        tap("range-run")
        ui.waitUntil(15000){ui.onAllNodesWithTag("range-net").fetchSemanticsNodes().isNotEmpty()}
        tap("range-compare")
        tap("range-metric-Net")
        val current=book.rangeReport(span,PivotAxis.Category)
        val prior=book.rangeReport(span.prior()!!,PivotAxis.Category)
        val changes=current.changesSince(prior,FlowMetric.Net)
        val first=changes.first()
        val target=first.criteria(current)
        val criteria=target?:requireNotNull(first.criteria(prior))
        tap(if(target==null)"range-change-old-0" else "range-change-new-0")
        val session=model.state.value
        assertEquals(Tab.Journal,session.tab)
        assertEquals(criteria,session.filters)
        assertSame(book,session.ledger)
        val line=if(target==null)first.earlier else first.current
        assertEquals(requireNotNull(line).net,book.journalResult(session.journalQuery(book)).net)
    }

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h680dp-port-night-mdpi")
    fun archiveReviewCanCancelReactivateAndUndoOpeningChange(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val a=book.manualAccounts().first()
        ui.runOnIdle{model.update{copy(tab=Tab.Accounts,panel=Panel.AccountDetail,selectedAccountId=a.id)}}
        fun hit(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        fun confirm(){hit("account-revision-confirm");awaitReviewCompletion(model);assertFalse(model.state.value.saveFailed)}
        hit("account-manage")
        hit("account-archive")
        hit("account-revision-cancel")
        assertSame(book,model.state.value.ledger)
        hit("account-archive")
        confirm()
        assertTrue(model.state.value.ledger!!.isArchived(a.id))
        hit("account-manage")
        hit("account-archive")
        confirm()
        assertEquals(book,model.state.value.ledger)
        hit("account-manage")
        hit("opening-edit")
        ui.onNodeWithTag("opening-revise").performScrollTo().performTextReplacement("1234567")
        hit("opening-review")
        confirm()
        assertEquals(1234567L,kotlin.math.abs(model.state.value.ledger!!.accounts.single{it.id==a.id}.opening))
        hit("account-undo-adjustment")
        assertEquals(book,model.state.value.ledger)
    }

    @Test fun notificationReviewHideRestoreAndOpenKeepsExactTagWindow(){
        start()
        val model=ui.activity.model
        val sample=model.state.value.ledger!!
        val tag=sample.catalog.tags.first()
        val base=sample.copy(bills=emptyList(),catalog=sample.catalog.copy(goals=emptyList(),trackers=emptyList()))
        val book=base.simulate(base.begin().copy(key="notice-new",digits="35000",tagIds=setOf(tag.id)))
        val rule=TagAlert(tag.id,TagCadence.Immediate)
        ui.runOnIdle{model.update{copy(ledger=book,panel=Panel.Directory,tagAlerts=listOf(rule))}}
        ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag("notices-open"))
        ui.waitUntil(15000){ui.onAllNodes(hasTestTag("notices-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithTag("notices-open").performClick()
        fun tap(id:String){
            ui.onNodeWithTag("notice-list").performScrollToNode(hasTestTag(id))
            ui.onNodeWithTag(id).performClick()
            ui.waitForIdle()
        }
        tap("notice-read-all")
        assertEquals(NoticeState.Read,model.state.value.noticeMarks.single().state)
        tap("notice-hide-0")
        tap("notice-filter-Hidden")
        tap("notice-restore-0")
        tap("notice-filter-Unread")
        tap("notice-open-0")
        val after=model.state.value
        assertEquals(Tab.Journal,after.tab)
        assertEquals(NoticeState.Read,after.noticeMarks.single().state)
        assertEquals(book.evaluateTag(rule).ids,book.journalResult(after.journalQuery(book)).contributions.keys)
        assertSame(book,after.ledger)
    }

    // Same journal failure while each actual destination owns the window.
    // Test recovery from its own visible control, not by closing the sheet.
    private fun failedWritesUnderSheets(vararg routes:String){
        val fixture=RouteBooks()
        val activity=ui.activity
        val path=File(activity.cacheDir,"sheet-save-"+java.util.UUID.randomUUID())
        val secret=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        fun disk()=AtomicBookStore(android.util.AtomicFile(path),{secret},{error("no removal")})
        val initial=Session(ledger=fixture.book,english=false).committedBook()!!
        disk().save(initial)
        val writes=java.util.concurrent.atomic.AtomicInteger()
        val failing=object:BookStore by disk(){
            override fun save(book:LocalBook){
                if(writes.incrementAndGet()%2==1)throw java.io.IOException("synthetic write failure")
                disk().save(book)
            }
        }
        val model=ui.runOnIdle{
            LabModel(activity.application,BookGate().connect(failing)).also{owner->
                activity.setContent{androidx.compose.runtime.key(owner){LabApp(owner)}}
            }
        }
        try{
            ui.waitUntil(20000){ui.runOnIdle{model.storage.includes(model.state.value)}}
            assertEquals(10,routes.toSet().size)
            for((index,pattern) in routes.withIndex()){
                assertTrue(pattern,pattern in fixture.inventory)
                val before=disk().read()!!
                val prior=model.state.value.ledger!!
                val key="sheet-$index"
                val next=prior.simulate(prior.begin().copy(key=key,digits=(1000+index).toString()))
                val opened=Session(ledger=next,english=false,panel=Panel.RouteCheck)
                    .openInternalPath(fixture.concrete(pattern))
                assertNotNull(pattern,opened.panel)
                assertNotEquals(pattern,Panel.NotFound,opened.panel)
                assertNotEquals(pattern,Panel.RouteCheck,opened.panel)
                ui.runOnIdle{model.update{opened}}
                ui.waitUntil(20000){ui.runOnIdle{model.storage.state.value==DiskStatus.WriteFailed}}
                ui.onNodeWithTag("sheet-save-warning").assertIsDisplayed()
                assertEquals(pattern,before,disk().read())
                val pending=model.state.value
                assertSame(pattern,next,pending.ledger)
                ui.onNodeWithTag("sheet-save-retry").assertIsDisplayed().assertIsEnabled().performClick()
                ui.waitUntil(20000){ui.runOnIdle{model.storage.includes(model.state.value)}}
                ui.onNodeWithTag("sheet-save-warning").assertDoesNotExist()
                val restored=disk().read()!!.session()
                assertEquals(pattern,opened.panel,model.state.value.panel)
                assertEquals(pattern,pending.autoDraft,model.state.value.autoDraft)
                assertEquals(pattern,next,restored.ledger)
                assertEquals(pattern,1,restored.ledger!!.entries.count{it.id==key})
                assertEquals(pattern,2*(index+1),writes.get())
                restored.ledger!!.verifyBalances()
            }
        }finally{
            ui.runOnIdle{model.viewModelScope.cancel()}
            android.util.AtomicFile(path).delete()
        }
    }

    @Test fun saveFailureIsRecoverableInsideAccountAndAssetSheets()=failedWritesUnderSheets(
        "/account/:id","/accounts/inventory","/accounts/vehicles/:id","/loans","/loans/:id",
        "/investments","/portfolios/:portfolioId","/portfolios/:portfolioId/import-transactions","/venture","/venture/platforms")

    @Test fun saveFailureIsRecoverableInsideDealReportAndScheduleSheets()=failedWritesUnderSheets(
        "/venture/deals/:dealId","/analytics/trends-comparison","/analytics/cash-flow","/analytics/net-worth-history",
        "/analytics/fire","/analytics/net-worth-drivers","/analytics/investment-contributions","/analytics/pivot-report",
        "/analytics/investment-calculator","/planned/recurring-payments")

    @Test fun saveFailureIsRecoverableInsidePlanningAndJournalSheets()=failedWritesUnderSheets(
        "/planned/recurring-payments/:id","/planned/trackers","/planned/trackers/:id","/goals","/goals/:goalId",
        "/transactions/trash","/transaction-groups","/transactions/optimizations",
        "/transactions/optimizations/transfers","/transactions/optimizations/ai-categorization")

    @Test fun saveFailureIsRecoverableInsideRuleAndDirectorySheets()=failedWritesUnderSheets(
        "/transactions/optimizations/reconciliation","/transactions/automations","/transactions/automations/new",
        "/transactions/automations/:id","/settings/categories","/settings/tags","/settings/payees/manage",
        "/settings/payees/settings","/settings/payees/:id","/settings/accounts")

    @Test @Config(sdk=[36],qualifiers="in-rID-w320dp-h680dp-port-night-mdpi")
    fun trackerFiltersShowArchivedMatchesAndAllowAgainUsesLiveRule(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val row=book.entries.first{it.isCashFlow && !it.category.protected}
        val active=Tracker("focus","Kopi",null,null,null,setOf(row.category.id),"#112233",rejected=setOf(row.id))
        val manual=active.copy(id="manual",rulesEnabled=false,rejected=emptySet())
        val archived=manual.copy(id="old",status=TrackerStatus.Archived)
        val sample=book.copy(catalog=book.catalog.copy(trackers=listOf(active,manual,archived)))
        ui.runOnIdle{model.update{copy(panel=Panel.Trackers,ledger=sample)}}
        fun hit(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        hit("tracker-filters")
        hit("tracker-mode-Manual")
        ui.onNodeWithTag("tracker-focus").assertDoesNotExist()
        ui.onNodeWithTag("tracker-manual").assertExists()
        ui.onNodeWithTag("tracker-old").assertDoesNotExist()
        hit("tracker-archives")
        ui.onNodeWithTag("tracker-old").assertExists()
        ui.onNodeWithTag("tracker-manual").assertExists()
        hit("tracker-mode-Automatic")
        ui.onNodeWithTag("tracker-manual").assertDoesNotExist()
        ui.onNodeWithTag("tracker-old").assertDoesNotExist()
        hit("tracker-focus")
        hit("tracker-tab-2")
        hit("tracker-exclusions")
        hit("tracker-allow-"+row.id)
        awaitReviewCompletion(model)
        ui.onNodeWithTag("tracker-exclusions").assertDoesNotExist()
        val next=model.state.value.ledger!!
        val updated=next.catalog.trackers.single{it.id==active.id}
        assertTrue(row.id in updated.ruleLinks)
        assertFalse(row.id in updated.manualLinks)
        assertEquals(book.balances,next.balances)
        assertEquals(book.entries,next.entries)
    }

    @Test fun pivotSavedScopeCanBeReopenedAndRemovedFromReport(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val a=book.accounts.first()
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.Pivot,english=false)}}
        tap("range-open")
        tap("range-accounts")
        tap("range-account-"+a.id)
        tap("pivot-bookmarks")
        ui.onNodeWithTag("pivot-name").performScrollTo().performTextReplacement("Report X")
        tap("pivot-save")
        assertEquals(a.id,model.state.value.pivotBookmarks.single().account)
        ui.onNodeWithTag("range-all").assertDoesNotExist()
        tap("range-accounts")
        tap("range-all")
        tap("pivot-view-0")
        ui.waitUntil(15000){ui.onAllNodesWithTag("range-net").fetchSemanticsNodes().isNotEmpty()}
        tap("range-accounts")
        ui.onNodeWithTag("range-account-"+a.id).assertIsSelected()
        tap("pivot-delete-0")
        tap("pivot-confirm-0")
        assertTrue(model.state.value.pivotBookmarks.isEmpty())
        assertSame(book,model.state.value.ledger)
    }

    @Test fun changeSelectedPayeeModeViaReviewKeepsOthersAndPostedBalances(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val first=book.catalog.payees.first()
        ui.runOnIdle{model.update{copy(panel=Panel.PayeeDirectory)}}
        fun tap(tag:String){ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick();ui.waitForIdle()}
        tap("payee-batch")
        tap("payee-batch-mode-Off")
        tap("batch-payee-"+first.id)
        tap("payee-batch-review")
        assertSame(book,model.state.value.ledger)
        tap("payee-batch-apply")
        val after=model.state.value.ledger!!
        assertEquals(PayeeCategoryMode.Off,after.catalog.payee(first.id)!!.categoryMode)
        assertEquals(book.catalog.payees.drop(1),after.catalog.payees.drop(1))
        assertEquals(book.balances,after.balances)
    }

    private fun useReportControl(tag:String){
        ui.waitUntil(15_000){ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        ui.waitForIdle()
    }

    @Test fun fourReportBreakdownsOpenExactlyTheAmountsAndWindowsDisplayed(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        val month=book.months.first()
        val span=ReportSpan(month.month.atDay(1),month.points.last().date)
        val report=book.rangeReport(span,PivotAxis.Category)
        fun open(kind:ReportKind,section:String){
            ui.runOnIdle{model.update{copy(panel=Panel.Report,report=kind,offset=0,english=false)}}
            useReportControl("range-open")
            useReportControl("range-run")
            useReportControl(section)
        }
        fun checkJournal(expected:JournalFilter){
            val state=model.state.value
            assertEquals(Tab.Journal,state.tab)
            assertNull(state.panel)
            assertEquals(expected,state.filters)
            assertSame(book,state.ledger)
        }
        open(ReportKind.Trends,"trend-granularity")
        useReportControl("trend-width-3")
        ui.onNodeWithTag("trend-width-3").assertIsSelected()
        useReportControl("trend-group-"+span.from)
        checkJournal(span.filter())
        for(incoming in listOf(true,false)){
            open(ReportKind.CashFlow,"cash-distribution")
            val line=report.flowParts(incoming).first().first
            useReportControl("cash-side-"+incoming+"-0")
            checkJournal(span.filterBy(PivotAxis.Category,line.key).copy(kind=if(incoming)Kind.Income else Kind.Expense))
            val result=book.journalResult(model.state.value.journalQuery(book))
            assertEquals(if(incoming)line.income else 0L,result.income)
            assertEquals(if(incoming)0L else line.expense,result.expense)
        }
        open(ReportKind.NetWorth,"balance-path")
        useReportControl("balance-close-"+span.through)
        checkJournal(JournalFilter(from=span.from,until=span.through))
        open(ReportKind.Drivers,"balance-drivers")
        val first=book.balanceTrail(report).accounts.first().first
        useReportControl("driver-account-"+first.id)
        checkJournal(JournalFilter(from=span.from,until=span.through,accountId=first.id))
    }

    @Test fun inverseProjectionReplacesTheSeedOnlyAfterExplicitApply(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.InvestmentCalculator)}}
        useReportControl("projection-configure")
        ui.onNodeWithTag("projection-initial").performScrollTo().performTextReplacement("0")
        ui.onNodeWithTag("projection-seed-6").assertIsSelected()
        useReportControl("projection-step-2")
        useReportControl("target-solver")
        ui.onNodeWithTag("target-value").performScrollTo().performTextReplacement("12000000")
        useReportControl("target-use")
        val params=id.lajur.mobile.InvestmentProjectionParams(0.0,0.0,10,10.0,3.0)
        val amount=requireNotNull(params.requiredMonthly(12000000,false))
        ui.onNodeWithTag("projection-contribution").assertTextContains(amount.toString())
        ui.onNodeWithTag("projection-seed-6").assertIsNotSelected()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun fireShortHistoryUpdatesBothFieldsTogether(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!
        ui.runOnIdle{model.update{copy(panel=Panel.Report,report=ReportKind.Fire,fireDraft=null)}}
        useReportControl("fire-configure")
        useReportControl("fire-history")
        useReportControl("fire-lookback-3")
        ui.onNodeWithTag("fire-lookback-3").assertIsSelected()
        val seed=book.fireSeed(3)
        useReportControl("fire-use-cashflow")
        val draft=requireNotNull(model.state.value.fireDraft)
        assertEquals(requireNotNull(seed.annual).toString(),draft.annual)
        assertEquals(seed.contribution.toString(),draft.contribution)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun contributionWindowsControlDepositDetailsAndQuarterGrouping(){
        start()
        val model=ui.activity.model
        val book=model.state.value.ledger!!.savePortfolio(Portfolio("test-span","Span"))
        ui.runOnIdle{model.update{copy(ledger=book,panel=Panel.Report,report=ReportKind.Contributions,english=false)}}
        useReportControl("capital-period")
        useReportControl("capital-window-5")
        ui.onNodeWithTag("capital-window-5").assertIsSelected()
        useReportControl("capital-quarterly")
        ui.onNodeWithText("Rata-rata per triwulan termasuk periode parsial").assertExists()
        useReportControl("fund-window")
        ui.onNodeWithTag("fund-start").assertTextContains(book.asOf.minusMonths(4).withDayOfMonth(1).toString())
        useReportControl("capital-ytd")
        ui.onNodeWithTag("fund-start").assertTextContains(book.asOf.withDayOfYear(1).toString())
        assertSame(book,model.state.value.ledger)
    }
}
