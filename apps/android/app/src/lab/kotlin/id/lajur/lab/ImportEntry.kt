package id.lajur.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

// The document is illustrative. Its format and limits are always real text.
@Composable internal fun ImportDocument(title:String,detail:String) {
    val s=style
    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(14.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Canvas(Modifier.size(52.dp).background(s.green.copy(alpha=.11f),RoundedCornerShape(16.dp)).padding(10.dp)) {
            val u=size.width/32
            val page=Path().apply {
                moveTo(5*u,5*u);quadraticTo(5*u,2*u,8*u,2*u);lineTo(19*u,2*u)
                lineTo(27*u,10*u);lineTo(27*u,27*u);quadraticTo(27*u,30*u,24*u,30*u)
                lineTo(8*u,30*u);quadraticTo(5*u,30*u,5*u,27*u);close()
            }
            drawPath(page,s.green,style=Stroke(1.7f*u))
            fun line(x:Int,y:Int,toX:Int,toY:Int)=drawLine(s.green,Offset(x*u,y*u),Offset(toX*u,toY*u),1.65f*u,StrokeCap.Round)
            line(19,3,19,10);line(19,10,26,10)
            for(y in listOf(15,20,25)){line(10,y,12,y);line(16,y,22,y)}
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Label(title,17,true)
            Label(detail,12,color=s.muted)
        }
    }
}

// Keep file information readable separately from the decorative paper stack.
// Compact and paste modes reserve space for the controls and the keyboard.
@Composable private fun RegisterIntro(title:String,manual:Boolean,characters:Int) {
    val s=style
    val compact=LocalDensity.current.fontScale>=1.5f
    if(compact){
        Label("Register · CSV / TSV",12,true,color=s.muted,
            modifier=Modifier.testTag("register-compact-source").semantics{heading()})
        return
    }
    if(manual){
        ValuePair(characters.toString()+" / "+TRADE_PASTE_LIMIT,Modifier.testTag("register-paste-count"),ink=s.muted){
            Label(s("Teks dengan judul kolom","Text with headers"),14,true)
        }
        return
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.sheetCard)
        .padding(start=18.dp,end=12.dp,top=14.dp,bottom=14.dp),
        horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Label("Register · CSV / TSV",12,true,color=s.green)
            Label(title,18,true,modifier=Modifier.semantics{heading()})
            Label(s("2.000 baris · Maks. 2 MiB","2,000 rows · Up to 2 MiB"),12,color=s.muted)
        }
        Canvas(Modifier.size(72.dp)){
            val u=size.width/72f
            fun page(x:Float,y:Float,w:Float,h:Float,c:androidx.compose.ui.graphics.Color){
                drawRoundRect(c,Offset(x*u,y*u),androidx.compose.ui.geometry.Size(w*u,h*u),
                    androidx.compose.ui.geometry.CornerRadius(6*u))
            }
            rotate(12f){
                page(23f,7f,40f,53f,s.green.copy(.38f))
            }
            rotate(-9f){
                page(9f,9f,43f,55f,if(s.dark)androidx.compose.ui.graphics.Color(0xff2e9666)else s.green)
                page(14f,6f,43f,54f,androidx.compose.ui.graphics.Color(0xffedf9f3))
                val ink=androidx.compose.ui.graphics.Color(0xff167855)
                fun bar(x:Int,y:Int,length:Int,color:androidx.compose.ui.graphics.Color){
                    drawLine(color,Offset(x*u,y*u),Offset((x+length)*u,y*u),2.6f*u,StrokeCap.Round)
                }
                bar(22,15,15,ink)
                bar(22,21,26,ink.copy(.25f))
                for(i in 0..3){
                    val y=29+i*7
                    drawCircle(ink.copy(.68f),1.6f*u,Offset(22*u,y*u))
                    bar(27,y,if(i==1)6 else 9,ink.copy(.35f))
                    bar(43,y,5,ink)
                }
            }
            val center=Offset(54*u,52*u)
            drawCircle(s.sheetCard,14*u,center)
            drawCircle(s.green,11.5f*u,center)
            fun stroke(a:Int,b:Int,c:Int,d:Int)=drawLine(if(s.dark)s.canvas else androidx.compose.ui.graphics.Color.White,
                Offset(a*u,b*u),Offset(c*u,d*u),2f*u,StrokeCap.Round)
            stroke(54,46,54,56)
            stroke(50,52,54,56)
            stroke(54,56,58,52)
        }
    }
}

