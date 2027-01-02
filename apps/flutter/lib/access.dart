part of 'server.dart';

const _roles = {
  'read': 'Lihat saja',
  'write': 'Lihat dan tulis',
  'manage': 'Kelola akses',
};
const _grants = {'read': 'Lihat saja', 'write': 'Tulis transaksi sendiri'};

extension _Access on _ServerPageState {
  Future<Json?> pickItem(
    String title,
    List<Json> data,
    String Function(Json) label,
  ) async {
    if (!mounted || hidden) return null;
    if (data.isEmpty) {
      warn('Belum ada data untuk $title.');
      return null;
    }
    final index = await options(context, title, data.map(label).toList(), -1);
    if (index == null || !mounted) return null;
    return data[index];
  }

  Future<void> access() async {
    final i = await options(context, 'Rekening dan akses', [
      'Kelola rekening saya',
      'Undangan masuk',
      'Undangan terkirim',
      'Dibagikan kepada saya',
      'Sesi aktif',
      'Ubah kata sandi',
      if (widget.local != null) 'Bandingkan saldo antar buku',
    ], -1);
    if (i == null || !mounted) return;
    try {
      switch (i) {
        case 0:
          await manageAccount();
        case 1:
          await invitations(true);
        case 2:
          await invitations(false);
        case 3:
          await shared();
        case 4:
          await sessions();
        case 5:
          await changePassword();
        case 6:
          await compareAccountBalances();
      }
    } catch (e) {
      if (mounted) await run(() => Future.error(e));
    }
  }

  Future<void> compareAccountBalances() async {
    final generation = _generation;
    final local = widget.local;
    if (local == null || !active(generation)) return;
    final seen = local.current;
    if (seen.accounts.isEmpty || book.usable.isEmpty) {
      return warn('Perlu satu rekening lokal dan satu rekening server aktif.');
    }
    final index = await options(context, 'Pilih rekening di perangkat', [
      for (final account in seen.accounts) account.name,
    ], -1);
    if (index == null || !mounted || !active(generation)) return;
    final server = await pickItem(
      'Pilih rekening server',
      book.usable,
      (a) => a['name'] as String,
    );
    if (server == null || !mounted || !active(generation)) return;
    final owner = api.owner;
    final id = server['id'] as String;
    final row = await api.request('/accounts/${Uri.encodeComponent(id)}');
    if (!mounted || !active(generation) || api.owner.scope != owner.scope) {
      return;
    }
    if (row is! Json ||
        row['id'] != id ||
        row['userId'] != owner.actor ||
        row['type'] != 'system' ||
        row['currencyCode'] != 'IDR' ||
        row['status'] != 'active' ||
        row['accountCategory'] != server['accountCategory']) {
      return warn('Rekening server berubah. Muat ulang dan pilih kembali.');
    }
    final fresh = local.current;
    if (widget.local != local ||
        index >= fresh.accounts.length ||
        fresh.accounts[index] != seen.accounts[index]) {
      return warn('Rekening lokal berubah. Pilih kembali.');
    }

    final openingLocal = fresh.accounts[index].opening * 100;
    final balanceLocal = fresh.balance(index) * 100;
    final openingServer = reportCents(row['initialBalance']);
    final balanceServer = reportCents(row['currentBalance']);
    final openingDiff = openingServer - openingLocal;
    final balanceDiff = balanceServer - balanceLocal;
    await sheet<void>(
      context,
      'Perbandingan saldo',
      (c) => [
        group(
          [
            txt('Selisih saldo server terhadap lokal', 13, muted),
            figure(
              reportRupiah(balanceDiff),
              28,
              balanceDiff == 0 ? white : corn,
            ),
            gap(8),
            info('Selisih saldo awal', reportRupiah(openingDiff), inset: 5),
            info(
              'Selisih mutasi bersih',
              reportRupiah(balanceDiff - openingDiff),
              inset: 5,
            ),
          ],
          color: raised,
          pad: 12,
        ),
        gap(12),
        _accountAmounts(
          'Perangkat · ${fresh.accounts[index].name}',
          openingLocal,
          balanceLocal,
        ),
        gap(8),
        _accountAmounts(
          'Server · ${row['name']}',
          openingServer,
          balanceServer,
        ),
      ],
    );
  }

  Widget _accountAmounts(String name, int opening, int balance) => group(
    [
      txt(name, 14, white, 650),
      info('Saldo awal', reportRupiah(opening), inset: 5),
      info('Mutasi bersih', reportRupiah(balance - opening), inset: 5),
      info('Saldo tercatat', reportRupiah(balance), inset: 5),
    ],
    color: raised,
    pad: 12,
  );

