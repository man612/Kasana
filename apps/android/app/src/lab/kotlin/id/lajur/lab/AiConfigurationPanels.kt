package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.*

private fun AiProvider.displayName()=when(this){
    AiProvider.OpenAi->"OpenAI"
    AiProvider.Anthropic->"Anthropic"
    AiProvider.Google->"Google"
    AiProvider.Custom->"Custom"
}
private fun Style.featureName(feature:AiFeature)=when(feature){
    AiFeature.Categorization->invoke("Kategorisasi transaksi","Transaction categorization")
    AiFeature.StatementParsing->invoke("Baca mutasi rekening","Statement parsing")
    AiFeature.InvestmentParsing->invoke("Baca transaksi investasi","Investment transaction parsing")
    AiFeature.ReceiptParsing->invoke("Baca struk","Receipt parsing")
    AiFeature.TrackerMatching->invoke("Cocokkan pelacak","Tracker matching")
    AiFeature.TransferMatching->invoke("Cocokkan transfer","Transfer matching")
}
private fun Style.resolutionName(result:AiResolution):String=when(result){
    is AiResolution.Configured->result.profile.name+
        if(result.profile.health==AiHealth.Invalid)invoke(" · perlu dicoba ulang"," · retry needed")else ""
    is AiResolution.Default->result.profile.name
    is AiResolution.AllConnectionsDown->invoke("Diblokir: semua koneksi pribadi gagal","Blocked: all private connections down")
    AiResolution.ConfiguredServer,AiResolution.ServerDefault->invoke("Model server","Server model")
    AiResolution.Unserved->invoke("Belum ada model tersedia","No model available")
}

@Composable internal fun AiModelsPanel(session:Session,model:LabModel){
    val s=style
    val config=session.aiConfiguration
    var editing by remember{mutableStateOf(false)}
    var editId by remember{mutableStateOf<String?>(null)}
    var name by remember{mutableStateOf("")}
    var provider by remember{mutableStateOf(AiProvider.OpenAi)}
    var modelName by remember{mutableStateOf("")}
    var duplicateId by remember{mutableStateOf<String?>(null)}
    var deleting by remember{mutableStateOf<String?>(null)}
    var issue by remember{mutableStateOf(false)}
    fun draft(profile:AiProfile?=null,duplicate:Boolean=false){
        editing=true;editId=if(duplicate)null else profile?.id;duplicateId=if(duplicate)profile?.id else null
        name=if(duplicate)"" else profile?.name.orEmpty();provider=profile?.provider?:AiProvider.OpenAi
        modelName=profile?.model.orEmpty();deleting=null;issue=false
    }
    fun change(block:AiConfiguration.()->AiConfiguration?){
        model.update{val next=aiConfiguration.block();issue=next==null;if(next==null)this else copy(aiConfiguration=next)}
    }
    Card{
        PanelHeading(LajurGlyph.Spark,s("Model AI · konfigurasi uji","AI models · test configuration"))
        Label(s("Hanya nama dan model contoh. Tidak memasukkan API key, URL provider atau data finansial. Tidak ada uji jaringan.","Sample names and models only. No API keys, provider URLs or financial data. No network test."),12,color=s.muted)
        Label(s("${config.profiles.size} dari 20 profil"," ${config.profiles.size} of 20 profiles"),13,color=s.muted)
        if(!editing)Action(s("Tambah profil uji","Add test profile"),Modifier.fillMaxWidth().testTag("ai-profile-add"),primary=true,enabled=config.profiles.size<20){draft()}
    }
    if(issue)Label(s("Nama/model tidak valid, sudah digunakan atau batas tercapai.","Invalid or duplicate name/model, or limit reached."),13,color=s.red)
    if(editing)Card{
        Label(if(editId==null)s("Profil baru","New profile")else s("Ubah profil","Edit profile"),17,true)
        Field(name,s("Nama contoh (maks. 50)","Sample name (max. 50)"),"ai-profile-name"){name=it.take(50);issue=false}
        if(duplicateId==null){
            Label(s("Penyedia contoh","Sample provider"),13,true,s.muted)
            CatalogGroup(picker=true, radioGroup=true){
                AiProvider.entries.forEachIndexed{i,p->
                    if(i>0)SheetRule()
                    CatalogRow(p.displayName(),mode=RowMode.Radio(provider==p),modifier=Modifier.testTag("ai-provider-"+p.name),open={provider=p})
                }
            }
            Field(modelName,s("Nama model contoh (maks. 200)","Sample model name (max. 200)"),"ai-profile-model"){modelName=it.take(200);issue=false}
        }else Label(s("Menyalin jenis provider dan model saja; bukan kredensial.","Copies provider and model only, not credentials."),12,color=s.muted)
        Action(s("Simpan profil uji","Save test profile"),Modifier.fillMaxWidth().testTag("ai-profile-save"),primary=true,enabled=name.isNotBlank()&&modelName.isNotBlank()){
            val source=duplicateId;val existing=editId
            change{when{source!=null->duplicate(source,name);existing!=null->edit(existing,name,provider,modelName);else->add(name,provider,modelName)}}
            if(!issue)editing=false
        }
        Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){editing=false;issue=false}
    }
    if(config.profiles.isEmpty()&&!editing)EmptyPanel(LajurGlyph.Spark,s("Belum ada profil","No profiles"),
        s("Buat profil uji untuk memilih model dan urutan prioritas.","Create a test profile to choose a model and its priority."))
    config.profiles.forEachIndexed{i,profile->key(profile.id){Card{
        Label(profile.name,17,true)
        Label(profile.provider.displayName()+" · "+profile.model,12,color=s.muted)
        Label(if(i==0)s("Prioritas pertama","First priority")else s("Prioritas ${i+1}","Priority ${i+1}"),12,color=s.blue)
        Label(if(profile.health==AiHealth.Valid)s("Skenario: koneksi valid","Scenario: valid connection")else s("Skenario: koneksi gagal / belum diuji","Scenario: invalid / untested connection"),13,color=if(profile.health==AiHealth.Valid)s.text else s.red)
        if(deleting==profile.id){
            Label(s("Hapus profil uji dan kembalikan pilihan fitur yang terkait ke Otomatis?","Delete this test profile and return affected features to Automatic?"),13,color=s.red)
            IntentAction(s("Hapus profil","Delete profile"),Modifier.fillMaxWidth().testTag("ai-profile-delete-confirm"),ActionIntent.Destructive,true){
                change{remove(profile.id)};deleting=null
            }
            Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){deleting=null}
        }else{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Action(s("Ubah","Edit"),Modifier.weight(1f).testTag("ai-profile-edit-"+profile.id)){draft(profile)}
                Action(s("Duplikat","Duplicate"),Modifier.weight(1f).testTag("ai-profile-duplicate-"+profile.id),enabled=config.profiles.size<20){draft(profile,true)}
            }
            if(i>0)Action(s("Jadikan prioritas pertama","Make first priority"),Modifier.fillMaxWidth().testTag("ai-profile-default-"+profile.id)){change{makeDefault(profile.id)}}
            Action(if(profile.health==AiHealth.Valid)s("Uji skenario gagal","Test failure scenario")else s("Uji skenario valid","Test valid scenario"),Modifier.fillMaxWidth().testTag("ai-profile-health-"+profile.id)){
                change{sampleHealth(profile.id,if(profile.health==AiHealth.Valid)AiHealth.Invalid else AiHealth.Valid)}
            }
            IntentAction(s("Hapus profil uji","Delete test profile"),Modifier.fillMaxWidth().testTag("ai-profile-delete-"+profile.id),ActionIntent.Destructive,true){deleting=profile.id;editing=false}
        }
    }}}
}

