import '../book.dart' show Holding, Portfolio, maxValue;
import 'reviewed.dart';
import 'server_book.dart';

typedef PositionAmounts = ({int units, int cost, int price, int value});

enum PositionStatus {
  different('Berbeda'),
  localOnly('Hanya lokal'),
  serverOnly('Hanya server'),
  matching('Cocok');

  final String label;
  const PositionStatus(this.label);
}

class PositionDifference {
  final String symbol;
  final PositionAmounts? local, server;

  const PositionDifference(this.symbol, this.local, this.server);

  PositionStatus get status => switch ((local, server)) {
    (null, _) => PositionStatus.serverOnly,
    (_, null) => PositionStatus.localOnly,
    _ when local == server => PositionStatus.matching,
    _ => PositionStatus.different,
  };
}

class PortfolioComparison {
  final List<PositionDifference> positions;
  final int localValue, serverValue;

  const PortfolioComparison._(
    this.positions,
    this.localValue,
    this.serverValue,
  );

  int get differences => positions
      .where((position) => position.status != PositionStatus.matching)
      .length;

  static Future<PortfolioComparison> load(
    ServerBook book,
    String portfolioId,
    Portfolio local,
  ) async {
    final api = book.session;
    if (api.owner.scope != book.scope) throw const Refusal(403);
    final response = await api.request(
      '/investments/portfolios/$portfolioId/positions',
    );
    if (api.owner.scope != book.scope) throw const Refusal(403);
    if (response is! List) throw const Refusal(502);

    final localPositions = {
      for (final entry in local.holdings.entries)
        if (entry.value.units > 0)
          entry.key: (
            units: entry.value.units,
            cost: entry.value.cost,
            price: entry.value.price,
            value: entry.value.value,
          ),
    };
    final remote = <String, PositionAmounts>{};
    for (final row in response) {
      if (row is! Json) throw const Refusal(502);
      final symbol = row['symbol'];
      final units = rupiah(row['units']);
      final cost = rupiah(row['cost']);
      final price = rupiah(row['price']);
      final value = rupiah(row['value']);
      if (symbol is! String ||
          !RegExp(r'^[A-Z0-9][A-Z0-9.-]{0,19}$').hasMatch(symbol) ||
          remote.containsKey(symbol) ||
          units < 1 ||
          units >= 1000000000000000 ||
          cost < 0 ||
          cost > maxValue ||
          price < 0 ||
          price > maxValue ||
          value < 0 ||
          value > maxValue) {
        throw const Refusal(502);
      }
      try {
        if (Holding(units: units, price: price).value != value) {
          throw const Refusal(502);
        }
      } on FormatException {
        throw const Refusal(502);
      }
      remote[symbol] = (units: units, cost: cost, price: price, value: value);
    }
    final positions =
        [
          for (final symbol in {...localPositions.keys, ...remote.keys})
            PositionDifference(symbol, localPositions[symbol], remote[symbol]),
        ]..sort((a, b) {
          final order = a.status.index.compareTo(b.status.index);
          return order == 0 ? a.symbol.compareTo(b.symbol) : order;
        });
    return PortfolioComparison._(
      List.unmodifiable(positions),
      local.value,
      remote.values.fold(0, (total, position) => total + position.value),
    );
  }
}
