import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'book.dart';
import 'components.dart';
import 'controller.dart';
import 'data/ledger.dart';

String localCsv(Book book, List<Line> lines, {required bool notes}) {
  final rows = <String>[
    'Waktu ${zones[book.zone]};Rekening;Tujuan;Kategori;Pembayaran;Mutasi sumber (Rp);Arus bersih (Rp)${notes ? ';Catatan' : ''}',
  ];
  for (final e in lines) {
    final d = book.local(e.at);
    rows.add(
      [
        '${d.toIso8601String().substring(0, 10)} ${timeLabel(d)}',
        csvCell(book.banks[e.bank]),
        csvCell(e.transfer ? book.banks[e.destination!] : ''),
        csvCell(categories[e.category]),
        csvCell(e.via),
        '${e.value}',
        '${e.transfer ? 0 : e.value}',
        if (notes) csvCell(e.title),
      ].join(';'),
    );
  }
  return rows.join('\r\n');
}

class JournalActions {
  JournalActions(this.context, this.controller, this.book);
  final BuildContext context;
  final BookController controller;
  final Book book;
  Ledger? get db => controller.workspace.store;

  void notice(String text) {
    if (context.mounted) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));
    }
  }

  Future<void> details(
    Line line,
    String display, {
    required bool hidden,
  }) async {
    try {
      final scheduled = book.scheduledEntries.contains(line.id);
      final locked =
          scheduled || (!hidden && (await db?.locked(line.id) ?? false));
      if (!context.mounted) return;
      final action = await sheet<String>(
        context,
        'Detail transaksi',
        (c) => [
          Center(
            child: disc(
              symbols[line.category],
              ink: tones[line.category],
              size: 52,
              glyph: 24,
            ),
          ),
          gap(12),
          Center(child: txt(line.title, 15)),
          gap(4),
          Center(child: figure(display, 24)),
          gap(18),
          group([
            info('Tanggal', book.date(line)),
            info(
              'Waktu',
              '${timeLabel(book.local(line.at))} ${zones[book.zone]}',
            ),
            info('Rekening', book.banks[line.bank]),
            if (line.transfer) info('Tujuan', book.banks[line.destination!]),
            info('Kategori', categories[line.category]),
            info('Pembayaran', line.via),
          ], color: raised),
          if (!hidden) ...[
            gap(12),
            if (locked)
              txt(
                scheduled
                    ? 'Berasal dari jadwal. Pencatatan periode ini terkunci.'
                    : 'Terhubung ke server. Periksa salinan melalui Buku server.',
                13,
                muted,
              )
            else ...[
              LajurAction('Ubah transaksi', () => Navigator.pop(c, 'edit')),
              TextButton(
                onPressed: () => Navigator.pop(c, 'trash'),
                child: txt('Pindahkan ke sampah', 14, red),
              ),
            ],
            if (db != null)
              TextButton(
                onPressed: () => Navigator.pop(c, 'history'),
                child: const Text('Riwayat perubahan lokal'),
              ),
          ],
        ],
      );
      if (action == null || !context.mounted) return;
      if (action == 'edit') {
        await showModalBottomSheet<Line>(
          context: context,
          isScrollControlled: true,
          useSafeArea: true,
          backgroundColor: Colors.transparent,
          isDismissible: false,
          enableDrag: false,
          builder: (_) => EntrySheet(
            book: book.refresh(controller.workspace.clock()),
            initialBank: line.bank,
            original: line,
            showPipit: false,
            submit: (updated) =>
                controller.revise(book, line, replacement: updated),
          ),
        );
      } else if (action == 'trash') {
        await _toggle(line, restore: false);
      } else {
        final edits = await db!.localHistory(line.id);
        if (!context.mounted) return;
        await sheet<void>(
          context,
          'Riwayat perubahan lokal',
          (c) => [
            if (edits.isEmpty)
              txt('Belum ada perubahan lokal.', 14, muted)
            else
              txt(
                'Maksimal 30 perubahan. Setiap baris menunjukkan data sebelum tindakan.',
                12,
                muted,
              ),
            for (final r in edits) ...[
              gap(12),
              txt(
                '${r.action} · ${dateLabel(book.local(r.at))} · ${timeLabel(book.local(r.at))}',
                14,
                white,
                620,
              ),
              info('Catatan', r.before.title),
              info('Nominal', r.before.signed),
              info('Rekening', book.banks[r.before.bank]),
              if (r.before.transfer)
                info('Tujuan', book.banks[r.before.destination!]),
              info('Kategori', categories[r.before.category]),
              info('Pembayaran', r.before.via),
              info('Tanggal', book.date(r.before)),
              const Divider(color: raised),
            ],
          ],
        );
      }
    } catch (_) {
      notice('Transaksi sudah berubah atau tidak tersedia.');
    }
  }

  Future<void> _toggle(Line line, {required bool restore}) async {
    final delta = restore ? line.value : -line.value;
    final ok = await sheet<bool>(
      context,
      restore ? 'Pulihkan transaksi?' : 'Pindahkan ke sampah?',
      (c) => [
        txt(line.title, 16, white, 630),
        gap(6),
        figure(line.signed, 23),
        info('Rekening', book.banks[line.bank]),
        info('Saldo akhir', rp(book.balance(line.bank) + delta)),
        if (line.transfer) ...[
          info('Tujuan', book.banks[line.destination!]),
          info('Saldo tujuan', rp(book.balance(line.destination!) - delta)),
        ],
        txt(
          restore ? 'Transaksi kembali ke jurnal pada tanggal semula.' : 'Saldo dan laporan ikut berubah. Pulihkan dari menu Jurnal kapan saja.',
          13,
          muted,
        ),
        gap(16),
        LajurAction(
          restore ? 'Pulihkan' : 'Pindahkan',
          () => Navigator.pop(c, true),
        ),
        TextButton(
          onPressed: () => Navigator.pop(c),
          child: const Text('Batal'),
        ),
      ],
    );
    if (ok == true && context.mounted) {
      await controller.revise(book, line, restore: restore);
      notice(
        restore ? 'Transaksi dipulihkan.' : 'Transaksi dipindahkan ke sampah.',
      );
    }
  }

  Future<void> tools(List<Line> rows) async {
    final income = rows
        .where((l) => l.value > 0)
        .fold<int>(0, (s, l) => s + l.value);
    final expense = rows
        .where((l) => l.value < 0 && !l.transfer)
        .fold<int>(0, (s, l) => s - l.value);
    final action = await sheet<String>(
      context,
      'Ringkasan jurnal',
      (c) => [
        txt('${rows.length} transaksi sesuai filter', 14, white, 620),
        info('Masuk', rp(income)),
        info('Keluar', rp(expense)),
        info('Arus bersih', rp(income - expense)),
        txt(
          'Transfer antar rekening tidak dihitung sebagai pemasukan atau pengeluaran.',
          12,
          muted,
        ),
        gap(14),
        if (rows.isNotEmpty)
          LajurAction('Ekspor hasil CSV', () => Navigator.pop(c, 'export')),
        TextButton(
          onPressed: () => Navigator.pop(c, 'trash'),
          child: Text('Sampah lokal (${book.trash.length})'),
        ),
      ],
    );
    if (action == null || !context.mounted) return;
    if (action == 'trash') {
      final line = await sheet<Line>(
        context,
        'Sampah lokal',
        (c) => [
          if (book.trash.isEmpty) txt('Sampah kosong.', 14, muted),
          for (final e in book.trash)
            ListTile(
              title: txt(e.title, 14),
              subtitle: txt(
                '${book.date(e)} · ${book.banks[e.bank]} · ${e.signed}',
                13,
                muted,
              ),
              onTap: () => Navigator.pop(c, e),
            ),
        ],
      );
      if (line != null && context.mounted) {
        try {
          await _toggle(line, restore: true);
        } catch (_) {
          notice('Pemulihan belum berhasil. Periksa jurnal.');
        }
      }
      return;
    }
    var notes = false;
    final ok = await sheet<bool>(
      context,
      'Periksa ekspor',
      (c) => [
        txt('${rows.length} transaksi · ${zones[book.zone]}', 16, white, 640),
        gap(10),
        txt(
          'Nama rekening dan nominal akan disalin ke papan klip. Aplikasi lain dapat membacanya. Gunakan hanya data percobaan.',
          13,
          muted,
        ),
        StatefulBuilder(
          builder: (c, set) => SwitchListTile(
            title: txt('Sertakan catatan', 14),
            value: notes,
            onChanged: (v) => set(() => notes = v),
          ),
        ),
        LajurAction('Salin CSV', () => Navigator.pop(c, true)),
      ],
    );
    if (ok == true && context.mounted) {
      try {
        await Clipboard.setData(
          ClipboardData(text: localCsv(book, rows, notes: notes)),
        );
        notice('CSV disalin ke papan klip.');
      } catch (_) {
        notice('CSV belum tersalin.');
      }
    }
  }
}
