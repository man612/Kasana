const icons = ICONS_JSON,
  art = ART_JSON;
const vehicles = [
  {
    name: 'Motor harian',
    model: 'Honda Vario 125',
    year: 2024,
    km: 12850,
    base: 24000000,
    age: 21,
    current: 17250000,
    rate: [20, 15, 12, 10],
    kind: 'Skuter',
    source: 'Gambar referensi Honda Vario 125 dari Astra Honda Motor. Tahun dan warna unitmu bisa berbeda.',
  },
  {
    name: 'Mobil keluarga',
    model: 'Hyundai Stargazer',
    year: 2023,
    km: 41602,
    base: 275000000,
    age: 36,
    current: 198000000,
    rate: [18, 14, 11, 10],
    kind: 'MPV',
    source: 'Gambar referensi Stargazer dari Hyundai Indonesia.',
  },
  {
    name: 'Motor kampus',
    model: 'Yamaha Fazzio',
    year: 2025,
    km: 3820,
    base: 23000000,
    age: 14,
    current: 18750000,
    rate: [20, 15, 12, 10],
    kind: 'Skuter',
    source: 'Tampilan 360° dari Yamaha Indonesia. Geser motor ke kiri atau kanan untuk memutarnya.',
  },
  {
    name: 'Sepeda lipat',
    model: 'Polygon Urbano 5',
    year: 2022,
    base: 5200000,
    age: 24,
    current: 3950000,
    kind: 'Sepeda',
    source: 'Gambar referensi Urbano 5 dari Polygon Bikes Indonesia.',
  },
];
vehicles.forEach((v) => (v.logs = [v.current]));
const $ = (q) => document.querySelector(q),
  app = $('#app'),
  modal = $('#modal'),
  ic = (x) => icons[x],
  reduce = matchMedia('(prefers-reduced-motion:reduce)');
const day = (m) => new Date(Date.UTC(2026, 11 + m, 15)),
  dt = (m, full = false) =>
    day(m).toLocaleDateString('id-ID', {
      timeZone: 'UTC',
      day: full ? 'numeric' : undefined,
      month: 'short',
      year: 'numeric',
    });
let index = 0,
  v = vehicles[0],
  hidden = false,
  fleet = true,
  month = 0,
  frame = 30,
  amount = '',
  replace = true,
  toastTimer,
  spinTimer,
  origin;
const fmt = (n) => Math.round(n).toLocaleString('id-ID'),
  cash = (n) => (hidden ? 'Rp••••••' : (n < 0 ? '−' : '') + 'Rp' + fmt(Math.abs(n))),
  signed = (n) => (n > 0 && !hidden ? '+' : '') + cash(n),
  percent = (n) => n.toLocaleString('id-ID', { maximumFractionDigits: 1, minimumFractionDigits: 1 }) + '%',
  big = (n) =>
    '<div class="value" style="font-size:' +
    (!hidden && n >= 1e11 ? '8.05' : !hidden && n >= 1e9 ? '9.05' : '10.9') +
    'cqw"><span>Rp</span>' +
    (hidden ? '••••••' : fmt(n)) +
    '</div>';
function delta(n, base, txt) {
  const diff = n - base;
  return hidden
    ? '<div class="delta">Nilai disembunyikan</div>'
    : '<div class="delta"><span class="chip">' +
        (diff ? ic(diff > 0 ? 'arrow-up-right' : 'arrow-down-right') : '') +
        (base ? percent((Math.abs(diff) / base) * 100) : '—') +
        '</span>' +
        cash(Math.abs(diff)) +
        ' ' +
        txt +
        '</div>';
}
function valueAt(m) {
  if (!m) return v.current;
  if (!v.rate) return m <= -v.age ? v.base : v.current;
  let start = m > 0 ? 0 : -v.age,
    principal = m > 0 ? v.current : v.base,
    n = principal;
  for (let t = start, j = 0; t < m; t += 12, j++)
    n *= 1 - ((v.rate[j] / 100) * (day(Math.min(t + 12, m)) - day(t))) / (day(t + 12) - day(t));
  return Math.round(Math.max(principal * 0.1, n));
}
const ring = (t) => 'style="--angle:' + (hidden ? 0 : Math.min(196, (t.current / t.base) * 196)) + 'deg"';
function picture(j, mini = false) {
  let t = vehicles[j],
    src = t.photo || (j == 2 ? art[j]?.[mini ? 30 : frame] : art[j]);
  if (!src)
    return mini
      ? '<div class="mini" ' + ring(t) + '></div>'
      : '<div class="dial" ' +
          ring(t) +
          '><div><strong class="num">' +
          (hidden ? '••' : percent((t.current / t.base) * 100).replace('%', '')) +
          '<span>%</span></strong><small>dari harga beli</small></div></div>';
  const img =
    '<img draggable="false" alt="' +
    (t.photo ? 'Foto pribadi' : 'Referensi ' + t.model) +
    '" class="' +
    (t.photo ? 'mine' : '') +
    '" src="' +
    src +
    '">';
  return mini
    ? img
    : '<div class="art ' + (t.photo ? 'photo' : ['scoot', 'car', 'spin', 'fold'][j]) + '">' + img + '</div>';
}
const btn = (a, i, txt, cls = 'round') =>
  '<button class="' + cls + '" data-a="' + a + '" aria-label="' + txt + '">' + ic(i) + '</button>';
const nav = (isList = false) =>
  '<nav>' +
  btn(isList ? 'back' : 'colors', isList ? 'arrow-left' : 'palette', isList ? 'Kembali' : 'Warna tampilan') +
  (isList ? '<h1>Garasi</h1>' : '') +
  btn('hide', hidden ? 'eye-off' : 'eye', hidden ? 'Tampilkan nilai' : 'Sembunyikan nilai') +
  '</nav>';
const pair = (a, b) => '<div class="pair"><div>' + a + '</div><b class="num">' + b + '</b></div>';
const line = (a, i, txt) =>
  '<button class="line" data-a="' +
  a +
  '"><span class="icon">' +
  ic(i) +
  '</span>' +
  txt +
  ic('chevron-right') +
  '</button>';
let basis = false;
const symbol = (t) => t.glyph || { Skuter: 'motorbike', MPV: 'car-front', Sepeda: 'bike' }[t.kind] || 'bike';
const plain = (s) =>
  String(s).replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;');
let arrangement = 0,
  scenes = [];
