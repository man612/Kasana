package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

@Composable
private fun AccessForm(access: ServerAccess): Unit = LajurSlot(UiPart.Form) {
    var register by remember { mutableStateOf(false) }
    var address by remember(access.setupAddress) { mutableStateOf(access.setupAddress) }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val wide = Modifier.fillMaxWidth()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LajurSpacing.space(20)),
        verticalArrangement = Arrangement.spacedBy(LajurSpacing.content)) {
        PanelHeading(LajurGlyph.Shield,"Lajur. · Server uji","Buku terhubung · IDR")
        Label(if (register) "Daftar akun uji" else "Masuk ke buku", 25, true)
        Label("Hanya akun @example.test dan data buatan. Buku baru memakai rupiah.", 14)
        Label("Pakai kata sandi uji 8–128 karakter. Pengiriman email dan login pihak ketiga tidak aktif di sini.", 13, color = style.muted)
        val initialize = !register && access.canInitialize(address)
        access.notice?.takeIf { it != AccessNotice.Initialize || initialize }?.let {
            Label(when (it) {
                AccessNotice.Initialize -> "Akun ini belum punya mata uang acuan. Masuk lagi dan konfirmasi pembuatan buku IDR."
                AccessNotice.Expired -> "Sesi berakhir. Masuk kembali."
                AccessNotice.Deleted -> "Akun uji sudah dihapus."
                AccessNotice.Closed -> "Server tidak menerima pendaftaran baru."
                AccessNotice.Failed -> "Belum bisa masuk. Periksa akun dan koneksi."
                AccessNotice.SignedOut -> "Sesi ditutup."
                AccessNotice.Changed -> "Kata sandi diganti. Masuk kembali."
                AccessNotice.Unknown -> "Hasil belum terkonfirmasi. Periksa sesi sebelum mencoba lagi."
            }, 14, true, modifier = Modifier.testTag("access-notice-" + it.name))
        }
        Field(address, "Email uji", "access-email") { address = it.take(80) }
        IdentityPasswordField(password, "Kata sandi", "access-password") { password = it }
        if (register) IdentityPasswordField(repeat, "Ulangi kata sandi", "access-confirm") { repeat = it }
        val enabled = address.trim().lowercase().matches(Regex("[a-z0-9._-]{1,60}@example[.]test")) &&
            password.length in 8..128 && (!register || password == repeat)
        Action(if (register) "Buat akun dan buku IDR" else if (initialize) "Masuk dan mulai buku IDR" else "Masuk", wide.testTag("access-go"), true, enabled) {
            access.enter(address, password, register, initialize)
            password = ""
            repeat = ""
        }
        Action(if (register) "Sudah punya akun" else "Buat akun uji", wide.testTag("access-switch")) {
            register = !register
            password = ""
            repeat = ""
        }
    }
}