@Composable internal fun ImportNotes(text:String) {
    var open by remember(text){mutableStateOf(false)}
    val s=style
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("import-notes")
            .semantics { stateDescription=if(open)s("Terbuka","Expanded") else s("Tertutup","Collapsed") }
            .motionClick(role=Role.Button){open=!open},verticalAlignment=Alignment.CenterVertically) {
            Label(if(open)s("Tutup panduan","Hide guide")else s("Panduan file","File guide"),13,true,
                modifier=Modifier.weight(1f))
            Label(if(open)"−" else "+",19,color=s.muted,modifier=Modifier.padding(horizontal=10.dp).clearAndSetSemantics{})
        }
        if(open)Label(text,13,color=s.muted,modifier=Modifier.testTag("import-guide"))
    }
}

@Composable internal fun ImportSelection(labels:List<String>,tags:List<String>,active:Int,enabled:Boolean,
    spoken:List<String> = labels,source:Boolean=false,select:(Int)->Unit) {
    val s=style
    @Composable fun Option(i:Int,modifier:Modifier){
        val checked=active==i
        Box(modifier.heightIn(min=48.dp).clip(RoundedCornerShape(12.dp))
            .background(when{
                !checked->androidx.compose.ui.graphics.Color.Transparent
                source->if(s.dark)androidx.compose.ui.graphics.Color(0xff404044) else s.card
                else->s.text
            })
            .testTag(tags[i]).motionSelect(checked,enabled,Role.RadioButton){select(i)}
            .semantics{if(spoken[i]!=labels[i])contentDescription=spoken[i]}
            .padding(horizontal=8.dp,vertical=8.dp),contentAlignment=Alignment.Center){
            Label(labels[i],13,checked || !source,if(checked && !source)s.actionText else s.text)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup().background(s.field,RoundedCornerShape(16.dp)).padding(4.dp)){
        if(fitsEntryRow(labels,13,(maxWidth.value-4)/2-16)){
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                Option(0,Modifier.weight(1f))
                Option(1,Modifier.weight(1f))
            }
        }else Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
            Option(0,Modifier.fillMaxWidth())
            Option(1,Modifier.fillMaxWidth())
        }
    }
}

