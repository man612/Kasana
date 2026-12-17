package id.lajur.lab

import java.util.Locale

// Only display identifiers are persisted. None of these represents a payment
// method, a provider connection, a currency or an account permission.
internal const val INITIALS = "initials"
internal const val CASH_MARK = "cash"

internal enum class Institution(val key: String, val title: String, val art: Int, vararg names: String) {
    Bca("bca", "BCA", R.drawable.issuer_bca, "Bank Central Asia", "myBCA", "BCA Mobile"),
    Mandiri("mandiri", "Mandiri", R.drawable.issuer_mandiri, "Bank Mandiri", "Livin by Mandiri", "Livin' by Mandiri"),
    Bri("bri", "BRI", R.drawable.issuer_bri, "Bank Rakyat Indonesia", "BRImo"),
    Bni("bni", "BNI", R.drawable.issuer_bni, "Bank Negara Indonesia", "Wondr by BNI"),
    Bsi("bsi", "BSI", R.drawable.issuer_bsi, "Bank Syariah Indonesia", "BYOND by BSI"),
    Btn("btn", "BTN", R.drawable.issuer_btn, "Bank Tabungan Negara"),
    Jago("jago", "Bank Jago", R.drawable.issuer_bank_jago, "Jago"),
    Gopay("gopay", "GoPay", R.drawable.issuer_gopay, "Go Pay"),
    Dana("dana", "DANA", R.drawable.issuer_dana),
    Ovo("ovo", "OVO", R.drawable.issuer_ovo),
    Shopee("shopeepay", "ShopeePay", R.drawable.issuer_shopeepay, "Shopee Pay"),
    Link("linkaja", "LinkAja", R.drawable.issuer_linkaja, "Link Aja", "LinkAja!"),
    Syariah("bca-syariah", "BCA Syariah", R.drawable.issuer_bca_syariah, "Bank BCA Syariah"),
    Digital("bca-digital", "BCA Digital", R.drawable.issuer_blu_bca, "blu", "blu by BCA Digital", "Bank Digital BCA", "blu BCA"),
    Cimb("cimb", "CIMB Niaga", R.drawable.issuer_cimb_niaga, "CIMB", "OCTO by CIMB Niaga"),
    Sea("seabank", "SeaBank", R.drawable.issuer_seabank, "Sea Bank"),
    Jenius("jenius", "Jenius", R.drawable.issuer_jenius),
    Diy("bpd-diy", "Bank BPD DIY", R.drawable.issuer_bank_bpd_diy, "BPD DIY", "BPD Yogyakarta"),
    Jateng("jateng", "Bank Jateng", R.drawable.issuer_bank_jateng, "BPD Jateng", "Bank Jawa Tengah"),
    Jatim("jatim", "Bank Jatim", R.drawable.issuer_bank_jatim, "BPD Jatim", "Bank Jawa Timur"),
    Bjb("bjb", "bank bjb", R.drawable.issuer_bjb, "BJB", "Bank Jabar Banten"),
    Danamon("danamon", "Danamon", R.drawable.issuer_danamon, "Bank Danamon"),
    Permata("permata", "PermataBank", R.drawable.issuer_permata, "Permata Bank", "Bank Permata", "Permata"),
    Mega("mega", "Bank Mega", R.drawable.issuer_bank_mega),
    Neo("bnc", "Bank Neo Commerce", R.drawable.issuer_bank_neo_commerce, "BNC", "Neobank"),
    Allo("allo", "Allo Bank", R.drawable.issuer_allo_bank, "AlloBank"),
    Super("superbank", "Superbank", R.drawable.issuer_superbank, "Super Bank"),
    Raya("raya", "Bank Raya", R.drawable.issuer_bank_raya),
    Ocbc("ocbc", "OCBC", R.drawable.issuer_ocbc, "OCBC NISP"),
    Maybank("maybank", "Maybank", R.drawable.issuer_maybank, "Maybank Indonesia"),
    Panin("panin", "PaninBank", R.drawable.issuer_panin, "Panin Bank", "Bank Panin"),
    Uob("uob", "UOB", R.drawable.issuer_uob, "TMRW by UOB"),
    Hsbc("hsbc", "HSBC", R.drawable.issuer_hsbc),
    Dbs("dbs", "DBS", R.drawable.issuer_dbs, "digibank by DBS");

    val wallet get() = when (this) { Gopay, Dana, Ovo, Shopee, Link -> true; else -> false }
    val aliases = (listOf(title) + names).map { it.normal() }
    val terms get() = aliases.joinToString(" ") + if (wallet) " dompet digital ewallet e-wallet" else " bank"
}

private val spaces = Regex("\\s+")
private fun String.normal() = trim().lowercase(Locale.ROOT).replace(spaces, " ")
private val byKey by lazy { Institution.entries.associateBy { it.key } }
private val byAlias by lazy {
    buildMap<String, Institution> {
        for (brand in Institution.entries) for (alias in brand.aliases) {
            put(alias, brand)
            if (!brand.wallet && !alias.startsWith("bank ")) put("bank $alias", brand)
        }
    }
}
internal fun validAccountMark(key: String?) = key == null || key == INITIALS || key == CASH_MARK || key in byKey
private val separator = Regex("""\s*(?:[·•–—:|]|\s-\s)\s*""")
private val cashNames = setOf("dompet tunai", "uang tunai", "tunai", "cash", "cash wallet")

// Require an entire, unambiguous name segment. "Dana darurat", "OVOide",
// "Bank Mandiri Taspen" and notes mentioning a bank are not identity signals.
internal fun detectAccountMark(name: String): String? {
    val segments = name.normal().split(separator)
    val hits = segments.mapNotNull { part ->
        if (part in cashNames) CASH_MARK else byAlias[part]?.key
    }.distinct()
    return hits.singleOrNull()
}
internal fun Account.markKey() = logoKey ?: detectAccountMark(name)
internal fun Account.institution() = byKey[markKey()]
internal fun Account.searchLabels() = "$initials " + (institution()?.terms ?: if (markKey() == CASH_MARK) "tunai cash" else "")
internal fun Account.matchesAccount(text: String): Boolean {
    val q = text.normal()
    if (q.isEmpty() || name.contains(q,true) || initials.contains(q,true)) return true
    val terms = name.normal() + " " + searchLabels().normal()
    return q.split(' ').all { it in terms }
}

// A long wordmark can occupy only a few pixels in a narrow cell.
// Keep the provider readable for a nickname, without repeating "BCA" on "BCA - Gaji".
internal fun Account.providerCaption(): String? {
    val pinned = logoKey ?: return null
    val issuer = byKey[pinned] ?: return null
    return issuer.title.takeUnless { detectAccountMark(name) == pinned }
}

internal fun Account.withProvider(subtitle: String): String =
    providerCaption()?.let { "$it · $subtitle" } ?: subtitle