function planScenes() {
  const groups = [],
    last = {};
  vehicles.forEach((t, j) => {
    const type = symbol(t);
    if (t.photo || !art[j] || !['motorbike', 'bike'].includes(type)) {
      groups.push([j]);
      return;
    }
    if (last[type]) {
      last[type].push(j);
      delete last[type];
    } else {
      last[type] = [j];
      groups.push(last[type]);
    }
  });
  return groups;
}
function sceneArt(n) {
  const group = scenes[n],
    pair = group.length > 1;
  return (
    '<div class="turntable ' +
    (pair ? 'duo' : 'solo') +
    '">' +
    group
      .map((j, i) => {
        const t = vehicles[j],
          custom = t.photo || !art[j];
        let media = t.photo
          ? picture(j, true)
          : !art[j]
            ? ic(symbol(t))
            : j === 2
              ? '<img alt="" draggable="false" src="' + art[2][pair ? 32 : 30] + '">'
              : picture(j, true);
        return (
          '<button class="exhibit product' +
          j +
          (custom ? ' personal' : '') +
          (t.photo ? ' supplied' : '') +
          '" data-a="pick' +
          j +
          '" aria-label="Buka ' +
          t.name +
          '">' +
          media +
          (custom && !t.photo ? '<strong>' + t.model + '</strong><span>' + t.kind + ' · ' + t.year + '</span>' : '') +
          '</button>'
        );
      })
      .join('') +
    '</div>'
  );
}
function sceneButtons() {
  const ids =
    scenes.length <= 6
      ? scenes.map((_, i) => i)
      : Array.from({ length: 5 }, (_, n) => Math.max(0, Math.min(scenes.length - 5, arrangement - 2)) + n);
  return scenes.length < 2
    ? ''
    : '<div class="scenes">' +
        ids
          .map(
            (i) =>
              '<button aria-label="Tampilkan ' +
              scenes[i].map((j) => vehicles[j].name).join(' dan ') +
              '" data-a="scene' +
              i +
              '" aria-pressed="' +
              (i === arrangement) +
              '"><i></i></button>',
          )
          .join('') +
        '</div>';
}
function studioView() {
  return (
    '<section class="room" aria-label="Koleksi kendaraan">' + sceneArt(arrangement) + sceneButtons() + '</section>'
  );
}
function inventory() {
  const total = vehicles.reduce((s, t) => s + t.current, 0),
    purchase = vehicles.reduce((s, t) => s + t.base, 0);
  scenes = planScenes();
  arrangement = Math.min(arrangement, scenes.length - 1);
  app.innerHTML =
    '<div class="inventory showroom"><header class="floor">' +
    nav(true) +
    '<div class="banked"><div class="label">Total nilai kendaraan</div>' +
    big(total) +
    delta(total, purchase, 'sejak beli') +
    '</div>' +
    studioView() +
    '</header>' +
    '<section class="collection"><div class="ledgerbar"><h2>' +
    vehicles.length +
    ' kendaraan</h2><div class="mode"><i aria-hidden="true"></i><button data-a="basis0">Nilai kini</button><button data-a="basis1">Sejak beli</button></div></div>' +
    '<div class="lineitems">' +
    vehicles
      .map(
        (t, j) =>
          '<button class="vehicleRow" data-a="pick' +
          j +
          '" ' +
          (index === j ? 'aria-current="true"' : '') +
          '><span class="thumb">' +
          (!art[j] && !t.photo ? ic(symbol(t)) : picture(j, true)) +
          '</span><span class="rowname"><strong>' +
          t.name +
          '</strong><small>' +
          t.model +
          ' · ' +
          t.year +
          '</small></span><span class="rvalue"></span></button>',
      )
      .join('') +
    '</div>' +
    '<div class="fleetfoot"><button class="primary" data-a="new">' +
    ic('plus') +
    'Tambah kendaraan</button>' +
    btn('about', 'info', 'Tentang prototipe') +
    '</div></section></div>';
  changeBasis(basis, false);
  positionStudio();
  wireSearch();
  if (total >= 1e10) $('.banked .value').classList.add('huge');
}
function wireSearch() {
  if (vehicles.length < 6) return;
  $('.lineitems').insertAdjacentHTML(
    'beforebegin',
    '<label class="lookup">' +
      ic('search') +
      '<input type="search" placeholder="Cari nama, model, atau tahun" aria-label="Cari kendaraan"></label>',
  );
  $('.lineitems').insertAdjacentHTML(
    'beforeend',
    '<p class="empty" hidden role="status">Kendaraan tidak ditemukan.</p>',
  );
  const input = $('.lookup input');
  input.oninput = () => {
    const q = input.value.trim().toLocaleLowerCase('id'),
      hits = [];
    document.querySelectorAll('.vehicleRow').forEach((row, j) => {
      row.hidden =
        !row.querySelector('.rowname').textContent.toLocaleLowerCase('id').includes(q) &&
        !vehicles[j].kind.toLowerCase().includes(q);
      if (!row.hidden) hits.push(j);
    });
    $('.empty').hidden = !!hits.length;
    $('.ledgerbar h2').textContent = hits.length + ' kendaraan';
    if (hits.length) rearrange(scenes.findIndex((group) => group.includes(hits[0])));
  };
}

function changeBasis(change, anim = true) {
  const prev = $('.mode i')?.getBoundingClientRect();
  basis = change;
  document.querySelectorAll('.mode button').forEach((e, i) => e.setAttribute('aria-pressed', Number(change) === i));
  const current = $('.mode [aria-pressed=true]');
  if (current) {
    const r = current.getBoundingClientRect();
    const slider = $('.mode i');
    slider.style.width = r.width + 'px';
    slider.style.left = current.offsetLeft + 'px';
    if (prev && anim && prev.x !== r.x)
      move(
        slider,
        [
          { transform: 'translateX(' + (prev.x - r.x) + 'px) scaleX(' + prev.width / r.width + ')' },
          { transform: 'none' },
        ],
        420,
      );
  }
  document.querySelectorAll('.rvalue').forEach((e, i) => {
    const t = vehicles[i],
      d = t.current - t.base;
    e.innerHTML = basis
      ? signed(d) +
        (hidden
          ? ''
          : '<small>' + percent((Math.abs(d) / t.base) * 100) + (d < 0 ? ' turun' : d > 0 ? ' naik' : '') + '</small>')
      : cash(t.current);
    e.classList.toggle('long', (e.textContent.length > 14 && !basis) || (Math.abs(d) >= 1e10 && basis));
    if (anim)
      move(
        e,
        [
          { opacity: 0.05, transform: 'translateY(4px)' },
          { opacity: 1, transform: 'none' },
        ],
        145,
        Math.min(12 * i, 70),
      );
  });
}

