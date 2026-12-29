package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

// The dashboard has no accessibility tree while a sheet is open. Keep
// failures visible above the scroll viewport without replacing the editor.
// Result pages that already explain retries own their original controls.
@Composable internal fun SheetSaveWarning(model:LabModel,session:Session){
    val status by model.storage.state.collectAsStateWithLifecycle()
    val s=style
    val text=when(status){
        DiskStatus.WriteFailed->s("Belum tersimpan di HP","Unsaved on device")
        DiskStatus.Changed->s("Salinan berubah. Simpan otomatis berhenti.","Device copy changed. Autosave stopped.")
        DiskStatus.DeleteFailed->s("Salinan lama masih ada. Simpan otomatis berhenti.","Previous copy remains. Autosave stopped.")
        DiskStatus.ReadFailed->s("Buku tidak terbaca. Sesi sementara.","Unreadable book. Temporary session.")
        else->return
    }
    if(session.panel==Panel.General ||
        session.panel==Panel.Budget && (status==DiskStatus.WriteFailed || status==DiskStatus.Changed) ||
        session.panel==Panel.RegisterImport && session.register.result!=null ||
        session.panel==Panel.CsvImport && session.csv.stage==CsvStage.Done ||
        session.panel==Panel.PortfolioImport && session.portfolioImport.stage==CsvStage.Done)return
    val arrival = rememberReveal(status, Motion.FilterChipDuration)
    Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget).testTag("sheet-save-warning")
        .revealAt(arrival, 0, travel = 4f, initialAlpha = .85f)
        .semantics{liveRegion=LiveRegionMode.Polite}
        .background(s.red.copy(.085f),RoundedCornerShape(16.dp))
        .padding(horizontal=9.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
        Label(text,13,true,s.red,Modifier.weight(1f))
        if(status==DiskStatus.WriteFailed){
            Action(s("Coba lagi","Retry save"),Modifier.testTag("sheet-save-retry"),enabled=!session.saving){
                if(model.state.value===session && model.storage.state.value==DiskStatus.WriteFailed)
                    model.storage.enable()
            }
        }
    }
}
