package id.lajur.lab

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

// Debug keeps the full parity exercises. A state transition can only narrow access.
internal val Session.freeBeta: Boolean get() = BuildConfig.BUILD_TYPE != "debug" || previewBeta

internal enum class BetaLimit { Billing, AI, Consent, Operator, Bank, Trades, Import }

internal fun Session.betaLimit(): BetaLimit? {
    if (!freeBeta) return null
    return when (panel) {
        Panel.Billing -> BetaLimit.Billing
        Panel.AiSettings, Panel.AiFeatures, Panel.AiModels, Panel.AiCategorization -> BetaLimit.AI
        Panel.OAuthConsent, Panel.AiConnectedApps -> BetaLimit.Consent
        Panel.Administration -> BetaLimit.Operator
        Panel.BankConnections, Panel.BankConnectionDetail -> BetaLimit.Bank
        Panel.PortfolioImport -> BetaLimit.Trades
        Panel.CsvImport -> if (csv.format == ImportFormat.Csv) null else BetaLimit.Import
        Panel.MoneyImport, Panel.StatementImport, Panel.RegisterImport -> BetaLimit.Import
        else -> null
    }
}

@Composable
internal fun BetaNotice(limit: BetaLimit, back: () -> Unit) {
    val s = style
    val (headline, detail) = when (limit) {
        BetaLimit.Billing -> s("Lajur bisa dipakai gratis", "Lajur is free to use") to
            s("Tidak perlu berlangganan. Tagihan rutinmu tetap ada di Rencana.",
                "No subscription is needed. Your recurring bills stay in Plans.")
        BetaLimit.AI -> s("AI belum tersedia", "AI is unavailable") to
            s("Pilih kategori sendiri atau gunakan aturan transaksi.",
                "Choose a category manually or use transaction rules.")
        BetaLimit.Consent -> s("Koneksi aplikasi dinonaktifkan", "App connections disabled") to
            s("Aplikasi lain tidak akan mendapat akses baru.", "Other apps cannot receive new access.")
        BetaLimit.Operator -> s("Akses terbatas", "Restricted access") to
            s("Pengelolaan layanan tidak tersedia di aplikasi.", "Service administration is unavailable in the app.")
        BetaLimit.Bank -> s("Koneksi bank tidak aktif", "Bank connections inactive") to
            s("Buku ini tidak tersambung ke bank. Rekening dan mutasi tetap tersimpan.",
                "This book has no bank connection. Accounts and entries are unchanged.")
        BetaLimit.Trades -> s("Impor investasi belum tersedia", "Investment import unavailable") to
            s("Catat transaksi langsung di portofolio.", "Record trades directly in the portfolio.")
        BetaLimit.Import -> s("Format belum tersedia", "Format unavailable") to
            s("Gunakan file CSV rekening di menu Impor. Tidak ada file yang dibaca atau dikirim.",
                "Use an account CSV in Import. No file was read or sent.")
    }
    RevealItem(0) {
        Card {
            Label(headline, 18, true, modifier = Modifier.testTag("beta-limit").semantics { heading() })
            Label(detail, 15)
        }
    }
    Action(s("Kembali", "Back"), Modifier.fillMaxWidth().testTag("beta-back"), onClick = back)
}
