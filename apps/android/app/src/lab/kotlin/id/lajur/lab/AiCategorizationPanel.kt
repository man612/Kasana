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
    FormWithPinnedAction({
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Action(s("Kategorikan","Categorize"),Modifier.weight(1f).testTag("ai-cat-candidates"),primary=!history){
                history=false;review=null
            }
            Action(s("Riwayat","History"),Modifier.weight(1f).testTag("ai-cat-history"),primary=history){
                history=true;review=null;selected=emptySet()
            }
        }
        if(history){
            Card{
                Label(s("Tidak ada riwayat AI","No AI history"),17,true)
                Label(s("Belum ada pemrosesan AI sungguhan. Riwayat akan bersumber dari respons server.","No live AI run has occurred. History will come from the server."),13,color=s.muted)
            }
        }else{
            Card{
                Label(s("Kategorisasi AI · persiapan uji","AI categorization · test preparation"),17,true)
                Label(s("Hanya transaksi simulasi berkategori bawaan yang memenuhi pemeriksaan lokal. Tidak ada data yang dikirim ke AI.","Only synthetic default-category records meeting local checks. No data is sent to AI."),12,color=s.muted)
                Label(when(resolution){
                    is AiResolution.AllConnectionsDown->s("Semua profil koneksi uji gagal.","All test profiles are down.")
                    AiResolution.Unserved->s("Belum ada profil koneksi uji.","No test profile configured.")
                    else->s("Profil uji tersedia; jaringan tetap tidak aktif.","Test profile configured; network remains disabled.")
                },13,color=s.red)
                Action(s("Atur model AI","Configure AI model"),Modifier.fillMaxWidth().testTag("ai-cat-configure")){
                    model.update{copy(panel=Panel.AiFeatures,aiReturnToCategorization=true)}
                }
            }
            if(review!=null){
                Card{
                    Label(s("Tinjau cakupan","Review scope"),16,true)
                    if(plan==null)Label(s("Pilihan sudah tidak valid. Tidak ada permintaan yang dapat dikirim.","Selection is no longer valid. No request can be submitted."),13,color=s.red)
                    else{
                        Label(s("${plan.count} transaksi terpilih dari ${plan.available} kandidat","${plan.count} records selected from ${plan.available} candidates"),18,true)
                        if(plan.truncated)Label(s("Dibatasi pada 5.000 transaksi terbaru.","Capped at 5,000 newest records."),12,color=s.muted)
                        Label(s("Tidak ada inferensi atau perubahan kategori dalam mode offline ini.","No inference or category changes in this offline mode."),13,color=s.muted)
                    }
                    Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("ai-cat-cancel")){review=null}
                }
            }else{
                Label(s("${candidates.size} kandidat · $selectedCount dipilih","${candidates.size} candidates · $selectedCount selected"),15,true)
                if(candidates.isEmpty())Card{Label(s("Tidak ada kandidat lokal","No local candidates"),16,true)}
                else{
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        Action(s("Kosongkan pilihan","Clear selection"),Modifier.weight(1f).testTag("ai-cat-clear"),enabled=selected.isNotEmpty()){selected=emptySet()}
                        Action(s("Tinjau semua","Review all"),Modifier.weight(1f).testTag("ai-cat-all"),enabled=candidates.isNotEmpty()){review=CategorizationPick.All}
                    }
                    CatalogGroup{
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max=380.dp)){
                            itemsIndexed(candidates,key={_,row->row.id}){i,row->
                                if(i>0)SheetRule()
                                CatalogRow(row.note.ifBlank{row.category.name},s.day(row.date)+" · "+row.account.name,row.signed,
                                    selected=row.id in selected,multiple=true,modifier=Modifier.testTag("ai-cat-row-"+row.id),
                                    open={selected=if(row.id in selected)selected-row.id else if(selected.size<CATEGORIZATION_RUN_LIMIT)selected+row.id else selected})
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