@Composable internal fun AiFeaturesPanel(session:Session,model:LabModel){
    val s=style
    val config=session.aiConfiguration
    var selectedFeature by remember{mutableStateOf<AiFeature?>(null)}
    androidx.activity.compose.BackHandler(selectedFeature!=null){selectedFeature=null}
    var instructions by remember{mutableStateOf(config.instructions)}
    var issue by remember{mutableStateOf(false)}
    fun change(block:AiConfiguration.()->AiConfiguration?){
        model.update{val result=aiConfiguration.block();issue=result==null;if(result==null)this else copy(aiConfiguration=result)}
    }
    Card{
        Label(s("Model per fitur","Model per feature"),18,true)
        Label(s("Server AI tidak tersedia di lab. Pilihan Otomatis tidak dapat mengalihkan data ke server jika profil pribadi gagal.","Server AI is unavailable in the lab. Automatic may not send data to a server if private profiles fail."),12,color=s.muted)
    }
    if(issue)Label(s("Pilihan uji tidak tersedia.","Test choice is unavailable."),13,color=s.red)
    CatalogGroup{
        AiFeature.entries.forEachIndexed{i,f->
            if(i>0)SheetRule()
            val result=config.resolve(f)
            CatalogRow(s.featureName(f),s.resolutionName(result),
                tint=if(result is AiResolution.AllConnectionsDown)s.red else s.muted,
                captionColor=if(result is AiResolution.AllConnectionsDown)s.red else s.muted,
                modifier=Modifier.testTag("ai-feature-"+f.name),mode=RowMode.Disclosure(selectedFeature==f),open={selectedFeature=if(selectedFeature==f)null else f;issue=false})
            if(selectedFeature==f)CatalogGroup(picker=true, radioGroup=true){
                val pick=config.picks[f]?:AiPick.Automatic
                CatalogRow(s("Otomatis","Automatic"),mode=RowMode.Radio(pick==AiPick.Automatic),modifier=Modifier.testTag("ai-pick-auto"),open={change{choose(f,AiPick.Automatic)};selectedFeature=null})
                config.profiles.forEach{p->
                    CatalogRow(p.name,p.provider.displayName()+" · "+p.model,mode=RowMode.Radio(pick==AiPick.Connection(p.id)),
                        modifier=Modifier.testTag("ai-pick-"+p.id),open={change{choose(f,AiPick.Connection(p.id))};selectedFeature=null})
                }
                Label(s("Model server: tidak tersedia di lab","Server model: unavailable in lab"),12,color=s.muted,modifier=Modifier.padding(12.dp))
            }
        }
    }
    Card{
        Label(s("Instruksi khusus","Custom instructions"),16,true)
        Label(s("Hanya diterapkan pada koneksi pribadi. Masukkan contoh instruksi, bukan data keuangan atau rahasia.","Applies only to private connections. Enter sample instructions, not financial data or secrets."),12,color=s.muted)
        if(config.profiles.isEmpty())Label(s("Tambahkan profil terlebih dahulu.","Add a profile first."),13,color=s.muted)
        else{
            MultilineField(instructions,s("Instruksi contoh","Sample instructions"),"ai-feature-instructions"){instructions=it.take(2000);issue=false}
            Label("${instructions.length}/2000",12,color=s.muted)
            Action(s("Simpan instruksi uji","Save test instructions"),Modifier.fillMaxWidth().testTag("ai-instructions-save"),primary=true,enabled=instructions.trim()!=config.instructions){change{saveInstructions(instructions)}}
        }
    }
    Action(s("Atur profil model","Manage model profiles"),Modifier.fillMaxWidth().testTag("ai-manage-models")){model.update{copy(panel=Panel.AiModels)}}
}
