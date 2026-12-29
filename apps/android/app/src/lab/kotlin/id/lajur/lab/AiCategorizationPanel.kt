package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.*

// The disposable journal is owner-only synthetic data. Production ownership,
// categorizationMeta and payment parent metadata are not available in this lab.
// Exclude corrections, linked and split rows additionally rather than guessing.
internal fun Ledger.categorizationFacts():List<CategorizationFacts> =
    entries.sortedWith(compareByDescending<Entry>{it.date}.thenByDescending{it.time}.thenBy{it.id}).map{row->
        CategorizationFacts(row.id,row.account in accounts,row.category.id==defaultCategoryId,
            hasCategorizationMeta=false,transfer=row.transfer!=null,paymentChild=false,planned=row.isPlanned,
            locallyProtected=!optimizationEligible(row)||row.category.protected)
    }

@Composable internal fun AiCategorizationPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val facts=remember(ledger){ledger.categorizationFacts()}
    val candidates=remember(facts,ledger){
        val byId=ledger.entries.associateBy{it.id}
        facts.filter{it.eligible}.mapNotNull{byId[it.id]}
    }
    var selected by remember{mutableStateOf(setOf<String>())}
    var history by remember{mutableStateOf(false)}
    var review by remember{mutableStateOf<CategorizationPick?>(null)}
    val plan=remember(facts,review){review?.let{planCategorization(facts,it)}}
    val resolution=session.aiConfiguration.resolve(AiFeature.Categorization)
    val selectedCount=selected.size
    androidx.activity.compose.BackHandler(review!=null || history) {
        if(review!=null) review=null else history=false
    }
    FormWithPinnedAction({
        if(review==null) ChoiceSegments(listOf(s("Kategorikan","Categorize"),s("Riwayat","History")),
            if (history) 1 else 0, { if(it == 0) "ai-cat-candidates" else "ai-cat-history" },
            inverse=true, role=androidx.compose.ui.semantics.Role.Tab) {
            history = it == 1
            review = null
        }
        if(history){
            Card{
                PanelHeading(LajurGlyph.Clock,s("Belum ada riwayat AI","No AI history"),
                    s("Simulasi lokal tidak menjalankan model AI.","The local simulation does not run AI models."))
            }
        }else{
            if(review==null) Card{
                PanelHeading(LajurGlyph.Spark,s("Simulasi lokal","Local simulation"),
                    s("Hanya transaksi dengan kategori bawaan. Data tetap di perangkat.",
                        "Default-category transactions only. Data stays on this device."))
                Label(when(resolution) {
                    is AiResolution.AllConnectionsDown -> s("Semua profil uji gagal.","All test profiles are down.")
                    AiResolution.Unserved -> s("Belum ada profil uji.","No test profile configured.")
                    else -> s("Profil uji tersedia. Koneksi tetap nonaktif.","Test profile ready. Network disabled.")
                },13,color=if(resolution is AiResolution.AllConnectionsDown)s.red else s.muted)
                Action(s("Atur model AI","Configure AI model"),Modifier.fillMaxWidth().testTag("ai-cat-configure")){
                    model.update{copy(panel=Panel.AiFeatures,aiReturnToCategorization=true)}
                }
            }
            if(review!=null){
                Card{
                    PanelHeading(LajurGlyph.Checklist,s("Tinjau cakupan","Review scope"))
                    if(plan==null)Label(s("Pilihan sudah tidak valid. Tidak ada permintaan yang dapat dikirim.","Selection is no longer valid. No request can be submitted."),13,color=s.red)
                    else{
                        ValuePair("${plan.count} / ${plan.available}",size=17) {
                            Label(s("Transaksi dipilih","Transactions selected"),13,color=s.muted)
                        }
                        RatioRail(listOf(plan.count.toDouble() to s.blue,(plan.available-plan.count).toDouble() to s.field))
                        if(plan.truncated)Label(s("Dibatasi pada 5.000 transaksi terbaru.","Capped at 5,000 newest records."),12,color=s.muted)
                        Label(s("Kategori tidak berubah selama simulasi.","No inference or category changes in this offline mode."),13,color=s.muted)
                    }
                    Action(s("Kembali ke pilihan","Back to selection"),Modifier.fillMaxWidth().testTag("ai-cat-cancel")){review=null}
                }
            }else{
                PanelHeading(LajurGlyph.Checklist,s("${candidates.size} kandidat · $selectedCount dipilih","${candidates.size} candidates · $selectedCount selected"),s("Tinjau sebelum melanjutkan","Review before continuing"))
                if(candidates.isEmpty())Card{Label(s("Tidak ada kandidat lokal","No local candidates"),16,true)}
                else{
                    if(selected.size>=CATEGORIZATION_RUN_LIMIT)Label(
                        s("Batas pilihan tercapai. Lepas satu transaksi untuk menggantinya.","Selection limit reached. Clear one entry to replace it."),13,color=s.muted)
                    Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
                        Action(s("Kosongkan pilihan","Clear selection"),Modifier.weight(1f).testTag("ai-cat-clear"),enabled=selected.isNotEmpty()){selected=emptySet()}
                        Action(s("Tinjau semua","Review all"),Modifier.weight(1f).testTag("ai-cat-all"),enabled=candidates.isNotEmpty()){review=CategorizationPick.All}
                    }
                    CatalogGroup{
                        PanelList(Modifier.fillMaxWidth().heightIn(max=380.dp)){
                            itemsIndexed(candidates,key={_,row->row.id}){i,row->
                                if(i>0)SheetRule()
                                CatalogRow(row.note.ifBlank{row.category.name},s.day(row.date)+" · "+row.account.name,row.signed,
                                    account=row.account,mode=RowMode.Check(row.id in selected),modifier=Modifier.testTag("ai-cat-row-"+row.id),
                                    open=if(row.id !in selected && selected.size>=CATEGORIZATION_RUN_LIMIT)null else ({
                                        selected=if(row.id in selected)selected-row.id else selected+row.id
                                    }))
                            }
                        }
                    }
                }
            }
        }
    },{
        if(!history&&review==null)Action(s("Tinjau pilihan","Review selection"),Modifier.fillMaxWidth().testTag("ai-cat-review"),primary=true,enabled=selected.isNotEmpty()){
            review=CategorizationPick.Selected(selected)
        }
        if(review!=null)Action(s("Layanan AI belum terhubung","AI service not connected"),Modifier.fillMaxWidth().testTag("ai-cat-run"),primary=true,enabled=false){}
    })
}