function render() {
  oldPrice = null;
  pin = null;
  clearInterval(spinTimer);
  tone(fleet ? 0 : v.tone);
  if (fleet) {
    inventory();
    return;
  }
  let spin = index === 2 && art[index] && !v.photo;
  app.innerHTML =
    '<div class="stage is' +
    index +
    '"><div class="sky">' +
    (art[index] && !v.photo ? '<div class="halo"></div><div class="orbit"></div>' : '') +
    '</div>' +
    nav() +
    '<div class="identity"><h1><button data-a="fleet"><span class="human">' +
    v.name +
    '</span>' +
    ic('chevron-down') +
    '</button></h1><small>' +
    v.model +
    ' · ' +
    v.year +
    '</small></div>' +
    (art[index] && !v.photo ? '<div aria-hidden="true" class="backtype"><b>' + titles[index] + '</b></div>' : '') +
    picture(index) +
    (spin ? '<button data-a="spin" class="turn">' + ic('refresh-ccw') + '360°</button>' : '') +
    btn('photo', 'camera', 'Atur foto', 'upload') +
    '</div>' +
    screen();
  update();
  wire();
  wind();
  let strip = $('.lineup.more');
  if ($('.dial strong') && $('.dial strong').textContent.length > 6)
    $('.dial strong').style.fontSize = 'min(6cqw,28px)';
  if (strip) strip.scrollLeft = Math.max(0, ((index - 2) * strip.offsetWidth) / 4);
  arrive(app.style.getPropertyValue('--shift').startsWith('-') ? -1 : 1);
}
function update() {
  let n = valueAt(month);
  app.classList.toggle('moved', !!month);
  $('#when').textContent =
    month === 0
      ? 'Nilai hari ini'
      : (month > 0 ? 'Proyeksi' : month === -v.age ? 'Harga beli' : 'Estimasi') + (chart ? ' · ' + dt(month) : '');
  $('#money').innerHTML =
    big(n) + delta(n, month > 0 ? v.current : v.base, month > 0 ? 'dari hari ini' : 'dari harga beli');
  rolling(n);
  let b = $('#mainact');
  b.dataset.a = month ? 'now' : hidden ? 'hide' : 'edit';
  b.innerHTML = month
    ? ic('undo-2') + 'Hari ini'
    : hidden
      ? ic('eye') + 'Tampilkan nilai'
      : ic('pencil-line') + 'Sesuaikan nilai';
  if (n >= 1e9) $('#money .value').classList.add('long');
  watch();
  if (!v.rate) return;
  const g = $('.graph'),
    W = 344,
    x = (m) => 4 + ((m + v.age) / (v.age + 24)) * (W - 8),
    bar = ((W - 8) / (v.age + 24)) * 0.62,
    y = (m) => (hidden ? 53 : 100 - (81 * valueAt(m)) / Math.max(v.base, v.current));
  g.setAttribute('aria-valuenow', month);
  g.setAttribute('aria-valuetext', dt(month) + ' ' + cash(n));
  let bars = '';
  for (let m = -v.age; m <= 24; m++) {
    let top = y(m),
      fill = m === month ? '#ecf6ff' : m === 0 ? '#accfff' : m < 0 ? 'url(#past)' : 'url(#future)';
    bars +=
      '<rect x="' +
      (x(m) - bar / 2) +
      '" y="' +
      top +
      '" width="' +
      bar +
      '" height="' +
      (101 - top) +
      '" rx="' +
      bar / 2 +
      '" fill="' +
      fill +
      '"/>';
  }
  g.innerHTML =
    '<svg preserveAspectRatio="none" viewBox="0 0 344 106" aria-hidden="true"><defs><linearGradient id="past" x2="0" y2="1"><stop stop-color="#a9d5ff"/><stop offset=".43" stop-color="#6caafa"/><stop offset="1" stop-color="#3166a7"/></linearGradient><linearGradient id="future" x2="0" y2="1"><stop stop-color="#696e78"/><stop offset="1" stop-color="#2b2e34"/></linearGradient><linearGradient id="tail" x2="0" y2="1"><stop stop-color="#91c6ff" stop-opacity=".16"/><stop offset="1" stop-color="#77b8ff" stop-opacity="0"/></linearGradient></defs><rect x="' +
    (x(month) - 16) +
    '" y="4" width="32" height="99" rx="13" fill="url(#tail)"/>' +
    bars +
    '<path d="M' +
    x(month) +
    ' 8V101" stroke="#e0efff" stroke-width="1.4"/><circle cx="' +
    x(month) +
    '" cy="8" r="8" fill="#5eaeff44"/><circle cx="' +
    x(month) +
    '" cy="8" r="4.4" stroke="#e3f3ff" stroke-width="2" fill="#5b9dee"/></svg>' +
    '<div class="axis"><span style="left:0">' +
    dt(-v.age) +
    '</span><span class="hot" style="left:' +
    (x(0) / W) * 100 +
    '%;transform:translateX(-50%)">Hari ini</span><span style="right:0">' +
    dt(24) +
    '</span></div>';
  plotCompare(x, n);
}
function select(j, direction) {
  const d = direction ?? j - index;
  index = j;
  v = vehicles[index];
  fleet = false;
  month = 0;
  frame = 30;
  app.style.setProperty('--shift', d < 0 ? '-18px' : '18px');
  render();
  scrollTo(0, 0);
}
function rotate(n) {
  frame = ((n % 36) + 36) % 36;
  let img = $('.spin img');
  if (img) img.src = art[2][frame];
}
function wire() {
  let g = $('.graph'),
    stage = $('.stage');
  if (g) {
    let scrub = (e) => {
      let box = g.getBoundingClientRect();
      let prev = month;
      month = Math.min(
        24,
        Math.max(-v.age, Math.round(((((e.clientX - box.x) * 344) / box.width - 4) / 336) * (v.age + 24)) - v.age),
      );
      if (month !== prev) update();
    };
    g.onpointerdown = (e) => {
      g.setPointerCapture(e.pointerId);
      scrub(e);
    };
    g.onpointermove = (e) => {
      if (g.hasPointerCapture(e.pointerId)) scrub(e);
    };
    g.onkeydown = (e) => {
      let n = { ArrowRight: month + 1, ArrowLeft: month - 1, Home: -v.age, End: 24, Escape: 0 }[e.key];
      if (n != null) {
        e.preventDefault();
        month = Math.max(-v.age, Math.min(24, n));
        update();
      }
    };
  }
  let start;
  stage.onpointerdown = (e) => {
    if (e.target.closest('button')) return;
    clearInterval(spinTimer);
    start = [e.clientX, frame, !!e.target.closest('.spin')];
    stage.setPointerCapture(e.pointerId);
  };
  stage.onpointermove = (e) => {
    if (start && !start[2]) pull(38 * Math.tanh((e.clientX - start[0]) / 100));
    if (start && start[2]) rotate(start[1] + Math.round((e.clientX - start[0]) / 7));
  };
  stage.onpointercancel = () => {
    start = null;
    pull(0, true);
  };
  stage.onpointerup = (e) => {
    if (!start) return;
    pull(0, true);
    let dx = e.clientX - start[0];
    if (!start[2] && Math.abs(dx) > 45) {
      const to = (index + (dx < 0 ? 1 : vehicles.length - 1)) % vehicles.length;
      select(to, dx < 0 ? 1 : -1);
    }
    start = null;
  };
}
function openBox(title, body) {
  if (!modal.firstChild) origin = document.activeElement;
  app.inert = true;
  document.body.style.overflow = 'hidden';
  modal.innerHTML =
    '<div class="cover"><div class="sheet" role="dialog" aria-modal="true" aria-label="' +
    title +
    '"><div class="top row"><h2>' +
    title +
    '</h2>' +
    btn('close', 'x', 'Tutup') +
    '</div>' +
    body +
    '</div></div>';
  $('.top button').focus({ preventScroll: true });
  polishSheet(title);
}
function closeBox() {
  let old = $('#modal .cover');
  if (old && !reduce.matches) {
    old.querySelectorAll('[id]').forEach((el) => el.removeAttribute('id'));
    old.querySelectorAll('[data-a]').forEach((el) => el.removeAttribute('data-a'));
    old.inert = true;
    old.style.pointerEvents = 'none';
    old.style.zIndex = 7;
    document.querySelector('main').append(old);
    move(old.querySelector('.sheet'), [{ transform: 'none' }, { transform: 'translateY(32px)' }], 165);
    move(old, [{ opacity: 1 }, { opacity: 0 }], 160).onfinish = () => old.remove();
  }
  modal.innerHTML = '';
  app.inert = false;
  document.body.style.overflow = '';
  if (origin?.isConnected) origin.focus({ preventScroll: true });
}
function notify(t, undo) {
  clearTimeout(toastTimer);
  move(
    $('#toast'),
    [
      { opacity: 0.1, transform: 'translate(-50%,12px)' },
      { opacity: 1, transform: 'translate(-50%,0)' },
    ],
    215,
  );
  $('#toast').innerHTML =
    '<span>' + t + '</span>' + (undo ? '<button class="change" data-a="undo">Urungkan</button>' : '');
  toastTimer = setTimeout(() => ($('#toast').innerHTML = ''), 5500);
}
function logs() {
  openBox(
    'Riwayat nilai',
    '<div class="weave"><small>' +
      v.name +
      ' · ' +
      v.model +
      '</small>' +
      big(v.current) +
      delta(v.current, v.base, 'dari harga beli') +
      '</div><div class="entries">' +
      v.logs
        .map((n, k) =>
          pair((k === 0 ? 'Penilaian awal' : 'Koreksi nilai') + '<small>' + dt(0, true) + '</small>', cash(n)),
        )
        .reverse()
        .join('') +
      pair('Pembelian<small>' + (v.buyDate || dt(-v.age, true)) + '</small>', cash(v.base)) +
      '</div>' +
      line('profile', 'info', 'Detail kendaraan') +
      line('photo', 'camera', 'Foto kendaraan'),
  );
}
function method() {
  openBox(
    v.rate ? 'Penyusutan standar' : 'Nilai manual',
    '<p>' +
      (v.rate
        ? 'Setiap kali kamu memperbarui nilai, perhitungan dimulai lagi dari tanggal dan angka yang baru. Ini perkiraan Lajur, bukan penawaran harga jual.'
        : 'Lajur menggunakan angka yang kamu catat sampai kamu mengubahnya lagi. Proyeksi otomatis tidak digunakan.') +
      '</p><div class="weave">' +
      pair('Hari ini<small>' + dt(0, true) + '</small>', cash(v.current)) +
      (v.rate
        ? [12, 24]
            .map((m, j) =>
              pair(dt(m, true) + '<small>Turun ' + v.rate[j] + '% dalam setahun</small>', cash(valueAt(m))),
            )
            .join('')
        : '') +
      '</div>' +
      line('profile', 'info', 'Detail kendaraan') +
      '<button class="primary" data-a="close">Mengerti</button>',
  );
}
function photo() {
  openBox(
    'Foto kendaraan',
    '<p>' +
      (v.photo
        ? 'Foto pilihanmu hanya digunakan dalam sesi ini.'
        : art[index]
          ? v.source
          : 'Tambahkan foto dari perangkatmu.') +
      '</p><div class="weave">' +
      pair(v.name, v.model) +
      '</div><input type="file" hidden id="file" accept="image/jpeg,image/png,image/webp"><button class="primary" data-a="choose">' +
      ic('image-plus') +
      (v.photo ? 'Ganti foto' : 'Pilih foto sendiri') +
      '</button>' +
      (v.photo ? '<button class="discreet" data-a="remove">Hapus foto pilihan</button>' : '') +
      '<small style="text-align:center;margin-top:14px">Foto tetap di perangkat selama demo.</small>',
  );
  const field = $('#file'),
    vehicle = v;
  field.onchange = async () => {
    const f = field.files[0];
    if (!f) return;
    // Closing sheets remain connected while fading, but leave the active modal.
    const current = () => modal.contains(field) && vehicle === v && field.files[0] === f;
    const u = URL.createObjectURL(f),
      img = new Image();
    img.src = u;
    try {
      await img.decode();
    } catch {
      URL.revokeObjectURL(u);
      if (current()) {
        field.value = '';
        notify('Foto tidak dapat dibaca. Pilih JPG, PNG, atau WebP.');
      }
      return;
    }
    if (!current()) return URL.revokeObjectURL(u);
    if (vehicle.photo) URL.revokeObjectURL(vehicle.photo);
    vehicle.photo = u;
    closeBox();
    render();
  };
}
const digitCount = (s) => s.replace(/\D/g, '').length;
function placeAfter(s, k) {
  if (k <= 0) return 0;
  let n = 0;
  for (let j = 0; j < s.length; j++) if (/\d/.test(s[j]) && ++n === k) return j + 1;
  return s.length;
}
function unpackIDR(s) {
  s = s
    .trim()
    .replace(/^rp\.?\s*/i, '')
    .replace(/,00$/, '');
  if (!/^(?:\d+|\d{1,3}([. ,])\d{3}(?:\1\d{3})*)$/.test(s)) return null;
  let n = s.replace(/\D/g, '').replace(/^0+(?=\d)/, '');
  return n.length > 12 ? null : n;
}
function editor() {
  amount = String(v.current);
  replace = true;
  openBox(
    'Sesuaikan nilai',
    '<div class="editContext"><span>' +
      ic(symbol(v)) +
      '</span>' +
      v.name +
      '<i></i>' +
      dt(0, true) +
      '</div>' +
      '<div class="editor live"><label class="infield" for="nominal" id="amount"><span>Rp</span><input type="text" inputmode="none" enterkeyhint="done" autocomplete="off" spellcheck="false" aria-label="Nilai baru dalam rupiah" aria-describedby="hint" id="nominal" placeholder="0"></label><small id="hint" role="status"></small></div>' +
      '<div class="quickstep"><button data-a="less" aria-label="Kurangi seratus ribu">' +
      ic('minus') +
      '100 rb</button><button data-a="restore" aria-label="Gunakan nilai sebelumnya">' +
      ic('undo-2') +
      'Awal</button><button data-a="more" aria-label="Tambah seratus ribu">' +
      ic('plus') +
      '100 rb</button></div>' +
      '<div id="review"></div><div class="pad newkeys">' +
      ['1', '2', '3', '4', '5', '6', '7', '8', '9', '000', '0', 'del']
        .map(
          (k) =>
            '<button data-key="' +
            k +
            '" aria-label="' +
            (k === 'del' ? 'Hapus digit' : k) +
            '">' +
            (k === 'del' ? ic('delete') : k) +
            '</button>',
        )
        .join('') +
      '</div><button class="primary" data-a="save">Simpan nilai</button>',
  );
  const f = $('#nominal');
  $('.sheet').classList.add('writeValue');
  tune();
  refresh();
  f.focus({ preventScroll: true });
  f.setSelectionRange(f.value.length, f.value.length);
  f.addEventListener('pointerdown', () => {
    replace = false;
    $('#amount').classList.remove('ready');
  });
  f.addEventListener('keydown', (e) => {
    if (e.key.startsWith('Arrow') || ['End', 'Home'].includes(e.key)) replace = false;
    if (e.key === 'Enter') {
      e.preventDefault();
      if (!$('[data-a=save]').disabled) save();
    }
  });
  f.addEventListener('beforeinput', (e) => {
    if (!e.cancelable) return;
    if (e.inputType === 'insertText') {
      e.preventDefault();
      if (/^\d+$/.test(e.data)) digit(e.data);
    }
    if (e.inputType === 'deleteContentBackward' || e.inputType === 'deleteContentForward') {
      e.preventDefault();
      digit(e.inputType === 'deleteContentBackward' ? 'del' : 'forward');
    }
  });
  f.addEventListener('input', () => {
    const p = digitCount(f.value.slice(0, f.selectionStart)),
      n = f.value.replace(/\D/g, '');
    if (n.length <= 12) amount = n;
    replace = false;
    refresh(p);
  });
  f.addEventListener('paste', (e) => {
    e.preventDefault();
    const a = unpackIDR(e.clipboardData.getData('text'));
    if (a == null) {
      $('#hint').textContent = 'Tempel rupiah bulat hingga 12 digit';
      return;
    }
    digit(a);
  });
  document
    .querySelectorAll('.newkeys button,.quickstep button')
    .forEach((el) => el.addEventListener('mousedown', (e) => e.preventDefault()));
}
function refresh(pos = amount.length) {
  const n = +amount,
    d = n - v.current,
    f = $('#nominal');
  f.value = amount ? fmt(n) : '';
  f.setSelectionRange(placeAfter(f.value, pos), placeAfter(f.value, pos));
  const s = $('#amount');
  s.classList.toggle('ready', replace);
  s.style.setProperty('--run', String(f.value.length || 1));
  if ($('.tuner')) updateScale();
  let size = Math.min(11.65, 132 / ((f.value.match(/\./g) || []).length * 0.36 + Math.max(1, amount.length) + 1.75));
  s.style.setProperty('--fs', size + 'cqw');
  $('#hint').textContent = !amount
    ? 'Masukkan nilai baru'
    : !n
      ? 'Nilai akan menjadi nol'
      : !d
        ? 'Nilai saat ini'
        : (d > 0 ? 'Naik ' : 'Turun ') + cash(Math.abs(d)) + ' dari ' + cash(v.current);
  $('#hint').className = amount && d ? (d > 0 ? 'positive' : 'negative') : '';
  $('#review').innerHTML =
    '<span>Kas tetap</span><i></i><span>' +
    (v.rate
      ? amount
        ? 'Proyeksi 1 tahun&nbsp;<b>' + cash(n * (1 - v.rate[0] / 100)) + '</b>'
        : 'Menunggu nilai baru'
      : 'Penilaian manual') +
    '</span>';
  $('[data-a=save]').disabled = !amount || !d;
  $('[data-a=less]').disabled = n < 100000;
  $('[data-a=more]').disabled = n > 999999899999;
  $('[data-a=restore]').disabled = replace;
}
function stepAmount(by, focus = true) {
  amount = String(by === 0 ? v.current : Math.min(999999999999, Math.max(0, +amount + by)));
  replace = by === 0;
  refresh();
  if (focus) $('#nominal').focus({ preventScroll: true });
  move($('#amount'), [{ transform: 'translateY(' + (by > 0 ? 3 : -3) + 'px)' }, { transform: 'none' }], 145);
}
function digit(k) {
  let f = $('#nominal');
  if (!f) return;
  let from = digitCount(f.value.slice(0, f.selectionStart)),
    to = digitCount(f.value.slice(0, f.selectionEnd));
  let deletion = k === 'del' || k === 'forward';
  if (replace && from === to && !deletion) {
    from = 0;
    to = amount.length;
  }
  if (deletion && from === to) {
    if (k === 'del') from = Math.max(0, from - 1);
    else to++;
  }
  let ins = deletion ? '' : k,
    next = amount.slice(0, from) + ins + amount.slice(to),
    clean = next.replace(/^0+(?=\d)/, '');
  if (clean.length > 12) {
    $('#hint').textContent = 'Maksimal 12 digit';
    return;
  }
  replace = false;
  amount = clean;
  refresh(Math.max(0, from + ins.length - (next.length - clean.length)));
  if (!document.body.classList.contains('keynav')) f.focus({ preventScroll: true });
}

