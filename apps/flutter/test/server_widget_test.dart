import 'dart:convert';
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:lajur/components.dart' show bg, corn, panel;

import 'package:dio/dio.dart';
import 'package:drift/native.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/ledger.dart';
import 'package:lajur/data/bridge.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/server.dart';
import 'package:material_ui/material_ui.dart';

import 'reviewed_test.dart' show Memory;

class _Fixture implements HttpClientAdapter {
  static const importBatch = '24521ada-bdb0-4341-a29a-feb690a722c1';
  static const fullImport = '24521ada-bdb0-4341-a29a-feb690a722c2';
  bool budgeting = false;
  bool budgetGroupDraft = false;
  Json? budgetGroup;
  bool wealthReport = false;
  int? vehicleCents;
  int? mileage = 12520;
  int valuationWrites = 0;
  Json get vehicleAccount => {
    'id': 'car',
    'userId': 1,
    'status': 'active',
    'currencyCode': 'IDR',
    'type': 'system',
    'accountCategory': 'vehicle',
    'name': 'Mobil uji',
    'currentBalance': vehicleCents! / 100,
  };
  Json get vehicle => {
    'id': 'vehicle',
    'accountId': 'car',
    'userId': 1,
    'make': 'Merek uji',
    'model': 'Sedan',
    'purchasePrice': 15000,
    'purchaseDate': '2026-04-01',
    'currentMileage': mileage,
    'depreciationPreset': 'manual',
    'updatedAt': 'rev$valuationWrites',
    'account': vehicleAccount,
  };
  Json get vehicleChange => {
    ...row,
    'id': 'change',
    'accountId': 'car',
    'note': 'Penyesuaian nilai kendaraan',
    'time': '2027-01-03T15:10:00Z',
    'isBalanceAdjustment': true,
    'transferNature': 'transfer_out_wallet',
    'amount': 500.25,
  };
  int? ventureValuation;
  int? ventureFee;
  bool csvImport = false;
  bool duplicatePair = false;
  String? payeeAlias;
  List<String>? ruleOrder;
  List<Json>? imported;
  final caps = [450000, 150000, 225000];
  int writes = 0;
  Json get plan => {
    'id': 'test',
    'name': 'Rumah',
    'type': 'category_caps',
    'currencyCode': 'IDR',
    'cadence': 'months',
    'intervalN': 1,
    'zone': 'WIB',
    'anchorDate': '2027-01-01',
  };
  Json get period => {
    'id': 'jan',
    'startDate': '2027-01-01',
    'endDate': '2027-02-01',
  };
  int balance = 50000;
  int posts = 0;
  int accountDetailReads = 0;
  bool comparisonArchived = false;
  bool goalAllocation = false;
  int goalWrites = 0;
  Json? inventoryItem;
  Json? inventoryValuation;
  Json? inventoryValueBody;
  int inventoryValueAttempts = 0;
  int budgetTotal = 0;
  int budgetTotalWrites = 0;
  Json? manualTracker;
  int trackerPeriodWrites = 0;
  int lookups = 0;
  int checks = 0;
  List<Json>? Function(List<String>)? batch;
  bool offline = false;
  int payments = 0;
  bool correction = false;
  bool completedBill = false;
  int? occurrenceCap;
  bool billAutomatic = false;
  bool changedPassword = false;
  static const stamp = '2027-01-04T02:10:00.000Z';
  Json get openPeriod => {
    'id': payments == 0 ? 'jan' : 'apr',
    'subscriptionId': 'net',
    'status': 'upcoming',
    'dueDate': payments == 0 ? '2027-01-04' : '2027-04-04',
    'updatedAt': stamp,
    'transactionAutoCreated': false,
  };
  bool trashed = false;
  Json get paid => {
    'id': 'jan',
    'subscriptionId': 'net',
    'dueDate': '2027-01-04',
    'status': 'paid',
    'transactionId': 'from-server',
    'transactionAutoCreated': true,
    'transactionInTrash': trashed,
  };
  final failures = <int>[];
  final commands = <String>[];
  Json? rule;
  Json? group;
  bool includeRows = false;
  int price = 1200;
  Json get row => {
    'id': 'from-server',
    'note': correction ? 'Wi-Fi Januari' : 'Nasi',
    'amount': price,
    'userId': 1,
    'currencyCode': 'IDR',
    'accountId': 'a1',
    'transferNature': 'not_transfer',
    'transactionType': 'expense',
    'isPlanned': false,
    'paymentType': 'cash',
    'reviewVersion': 'v1',
    'time': correction ? '2027-01-03T06:00:00Z' : '2026-12-01T06:00:00Z',
    'categoryId': 'c',
  };
  @override
  void close({bool force = false}) {}
  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    expectSync(options.followRedirects, isFalse);
    expectSync(options.uri.origin, 'https://synthetic.invalid');
    final path = options.path.split('?').first;
    if (path == '/auth/sign-in/email') {
      expectSync(options.headers['Cookie'], isNull);
      return ResponseBody.fromString(
        '{}',
        200,
        headers: {
          'set-cookie': ['bt_auth.session_token=fixture; Secure; HttpOnly'],
        },
      );
    }
    expectSync(
      options.headers['Cookie'],
      'bt_auth.session_token=${changedPassword ? 'rotated' : 'fixture'}',
    );
    if (path == '/auth/change-password') {
      expectSync(options.data, {
        'currentPassword': 'fixture-old',
        'newPassword': 'fixture-new',
        'revokeOtherSessions': true,
      });
      changedPassword = true;
      return ResponseBody.fromString(
        '{"token":"rotated","user":{}}',
        200,
        headers: {
          Headers.contentTypeHeader: ['application/json'],
          'set-cookie': ['bt_auth.session_token=rotated; Secure; HttpOnly'],
        },
      );
    }
    final Object? result;
    switch (path) {
      case '/user':
        if (offline) return ResponseBody.fromString('{}', 503);
        result = {'id': 1};
      case '/user/settings':
        result = {'timezone': budgeting ? 'WIB' : 'WIT'};
      case '/user/currencies/base':
        result = {'currencyCode': 'IDR'};
      case '/accounts':
        result = [
          for (final id in [1, 2, if (goalAllocation) 3])
            {
              'id': 'a$id',
              'userId': id == 2 ? 2 : 1,
              'status': 'active',
              'currencyCode': 'IDR',
              'type': 'system',
              'accountCategory': 'cash',
              'name': switch (id) {
                1 => 'Tunai',
                3 => 'Tabungan',
                _ => 'Rahasia',
              },
              'currentBalance': balance,
            },
          if (vehicleCents != null) vehicleAccount,
        ];
      case '/accounts/a1':
        expectSync(options.method, 'GET');
        accountDetailReads++;
        result = {
          'id': 'a1',
          'userId': 1,
          'status': comparisonArchived ? 'archived' : 'active',
          'currencyCode': 'IDR',
          'type': 'system',
          'accountCategory': 'cash',
          'name': 'Tunai',
          'initialBalance': 51000.25,
          'currentBalance': balance,
        };
      case '/inventory':
        if (options.method == 'POST') {
          final body = options.data as Json;
          expectSync(body['name'], 'Kamera');
          expectSync(body['purchaseDate'], '2026-12-15');
          expectSync(body['purchasePrice'], 125000.75);
          inventoryItem = {
            ...body,
            'currencyCode': 'IDR',
            'value': body['purchasePrice'],
            'revision': body['id'],
          };
          result = inventoryItem;
          break;
        }
        result = {
          'items': [if (inventoryItem != null) inventoryItem],
          'next': null,
        };
      case final route when route == '/inventory/${inventoryItem?['id']}':
        expectSync(options.method, 'GET');
        result = {
          'item': inventoryItem,
          'history': [if (inventoryValuation != null) inventoryValuation],
          'next': null,
        };
      case final route when route == '/inventory/${inventoryItem?['id']}/value':
        expectSync(options.method, 'PATCH');
        final body = options.data as Json;
        inventoryValueAttempts++;
        if (inventoryValueBody case final first?) {
          expectSync(body, first);
        } else {
          expectSync(body['revision'], inventoryItem!['revision']);
          expectSync(body['before'], 125000.75);
          expectSync(body['value'], 98000.25);
          inventoryValueBody = Map.of(body);
          inventoryItem!['value'] = body['value'];
          inventoryItem!['revision'] = body['command'];
          inventoryValuation = {
            'id': body['command'],
            'before': body['before'],
            'after': body['value'],
            'changedAt': stamp,
          };
          return ResponseBody.fromString('{}', 503);
        }
        result = inventoryValuation;
      case '/vehicles':
        result = [
          vehicle,
          {
            ...vehicle,
            'userId': 2,
            'account': {
              ...vehicleAccount,
              'userId': 2,
              'name': 'Kendaraan lain',
            },
          },
        ];
      case '/vehicles/vehicle':
        if (options.method == 'PATCH') {
          expectSync(options.data, {'currentMileage': 0});
          mileage = 0;
        }
        result = vehicle;
      case '/accounts/car/balance-adjustment':
        expectSync(options.data, {
          'targetBalance': 11900,
          'note': 'Penyesuaian nilai kendaraan',
          'review': {'balance': 12400.25, 'version': 'rev0'},
        });
        valuationWrites++;
        vehicleCents = 1190000;
        result = {'transaction': vehicleChange};
      case '/goals':
        if (options.method == 'POST') {
          expectSync(goalAllocation, true);
          expectSync(options.data, {
            'name': 'Dana sekolah',
            'currencyCode': 'IDR',
            'targetAmount': 80000,
            'accounts': [
              {'accountId': 'a1', 'sharePercent': 25.5},
              {'accountId': 'a3', 'sharePercent': 40},
            ],
          });
          goalWrites++;
          result = {'id': 'new-goal'};
          break;
        }
        result = [
          {
            'id': 'target',
            'name': 'Dana darurat',
            'currencyCode': 'IDR',
            'targetAmount': 500,
            if (goalAllocation) ...{
              'status': 'paused',
              'accounts': [
                {'accountId': 'a1', 'sharePercent': 30.25},
              ],
            },
          },
          {
            'id': 'empty',
            'name': 'Target baru',
            'currencyCode': 'IDR',
            'targetAmount': 100,
          },
          {
            'id': 'abroad',
            'name': 'Mata uang lain',
            'currencyCode': 'USD',
            'targetAmount': 20,
          },
          if (goalAllocation)
            {
              'id': 'archived',
              'name': 'Target arsip',
              'currencyCode': 'IDR',
              'targetAmount': 100,
              'status': 'archived',
              'accounts': [
                {'accountId': 'a3', 'sharePercent': 100},
              ],
            },
        ];
      case '/goals/target':
        if (options.method == 'PATCH') {
          expectSync(goalAllocation, true);
          expectSync(options.data, {
            'shareReview': {
              'updatedAt': stamp,
              'before': [
                {'accountId': 'a1', 'sharePercent': 30.25},
              ],
            },
            'accounts': [
              {'accountId': 'a1', 'sharePercent': 45},
              {'accountId': 'a3', 'sharePercent': 50},
            ],
          });
          goalWrites++;
          result = {'id': 'target'};
          break;
        }
        expectSync(options.method, 'GET');
        result = {
          'id': 'target',
          'name': 'Dana darurat',
          'currencyCode': 'IDR',
          'targetAmount': 500,
          if (goalAllocation) ...{
            'status': 'paused',
            'updatedAt': stamp,
            'accounts': [
              {'accountId': 'a1', 'sharePercent': 30.25},
            ],
          },
          'insights': {
            'baseCurrencyCode': 'IDR',
            'currentValue': 225.75,
            'monthEndValues': [150, 250.25, 225, 225.75],
            'input': {
              'today': '2027-02-03',
              'months': [
                '2026-11-30',
                '2026-12-31',
                '2027-01-31',
                '2027-02-03',
              ],
              'accounts': [
                {'firstDataDate': '2026-11-14'},
                {'firstDataDate': '2026-12-08'},
              ],
            },
          },
        };
      case '/goals/empty':
        result = {
          'name': 'Target baru',
          'currencyCode': 'IDR',
          'targetAmount': 100,
          'insights': null,
        };
      case '/goals/target/share-changes':
        expectSync(options.method, 'GET');
        final older = Uri.parse(options.path).queryParameters['cursor'] == '21';
        result = {
          'changes': [
            if (goalWrites > 0)
              {
                'changedAt': stamp,
                'before': [
                  {
                    'accountId': 'a1',
                    'accountName': 'Tunai',
                    'sharePercent': older ? 25 : 30.25,
                  },
                ],
                'after': [
                  {
                    'accountId': 'a1',
                    'accountName': 'Tunai',
                    'sharePercent': older ? 30.25 : 45,
                  },
                  if (!older)
                    {
                      'accountId': 'a3',
                      'accountName': 'Tabungan',
                      'sharePercent': 50,
                    },
                ],
              },
          ],
          'next': goalWrites > 0 && !older ? '21' : null,
        };
      case '/trackers':
        if (options.method == 'POST') {
          final body = options.data as Json;
          expectSync(body, {
            'name': 'Pekan makan',
            'limitAmount': 5000,
            'rulesEnabled': false,
            'startDate': '2026-11-30T15:00:00.000Z',
            'endDate': '2026-12-01T14:59:59.999Z',
          });
          manualTracker = {
            ...body,
            'id': 'manual',
            'userId': 1,
            'status': 'active',
            'aiEnabled': false,
          };
          result = manualTracker;
        } else {
          result = [if (manualTracker != null) manualTracker];
        }
      case '/trackers/manual':
        result = manualTracker;
      case '/trackers/manual/stats':
        result = {
          'summary': {
            'actualIncome': 0,
            'actualExpense': 1200.25,
            'transactionsCount': 1,
          },
        };
      case '/trackers/manual/review-period':
        expectSync(options.method, 'PUT');
        expectSync(options.data, {
          'before': {
            'startDate': manualTracker!['startDate'],
            'endDate': manualTracker!['endDate'],
          },
          'start': '2026-12-01',
          'end': '2026-12-02',
          'zone': 'WIT',
        });
        trackerPeriodWrites++;
        manualTracker!['endDate'] = '2026-12-02T14:59:59.999Z';
        result = manualTracker;
      case '/budget-plans':
        result = [plan];
      case '/budget-plans/test':
        result = {
          'plan': plan,
          'accountIds': ['a1'],
        };
      case '/budget-plans/test/periods':
        result = [period];
      case '/budget-plans/test/lines':
        expectSync(options.method, 'POST');
        budgetGroup = options.data as Json;
        result = {'id': '0', ...budgetGroup!};
      case '/budget-plans/test/periods/jan':
      case '/budget-plans/test/periods/jan/review-limits':
        if (options.method == 'PUT') {
          writes++;
          for (final change in rowsOf(options.data['changes'])) {
            caps[int.parse(change['lineId'])] = change['amount'];
          }
        }
        result = {
          'period': period,
          'lines': [
            for (int i = 0; i < 3; i++)
              if (!budgetGroupDraft ||
                  i == 2 ||
                  (i == 0 && budgetGroup != null))
                {
                  'lineId': '$i',
                  'categoryIds': i == 0 && budgetGroup != null
                      ? budgetGroup!['categoryIds']
                      : [
                          ['c', 't', 's'][i],
                        ],
                  'name': i == 0 && budgetGroup != null
                      ? budgetGroup!['name']
                      : ['Dapur', 'Perjalanan', 'Kebutuhan'][i],
                  'assigned': caps[i],
                  'available': caps[i],
                  'assignedSource': 'override',
                },
          ],
        };
      case '/budget-plans/test/periods/jan/total-limit':
        if (options.method == 'PUT') {
          final body = options.data as Json;
          expectSync(body['name'], 'Rumah');
          expectSync(body['zone'], 'WIB');
          expectSync(body['before'], budgetTotal);
          expectSync(body['accounts'], ['a1']);
          expectSync(body['start'], '2027-01-01');
          budgetTotal = body['value'] as int;
          budgetTotalWrites++;
        }
        result = {
          'planId': 'test',
          'periodId': 'jan',
          'name': 'Rumah',
          'zone': 'WIB',
          'start': '2027-01-01',
          'accounts': ['a1'],
          'value': budgetTotal,
          'version': stamp,
        };
      case '/categories':
        result = [
          {'name': 'Makan', 'id': 'c', 'key': 'food'},
          if (csvImport) {'name': 'Lainnya', 'id': 'other', 'key': 'other'},
          if (budgeting) ...[
            {'name': 'Transportasi', 'id': 't', 'key': 'transportation'},
            {'name': 'Belanja', 'id': 's', 'key': 'shopping'},
          ],
        ];
      case '/transactions/transfer-recommendations':
        result = [
          {
            ...row,
            'note': 'Pasangan',
            'id': 'third',
            'amount': 1100,
            'transactionType': 'income',
          },
          {...row, 'userId': 2, 'accountId': 'a2', 'note': 'Rahasia'},
        ];
      case '/automations':
        if (options.method == 'POST') {
          rule = options.data as Json;
          result = rule;
        } else {
          result = [
            for (final id in ruleOrder ?? <String>[])
              {
                'id': id,
                'name': id == 'r1' ? 'Sarapan' : 'Makan siang',
                'isEnabled': false,
              },
          ];
        }
      case '/automations/reorder':
        expectSync(options.method, 'PUT');
        expectSync(options.data, {
          'before': ['r1', 'r2'],
          'ids': ['r2', 'r1'],
        });
        ruleOrder = ['r2', 'r1'];
        result = [
          {'id': 'r2'},
          {'id': 'r1'},
        ];
      case '/automations/preview':
        result = {
          'scannedCount': 1,
          'matchedCount': 1,
          'matches': [row],
        };
      case '/transaction-groups':
        if (options.method == 'POST') {
          group = options.data as Json;
          result = group;
        } else {
          result = [];
        }
      case '/venture/deals':
        result = [
          {
            'id': 'deal-privat',
            'userId': 1,
            'name': 'Seri uji',
            'currencyCode': 'IDR',
            'investmentDate': '2027-01-02',
            'principal': '100000',
          },
          {
            'id': 'other',
            'userId': 1,
            'name': 'Mata uang lain',
            'currencyCode': 'USD',
          },
        ];
      case '/venture/deals/deal-privat':
        expectSync(options.uri.queryParameters, {
          'includeEvents': 'true',
          'includeMetrics': 'true',
        });
        result = {
          'id': 'deal-privat',
          'userId': 1,
          'name': 'Seri uji',
          'currencyCode': 'IDR',
          'investmentDate': '2027-01-02',
          'status': 'outstanding',
          'reviewVersion': 'synthetic-position',
          'principal': '100000',
          'platform': {'name': 'Platform uji'},
          'metrics': {
            'currentValue': '125000.125',
            'costBasis': '100000',
            'totalDistributions': '0',
            'pnlAbsolute': '25000.125',
          },
          'events': [
            {
              'id': 'value-event',
              'dealId': 'deal-privat',
              'userId': 1,
              'currencyCode': 'IDR',
              'eventDate': '2027-01-03',
              'type': 'nav_update',
              'cashFlowMode': 'none',
              'navAfter': '125000.125',
              'notes': 'Nilai penutupan uji',
            },
          ],
        };
      case '/stats/cash-flow':
        final query = options.uri.queryParameters;
        expectSync(options.headers['X-Timezone'], 'WIT');
        expectSync(query['accountIds'], 'a1');
        expectSync(query['excludePlanned'], 'true');
        expectSync(query['granularity'], 'daily');
        final first = DateTime.parse('${query['from']}T00:00Z');
        final last = DateTime.parse('${query['to']}T00:00Z');
        result = {
          'periods': [
            for (
              var date = first;
              !date.isAfter(last);
              date = date.add(const Duration(days: 1))
            )
              {
                'periodStart': dayOf(date),
                'periodEnd': dayOf(date),
                'income': date == last ? 1200.25 : 0,
                'expenses': date == last ? 300 : 0,
                'netFlow': date == last ? 900.25 : 0,
                'categories': [
                  {
                    'categoryId': 'food',
                    'name': 'Pangan uji',
                    'incomeAmount': 0,
                    'expenseAmount': date == last ? 300 : 0,
                  },
                ],
              },
          ],
          'totals': {'income': 1200.25, 'expenses': 300, 'netFlow': 900.25},
        };
      case '/investments/portfolios':
        expectSync(options.method, 'GET');
        result = [
          {'id': 'sample', 'name': 'Portofolio uji'},
        ];
      case '/investments/portfolios/sample/positions':
        expectSync(options.method, 'GET');
        result = [
          {
            'symbol': 'SERVER',
            'units': 1000000,
            'cost': 300,
            'price': 300,
            'value': 300,
          },
          {
            'symbol': 'UJI',
            'units': 1500000,
            'cost': 1503,
            'price': 1001,
            'value': 1502,
          },
          {
            'symbol': 'SAMA',
            'units': 1000000,
            'cost': 800,
            'price': 800,
            'value': 800,
          },
        ];
      case '/stats/investment-contributions':
        expectSync(options.headers['X-Timezone'], 'WIT');
        expectSync(options.uri.queryParameters['granularity'], 'monthly');
        final from = DateTime.parse(
          '${options.uri.queryParameters['from']}T00:00:00Z',
        );
        final to = DateTime.parse(
          '${options.uri.queryParameters['to']}T00:00:00Z',
        );
        final buckets = <Json>[];
        var start = from;
        while (!start.isAfter(to)) {
          final end = DateTime.utc(start.year, start.month + 1, 0);
          final close = end.isAfter(to) ? to : end;
          final total = switch (start.month) {
            1 => 1250.75,
            2 => -250.25,
            _ => 0.0,
          };
          buckets.add({
            'periodStart': dayOf(start),
            'periodEnd': dayOf(close),
            'total': total,
            'savingsNet': start.month == 2 ? -410 : 3100,
            'byPortfolio': [
              if (total != 0) {'portfolioId': 'p1', 'amount': total},
            ],
          });
          start = close.add(const Duration(days: 1));
        }
        result = {
          'portfolios': [
            {'portfolioId': 'p1', 'name': 'Portofolio uji'},
          ],
          'buckets': buckets,
        };
      case '/stats/net-worth-history':
        if (wealthReport) {
          result = {
            'points': [
              {
                'date': options.uri.queryParameters['to'],
                'assetsTotal': 60000.5,
                'liabilitiesTotal': -10000.25,
                'netWorth': 50000.25,
              },
            ],
          };
          break;
        }
        result = {
          'points': [
            {
              'date': '2026-12-31',
              'netWorth': -10000,
              'assetsTotal': 20000,
              'liabilitiesTotal': -30000,
            },
            {
              'date': '2027-01-01',
              'netWorth': 45000,
              'assetsTotal': 50000,
              'liabilitiesTotal': -5000,
            },
          ],
          'degraded': {'missingPrices': true},
        };
      case '/stats/net-worth-reconciliation':
        expectSync(options.uri.queryParameters, {
          'from': '2027-01-10',
          'to': '2027-01-25',
        });
        result = {
          'zone': 'WIT',
          'opening': {
            'date': '2027-01-09',
            'assets': {'cash': 59400.5, 'ventures': 500, 'vehicles': 0},
            'assetsTotal': 59900.5,
            'liabilitiesTotal': -10000.25,
            'netWorth': 49900.25,
          },
          'points': [
            {
              'date': '2027-01-25',
              'assets': {'cash': 59540.5, 'ventures': 460, 'vehicles': 0},
              'assetsTotal': 60000.5,
              'liabilitiesTotal': -10000.25,
              'netWorth': 50000.25,
            },
          ],
          'cash': [
            {
              'periodStart': '2027-01-10',
              'periodEnd': '2027-01-25',
              'income': 200,
              'expenses': 100,
              'netFlow': 100,
            },
          ],
          'portfolio': [
            {'periodEnd': '2027-01-25', 'growth': 0},
          ],
          'venture': [
            {'month': '2027-01', 'cash': 40},
          ],
          'warnings': [],
        };
      case '/stats/net-worth-drivers':
        expectSync(options.uri.queryParameters, {
          'from': '2027-01-10',
          'to': '2027-01-25',
          'granularity': 'monthly',
        });
        result = {
          'buckets': [
            {
              'periodStart': '2027-01-10',
              'periodEnd': '2027-01-25',
              'savings': {'income': 230.5, 'expenses': 130, 'net': 100.5},
              'investments': {
                'priceEffect': 40.25,
                'dividends': 5,
                'feesAndTaxes': 10,
                'growth': 35.25,
                'byPortfolio': [
                  {'portfolioId': 'p1', 'growth': 35.25},
                ],
              },
            },
          ],
          'portfolios': [
            {'portfolioId': 'p1', 'name': 'Portofolio uji'},
          ],
          'degraded': {
            'unpricedSecurities': [
              {'securityId': 's1'},
            ],
            'fxFallbackCurrencies': ['USD'],
          },
        };
      case '/subscriptions':
        result = [
          {
            'name': 'Rahasia',
            'id': 'other',
            'userId': 2,
            'isActive': true,
            'transactionType': 'expense',
            'currentPeriod': {'dueDate': '2027-01-01'},
          },
          {
            'name': 'Lama',
            'id': 'old',
            'userId': 1,
            'isActive': false,
            'transactionType': 'expense',
            'currentPeriod': {'dueDate': '2027-01-02'},
          },
          {
            'name': 'Internet',
            'id': 'net',
            'userId': 1,
            'isActive': !completedBill,
            'completedAt': completedBill ? stamp : null,
            'autoRecord': billAutomatic,
            'updatedAt': stamp,
            'paymentVersion': 'v1',
            'frequency': 'quarterly',
            'transactionType': 'expense',
            'accountId': 'a1',
            'type': occurrenceCap == null ? 'subscription' : 'installment',
            'maxOccurrences': occurrenceCap,
            'paidPeriodsCount': 0,
            'consumedPeriodsCount': occurrenceCap == null ? 0 : 1,
            'extensionDueDate': completedBill ? '2027-04-04' : null,
            'notifyEmail': false,
            'currentPeriod': completedBill
                ? null
                : occurrenceCap != null
                ? {...openPeriod, 'dueDate': '2099-02-12'}
                : correction
                ? openPeriod
                : payments == 0
                ? {'id': 'jan', 'status': 'upcoming', 'dueDate': '2027-01-04'}
                : {'id': 'apr', 'status': 'upcoming', 'dueDate': '2027-04-04'},
            'expectedAmount': 2000,
            'expectedCurrencyCode': 'IDR',
          },
        ];
      case '/subscriptions/old/periods':
        result = {
          'total': 1,
          'periods': [
            {...paid, 'subscriptionId': 'old'},
          ],
        };
      case '/subscriptions/net/periods':
        expectSync(options.method, 'GET');
        if (completedBill) {
          result = {
            'total': 1,
            'periods': [
              {...paid, 'updatedAt': stamp},
            ],
          };
          break;
        }
        if (correction) {
          result = {
            'total': 2,
            'periods': [
              openPeriod,
              {...paid, 'transactionAutoCreated': false, 'updatedAt': stamp},
            ],
          };
          break;
        }
        result = {
          'total': 7,
          'periods': options.path.endsWith('offset=6')
              ? [
                  {
                    ...paid,
                    'id': 'old',
                    'dueDate': '2025-07-04',
                    'transactionInTrash': true,
                  },
                ]
              : [
                  {...paid, 'status': 'upcoming', 'transactionId': null},
                  for (final m in [10, 7, 4, 1, 0])
                    {
                      ...paid,
                      'id': 'old$m',
                      'status': 'skipped',
                      'transactionId': null,
                      'dueDate': m == 0
                          ? '2025-10-04'
                          : '2026-${m.toString().padLeft(2, '0')}-04',
                    },
                ],
        };
      case '/subscriptions/net/periods/jan/pay':
        expectSync(options.method, 'POST');
        expectSync(options.data, {
          'createTransaction': true,
          'review': {
            'accountId': 'a1',
            'amount': 2000,
            'balance': 50000,
            'paymentVersion': 'v1',
            'dueDate': '2027-01-04',
          },
        });
        payments++;
        balance -= 2000;
        return ResponseBody.fromString('{}', 503);
      case '/subscriptions/net':
        expectSync(options.method, 'GET');
        result = {
          'id': 'net',
          'name': 'Internet',
          'userId': 1,
          'periods': [paid],
        };
      case '/payees':
        result = [
          {
            'id': 'payee-detail',
            'userId': 1,
            'name': 'Koperasi uji',
            'stats': {'transactionCount': 1},
          },
        ];
      case '/payees/payee-detail':
        result = {
          'id': 'payee-detail',
          'userId': 1,
          'name': 'Koperasi uji',
          'stats': {'transactionCount': 1, 'netFlowRef': -1200.25},
          'aliases': [
            {
              'id': 'canonical',
              'payeeId': 'payee-detail',
              'rawName': 'Koperasi uji',
              'isCanonical': true,
            },
            if (payeeAlias != null)
              {
                'id': 'alias',
                'payeeId': 'payee-detail',
                'rawName': payeeAlias,
                'isCanonical': false,
              },
          ],
        };
      case '/payees/payee-detail/aliases':
        expectSync(options.method, 'POST');
        expectSync(options.data, {'rawName': 'Kios sekolah'});
        payeeAlias = 'Kios sekolah';
        result = {};
      case '/payees/payee-detail/aliases/alias':
        expectSync(options.method, 'DELETE');
        payeeAlias = null;
        return ResponseBody.fromString('', 204);
      case '/transactions':
        if (manualTracker != null &&
            options.uri.queryParameters['from'] != null) {
          expectSync(
            options.uri.queryParameters['from'],
            '2026-11-30T15:00:00.000Z',
          );
          expectSync(
            options.uri.queryParameters['to'],
            '2026-12-02T14:59:59.999Z',
          );
          result = [
            row,
            {
              ...row,
              'id': 'earlier',
              'note': 'Di luar periode',
              'time': '2026-11-30T14:59:59.999Z',
            },
          ];
          break;
        }
        if (options.uri.queryParameters['accountIds'] == 'car') {
          expectSync(
            options.uri.queryParameters['transferNatures'],
            'transfer_out_wallet',
          );
          result = [if (valuationWrites > 0) vehicleChange];
          break;
        }
        if (options.uri.queryParameters['payeeIds'] == 'payee-detail') {
          result = [
            {...row, 'note': 'Roti uji', 'payeeId': 'payee-detail'},
          ];
          break;
        }
        if (duplicatePair) {
          final query = options.uri.queryParameters;
          if (query['amountGte'] != null) {
            expectSync(query['amountGte'], '1200');
            expectSync(query['from'], '2027-01-01T15:00:00.000Z');
            expectSync(query['to'], '2027-01-02T14:59:59.999Z');
          }
          result = [
            {...row, 'note': 'Nasi asli', 'time': '2027-01-01T15:01:00Z'},
            if (posts == 0)
              {
                ...row,
                'id': 'nasi-ganda',
                'note': 'Nasi tercatat dua kali',
                'time': '2027-01-02T10:00:00Z',
              },
          ];
          break;
        }
        if (options.uri.queryParameters['amountGte'] == '1250') {
          result = [
            {
              ...row,
              'id': 'fee-journal',
              'note': 'Biaya rekening uji',
              'time': '2027-02-03T06:00:00Z',
              'amount': 1250,
            },
          ];
          break;
        }
        if (correction &&
            options.uri.queryParameters['billCandidateFor'] == 'net') {
          expectSync(options.uri.queryParameters['amountGte'], '2000');
          result = [
            {...row, 'availableForPeriod': true},
            {
              ...row,
              'id': 'busy',
              'note': 'Sudah lunas',
              'availableForPeriod': false,
            },
            {
              ...row,
              'userId': 2,
              'note': 'Rahasia',
              'availableForPeriod': true,
            },
          ];
          break;
        }
        if (options.path.contains('isPlanned=true')) {
          result = [
            {
              ...row,
              'id': 'parkir',
              'note': 'Bayar parkir',
              'amount': 2000,
              'isPlanned': true,
            },
            {
              ...row,
              'note': 'Rahasia',
              'isPlanned': true,
              'accountId': 'a2',
              'userId': 2,
            },
          ];
          break;
        }
        result = [
          if (valuationWrites > 0) vehicleChange,
          if (includeRows) ...[
            row,
            if (rule != null) {...row, 'id': 'second', 'note': 'Air'},
            {...row, 'userId': 2, 'accountId': 'a2', 'note': 'Rahasia'},
          ],
        ];
      case '/transactions/by-ids':
        expectSync(options.method, 'GET');
        expectSync(options.headers['X-Lajur-Review'], '1');
        checks++;
        final ids = options.uri.queryParameters['ids']!.split(',');
        if (batch != null) {
          result = batch!(ids);
          if (result == null) return ResponseBody.fromString('{}', 503);
          break;
        }
        result = [
          if (ids.contains('from-server')) row,
          if (ids.contains('abc'))
            {
              ...row,
              'id': 'abc',
              'note': 'Kopi',
              'amount': 2500,
              'paymentType': 'qris',
            },
        ];
      case '/transactions/reviewed/imports':
        expectSync(options.method, 'GET');
        final offset = options.uri.queryParameters['offset'];
        expectSync(offset, offset == '0' ? '0' : '20');
        result = {
          'items': [
            {
              'batch': offset == '0' ? importBatch : fullImport,
              'account': offset == '0'
                  ? 'Saku uji impor'
                  : 'Kas uji sebelumnya',
              'recordedAt': '2027-01-02T15:30:00Z',
              'count': 2,
              'originalCount': offset == '0' ? 3 : 2,
            },
          ],
          'next': offset == '0' ? 20 : null,
        };
      case '/transactions/reviewed/imports/$importBatch':
        expectSync(options.method, 'GET');
        result = [
          {
            'id': 'kopi-impor',
            'time': '2027-01-01T15:30:00Z',
            'note': 'Kopi uji',
            'amount': 3200.25,
            'transactionType': 'expense',
          },
          {
            'id': 'setoran-impor',
            'time': '2027-01-01T15:00:00Z',
            'note': 'Setoran uji',
            'amount': 8000,
            'transactionType': 'income',
          },
        ];
      case '/transactions/reviewed/imports/$fullImport':
        expectSync(options.method, 'GET');
        result = [
          for (final (id, nominal, kind) in [
            ('impor-a', 3000, 'expense'),
            ('impor-b', 7000, 'income'),
          ])
            {
              'id': id,
              'accountId': 'a1',
              'reviewVersion': 'v1',
              'time': '2027-01-01T15:00:00Z',
              'amount': nominal,
              'transactionType': kind,
            },
        ];
      case '/transactions/reviewed/export':
        expectSync(options.uri.queryParameters['notes'], 'false');
        result = [
          for (var i = 0; i < 31; i++)
            {
              ...row,
              'id': 'export-$i',
              'account': 'Tunai',
              'amount': '${1200 + i}.50',
              'note': null,
            },
        ];
      case '/transactions/from-server':
        result = row;
      case '/share/invitations/received':
        result = [];
      case '/transactions/reviewed/receipt':
        expectSync(options.method, 'GET');
        expectSync(options.headers['Idempotency-Key'], commands.first);
        lookups++;
        if (balance != 47500) return ResponseBody.fromString('{}', 404);
        result = {
          'command': commands.single,
          'operation': 'post',
          'ids': ['from-server'],
        };
      case '/transactions/reviewed':
        final body = options.data as Json;
        if (body['operation'] == 'trashDuplicate') {
          expectSync(body['accounts'], [
            {'id': 'a1', 'balance': 50000},
          ]);
          expectSync(body['payload'], {'keep': 'from-server', 'zone': 'WIT'});
          expectSync(body['rows'], [
            {'id': 'from-server', 'version': 'v1'},
            {'id': 'nasi-ganda', 'version': 'v1'},
          ]);
          posts++;
          balance = 51200;
          result = {
            'command': body['command'],
            'operation': 'trashDuplicate',
            'ids': ['from-server', 'nasi-ganda'],
          };
          break;
        }
        if (body['operation'] == 'trash' &&
            body['rows'].first['id'] == 'impor-a') {
          expectSync(body['accounts'], [
            {'id': 'a1', 'balance': 50000},
          ]);
          expectSync(body['rows'], [
            {'id': 'impor-a', 'version': 'v1'},
            {'id': 'impor-b', 'version': 'v1'},
          ]);
          posts++;
          balance = 46000;
          result = {
            'command': body['command'],
            'operation': 'trash',
            'ids': ['impor-a', 'impor-b'],
          };
          break;
        }
        if (body['operation'] == 'import') {
          imported = rowsOf(body['payload']);
          result = {
            'command': body['command'],
            'operation': 'import',
            'ids': ['imported'],
          };
          break;
        }
        if (body['operation'] == 'ventureCash') {
          expectSync(body['rows'], [
            {'id': 'fee-journal', 'version': 'v1'},
          ]);
          expectSync(body['payload']['kind'], 'fee_payment');
          expectSync(body['payload']['date'], '2027-02-03');
          expectSync(body['payload']['net'], 1250);
          ventureFee = body['payload']['gross'];
          result = {
            'command': body['command'],
            'operation': 'ventureCash',
            'ids': ['deal-privat', 'fee-event'],
          };
          break;
        }
        if (body['operation'] == 'ventureValuation') {
          expectSync(body['accounts'], []);
          expectSync(body['payload'], {
            'deal': 'deal-privat',
            'version': 'synthetic-position',
            'date': '2027-02-03',
            'amount': 0,
          });
          ventureValuation = 0;
          result = {
            'command': body['command'],
            'operation': 'ventureValuation',
            'ids': ['deal-privat', 'valuation-zero'],
          };
          break;
        }
        if (body['operation'] == 'setBillAuto') {
          expectSync(body['payload']['bill'], 'net');
          expectSync(body['payload']['due'], '2099-02-12');
          expectSync(body['accounts'], []);
          posts++;
          billAutomatic = body['payload']['enabled'];
          result = {
            'command': body['command'],
            'operation': 'setBillAuto',
            'ids': ['net'],
          };
          break;
        }
        if (body['operation'] == 'editBill') {
          expectSync(body['accounts'], []);
          expectSync(body['rows'], []);
          expectSync(body['payload']['bill'], 'net');
          expectSync(body['payload']['amount'], 2750);
          expectSync(body['payload']['due'], '2099-02-12');
          expectSync(body['payload']['newDue'], '2099-02-14');
          expectSync(body['payload']['zone'], 'WIT');
          expectSync(body['payload']['occurrences'], {'total': 4, 'used': 1});
          posts++;
          result = {
            'command': body['command'],
            'operation': 'editBill',
            'ids': ['net'],
          };
          break;
        }
        if (body['operation'] == 'extendBill') {
          expectSync(body['accounts'], []);
          expectSync(body['rows'], []);
          expectSync(body['payload']['bill'], 'net');
          expectSync(body['payload']['used'], 1);
          expectSync(body['payload']['total'], 3);
          expectSync(body['payload']['nextDue'], '2027-04-04');
          expectSync(body['payload']['zone'], 'WIT');
          posts++;
          completedBill = false;
          occurrenceCap = 3;
          result = {
            'command': body['command'],
            'operation': 'extendBill',
            'ids': ['net'],
          };
          break;
        }
        if (correction || completedBill) {
          expectSync(
            body['operation'],
            completedBill || posts != 0 ? 'reopenBill' : 'linkBill',
          );
          if (completedBill) expectSync(body['payload']['next'], null);
          expectSync(body['rows'].single['id'], 'from-server');
          expectSync(body['payload']['period'], 'jan');
          result = {
            'command': body['command'],
            'operation': body['operation'],
            'ids': ['net', 'jan', 'from-server'],
          };
          posts++;
          payments = posts == 1 ? 1 : 0;
          break;
        }
        expectSync(body['payload']['accountId'], 'a1');
        expectSync(body['accounts'][0]['balance'], 50000);
        expectSync(body['payload']['amount'], 2500);
        commands.add(body['command']);
        if (failures.isNotEmpty) {
          return ResponseBody.fromString('{}', failures.removeAt(0));
        }
        posts++;
        balance = 47500;
        result = {
          'command': body['command'],
          'operation': 'post',
          'ids': ['abc'],
        };
      case '/auth/sign-out':
        result = null;
      default:
        throw StateError(path);
    }
    return ResponseBody.fromString(
      jsonEncode({'status': 'success', 'response': result}),
      200,
      headers: {
        'content-type': ['application/json'],
      },
    );
  }
}

