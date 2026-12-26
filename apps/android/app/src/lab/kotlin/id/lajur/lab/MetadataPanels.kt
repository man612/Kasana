package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.UUID

private val metadataColors = listOf("#4384ce", "#38a183", "#d3a34b", "#c16a72", "#9076c1")

private fun Style.metadataIssue(issue: MetadataIssue) = when(issue) {
    MetadataIssue.Duplicate -> invoke("Nama atau alias sudah digunakan.", "The name or alias is already used.")
    MetadataIssue.Protected -> invoke("Nama tag bawaan tidak dapat diubah atau dihapus.", "A built-in tag cannot be renamed or deleted.")
    MetadataIssue.Missing -> invoke("Data tidak ditemukan. Tutup lalu coba lagi.", "This record no longer exists. Close and try again.")
    MetadataIssue.Invalid -> invoke("Periksa kembali data yang diisi.", "Check the entered data.")
}

@Composable
private fun MetaError(session: Session) {
    session.metadataIssue?.let { Label(style.metadataIssue(it), 13, color = style.red, modifier = Modifier.testTag("metadata-error")) }
}

@Composable
internal fun Palette(color: String, enabled: Boolean, choose: (String) -> Unit) {
    val s = style
    Label(s("Warna", "Color"), 12, true, s.muted)
    val options = if (color in metadataColors) metadataColors else listOf(color) + metadataColors.take(4)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, value ->
            Box(Modifier.weight(1f).height(48.dp)
                .testTag("metadata-color-$i").motionSelect(value.equals(color,true), enabled) { choose(value) }
                .semantics { contentDescription = s("Warna ", "Color ") + value }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(pigment(value)), contentAlignment=Alignment.Center) {
                                LajurIcon(glyph,s.text)
                            }
                        }
                    }
                    Label(s("Deskripsi", "Description"),12,true,s.muted)
                    Field(description,s("Opsional", "Optional"),"metadata-description") { if(enabled) description=it.take(500) }
                }
            }
            MetaError(session)
            },footer={
                Action(if(session.saving)s("Menyimpan…","Saving…") else s("Simpan","Save"),
                    Modifier.fillMaxWidth().testTag("metadata-save"),true,enabled && name.trim().isNotEmpty()) {
                    val change=if(isPayee) MetadataChange.SavePayee(id,name,color,initials,category,context.id==null,defaultTags,mode)
                    else MetadataChange.SaveTag(id,name,color,description,icon,context.id==null)
                    model.applyMetadata(change)
                }
            })
        }
        Panel.MetadataDelete -> {
            val id=context.id ?: return
            val count=(ledger.entries+ledger.planned+ledger.deleted.flatMap { it.entries }).count {
                if(isPayee) it.payeeId==id else id in it.tagIds
            }
            Column(Modifier.fillMaxWidth().padding(top=18.dp),horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                RevealItem(0) { Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
                    Label(s("Hapus ", "Delete ")+title+"?",20,true,align=TextAlign.Center)
                    Label(s("Tautan pada $count transaksi akan dilepas. Nominal dan transaksi tetap utuh.",
                        "Links on $count transactions will be removed. Amounts and transactions remain intact."),14,color=s.muted,align=TextAlign.Center)
                } }
                MetaError(session)
                RevealItem(1) { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Action(s("Batal","Cancel"),Modifier.weight(1f),enabled=enabled){model.update{back()}}
                    IntentAction(s("Hapus","Delete"),Modifier.weight(1f).testTag("metadata-confirm-delete"),
                        ActionIntent.Destructive,enabled){
                        model.applyMetadata(if(isPayee) MetadataChange.DeletePayee(id) else MetadataChange.DeleteTag(id))
                    }
                } }
            }
        }
        Panel.MetadataMerge -> {
            val source=payee ?: return
            var selected by remember(context) { mutableStateOf<String?>(null) }
            var query by remember { mutableStateOf("") }
            val target=ledger.catalog.payee(selected)
            RevealItem(0) { Card {
                Label(s("Gabungkan ", "Merge ")+source.name,18,true)
                Label(s("Semua transaksi dan alias akan dipindah ke penerima tujuan. Saldo tidak berubah.",
                    "Transactions and aliases move to the selected payee. Balances remain unchanged."),13,color=s.muted)
            } }
            RevealItem(1) { Field(query,s("Cari penerima tujuan","Find target payee"),"metadata-merge-search"){query=it.take(200)} }
            RevealItem(2) { CatalogGroup {
                ledger.catalog.payees.filter{it.id!=source.id && it.name.contains(query,true)}.forEachIndexed{i,item->
                    if(i>0) SheetRule()
                    CatalogRow(item.name,if(selected==item.id)s("Dipilih","Selected") else null,tint=pigment(item.color),
                        modifier=Modifier.testTag("merge-target-"+item.id),open={selected=item.id})
                }
            } }
            MetaError(session)
            RevealItem(3) {
                IntentAction(if(target==null)s("Pilih tujuan","Select destination") else s("Gabungkan ke ", "Merge into ")+target.name,
                    Modifier.fillMaxWidth().testTag("metadata-confirm-merge"),ActionIntent.Destructive,enabled && target!=null) {
                    target?.let { model.applyMetadata(MetadataChange.MergePayee(source.id,it.id)) }
                }
            }
        }
        Panel.MetadataAlias -> {
            val source=payee ?: return
            var alias by remember { mutableStateOf("") }
            RevealItem(0) { Card {
                Label(source.name,18,true)
                Label(s("Alias", "Aliases"),12,true,s.muted)
                Label(s("Nama lain yang merujuk pada penerima ini.", "Alternative names for this payee."),13,color=s.muted)
                Field(alias,s("Nama alias","Alias name"),"metadata-alias"){if(enabled)alias=it.take(500)}
                Action(s("Tambah alias","Add alias"),Modifier.fillMaxWidth().testTag("metadata-add-alias"),true,enabled&&alias.isNotBlank()){
                    model.applyMetadata(MetadataChange.AddAlias(source.id,alias))
                }
            } }
            if(source.aliases.isNotEmpty()) RevealItem(1) { CatalogGroup {
                source.aliases.sorted().forEachIndexed{i,value->
                    if(i>0)SheetRule()
                    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                        Label(value,14,modifier=Modifier.weight(1f))
                        IntentAction(s("Hapus","Delete"),Modifier.testTag("metadata-delete-alias-$i"),ActionIntent.Destructive,enabled){
                            model.applyMetadata(MetadataChange.DeleteAlias(source.id,value))
                        }
                    }
                }
            } }
            MetaError(session)
        }
        else -> Unit
    }
}