let undo;
function save() {
  if (!amount || +amount === v.current) return;
  undo = [v, v.current];
  v.current = +amount;
  v.logs.push(+amount);
  closeBox();
  month = 0;
  render();
  notify('Nilai diperbarui. Kas tetap.', true);
}
document.addEventListener('click', (e) => {
  if (e.target.classList.contains('cover')) return closeBox();
  let el = e.target.closest('button');
  if (!el) return;
  if (el.dataset.key) return digit(el.dataset.key);
  let a = el.dataset.a;
  if (!a) return;
  if (a === 'hide') document.querySelectorAll('main > .cover').forEach((e) => e.remove());
  if (a !== 'undo') $('#toast').innerHTML = '';
  if (a.startsWith('scene')) return rearrange(+a.slice(5));
  if (a.startsWith('tone')) return pickTone(+a[4]);
  if (a.startsWith('pick')) {
    const from = fleet ? el.querySelector('img')?.getBoundingClientRect() : null;
    select(+a.slice(4));
    if (from && !v.photo) {
      $('.stage .art')
        ?.getAnimations()
        .forEach((a) => a.cancel());
      transferVehicle(from, $('.stage .art img'));
    }
    return;
  }
  switch (a) {
    case 'basis0':
      changeBasis(false);
      break;
    case 'basis1':
      changeBasis(true);
      break;
    case 'restore':
      stepAmount(0);
      break;
    case 'more':
      stepAmount(100000);
      break;
    case 'less':
      stepAmount(-100000);
      break;
    case 'new':
      addVehicle();
      break;
    case 'fleet': {
      const from = $('.stage .art img')?.getBoundingClientRect();
      arrangement = planScenes().findIndex((group) => group.includes(index));
      fleet = true;
      render();
      scrollTo(0, 0);
      if (!v.photo) transferVehicle(from, $('.product' + index + ' img'));
      break;
    }
    case 'back':
      fleet = false;
      render();
      scrollTo(0, 0);
      break;
    case 'hide':
      hidden = !hidden;
      render();
      break;
    case 'spin': {
      clearInterval(spinTimer);
      if (reduce.matches) {
        rotate(frame + 3);
        break;
      }
      let n = 0;
      spinTimer = setInterval(() => {
        rotate(frame + 1);
        if (++n === 36) clearInterval(spinTimer);
      }, 48);
      break;
    }
    case 'compare':
      compare();
      break;
    case 'now':
      pin = null;
      month = 0;
      update();
      move($('#money'), [{ opacity: 0.3 }, { opacity: 1 }], 175);
      break;
    case 'minus':
      jumpMonth(month - 1);
      break;
    case 'plus':
      jumpMonth(month + 1);
      break;
    case 'switch':
      swapChart();
      break;
    case 'logs':
      logs();
      break;
    case 'profile':
      openBox(
        'Detail kendaraan',
        '<div class="weave">' +
          pair('Nama', v.name) +
          pair('Model', v.model) +
          pair('Jenis', v.kind) +
          pair('Tahun', v.year) +
          (v.km ? pair('Odometer', fmt(v.km) + ' km') : '') +
          pair('Tanggal beli', v.buyDate || dt(-v.age, true)) +
          pair('Harga beli', cash(v.base)) +
          '</div>' +
          line('photo', 'camera', 'Foto kendaraan') +
          line('about', 'info', 'Tentang prototipe'),
      );
      break;
    case 'about':
      openBox(
        'Tentang prototipe',
        '<p>Studi desain Lajur untuk 15 Desember 2026. Motor harian mengikuti data contoh Lajur. Tiga kendaraan lain adalah simulasi. Semua perubahan hilang saat halaman dimuat ulang.</p><p>Geser panggung garasi untuk melihat koleksi. Ketuk kendaraan atau pilih namanya. Putar skala bulan untuk menelusuri nilai aset. Ikon palet mengubah warna tiap kendaraan. Pada Fazzio, geser motornya untuk memutar atau ketuk 360°. Sentuh grafik untuk memilih bulan. Bandingkan menandai bulan itu sebagai acuan. Geser ke bulan lain untuk membandingkan nilainya.</p><p>Gambar referensi dari Astra Honda Motor, Hyundai Indonesia, Yamaha Indonesia, dan Polygon Bikes. Latar studio kosong dibuat dengan AI. Kendaraan ditampilkan terpisah sesuai koleksi. Warna, tahun dan varian bisa berbeda. Lisensi penggunaan produksi perlu diperiksa.</p><button class="primary" data-a="close">Tutup</button>',
      );
      break;
    case 'colors':
      showPalette();
      break;
    case 'usecolor':
      endPalette(true);
      break;
    case 'cancelcolor':
      endPalette(false);
      break;
    case 'method':
      method();
      break;
    case 'photo':
      photo();
      break;
    case 'choose':
      $('#file').click();
      break;
    case 'remove':
      URL.revokeObjectURL(v.photo);
      delete v.photo;
      closeBox();
      render();
      break;
    case 'edit':
      editor();
      break;
    case 'save':
      save();
      break;
    case 'undo':
      if (undo) {
        let [t, prev] = undo;
        t.current = prev;
        t.logs.pop();
        undo = null;
        render();
        notify('Perubahan dibatalkan.');
      }
      break;
    case 'close':
      closeBox();
      break;
  }
});
document.addEventListener('keydown', (e) => {
  if ($('.paintbox') && e.key === 'Escape') return endPalette(false);
  if (!modal.firstChild) return;
  if (e.key === 'Escape') return closeBox();
  if (e.key === 'Tab') {
    let bs = modal.querySelectorAll('button:not(:disabled),input:not([hidden]):not([type=hidden]),select');
    if (e.shiftKey && document.activeElement === bs[0]) {
      e.preventDefault();
      bs[bs.length - 1].focus();
    } else if (!e.shiftKey && document.activeElement === bs[bs.length - 1]) {
      e.preventDefault();
      bs[0].focus();
    }
  }
  if (modal.querySelector('#nominal') && !e.ctrlKey && !e.metaKey) {
    if (/^\d$/.test(e.key) || e.key === 'Backspace' || e.key === 'Delete') {
      e.preventDefault();
      digit(e.key === 'Backspace' ? 'del' : e.key === 'Delete' ? 'forward' : e.key);
    }
  }
});
const titles = ['VARIO', 'STARGAZER', 'FAZZIO', 'URBANO'],
  tones = ['Baja biru', 'Limau', 'Tembaga', 'Iris', 'Grafit'];