  Future<void> manageAccount() async {
    final owned = rowsOf(await api.request('/accounts'))
        .where(
          (a) =>
              a['userId'] == api.owner.actor &&
              a['type'] == 'system' &&
              a['currencyCode'] == 'IDR' &&
              !const [
                'loan',
                'vehicle',
                'investment',
              ].contains(a['accountCategory']),
        )
        .toList();
    final a = await pickItem(
      'Rekening saya',
      owned,
      (a) =>
          "${a['name']} · ${a['status'] == 'active' ? rp(rupiah(a['currentBalance'])) : 'Arsip'}",
    );
    if (a == null || !mounted) return;
    final active = a['status'] == 'active',
        excluded = a['excludeFromStats'] == true;
    final actions = [
      'Ganti nama',
      active ? 'Arsipkan' : 'Aktifkan kembali',
      if (active) ...[
        excluded ? 'Sertakan dalam saldo' : 'Kecualikan dari saldo',
        'Undang pengguna',
        'Kelola anggota',
      ],
    ];
    final index = await options(context, a['name'], actions, -1);
    if (index == null || !mounted) return;
    if (index == 3) return invite(a);
    if (index == 4) return members(a);
    final Json body;
    if (index == 0) {
      final values = await _form(context, 'Ganti nama', {
        'name': _Field('Nama rekening', initial: a['name']),
      });
      if (!mounted || values == null || values['name'] == a['name']) return;
      body = {'name': values['name']};
    } else {
      body = index == 1
          ? {'status': active ? 'archived' : 'active'}
          : {'excludeFromStats': !excluded};
    }
    if (!await _review(context, actions[index], [
          info('Rekening', a['name']),
          info('Saldo', rp(rupiah(a['currentBalance']))),
          if (index == 0) info('Nama baru', body['name']),
          if (index == 1 && active)
            txt(
              'Riwayat tetap ada. Rekening keluar dari daftar aktif dan saldo gabungan.',
              13,
              muted,
            ),
        ], action: 'Terapkan') ||
        !mounted) {
      return;
    }
    await run(() async {
      await api.request("/accounts/${a['id']}", body: body, method: 'PUT');
      notice = 'Rekening diperbarui.';
    });
  }

  Json grant(String role) => {
    'permission': role,
    'policy': role == 'write' ? {'transactionsWriteScope': 'own'} : null,
  };

  Future<void> invite(Json a) async {
    final fields = await _form(context, 'Bagikan rekening', {
      'email': const _Field('Email penerima'),
      'role': const _Field('Akses', choices: _grants),
    });
    if (!mounted || fields == null) return;
    final role = fields['role']!;
    if (!await _review(context, 'Kirim undangan?', [
          info('Rekening', a['name']),
          info('Penerima', fields['email']!),
          info('Akses', _grants[role]!),
          txt(
            'Penerima bisa melihat saldo dan riwayat setelah menerima undangan. Server dapat mengirim email.',
            13,
            muted,
          ),
        ], action: 'Kirim undangan') ||
        !mounted) {
      return;
    }
    await run(() async {
      final result = await api.exchange(
        '/share/invitations',
        body: {
          'inviteeEmail': fields['email'],
          'resourceType': 'account',
          'resourceId': a['id'],
          ...grant(role),
        },
      );
      notice = result['emailOutcome'] == 'sent'
          ? 'Email undangan terkirim.'
          : 'Undangan dibuat. Email belum terkirim.';
    });
  }

  Future<void> members(Json a) async {
    final path = "/share/resources/account/${a['id']}/members";
    final data = rowsOf((await api.exchange(path))['members'])
        .where((m) => m['role'] == 'recipient')
        .toList();
    final m = await pickItem(
      'Anggota',
      data,
      (m) => "${m['user']['username']} · ${_roles[m['permission']]}",
    );
    if (!mounted || m == null) return;
    final roles = {..._grants, 'remove': 'Cabut akses'};
    final choice = await options(
      context,
      'Ubah izin',
      roles.values.toList(),
      -1,
    );
    if (!mounted || choice == null) return;
    final role = roles.keys.elementAt(choice);
    if (!await _review(context, roles[role]!, [
          info('Rekening', a['name']),
          info('Pengguna', m['user']['username']),
          info('Izin saat ini', _roles[m['permission']] ?? '—'),
        ], action: 'Terapkan') ||
        !mounted) {
      return;
    }
    await run(() async {
      final endpoint = "$path/${m['user']['id']}";
      if (role == 'remove') {
        await api.request(endpoint, method: 'DELETE');
      } else {
        await api.request(endpoint, method: 'PATCH', body: grant(role));
      }
      notice = 'Akses diperbarui.';
    });
  }

