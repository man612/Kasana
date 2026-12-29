package id.lajur.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.util.UUID

private fun Style.accountGroupError(issue:AccountGroupIssue)=when(issue){
    AccountGroupIssue.Invalid->invoke("Periksa nama dan identitas grup.","Check group name and identity.")
    AccountGroupIssue.Missing->invoke("Grup tidak ditemukan.","Group not found.")
    AccountGroupIssue.Cycle->invoke("Grup tidak dapat dipindahkan ke dalam dirinya sendiri.","A group cannot move into itself.")
    AccountGroupIssue.Account->invoke("Periksa pilihan akun.","Check the selected accounts.")
}
@Composable private fun GroupMark(group:AccountGroup)=GroupMark(group.color,group.initials)

@Composable private fun GroupMark(color:String,initials:String){
    val tone=pigment(color)
    Box(Modifier.size(44.dp).background(tone.copy(alpha=.13f),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){
        if(initials.isBlank())LajurIcon(LajurGlyph.Group,tone,Modifier.size(24.dp))
        else Label(initials,if(initials.length<=3)14 else 11,true,tone,lines=1)
    }
}
private fun Ledger.groupPathLabel(id:String)=accountGroupPath(id).joinToString(" / "){it.name}

@Composable internal fun AccountGroupPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val group=ledger.accountGroup(session.selectedAccountGroupId)
    fun go(panel:Panel)=model.update{copy(panel=panel,accountGroupIssue=null)}
    @Composable fun Error(){session.accountGroupIssue?.let{Label(s.accountGroupError(it),13,color=s.red)}}
    when(session.panel){
        Panel.AccountGroups->{
            val groups=ledger.catalog.accountGroups
            var search by rememberReading("AccountGroups.search"){mutableStateOf("")}
            val rows=remember(ledger,search){
                val term=search.trim()
                if(term.isEmpty()) ledger.childAccountGroups(null) else {
                    val matching=ledger.accounts.filter{it.matchesAccount(term)}.mapTo(hashSetOf()){it.id}
                    groups.filter{g->g.name.contains(term,true) || g.accountIds.any{it in matching}}
                }
            }
            val large=androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f
            RevealItem(0){Card{
                @Composable fun Summary(modifier:Modifier){
                    PanelHeading(LajurGlyph.Group,groups.size.toString()+s(" grup"," groups"),
                        groups.sumOf{it.accountIds.size}.toString()+s(" akun tergabung"," grouped accounts"),modifier=modifier)
                }
                @Composable fun Create(modifier:Modifier){
                    Action(if(large)s("Tambah grup","Add group")else s("Tambah","Add"),modifier.testTag("ag-create"),true){
                        model.update{copy(panel=Panel.AccountGroupCreate,selectedAccountGroupId=null,accountGroupParentId=null,accountGroupIssue=null)}
                    }
                }
                if(large){
                    Summary(Modifier.fillMaxWidth())
                    Create(Modifier.fillMaxWidth())
                }else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Summary(Modifier.weight(1f).padding(end=LajurSpacing.related))
                    Create(Modifier)
                }
            }}
            if(groups.isEmpty()) RevealItem(1) {
                EmptyPanel(LajurGlyph.Group, s("Belum ada grup","No groups yet"),
                    s("Pisahkan rekening pribadi dan usaha tanpa memindahkan uang.",
                        "Organize personal and business accounts without moving money."))
            } else {
                SearchEntry(search,if(large)s("Cari","Search")else s("Cari grup atau rekening","Find group or account"),"ag-search"){search=it.take(100)}
                if(rows.isEmpty()) Label(s("Grup tidak ditemukan.","No matching groups."),14,color=s.muted)
                else RevealItem(1){CatalogGroup{
                    rows.forEachIndexed{i,g->
                        if(i>0)SheetRule()
                        val path=g.parentId?.let{ledger.groupPathLabel(it)+" · "}.orEmpty()
                        val children=ledger.childAccountGroups(g.id).size
                        Row(Modifier.fillMaxWidth().padding(start=12.dp),verticalAlignment=Alignment.CenterVertically) {
                            GroupMark(g)
                            CatalogRow(g.name,path+children+s(" subgrup · "," subgroups · ")+g.accountIds.size+s(" rekening"," accounts"),
                                modifier=Modifier.weight(1f).testTag("ag-row-"+g.id),open={model.update{
                                    copy(panel=Panel.AccountGroupDetail,selectedAccountGroupId=g.id,accountGroupIssue=null)
                                }})
                        }
                    }
                }}
            }
        }
        Panel.AccountGroupDetail->{
            if(group==null)return
            group.parentId?.let { parent ->
                val title=ledger.groupPathLabel(parent)
                DetailHeading(title,"ag-parent"){model.update{back()}}
            }
            val children=ledger.childAccountGroups(group.id)
            val accounts=ledger.accounts.filter{it.id in group.accountIds}
            RevealItem(0){Card{
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
                    GroupMark(group)
                    Column(Modifier.weight(1f)) {
                        Label(group.name,19,true)
                        Label(accounts.size.toString()+s(" akun langsung · "," direct accounts · ")+children.size+s(" subgrup"," subgroups"),12,color=s.muted)
                    }
                }
                Label(s("Saldo aktif grup dan subgrup","Active group and subgroup balance"),13,color=s.muted)
                FittedRollingMoney(ledger.accountGroupBalance(group.id),29,s.text)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    Action(s("Pilih rekening","Choose accounts"),Modifier.weight(1f).testTag("ag-link"),true){go(Panel.AccountGroupLink)}
                    Action(s("Buat subgrup","Create subgroup"),Modifier.weight(1f).testTag("ag-subgroup")){model.update{copy(panel=Panel.AccountGroupCreate,accountGroupParentId=group.id,accountGroupIssue=null)}}
                }
            }}
            Label(s("Pengaturan grup","Group settings"),13,true,s.muted)
            RevealItem(1){CatalogGroup{
                CatalogRow(s("Ubah nama & ikon","Rename & icon"),glyph=LajurGlyph.Sliders,modifier=Modifier.testTag("ag-edit"),open={go(Panel.AccountGroupEdit)})
                SheetRule();CatalogRow(s("Pindahkan grup","Move group"),glyph=LajurGlyph.Transfer,modifier=Modifier.testTag("ag-move"),open={go(Panel.AccountGroupMove)})
            }}
            if(children.isNotEmpty())RevealItem(2){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(7))){
                Label(s("Subgrup","Subgroups"),15,true)
                CatalogGroup{children.forEachIndexed{i,c->
                    if(i>0)SheetRule()
                    CatalogRow(c.name,c.accountIds.size.toString()+s(" akun langsung"," direct accounts"),ledger.accountGroupBalance(c.id),
                        glyph=LajurGlyph.Group,modifier=Modifier.testTag("ag-child-"+c.id),open={model.update{copy(selectedAccountGroupId=c.id,accountGroupIssue=null)}})
                }}
            }}
            RevealItem(3){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(7))){
                Label(s("Akun dalam grup","Accounts in group"),15,true)
                if(accounts.isEmpty())Card{Label(s("Belum ada akun langsung","No direct accounts"),13,color=s.muted)}
                else CatalogGroup{accounts.forEachIndexed{i,a->
                    if(i>0)SheetRule()
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        CatalogRow(a.name,s.accountCaption(ledger,a.id),ledger.balances.getValue(a),glyph=LajurGlyph.Wallet,account=a,modifier=Modifier.weight(1f).testTag("ag-detail-account-"+a.id),open={model.update{openGroupedAccount(a,group.id,ledger.loan(a.id)!=null)}})
                        Action(s("Lepas","Remove"),Modifier.testTag("ag-unlink-"+a.id)){model.update{copy(panel=Panel.AccountGroupUnlink,selectedAccountGroupMember=a.id,accountGroupIssue=null)}}
                    }
                }}
            }}
            RevealItem(4){IntentAction(s("Hapus grup","Delete group"),Modifier.fillMaxWidth().testTag("ag-delete"),ActionIntent.Destructive,!session.saving){go(Panel.AccountGroupDelete)}}
            Error()
        }
        Panel.AccountGroupCreate,Panel.AccountGroupEdit->{
            val creating=session.panel==Panel.AccountGroupCreate
            if(!creating&&group==null)return
            val key=remember{UUID.randomUUID().toString()}
            val parent=if(creating)session.accountGroupParentId else group?.parentId
            var name by rememberReading("AccountGroupPanel.form0.name"){mutableStateOf(if(creating)""else group?.name.orEmpty())}
            var initials by rememberReading("AccountGroupPanel.form0.initials"){mutableStateOf(if(creating)""else group?.initials.orEmpty())}
            var color by rememberReading("AccountGroupPanel.form0.color"){mutableStateOf(if(creating)"#557FC5"else group?.color?:"#557FC5")}
            TrackPageChoices(name,initials,color)
            FormWithPinnedAction(body={
                RevealItem(0){Card{
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                        GroupMark(color,initials)
                        Column(Modifier.weight(1f)) {
                            Label(name.ifBlank { s("Grup akun","Account group") },16,true,lines=2)
                            if(creating) Label(parent?.let{ledger.groupPathLabel(it)} ?: s("Tingkat utama","Top level"),12,color=s.muted)
                            else parent?.let { Label(ledger.groupPathLabel(it),12,color=s.muted) }
                        }
                    }
                    Label(s("Nama grup","Group name"),13,true)
                    Field(name,s("Nama","Name"),"ag-name"){name=it.take(120)}
                    Label(s("Inisial (opsional)","Optional monogram"),13,true)
                    Field(initials,s("Inisial","Initials"),"ag-initials"){initials=it.take(8)}
                    Palette(color,!session.saving){color=it}
                }}
                Error()
            },footer={
                Action(s("Simpan grup","Save group"),Modifier.fillMaxWidth().testTag("ag-save"),true,!session.saving&&name.isNotBlank()){
                    if(creating)model.applyAccountGroup(AccountGroupChange.Create(key,name,parent,initials,color))
                    else model.applyAccountGroup(AccountGroupChange.Edit(requireNotNull(group).id,name,initials,color))
                }
            })
        }
        Panel.AccountGroupMove->{
            if(group==null)return
            var selected by remember{mutableStateOf(group.parentId)}
            var query by remember{mutableStateOf("")}
            val choices=remember(ledger,group.id){ledger.moveAccountGroupTargets(group.id)}
            FormWithPinnedAction(body={
                PanelHeading(LajurGlyph.Transfer,ledger.groupPathLabel(group.id),
                    s("Tujuan · ","Destination · ")+(selected?.let{ledger.groupPathLabel(it)}?:s("Tingkat utama","Top level")))
                RevealItem(0){SearchEntry(query,s("Cari tujuan","Find destination"),"ag-move-query"){query=it}}
                RevealItem(1){CatalogGroup(radioGroup=true){
                    CatalogRow(s("Tingkat utama","Top level"),mode=RowMode.Radio(selected==null),modifier=Modifier.testTag("ag-move-root"),open={selected=null})
                    choices.filter{ledger.groupPathLabel(it.id).contains(query,true)}.forEach{g->
                        SheetRule();CatalogRow(ledger.groupPathLabel(g.id),mode=RowMode.Radio(selected==g.id),
                            modifier=Modifier.testTag("ag-move-"+g.id),glyph=LajurGlyph.Group,open={selected=g.id})
                    }
                }}
                Error()
            },footer={
                Action(s("Pindahkan","Move"),Modifier.fillMaxWidth().testTag("ag-move-save"),true,!session.saving&&selected!=group.parentId){
                    model.applyAccountGroup(AccountGroupChange.Move(group.id,selected))
                }
            })
        }
        Panel.AccountGroupLink->{
            if(group==null)return
            var selected by remember{mutableStateOf(emptySet<String>())}
            var query by remember{mutableStateOf("")}
            val accounts=ledger.accounts.filter{it.matchesAccount(query)}
            val moved=selected.count{ledger.groupForAccount(it)!=null}
            @Composable fun Rows(rows:List<Account>,heading:String){
                if(rows.isEmpty())return
                Label(heading,13,true,s.muted)
                CatalogGroup{rows.forEachIndexed{i,a->
                    if(i>0)SheetRule()
                    val current=ledger.groupForAccount(a.id)
                    val already=current?.id==group.id
                    val chosen=already||a.id in selected
                    CatalogRow(a.name,if(already)s("Sudah di grup","Already in group")else if(chosen)s("Dipilih","Selected")else current?.let{ledger.groupPathLabel(it.id)},
                        ledger.balances.getValue(a),account=a,modifier=Modifier.testTag("ag-account-"+a.id),mode=RowMode.Check(chosen),
                        open=if(already)null else ({selected=if(chosen)selected-a.id else selected+a.id}))
                }}
            }
            FormWithPinnedAction(body={
                PanelHeading(LajurGlyph.Group,group.name,s("Pilih rekening yang sudah ada. Saldo tetap sama.","Choose existing accounts. Balances stay the same."))
                RevealItem(0){SearchEntry(query,s("Cari akun","Find accounts"),"ag-search"){query=it}}
                RevealItem(1){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(7))){
                    Rows(accounts.filter{ledger.groupForAccount(it.id)==null},s("Belum dikelompokkan","Ungrouped"))
                    Rows(accounts.filter{ledger.groupForAccount(it.id)?.let{g->g.id!=group.id}==true},s("Di grup lain","In other groups"))
                    Rows(accounts.filter{ledger.groupForAccount(it.id)?.id==group.id},s("Sudah di grup","Already in group"))
                    if(accounts.isEmpty())Label(s("Akun tidak ditemukan","No accounts found"),13,color=s.muted)
                }}
                Error()
            },footer={
                if(selected.isNotEmpty()){
                    val sum=remember(ledger,selected){ledger.accounts.filter{it.id in selected}.sumOf{ledger.balances.getValue(it).toBigInteger()}}
                    ValuePair(s.grossMoney(sum),Modifier.fillMaxWidth().padding(bottom=6.dp)){
                        Label(s("Saldo akun terpilih","Selected balances"),12,true)
                    }
                }
                if(moved>0) Label(moved.toString()+s(" akun akan berpindah grup."," accounts will change groups."),12,
                    color=symbolColor(LajurGlyph.Clock),modifier=Modifier.padding(bottom=6.dp))
                Action(s("Masukkan ke grup","Add to group")+(if(selected.isEmpty())"" else " · "+selected.size),Modifier.fillMaxWidth().testTag("ag-link-save"),true,!session.saving&&selected.isNotEmpty()){
                    model.applyAccountGroup(AccountGroupChange.Link(group.id,selected))
                }
            })
        }
        Panel.AccountGroupDelete,Panel.AccountGroupUnlink->{
            if(group==null)return
            val deleting=session.panel==Panel.AccountGroupDelete
            val member=session.selectedAccountGroupMember
            Error()
            Confirmation(if(deleting)s("Hapus grup?","Delete group?")else s("Lepas akun?","Remove account?"),
                if(deleting)s("Semua akun tetap ada, subgrup dipindahkan ke induk grup ini.","Accounts are kept; child groups move to this group's parent.")
                else s("Akun tidak dihapus dan saldonya tidak berubah.","The account and its balance are kept."),
                s("Batal","Cancel"),if(deleting)s("Hapus","Delete")else s("Lepas","Remove"),"ag-confirm",!session.saving,false,{model.update{back()}},
                subject=if(deleting)group.name+" · "+group.accountIds.size+s(" akun · "," accounts · ")+
                    ledger.childAccountGroups(group.id).size+s(" subgrup"," subgroups")
                    else group.name+" · "+ledger.accounts.firstOrNull{it.id==member}?.name.orEmpty(),
                symbol=if(deleting)null else LajurGlyph.Link){
                if(deleting)model.applyAccountGroup(AccountGroupChange.Delete(group.id))
                else if(member!=null)model.applyAccountGroup(AccountGroupChange.Unlink(group.id,setOf(member)))
            }
        }
        else->Unit
    }
}
