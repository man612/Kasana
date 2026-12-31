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
// Wait for the spring to settle, then check the painted path against the actual touch target.
const checkPill = (id, target) =>
  p.waitForFunction(
    ([id, target]) => {
      const path = document.querySelector(`[data-testid="${id}"] svg path`);
      const tab = document.querySelector(target)?.getBoundingClientRect();
      if (!path || !tab || tab.height < 48) return false;
      const pill = path.getBoundingClientRect();
      return (
        Math.abs(pill.left + pill.width / 2 - tab.left - tab.width / 2) < 1 &&
        Math.abs(pill.top + pill.height / 2 - tab.top - tab.height / 2) < 1 &&
        Math.abs(pill.width - tab.width) < 6 &&
        Math.abs(pill.height - tab.height) < 6
      );
    },
    [id, target],
  );
const checkKind = () => checkPill('kind-pill', '[aria-label="Jenis transaksi"] [aria-checked="true"]');
const checkDock = () => checkPill('dock-pill', '[role="tab"][aria-selected="true"]');
try {
  await p.goto('http://127.0.0.1:8091', { timeout: 120000 });
  await click('Buat akun baru');
  await fill('Nama', 'Yasmin');
  const email = crypto.randomUUID() + '@example.test',
    password = crypto.randomUUID();
  await fill('Email', email);
  await fill('Kata sandi', password);
  await p.getByTestId('oyen-asleep').waitFor();
  await click('Daftar');
  await p.getByTestId('oyen-curious').waitFor();
  await click('Tambah rekening');
  await fill('Nama rekening', 'Dompet');
  await fill('Saldo awal (Rp)', '500000');
  await click('Simpan rekening');
  await p.getByText('Rp500.000', { exact: true }).first().waitFor();
  await checkDock();
  await p.getByLabel('Tambah transaksi', { exact: true }).click();
  await checkKind();
  await fill('Nominal (Rp)', '12500');
  const entryFold = p.getByTestId('entry-fold');
  await entryFold.getByTestId('oyen-focused').waitFor();
  assert.equal(await p.getByTestId('balance-fold').getByTestId('pocket-paws').count(), 0);
  assert.equal(await entryFold.getByTestId('pocket-paws').count(), 1);
  const field = await entryFold.getByLabel('Nominal (Rp)').boundingBox();
  assert.ok(field.height >= 48);
  assert.ok(field.x + field.width <= (await entryFold.getByTestId('oyen-focused').boundingBox()).x);
  await p.getByTestId('entry-light').waitFor();
  assert.equal(await p.getByRole('radio', { name: 'Keluar', exact: true }).getAttribute('aria-checked'), 'true');
  await p.getByLabel('Pembayaran, Tunai', { exact: true }).waitFor();
  await fill('Catatan', 'Makan siang');
  await click('Periksa transaksi');
  await entryFold.getByTestId('oyen-checking').waitFor();
  await p.getByText('DRAF', { exact: true }).waitFor();
  await p.waitForFunction(() => {
    const key = document.querySelector('[aria-label="Simpan transaksi"]');
    return key && Math.abs(key.getBoundingClientRect().bottom - (window.innerHeight - 20)) < 2;
  });
  await p.getByText(/^\d{1,2} \S+ \d{4} · \d{2}\.\d{2} WIB$/).waitFor();
  await p.getByText('Saldo sesudahnya', { exact: true }).waitFor();
  await p.getByText('Rp487.500', { exact: true }).first().waitFor();
  await click('Ubah isian');
  assert.equal(await p.getByLabel('Nominal (Rp)', { exact: true }).inputValue(), '12.500');
  await click('Periksa transaksi');
  await click('Simpan transaksi');
  await p.getByText('Rp487.500', { exact: true }).first().waitFor();
  await p.getByRole('button', { name: 'Rencana', exact: true }).click();
  await p.getByLabel('Bulan sesudahnya', { exact: true }).click();
  await click('15');
  await click('Jadwalkan');
  await checkKind();
  const day = await p.getByLabel('Tanggal (YYYY-MM-DD) · 12.00 WIB', { exact: true }).inputValue();
  assert.equal(day.slice(-2), '15');
  await fill('Nominal (Rp)', '10000');
  await fill('Catatan', 'Jadwal uji');
  await click('Periksa transaksi');
  await click('Simpan transaksi');
  await p.getByText('Jadwal uji', { exact: true }).waitFor();
  await p.getByText('Rp477.500', { exact: true }).waitFor();
  const savedDay = p.getByTestId('day-' + day);
  assert.match(await savedDay.getAttribute('aria-label'), /, ada jadwal/);
  const dayBox = await savedDay.boundingBox();
  assert.ok(dayBox.width >= 48 && dayBox.height >= 48);
  await savedDay.click();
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
  await p.getByLabel('Kembali', { exact: true }).click();
  await p.getByRole('tab', { name: 'Jurnal', exact: true }).click();
  await p.getByText('Makan siang').waitFor();
  await checkDock();
  await p.reload();
  await p.getByText('Rp487.500', { exact: true }).first().waitFor();
  const total = p.getByText('Rp487.500', { exact: true }).first();
  const eye = (label) => p.getByLabel(label, { exact: true });
  await p.getByTestId('widget-spending-categories').getByText('100%', { exact: true }).waitFor();
  await p.getByTestId('recent-list').getByText('Makan siang', { exact: true }).waitFor();
  // One accessible plot, with a separate set of 48 dp month buttons in detail.
  const bars = p.getByTestId('trend-bars');
  await bars.waitFor();
  const checkCharts = async () => {
    const fold = p.getByTestId('balance-fold');
    const balance = await fold.getByText('Rp487.500', { exact: true }).boundingBox();
    const mascot = await fold.getByLabel('Elus Oyen', { exact: true }).boundingBox();
    const handle = await eye('Buka dompet').boundingBox();
    const card = await eye('Angkat kartu Dompet').boundingBox();
    assert.ok(balance.y + balance.height <= card.y);
    assert.ok(handle.x + handle.width <= card.x + 1);
    assert.ok(handle.y >= mascot.y + mascot.height - 1);
    assert.ok(mascot.y + mascot.height <= card.y + 1);
    for (const box of [handle, mascot, card]) assert.ok(box.width >= 48 && box.height >= 48);

    for (const id of ['net-flow', 'spending-categories']) {
      const box = await p.getByTestId('widget-' + id).boundingBox();
      assert.ok(Math.abs(box.width - box.height) < 1, id + ' should be square');
      assert.ok(Math.abs(box.width - (p.viewportSize().width === 320 ? 144 : 172.5)) < 1);
    }
    for (const target of [
      bars,
      eye('Bulan sebelumnya'),
      eye('Bulan sesudahnya'),
      eye('Porsi kategori'),
      eye('Sembunyikan saldo'),
    ]) {
      const box = await target.boundingBox();
      assert.ok(box.height >= 48 && box.width >= 48);
    }
  };
  await checkCharts();
  await p.setViewportSize({ width: 320, height: 640 });
  await p.waitForFunction(
    () => document.querySelector('[data-testid="widget-net-flow"]')?.getBoundingClientRect().width === 144,
  );
  await checkCharts();
  // A short pull springs back. A complete pull takes the seam and both paws
  // with it and opens the same report as the alternative button.
  const grip = p.getByTestId('pocket-grip');
  const paws = p.getByTestId('pocket-paws');
  const zone = await p.getByTestId('money-zone').first().boundingBox();
  const gripStart = await grip.boundingBox();
  const rest = await paws.boundingBox();
  const pull = async (distance) => {
    await p.mouse.move(gripStart.x + 40, gripStart.y + 40);
    await p.mouse.down();
    await p.mouse.move(gripStart.x + 40, gripStart.y + 40 - distance, { steps: 14 });
  };
  await pull(22);
  await p.mouse.up();
  await p.waitForFunction(
    (y) => Math.abs(document.querySelector('[data-testid="pocket-paws"]').getBoundingClientRect().y - y) < 0.5,
    rest.y,
  );
  assert.equal(await eye('Tutup').count(), 0);
  await pull(52);
  await p.waitForFunction(
    (y) => Math.abs(document.querySelector('[data-testid="pocket-paws"]').getBoundingClientRect().y - y) < 0.5,
    rest.y - 17,
  );
  assert.ok((await p.getByTestId('pocket-head').boundingBox()).x >= zone.x + zone.width);
  assert.ok(Math.abs((await grip.boundingBox()).y - gripStart.y + 17) < 0.5);
  await p.mouse.up();
  await p.getByTestId('category-report').waitFor();
  await eye('Tutup').first().click();
  await eye('Buka analisis').click();
  await p.getByTestId('category-report').waitFor();
  await eye('Tutup').first().click();
  const frame = await bars.boundingBox();
  await p.touchscreen.tap(frame.x + 5, frame.y + 24);
  await p.waitForFunction(
    () => document.querySelector('[data-testid="trend-bars"]')?.getAttribute('aria-valuenow') === '1',
  );
  await p.mouse.move(frame.x + 6, frame.y + 24);
  await p.mouse.down();
  await p.mouse.move(frame.x + frame.width - 4, frame.y + 24, { steps: 12 });
  await p.mouse.up();
  await p.waitForFunction(
    () => document.querySelector('[data-testid="trend-bars"]')?.getAttribute('aria-valuenow') === '6',
  );
  await p.getByRole('button', { name: /^Pilih bulan,/ }).click();
  await eye('Tahun sebelumnya').click();
  await eye('Bulan ini').click();
  await eye('Bulan sebelumnya').click();
  await eye('Bulan sesudahnya').click();
  await p.setViewportSize({ width: 393, height: 852 });
  await bars.waitFor();
  await eye('Angkat kartu Dompet').click();
  await eye('Buka rekening Dompet, Rp487.500').waitFor();
  await eye('Sembunyikan saldo').click();
  await eye('Tampilkan saldo').waitFor();
  assert.equal(await eye('Bandingkan enam bulan').count(), 0);
  assert.equal(await p.getByTestId('widget-spending-categories').getByText(/%/).count(), 0);
  assert.equal(await p.getByTestId('pocket-light').count(), 0);
  assert.equal(await eye('Buka rekening Dompet, Rp487.500').count(), 0);
  await p.getByTestId('oyen-asleep').waitFor();
  await total.waitFor({ state: 'hidden' });
  await click('Makan siang');
  await click('Tampilkan hanya di sini');
  const detail = p.getByTestId('transaction-detail');
  await detail.getByText('−Rp12.500', { exact: true }).waitFor();
  await detail.getByText('Dompet', { exact: true }).waitFor();
  await detail.getByText('Makan siang', { exact: true }).waitFor();
  await eye('Tutup').first().click();
  await click('Makan siang');
  await p.getByText('Tampilkan hanya di sini', { exact: true }).waitFor();
  assert.equal(await p.getByText(/Rp[0-9]/).count(), 0);
  await eye('Tutup').first().click();
  await eye('Tambah transaksi').click();
  await p.getByText('Tampilkan hanya di sini', { exact: true }).waitFor();
  assert.equal(await p.getByText(/Rp[0-9]/).count(), 0);
  assert.equal(await eye('Periksa transaksi').count(), 0);
  await eye('Tutup').first().click();
  await eye('Analisis pengeluaran').click();
  await p.getByText('Pengembalian dana mengurangi', { exact: false }).waitFor();
  assert.equal(await p.locator('svg[viewBox="0 0 100 100"]').count(), 0);
  assert.equal(await eye('Sorot kategori terbesar').count(), 0);
  assert.equal(await p.getByText(/Porsi terbesar/).count(), 0);
  assert.equal(await p.getByText(/Rp[0-9]/).count(), 0);
  assert.equal(await eye('Elus Oyen').count(), 1);
  await eye('Tutup').first().click();
  await p.getByRole('tab', { name: 'Jurnal', exact: true }).click();
  await click('Impor mutasi');
  await p.getByText('Tampilkan hanya di sini', { exact: true }).waitFor();
  assert.equal(await eye('Mutasi rekening').count(), 0);
  await click('Tampilkan hanya di sini');
  await fill('Mutasi rekening', 'TF00;2025-05-01 01:15;10000;Uji privasi');
  await click('Periksa mutasi');
  await p.getByText('Setelah impor Rp497.500', { exact: true }).waitFor();
  await eye('Tutup').first().click();
  await click('Impor mutasi');
  await p.getByText('Tampilkan hanya di sini', { exact: true }).waitFor();
  assert.equal(await eye('Mutasi rekening').count(), 0);
  assert.equal(await p.getByText(/Rp[0-9]/).count(), 0);
  await eye('Tutup').first().click();
  await p.getByRole('tab', { name: 'Dasbor', exact: true }).click();
  await p.getByLabel('Pengaturan', { exact: true }).click();
  assert.equal(await eye('Elus Oyen').count(), 1);
  const texture = p.getByRole('radiogroup', { name: 'Tekstur', exact: true });
  const fabric = (name) => texture.getByRole('radio', { name: 'Tekstur, ' + name, exact: true });
  assert.equal(await fabric('Rajut').getAttribute('aria-checked'), 'false');
  await fabric('Rajut').click();
  assert.equal(await fabric('Beludru').getAttribute('aria-checked'), 'false');
  assert.equal(await texture.getByRole('radio', { checked: true }).count(), 1);
  await click('Mata');
  assert.equal(await p.getByRole('tab', { name: 'Mata', selected: true }).count(), 1);
  await eye('Mata kiri, Giok').click();
  await eye('Mata kanan, Langit').click();
  await click('Aksesori');
  await eye('Jepit telinga, Pita ceri').click();
  await eye('Posisi jepit, Kanan').click();
  await eye('Telinga kiri, Mint').click();
  await eye('Telinga kanan, Ungu').click();
  await click('Wajah');
  await eye('Hidung, Plum').click();
  await eye('Pipi, Hati').click();
  await eye('Mulut, Melet').click();
  await click('Ekor');
  await eye('Hiasan ekor, Bintang').click();
  await eye('Panjang ekor, Panjang').click();
  const favorite = p.getByRole('checkbox', { name: 'Gaya favorit' });
  assert.equal(await favorite.isChecked(), false);
  await favorite.click();
  assert.equal(await favorite.isChecked(), true);
  await eye('Gaya berikutnya').click();
  assert.equal(await favorite.isChecked(), false);
  await p.getByText('MELATI', { exact: true }).waitFor();
  assert.equal(await eye('Hiasan ekor, Lepas').getAttribute('aria-checked'), 'true');
  await eye('Batalkan perubahan gaya').click();
  assert.equal(await eye('Hiasan ekor, Bintang').getAttribute('aria-checked'), 'true');
  await eye('Sembunyikan Oyen').click();
  assert.equal(await eye('Elus Oyen').count(), 0);
  await click('Tampilkan Oyen');
  await eye('Tutup').first().click();
  await eye('Pengaturan').click();
  assert.equal(await eye('Tekstur, Rajut').getAttribute('aria-checked'), 'true');
  await click('Mata');
  assert.equal(await eye('Mata kiri, Giok').getAttribute('aria-checked'), 'true');
  assert.equal(await eye('Mata kanan, Langit').getAttribute('aria-checked'), 'true');
  await click('Aksesori');
  assert.equal(await eye('Telinga kiri, Mint').getAttribute('aria-checked'), 'true');
  assert.equal(await eye('Telinga kanan, Ungu').getAttribute('aria-checked'), 'true');
  assert.equal(await eye('Posisi jepit, Kanan').getAttribute('aria-checked'), 'true');
  await eye('Jepit telinga, Lepas').click();
  assert.equal(await eye('Posisi jepit, Kanan').count(), 0);
  await click('Wajah');
  for (const part of ['Hidung, Plum', 'Pipi, Hati', 'Mulut, Melet']) {
    assert.equal(await eye(part).getAttribute('aria-checked'), 'true');
  }
  await click('Ekor');
  assert.equal(await eye('Hiasan ekor, Bintang').getAttribute('aria-checked'), 'true');
  await eye('Kembalikan gaya awal').click();
  assert.equal(await eye('Hiasan ekor, Lepas').getAttribute('aria-checked'), 'true');
  await click('Bulu');
  assert.equal(await fabric('Beludru').getAttribute('aria-checked'), 'true');
  assert.equal(await fabric('Rajut').getAttribute('aria-checked'), 'false');
  await p.getByRole('button', { name: /^Pakai favorit 1,/ }).click();
  assert.equal(await fabric('Rajut').isChecked(), true);
  assert.equal(await favorite.isChecked(), true);
  assert.equal(await eye('Elus Oyen').count(), 1);
  await favorite.click();
  assert.equal(await p.getByRole('button', { name: /^Pakai favorit/ }).count(), 0);
  await eye('Batalkan perubahan gaya').click();
  assert.equal(await fabric('Beludru').isChecked(), true);
  await p.getByRole('button', { name: 'Keluar', exact: true }).click();
  await fill('Email', email);
  await fill('Kata sandi', password);
  await click('Masuk');
  await eye('Tampilkan saldo').waitFor();
  assert.equal(await total.count(), 0);
  await eye('Tampilkan saldo').click();
  await p.getByText('Rp487.500', { exact: true }).first().waitFor();
  await p.getByRole('button', { name: 'Rencana', exact: true }).click();
  await click('Jadwal uji');
  await click('Catat sekarang');
  await p.getByText('Belum ada rencana.', { exact: false }).waitFor();
  await p.getByLabel('Kembali', { exact: true }).click();
  await p.getByRole('tab', { name: 'Jurnal', exact: true }).click();
  await click('Jadwal uji');
  await click('Ubah transaksi');
  await fill('Nominal (Rp)', '8000');
  await fill('Catatan', 'Jadwal lunas');
  await click('Simpan perubahan');
  await p.getByText('Jadwal lunas', { exact: true }).waitFor();
  await p.reload();
  await p.getByText('Rp479.500', { exact: true }).first().waitFor();
  await eye('Angkat kartu Dompet').waitFor();
  await p.getByTestId('pocket-light').waitFor();
  await eye('Pengaturan').click();
  const white = eye('Aksen Putih'),
    blue = eye('Aksen Biru');
  assert.equal(await eye('Aksen Warna').getAttribute('aria-checked'), 'true');
  await blue.click();
  await p.getByRole('radio', { name: 'Aksen Biru', checked: true }).waitFor();
  assert.equal(await white.getAttribute('aria-checked'), 'false');
  const lighting = eye('Efek cahaya');
  assert.equal(await lighting.isChecked(), true);
  await lighting.click();
  await p.getByTestId('pocket-light').waitFor({ state: 'detached' });
  await p.getByTestId('window-light').waitFor({ state: 'detached' });
  await eye('Tutup').first().click();
  await eye('Tambah transaksi').click();
  await eye('Nominal (Rp)').waitFor();
  assert.equal(await p.getByTestId('entry-light').count(), 0);
  await eye('Tutup').first().click();
  await eye('Pengaturan').click();
  assert.equal(await lighting.isChecked(), false);
  assert.equal(await blue.getAttribute('aria-checked'), 'true');
  await white.click();
  await p.getByRole('radio', { name: 'Aksen Putih', checked: true }).waitFor();
  await lighting.click();
  await p.getByTestId('pocket-light').waitFor();
  await eye('Tutup').first().click();
  const widget = (id) => p.getByTestId('widget-' + id);
  const editor = async () => {
    await eye('Pengaturan').click();
    await click('Susun widget Dasbor');
    await eye('Turunkan Dompet').waitFor();
  };
  await editor();
  await eye('Lebarkan Tren enam bulan').click();
  await eye('Lebarkan Analisis pengeluaran').click();
  await click('Simpan susunan');
  await p.setViewportSize({ width: 320, height: 640 });
  await p.waitForFunction(
    () => document.querySelector('[data-testid="widget-net-flow"]')?.getBoundingClientRect().width === 296,
  );
  assert.equal((await widget('spending-categories').boundingBox()).width, 296);
  await editor();
  await eye('Turunkan Dompet').click();
  await eye('Turunkan Tren enam bulan').click();
  await eye('Ringkas Tren enam bulan').click();
  await eye('Ringkas Analisis pengeluaran').click();
  await click('Simpan susunan');
  await p.setViewportSize({ width: 320, height: 640 });
  await p.waitForFunction(
    () => document.querySelector('[data-testid="widget-net-flow"]')?.getBoundingClientRect().width === 144,
  );
  for (const id of ['net-flow', 'spending-categories']) {
    const box = await widget(id).boundingBox();
    assert.ok(Math.abs(box.width - box.height) < 1, id + ' should be square in a pair');
  }
  await p.setViewportSize({ width: 393, height: 852 });
  await editor();
  await eye('Lebarkan Tren enam bulan').click();
  await click('Tambahkan Transaksi terencana');
  await click('Simpan susunan');
  await widget('planned-overview').waitFor();
  assert.ok((await widget('cash-flow').boundingBox()).y < (await widget('balance-trend').boundingBox()).y);
  assert.ok((await widget('net-flow').boundingBox()).y > (await widget('spending-categories').boundingBox()).y);
  await editor();
  await eye('Sembunyikan Dompet').click();
  await eye('Tutup').first().click();
  await widget('balance-trend').waitFor();
  await editor();
  await eye('Sembunyikan Dompet').click();
  await click('Simpan susunan');
  await widget('balance-trend').waitFor({ state: 'detached' });
  await eye('Sembunyikan saldo').click();
  await eye('Tampilkan saldo').waitFor();
  assert.equal(await p.getByText(/Rp[0-9]/).count(), 0);
  await eye('Tampilkan saldo').click();
  await eye('Sembunyikan saldo').waitFor();
  await eye('Pengaturan').click();
  await click('Susun widget Dasbor');
  await click('Susunan awal');
  await click('Simpan susunan');
  await widget('balance-trend').waitFor();
  assert.equal(await widget('planned-overview').count(), 0);
  await eye('Bandingkan enam bulan').click();
  const months = p.getByRole('button', { name: /^Bandingkan .+ [0-9]{4}, masuk/ });
  await months.last().waitFor();
  assert.equal(await months.count(), 6);
  assert.equal(await months.last().getAttribute('aria-selected'), 'true');
  await months.first().click();
  assert.equal(await months.first().getAttribute('aria-selected'), 'true');
  assert.equal(await months.last().getAttribute('aria-selected'), 'false');
  await months.last().click();
  await eye('Keluar Rp20.500').getByText('Rp20.500', { exact: true }).waitFor();
  await eye('Kembali ke ringkasan').click();
  assert.equal(await months.count(), 0);
  await p.getByRole('button', { name: /^Masuk, Rp0$/ }).click();
  await p.getByText('Keluar bersih', { exact: true }).waitFor();
  await eye('Tutup').first().click();
  await p.getByRole('button', { name: 'Keluar, Rp20.500', exact: true }).click();
  await p.getByText('Rp20.500', { exact: true }).first().waitFor();
  await p.getByText('100%', { exact: true }).first().waitFor();
  await eye('Sorot kategori terbesar').click();
  await p.getByText(/100% dari Rp20.500/).waitFor();
  await eye('Lihat semua kategori').click();
  await p.getByText(/Porsi terbesar/).waitFor();
  await p.getByRole('button', { name: /^Sorot .+Rp20.500, 100%$/ }).click();
  await eye('Lihat semua kategori').waitFor();
  await click('Arus kas');
  await p.getByText('Keluar bersih', { exact: true }).waitFor();
  await p.getByText('−Rp20.500', { exact: true }).first().waitFor();
  await p.getByLabel('Tutup', { exact: true }).first().click();
  await p.getByRole('tab', { name: 'Jurnal', exact: true }).click();
  await click('Jadwal lunas');
  await click('Keluarkan dari statistik');
  await p.getByRole('button', { name: 'Keluarkan dari statistik', exact: true }).click();
  await p.getByText('Di luar statistik', { exact: false }).first().waitFor();
  await p.reload();
  await p.getByText('Rp479.500', { exact: true }).first().waitFor();
  await eye('Analisis pengeluaran').click();
  await p.getByText('Rp12.500', { exact: true }).first().waitFor();
  await p.getByLabel('Tutup', { exact: true }).first().click();
  // First the server commits but the client misses the response. Then a
  // second payment is entered before the connection is restored.
  const path = '**/api/v1/transactions/reviewed';
  const attempts = [];
  let connection = 'offline';
  await p.route(path, async (route) => {
    const key = route.request().postDataJSON().command;
    attempts.push(key);
    if (connection === 'online' || (connection === 'partial' && key === attempts[0])) return route.continue();
    if (attempts.length === 1) {
      const accepted = await route.fetch();
      assert.equal(accepted.status(), 200);
    }
    await route.abort('connectionfailed');
  });
  const addExpense = async (value, note, category) => {
    await p.getByLabel('Tambah transaksi', { exact: true }).click();
    await fill('Nominal (Rp)', value);
    if (category) {
      await p.getByRole('button', { name: /^Kategori, / }).click();
      await p.getByRole('radio', { name: category, exact: true }).click();
    }
    await fill('Catatan', note);
    await click('Periksa transaksi');
    if (attempts.length === 0) {
      // A same-turn double tap must not append two commands to the book.
      await eye('Simpan transaksi').evaluate((button) => {
        button.click();
        button.click();
      });
      await p.getByText('1 transaksi menunggu', { exact: true }).waitFor();
    } else await click('Simpan transaksi');
    await p.getByText('Kirim ulang', { exact: true }).waitFor();
  };
  await addExpense('500', 'Percobaan pertama');
  await addExpense('1000', 'Percobaan kedua', 'Transportasi');
  await p.getByText('2 transaksi menunggu', { exact: true }).waitFor();
  await p.getByTestId('oyen-waiting').waitFor();
  await eye('Elus Oyen').click();
  assert.equal(await p.getByTestId('oyen-happy').count(), 0);
  // Recover the receipt for the first entry, then lose the link on the second.
  // The server balance and journal must reflect the acknowledged payment now.
  connection = 'partial';
  await click('Kirim ulang');
  await p.getByText('1 transaksi menunggu', { exact: true }).waitFor();
  await p.getByText('Rp479.000', { exact: true }).first().waitFor({ timeout: 8000 });
  await p.getByText('Percobaan pertama', { exact: true }).waitFor();
  assert.equal(await p.getByText('Percobaan kedua', { exact: true }).count(), 0);
  connection = 'online';
  await click('Kirim ulang');
  await p.getByText('Rp478.000', { exact: true }).first().waitFor();
  await p.getByText('Kirim ulang', { exact: true }).waitFor({ state: 'hidden' });
  assert.equal(new Set(attempts).size, 2);
  assert.equal(attempts[0], attempts[1]);
  await eye('Analisis pengeluaran').click();
  await p.getByText('Rp14.000', { exact: true }).first().waitFor();
  // The final 7% arc is just left of noon. A centre fallback would select food instead.
  await eye('Sorot kategori terbesar').click({ position: { x: 41, y: 7 } });
  await p.getByText('Transportasi · 7% dari Rp14.000', { exact: true }).waitFor();
  await eye('Lihat semua kategori').click();
  await eye('Sorot kategori terbesar').waitFor();
  await eye('Tutup').first().click();
  await p.getByRole('tab', { name: 'Jurnal', exact: true }).click();
  await p.getByText('Percobaan kedua', { exact: true }).waitFor();
  assert.equal(await p.getByText('Percobaan pertama', { exact: true }).count(), 1);
  await p.getByRole('tab', { name: 'Akun', exact: true }).click();
  await click('Dompet');
  await click('Riwayat saldo');
  await p.getByText('Saldo awal Rp500.000', { exact: true }).waitFor();
  await p.getByText('−Rp22.000', { exact: true }).first().waitFor();
  await p.getByLabel('Tutup', { exact: true }).first().click();
  await p.getByRole('button', { name: 'Rencana', exact: true }).click();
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
  await p.getByRole('tab', { name: 'Akun', exact: true }).click();
  await p.getByText('Rp463.000', { exact: true }).first().waitFor();
  // Purchase and value the vehicle on the same civil day. At 23:00 WIB it is
  // already tomorrow in WITA, so switching after purchase adds a day of depreciation.
  await p.getByLabel('Pengaturan', { exact: true }).click();
  await click('WITA');
  await p.getByText('Indonesia · Rupiah (IDR) · WITA', { exact: true }).waitFor();
  await p.reload();
  await p.getByLabel('Pengaturan', { exact: true }).click();
  await p.getByText('Indonesia · Rupiah (IDR) · WITA', { exact: true }).waitFor();
  await p.getByLabel('Tutup', { exact: true }).first().click();
  await p.getByRole('button', { name: 'Rencana', exact: true }).click();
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
  await p.getByRole('button', { name: 'Rencana', exact: true }).click();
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
  await p.getByLabel('Kembali', { exact: true }).click();
  await p.getByRole('tab', { name: 'Jurnal', exact: true }).click();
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
  await p.getByRole('tab', { name: 'Akun', exact: true }).click();
  await p.getByText('Rp462.500', { exact: true }).first().waitFor();
  await p.getByRole('tab', { name: 'Jurnal', exact: true }).click();
  await p.getByText('Jeda transaksi', { exact: true }).waitFor();
  await p.getByRole('button', { name: 'Rencana', exact: true }).click();
  await click('Tagihan');
  await click('Tambah tagihan');
  await fill('Nama', 'Internet rumah');
  await fill('Nominal tagihan (Rp)', '32000');
  const firstDue = await p.getByLabel('Jatuh tempo pertama (YYYY-MM-DD)', { exact: true }).inputValue();
  await click('Simpan');
  const firstMarker = p.getByTestId('day-' + firstDue).and(p.getByLabel(/, ada tagihan$/));
  await firstMarker.click();
  await p.getByText('Rp430.500', { exact: true }).first().waitFor();
  await p.getByLabel('Tinjau tagihan Internet rumah', { exact: true }).click();
  await p.getByText('Sisa saldo Rp430.500', { exact: true }).waitFor();
  await click('Catat pembayaran');
  await p.getByText(/1 kali dibayar/).waitFor();
  await firstMarker.waitFor({ state: 'hidden' });
  await p.getByText('Rp398.500', { exact: true }).first().waitFor();
  const due = p.getByText(/^Jatuh tempo \d/).first();
  const beforeSkip = await due.textContent();
  await click('Tinjau tagihan');
  await click('Lewati periode');
  await click('Ya, lewati periode');
  await p.getByText(beforeSkip, { exact: true }).first().waitFor({ state: 'hidden' });
  await due.waitFor();
  assert.notEqual(await due.textContent(), beforeSkip);
  await p.reload();
  await p.getByRole('tab', { name: 'Akun', exact: true }).click();
  await p.getByText('Rp430.500', { exact: true }).first().waitFor();
  await p.getByRole('tab', { name: 'Jurnal', exact: true }).click();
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
  await p.getByRole('tab', { name: 'Akun', exact: true }).click();
  await p.getByText('Rp440.500', { exact: true }).first().waitFor();
  await p.getByRole('tab', { name: 'Dasbor', exact: true }).click();
  await p.getByLabel('Pengaturan', { exact: true }).click();
  await p.getByText('Indonesia · Rupiah (IDR) · WITA', { exact: true }).waitFor();
  await p.getByLabel('Tutup', { exact: true }).first().click();
  // Releasing a swipe inside the same button must not collapse the pocket.
  const clearance = async () => {
    const wallet = await p.getByTestId('folio').boundingBox();
    const header = await p.getByTestId('book-header').boundingBox();
    const cards = await p.getByTestId('folio-card').all();
    assert.equal(cards.length, 3);
    for (const card of cards) {
      const box = await card.boundingBox();
      assert.ok(box.x >= wallet.x + 6 && box.x + box.width <= wallet.x + wallet.width - 6);
      assert.ok(box.y >= wallet.y + 7 && box.y >= header.y + header.height);
    }
  };
  await clearance();
  const pocket = p.getByRole('button', { name: /^Angkat kartu / });
  const previous = await pocket.getAttribute('aria-label');
  await pocket.click();
  const raised = p.getByRole('button', { name: /^Simpan kartu / });
  await raised.waitFor();
  const slot = await raised.boundingBox();
  const x = slot.x + slot.width * 0.8;
  const y = slot.y + 28;
  await p.mouse.move(x, y);
  await p.mouse.down();
  await p.mouse.move(x - 103, y, { steps: 15 });
  await clearance();
  await p.mouse.up();
  await eye(previous.replace('Angkat', 'Simpan')).waitFor({ state: 'detached' });
  await raised.waitFor();
  await clearance();
  await eye('Tutup dompet').click();
  await pocket.waitFor();
  await eye('Analisis pengeluaran').click();
  await click('Kekayaan bersih');
  for (const value of ['Rp440.500', 'Rp18.000', 'Rp15.000.000', '−Rp85.000', 'Rp15.373.500']) {
    await p.getByText(value, { exact: true }).first().waitFor();
  }
  await eye('Tutup').first().click();
  await p.setViewportSize({ width: 320, height: 640 });
  await p.getByRole('tab', { name: 'Akun', exact: true }).click();
  await click('Tambah');
  await fill('Nama rekening', 'Saku perjalanan keluarga');
  await fill('Saldo awal (Rp)', '25000');
  await click('Simpan rekening');
  await p.getByText('Rp25.000', { exact: true }).first().waitFor();
  // Garasi and Pinjaman also create accounts. Visit the whole deck regardless of API order.
  const front = p.getByRole('button', { name: /^Buka jurnal .+/ });
  const before = await front.getAttribute('aria-label');
  const position = p.getByText(/^\d+ \/ \d+$/);
  const [start, count] = (await position.innerText()).split(' / ').map(Number);
  const seen = new Set();
  for (let i = 0; i < count; i++) {
    const label = await front.getAttribute('aria-label');
    assert.ok(!seen.has(label));
    seen.add(label);
    await eye('Kartu berikutnya').click();
    await p.getByText(((start + i) % count) + 1 + ' / ' + count, { exact: true }).waitFor();
  }
  assert.ok(seen.has('Buka jurnal Dompet'));
  assert.ok(seen.has('Buka jurnal Saku perjalanan keluarga'));
  await eye(before).waitFor();
  await eye('Kartu berikutnya').click();
  await p.getByText((start % count) + 1 + ' / ' + count, { exact: true }).waitFor();
  const next = await front.getAttribute('aria-label');
  assert.notEqual(next, before);
  await p.getByRole('tab', { name: 'Jurnal', exact: true }).click();
  await eye('Cari di jurnal').waitFor();
  await p.getByRole('tab', { name: 'Akun', exact: true }).click();
  await eye(next).waitFor();
  // Re-entering the tab must not leave the face above a zero-height
  // gesture wrapper. Check the real hit areas before and after inspection.
  for (let pass = 0; pass < 2; pass++) {
    await eye('Periksa kartu').click();
    await eye('Buka jurnal rekening').waitFor();
    const face = await eye('Kembalikan kartu').boundingBox();
    const controls = await eye('Kartu berikutnya').boundingBox();
    assert.ok(face.y + face.height <= controls.y);
    await eye('Kembalikan kartu').click();
  }
  await eye(next).waitFor();
  await eye('Tambah transaksi').click();
  await click('Transfer');
  await checkKind();
  await fill('Nominal (Rp)', '10000');
  if (!(await eye('Dari, Dompet').count())) {
    await p.getByRole('button', { name: /^Dari, / }).click();
    await p.getByRole('radio', { name: 'Dompet', exact: true }).click();
  }
  await eye('Ke, Pilih').click();
  await p.getByRole('radio', { name: 'Saku perjalanan keluarga', exact: true }).click();
  await p.getByText('Rp430.500', { exact: true }).first().waitFor();
  await p.getByText('Rp35.000', { exact: true }).first().waitFor();
  await click('Tukar rekening');
  await eye('Dari, Saku perjalanan keluarga').waitFor();
  await eye('Ke, Dompet').waitFor();
  await click('Periksa transaksi');
  await p.getByText('Saku perjalanan keluarga · Rp15.000', { exact: true }).waitFor();
  await p.getByText('Dompet · Rp450.500', { exact: true }).waitFor();
  await click('Ubah isian');
  await eye('Dari, Saku perjalanan keluarga').waitFor();
  await eye('Tutup').first().click();
  await p.getByRole('tab', { name: 'Dasbor', exact: true }).click();
  await eye('Tambah transaksi').click();
  await p.getByRole('radio', { name: 'Masuk', exact: true }).click();
  await checkKind();
  await fill('Nominal (Rp)', '123456789012');
  await p.waitForFunction(() => {
    const field = document.querySelector('[aria-label="Nominal (Rp)"]');
    return field?.value === '123.456.789.012' && field.scrollWidth <= field.clientWidth + 1;
  });
  await fill('Catatan', 'Pendapatan toko keluarga');
  await click('Periksa transaksi');
  await click('Simpan transaksi');
  const note = p.getByText('Pendapatan toko keluarga', { exact: true }).first();
  await note.waitFor();
  const fits = async (locator) => {
    await locator.waitFor();
    assert.equal(
      await locator.evaluate(
        (el) => el.scrollWidth <= el.clientWidth && el.getBoundingClientRect().right <= window.innerWidth,
      ),
      true,
    );
  };
  await fits(note);
  await fits(p.getByText('+Rp123.456.789.012', { exact: true }).first());
  await fits(p.getByText(/^Rp123\.45[0-9]\.[0-9]{3}\.[0-9]{3}$/).first());
  await click('Lihat semua');
  await eye('Cari di jurnal').waitFor();
  await fits(note);
  await note.click();
  await fits(detail.getByText('+Rp123.456.789.012', { exact: true }));
  assert.deepEqual(failures, []);
  console.log('Login ulang, jurnal, kalender, anggaran, konfirmasi, koreksi dan rincian pengeluaran berhasil.');
} finally {
  await b.close();
}
