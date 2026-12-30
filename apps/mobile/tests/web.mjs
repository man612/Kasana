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
  await p.getByLabel('Bulan sesudahnya', { exact: true }).click();
  await click('15');
  await click('Jadwalkan');
  const day = await p.getByLabel('Tanggal (YYYY-MM-DD) · 12.00 WIB', { exact: true }).inputValue();
  assert.equal(day.slice(-2), '15');
  await fill('Nominal (Rp)', '10000');
  await fill('Catatan', 'Jadwal uji');
  await click('Periksa transaksi');
  await click('Simpan transaksi');
  await p.getByText('Jadwal uji', { exact: true }).waitFor();
  await p.getByText('Rp477.500', { exact: true }).waitFor();
  await p.getByLabel(day + ', ada jadwal', { exact: true }).click();
  await p.getByText('Jadwal uji', { exact: true }).waitFor();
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
  await click('Rencana');
  await click('Jadwal uji');
  await click('Catat sekarang');
  await p.getByText('Belum ada rencana.', { exact: false }).waitFor();
  await click('Jurnal');
  await click('Jadwal uji');
  await click('Ubah transaksi');
  await fill('Nominal (Rp)', '8000');
  await fill('Catatan', 'Jadwal lunas');
  await click('Simpan perubahan');
  await p.getByText('Jadwal lunas', { exact: true }).waitFor();
  await p.reload();
  await p.getByText('Rp479.500', { exact: true }).first().waitFor();
  await click('Analisis pengeluaran');
  await p.getByText('Rp20.500', { exact: true }).first().waitFor();
  await p.getByText('100%', { exact: true }).first().waitFor();
  await p.getByLabel('Tutup', { exact: true }).first().click();
  // First the server commits but the client misses the response. Then a
  // second payment is entered before the connection is restored.
  const path = '**/api/v1/transactions/reviewed';
  const attempts = [];
  let disconnected = true;
  await p.route(path, async (route) => {
    const key = route.request().postDataJSON().command;
    attempts.push(key);
    if (!disconnected) return route.continue();
    if (attempts.length === 1) {
      const accepted = await route.fetch();
      assert.equal(accepted.status(), 200);
    }
    await route.abort('connectionfailed');
  });
  const addExpense = async (value, note) => {
    await p.getByLabel('Tambah transaksi', { exact: true }).click();
    await fill('Nominal (Rp)', value);
    await fill('Catatan', note);
    await click('Periksa transaksi');
    await click('Simpan transaksi');
    await p.getByText('Kirim ulang', { exact: true }).waitFor();
  };
  await addExpense('500', 'Percobaan pertama');
  await addExpense('1000', 'Percobaan kedua');
  await p.getByText('2 transaksi menunggu', { exact: true }).waitFor();
  disconnected = false;
  await click('Kirim ulang');
  await p.getByText('Rp478.000', { exact: true }).first().waitFor();
  await p.getByText('Kirim ulang', { exact: true }).waitFor({ state: 'hidden' });
  assert.equal(new Set(attempts).size, 2);
  assert.equal(attempts[0], attempts[1]);
  await click('Jurnal');
  await p.getByText('Percobaan kedua', { exact: true }).waitFor();
  assert.equal(await p.getByText('Percobaan pertama', { exact: true }).count(), 1);
  assert.deepEqual(failures, []);
  console.log('Login ulang, jurnal, kalender, anggaran, konfirmasi, koreksi dan rincian pengeluaran berhasil.');
} finally {
  await b.close();
}