  Future<void> invitations(bool incoming) async {
    final items =
        rowsOf(
              await api.request(
                '/share/invitations/${incoming ? 'received' : 'sent'}',
              ),
            )
            .where(
              (i) => i['resourceType'] == 'account' && i['status'] == 'pending',
            )
            .toList();
    final row = await pickItem(
      'Undangan rekening',
      items,
      (r) =>
          "${r['resourceName'] ?? 'Rekening'} · ${incoming ? (r['owner']?['username'] ?? '—') : r['inviteeEmail']}",
    );
    if (!mounted || row == null) return;
    final result = await sheet<bool>(
      context,
      incoming ? 'Undangan masuk' : 'Menunggu jawaban',
      (c) => [
        info('Rekening', row['resourceName'] ?? '—'),
        info(
          incoming ? 'Pemilik' : 'Penerima',
          incoming ? (row['owner']?['username'] ?? '—') : row['inviteeEmail'],
        ),
        info('Izin', _roles[row['permission']] ?? '—'),
        if (incoming) LajurAction('Terima', () => Navigator.pop(c, true)),
        TextButton(
          onPressed: () => Navigator.pop(c, false),
          child: Text(incoming ? 'Tolak' : 'Batalkan undangan'),
        ),
      ],
    );
    if (!mounted || result == null) return;
    await run(() async {
      if (incoming) {
        await api.request(
          "/share/invitations/${row['token']}/${result ? 'accept' : 'decline'}",
          body: {},
        );
      } else {
        await api.request("/share/invitations/${row['id']}", method: 'DELETE');
      }
      notice = result
          ? 'Undangan diterima. Buka Dibagikan kepada saya.'
          : incoming
          ? 'Undangan ditolak.'
          : 'Undangan dibatalkan.';
    });
  }

  Future<void> shared() async {
    final resources = rowsOf(await api.request('/share/shared-with-me'))
        .where((r) => r['resourceType'] == 'account')
        .toList();
    final row = await pickItem(
      'Dibagikan kepada saya',
      resources,
      (r) => "${r['resourceName']} · ${r['owner']['username']}",
    );
    if (!mounted || row == null) return;
    final id = row['resourceId'];
    final a = await api.exchange('/accounts/$id');
    if (a['currencyCode'] != 'IDR' || a['id'] != id) throw const Refusal(422);
    final entries = (await book.journal(bank: id))
        .where((e) => e['accountId'] == id)
        .toList();
    if (!mounted) return;
    final leave = await sheet<bool>(
      context,
      a['name'],
      (c) => [
        info('Pemilik', row['owner']['username']),
        info('Izin', _roles[row['permission']] ?? '—'),
        figure(rp(rupiah(a['currentBalance'])), 26),
        gap(12),
        txt(
          'Hanya pratinjau · hingga 30 transaksi terbaru. Saldo terpisah dari rekening sendiri.',
          12,
          muted,
        ),
        for (final e in entries)
          info(
            dateLabel(localTime(DateTime.parse(e['time']), book.zone)),
            rp(
              rupiah(e['amount']) *
                  (e['transactionType'] == 'expense' ? -1 : 1),
            ),
          ),
        TextButton(
          onPressed: () => Navigator.pop(c, true),
          child: const Text('Tinggalkan rekening'),
        ),
      ],
    );
    if (leave != true || !mounted) return;
    if (!await _review(context, 'Tinggalkan rekening?', [
          txt('Akses ke ${a['name']} akan berakhir.'),
        ], action: 'Tinggalkan') ||
        !mounted) {
      return;
    }
    await run(() async {
      await api.request('/share/shared-with-me/account/$id/leave', body: {});
      notice = 'Akses berakhir.';
    });
  }

  Future<void> sessions() async {
    final devices = await api.sessionDates();
    if (!mounted) return;
    if (!await _review(context, 'Sesi aktif', [
          for (final d in devices)
            info(
              'Aktif terakhir',
              '${dateLabel(localTime(d, book.zone))} · ${timeLabel(localTime(d, book.zone))} ${zones[book.zone]}',
            ),
          txt(
            'Semua sesi lain akan berakhir. Perangkat ini tetap masuk.',
            13,
            muted,
          ),
        ], action: 'Akhiri sesi lain') ||
        !mounted) {
      return;
    }
    await run(() async {
      await api.revokeOthers();
      notice = 'Sesi lain diakhiri.';
    });
  }
}