Future<void> capture(
  WidgetTester t,
  GlobalKey shot,
  int width,
  String label,
) async {
  expect(t.takeException(), isNull);
  final dir = Platform.environment['RECEIPT_OUT'];
  if (dir == null) return;
  final layer =
      shot.currentContext!.findRenderObject() as RenderRepaintBoundary;
  await t.runAsync(() async {
    final image = await layer.toImage(pixelRatio: 1);
    final data = await image.toByteData(format: ui.ImageByteFormat.png);
    final file = File('$dir/$width-$label.png');
    await file.parent.create(recursive: true);
    await file.writeAsBytes(data!.buffer.asUint8List());
    image.dispose();
  });
}

Widget page(GlobalKey shot, Widget server) => RepaintBoundary(
  key: shot,
  child: MaterialApp(
    debugShowCheckedModeBanner: false,
    theme: ThemeData(
      brightness: Brightness.dark,
      scaffoldBackgroundColor: bg,
      fontFamily: 'Inter',
      colorScheme: const ColorScheme.dark(primary: corn, surface: panel),
      splashFactory: InkRipple.splashFactory,
    ),
    home: server,
  ),
);

void main() {
  setUpAll(() async {
    for (final (font, src) in [
      ('Inter', 'assets/Inter.ttf'),
      (
        'packages/flutter_lucide/lucide',
        'packages/flutter_lucide/lib/fonts/lucide.ttf',
      ),
    ]) {
      await (FontLoader(font)..addFont(rootBundle.load(src))).load();
    }
  });

  test(
    '51 salinan, respons parsial, sesi berganti dan versi kedaluwarsa',
    () async {
      final fixture = _Fixture();
      final api = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: fixture,
      );
      addTearDown(api.close);
      await api.login('synthetic@example.test', 'synthetic');
      final db = Ledger(NativeDatabase.memory());
      addTearDown(db.close);
      await db.account(0, const Account('Lokal', 1000000, 0));
      for (var i = 0; i < 51; i++) {
        await db.receive(
          api.owner.scope,
          'tx$i',
          Line('Nasi', -1200, 0, 0, DateTime.utc(2026, 1, 1, 0, i), 'Tunai'),
          'a1',
        );
      }
      final work = await Workspace.load(db);
      final container = ProviderContainer(
        overrides: [workspaceProvider.overrideWithValue(work)],
      );
      addTearDown(container.dispose);
      final local = container.read(bookProvider.notifier);
      final sync = BookBridge(local, await ServerBook.load(api));
      final sizes = <int>[];
      List<Json> rows(List<String> ids) {
        sizes.add(ids.length);
        return [
          for (final id in ids.reversed)
            {...fixture.row, 'id': id, if (id == 'tx0') 'amount': 1500},
        ];
      }

      fixture.batch = rows;
      final report = (await sync.scan(active: () => true))!;
      expect(sizes, [50, 1]);
      expect(report.same, 50);
      final proposal = report.changes.single;
      expect(proposal.remote, 'tx0');
      expect(await db.copyLinks('another-user'), isEmpty);
      expect(await sync.scan(active: () => false), isNull);
      expect(sizes, [50, 1]);
      sizes.clear();
      expect(await sync.scan(active: () => sizes.isEmpty), isNull);
      expect(sizes, [50]);

      fixture.batch = (ids) => ids.length == 1 ? null : rows(ids);
      await expectLater(
        sync.scan(active: () => true),
        throwsA(isA<Refusal>().having((e) => e.status, 'HTTP', 503)),
      );
      fixture.batch = (ids) => [
        {...fixture.row, 'id': ids.first, 'userId': 2},
      ];
      await expectLater(sync.scan(active: () => true), throwsA(isA<Refusal>()));
      fixture.batch = (ids) => [...rows(ids), ...rows(ids)];
      await expectLater(sync.scan(active: () => true), throwsA(isA<Refusal>()));
      fixture.batch = (ids) => [
        {...rows(ids).single, 'reviewVersion': 'v2'},
      ];
      await expectLater(sync.apply(proposal), throwsA(isA<Refusal>()));
      expect(local.current.total, 938800);
      expect((await db.read()).total, 938800);
      expect(fixture.posts, 0);
    },
  );

  testWidgets(
    'Tagihan 320 dp, riwayat dan pemeriksaan sesudah respons hilang',
    (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(320, 640);
      addTearDown(t.view.reset);
      final fixture = _Fixture();
      final vault = Memory();
      Future<void> open() async {
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          vault,
          adapter: fixture,
        );
        await t.pumpWidget(
          MaterialApp(
            home: ServerPage(
              api,
              hidden: true,
              clock: () => DateTime.utc(2027, 1, 2),
            ),
          ),
        );
        await t.pumpAndSettle();
      }

      Future<void> tap(Finder target) async {
        await t.ensureVisible(target.last);
        await t.pumpAndSettle();
        await t.tap(target.last);
        await t.pumpAndSettle();
      }

      Future<void> choose(String label) => tap(find.text(label));
      Future<void> detail() async {
        await choose('Rencana, aset dan pengaturan');
        await choose('Tagihan');
        await choose('Internet');
      }

      await open();
      await choose('Masuk');
      await tap(find.byTooltip('Buka nominal'));
      await choose('Rencana, aset dan pengaturan');
      await choose('Tagihan');
      expect(find.text('Rahasia'), findsNothing);
      await choose('Lama');
      expect(find.text('Lunas'), findsOneWidget);
      expect(find.text('Bayar'), findsNothing);
      await t.binding.handlePopRoute();
      await t.pumpAndSettle();
      await detail();
      expect(find.text('Setiap 3 bulan'), findsOneWidget);
      await choose('Riwayat periode');
      expect(find.text('Dilewati'), findsNWidgets(5));
      await choose('Lebih lama');
      expect(find.text('Transaksi di sampah'), findsOneWidget);
      await choose('Lebih baru');
      expect(find.text('Belum dibayar'), findsOneWidget);
      await t.binding.handlePopRoute();
      await t.pumpAndSettle();
      await detail();
      await choose('Bayar');
      expect(fixture.payments, 0);
      expect(find.text('Rp48.000'), findsOneWidget);
      await choose('Bayar');
      expect(fixture.payments, 1);
      await t.pumpWidget(const SizedBox());
      await open();
      expect(find.text('Periksa hasil tagihan'), findsNothing);
      await tap(find.byTooltip('Buka nominal'));
      expect(find.text("Bukti tagihan belum cocok"), findsOneWidget);
      await detail();
      expect(find.text('4 Apr 2027'), findsOneWidget);
      expect(find.text('Bayar'), findsNothing);
      await t.binding.handlePopRoute();
      await t.pumpAndSettle();
      // The first lookup returns a different amount. A matching amount
      // on an expense in the trash must not count as proof either.
      await choose('Periksa hasil tagihan');
      expect(find.textContaining('Hasil belum cocok'), findsOneWidget);
      await choose('Kembali');
      fixture.price = 2000;
      fixture.trashed = true;
      await choose('Periksa hasil tagihan');
      expect(find.textContaining('Hasil belum cocok'), findsOneWidget);
      await choose('Kembali');
      fixture.trashed = false;
      await choose('Periksa hasil tagihan');
      expect(find.text('4 Jan 2027'), findsOneWidget);
      expect(find.textContaining('Periode lunas'), findsOneWidget);
      await choose('Tutup pengingat');
      expect(fixture.payments, 1);
      expect(find.text('Periksa hasil tagihan'), findsNothing);
      expect(t.takeException(), isNull);
    },
  );

  testWidgets('Aturan nonaktif dan kelompok perlu konfirmasi di 320 dp', (
    t,
  ) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(320, 640);
    addTearDown(t.view.reset);
    final fixture = _Fixture()..includeRows = true;
    final api = ServerSession(
      Uri.parse('https://synthetic.invalid'),
      Memory(),
      adapter: fixture,
    );
    await t.pumpWidget(MaterialApp(home: ServerPage(api, hidden: false)));
    await t.pumpAndSettle();
    Future<void> tap(String text) async {
      final target = find.text(text).last;
      await t.ensureVisible(target);
      await t.pumpAndSettle();
      await t.tap(target);
      await t.pumpAndSettle();
    }

    await tap('Masuk');
    await tap('Rencana, aset dan pengaturan');
    await tap('Aturan kategori');
    await tap('Tambah');
    await t.enterText(find.byKey(const ValueKey('remote-name')), 'Warung');
    await t.enterText(find.byKey(const ValueKey('remote-keyword')), 'Nasi');
    await tap('Periksa');
    expect(fixture.rule, isNull);
    expect(find.text('1 dari 1 diperiksa'), findsOneWidget);
    await tap('Simpan nonaktif');
    expect(fixture.rule?['isEnabled'], false);
    await tap('Rencana, aset dan pengaturan');
    await tap('Kelompok transaksi');
    await tap('Tambah');
    await t.enterText(find.byKey(const ValueKey('remote-name')), 'Bekal');
    await tap('Pilih transaksi');
    expect(find.byType(CheckboxListTile), findsNWidgets(2));
    expect(find.text('Rahasia'), findsNothing);
    await tap('Nasi');
    await tap('Air');
    await tap('Periksa (2)');
    expect(fixture.group, isNull);
    await tap('Simpan');
    expect(fixture.group?['transactionIds'], ['from-server', 'second']);
    await tap('Rencana, aset dan pengaturan');
    await tap('Periksa mutasi');
    await tap('Kandidat transfer');
    await tap('Nasi');
    expect(find.text('Pasangan'), findsOneWidget);
    expect(find.text('Rp100'), findsOneWidget);
    expect(find.text('Rahasia'), findsNothing);
    expect(fixture.posts, 0);
  });
  test('CSV menjaga batas WIT, tanda rupiah, kutipan, dan pilihan privasi', () {
    final rows = [
      <String, dynamic>{
        'time': '2026-12-31T15:00:00Z',
        'amount': 2500,
        'transactionType': 'expense',
        'accountId': 'a',
        'note': '=rumus;"halo"',
      },
    ];
    const names = {'a': 'Kas'};
    final csv = journalCsv(rows, 2, names, notes: true);
    expect(csv, contains('2027-01-01 00:00;"Kas";-2500;'));
    expect(csv, contains("'=rumus;"));
    expect(csv, contains('""halo""'));
    expect(journalCsv(rows, 2, names, notes: false), isNot(contains('rumus')));
  });
  for (final width in [320, 393]) {
    testWidgets(
      'Simpan jurnal server di Android, halaman dan semua hasil di $width dp',
      (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: _Fixture()..includeRows = true,
        );
        addTearDown(api.close);
        const documents = MethodChannel('id.lajur.lab.lajur/csv');
        final messenger = t.binding.defaultBinaryMessenger;
        var attempts = 0;
        messenger.setMockMethodCallHandler(documents, (call) async {
          expect(call.method, 'save');
          expect(call.arguments['name'], 'LAJUR-jurnal-server.csv');
          final csv = utf8.decode(call.arguments['bytes'] as Uint8List);
          expect(csv, contains('"Tunai";-1200'));
          expect(csv, isNot(contains('Rahasia')));
          expect(csv, isNot(contains('Nasi')));
          if (attempts == 2) {
            expect(csv.split('\r\n'), hasLength(32));
            expect(csv, contains('-1200.5'));
          }
          return ++attempts >= 2;
        });
        addTearDown(() => messenger.setMockMethodCallHandler(documents, null));
        final shot = GlobalKey();
        await t.pumpWidget(page(shot, ServerPage(api, hidden: true)));
        await t.pumpAndSettle();
        Future<void> choose(Finder target) async {
          await t.ensureVisible(target.last);
          await t.pumpAndSettle();
          await t.tap(target.last);
          await t.pumpAndSettle();
        }

        await choose(find.text('Masuk'));
        expect(find.text('Ekspor halaman CSV'), findsNothing);
        await choose(find.byTooltip('Buka nominal'));
        for (final saved in [false, true]) {
          await choose(find.text('Ekspor halaman CSV'));
          await choose(find.text('Waktu, rekening dan rupiah'));
          await choose(find.text('Simpan berkas CSV'));
          expect(
            find.text('Berkas CSV disimpan.'),
            saved ? findsOneWidget : findsNothing,
          );
        }
        await choose(find.text('Ekspor semua hasil CSV'));
        await choose(find.text('Waktu, rekening dan rupiah'));
        expect(find.text('Cuplikan 4 dari 31 baris.'), findsOneWidget);
        await capture(t, shot, width, 'ekspor');
        await choose(find.text('Simpan berkas CSV'));
        expect(attempts, 3);
        expect(t.takeException(), isNull);
      },
    );
  }
  for (final error in [409, 503]) {
    testWidgets('Kirim ulang sesuai persetujuan · $error', (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(320, 690);
      addTearDown(t.view.reset);
      final fixture = _Fixture()..failures.addAll([503, error]);
      final api = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: fixture,
      );
      await t.pumpWidget(MaterialApp(home: ServerPage(api, hidden: true)));
      await t.pumpAndSettle();
      Future<void> tap(Finder target) async {
        await t.ensureVisible(target);
        await t.pumpAndSettle();
        await t.tap(target);
        await t.pumpAndSettle();
      }

      await tap(find.text('Masuk'));
      expect(find.text('Rp50.000'), findsNothing);
      await tap(find.byTooltip('Buka nominal'));
      expect(find.text('Rahasia'), findsNothing);
      expect(find.text('Rp50.000'), findsWidgets);
      await tap(find.text('Catat di server'));
      await tap(find.text('Pengeluaran').last);
      await t.enterText(find.byKey(const ValueKey('remote-amount')), '2500');
      await t.pumpAndSettle();
      await tap(find.text('Periksa'));
      expect(fixture.posts, 0);
      await tap(find.text('Simpan'));

      const button = 'Coba otomatis hingga 3 kali';
      expect(fixture.commands, hasLength(1));
      await tap(find.text(button));
      await tap(find.text('Hentikan percobaan'));
      await t.pump(const Duration(seconds: 5));
      expect(fixture.commands, hasLength(1));
      await tap(find.text(button));
      await t.pump(const Duration(seconds: 4));
      await t.pumpAndSettle();
      expect(fixture.commands, hasLength(2));
      await t.pump(const Duration(seconds: 10));
      await t.pumpAndSettle();
      expect(fixture.commands.toSet(), hasLength(1));
      if (error == 409) {
        expect(fixture.commands, hasLength(2));
        expect(fixture.posts, 0);
        expect(find.textContaining('Saldo atau data berubah'), findsOneWidget);
      } else {
        expect(fixture.commands, hasLength(3));
        expect(fixture.posts, 1);
        expect(find.text('Rp47.500'), findsWidgets);
      }
    });
  }
  testWidgets(
    'Buku server di layar sempit · privasi, tinjauan, saldo, keluar',
    (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(320, 690);
      addTearDown(t.view.reset);
      final fixture = _Fixture();
      final api = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: fixture,
      );
      await t.pumpWidget(MaterialApp(home: ServerPage(api, hidden: true)));
      await t.pumpAndSettle();
      Future<void> tap(Finder target) async {
        await t.ensureVisible(target);
        await t.pumpAndSettle();
        await t.tap(target);
        await t.pumpAndSettle();
      }

      await tap(find.text('Masuk'));
      expect(find.text('Rp50.000'), findsNothing);
      expect(find.text('Ringkasan server'), findsNothing);
      await tap(find.byTooltip('Buka nominal'));
      expect(find.text('Rahasia'), findsNothing);
      expect(find.text('Rp50.000'), findsWidgets);
      await tap(find.text('Ringkasan server'));
      expect(find.text('Bayar parkir'), findsOneWidget);
      expect(find.text('Internet'), findsOneWidget);
      expect(find.text('Rahasia'), findsNothing);
      expect(find.text('Rp45.000'), findsNWidgets(2));
      expect(find.text('−Rp5.000'), findsOneWidget);
      expect(find.text('Rekening tunai'), findsOneWidget);
      expect(find.textContaining('Sebagian acuan harga'), findsOneWidget);
      await tap(find.text('Tutup'));
      await tap(find.text('Catat di server'));
      await tap(find.text('Pengeluaran').last);
      await t.enterText(find.byKey(const ValueKey('remote-amount')), '2500');
      await t.pumpAndSettle();
      await tap(find.text('Periksa'));
      expect(fixture.posts, 0);
      await tap(find.text('Simpan'));
      expect(fixture.posts, 1);
      expect(find.text('Rp47.500'), findsWidgets);
      await tap(find.byTooltip('Keluar'));
      expect(find.text('Rp47.500'), findsNothing);
      expect(find.text('Masuk'), findsOneWidget);
    },
  );
  group('Pemulihan buku server', () {
    testWidgets('Ganti kata sandi tanpa menyimpan isian di layar 320 dp', (
      t,
    ) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(320, 640);
      addTearDown(t.view.reset);
      final fixture = _Fixture();
      final api = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: fixture,
      );
      addTearDown(api.close);
      await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
      await t.pumpAndSettle();
      Future<void> choose(String label) async {
        final target = find.text(label).last;
        await t.ensureVisible(target);
        await t.pumpAndSettle();
        await t.tap(target);
        await t.pumpAndSettle();
      }

      Future<void> enter(String label, String value) async {
        final field = find.byWidgetPredicate(
          (w) => w is TextField && w.decoration?.labelText == label,
        );
        expect(t.widget<TextField>(field).obscureText, true);
        await t.enterText(field, value);
      }

      await choose('Masuk');
      await choose('Rekening dan akses');
      await choose('Ubah kata sandi');
      await enter('Kata sandi saat ini', 'fixture-old');
      await enter('Kata sandi baru', 'fixture-new');
      await enter('Ulangi kata sandi baru', 'berbeda');
      await choose('Simpan kata sandi');
      expect(fixture.changedPassword, false);
      expect(find.text('Kedua kata sandi baru belum sama.'), findsOneWidget);
      await enter('Ulangi kata sandi baru', 'fixture-new');
      await choose('Simpan kata sandi');
      expect(fixture.changedPassword, true);
      expect(
        find.text('Kata sandi diperbarui. Sesi lain diakhiri.'),
        findsOneWidget,
      );
      expect(t.takeException(), isNull);
    });
    for (final width in [320, 393]) {
      testWidgets('Tinjau urutan aturan kategori di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..ruleOrder = ['r1', 'r2'];
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> tap(Finder target) async {
          await t.ensureVisible(target.last);
          await t.pumpAndSettle();
          await t.tap(target.last);
          await t.pumpAndSettle();
        }

        Future<void> order() async {
          await tap(find.text('Rencana, aset dan pengaturan'));
          await tap(find.text('Aturan kategori'));
          await tap(find.text('Susun aturan'));
          await tap(find.byTooltip('Naikkan Makan siang'));
          expect(find.text('1. Makan siang'), findsOneWidget);
          await tap(find.text('Periksa urutan'));
        }

        await tap(find.text('Masuk'));
        await order();
        expect(fixture.ruleOrder, ['r1', 'r2']);
        await tap(find.text('Kembali'));
        expect(fixture.ruleOrder, ['r1', 'r2']);
        await order();
        await tap(find.text('Simpan'));
        expect(fixture.ruleOrder, ['r2', 'r1']);
        expect(fixture.balance, 50000);
      });
      testWidgets('Bandingkan saldo antar buku di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final workspace = Workspace(
          Book(
            accounts: const [Account('Kas perangkat', 47000, 0)],
            lines: [
              Line('Pemasukan', 2000, 3, 0, DateTime.utc(2026, 12), 'Tunai'),
            ],
          ),
        );
        final container = ProviderContainer(
          overrides: [workspaceProvider.overrideWithValue(workspace)],
        );
        addTearDown(container.dispose);
        final local = container.read(bookProvider.notifier);
        final fixture = _Fixture();
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(
          page(GlobalKey(), ServerPage(api, local: local, hidden: false)),
        );
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        Future<void> select() async {
          await choose('Rekening dan akses');
          await choose('Bandingkan saldo antar buku');
          await choose('Kas perangkat');
          expect(find.text('Rahasia'), findsNothing);
          await choose('Tunai');
        }

        await choose('Masuk');
        await select();
        expect(find.text('Perbandingan saldo'), findsOneWidget);
        expect(find.text('Rp1.000'), findsOneWidget);
        expect(find.text('Rp4.000,25'), findsOneWidget);
        expect(find.text('−Rp3.000,25'), findsOneWidget);
        expect(find.text('Rp49.000'), findsOneWidget);
        expect(fixture.accountDetailReads, 1);
        await t.binding.handlePopRoute();
        await t.pumpAndSettle();
        fixture.comparisonArchived = true;
        await select();
        expect(find.text('Perbandingan saldo'), findsNothing);
        expect(
          find.text('Rekening server berubah. Muat ulang dan pilih kembali.'),
          findsOneWidget,
        );
        expect(fixture.accountDetailReads, 2);
        expect(fixture.posts, 0);
        expect(local.current, same(workspace.initial));
      });
      testWidgets('Rincian penerima dan alias di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture();
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        Future<void> detail() async {
          await choose('Rencana, aset dan pengaturan');
          await choose('Penerima');
          await choose('Koperasi uji');
        }

        await choose('Masuk');
        await detail();
        expect(find.text('−Rp1.200,25'), findsOneWidget);
        await choose('Lihat transaksi');
        expect(find.text('Roti uji'), findsOneWidget);
        await t.binding.handlePopRoute();
        await t.pumpAndSettle();
        await detail();
        await choose('Tambah alias');
        await t.enterText(
          find.byKey(const ValueKey('remote-rawName')),
          'Kios sekolah',
        );
        await choose('Periksa');
        expect(fixture.payeeAlias, isNull);
        await choose('Simpan');
        expect(fixture.payeeAlias, 'Kios sekolah');
        await detail();
        expect(find.text('Kios sekolah'), findsOneWidget);
        expect(find.text('Lepas'), findsOneWidget);
        await choose('Lepas');
        await choose('Lepas alias');
        expect(fixture.payeeAlias, isNull);
        expect(fixture.balance, 50000);
      });
      testWidgets('Bandingkan dua catatan server di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..duplicatePair = true;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(page(shot, ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        Future<void> compare() async {
          await choose('Nasi asli');
          await choose('Bandingkan catatan serupa');
          await choose('Nasi tercatat dua kali');
          expect(find.text('00:01 WIT'), findsOneWidget);
          expect(find.text('19:00 WIT'), findsOneWidget);
          await choose('Pertahankan pilihan awal');
        }

        await choose('Masuk');
        await compare();
        expect(find.text('Rp51.200'), findsOneWidget);
        expect(fixture.posts, 0);
        await capture(t, shot, width, 'bandingkan-duplikat');
        await choose('Kembali');
        expect(fixture.posts, 0);
        await compare();
        await choose('Simpan');
        expect(fixture.posts, 1);
        expect(find.text('Nasi tercatat dua kali'), findsNothing);
        expect(find.text('Nasi asli'), findsOneWidget);
      });
      testWidgets('Riwayat impor dan rincian di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture();
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(page(shot, ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await choose('Masuk');
        await choose('Rencana, aset dan pengaturan');
        await choose('Periksa mutasi');
        await choose('Riwayat impor Flutter');
        expect(
          find.textContaining('3 Jan 2027 · 2 dari 3 mutasi'),
          findsOneWidget,
        );
        await capture(t, shot, width, 'riwayat-impor');
        await choose('Berikutnya');
        expect(find.text('Kas uji sebelumnya'), findsOneWidget);
        await choose('Kas uji sebelumnya');
        await choose('Pindah kelompok ke Sampah');
        expect(find.text('Rp46.000'), findsOneWidget);
        expect(fixture.posts, 0);
        await capture(t, shot, width, 'periksa-impor');
        await choose('Kembali');
        await choose('Kas uji sebelumnya');
        await choose('Pindah kelompok ke Sampah');
        await choose('Pindahkan ke Sampah');
        expect(fixture.posts, 1);
        expect(fixture.balance, 46000);
        await choose('Rencana, aset dan pengaturan');
        await choose('Periksa mutasi');
        await choose('Riwayat impor Flutter');
        await choose('Saku uji impor');
        expect(find.text('Arus bersih tercatat'), findsOneWidget);
        expect(find.text('Rp4.799,75'), findsOneWidget);
        expect(find.text('−Rp3.200,25'), findsOneWidget);
        expect(find.text('Kopi uji'), findsOneWidget);
        expect(find.text('Pindah kelompok ke Sampah'), findsNothing);
        await capture(t, shot, width, 'rincian-impor');
      });
      testWidgets('Rekonsiliasi posisi lokal dan server di $width dp', (
        t,
      ) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final portfolio = Portfolio.restore([
          for (final (asset, units, price, fee) in [
            ('UJI', '1,5', '1000', '3'),
            ('LOKAL', '2', '100', '0'),
            ('SAMA', '1', '800', '0'),
          ])
            Trade.parse(
              asset: asset,
              date: '2027-01-01',
              kind: TradeKind.buy,
              units: units,
              price: price,
              fee: fee,
            ),
          for (final kind in [TradeKind.buy, TradeKind.sell])
            Trade.parse(
              asset: 'TERJUAL',
              date: '2027-01-01',
              kind: kind,
              units: '1',
              price: '50',
              fee: '0',
            ),
        ]);
        final container = ProviderContainer(
          overrides: [
            workspaceProvider.overrideWithValue(
              Workspace(Book(portfolio: portfolio)),
            ),
          ],
        );
        addTearDown(container.dispose);
        final local = container.read(bookProvider.notifier);
        final fixture = _Fixture();
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(
          page(shot, ServerPage(api, local: local, hidden: false)),
        );
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await choose('Masuk');
        await choose('Rencana, aset dan pengaturan');
        await choose('Portofolio');
        await choose('Portofolio uji');
        await choose('Rekonsiliasi posisi');
        expect(find.text('3 dari 4 posisi berbeda'), findsOneWidget);
        expect(find.text('Rp102'), findsOneWidget);
        expect(find.text('Hanya lokal'), findsOneWidget);
        expect(find.text('Hanya server'), findsOneWidget);
        expect(find.text('TERJUAL'), findsNothing);
        await capture(t, shot, width, 'posisi');
        await choose('UJI');
        expect(find.text('1,5'), findsNWidgets(2));
        expect(find.text('Rp1.501'), findsNothing);
        expect(find.text('Rp1.502'), findsOneWidget);
        expect(find.text('Rp1.503'), findsNWidgets(2));
        expect(fixture.posts, 0);
        expect(local.current.portfolio, same(portfolio));
        expect(t.takeException(), isNull);
      });
      testWidgets('Perbandingan arus kas server di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: _Fixture(),
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(
          page(
            shot,
            ServerPage(
              api,
              hidden: false,
              clock: () => DateTime.utc(2027, 2, 3),
            ),
          ),
        );
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await choose('Masuk');
        await choose('Rencana, aset dan pengaturan');
        await choose('Perbandingan arus kas');
        expect(
          find.text('Buku server · WIT · 3 hari per periode'),
          findsOneWidget,
        );
        expect(find.text('Rp1.200,25'), findsWidgets);
        expect(find.text('Tanpa kategori'), findsOneWidget);
        await capture(t, shot, width, 'arus-kas');
        await choose('Ubah rentang');
        await t.enterText(
          find.byKey(const ValueKey('remote-from')),
          '2027-02-02',
        );
        await choose('Terapkan rentang');
        expect(
          find.text('Buku server · WIT · 2 hari per periode'),
          findsOneWidget,
        );
        await choose('Ekspor ringkasan CSV');
        const clipboard = SystemChannels.platform;
        String? csv;
        final messenger = t.binding.defaultBinaryMessenger;
        messenger.setMockMethodCallHandler(clipboard, (call) async {
          if (call.method == 'Clipboard.setData') {
            csv = (call.arguments as Map)['text'] as String;
          }
          return null;
        });
        addTearDown(() => messenger.setMockMethodCallHandler(clipboard, null));
        await choose('Salin CSV');
        expect(
          csv,
          contains(
            '2027-02-02;2027-02-03;WIT;Ringkasan;"Total";1200.25;300.00;900.25',
          ),
        );
        expect(csv, contains('"Tanpa kategori";1200.25;0.00;1200.25'));
        expect(t.takeException(), isNull);
      });
      testWidgets('Pemetaan CSV impor di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..csvImport = true;
        const input =
            'Catatan,Rupiah,Referensi,Tanggal\n"Uji, csv",-1250,SATU,2025-01-01';
        const documents = MethodChannel('id.lajur.lab.lajur/csv');
        final messenger = t.binding.defaultBinaryMessenger;
        var opens = 0;
        messenger.setMockMethodCallHandler(documents, (call) async {
          expect(call.method, 'open');
          return ++opens == 1 ? null : Uint8List.fromList(utf8.encode(input));
        });
        addTearDown(() => messenger.setMockMethodCallHandler(documents, null));
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await choose('Masuk');
        await choose('Catat di server');
        await choose('Impor mutasi');
        if (width == 393) {
          await choose('Pilih berkas CSV atau teks');
          expect(fixture.imported, isNull);
          await choose('Catat di server');
          await choose('Impor mutasi');
          await choose('Pilih berkas CSV atau teks');
          expect(opens, 2);
          await choose('CSV dengan titik koma');
          await choose('CSV dengan koma');
        } else {
          await choose('Tempel mutasi');
          await choose('Teks mutasi');
          await choose('CSV dengan koma');
          await t.enterText(find.byKey(const ValueKey('remote-input')), input);
        }
        await choose('Periksa');
        expect(find.text('Petakan kolom mutasi'), findsOneWidget);
        await choose('Periksa');
        expect(find.text('SATU · Uji, csv'), findsOneWidget);
        expect(fixture.imported, isNull);
        await choose('Simpan');
        expect(fixture.imported?.single['delta'], -1250);
        expect(fixture.imported?.single['note'], 'Uji, csv');
        expect(t.takeException(), isNull);
      });
      testWidgets('Valuasi dan peristiwa investasi privat di $width dp', (
        t,
      ) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture();
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(
          page(
            shot,
            ServerPage(
              api,
              hidden: false,
              clock: () => DateTime.utc(2027, 2, 3),
            ),
          ),
        );
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await choose('Masuk');
        await choose('Rencana, aset dan pengaturan');
        await choose('Investasi privat');
        expect(find.text('Mata uang lain'), findsNothing);
        await choose('Seri uji');
        expect(find.text('Rp125.000,125'), findsNWidgets(2));
        expect(find.text('Rp25.000,125'), findsOneWidget);
        expect(find.text('Pembaruan valuasi'), findsOneWidget);
        expect(find.textContaining('Tanpa arus kas'), findsOneWidget);
        await choose('Catat valuasi');
        await t.enterText(find.byKey(const ValueKey('remote-amount')), '0');
        await choose('Periksa valuasi');
        expect(find.text('Nilai sebelumnya'), findsOneWidget);
        expect(find.text('Rp0'), findsWidgets);
        expect(fixture.ventureValuation, isNull);
        await choose('Simpan');
        expect(fixture.ventureValuation, 0);
        await choose('Rencana, aset dan pengaturan');
        await choose('Investasi privat');
        await choose('Seri uji');
        await choose('Catat arus investasi');
        await choose('Biaya investasi');
        await t.enterText(find.byKey(const ValueKey('remote-gross')), '1250');
        await choose('Periksa');
        await choose('Biaya rekening uji');
        expect(find.text('Saldo rekening tetap.'), findsOneWidget);
        expect(fixture.ventureFee, isNull);
        await capture(t, shot, width, 'periksa-biaya');
        await choose('Simpan');
        expect(fixture.ventureFee, 1250);
        expect(t.takeException(), isNull);
      });
      testWidgets('Rentang dan pendorong kekayaan di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..wealthReport = true;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(
          page(
            shot,
            ServerPage(
              api,
              hidden: false,
              clock: () => DateTime.utc(2027, 2, 3),
            ),
          ),
        );
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await choose('Masuk');
        await choose('Rencana, aset dan pengaturan');
        await choose('Kekayaan bersih');
        expect(find.text('Ekspor ringkasan CSV'), findsNothing);
        expect(find.text('Rp50.000,25'), findsOneWidget);
        expect(find.text('−Rp10.000,25'), findsOneWidget);
        await choose('Ubah rentang');
        await t.enterText(
          find.byKey(const ValueKey('remote-from')),
          '2027-01-10',
        );
        await t.enterText(
          find.byKey(const ValueKey('remote-to')),
          '2027-01-25',
        );
        await choose('Terapkan rentang');
        await choose('Lihat pendorong');
        expect(find.text('Rp100,50'), findsOneWidget);
        expect(find.text('Rp35,25'), findsNWidgets(2));
        expect(find.text('Portofolio uji'), findsOneWidget);
        expect(
          find.text('Sebagian nominal memakai perkiraan kurs.'),
          findsOneWidget,
        );
        expect(
          find.text('Aset tanpa harga acuan dihitung dengan nilai perolehan.'),
          findsOneWidget,
        );
        await choose('Lihat histori');
        expect(find.text('Rp50.000,25'), findsOneWidget);
        await choose('Rekonsiliasi');
        expect(find.text('Rp50.000,25'), findsOneWidget);
        expect(find.text('Rp49.900,25'), findsOneWidget);
        expect(find.text('−Rp40'), findsOneWidget);
        expect(find.text('Rp40'), findsOneWidget);
        expect(find.text('Sisa perubahan'), findsOneWidget);
        const documents = MethodChannel('id.lajur.lab.lajur/csv');
        final messenger = t.binding.defaultBinaryMessenger;
        var attempts = 0;
        messenger.setMockMethodCallHandler(documents, (call) async {
          expect(call.method, 'save');
          expect(call.arguments['name'], 'LAJUR-rekonsiliasi-kekayaan.csv');
          final csv = utf8
              .decode(call.arguments['bytes'] as Uint8List)
              .split('\n');
          expect(csv, hasLength(2));
          expect(
            csv.first,
            contains('Sisa perubahan (Rp);Harga perkiraan;Kurs perkiraan'),
          );
          expect(
            csv.last,
            '2027-01-10;2027-01-25;WIT;49900.25;50000.25;100.00;200.00;100.00;100.00;0.00;-40.00;40.00;0.00;0.00;0.00;Tidak;Tidak',
          );
          return ++attempts > 1;
        });
        addTearDown(() => messenger.setMockMethodCallHandler(documents, null));
        await choose('Ekspor ringkasan CSV');
        expect(attempts, 0);
        expect(find.text('Ekspor rekonsiliasi kekayaan'), findsOneWidget);
        await capture(t, shot, width, 'ekspor-kekayaan');
        await choose('Simpan berkas CSV');
        expect(find.text('Berkas CSV disimpan.'), findsNothing);
        expect(find.text('Rekonsiliasi kekayaan'), findsOneWidget);
        await choose('Ekspor ringkasan CSV');
        await choose('Simpan berkas CSV');
        expect(attempts, 2);
        expect(find.text('Berkas CSV disimpan.'), findsOneWidget);
        expect(t.takeException(), isNull);
      });
      testWidgets('Tinjau nilai inventaris kendaraan di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..vehicleCents = 1240025;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(page(shot, ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final widget = find.text(label).last;
          await t.ensureVisible(widget);
          await t.pumpAndSettle();
          await t.tap(widget);
          await t.pumpAndSettle();
        }

        Future<void> openVehicle() async {
          await choose('Rencana, aset dan pengaturan');
          await choose('Kendaraan');
          expect(find.text('Kendaraan lain'), findsNothing);
          await choose('Mobil uji');
        }

        Future<void> reviewValue() async {
          await openVehicle();
          await choose('Ubah nilai');
          await t.enterText(
            find.byKey(const ValueKey('remote-value')),
            '11900',
          );
          await choose('Periksa');
        }

        await choose('Masuk');
        await reviewValue();
        expect(find.text('Tinjau perubahan nilai'), findsOneWidget);
        expect(find.text('−Rp500,25'), findsOneWidget);
        expect(fixture.valuationWrites, 0);
        await capture(t, shot, width, 'tinjau-nilai');
        await t.binding.handlePopRoute();
        await t.pumpAndSettle();
        expect(fixture.valuationWrites, 0);
        await reviewValue();
        await choose('Simpan perubahan nilai');
        expect(fixture.valuationWrites, 1);
        expect(find.text('Rp61.900'), findsOneWidget);
        await openVehicle();
        expect(find.text('Rp11.900'), findsWidgets);
        expect(find.text('4 Jan 2027'), findsOneWidget);
        await capture(t, shot, width, 'riwayat-nilai');
        await choose('Ubah odometer');
        await t.enterText(find.byKey(const ValueKey('remote-km')), '0');
        await choose('Simpan odometer');
        expect(fixture.mileage, 0);
        expect(fixture.valuationWrites, 1);
        expect(t.takeException(), isNull);
      });
      testWidgets('Target tabungan beberapa rekening di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..goalAllocation = true;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        Future<void> type(String field, String value) async {
          final target = find.byKey(ValueKey('remote-$field'));
          await t.ensureVisible(target);
          await t.enterText(target, value);
          await t.pumpAndSettle();
        }

        Future<void> fill({bool checkLimit = false}) async {
          await choose('Rencana, aset dan pengaturan');
          await choose('Target tabungan');
          await choose('Tambah');
          expect(find.text('Tunai (maks. 69,75%)'), findsOneWidget);
          expect(find.text('Tabungan (maks. 100%)'), findsOneWidget);
          await type('name', 'Dana sekolah');
          await type('amount', '80000');
          await type('share-a3', '40');
          if (checkLimit) {
            await type('share-a1', '70');
            await choose('Periksa');
            expect(find.textContaining('Isi hingga 69,75%'), findsOneWidget);
            expect(fixture.goalWrites, 0);
          }
          await type('share-a1', '25,5');
          await choose('Periksa');
          expect(find.text('Periksa target tabungan'), findsOneWidget);
          expect(find.text('25,50%'), findsOneWidget);
          expect(find.text('40%'), findsOneWidget);
        }

        await choose('Masuk');
        await fill(checkLimit: true);
        await choose('Kembali');
        expect(fixture.goalWrites, 0);
        await fill();
        await choose('Simpan');
        expect(fixture.goalWrites, 1);
        expect(fixture.balance, 50000);
      });
      testWidgets('Sunting pembagian target tabungan di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..goalAllocation = true;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await choose('Masuk');
        await choose('Rencana, aset dan pengaturan');
        await choose('Target tabungan');
        await choose('Dana darurat');
        await choose('Ubah pembagian');
        expect(find.text('30,25'), findsOneWidget);
        expect(find.text('Tunai (maks. 100%)'), findsOneWidget);
        await t.enterText(find.byKey(const ValueKey('remote-share-a1')), '45');
        await t.enterText(find.byKey(const ValueKey('remote-share-a3')), '50');
        await choose('Periksa');
        expect(find.text('30,25% → 45%'), findsOneWidget);
        expect(find.text('0% → 50%'), findsOneWidget);
        expect(fixture.goalWrites, 0);
        await choose('Simpan');
        expect(fixture.goalWrites, 1);
        expect(fixture.balance, 50000);

        await choose('Rencana, aset dan pengaturan');
        await choose('Target tabungan');
        await choose('Dana darurat');
        await choose('Riwayat pembagian');
        expect(find.text('30,25% → 45%'), findsOneWidget);
        expect(find.text('0% → 50%'), findsOneWidget);
        await choose('Lebih lama');
        expect(find.text('25% → 30,25%'), findsOneWidget);
        await choose('Lebih baru');
        expect(find.text('30,25% → 45%'), findsOneWidget);
      });
      testWidgets('Inventaris barang di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture();
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        Future<void> openInventory() async {
          await choose('Rencana, aset dan pengaturan');
          await choose('Inventaris barang');
        }

        await choose('Masuk');
        await openInventory();
        await choose('Tambah barang');
        await t.enterText(find.byKey(const ValueKey('remote-name')), 'Kamera');
        await t.enterText(
          find.byKey(const ValueKey('remote-date')),
          '2026-12-15',
        );
        await t.enterText(
          find.byKey(const ValueKey('remote-price')),
          '125000,75',
        );
        await choose('Periksa');
        expect(find.text('Rp125.000,75'), findsNWidgets(2));
        expect(fixture.inventoryItem, isNull);
        await choose('Simpan');
        await openInventory();
        await choose('Kamera');
        await choose('Ubah nilai barang');
        await t.enterText(
          find.byKey(const ValueKey('remote-value')),
          '98000,25',
        );
        await choose('Periksa');
        expect(find.text('−Rp27.000,50'), findsOneWidget);
        expect(fixture.inventoryValueAttempts, 0);
        await choose('Simpan');
        expect(fixture.inventoryValueAttempts, 2);
        expect(fixture.balance, 50000);
        await openInventory();
        await choose('Kamera');
        expect(find.text('Rp125.000,75 → Rp98.000,25'), findsOneWidget);
      });
      testWidgets('Riwayat target tabungan di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture();
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(page(shot, ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await choose('Masuk');
        await choose('Rencana, aset dan pengaturan');
        await choose('Target tabungan');
        expect(find.text('Mata uang lain'), findsNothing);
        await choose('Dana darurat');
        expect(find.text('Rp225,75'), findsOneWidget);
        expect(find.text('Rp274,25'), findsOneWidget);
        expect(find.text('Turun Rp25,25'), findsOneWidget);
        expect(find.text('31 Jan 2027'), findsOneWidget);
        expect(find.text('31 Des 2026'), findsOneWidget);
        expect(find.text('30 Nov 2026'), findsNothing);
        expect(find.text('3 Feb 2027'), findsNothing);
        await capture(t, shot, width, 'riwayat-target');
        await t.binding.handlePopRoute();
        await t.pumpAndSettle();
        await choose('Rencana, aset dan pengaturan');
        await choose('Target tabungan');
        await choose('Target baru');
        expect(
          find.text('Riwayat akhir bulan belum tersedia.'),
          findsOneWidget,
        );
        expect(fixture.posts, 0);
        expect(t.takeException(), isNull);
      });
      testWidgets('Kontribusi investasi tercatat di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture();
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(
          page(
            shot,
            ServerPage(
              api,
              hidden: false,
              clock: () => DateTime.utc(2027, 2, 3),
            ),
          ),
        );
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await choose('Masuk');
        await choose('Rencana, aset dan pengaturan');
        await choose('Kontribusi investasi');
        expect(find.text('Rp1.000,50'), findsOneWidget);
        await choose('Ubah rentang');
        await t.enterText(
          find.byKey(const ValueKey('remote-from')),
          '2027-02-01',
        );
        await choose('Terapkan rentang');
        expect(find.text('−Rp250,25'), findsNWidgets(2));
        expect(find.text('Rp1.250,75'), findsNothing);
        await choose('1 Feb 2027 – 3 Feb 2027');
        expect(find.text('Portofolio uji'), findsOneWidget);
        expect(find.text('−Rp410'), findsOneWidget);
        expect(fixture.posts, 0);
        await capture(t, shot, width, 'kontribusi');
      });
      testWidgets('Periksa catat otomatis untuk jadwal terbatas $width dp', (
        t,
      ) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..occurrenceCap = 2;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        Future<void> detail() async {
          await choose('Rencana, aset dan pengaturan');
          await choose('Tagihan');
          await choose('Internet');
        }

        await choose('Masuk');
        await detail();
        expect(find.text('Jumlah periode'), findsOneWidget);
        await choose('Aktifkan catat otomatis');
        expect(find.textContaining('saat jatuh tempo'), findsOneWidget);
        await choose('Kembali');
        expect(fixture.posts, 0);
        await detail();
        await choose('Aktifkan catat otomatis');
        await choose('Aktifkan catat otomatis');
        expect(fixture.billAutomatic, true);
        await detail();
        expect(find.text('Pencatatan otomatis aktif'), findsOneWidget);
        expect(find.text('Bayar'), findsNothing);
        await choose('Matikan catat otomatis');
        await choose('Matikan catat otomatis');
        expect(fixture.billAutomatic, false);
        expect(fixture.balance, 50000);
        expect(t.takeException(), isNull);
      });
      testWidgets('Tinjau perubahan jadwal terbatas di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..occurrenceCap = 2;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(page(shot, ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        Future<void> edit() async {
          await choose('Rencana, aset dan pengaturan');
          await choose('Tagihan');
          await choose('Internet');
          await choose('Ubah jadwal');
          await t.enterText(
            find.byKey(const ValueKey('remote-amount')),
            '2750',
          );
          await t.enterText(
            find.byKey(const ValueKey('remote-due')),
            '2099-02-14',
          );
          await t.enterText(find.byKey(const ValueKey('remote-total')), '4');
          await choose('Periksa perubahan');
        }

        await choose('Masuk');
        await edit();
        expect(find.text('Rp2.750'), findsOneWidget);
        expect(find.text('Nominal sebelumnya'), findsOneWidget);
        expect(find.text('Jumlah periode'), findsOneWidget);
        expect(find.text('Sisa periode'), findsOneWidget);
        expect(fixture.posts, 0);
        await capture(t, shot, width, 'ubah-jadwal');
        await choose('Kembali');
        expect(fixture.posts, 0);
        await edit();
        await choose('Simpan');
        expect(fixture.posts, 1);
        expect(fixture.balance, 50000);
      });
      testWidgets('Buka ulang cicilan selesai di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()
          ..completedBill = true
          ..occurrenceCap = 1;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await choose('Masuk');
        await choose('Rencana, aset dan pengaturan');
        await choose('Tagihan');
        await choose('Internet');
        await choose('Buka ulang periode');
        expect(find.text('Aktif kembali'), findsOneWidget);
        expect(find.text('Saldo tetap'), findsOneWidget);
        expect(fixture.posts, 0);
        await choose('Buka ulang');
        expect(fixture.posts, 1);
        expect(fixture.balance, 50000);
      });
      testWidgets('Perpanjang cicilan selesai di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()
          ..completedBill = true
          ..occurrenceCap = 1;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        Future<void> extend() async {
          await choose('Rencana, aset dan pengaturan');
          await choose('Tagihan');
          await choose('Internet');
          await choose('Tambah periode');
          await t.enterText(
            find.byKey(const ValueKey('remote-additional')),
            '2',
          );
          await choose('Periksa perpanjangan');
        }

        await choose('Masuk');
        await extend();
        expect(find.text('Jumlah periode baru'), findsOneWidget);
        expect(find.text('3 periode'), findsOneWidget);
        expect(find.text('2 periode'), findsOneWidget);
        expect(find.text('Jatuh tempo berikutnya'), findsOneWidget);
        await choose('Kembali');
        expect(fixture.posts, 0);
        await extend();
        await choose('Perpanjang');
        expect(fixture.posts, 1);
        expect(fixture.completedBill, false);
        expect(fixture.balance, 50000);
      });
      testWidgets('Koreksi periode tanpa debit kedua $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()
          ..correction = true
          ..includeRows = true
          ..price = 2000;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        final shot = GlobalKey();
        await t.pumpWidget(page(shot, ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        var frame = 0;
        Future<void> sample(int count) async {
          if (width != 320 || Platform.environment['PERIOD_MOTION'] != '1') {
            return;
          }
          for (int i = 0; i < count; i++) {
            await t.pump(const Duration(milliseconds: 40));
            await capture(
              t,
              shot,
              width,
              'frame-${(frame++).toString().padLeft(3, '0')}',
            );
          }
        }

        Future<void> choose(String label, {bool record = false}) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          if (record) await sample(34);
          await t.pumpAndSettle();
        }

        Future<void> detail() async {
          await choose('Rencana, aset dan pengaturan');
          await choose('Tagihan');
          await choose('Internet');
        }

        await choose('Masuk');
        await detail();
        await choose('Tautkan pengeluaran');
        expect(find.text('Rahasia'), findsNothing);
        expect(find.text('Sudah lunas'), findsNothing);
        await capture(t, shot, width, 'pilih');
        await sample(25);
        await choose('Wi-Fi Januari', record: true);
        await capture(t, shot, width, 'tautkan');
        expect(find.text('Saldo tetap'), findsOneWidget);
        expect(fixture.posts, 0);
        await choose('Tautkan', record: true);
        await sample(12);
        expect(fixture.posts, 1);
        await detail();
        await choose('Riwayat periode');
        await choose('Buka ulang periode');
        await capture(t, shot, width, 'buka');
        await t.binding.handlePopRoute();
        await t.pumpAndSettle();
        expect(fixture.posts, 1);
        await detail();
        await choose('Riwayat periode');
        await choose('Buka ulang periode');
        await choose('Buka ulang');
        expect(fixture.posts, 2);
        expect(fixture.payments, 0);
        expect(fixture.balance, 50000);
        expect(t.takeException(), isNull);
      });
      testWidgets('Periode pelacak manual WIT di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture();
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        addTearDown(api.close);
        await t.pumpWidget(page(GlobalKey(), ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> choose(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        Future<void> enter(String field, String value) async {
          final target = find.byKey(ValueKey('remote-$field'));
          await t.ensureVisible(target);
          await t.enterText(target, value);
          await t.pumpAndSettle();
        }

        Future<void> openList() async {
          await choose('Rencana, aset dan pengaturan');
          await choose('Pelacak pengeluaran');
        }

        await choose('Masuk');
        await openList();
        await choose('Tambah');
        await enter('name', 'Pekan makan');
        await enter('limit', '5000');
        await enter('start', '2026-12-01');
        await enter('end', '2026-12-01');
        await choose('Periksa');
        expect(find.text('Zona buku'), findsOneWidget);
        expect(find.text('WIT'), findsWidgets);
        expect(fixture.manualTracker, isNull);
        await choose('Simpan');
        await openList();
        await choose('Pekan makan');
        expect(find.text('Rp1.200,25'), findsOneWidget);
        await choose('Atur periode');
        await enter('end', '2026-12-02');
        await choose('Periksa');
        expect(find.text('Periksa periode pelacak'), findsOneWidget);
        expect(fixture.trackerPeriodWrites, 0);
        await choose('Simpan');
        expect(fixture.trackerPeriodWrites, 1);
        await openList();
        await choose('Pekan makan');
        await choose('Pilih transaksi');
        expect(find.text('Nasi'), findsOneWidget);
        expect(find.text('Di luar periode'), findsNothing);
      });
      testWidgets('Periksa batas anggaran di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 690 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..budgeting = true;
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        final db = Ledger(NativeDatabase.memory());
        await db.account(0, const Account('Lokal', 10000, 0));
        final work = await Workspace.load(db);
        final container = ProviderContainer(
          overrides: [workspaceProvider.overrideWithValue(work)],
        );
        final local = container.read(bookProvider.notifier);

        addTearDown(db.close);
        addTearDown(container.dispose);
        final month = DateTime.utc(2027);
        await local.setLimits(month, [550000, 200000, 125000]);
        final shot = GlobalKey();
        final updates = <String, int>{};
        await t.pumpWidget(
          page(
            shot,
            ServerPage(
              api,
              hidden: false,
              local: local,
              onLimits: updates.addAll,
            ),
          ),
        );
        await t.pumpAndSettle();
        Future<void> tap(String label) async {
          final target = find.text(label).last;
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await tap('Masuk');
        await db.allow(
          IncomingRule(
            api.owner.scope,
            'a1',
            0,
            '2026-01-01T00:00:00Z',
            'rev',
            {'c': 0, 't': 1, 's': 2},
          ),
          () => true,
        );
        Future<void> openPeriod() async {
          for (final label in [
            'Rencana, aset dan pengaturan',
            'Anggaran kategori',
            'Rumah',
            '2027-01-01',
          ]) {
            await tap(label);
          }
        }

        Future<void> open() async {
          await openPeriod();
          await tap('Selaraskan batas');
        }

        await open();
        expect(find.text('Rp875.000'), findsOneWidget);
        await capture(t, shot, width, 'batas');
        await tap('Ke perangkat');
        expect(find.text('Rp825.000'), findsOneWidget);
        expect(fixture.writes, 0);
        await t.binding.handlePopRoute();
        await t.pumpAndSettle();
        expect(updates, isEmpty);
        await open();
        Future<void> toggle(int category) async {
          final check = find.byKey(ValueKey('limit-copy-$category'));
          await t.ensureVisible(check);
          await t.tap(check);
          await t.pumpAndSettle();
        }

        if (width == 320) {
          await tap('Ke perangkat');
          await toggle(1);
          await toggle(2);
          expect(find.text('Rp775.000'), findsOneWidget);
          await tap('Terapkan ke perangkat');
          expect(updates, {limitKey(month, 0): 450000});
          expect(fixture.writes, 0);
        } else {
          await toggle(0);
          expect(find.text('Rp775.000'), findsOneWidget);
          await tap('Terapkan ke server');
          expect(fixture.caps, [450000, 200000, 125000]);
          expect(fixture.writes, 1);
          expect(updates, isEmpty);
        }
        expect(local.current.total, 10000);
        fixture.budgetGroupDraft = true;
        final priorWrites = fixture.writes;
        final priorLocalLimits = await db.preferences();
        final food = priorLocalLimits[limitKey(month, 0)]!;
        final combined = food + 200000;
        await openPeriod();
        await tap('Tambah gabungan');
        await tap('Makan & minum');
        await tap('Transportasi');
        await tap('Periksa gabungan');
        expect(fixture.budgetGroup, isNull);
        await t.enterText(
          find.byKey(const ValueKey('remote-name')),
          'Kebutuhan harian uji',
        );
        await tap('Simpan gabungan');
        expect(fixture.budgetGroup?['categoryIds'], ['c', 't']);
        expect(fixture.budgetGroup?['activeFrom'], '2027-01-01');
        await open();
        expect(find.text('Kebutuhan harian uji'), findsOneWidget);
        expect(
          find.text('Makan & minum ${rp(food)} · Transportasi Rp200.000'),
          findsOneWidget,
        );
        await tap('Ke perangkat');
        expect(find.text('Hanya ke server'), findsOneWidget);
        expect(find.byKey(const ValueKey('limit-copy-0')), findsNothing);
        await tap('Ke server');
        if (width == 320) await toggle(2);
        await capture(t, shot, width, 'batas-gabungan');
        expect(fixture.writes, priorWrites);
        await tap('Terapkan ke server');
        expect(fixture.caps[0], combined);
        expect(fixture.writes, priorWrites + 1);
        expect(await db.preferences(), priorLocalLimits);
        await db.configure(limitKey(month), 950000);
        await openPeriod();
        await tap('Batas total periode');
        expect(find.text('Tanpa batas'), findsOneWidget);
        await tap('Selaraskan batas total');
        await tap('Ke server');
        expect(find.text('Rp950.000'), findsNWidgets(2));
        expect(fixture.budgetTotalWrites, 0);
        await tap('Simpan');
        expect(fixture.budgetTotal, 950000);
        expect(fixture.budgetTotalWrites, 1);
        fixture.budgetTotal = 910000;
        await openPeriod();
        await tap('Batas total periode');
        await tap('Selaraskan batas total');
        await tap('Ke perangkat');
        expect(find.text('Rp910.000'), findsNWidgets(2));
        await tap('Simpan');
        expect(updates[limitKey(month)], 910000);
        expect((await db.preferences())[limitKey(month)], 910000);
        expect(fixture.budgetTotalWrites, 1);
        expect(fixture.caps[0], combined);
        expect(t.takeException(), isNull);
      });
      testWidgets('Salin dua arah dan akses rekening di $width dp', (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 690 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture();
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: fixture,
        );
        final db = Ledger(NativeDatabase.memory());
        await db.account(0, const Account('Lokal', 10000, 0));
        final work = await Workspace.load(db);
        final container = ProviderContainer(
          overrides: [workspaceProvider.overrideWithValue(work)],
        );
        final local = container.read(bookProvider.notifier);
        await local.post(
          Line('Kopi', -2500, 0, 0, DateTime.utc(2026, 1, 1), 'QRIS'),
        );
        final shot = GlobalKey();
        await t.pumpWidget(
          page(shot, ServerPage(api, hidden: true, local: local)),
        );
        await t.pumpAndSettle();
        Future<void> tap(Finder target) async {
          await t.ensureVisible(target.last);
          await t.pumpAndSettle();
          await t.tap(target.last);
          await t.pumpAndSettle();
        }

        await tap(find.text('Masuk'));
        expect(find.text('Kirim dari buku lokal'), findsNothing);
        expect(find.text('Rekening dan akses'), findsNothing);
        await tap(find.byTooltip('Buka nominal'));
        await tap(find.text('Rekening dan akses'));
        await tap(find.text('Undangan masuk'));
        expect(find.textContaining('Belum ada data'), findsOneWidget);
        await tap(find.text('Kirim dari buku lokal'));
        await tap(find.text('Kopi'));
        await tap(find.text('Periksa'));
        expect(fixture.posts, 0);
        expect(find.text('Rp47.500'), findsOneWidget);
        await tap(find.text('Kirim transaksi'));
        expect(fixture.posts, 1);
        expect(local.current.total, 7500);
        await tap(find.text('Kirim dari buku lokal'));
        expect(find.text('Tidak ada transaksi lokal baru.'), findsOneWidget);
        fixture.includeRows = true;
        await tap(find.byTooltip('Muat ulang'));
        expect(find.text('Rahasia'), findsNothing);
        await tap(find.text('Nasi'));
        await tap(find.text('Salin ke buku lokal'));
        await tap(find.text('Periksa'));
        expect(local.current.total, 7500);
        await tap(find.text('Salin transaksi'));
        expect(local.current.total, 6300);
        expect((await db.read()).total, 6300);
        fixture.price = 1400;
        await tap(find.byTooltip('Muat ulang'));
        expect(find.textContaining('Periksa koreksi'), findsOneWidget);
        await tap(find.text('Nasi'));
        expect(find.text('Salin ke buku lokal'), findsNothing);
        await tap(find.text('Periksa salinan lokal'));
        expect(local.current.total, 6300);
        expect(find.text('Rp6.100'), findsOneWidget);
        await tap(find.text('Terapkan koreksi lokal'));
        expect(local.current.total, 6100);
        expect((await db.read()).lines, hasLength(2));
        expect(find.textContaining('Tersalin'), findsOneWidget);
        expect(find.text('2 salinan cocok'), findsOneWidget);
        await tap(find.text('Rencana'));
        expect(find.text('Nasi'), findsNothing);
        final beforeResume = fixture.checks;
        t.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
        fixture
          ..price = 1650
          ..balance = 45850;
        t.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
        await t.pumpAndSettle();
        expect(fixture.checks, greaterThan(beforeResume));
        expect(find.text('Rp45.850'), findsWidgets);
        expect(find.text('Nasi'), findsNothing);
        expect(local.current.total, 6100);
        await capture(t, shot, width, 'terdeteksi');
        await tap(find.text('1 salinan berbeda'));
        expect(find.text('Salinan di perangkat'), findsOneWidget);
        await capture(t, shot, width, 'salinan');
        await tap(find.text('Nasi'));
        expect(find.text('Rp5.850'), findsOneWidget);
        await capture(t, shot, width, 'koreksi');
        await tap(find.text('Terapkan koreksi lokal'));
        expect(local.current.total, 5850);
        expect((await db.read()).lines, hasLength(2));
        expect(find.text('2 salinan cocok'), findsOneWidget);
        await tap(find.byTooltip('Samarkan nominal'));
        final beforePrivate = fixture.checks;
        t.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
        t.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
        await t.pumpAndSettle();
        expect(fixture.checks, beforePrivate);
        expect(find.text('2 salinan cocok'), findsNothing);
        await t.pumpWidget(const SizedBox.shrink());
        container.dispose();
        await db.close();
      });
    }
    for (final width in [320, 393]) {
      testWidgets('Buka ulang, cek bukti dan kembali ke layar $width dp', (
        t,
      ) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final fixture = _Fixture()..failures.add(503);
        final vault = Memory();
        ServerSession connect() => ServerSession(
          Uri.parse('https://synthetic.invalid'),
          vault,
          adapter: fixture,
        );
        await t.runAsync(() async {
          final first = connect();
          await first.login('uji@example.test', 'synthetic');
          final line = Line(
            'Nasi',
            -2500,
            0,
            0,
            DateTime.utc(2026, 12, 1, 6),
            'Tunai',
          );
          await first.queue.enqueue(
            reviewCommand(
              line,
              source: 'a1',
              before: 50000,
              paymentType: 'cash',
              categoryId: 'c',
            ),
          );
          await expectLater(
            first.queue.drain(first.exchange),
            throwsA(isA<Refusal>()),
          );
          first.close();
        });
        final api = connect();
        fixture.offline = width == 320;
        final shot = GlobalKey();
        await t.pumpWidget(page(shot, ServerPage(api, hidden: width == 320)));
        await t.pumpAndSettle();
        if (width == 320) {
          fixture.offline = false;
          await t.tap(find.text('Coba pulihkan sesi'));
          await t.pumpAndSettle();
          expect(fixture.lookups, 0);
          expect(find.text('Periksa bukti'), findsNothing);
          await t.tap(find.byTooltip('Buka nominal'));
          await t.pumpAndSettle();
        }
        expect(fixture.lookups, 1);
        expect(find.text('Menunggu bukti'), findsOneWidget);
        expect(await api.queue.pending(), hasLength(1));
        await capture(t, shot, width, 'tertunda');
        await t.tap(find.text('Periksa bukti'));
        await t.pumpAndSettle();
        expect(fixture.lookups, 2);
        expect(fixture.commands, hasLength(1));
        await t.tap(find.text('Coba otomatis hingga 3 kali'));
        await t.pumpAndSettle();
        expect(find.text('Hentikan percobaan'), findsOneWidget);
        t.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
        await t.pump(const Duration(seconds: 5));
        expect(fixture.lookups, 2);
        fixture
          ..balance = 47500
          ..price = 2500
          ..includeRows = true;
        t.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
        await t.pump();
        await t.pumpAndSettle();
        expect(fixture.lookups, 3);
        expect(fixture.commands, hasLength(1));
        expect(await api.queue.pending(), isEmpty);
        expect(find.text('Rp47.500'), findsWidgets);
        expect(find.text('Menunggu bukti'), findsNothing);
        expect(find.text('Nasi'), findsOneWidget);
        expect(find.text('Rahasia'), findsNothing);
        await capture(t, shot, width, 'pulih');
      });
    }
  });
}