vehicles.forEach((t, j) => (t.tone = [0, 2, 3, 1][j]));
function tone(k) {
  document.documentElement.dataset.tone = k;
}
function stamp() {
  const b = $('.backtype b');
  if (!b) return;
  const h = b.parentElement.clientHeight;
  b.style.setProperty('--sx', (b.parentElement.clientWidth * 0.908) / b.offsetWidth);
  b.style.setProperty('--sy', h / [100, 94, 107, 98][index]);
}
function move(el, frames, dur, delay = 0) {
  if (el && !reduce.matches)
    return el.animate(frames, { duration: dur, delay, easing: 'cubic-bezier(.18,.8,.25,1)', fill: 'backwards' });
}
function arrive(dir = 1) {
  stamp();
  document.fonts.ready.then(stamp);
  move(
    $('.art'),
    [
      { transform: 'translateX(' + dir * 52 + 'px) scale(.95)', opacity: 0.05 },
      { transform: 'none', opacity: 1 },
    ],
    435,
  );
  move(
    $('.backtype'),
    [
      { transform: 'translateX(' + dir * -23 + 'px)', clipPath: 'inset(0 0 100% 0)' },
      { transform: 'none', clipPath: 'inset(0)' },
    ],
    420,
  );
  move($('.halo'), [{ transform: 'scaleX(.48)' }, { transform: 'none' }], 500);
  move(
    $('.chronos'),
    [
      { transform: 'translateY(7px)', opacity: 0.55 },
      { transform: 'none', opacity: 1 },
    ],
    335,
  );
  move($('.dial'), [{ clipPath: 'inset(0 100% 0 0)' }, { clipPath: 'inset(0)' }], 430);
  move(
    $('#money'),
    [
      { opacity: 0.3, transform: 'translateY(7px)' },
      { opacity: 1, transform: 'none' },
    ],
    230,
  );
  document.querySelectorAll('.graph rect[height]:not(:first-of-type)').forEach((b, i) => {
    b.setAttribute('class', 'motionbar');
    move(
      b,
      [
        { transform: 'scaleY(.6)', opacity: 0.35 },
        { transform: 'none', opacity: 1 },
      ],
      310,
      i * 2.4,
    );
  });
}
function showPalette() {
  const pane = $('.surface');
  pane.insertAdjacentHTML(
    'beforeend',
    '<section class="paintbox" role="dialog" aria-label="Warna kendaraan" aria-modal="true"><div class="swatchname">' +
      btn('cancelcolor', 'x', 'Batal') +
      '<div><small>Warna ' +
      v.name.toLowerCase() +
      '</small><h2 id="toneName" aria-live="polite">' +
      tones[v.tone] +
      '</h2></div>' +
      btn('usecolor', 'check', 'Pakai warna', 'applytone') +
      '</div><div class="paints" role="radiogroup" aria-label="Warna tampilan">' +
      tones
        .map(
          (name, k) =>
            '<button role="radio" aria-checked="' +
            (k === v.tone) +
            '" aria-label="' +
            name +
            '" data-a="tone' +
            k +
            '" data-tone="' +
            k +
            '" tabindex="' +
            (k === v.tone ? '0' : '-1') +
            '"><i>' +
            ic('check') +
            '</i></button>',
        )
        .join('') +
      '</div></section>',
  );
  document.querySelectorAll('.surface > :not(.paintbox),.stage').forEach((x) => (x.inert = true));
  move(
    $('.paintbox'),
    [
      { opacity: 0.4, transform: 'translateY(20px)' },
      { opacity: 1, transform: 'none' },
    ],
    230,
  );
  const box = $('.paintbox');
  box.addEventListener('keydown', (e) => {
    if (e.key === 'Tab') {
      const els = [
        box.querySelector('[data-a=cancelcolor]'),
        box.querySelector('[role=radio][aria-checked=true]'),
        box.querySelector('.applytone'),
      ];
      e.preventDefault();
      els[(els.indexOf(document.activeElement) + (e.shiftKey ? -1 : 1) + 3) % 3].focus({ preventScroll: true });
      return;
    }
    if (e.target.getAttribute('role') !== 'radio') return;
    let k = +document.documentElement.dataset.tone,
      delta = { ArrowRight: 1, ArrowLeft: -1, ArrowUp: -1, ArrowDown: 1 }[e.key];
    if (delta) {
      e.preventDefault();
      pickTone((k + delta + tones.length) % tones.length);
    }
    if (e.key === 'Enter') {
      e.preventDefault();
      endPalette(true);
    }
  });
  $('.paintbox [aria-checked=true]').focus({ preventScroll: true });
  if (box.getBoundingClientRect().bottom > innerHeight) box.scrollIntoView({ block: 'end' });
}
function endPalette(save) {
  if (save) v.tone = Number(document.documentElement.dataset.tone);
  tone(v.tone);
  $('.paintbox').remove();
  document.querySelectorAll('.surface > *,.stage').forEach((x) => (x.inert = false));
  $('[data-a=colors]').focus({ preventScroll: true });
  move(
    $('.console'),
    [
      { opacity: 0.55, transform: 'translateY(7px)' },
      { opacity: 1, transform: 'none' },
    ],
    160,
  );
}
function pickTone(k) {
  lightChange(k);
  const selected = $('.paints [data-tone="' + k + '"] i');
  move(selected, [{ transform: 'scale(.86)' }, { transform: 'scale(1.1)', offset: 0.48 }, { transform: 'none' }], 335);

  tone(k);
  $('#toneName').textContent = tones[k];
  document.querySelectorAll('.paints button').forEach((e, j) => {
    e.setAttribute('aria-checked', k === j);
    e.tabIndex = k === j ? 0 : -1;
    if (k === j) e.focus({ preventScroll: true });
  });
  move($('.backtype'), [{ opacity: 0.7 }, { opacity: 1 }], 185);
}

