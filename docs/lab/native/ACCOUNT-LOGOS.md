# Account artwork in the Android lab

These identifiers are local display preferences. They do not change posting,
account type, default payment, currency, reconciliation or provider access.
An absent key uses whole name segments. Conflicting matches fall back to
initials. The account editor can pin a provider, cash symbol or initials.
No URL lookup occurs at runtime. The cash symbol is drawn in Compose.

Source artwork was rasterized for local display, preserving aspect ratio and
colors. Most originals below are listed by the
[kasir snapshot](https://github.com/akhmadqasim/kasir/tree/81a605c2f8b2cacc21b1f9a68def77409ecbdd51/src/assets/banks).
The BCA Syariah and BPD DIY rows link directly to their mirror.
[Jenius mirror](https://github.com/harunaka-manifesto/logo-library/blob/8d0d9d972865fadc0dbf3caf9ac7fdbdbf59d6aa/assets/ewallets/indo/jenius-pay.svg)
lists the brand site as its origin.

The BCA mark belongs to PT Bank Central Asia Tbk. Review the [media terms](https://www.bca.co.id/id/tentang-bca/media-riset/pressroom/brand-assets). See also [Bank Jago’s June 2026 identity change](https://www.jago.com/id/media-center/events/say-yellow-to-the-next-chapter-of-jago).

All marks belong to their respective owners. Use here is for identification in
the synthetic preview. No affiliation, endorsement or commercial clearance is
claimed. Check current brand guidelines, permissions, clear space and minimum
sizes with each owner before any release. Source links record provenance only.

| Android drawable | Source |
| --- | --- |
| issuer_allo_bank | <https://upload.wikimedia.org/wikipedia/commons/8/87/Allo_Bank_logo.svg> |
| issuer_bank_bpd_diy | <https://github.com/difaworks/finansia_app/blob/93f66b5d27daf93849b7750dd49f8f7601ad7511/assets/images/logos/Bank/Bank_BPD_DIY.svg> |
| issuer_bank_jago | <https://upload.wikimedia.org/wikipedia/commons/4/48/Bank_Jago_2026.svg> |
| issuer_bank_jateng | <https://www.bankjateng.co.id/media/Logo_Bank_Jateng_Biru_Transparan.png> |
| issuer_bank_jatim | <https://upload.wikimedia.org/wikipedia/commons/f/ff/Logo_Bank_Jatim.svg> |
| issuer_bank_mega | <https://upload.wikimedia.org/wikipedia/commons/a/af/Bank_Mega_2013.svg> |
| issuer_bank_neo_commerce | <https://upload.wikimedia.org/wikipedia/commons/e/ee/Bank_Neo_Commerce.png> |
| issuer_bank_raya | <https://bankraya.co.id/img/logo.svg> |
| issuer_bca_syariah | <https://github.com/difaworks/finansia_app/blob/93f66b5d27daf93849b7750dd49f8f7601ad7511/assets/images/logos/Bank/Bank_BCA_Syariah.svg> |
| issuer_bca | <https://upload.wikimedia.org/wikipedia/commons/5/5c/Bank_Central_Asia.svg> |
| issuer_bjb | <https://id.wikipedia.org/wiki/Berkas:Bank_BJB_logo.svg> |
| issuer_blu_bca | <https://commons.wikimedia.org/wiki/File:BCA_Digital_logo.svg> |
| issuer_bni | <https://commons.wikimedia.org/wiki/File:Bank_Negara_Indonesia_logo_(2004).svg> |
| issuer_bri | <https://commons.wikimedia.org/wiki/File:BRI_2025_(with_full_name).svg> |
| issuer_bsi | <https://commons.wikimedia.org/wiki/File:Bank_Syariah_Indonesia.svg> |
| issuer_btn | <https://commons.wikimedia.org/wiki/File:BTN_2024.svg> |
| issuer_cimb_niaga | <https://commons.wikimedia.org/wiki/File:CIMB_Niaga_logo.svg> |
| issuer_dana | <https://upload.wikimedia.org/wikipedia/commons/7/72/Logo_dana_blue.svg> |
| issuer_danamon | <https://commons.wikimedia.org/wiki/File:Danamon_(2024).svg> |
| issuer_dbs | <https://en.wikipedia.org/wiki/File:DBS_Bank_Logo_(alternative).svg> |
| issuer_gopay | <https://commons.wikimedia.org/wiki/File:GoPay_logo.svg> |
| issuer_hsbc | <https://commons.wikimedia.org/wiki/File:HSBC_logo_(2018).svg> |
| issuer_jenius | <https://www.jenius.com/assets/img/brand/logo_jenius-blue.svg> |
| issuer_linkaja | <https://upload.wikimedia.org/wikipedia/commons/8/85/LinkAja.svg> |
| issuer_mandiri | <https://commons.wikimedia.org/wiki/File:Bank_Mandiri_logo_2016.svg> |
| issuer_maybank | <https://upload.wikimedia.org/wikipedia/commons/1/1a/Logo_wordmark_Bank_Maybank_Indonesia.png> |
| issuer_ocbc | <https://commons.wikimedia.org/wiki/File:Logo-ocbc.svg> |
| issuer_ovo | <https://upload.wikimedia.org/wikipedia/commons/e/eb/Logo_ovo_purple.svg> |
| issuer_panin | <https://commons.wikimedia.org/wiki/File:Logo_Panin_Bank.svg> |
| issuer_permata | <https://commons.wikimedia.org/wiki/File:Permata_Bank_(2024).svg> |
| issuer_seabank | <https://commons.wikimedia.org/wiki/File:SeaBank.svg> |
| issuer_shopeepay | <https://deo.shopeemobile.com/shopee/shopee-shopeepayfe-live-id/shopeepay-website/shopeepay-logo.png> |
| issuer_superbank | <https://commons.wikimedia.org/wiki/File:Superbank.svg> |
| issuer_uob | <https://commons.wikimedia.org/wiki/File:UOB_Logo_(2022).svg> |

### Compact marks and card studies

The compact presentation isolates the emblem when available, using aspect-fit
and brand-aware surfaces. BPD DIY uses a reverse rendering of its original
tall monogram. Card wordmarks may also use a reverse treatment. Review those
treatments and provider permissions before any distribution.

Kotlin illustrations in CardArtwork.kt are hand-drawn studies for synthetic
accounts, not scans of issued cards. The three Paspor studies use the
[Paspor BCA GPN variants](https://www.bca.co.id/id/individu/produk/simpanan/tahapan/pasporbcagpn)
and a stylized dragon. The map is a schematic interpretation of the
[Mandiri Debit](https://www.bankmandiri.co.id/mandiri-debit) Platinum artwork.
Jago, DANA, GoPay and cash have individual Lajur illustrations. No screenshots,
cardholder data or payment credentials are included. Choosing an illustration
is a local display preference and does not indicate the actual product tier.

Additional studies use a black and gold palette suggested by
[Bank BPD DIY Simpeda](https://www.bpddiy.co.id/produk/detail/tabungan-simpeda-2)
with an original Tugu drawing, and the orange X of
[BritAma X](https://www.sitnas.id/read/12327/britama-x-desain-elegan-cocok-untuk-anak-muda-ini-syarat-buka-rekeningnya).
The kawung, mosaic, orbital and ribbon designs for BNI, BSI, OVO and
ShopeePay are Lajur illustrations. No payment network or sensitive data
is supplied by a design. The pinned compact assets for Jateng, Jatim,
Danamon and Allo isolate their marks from surrounding text.
