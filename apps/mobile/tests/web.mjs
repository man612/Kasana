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
  await click('Kelola anggaran');
  await p.getByText('Kategori pos baru', { exact: true }).waitFor();
  await p.getByText('Makan & minum', { exact: true }).last().click();
  await click('Tambah pos');
  await click('Atur batas');
  await fill('Batas (Rp)', '100000');
  await click('Simpan batas');
  await p.getByText('Sisa Rp87.500', { exact: true }).waitFor();
  await p.getByLabel('Tutup', { exact: true }).first().click();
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
  await click('Arus kas');
  await p.getByText('Keluar bersih', { exact: true }).waitFor();
  await p.getByText('−Rp20.500', { exact: true }).first().waitFor();
  await p.getByLabel('Tutup', { exact: true }).first().click();
  await click('Jurnal');
  await click('Jadwal lunas');
  await click('Keluarkan dari statistik');
  await p.getByRole('button', { name: 'Keluarkan dari statistik', exact: true }).click();
  await p.getByText('Di luar statistik', { exact: false }).first().waitFor();
  await p.reload();
  await p.getByText('Rp479.500', { exact: true }).first().waitFor();
  await click('Analisis pengeluaran');
  await p.getByText('Rp12.500', { exact: true }).first().waitFor();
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
  await click('Rekening');
  await click('Dompet');
  await click('Riwayat saldo');
  await p.getByText('Saldo awal Rp500.000', { exact: true }).waitFor();
  await p.getByText('−Rp22.000', { exact: true }).first().waitFor();
  await p.getByLabel('Tutup', { exact: true }).first().click();
  await click('Rencana');
  await click('Pinjaman');
  await click('Tambah pinjaman');
  await fill('Nama', 'Cicilan motor');
  await fill('Pokok pinjaman baru (Rp)', '100000');
  await click('Simpan');
  await click('Bayar pokok');
  await fill('Nominal (Rp)', '15000');
  await click('Periksa transaksi');
  await p.getByText('Sisa pokok · Rp85.000', { exact: true }).waitFor();
  await click('Simpan transaksi');
  await p.getByText(/Rp85.000 · .*1 pembayaran/).waitFor();
  await p.reload();
  await click('Rekening');
  await p.getByText('Rp463.000', { exact: true }).first().waitFor();
  await click('Rencana');
  await click('Garasi');
  await click('Tambah kendaraan');
  await fill('Nama', 'Motor keluarga');
  await fill('Merek', 'Honda');
  await fill('Model', 'Beat');
  await fill('Tahun', '2024');
  await fill('Harga beli (Rp)', '15000000');
  await click('Simpan');
  await click('Detail kendaraan');
  await fill('Odometer (km)', '12520');
  await click('Simpan kilometer');
  await p.getByText('12.520 km', { exact: true }).waitFor();
  await p.reload();
  await click('Rencana');
  await click('Garasi');
  await p.getByText('12.520 km', { exact: true }).waitFor();
  await click('Investasi');
  await click('Tambah portofolio');
  await fill('Nama', 'Aset pribadi');
  await click('Simpan');
  await click('Lihat aset');
  await click('Tambah aset');
  await fill('Nama aset', 'Emas batangan');
  await fill('Kode aset', 'Emas');
  await fill('Jumlah unit', '1,5');
  await fill('Total modal (Rp)', '14000');
  await fill('Harga per unit (Rp)', '10001');
  await click('Simpan aset');
  await p.getByText('Selisih · Rp1.002', { exact: true }).waitFor();
  await click('Perbarui harga');
  await fill('Harga per unit (Rp)', '12000');
  await click('Simpan harga');
  await p.getByText('Selisih · Rp4.000', { exact: true }).waitFor();
  await p.getByLabel('Tutup', { exact: true }).first().click();
  // A first journal GET may predate a payment. Hold that empty response until
  // the payment commits and verify that a fresh read can supersede it.
  await click('Jurnal');
  const pendingRead = Promise.withResolvers();
  const releaseRead = Promise.withResolvers();
  let reads = 0;
  await p.route('**/api/v1/transactions?**', async (route) => {
    if (new URL(route.request().url()).searchParams.get('noteSearch') !== 'Jeda' || ++reads > 1)
      return route.continue();
    const response = await route.fetch();
    pendingRead.resolve();
    await releaseRead.promise;
    await route.fulfill({ response });
  });
  await fill('Cari di jurnal', 'Jeda');
  await Promise.race([
    pendingRead.promise,
    p.waitForTimeout(10000).then(() => {
      throw Error('Jurnal tidak dimuat');
    }),
  ]);
  try {
    await p.getByLabel('Tambah transaksi', { exact: true }).click();
    await fill('Nominal (Rp)', '500');
    await fill('Catatan', 'Jeda transaksi');
    await click('Periksa transaksi');
    await click('Simpan transaksi');
    await p.getByText('Jeda transaksi', { exact: true }).waitFor();
    assert.ok(reads >= 2);
  } finally {
    releaseRead.resolve();
  }
  await click('Rekening');
  await p.getByText('Rp462.500', { exact: true }).first().waitFor();
  await click('Jurnal');
  await p.getByText('Jeda transaksi', { exact: true }).waitFor();
  await click('Rencana');
  await click('Tagihan');
  await click('Tambah tagihan');
  await fill('Nama', 'Internet rumah');
  await fill('Nominal tagihan (Rp)', '32000');
  await click('Simpan');
  await click('Tinjau tagihan');
  await p.getByText('Sisa saldo Rp430.500', { exact: true }).waitFor();
  await click('Catat pembayaran');
  await p.getByText(/1 kali dibayar/).waitFor();
  const due = p.getByText(/^Jatuh tempo \d/).first();
  const beforeSkip = await due.textContent();
  await click('Tinjau tagihan');
  await click('Lewati periode');
  await click('Ya, lewati periode');
  await p.getByText(beforeSkip, { exact: true }).first().waitFor({ state: 'hidden' });
  await due.waitFor();
  assert.notEqual(await due.textContent(), beforeSkip);
  await p.reload();
  await click('Rekening');
  await p.getByText('Rp430.500', { exact: true }).first().waitFor();
  await click('Jurnal');
  await click('Impor mutasi');
  await fill(
    'Mutasi rekening',
    'TF21;2025-05-01 01:15;10000;Setoran pasar\nTF22;2025-05-01 09:15;100;Lewati baris ini',
  );
  await click('Periksa mutasi');
  await p.getByText('Lewati', { exact: true }).last().click();
  await p.getByText('Setelah impor Rp440.500', { exact: true }).waitFor();
  await click('Simpan 1 mutasi');
  await p.getByText('Setoran pasar', { exact: true }).waitFor();
  await p.reload();
  await click('Rekening');
  await p.getByText('Rp440.500', { exact: true }).first().waitFor();
  await p.getByLabel('Pengaturan', { exact: true }).click();
  await click('WITA');
  await p.getByText('Indonesia · Rupiah (IDR) · WITA', { exact: true }).waitFor();
  await p.reload();
  await p.getByText('RUPIAH / WITA', { exact: true }).waitFor();
  await click('Analisis pengeluaran');
  await click('Kekayaan bersih');
  for (const value of ['Rp440.500', 'Rp18.000', 'Rp15.000.000', '−Rp85.000', 'Rp15.373.500']) {
    await p.getByText(value, { exact: true }).first().waitFor();
  }
  assert.deepEqual(failures, []);
  console.log('Login ulang, jurnal, kalender, anggaran, konfirmasi, koreksi dan rincian pengeluaran berhasil.');
} finally {
  await b.close();
}
