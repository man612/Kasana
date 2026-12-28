package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

internal fun Style.payeeMode(mode:PayeeCategoryMode)=when(mode){
    PayeeCategoryMode.Enforce->invoke("Gunakan kategori penerima","Enforce payee category")
    PayeeCategoryMode.Hint->invoke("Saran saja","Hint only")
    PayeeCategoryMode.Off->invoke("Nonaktif","Off")
}
@Composable internal fun PayeeSettingsPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val prefs=ledger.catalog.payeeDetection
    if(session.panel==Panel.PayeeBulkConfirm){
        Confirmation(s("Terapkan ke semua penerima?","Apply to all payees?"),s("Mode baru berlaku untuk pencocokan impor berikutnya. Transaksi lama tidak berubah.","The mode affects future import matching. Existing transactions stay unchanged."),
            s("Batal","Cancel"),s("Terapkan","Apply"),"payee-bulk-confirm",!session.saving,session.payeeSettingsError,{model.update{back()}},
            intent=ActionIntent.Primary,symbol=LajurGlyph.Person,
            subject=s.payeeMode(session.payeeModeDraft)+" · "+ledger.catalog.payees.size+s(" penerima"," payees")){
            model.changePayeeSettings({bulkPayeeCategoryMode(session.payeeModeDraft)})
        }
        return
    }
    RevealItem(0){Card{
        Row(verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Label(s("Deteksi dari deskripsi","Detect from description"),15,true)
                Label(s("Impor CSV/OFX mencocokkan seluruh deskripsi dengan nama atau alias penerima yang sudah ada.","CSV/OFX imports match the entire description to an existing payee name or alias."),12,color=s.muted)
            }
            SmallToggle(prefs.description,!session.saving,"payee-description-toggle",s("Deteksi dari deskripsi","Detect from description")){model.changePayeeSettings({setPayeeDescription(!prefs.description)})}
        }
        Label(s("Tidak membuat penerima baru secara otomatis atau mengirim data ke AI.","Does not create payees automatically or send data to AI."),12,color=s.muted)
    }}
    RevealItem(1){Card{
        PanelHeading(LajurGlyph.Group,s("Mode kategori massal","Bulk category mode"),ledger.catalog.payees.size.toString()+s(" penerima"," payees"))
        PayeeCategoryMode.entries.forEach{m->
            CatalogRow(s.payeeMode(m),mode=RowMode.Radio(session.payeeModeDraft==m),modifier=Modifier.testTag("payee-mode-"+m.name),open={model.update{copy(payeeModeDraft=m)}})
        }
        Label(when(session.payeeModeDraft){
            PayeeCategoryMode.Enforce->s("Gunakan kategori bawaan penerima hanya jika penggantian kategori diizinkan saat impor.","Use the payee default category only if category replacement is allowed on import.")
            PayeeCategoryMode.Hint->s("Tampilkan kategori sebagai saran di review; pilihan pemetaan tetap dipakai.","Show a review suggestion; keep the selected mapping.")
            PayeeCategoryMode.Off->s("Jangan menyarankan atau mengganti kategori berdasarkan penerima.","Do not suggest or replace categories by payee.")
        },12,color=s.muted)
        Action(s("Terapkan ke semua","Apply to all"),Modifier.fillMaxWidth().testTag("payee-bulk"),true,!session.saving&&ledger.catalog.payees.isNotEmpty()){
            model.update{copy(panel=Panel.PayeeBulkConfirm,payeeSettingsError=false)}
        }
    }}
    RevealItem(2){Card{
        PanelHeading(LajurGlyph.List,s("Nama yang diabaikan","Ignored names"),prefs.ignored.size.toString())
        Label(s("Cegah kecocokan otomatis pada nama berikut; penerima dan catatan lama tetap utuh.","Prevent automatic matches on these names; existing payees and records remain intact."),12,color=s.muted)
        var raw by remember{mutableStateOf("")}
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Box(Modifier.weight(1f)){Field(raw,s("Nama / alias","Name / alias"),"payee-ignore-name"){raw=it.take(200)}}
            Action(s("Tambah","Add"),Modifier.testTag("payee-ignore-add"),true,raw.isNotBlank()&&!session.saving){
                val pending=raw;model.changePayeeSettings({ignorePayeeName(pending)});raw=""
            }
        }
        if(prefs.ignored.isEmpty())Label(s("Belum ada nama yang diabaikan","No ignored names"),13,color=s.muted)
        prefs.ignored.entries.sortedBy{it.key}.take(500).forEach{(id,name)->
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Column(Modifier.weight(1f)){Label(name,14,true);if(id!=name)Label(id,12,color=s.muted)}
                IntentAction(s("Hapus","Remove"),Modifier.testTag("payee-ignore-remove-"+id),ActionIntent.Destructive,true){model.changePayeeSettings({unignorePayeeName(id)})}
            }
        }
        if(session.payeeSettingsError)Label(s("Nama duplikat atau perubahan tidak valid.","Duplicate name or invalid change."),13,color=s.red)
    }}
    Label(s("Promosi penerima baru dan ekstraksi AI server belum terhubung.","New-payee promotion and server AI extraction are not connected."),12,color=s.muted)
}
