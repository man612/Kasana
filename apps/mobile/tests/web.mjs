import { chromium } from '@playwright/test';
import assert from 'node:assert/strict';
const b = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH });
const failures = [];
const p = await b.newPage({ viewport: { width: 393, height: 852 }, isMobile: true, hasTouch: true });
p.on('pageerror', (e) => failures.push(e.message));
p.on('response', (r) => {
  if (r.url().includes('/api/') && r.status() >= 400) failures.push(r.status() + ' ' + new URL(r.url()).pathname);
});
p.setDefaultTimeout(30000);
const click = (name) => p.getByText(name, { exact: true }).first().click();
const fill = (name, value) => p.getByLabel(name, { exact: true }).first().fill(value);
try {
  await p.goto('http://127.0.0.1:8091', { timeout: 120000 });
  await click('Buat akun baru');
  await fill('Nama', 'Yasmin');
  const email = crypto.randomUUID() + '@example.test',
    password = crypto.randomUUID();
  await fill('Email', email);
  await fill('Kata sandi', password);
  await click('Daftar');
  await click('Tambah rekening');
  await fill('Nama rekening', 'Dompet');
  await fill('Saldo awal (Rp)', '500000');
  await click('Simpan rekening');
  await p.getByText('Rp500.000', { exact: true }).first().waitFor();
  await p.getByLabel('Tambah transaksi', { exact: true }).click();
  await fill('Nominal (Rp)', '12500');
  await fill('Catatan', 'Makan siang');
  await click('Periksa transaksi');
  await click('Simpan transaksi');
  await p.getByText('Rp487.500', { exact: true }).first().waitFor();
  await click('Rencana');
  await click('Jadwalkan');
  await fill('Nominal (Rp)', '10000');
  await fill('Catatan', 'Jadwal uji');
  await click('Periksa transaksi');
  await click('Simpan transaksi');
  await p.getByText('Jadwal uji', { exact: true }).waitFor();
  await p.getByText('Rp477.500', { exact: true }).waitFor();
  await click('Tambah anggaran');
  await fill('Nama', 'Rutin');
  await click('Simpan');
  await p.getByText('Rutin', { exact: true }).waitFor();
  await click('Jurnal');
  await p.getByText('Makan siang').waitFor();
  await p.reload();
  await p.getByText('Rp487.500', { exact: true }).first().waitFor();
  await p.getByLabel('Pengaturan', { exact: true }).click();
  await p.getByRole('button', { name: 'Keluar', exact: true }).click();
  await fill('Email', email);
  await fill('Kata sandi', password);
  await click('Masuk');
  await p.getByText('Rp487.500', { exact: true }).first().waitFor();
  assert.deepEqual(failures, []);
  console.log('Login, rekening, pengeluaran, jurnal, rencana, anggaran dan login ulang berhasil.');
} finally {
  await b.close();
}