// Dates stay comparable in a single list. Display the component order in
// words next to the example, even when assistive technology is disabled.
@Composable internal fun RegisterDateOptions(choice:CsvDateOrder?,enabled:Boolean,select:(CsvDateOrder)->Unit){
    val s=style
    val dates=listOf(CsvDateOrder.DayFirst to "31/12/2026",CsvDateOrder.MonthFirst to "12/31/2026")
    Column(Modifier.fillMaxWidth().selectableGroup().clip(RoundedCornerShape(18.dp)).background(s.sheetCard)){
        dates.forEachIndexed { index,(order,example)->
            val selected=choice==order
            if(index>0)Box(Modifier.padding(start=46.dp,end=14.dp).fillMaxWidth().height(1.dp).background(s.muted.copy(alpha=.16f)))
            Row(Modifier.fillMaxWidth().heightIn(min=52.dp).testTag("date-order-"+order.name)
                .motionSelect(selected,enabled,Role.RadioButton){select(order)}
                .padding(horizontal=14.dp,vertical=9.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Canvas(Modifier.size(20.dp)){
                    val unit=size.width/20f
                    drawCircle(if(selected)s.green else s.muted,9f*unit,style=Stroke(1.6f*unit))
                    if(selected)drawCircle(s.green,5.5f*unit)
                }
                val title=if(index==0)s("Hari dulu","Day first") else s("Bulan dulu","Month first")
                val ink=if(selected)s.green else s.muted
                if(LocalDensity.current.fontScale>=1.5f)Column(Modifier.weight(1f)){
                    Label(title,14,selected)
                    Label(example,13,true,ink)
                } else ValuePair(example,Modifier.weight(1f),ink=ink,size=14){Label(title,14,selected)}
            }
        }
    }
}

internal class ImportDraft {
    var manual by mutableStateOf(false)
    var paste by mutableStateOf(CsvPaste(TRADE_PASTE_LIMIT))
}

// Never render a second, disabled submit button next to the file picker.
// Pasted text only lives in this composition and survives a change of method.
@Composable internal fun ImportEntry(session:Session,model:LabModel,title:String,detail:String,guide:String,
    hint:String,pickTag:String,pasteTag:String,readTag:String,review:(String)->Unit,
    allowTsv:Boolean=false,draft:ImportDraft?=null,options:@Composable ()->Unit={},error:@Composable ()->Unit) {
    val s=style
    val input=draft?:remember(title){ImportDraft()}
    val manual=input.manual
    val paste=input.paste
    val reading=session.readingImport!=null
    val compact=allowTsv && LocalDensity.current.fontScale>=1.5f
    ImportChoiceForm({
        if(allowTsv)RegisterIntro(title,manual,paste.text.length)
        else ImportDocument(title,detail)
        if(!reading){
            val full=listOf(s("Dari file","From file"),if(allowTsv)s("Tempel teks","Paste text")else s("Tempel CSV","Paste CSV"))
            ImportSelection(if(compact)listOf("File",s("Tempel","Paste"))else full,
                listOf("import-use-file","import-use-text"),if(manual)1 else 0,!session.saving,spoken=full,source=true){i->
                input.manual=i==1
                model.update{
                    if(panel==Panel.RegisterImport)copy(register=register.copy(issue=null),documentBusy=false,documentTimedOut=false)
                    else copy(portfolioImport=portfolioImport.copy(issue=null),documentBusy=false,documentTimedOut=false)
                }
            }
            options()
            if(manual){
                MultilineField(paste.text,hint,pasteTag){next->
                    if(!session.saving){
                        input.paste=input.paste.edit(next)
                        if(session.panel==Panel.RegisterImport && session.register.issue!=null)
                            model.update{copy(register=register.copy(issue=null))}
                        if(session.panel==Panel.PortfolioImport && session.portfolioImport.issue!=null)
                            model.update{copy(portfolioImport=portfolioImport.copy(issue=null))}
                    }
                }
                CsvPasteProblem(paste)
            }
            ImportNotes(guide)
            error()
        }
    },{
        if(manual && !reading){
            Action(s("Periksa data","Review data"),Modifier.fillMaxWidth().testTag(readTag),
                true,paste.ready&&!session.saving){review(paste.text)}
        }else DocumentAction(session,model,if(allowTsv)s("Pilih file transaksi","Choose transaction file")else s("Pilih file CSV","Choose CSV file"),pickTag,true)
    })
}

// Importing into the current session and publishing the encrypted copy
// are separate operations. The dashboard is inaccessible behind a modal.
@Composable internal fun ImportStorageNotice(session:Session,model:LabModel) {
    val disk by model.storage.state.collectAsStateWithLifecycle()
    if(disk==DiskStatus.Off && !session.startedEmpty)return
    val s=style
    if(disk==DiskStatus.Off){
        Label(s("Sesi sementara · Tidak disimpan di HP","Temporary session · Not saved on device"),
            13,color=s.muted,modifier=Modifier.testTag("import-temporary"))
        return
    }
    val publication by model.storage.publication.collectAsStateWithLifecycle()
    val verified=remember(disk,publication,session,model){
        disk==DiskStatus.Saved && model.storage.includes(session)
    }
    val retry=disk==DiskStatus.WriteFailed
    val saving=disk==DiskStatus.Saving || (disk==DiskStatus.Saved && !verified)
    if(verified || saving){
        Label(if(verified)s("Tersimpan di HP","Saved on this device")else s("Menyimpan di HP…","Saving on device…"),
            13,true,color=if(verified)s.green else s.muted,
            modifier=Modifier.testTag(if(verified)"import-stored" else "import-storing")
                .semantics{liveRegion=LiveRegionMode.Polite})
        return
    }
    Card(Modifier.testTag("import-storage-warning").semantics{liveRegion=LiveRegionMode.Polite}){
        Label(if(retry)s("Belum tersimpan di HP","Not saved on this device")else
            s("Penyimpanan terhenti","Saving paused"),15,true)
        Label(if(retry)s("Data sudah masuk ke sesi ini. Coba simpan lagi tanpa mengimpor ulang.",
            "Entries are in this session. Retry saving without importing again.")else
            s("Salinan di HP belum bisa dipastikan. Perubahan tetap di sesi ini.",
                "Device copy unverified. Changes remain in this session."),13,color=s.muted)
        if(retry)Action(s("Coba simpan lagi","Retry save"),Modifier.fillMaxWidth().testTag("import-storage-retry")){
            if(model.state.value===session && model.storage.state.value==DiskStatus.WriteFailed)model.storage.enable()
        }
    }
}
