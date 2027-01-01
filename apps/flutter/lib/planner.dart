import 'package:flutter/services.dart';
import 'package:flutter_lucide/flutter_lucide.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'book.dart';
import 'book_day.dart';
import 'components.dart';
import 'controller.dart';

part 'plan_goals.dart';

class PlannerPage extends ConsumerStatefulWidget {
  const PlannerPage(this.bank, this.limits, {super.key});
  final int bank;
  final Map<String, int> limits;
  @override
  ConsumerState<PlannerPage> createState() => _PlannerState();
}

class _PlannerState extends ConsumerState<PlannerPage> {
  BookController get controller => ref.read(bookProvider.notifier);
  int tab = 0, month = today;
  bool busy = false;
  void selectMonth(int i) => setState(() => month = i);
  static const sections = ['Jadwal', 'Anggaran', 'Target'];

  Future<void> apply(Future<void> Function() save) async {
    if (busy) return;
    setState(() => busy = true);
    try {
      await save();
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('Belum tersimpan. Periksa kembali data dan saldo.'),
          ),
        );
      }
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<bool> review(String title, List<Widget> rows, String action) async =>
      await sheet<bool>(
            context,
            title,
            (c) => [
              ...rows,
              gap(16),
              LajurAction(action, () => Navigator.pop(c, true)),
              TextButton(
                onPressed: () => Navigator.pop(c),
                child: const Text('Kembali'),
              ),
            ],
          ) ==
          true &&
      mounted;

  Future<void> createSchedule() async {
    final book = controller.current.refresh(controller.workspace.clock());
    await showModalBottomSheet<Line>(
      context: context,
      useSafeArea: true,
      isScrollControlled: true,
      enableDrag: false,
      isDismissible: false,
      backgroundColor: Colors.transparent,
      builder: (_) => EntrySheet(
        book: book,
        initialBank: widget.bank,
        showPipit: false,
        schedule: controller.schedule,
      ),
    );
  }

  Future<void> inspect(Book book, Schedule plan) async {
    final row = plan.template;

    final action = await sheet<String>(
      context,
      row.title,
      (c) => [
        figure(row.transfer ? rp(row.value.abs()) : row.signed, 26),
        info('Rekening', book.banks[row.bank]),
        if (row.transfer) info('Tujuan', book.banks[row.destination!]),
        info('Kategori', categories[row.category]),
        info('Pembayaran', row.via),
        info('Frekuensi', plan.interval.label),
        if (plan.active)
          BookDay(
            zone: book.zone,
            clock: controller.workspace.clock,
            builder: (day) {
              final timing = DueTiming.compare(plan.due, day);
              return Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  info('Jatuh tempo', dateLabel(plan.due)),
                  if (plan.readyOn(day)) ...[
                    txt(
                      '${timing.label} · ${zones[book.zone]}',
                      14,
                      timing == DueTiming.late ? lemon : corn,
                      600,
                    ),
                    gap(12),
                    LajurAction(
                      'Catat periode ini',
                      () => Navigator.pop(c, 'record'),
                    ),
                    TextButton(
                      onPressed: () => Navigator.pop(c, 'skip'),
                      child: const Text('Lewati periode'),
                    ),
                  ] else
                    txt(
                      'Bisa dicatat mulai tanggal jatuh tempo (${zones[book.zone]}).',
                      13,
                      muted,
                    ),
                ],
              );
            },
          ),
        if (plan.active)
          TextButton(
            onPressed: () => Navigator.pop(c, 'stop'),
            child: txt('Hentikan jadwal', 14, red),
          ),
        if (plan.history.isNotEmpty) ...[
          gap(12),
          txt('Riwayat periode', 16, white, 650),
          for (final event in plan.history.reversed.take(24))
            info(
              dateLabel(event.due),
              event.entry == null
                  ? 'Dilewati'
                  : '${rp(event.value!)} · ${dateLabel(book.local(event.resolved))}',
            ),
          if (plan.history.length > 24)
            txt('Menampilkan 24 periode terakhir.', 12, muted),
        ],
      ],
    );
    if (action == null || !mounted) return;
    if (action != 'record') {
      final stop = action == 'stop';
      if (await review(stop ? 'Hentikan jadwal?' : 'Lewati periode?', [
        info('Jadwal', row.title),
        info('Jatuh tempo', dateLabel(plan.due)),
        txt(
          stop
              ? 'Jadwal berhenti permanen. Riwayat dan saldo tetap.'
              : 'Periode ini tidak akan dicatat. Saldo tetap.',
          13,
          muted,
        ),
      ], stop ? 'Hentikan' : 'Lewati')) {
        await apply(() => controller.resolve(book, plan, stop: stop));
      }
      return;
    }
    var value = row.value.abs().toString();
    final actual = await sheet<int>(
      context,
      'Nominal aktual',
      (c) => [
        info('Rencana', rp(row.value.abs())),
        StatefulBuilder(
          builder: (c, refresh) => Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              _number(
                'Nominal dicatat',
                value,
                (v) => refresh(() => value = v),
              ),
              gap(12),
              LajurAction(
                'Periksa',
                (int.tryParse(value) ?? 0) > 0
                    ? () => Navigator.pop(c, int.parse(value))
                    : null,
              ),
            ],
          ),
        ),
      ],
    );
    if (actual == null || !mounted) return;
    final delta = row.value.sign * actual;
    final balance = book.balance(row.bank) + delta;
    if (await review('Periksa pencatatan', [
      figure(rp(delta), 25),
      info('Jadwal', row.title),
      info('Periode', dateLabel(plan.due)),
      info('Rekening', book.banks[row.bank]),
      info('Saldo akhir', rp(balance)),
      if (row.transfer) ...[
        info('Tujuan', book.banks[row.destination!]),
        info('Saldo tujuan', rp(book.balance(row.destination!) - delta)),
      ],
      if (balance < 0) txt('Saldo rekening akan negatif.', 13, lemon),
      txt(
        'Dicatat di jurnal dengan waktu sekarang. Nominal jadwal berikutnya tetap. Tidak ada pengiriman uang.',
        13,
        muted,
      ),
    ], 'Simpan transaksi')) {
      await apply(() => controller.resolve(book, plan, amount: actual));
    }
  }

  List<Widget> schedules(Book book) {
    final active = book.schedules.where((s) => s.active).toList()
      ..sort((a, b) => a.due.compareTo(b.due));
    final ready = active.where((s) => s.ready(book)).toList();
    final net = ready
        .where((s) => !s.template.transfer)
        .fold<int>(0, (sum, s) => sum + s.template.value);
    final past = book.schedules.where((s) => !s.active);
    Widget tile(Schedule s) {
      final line = s.template;
      final status = s.active
          ? '${dateLabel(s.due)} · ${s.interval.label}'
          : s.finished
          ? 'Selesai'
          : 'Dihentikan';
      return Padding(
        padding: const EdgeInsets.only(top: 10),
        child: group([
          button(
            line.title,
            () => inspect(book, s),
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 10),
              child: Row(
                children: [
                  disc(symbols[line.category], ink: tones[line.category]),
                  gap(10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        txt(line.title, 15, white, 620),
                        gap(4),
                        txt(status, 13, muted),
                        if (s.ready(book)) ...[
                          gap(4),
                          txt(
                            DueTiming.compare(s.due, book.current).label,
                            13,
                            lemon,
                            600,
                          ),
                        ],
                        gap(6),
                        figure(
                          line.transfer ? rp(line.value.abs()) : line.signed,
                          16,
                          line.value > 0 ? mint : white,
                        ),
                      ],
                    ),
                  ),
                  const Icon(LucideIcons.chevron_right, size: 18, color: muted),
                ],
              ),
            ),
          ),
        ]),
      );
    }

    return [
      group([
        gap(10),
        txt(ready.isEmpty ? 'Jadwal aktif' : 'Perlu konfirmasi', 13, muted),
        gap(4),
        figure(
          ready.isEmpty
              ? '${active.length} jadwal'
              : '${ready.length} jatuh tempo',
          24,
          ready.isEmpty ? white : lemon,
        ),
        if (ready.isNotEmpty) info('Arus bersih rencana', rp(net)),
        gap(6),
        txt(
          'Satu periode terdekat per jadwal. Saldo tetap sampai kamu mencatatnya.',
          13,
          muted,
        ),
        gap(16),
        LajurAction('Buat jadwal', createSchedule),
        gap(10),
      ]),
      for (final s in active) tile(s),
      if (past.isNotEmpty) ...[
        gap(22),
        txt('Riwayat jadwal', 16, white, 650),
        for (final s in past) tile(s),
      ],
    ];
  }

  @override
  Widget build(BuildContext context) {
    final book = ref.watch(bookProvider);
    return Scaffold(
      appBar: AppBar(
        title: txt('Rencana', 19, white, 700),
        backgroundColor: bg,
        foregroundColor: white,
      ),
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 490),
            child: AbsorbPointer(
              absorbing: busy,
              child: Column(
                children: [
                  Container(
                    margin: const EdgeInsets.fromLTRB(12, 4, 12, 14),
                    padding: const EdgeInsets.all(4),
                    decoration: fill(panel, 30),
                    child: Row(
                      children: [
                        for (final (i, title) in sections.indexed)
                          Expanded(
                            child: button(
                              title,
                              () => setState(() => tab = i),
                              AnimatedContainer(
                                duration: timing(context, 160),
                                height: 48,
                                alignment: Alignment.center,
                                decoration: fill(tab == i ? white : panel),
                                child: FittedBox(
                                  child: txt(
                                    title,
                                    13,
                                    tab == i ? bg : muted,
                                    620,
                                  ),
                                ),
                              ),
                              id: 'plan-$i',
                              selected: i == tab,
                            ),
                          ),
                      ],
                    ),
                  ),
                  if (tab == 1) monthPicker(book),
                  Expanded(
                    child: ListView(
                      key: ValueKey((tab, month)),
                      padding: const EdgeInsets.fromLTRB(14, 0, 14, 24),
                      children: switch (tab) {
                        0 => schedules(book),
                        1 => budgets(book),
                        _ => goals(book),
                      },
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

Widget _number(
  String name,
  String initial,
  ValueChanged<String> changed, {
  bool percent = false,
  String? fieldId,
}) => TextFormField(
  initialValue: initial,
  key: ValueKey(fieldId ?? name),
  keyboardType: TextInputType.number,
  inputFormatters: [
    TextInputFormatter.withFunction(
      (old, next) =>
          (percent ? RegExp(r'^\d{0,3}$') : RegExp(r'^\d{0,12}$')).hasMatch(
            next.text,
          )
          ? next
          : old,
    ),
  ],
  decoration: InputDecoration(
    labelText: name,
    prefixText: percent ? null : 'Rp ',
    suffixText: percent ? '%' : null,
  ),
  onChanged: changed,
);