@Composable
private fun AccessDevices(access: ServerAccess, done: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var acknowledgement by remember { mutableStateOf("") }
    var changing by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val wide = Modifier.fillMaxWidth()
    fun cancelReview() {
        password = ""
        next = ""
        again = ""
        acknowledgement = ""
        deleting = false
        changing = false
        confirm = false
    }
    val reviewing = deleting || changing || confirm
    BackHandler { if (reviewing) cancelReview() else done() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LajurSpacing.inset),
        verticalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
        Label("Keamanan akun uji", 23, true)
        Label("Sesi aktif · " + access.devices, 16, true, modifier = Modifier.testTag("device-count"))
        if (!deleting && !changing && !confirm) {
            var showMethods by remember { mutableStateOf(false) }
            BackHandler(showMethods) { showMethods = false }
            DetailChoice("Metode masuk", if (showMethods) "Tutup" else "Periksa", wide.testTag("device-methods"),
                expanded=showMethods) { showMethods = !showMethods }
            if (showMethods) Column(Modifier.pickerSurface().padding(LajurSpacing.related),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                var data by remember { mutableStateOf<LoginOptions?>(null) }
                var loading by remember { mutableStateOf(true) }
                LaunchedEffect(access) {
                    data = access.methods()
                    loading = false
                }
                val methods = data
                when {
                    loading -> Label("Memeriksa metode…", 14)
                    methods == null -> Label("Metode masuk belum dapat diperiksa.", 14, color = style.red)
                    else -> {
                        Label(if (methods.password) "Kata sandi aktif" else "Kata sandi belum diatur",
                            15, true, modifier = Modifier.testTag("method-state"))
                        if (methods.count == 1) Label("Pertahankan metode terakhir agar akun tetap bisa dibuka.", 14)
                        if (!methods.email) Label("Pemulihan lewat email tidak aktif di server uji.", 14)
                        if (!methods.external) Label("Penyedia login eksternal tidak dikonfigurasi.", 14)
                    }
                }
            }
        }
        if (deleting) {
            Label("Hapus permanen akun uji beserta seluruh isi buku? Tindakan ini tidak bisa dibatalkan.", 15, true)
            IdentityPasswordField(password, "Verifikasi kata sandi", "delete-password") { password = it }
            Field(acknowledgement, "Ketik HAPUS", "delete-ack") { acknowledgement = it }
            IntentAction("Hapus permanen", wide.testTag("delete-confirm"), ActionIntent.Destructive,
                acknowledgement == "HAPUS" && password.length in 8..128) {
                access.deleteTestAccount(acknowledgement, password)
                password = ""
                acknowledgement = ""
            }
        } else if (changing) {
            Label("Semua perangkat akan keluar. Masuk ulang dengan kata sandi baru.", 14)
            IdentityPasswordField(password, "Kata sandi saat ini", "device-old") { password = it }
            IdentityPasswordField(next, "Kata sandi baru", "device-new") { next = it }
            IdentityPasswordField(again, "Ulangi kata sandi baru", "device-again") { again = it }
            Action("Ganti dan keluar", wide.testTag("device-change"), true,
                password.length >= 8 && next.length >= 8 && next != password && next == again) {
                access.exit(password to next)
                password = ""
                next = ""
                again = ""
            }
        } else if (confirm) {
            Label("Keluar dari semua perangkat lain? Sesi ini tetap aktif.", 15)
            IntentAction("Cabut sesi lain", wide.testTag("device-confirm"), ActionIntent.Destructive, true) {
                confirm = false
                done()
                access.refresh(true)
            }
        } else {
            Card {
                PanelHeading(LajurGlyph.Clock,"Sesi perangkat","Sesi ini tetap aktif jika perangkat lain dikeluarkan.")
                Action("Periksa sesi", wide.testTag("device-refresh")) { done(); access.refresh() }
                Action("Keluar dari perangkat lain", wide.testTag("device-revoke"), enabled = access.devices > 1) { confirm = true }
            }
            Card {
                PanelHeading(LajurGlyph.Shield,"Akses akun","Mengganti kata sandi akan mengakhiri semua sesi.")
                Action("Ganti kata sandi", wide.testTag("device-password")) { changing = true }
                Action("Keluar dari akun", wide.testTag("device-exit")) { access.exit() }
            }
            Card {
                Label("Penghapusan permanen",15,true,style.red)
                Label("Akun uji dan seluruh isi bukunya akan dihapus setelah konfirmasi.",13,color=style.muted)
                IntentAction("Hapus akun uji", wide.testTag("device-delete"),ActionIntent.Destructive,true) { deleting = true }
            }
        }
        if (reviewing) Action("Batal", wide.testTag("device-cancel")) { cancelReview() }
        Action("Kembali ke buku", wide.testTag("device-back")) { done() }
    }
}

@Composable
internal fun AccessBookScreen(access: ServerAccess, model: LabModel): Unit = LajurSlot(UiPart.Page) {
    val directory = access.directory
    if (access.busy) {
        Label("Memeriksa sesi…", 16, modifier = Modifier.padding(LajurSpacing.section))
        return@LajurSlot
    }
    if (directory == null) {
        AccessForm(access)
        return@LajurSlot
    }
    if (directory.expired) {
        LaunchedEffect(directory) { access.expired() }
        return@LajurSlot
    }
    key(directory) {
        var devices by remember { mutableStateOf(false) }
        val tab = directory.cash.activeTab
        var panel by remember { mutableStateOf<ServerDirectory?>(null) }
        val cash = directory.cash
        val current = panel
        when {
            devices -> AccessDevices(access) { devices = false }
            current != null -> {
                val editor = directory[current]
                val back = { if (editor.editing) editor.cancel() else if (!editor.busy) panel = null }
                BackHandler { back() }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LajurSpacing.inset),
                    verticalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
                    Action("Kembali", Modifier.fillMaxWidth().testTag("directory-back"), enabled = !editor.busy) { back() }
                    DirectoryServerPanel(directory, current)
                }
            }
            else -> {
                BackHandler(!cash.editing && cash.selected == null && !cash.trash && tab != Tab.Dashboard) {
                    if (!cash.busy) cash.activeTab = Tab.Dashboard
                }
                val navigation = remember(directory) {
                    BookNavigation(directory, choose = { destination ->
                        if (access.directory === directory && !directory.expired && !cash.busy && !cash.editing) {
                            cash.reset()
                            cash.trash = false
                            cash.activeTab = destination
                        }
                    }, add = {
                        if (access.directory === directory && !directory.expired && !cash.trash) cash.start(false)
                    })
                }
                BindServerBook(directory, model, false)
                BookWorkspace(model, tab, opaque = true, panelOpen = false,
                    swipe = !cash.editing && !cash.busy, navigation = navigation, showDock = !cash.editing,
                    canAdd = !cash.trash && !cash.busy && cash.error == null && cash.data != null,
                    header = {
                        if (!cash.editing) Action("Sesi", Modifier.fillMaxWidth().testTag("book-devices"),
                            enabled = !cash.busy) { devices = true }
                    }) { shown, _ ->
                    ServerCashPanel(directory, shown, model, false) { panel = it }
                }
            }
        }
    }
}
