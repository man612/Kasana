// Panggung aktif selalu di tengah. Tetangga hanya gambar, tanpa target sentuh.
function adjacent(deck, n) {
  let lane = deck.querySelector('.neighbor');
  if (lane?.dataset.target === String(n)) return lane;
  lane?.remove();
  const tmp = document.createElement('template');
  tmp.innerHTML = sceneArt(n);
  lane = tmp.content.firstElementChild;
  lane.classList.add('neighbor');
  lane.dataset.target = n;
  lane.inert = true;
  lane.setAttribute('aria-hidden', 'true');
  lane.querySelectorAll('button').forEach((b) => b.removeAttribute('data-a'));
  deck.append(lane);
  return lane;
}

function positionStudio() {
  const deck = $('.room');
  if (!deck || scenes.length < 2) return;
  let active = deck.querySelector('.turntable');
  const wrap = (i) => (i + scenes.length) % scenes.length;
  let grip = null,
    displacement = 0,
    speed = 0,
    raf = 0;
  const translate = (el, x) => (el.style.transform = 'translate3d(' + x + 'px,0,0)');
  function paint(x) {
    const width = deck.clientWidth;
    displacement = Math.max(-width, Math.min(x, width));
    translate(active, displacement);
    if (Math.abs(displacement) < 0.01) {
      deck.querySelector('.neighbor')?.remove();
      return;
    }
    const dir = displacement < 0 ? 1 : -1;
    translate(adjacent(deck, wrap(arrangement + dir)), displacement + dir * width);
  }
  function settle(velocity) {
    cancelAnimationFrame(raf);
    if (reduce.matches) {
      paint(0);
      return;
    }
    speed = Math.min(2100, Math.max(-2100, velocity));
    let previous = performance.now();
    // Integrasi semi-implisit dengan langkah kecil agar gerakan sama di 60 dan 120 Hz.
    function tick(now) {
      if (!deck.isConnected) return;
      let dt = Math.max(0, Math.min(48, now - previous)) / 1000;
      previous = now;
      let x = displacement;
      while (dt > 0) {
        const step = Math.min(dt, 1 / 240);
        speed += (-420 * x - 39 * speed) * step;
        x += speed * step;
        dt -= step;
      }
      if (reduce.matches || (Math.abs(x) < 0.35 && Math.abs(speed) < 8)) {
        paint(0);
        speed = 0;
        return;
      }
      paint(x);
      raf = requestAnimationFrame(tick);
    }
    raf = requestAnimationFrame(tick);
  }
  deck.change = (n, dir, velocity = 0) => {
    if (!scenes[n] || n === arrangement) return;
    const key = document.body.classList.contains('keynav') && deck.querySelector('.scenes button:focus');
    const departing = active;
    active = adjacent(deck, n);
    // Kembalikan kontrol hanya pada kelompok yang sudah dipilih.
    active.classList.remove('neighbor');
    active.inert = false;
    active.removeAttribute('aria-hidden');
    active.querySelectorAll('button').forEach((button, i) => (button.dataset.a = 'pick' + scenes[n][i]));
    departing.remove();

    arrangement = n;
    deck.querySelector('.scenes').outerHTML = sceneButtons();
    if (key) deck.querySelector('[aria-pressed=true]').focus({ preventScroll: true });
    if (reduce.matches) {
      paint(0);
      return;
    }
    const travel = displacement + dir * deck.clientWidth;
    // Gunakan adegan semula juga untuk lompatan beberapa titik.
    departing.classList.add('neighbor');
    departing.dataset.target = wrap(n - dir);
    departing.inert = true;
    departing.setAttribute('aria-hidden', 'true');
    departing.querySelectorAll('button').forEach((b) => b.removeAttribute('data-a'));
    deck.append(departing);
    paint(travel);
    settle(velocity);
  };
  deck.onpointerdown = (e) => {
    if (!e.isPrimary || e.button !== 0 || e.target.closest('.scenes')) return;
    cancelAnimationFrame(raf);
    grip = { id: e.pointerId, origin: e.clientX - displacement, last: e.clientX, time: e.timeStamp, velocity: 0 };
  };
  deck.onpointermove = (e) => {
    if (grip?.id !== e.pointerId) return;
    const x = e.clientX - grip.origin;
    if (Math.abs(x) > 7 && !deck.hasPointerCapture(e.pointerId)) deck.setPointerCapture(e.pointerId);
    const elapsed = e.timeStamp - grip.time;
    if (elapsed > 0) grip.velocity = ((e.clientX - grip.last) * 1000) / elapsed;
    grip.time = e.timeStamp;
    grip.last = e.clientX;
    if (!reduce.matches) paint(x);
  };
  deck.onpointercancel = (e) => {
    if (grip?.id === e.pointerId) {
      grip = null;
      settle(0);
    }
  };
  deck.onlostpointercapture = deck.onpointercancel;
  deck.onpointerup = (e) => {
    if (grip?.id !== e.pointerId) return;
    const x = e.clientX - grip.origin,
      velocity = e.timeStamp - grip.time > 55 ? 0 : grip.velocity;
    grip = null;
    const flick = Math.abs(velocity) > 540;
    const dir = x < 0 ? 1 : -1;
    if (Math.abs(x) > 12 && (flick ? velocity * x > 0 : Math.abs(x) > deck.clientWidth * 0.23)) {
      deck.change(wrap(arrangement + dir), dir, velocity);
    } else settle(velocity);
  };
}
function rearrange(n) {
  $('.room')?.change?.(n, Math.sign(n - arrangement));
}

// Posisi awal dihitung berdasarkan bingkai gambar saat pengguna mengetuk.
function transferVehicle(from, to) {
  if (!from || !to || reduce.matches || !from.width) return;
  const end = to.getBoundingClientRect();
  if (!end.width || from.y > innerHeight || from.bottom < 0) return;
  const x = from.x + from.width / 2 - end.x - end.width / 2;
  const y = from.bottom - end.bottom;
  const scale = Math.max(0.22, Math.min(3, from.width / end.width));
  to.style.transformOrigin = '50% 100%';
  move(to, [{ transform: 'translate(' + x + 'px,' + y + 'px) scale(' + scale + ')' }, { transform: 'none' }], 495);
}

function lightChange(k) {
  const sky = $('.stage .sky');
  if (!sky || reduce.matches || String(k) === document.documentElement.dataset.tone) return;
  $('.previousSky')?.remove();
  const before = sky.cloneNode(true);
  before.classList.add('previousSky');
  before.dataset.tone = document.documentElement.dataset.tone;
  before.setAttribute('aria-hidden', 'true');
  sky.after(before);
  const fade = move(before, [{ opacity: 1 }, { opacity: 0 }], 360);
  fade.onfinish = fade.oncancel = () => before.remove();
}
