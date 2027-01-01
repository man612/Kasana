import 'package:flutter_lucide/flutter_lucide.dart';
import 'package:material_ui/material_ui.dart';

import 'book.dart';
import 'components.dart';

class AccountsView extends StatelessWidget {
  final Book book;
  final bool private;
  final int bank;
  final ScrollController scroll;
  final double inset;
  final ValueChanged<int> choose;
  final VoidCallback createAccount;
  final VoidCallback? editAccount;
  final Widget Function(Line, {bool reverse}) transaction;
  const AccountsView({
    super.key,
    required this.book,
    required this.private,
    required this.bank,
    required this.scroll,
    required this.inset,
    required this.choose,
    required this.createAccount,
    this.editAccount,
    required this.transaction,
  });
  String show(int value) => private ? '••••••' : rp(value);
  @override
  Widget build(BuildContext context) {
    final banks = book.banks;
    final rows = book.lines
        .where((e) => e.involved(bank))
        .toList(growable: false);
    return ListView.builder(
      controller: scroll,
      padding: EdgeInsets.fromLTRB(inset, 3, inset, 94),
      itemCount: 2 + rows.length,
      itemBuilder: (context, index) {
        if (index == 0) {
          return group([
            gap(14),
            txt('Saldo gabungan', 12, muted),
            gap(6),
            figure(show(book.total), 23),
            gap(14),
            if (!private &&
                banks.length == 2 &&
                book.balance(0) > 0 &&
                book.balance(1) > 0)
              ClipRRect(
                borderRadius: BorderRadius.circular(6),
                child: Row(
                  children: [
                    for (int i = 0; i < 2; i++)
                      Expanded(
                        flex: book.balance(i),
                        child: Container(
                          height: 9,
                          color: i == 0 ? corn : lemon,
                        ),
                      ),
                  ],
                ),
              ),
            gap(10),
            for (int i = 0; i < banks.length; i++)
              button(
                '${banks[i]}, ${show(book.balance(i))}, tampilkan mutasi',
                () => choose(i),
                AnimatedContainer(
                  duration: timing(context),
                  decoration: fill(bank == i ? raised : panel, 17),
                  padding: const EdgeInsets.symmetric(
                    vertical: 13,
                    horizontal: 12,
                  ),
                  child: Row(
                    children: [
                      if (!private)
                        Stack(
                          alignment: Alignment.bottomCenter,
                          children: [
                            SizedBox(
                              width: 66,
                              height: 42,
                              child: Align(
                                alignment: Alignment.topCenter,
                                child: ClipRRect(
                                  borderRadius: const BorderRadius.vertical(
                                    top: Radius.circular(7),
                                  ),
                                  child: Art(book.accounts[i].art, 66),
                                ),
                              ),
                            ),
                            Container(
                              width: 66,
                              height: 23,
                              alignment: Alignment.centerRight,
                              padding: const EdgeInsets.only(right: 6),
                              decoration: BoxDecoration(
                                color: i == 0
                                    ? const Color(0xff1b527a)
                                    : const Color(0xff664225),
                                borderRadius: const BorderRadius.vertical(
                                  bottom: Radius.circular(7),
                                ),
                              ),
                              child: Container(
                                width: 13,
                                height: 3,
                                decoration: fill(i == 0 ? corn : lemon),
                              ),
                            ),
                          ],
                        )
                      else
                        disc(LucideIcons.wallet),
                      gap(12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            txt(banks[i], 12, muted),
                            gap(4),
                            figure(show(book.balance(i)), 15),
                          ],
                        ),
                      ),
                      if (i == bank)
                        disc(
                          LucideIcons.check,
                          size: 22,
                          glyph: 14,
                          base: white,
                          ink: bg,
                        ),
                    ],
                  ),
                ),
                selected: i == bank,
                id: 'account$i',
              ),
            if (!private)
              button(
                'Tambah rekening',
                createAccount,
                Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    const Icon(LucideIcons.plus, color: corn, size: 17),
                    gap(7),
                    txt('Tambah rekening', 13, corn, 620),
                  ],
                ),
                id: 'new-account',
              ),
            gap(6),
          ]);
        }
        const corner = Radius.circular(24);
        if (index == 1) {
          return Container(
            margin: const EdgeInsets.only(top: 12),
            padding: const EdgeInsets.fromLTRB(16, 19, 16, 13),
            decoration: BoxDecoration(
              color: panel,
              borderRadius: BorderRadius.vertical(
                top: corner,
                bottom: rows.isEmpty ? corner : Radius.zero,
              ),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: txt('Mutasi ${banks[bank]}', 14, white, 610),
                    ),
                    if (!private && editAccount != null)
                      IconButton(
                        tooltip: 'Ubah nama dan kartu',
                        onPressed: editAccount,
                        icon: const Icon(
                          LucideIcons.pencil,
                          size: 18,
                          color: corn,
                        ),
                      ),
                  ],
                ),
                if (rows.isEmpty) ...[
                  gap(14),
                  txt('Belum ada mutasi', 13, muted),
                ],
              ],
            ),
          );
        }
        final row = rows[index - 2];
        return Container(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          decoration: BoxDecoration(
            color: panel,
            borderRadius: BorderRadius.vertical(
              bottom: index == rows.length + 1 ? corner : Radius.zero,
            ),
          ),
          child: transaction(row, reverse: row.bank != bank),
        );
      },
    );
  }
}
