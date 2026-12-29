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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
        options.forEachIndexed { i, value ->
            Box(Modifier.weight(1f).height(48.dp)
                .testTag("metadata-color-$i").motionSelect(value.equals(color,true), enabled) { choose(value) }
                .semantics { contentDescription = s("Warna ", "Color ") + value }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(pigment(value)), contentAlignment = Alignment.Center) {
                    if(value.equals(color,true)) Label("✓", 17, true, if(pigment(value).luminance()>.179f) Color.Black else Color.White)
                }
            }
        }
    }
}

@Composable
internal fun MetadataPanel(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val context = session.metadata ?: return
    val isPayee = context.kind == MetadataKind.Payee
    val payee = if(isPayee) ledger.catalog.payee(context.id) else null
    val tag = if(!isPayee) ledger.catalog.tags.firstOrNull { it.id == context.id } else null
    val enabled = !session.saving
    val title = payee?.name ?: tag?.name.orEmpty()
    when(session.panel) {
        Panel.MetadataEditor -> {
            val id = remember(context) { context.id ?: UUID.randomUUID().toString() }
            var name by rememberReading("MetadataPanels.form0.name", context){mutableStateOf(payee?.name ?: tag?.name ?: context.seed) }
            var color by rememberReading("MetadataPanels.form0.color", context){mutableStateOf(payee?.color ?: tag?.color ?: metadataColors.first()) }
            var initials by rememberReading("MetadataPanels.form0.initials", context){mutableStateOf(payee?.initials.orEmpty()) }
            var mode by rememberReading("MetadataPanels.form0.mode", context){mutableStateOf(payee?.categoryMode?:PayeeCategoryMode.Hint)}
            var category by rememberReading("MetadataPanels.form0.category", context){mutableStateOf(payee?.categoryId) }
            var description by rememberReading("MetadataPanels.form0.description", context){mutableStateOf(tag?.description.orEmpty()) }
            var icon by rememberReading("MetadataPanels.form0.icon", context){mutableStateOf(tag?.icon) }
            var selecting by rememberReading("MetadataPanels.form0.selecting", context){mutableStateOf(false) }
            var defaultTags by rememberReading("MetadataPanels.form0.defaultTags", context){mutableStateOf(payee?.defaultTags.orEmpty())}
            var tagSelecting by rememberReading("MetadataPanels.form0.tagSelecting", context){mutableStateOf(false)}
            TrackPageChoices(name,color,initials,mode,category,description,icon,defaultTags)
            val protected = tag?.let { coreTag(it.name) } == true
            FormWithPinnedAction(body={
            RevealItem(0) {
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(pigment(color).copy(.14f)), contentAlignment = Alignment.Center) {
                            if(isPayee) Label(initials.ifBlank { name.take(2).uppercase() }.ifBlank { "?" }, 19, true, pigment(color))
                            else LajurIcon(if(icon == "target") LajurGlyph.Target else if(icon == "spark") LajurGlyph.Spark else LajurGlyph.Tag, pigment(color))
                        }
                        Column(Modifier.weight(1f)) {
                            Label(name.ifBlank { s("Nama baru", "New name") }, 17, true)
                            val defaultCategory=ledger.categories.firstOrNull{it.id==category}
                            Label(when {
                                !isPayee -> s("Tag transaksi", "Transaction tag")
                                defaultCategory!=null -> s("Kategori bawaan · ","Default category · ")+defaultCategory.name
                                else -> s("Penerima / pengirim", "Payee / payer")
                            }, 12, color=s.muted)
                        }
                    }
                    Spacer(Modifier.height(LajurSpacing.related))
                    Label(s("Nama", "Name"),12,true,s.muted)
                    if(protected) {
                        Label(name,16,true)
                        Label(s("Nama tag bawaan tetap.", "Built-in tag name is fixed."),12,color=s.muted)
                    } else Field(name,s("Nama", "Name"),"metadata-name") { if(enabled) name=it.take(if(isPayee) 200 else 100) }
                    if(isPayee) {
                        Label(s("Inisial logo", "Logo initials")+" · "+initials.length+"/8",12,true,s.muted)
                        Field(initials,s("Otomatis", "Automatic"),"metadata-initials") { if(enabled) initials=it.take(8) }
                    }
                    Palette(color,enabled) { color=it }
                }
            }
            if(isPayee) RevealItem(1) {
                CatalogGroup {
                    InsightFold("payee-local-mode",s("Kategori saat impor","Import category")+" · "+s.payeeMode(mode)){
                        for(m in PayeeCategoryMode.entries)CatalogRow(s.payeeMode(m),mode=RowMode.Radio(m==mode),
                            modifier=Modifier.testTag("payee-local-"+m.name),open=if(enabled)({mode=m})else null)
                        Label(s("Berlaku untuk impor CSV yang mengizinkan kategori otomatis.",
                            "Applies to CSV imports with auto-categorization enabled."),13,color=s.muted)
                    }
                    CatalogRow(s("Kategori bawaan", "Default category"),
                        ledger.categories.firstOrNull { it.id==category }?.name ?: s("Tidak ada", "None"),
                        glyph=LajurGlyph.Tag, modifier=Modifier.testTag("metadata-category"),
                        open={ if(enabled) selecting=!selecting })
                    if(selecting) {
                        SheetRule()
                        CatalogRow(s("Tidak ada", "None"), open={category=null;selecting=false})
                        ledger.orderedCategories().filterNot { it.protected }.forEach { c ->
                            SheetRule()
                            CatalogRow(ledger.categoryPath(c.id),tint=pigment(c.color),modifier=Modifier.testTag("metadata-category-"+c.id),
                                open={category=c.id;selecting=false})
                        }
                    }
                    SheetRule()
                    CatalogRow(s("Tag bawaan","Default tags"),if(defaultTags.isEmpty())s("Tidak ada","None")else ledger.catalog.tags(defaultTags).joinToString(", "){it.name},
                        modifier=Modifier.testTag("metadata-payee-tags"),open={tagSelecting=!tagSelecting})
                    MotionVisibility(tagSelecting){
                        Column{
                            ledger.catalog.tags.forEach{tag->SheetRule()
                                CatalogRow(tag.name,mode=RowMode.Check(tag.id in defaultTags),
                                    modifier=Modifier.testTag("metadata-payee-tag-"+tag.id),
                                    open=if(enabled) ({
                                        defaultTags=if(tag.id in defaultTags)defaultTags-tag.id else defaultTags+tag.id
                                    }) else null)
                            }
                        }
                    }
                }
            } else RevealItem(1) {
                Card {
                    Label(s("Ikon", "Icon"),12,true,s.muted)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
                        listOf(null to LajurGlyph.Tag, "target" to LajurGlyph.Target, "spark" to LajurGlyph.Spark).forEachIndexed { index, (value,glyph) ->
                            Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp))
                                .background(if(icon==value)s.field else s.card)
                                .motionSelect(icon==value,enabled){icon=value}
                                .semantics {contentDescription=s("Ikon ", "Icon ")+(index+1)}, contentAlignment=Alignment.Center) {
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
            MetaError(session)
            Confirmation(if(isPayee)s("Hapus penerima?","Delete payee?") else s("Hapus tag?","Delete tag?"),
                s("Tautan pada $count transaksi akan dilepas. Nominal dan transaksi tetap utuh.",
                    "Links on $count transactions will be removed. Amounts and transactions remain intact."),
                s("Batal","Cancel"),s("Hapus","Delete"),"metadata-confirm-delete",enabled,false,
                {model.update{back()}},subject=title) {
                model.applyMetadata(if(isPayee) MetadataChange.DeletePayee(id) else MetadataChange.DeleteTag(id))
            }
        }
        Panel.MetadataMerge -> {
            val source=payee ?: return
            var selected by remember(context) { mutableStateOf<String?>(null) }
            var query by remember { mutableStateOf("") }
            val target=ledger.catalog.payee(selected)
            RevealItem(0) { Card {
                PanelHeading(LajurGlyph.Person,source.name,s("Asal","From"),pigment(source.color))
                if(target!=null) PanelHeading(LajurGlyph.Link,target.name,s("Tujuan","Into"),pigment(target.color))
                Label(s("Semua transaksi dan alias akan dipindah ke penerima tujuan. Saldo tidak berubah.",
                    "Transactions and aliases move to the selected payee. Balances remain unchanged."),13,color=s.muted)
            } }
            RevealItem(1) { SearchEntry(query,s("Cari penerima tujuan","Find target payee"),"metadata-merge-search"){query=it.take(200)} }
            RevealItem(2) { CatalogGroup(radioGroup=true){
                val matches=ledger.catalog.payees.filter{it.id!=source.id && it.name.contains(query.trim(),true)}
                if(matches.isEmpty())Label(s("Penerima tujuan tidak ditemukan.","No matching destination."),13,
                    color=s.muted,modifier=Modifier.padding(LajurSpacing.inset))
                matches.forEachIndexed{i,item->
                    if(i>0) SheetRule()
                    CatalogRow(item.name,mode=RowMode.Radio(selected==item.id),tint=pigment(item.color),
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
            var alias by rememberReading("MetadataPanels.form1.alias"){mutableStateOf("") }
            TrackPageChoices(alias)
            RevealItem(0) { Card {
                PanelHeading(LajurGlyph.Link,source.name,s("Alias · ","Aliases · ")+source.aliases.size)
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
