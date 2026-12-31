import assert from 'node:assert/strict';
import test from 'node:test';

import { issuerArt } from '../src/issuer.ts';
import { suggestedPayment } from '../src/ledger.ts';

test('Sembilan sampul lokal sesuai keluarga dan varian kartu', () => {
  for (const [name, key] of Object.entries({
    'BCA Utama': 'paspor_blue',
    'Bank Central Asia Gold': 'paspor_gold',
    'BCA-Platinum': 'paspor_platinum',
    'Mandiri Gold': 'mandiri_1',
    MANDIRI: 'mandiri_2',
    'Mandiri Silver': 'mandiri_3',
    'Mandiri Visa Gold': 'mandiri_4',
    'Mandiri VISA Platinum': 'mandiri_5',
    'Mandiri Bisnis': 'mandiri_6',
  }))
    assert.equal(issuerArt(name, 'current-account'), key);
});
test('Tidak menebak sampul ketika bank ambigu atau jenisnya tidak cocok', () => {
  for (const name of [
    'BCA Mandiri',
    'Mandiri Syariah',
    'blu BCA',
    'BCA BNI',
    'MyBCA',
    'BRI',
    'BCA kartu kredit',
    'Tunai',
  ])
    assert.equal(issuerArt(name, 'saving'), undefined);
  for (const kind of ['credit-card', 'cash', 'digital-wallet']) assert.equal(issuerArt('BCA', kind), undefined);
});
test('Saran bayar mengikuti jenis rekening dan transaksi, tanpa melihat nama bank', () => {
  assert.equal(suggestedPayment('expense', 'cash'), 'cash');
  assert.equal(suggestedPayment('expense', 'digital-wallet'), 'eWallet');
  assert.equal(suggestedPayment('expense', 'current-account'), 'qris');
  assert.equal(suggestedPayment('transfer', 'cash'), 'bankTransfer');
});