function pull(x, release = false) {
  if (reduce.matches) return;
  let a = $('.art'),
    t = $('.backtype');
  if (release) {
    if (a) move(a, [{ transform: getComputedStyle(a).transform }, { transform: 'none' }], 225);
    if (t) move(t, [{ transform: getComputedStyle(t).transform }, { transform: 'none' }], 285);
  }
  if (t) t.style.transform = 'translateX(' + -x * 0.32 + 'px)';
  $('.stage')?.style.setProperty('--pull', x + 'px');
}
window.addEventListener('resize', stamp);

let chart = false;
const dialTime = () =>
  '<div class="chronos"><div class="timecontrol" role="slider" tabindex="0" aria-label="Putar bulan penilaian" aria-valuemin="' +
  -v.age +
  '" aria-valuemax="24"><div class="arc"></div></div><div class="whenline">' +
  btn('minus', 'chevron-right', 'Sebulan sebelumnya', 'prevmon') +
  '<b></b>' +
  btn('plus', 'chevron-right', 'Sebulan berikutnya', 'nextmon') +
  '</div></div>';
// 400 design units. One centre (200,344) for rim, ticks, labels and pointer.
function fillTime() {
  const disc = $('.arc'),
    R = 344;
  let ticks = '',
    labels = '';
  for (let m = -v.age; m <= 24; m++) {
    let a = m * 5;
    for (let j = 0; j < 3; j++) {
      if (m === 24 && j) break;
      const angle = ((a + (j * 5) / 3) * Math.PI) / 180,
        r = 330,
        inner = j ? 316 : 308;
      const xy = (r, n) =>
        ' x' + n + '="' + (200 + r * Math.sin(angle)) + '" y' + n + '="' + (R - r * Math.cos(angle)) + '"';
      const color = m < 0 ? 'var(--pig)' : m === 0 && j === 0 ? 'var(--blue)' : '#b4bac4';
      ticks +=
        '<line' +
        xy(r, 1) +
        xy(inner, 2) +
        ' stroke="' +
        color +
        '" opacity="' +
        (j ? (m < 0 ? 0.62 : 0.49) : 1) +
        '" stroke-width="' +
        (j ? 1.85 : 2.85) +
        '" stroke-linecap="round"/>';
    }
    if (!m || m % 3 === 0 || m === -v.age) {
      if (m !== -v.age && m + v.age < 2) continue;
      let f = day(m),
        tag =
          m === -v.age ? 'Beli' : m === 0 ? 'Kini' : f.toLocaleDateString('id-ID', { month: 'short', timeZone: 'UTC' });
      labels +=
        '<text transform="rotate(' +
        a +
        ' 200 344)" x="200" y="59" fill="' +
        (!m ? 'var(--blue)' : '#b8bdc7') +
        '" text-anchor="middle" dominant-baseline="central">' +
        tag +
        '</text>';
    }
  }
  disc.innerHTML =
    '<svg viewBox="0 0 400 164" aria-hidden="true" width="100%"><circle cx="200" cy="344" r="330" stroke="#ffffff17" fill="none"/><circle cx="200" cy="344" r="266" stroke="#ffffff13" fill="none"/><g class="graduations">' +
    ticks +
    labels +
    '</g><circle cx="200" cy="14" r="6" fill="var(--pig)" opacity=".25"/><circle cx="200" cy="14" r="3.25" fill="#fff"/></svg>';
}
function watch() {
  if (!v.rate) return;
  const c = $('.timecontrol');
  if (!c) return;
  if (!c.querySelector('svg')) fillTime();
  $('.graduations').style.transform = 'rotate(' + -month * 5 + 'deg)';
  $('.whenline b').textContent = dt(month);
  c.setAttribute('aria-valuenow', month);
  c.setAttribute('aria-valuetext', dt(month) + ' ' + cash(valueAt(month)));
  $('.prevmon').disabled = month === -v.age;
  $('.nextmon').disabled = month === 24;
}
function jumpMonth(n) {
  n = Math.max(-v.age, Math.min(24, n));
  if (n === month) return;
  month = n;
  update();
}
function wind() {
  let c = $('.chronos');
  if (!c || !v.rate) return;
  let originX, originMonth, wide, deltaX;
  c.onpointerdown = (e) => {
    if (e.target.closest('button')) return;
    e.preventDefault();
    originX = e.clientX;
    originMonth = month;
    deltaX = 0;
    wide = c.getBoundingClientRect().width;
    c.setPointerCapture(e.pointerId);
    c.classList.add('jog');
  };
  c.onpointermove = (e) => {
    if (!c.hasPointerCapture(e.pointerId)) return;
    deltaX = e.clientX - originX;
    let f = Math.max(-v.age, Math.min(24, originMonth - deltaX / (wide * 0.048)));
    jumpMonth(Math.round(f));
    if (!reduce.matches) $('.graduations').style.transform = 'rotate(' + -f * 5 + 'deg)';
  };
  c.onpointerup = (e) => {
    if (!c.hasPointerCapture(e.pointerId)) return;
    c.classList.remove('jog');
    if (Math.abs(deltaX) < 4) {
      const r = c.getBoundingClientRect(),
        a = Math.atan2((e.clientX - r.x) / wide - 0.5, 0.86 - (e.clientY - r.y) / wide);
      jumpMonth(month + Math.round((a * 180) / Math.PI / 5));
    }
    watch();
  };
  c.onpointercancel = () => {
    c.classList.remove('jog');
    watch();
  };
  c.onkeydown = (e) => {
    let n = { ArrowRight: month + 1, ArrowLeft: month - 1, Home: -v.age, End: 24, Escape: 0 }[e.key];
    if (n != null) {
      e.preventDefault();
      jumpMonth(n);
    }
  };
}
function swapChart() {
  pin = null;
  chart = !chart;
  update();
  $('.surface').classList.toggle('isgraph', chart);
  $('.pivot').innerHTML = chart ? ic('gauge') + 'Putar' : ic('chart-no-axes-combined') + 'Grafik';
  move(
    $(chart ? '.plot' : '.chronos'),
    [
      { opacity: 0.1, transform: 'translateY(10px)' },
      { opacity: 1, transform: 'none' },
    ],
    240,
  );
  if (chart)
    document
      .querySelectorAll('.motionbar')
      .forEach((b, i) => move(b, [{ transform: 'scaleY(.25)' }, { transform: 'none' }], 260, i * 2));
}
function screen() {
  let graph = v.rate
    ? dialTime() +
      '<div class="plot"><div class="graph" role="slider" aria-label="Bulan penilaian" aria-valuemin="' +
      -v.age +
      '" aria-valuemax="24" tabindex="0"></div><div class="pinbar"><div class="legend"><i></i>Hingga kini<i></i>Proyeksi</div><div class="base" hidden></div><button data-a="compare"></button></div></div>'
    : '<div class="owned"><div><small>Harga beli</small><strong>' +
      cash(v.base) +
      '</strong></div><span></span><div><small>Dicatat pada</small><strong>' +
      dt(0, true) +
      '</strong></div></div>';
  let name = v.rate
    ? '<button class="pivot" data-a="switch">' +
      (chart ? ic('gauge') + 'Putar' : ic('chart-no-axes-combined') + 'Grafik') +
      '</button>'
    : '<button class="pivot" data-a="profile">' + ic('info') + 'Detail</button>';
  return (
    '<section class="surface' +
    (chart && v.rate ? ' isgraph' : '') +
    '">' +
    graph +
    '<div class="readout"><button title="Metode penilaian" class="valuation" data-a="method"><span id="when"></span>' +
    ic('circle-help') +
    '</button><div id="money" aria-live="polite"></div></div>' +
    '<div class="console">' +
    name +
    '<button id="mainact" class="primary"></button><button class="logtap" data-a="logs">' +
    ic('history') +
    'Riwayat</button></div>' +
    '<div class="rail">' +
    btn('fleet', 'layers-2', 'Garasi', 'garage') +
    '<div class="lineup' +
    (vehicles.length > 4 ? ' more' : '') +
    '">' +
    vehicles
      .map(
        (t, j) =>
          '<button class="unit ' +
          (j === index ? 'on' : '') +
          '" data-a="pick' +
          j +
          '" aria-label="' +
          t.name +
          '" aria-pressed="' +
          (j === index) +
          '">' +
          (!art[j] && !t.photo ? ic(symbol(t)) : picture(j, true)) +
          '</button>',
      )
      .join('') +
    '</div></div></section>'
  );
}

