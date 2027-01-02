part of 'server.dart';

extension _ComparePortfolio on _ServerPageState {
  Future<void> comparePortfolio(String id, String name) async {
    final generation = _generation;
    final local = widget.local;
    if (local == null) return;
    final comparison = await PortfolioComparison.load(
      book,
      id,
      local.current.portfolio,
    );
    if (!mounted || !active(generation)) return;
    final delta = comparison.serverValue - comparison.localValue;

    while (active(generation)) {
      if (!mounted) return;
      final position = await sheet<PositionDifference>(
        context,
        'Rekonsiliasi posisi',
        (c) => [
          txt('Lokal dan $name · IDR', 13, muted),
          gap(10),
          group(
            [
              txt('Selisih nilai server terhadap lokal', 13, muted),
              figure(rp(delta), 30, delta == 0 ? white : corn),
              gap(8),
              info('Nilai posisi lokal', rp(comparison.localValue), inset: 5),
              info('Nilai posisi server', rp(comparison.serverValue), inset: 5),
            ],
            color: raised,
            pad: 12,
          ),
          gap(10),
          if (comparison.positions.isEmpty)
            txt('Belum ada posisi terbuka.', 13, muted)
          else ...[
            txt(
              '${comparison.differences} dari ${comparison.positions.length} posisi berbeda',
              13,
              white,
              630,
            ),
            txt('Posisi dipasangkan berdasarkan kode aset.', 12, muted),
            for (final row in comparison.positions)
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: txt(row.symbol, 15),
                subtitle: txt(
                  row.status.label,
                  13,
                  row.status == PositionStatus.matching ? muted : corn,
                ),
                trailing: const Icon(LucideIcons.chevron_right, size: 16),
                onTap: () => Navigator.pop(c, row),
              ),
          ],
        ],
      );
      if (!mounted || position == null || !active(generation)) return;
      await sheet<void>(
        context,
        position.symbol,
        (c) => [
          txt(position.status.label, 13, corn),
          gap(8),
          _positionAmounts('Lokal', position.local),
          gap(8),
          _positionAmounts('Server · $name', position.server),
        ],
      );
    }
  }

  Widget _positionAmounts(String label, PositionAmounts? amounts) => group(
    [
      txt(label, 14, white, 650),
      if (amounts == null)
        txt('Belum ada posisi terbuka.', 13, muted)
      else ...[
        gap(6),
        figure(rp(amounts.value), 23),
        info('Unit', showUnits(amounts.units), inset: 5),
        info('Modal', rp(amounts.cost), inset: 5),
        info('Harga per unit', rp(amounts.price), inset: 5),
      ],
    ],
    color: raised,
    pad: 12,
  );
}
