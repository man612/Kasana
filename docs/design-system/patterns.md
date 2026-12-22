# Page grammar, charts & state — LL-06, LL-07, LL-07A

Tidak setiap halaman hero + ikon. Terapkan arketipe pada route aktual, preserve seluruh fitur dan scope financial/gate. Nav aktual Dasbor, Akun, Jurnal, Analisis + Add independen. Satu primary action; frekuensi penggunaan menentukan placement, progressive disclosure tidak menghilangkan fitur.

| Arketipe | Tanggung jawab |
| --- | --- |
| Overview | Dashboard: balance hero, perubahan bulan dan tren aktual; dua tile sejajar pengeluaran/tagihan dengan karakter; recent transactions grouped by date (subset tanpa subtotal palsu); akses widget, tren, akun, portfolio tetap ada. |
| Portfolio | Accounts, loans, inventory, investments, venture: total/aset/liabilities proporsional, list dan deck, identitas visual institusi; detail akun hanya akun aktif, privasi segera, kembali dari konteks asal. |
| Ledger | Journal, groups, trash, histories: row sebagai fokus, ringkasan ringkas dapat expand; periode, search, filter; advanced actions kalender/peta/plans/export/batch kontekstual. Detail/receipt modal dari asal, scroll/filter dipulihkan; transfer netral. |
| Insight | Analysis, all ReportKind: periode dan data dahulu, chart/label/pivot, selection/drill-down transaksi sumber. |
| Planning | Budget, goals, trackers, bills, planned: kantong/target visual ketika berisi maupun kosong, overflow/overdue dan alokasi bulan baru eksplisit; riwayat terhubung. |
| Task | Add/edit/transfer, import/export, review, recovery: kind, amount, source/destination, category, detail/options; satu aksi pinned dan accessible; jangan hilangkan split/refund/draft/validation. |
| Directory | Menu/settings/administration/personal/workspace: search dan group, akses/policy, status storage yang jujur. Tidak semua menu jadi hero card. |

Sembilan permukaan utama: dashboard, accounts, account detail, journal, add/edit, transaction detail, analysis, planning, menu/settings. Detail transaksi: identity/amount/status, refund/undo sesuai hak, destructive confirmation. Route graph `Navigation.kt` (`FeatureRoute`, `ReportKind`) dan seluruh [delivery gates](../lab/native/EXECUTION-MANDATE.md) tetap; mapping di sini bukan route closure.

## Visualisasi menjawab pertanyaan

| Pertanyaan | Render |
| --- | --- |
| Bagaimana saldo berubah? | Line waktu dengan actual observations, no projection palsu |
| Arus masuk dan keluar? | Grouped bar per periode, transfer internal bukan income/expense |
| Kategori terbesar? | Ranking horizontal bars, label/nilai |
| Komposisi aset? | Stacked/donut hanya part-to-whole valid; liability/zero terpisah |
| Kapan aktif? | Heatmap kalender, sel di luar periode bukan nol |
| Budget/target? | Bullet/progress dengan overflow dan nilai nyata |
| Pivot/multidimensi? | Matriks/tabel dengan drill-down ke transaksi sumber |

Label unit/period/sign, scale, accessible summary; marker nyata, dataset demo sintetis kaya. Populated, empty, partial, privacy, error; visualisasi juga ada saat data tersedia. Tidak mengganti engine chart otomatis; [Vico](https://github.com/patrykandpatrick/vico) referensi, bukan dependency approved.

## Interaction and domain-state matrix

| State | Perilaku |
| --- | --- |
| First-empty | Objek/illustration konteks, task pertama; bukan dekorasi yang hilang selamanya setelah terisi |
| Populated / partial / zero | Data aktual; bedakan no observation vs 0 |
| Filter-empty | Pulihkan/ubah filter, jangan mengarahkan ke onboarding baru |
| Loading / stale / offline | Loading lokal, pertahankan konteks, jelaskan data belum pasti; tidak membuat success palsu |
| Field-invalid / error / recovery | Fokus field, alasan, pertahankan draft, retry operasi yang tepat |
| Pending/disabled/busy | Satu intent, cegah double submit, affordance jelas |
| Privacy | Redaksi langsung termasuk accessibility, old layers, totals, screenshot dan chart; matikan sampling |
| Reduced motion | Pengurangan gerak, bukan pengurangan fungsi |
| Budget shortfall, bill overdue, goal achieved, transfer unknown, CSV duplicate, trash conflict | State domain eksplisit, bukan sekadar chip warna; aksi sah sesuai hak |

Draft != ledger commit != disk persist != remote receipt. `BookPersistence.kt` DiskStatus/serial writer, JournalChange/rememberCommitStatus dan SheetSaveWarning membedakan snapshot/hasil. Write failed: pertahankan data di memori, retry snapshot persistence, bukan create transaction ulang. `TransferRecovery.kt` UUID marker, receipt/proof dua sisi, unknown tetap unknown; jangan blind replay. Undo/refund/restore merupakan operasi domain yang sah. Gunakan risk-based review, ordinary entry tidak butuh tiga modal; destructive mass action, ambiguous transfer, migration butuh guard. Validasi/picker/back menjaga draft, fokus, IME; dirty guard sebelum discard.

State ephemeral untuk gesture; tab/scroll/filter/nav per book/account dan dapat dipulihkan aman. Draft sensitif tidak disisipkan ke bundle atau public fixtures. State finansial disimpan melalui kontrak domain. Process recreation/book switch mengosongkan state/cache lintas akun yang tidak sah. Privacy override animasi. Jangan mengorbankan tenant/auth/data/atomicity demi kualitas visual.

Referensi [Actual Budget reports](https://actualbudget.org/docs/reports/), [Carbon charts](https://v10.carbondesignsystem.com/data-visualization/chart-types/), [progressive disclosure](https://www.nngroup.com/articles/progressive-disclosure/), [Android state saving](https://developer.android.com/develop/ui/compose/state-saving), [WCAG error prevention](https://www.w3.org/WAI/WCAG22/Understanding/error-prevention-legal-financial-data.html) (inspirasi, bukan klaim sertifikasi native).

## Mapping route symbols (baseline; bukan penerimaan)

| FeatureRoute IDs | Arketipe utama |
| --- | --- |
| AccountList, Loans, Inventory, Investments, Venture | Portfolio |
| Journal, Groups, Trash | Ledger |
| Optimizations, Automations | Directory dengan Task/Insight detail |
| Budget, Goals, Trackers, Subscriptions, Planned | Planning |
| Appearance, Language, General, Security, Billing | Directory |
| Currencies, Categories, Tags, Payees, AccountGroups, Ai, Connected, Sharing, Household, Administration | Directory |
| ImportExport | Task |
| ReportKind: Spending, Trends, CashFlow, NetWorth, Pivot, Drivers, Contributions, InvestmentCalculator, Fire | Insight; calculator input Task state |

31 FeatureRoute dan 9 ReportKind bukan seluruh 96 roadmap IDs atau semua panel. Pertahankan seluruh scoped route, child/detail, review, direct link, gate dan action aktual saat implementasi. Tidak menafsirkan mapping ini sebagai feature parity.