let pin = null,
  oldPrice = null,
  changedAt = 0;
function rolling(n) {
  const host = $('#money .value'),
    prev = oldPrice;
  oldPrice = n;
  if (reduce.matches || hidden || prev === null || prev === n) return;
  const left = fmt(prev),
    right = fmt(n),
    direction = n > prev ? 1 : -1;
  if (left.length !== right.length || performance.now() - changedAt < 72) {
    move(host, [{ opacity: 0.82 }, { opacity: 1 }], 95);
    return;
  }
  changedAt = performance.now();
  host.innerHTML =
    '<span>Rp</span>' +
    [...right]
      .map((ch, i) =>
        ch === left[i] ? ch : '<i class="rolling"><b aria-hidden="true">' + left[i] + '</b><em>' + ch + '</em></i>',
      )
      .join('');
  for (const col of host.querySelectorAll('.rolling')) {
    move(
      col.firstChild,
      [
        { transform: 'none', opacity: 0.94 },
        { transform: 'translateY(' + -96 * direction + '%)', opacity: 0 },
      ],
      155,
    );
    move(
      col.lastChild,
      [
        { transform: 'translateY(' + 85 * direction + '%)', opacity: 0.12 },
        { transform: 'none', opacity: 1 },
      ],
      165,
    );
  }
}
function compare() {
  if (pin !== null) {
    pin = null;
    update();
    return;
  }
  pin = month;
  jumpMonth(month < 24 ? Math.min(24, month + 12) : month - 12);
}
function plotCompare(x, n) {
  const controls = $('.pinbar');
  if (!controls) return;
  const on = pin !== null;
  controls.querySelector('.legend').hidden = on;
  controls.querySelector('.base').innerHTML = on ? dt(pin) + ' · <strong>' + cash(valueAt(pin)) + '</strong>' : '';
  controls.querySelector('.base').hidden = !on;
  let toggle = controls.querySelector('button');
  toggle.innerHTML = on ? ic('x') + 'Selesai' : ic('pin') + 'Bandingkan';
  toggle.setAttribute('aria-pressed', on);
  if (!on) return;
  const start = valueAt(pin);
  $('#money .delta').outerHTML = delta(n, start, 'dari ' + dt(pin));
  const l = Math.min(x(pin), x(month)),
    r = Math.max(x(pin), x(month));
  const svg = $('.graph svg');
  svg.insertAdjacentHTML(
    'beforeend',
    '<rect x="' +
      l +
      '" y="6" width="' +
      (r - l) +
      '" height="96" fill="var(--pig)" opacity=".09"/><path stroke-dasharray="3 3" d="M' +
      x(pin) +
      ' 9V101" stroke="white" stroke-width="1.6"/><circle cx="' +
      x(pin) +
      '" cy="8" r="4.3" style="fill:#16171a;stroke:#fff;stroke-width:1.75"/>',
  );
}

const kinds = [
  ['Motor', 'motorbike'],
  ['Mobil', 'car-front'],
  ['Sepeda', 'bike'],
  ['Truk', 'truck'],
  ['Perahu', 'sailboat'],
  ['Pesawat', 'plane'],
  ['Lainnya', 'layers-2'],
];
function addVehicle() {
  openBox(
    'Tambah kendaraan',
    '<form id="vehicleForm"><div class="newvehicle">' +
      '<input id="nick" aria-label="Nama kendaraan" autocomplete="off" required maxlength="28" placeholder="Nama kendaraan">' +
      '<div class="categorystrip" role="group" aria-label="Jenis kendaraan">' +
      kinds
        .map(
          ([name, icon], j) =>
            '<button type="button" class="cat" aria-pressed="' +
            (j === 0) +
            '" data-kind="' +
            j +
            '"><i>' +
            ic(icon) +
            '</i>' +
            name +
            '</button>',
        )
        .join('') +
      '</div>' +
      '<input id="kind" type="hidden" value="0"><div class="identry"><label>Merek dan model<input id="typeName" autocomplete="off" required maxlength="36" placeholder="Contoh, Honda Vario"></label>' +
      '<label>Tahun kendaraan<input type="number" id="made" required min="1886" max="2026" inputmode="numeric" placeholder="2024"></label></div>' +
      '<div class="costs"><label>Harga beli<input id="purchase" inputmode="numeric" autocomplete="off" placeholder="Rp0" required></label>' +
      '<label>Tanggal beli<span class="inputdate"><input id="bought" type="date" value="2026-12-15" required min="1886-01-01" max="2026-12-15" aria-label="Tanggal beli"><b>15 Des 2026</b>' +
      ic('calendar-days') +
      '</span></label>' +
      '<label>Nilai saat ini<input id="lastPrice" inputmode="numeric" autocomplete="off" placeholder="Sama dengan harga beli"></label></div>' +
      '<small id="formInfo" role="status">Nilai dicatat manual. Kas tidak berubah.</small></div><button type="submit" class="primary">Simpan kendaraan</button></form>',
  );
  $('.sheet').classList.add('add');
  const draftPhoto = attachPhoto();
  $('#bought').onchange = (e) =>
    ($('.inputdate b').textContent = e.target.value
      ? new Date(e.target.value + 'T00:00:00Z').toLocaleDateString('id-ID', {
          timeZone: 'UTC',
          day: 'numeric',
          month: 'short',
          year: 'numeric',
        })
      : 'Pilih tanggal');
  for (const button of document.querySelectorAll('[data-kind]'))
    button.onclick = () => {
      $('#kind').value = button.dataset.kind;
      for (const b of document.querySelectorAll('[data-kind]')) b.setAttribute('aria-pressed', b === button);
      button.scrollIntoView({ block: 'nearest', inline: 'center', behavior: reduce.matches ? 'instant' : 'smooth' });
      move(button.firstChild, [{ transform: 'scale(.88)' }, { transform: 'none' }], 160);
    };
  const prices = ['#purchase', '#lastPrice'];
  for (const key of prices) {
    let inp = $(key);
    inp.oninput = () => {
      const digits = inp.value.replace(/\D/g, ''),
        p = digitCount(inp.value.slice(0, inp.selectionStart));
      if (/[^0-9.,rRpP\s]/.test(inp.value) || digits.length > 12 || /,/.test(inp.value)) {
        inp.setCustomValidity('Gunakan rupiah bulat hingga 12 digit');
        return;
      }
      inp.setCustomValidity('');
      inp.value = digits ? 'Rp' + fmt(+digits) : '';
      let at = placeAfter(inp.value, p);
      inp.setSelectionRange(at, at);
    };
    inp.onpaste = (e) => {
      e.preventDefault();
      let val = unpackIDR(e.clipboardData.getData('text'));
      if (val === null) {
        $('#formInfo').textContent = 'Masukkan rupiah bulat hingga 12 digit.';
        return;
      }
      inp.setCustomValidity('');
      inp.value = 'Rp' + fmt(+val);
    };
  }
  $('#vehicleForm').onsubmit = (e) => {
    e.preventDefault();
    const base = +unpackIDR($('#purchase').value),
      cur = $('#lastPrice').value ? +unpackIDR($('#lastPrice').value) : base;
    const date = new Date($('#bought').value + 'T00:00:00Z'),
      age = 12 * (2026 - date.getUTCFullYear()) + 11 - date.getUTCMonth();
    let msg = '',
      name = $('#nick').value.trim(),
      model = $('#typeName').value.trim();
    if (!name || !model) msg = 'Isi nama dan model kendaraan.';
    else if (!base) msg = 'Harga beli harus lebih dari nol.';
    else if (+$('#made').value > date.getUTCFullYear()) msg = 'Tahun kendaraan melewati tanggal beli.';
    if (msg) {
      $('#formInfo').textContent = msg;
      $('#formInfo').style.color = '#ff999a';
      return;
    }
    const [kind, glyph] = kinds[+$('#kind').value];
    vehicles.push({
      photo: draftPhoto(),
      name: plain(name),
      model: plain(model),
      age,
      year: +$('#made').value,
      base,
      current: cur,
      kind,
      glyph,
      logs: [cur],
      tone: 0,
      buyDate: date.toLocaleDateString('id-ID', { timeZone: 'UTC', day: 'numeric', month: 'short', year: 'numeric' }),
      source: 'Tambahkan foto sendiri dari perangkatmu.',
    });
    closeBox();
    select(vehicles.length - 1);
  };
}
document.addEventListener('pointerdown', () => document.body.classList.remove('keynav'), true);
document.addEventListener(
  'keydown',
  (e) => {
    if (e.key === 'Tab' || e.key.startsWith('Arrow')) document.body.classList.add('keynav');
  },
  true,
);

