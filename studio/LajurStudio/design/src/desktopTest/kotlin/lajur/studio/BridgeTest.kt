package lajur.studio

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.*
import id.lajur.mobile.*
import lajur.kit.LocalLajur
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class BridgeTest {
    @Test fun contractScope(){
        var taps=0
        var selection=-1
        var stock=0
        var header=0
        var footer=0
        var size=0
        var beyond=0
        val adapter=StudioAdapter(metrics=UiMetrics(fieldHeight=60.dp),motion=UiMotion(durationScale=0f))
        val scene=ImageComposeScene(360,640,Density(1f)){
            val outer=LocalLajurUi.current
            beyond=outer.metrics.fieldHeight.value.toInt()
            WithLajurStudio(adapter,StudioTheme(),false){
                val ui=LocalLajurUi.current
                assertSame(adapter,ui)
                assertTrue(LocalLajur.current.reduced)
                assertEquals(60.dp,LocalStudio.current.fieldHeight)
                ui.Form(FormVariant.Vehicle,Modifier.fillMaxWidth(),0.dp,
                    header={ SideEffect {header=1} },
                    body={
                        ui.Action("Simpan",Modifier.fillMaxWidth().onSizeChanged{size=it.height},
                            ButtonIntent.Primary,ButtonVariant.Compact,true,{taps++},null){stock++}
                        ui.Action("Hapus",Modifier.fillMaxWidth(),ButtonIntent.Destructive,
                            ButtonVariant.Standard,false,{taps+=100},null){stock++}
                        ui.Segments(listOf("BCA","Mandiri","Tunai"),0,{"bank-$it"},{it!=1},{selection=it}){stock++}
                        ui.Card(UiPart.FormCard,Modifier,{error("Vehicle fallback lost")}) {SideEffect{stock=1}}
                    },
                    footer={SideEffect{footer=1}})
            }
        }
        try{
            var time=0L
            fun render(){scene.render(time);time+=25_000_000}
            repeat(4){render()}
            fun tap(x:Int,y:Int){
                for(kind in listOf(PointerEventType.Press,PointerEventType.Release)){
                    scene.sendPointerEvent(kind,Offset(x.toFloat(),y.toFloat()),type=PointerType.Touch,timeMillis=time/1_000_000)
                    render()
                }
            }
            assertEquals(52,beyond)
            assertEquals(60,size)
            assertEquals(1,header);assertEquals(1,footer);assertEquals(1,stock)
            tap(110,30);tap(110,85)
            assertEquals(1,taps)
            tap(170,140);assertEquals(-1,selection)
            tap(300,140);assertEquals(2,selection)
        }finally{scene.close()}
    }
    @Test fun motionAndPrivacy(){
        val adapter=StudioAdapter(allowBackdrop=false)
        val tokens=adapter.studioTokens(StudioTheme(blurAvailable=true))
        assertFalse(tokens.blurAvailable)
        assertEquals(UiSpacing.inset,tokens.inset)
        assertEquals(UiSpacing.rowHeight,tokens.row)
        assertEquals(UiSpacing.cardRadius,tokens.radius)
        assertEquals(56.dp,tokens.actionHeight)
    }
}