function polishSheet(title) {
  const sheet = $('#modal .sheet');
  if (!sheet) return;
  sheet.classList.add('tailored');
  if (['Riwayat nilai', 'Detail kendaraan', 'Foto kendaraan', 'Penyusutan standar', 'Nilai manual'].includes(title)) {
    const hero =
      '<div class="signature">' +
      (!art[index] && !v.photo ? ic(symbol(v)) : picture(index, true)) +
      '<div><small>' +
      v.model +
      ' · ' +
      v.year +
      '</small><b>' +
      v.name +
      '</b></div></div>';
    sheet.querySelector('.top').insertAdjacentHTML('afterend', hero);
    if (title === 'Riwayat nilai') sheet.querySelector('.weave small')?.remove();
    if (title === 'Foto kendaraan') sheet.querySelector('.weave')?.remove();
  }
  if (title === 'Detail kendaraan') {
    sheet.querySelectorAll('.weave .pair').forEach((e, i) => {
      if (i < 2) e.remove();
    });
  }
}
function tune() {
  move($('.stage .art img'), [{ transform: 'translateY(54px)' }, { transform: 'none' }], 420);

  const sheet = $('#modal .sheet');
  sheet.closest('.cover').classList.add('tuning');
  const step = sheet.querySelector('.quickstep');
  step.querySelector('[data-a=more]').innerHTML = ic('plus');
  step.querySelector('[data-a=less]').innerHTML = ic('minus');
  step.querySelector('[data-a=restore]').innerHTML = ic('undo-2');
  step.querySelector('[data-a=restore]').className = 'restore';
  sheet.querySelector('.top').prepend(step.querySelector('.restore'));
  const ticks = Array.from({ length: 81 }, (_, i) => '<i class="' + (i % 5 ? 'fine' : 'coarse') + '"></i>').join('');
  step
    .querySelector('[data-a=less]')
    .insertAdjacentHTML(
      'afterend',
      '<div tabindex="0" role="slider" aria-label="Ubah nilai per seratus ribu" aria-valuemin="0" aria-valuemax="999999999999" class="tuner"><div class="drum">' +
        ticks +
        '</div><b></b></div>',
    );
  let dial = sheet.querySelector('.tuner'),
    sx = null,
    initial = 0;
  dial.onpointerdown = (e) => {
    sx = e.clientX;
    initial = +amount;
    dial.setPointerCapture(e.pointerId);
    dial.classList.add('scrubbing');
    e.preventDefault();
  };
  dial.onpointermove = (e) => {
    if (sx === null) return;
    const delta = Math.round((sx - e.clientX) / 9);
    let n = Math.min(999999999999, Math.max(0, initial + delta * 100000));
    if (+amount !== n) {
      amount = String(n);
      replace = false;
      refresh();
    }
  };
  dial.onpointerup = dial.onpointercancel = () => {
    sx = null;
    dial.classList.remove('scrubbing');
  };
  dial.onkeydown = (e) => {
    if (['ArrowLeft', 'ArrowDown', 'ArrowRight', 'ArrowUp'].includes(e.key)) {
      e.preventDefault();
      stepAmount(['ArrowLeft', 'ArrowDown'].includes(e.key) ? -100000 : 100000, false);
    }
  };
  const meta = sheet.querySelector('.editContext');
  meta.innerHTML = v.name + '<i></i>' + dt(0, true);
  sheet.querySelector('.top h2').appendChild(meta);
}
function updateScale() {
  const el = $('.tuner');
  if (!el) return;
  let n = +amount;
  el.setAttribute('aria-valuenow', n);
  el.setAttribute('aria-valuetext', cash(n));
  const t = el.querySelector('.drum');
  let position = -9 * ((n / 100000) % 5);
  t.style.transform = 'translateX(' + position + 'px)';
}
function attachPhoto() {
  const nick = $('#nick');
  nick.insertAdjacentHTML(
    'beforebegin',
    '<div class="personalize"><button type="button" class="attach" aria-label="Tambah foto kendaraan">' +
      ic('camera') +
      ic('plus') +
      '</button><input id="attachFile" type="file" accept="image/jpeg,image/webp,image/png" hidden></div>',
  );
  nick.previousElementSibling.append(nick);
  const field = $('#attachFile'),
    button = $('.attach'),
    submit = $('#vehicleForm button[type=submit]');
  let selected = null;
  button.onclick = () => {
    if (!selected) return field.click();
    URL.revokeObjectURL(selected);
    selected = null;
    field.value = '';
    button.innerHTML = ic('camera') + ic('plus');
    button.setAttribute('aria-label', 'Tambah foto kendaraan');
  };
  field.onchange = async () => {
    let file = field.files[0];
    if (!file) return;
    const im = new Image(),
      url = URL.createObjectURL(file);
    im.src = url;
    submit.disabled = true;
    button.disabled = true;
    try {
      await im.decode();
      if (!modal.contains(field)) {
        URL.revokeObjectURL(url);
        return;
      }
      selected = url;
      im.alt = 'Foto baru';
      button.replaceChildren(im);
      button.insertAdjacentHTML('beforeend', ic('x'));
      button.setAttribute('aria-label', 'Hapus foto kendaraan');
    } catch {
      field.value = '';
      URL.revokeObjectURL(url);
      if (modal.contains(field)) $('#formInfo').textContent = 'Foto tidak dapat dibaca. Pilih berkas lain.';
    } finally {
      button.disabled = false;
      submit.disabled = false;
    }
  };
  const observer = new MutationObserver(() => {
    if (!modal.contains(field)) {
      if (selected && !vehicles.some((t) => t.photo === selected)) URL.revokeObjectURL(selected);
      observer.disconnect();
    }
  });
  observer.observe(modal, { childList: true });
  return () => selected;
}

render();
