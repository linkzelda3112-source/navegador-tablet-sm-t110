'use strict';
/* Arte del juego: todo se dibuja por código (Canvas), sin imágenes externas.
   Los personajes miran a la derecha en su propio sistema de coordenadas; los enemigos se voltean. */
(function () {
  const TAU = Math.PI * 2;

  const ZONES = [
    { name: 'Bosque Sombrío', boss: 'Guardián Marchito', sky: ['#091a21', '#14343c'], far: '#102a33', mid: '#0c202a', near: '#08161d',
      glow: ['#7be0ff', '#b583ff', '#7bffb0'], ground: ['#26383a', '#16242a'], mist: 'rgba(120,200,210,0.13)', bark: '#4a3523', leaf: '#2f6b3a' },
    { name: 'Ruinas Olvidadas', boss: 'Centinela de Ceniza', sky: ['#17121f', '#2d2139'], far: '#261b35', mid: '#1c1428', near: '#120d1b',
      glow: ['#ffb067', '#ff7a7a', '#ffd36b'], ground: ['#3a3340', '#211c27'], mist: 'rgba(200,150,220,0.12)', bark: '#55525e', leaf: '#8a5b3a' },
    { name: 'Pantano Maldito', boss: 'Reina del Lodazal', sky: ['#0e1d0e', '#22381a'], far: '#1a2d16', mid: '#13230f', near: '#0b160a',
      glow: ['#c6ff6b', '#6bffc2', '#fff56b'], ground: ['#33402b', '#1c2418'], mist: 'rgba(170,220,120,0.15)', bark: '#3d4a2a', leaf: '#5a7a2a' },
    { name: 'Cumbre Helada', boss: 'Rey de Escarcha', sky: ['#0c162c', '#233a5c'], far: '#1c3250', mid: '#142841', near: '#0d1b30',
      glow: ['#9ee8ff', '#ffffff', '#a9b8ff'], ground: ['#40546b', '#25324a'], mist: 'rgba(200,230,255,0.16)', bark: '#5b7087', leaf: '#a9d4ea' },
  ];

  function zoneInfo(z) { return ZONES[(z - 1) % ZONES.length]; }
  function zoneName(z) {
    const base = zoneInfo(z).name, cyc = Math.floor((z - 1) / ZONES.length);
    return cyc > 0 ? base + ' · Ciclo ' + (cyc + 1) : base;
  }
  function bossName(z) { return zoneInfo(z).boss; }

  function mulberry(a) {
    return function () {
      a |= 0; a = (a + 0x6D2B79F5) | 0;
      let t = Math.imul(a ^ (a >>> 15), 1 | a);
      t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  /* ---------- primitivas ---------- */
  function ell(c, x, y, rx, ry, col, rot) { c.beginPath(); c.ellipse(x, y, rx, ry, rot || 0, 0, TAU); c.fillStyle = col; c.fill(); }
  function poly(c, p, col) {
    c.beginPath(); c.moveTo(p[0], p[1]);
    for (let i = 2; i < p.length; i += 2) c.lineTo(p[i], p[i + 1]);
    c.closePath(); c.fillStyle = col; c.fill();
  }
  function line(c, x1, y1, x2, y2, w, col) {
    c.beginPath(); c.moveTo(x1, y1); c.lineTo(x2, y2);
    c.lineWidth = w; c.strokeStyle = col; c.lineCap = 'round'; c.stroke();
  }
  function glow(c, x, y, r, col, a) {
    const g = c.createRadialGradient(x, y, 0, x, y, r);
    g.addColorStop(0, col); g.addColorStop(1, 'rgba(0,0,0,0)');
    c.globalAlpha = a; c.fillStyle = g; c.beginPath(); c.arc(x, y, r, 0, TAU); c.fill(); c.globalAlpha = 1;
  }
  function wrap(x, r, fn) { for (const dx of [-1024, 0, 1024]) { if (x + dx + r > 0 && x + dx - r < 1024) fn(x + dx); } }

  /* ---------- capas de fondo (se pintan una sola vez por zona) ---------- */
  function makeLayer(zone, kind) {
    const z = zoneInfo(zone), c = document.createElement('canvas');
    c.width = 1024; c.height = 512;
    const g = c.getContext('2d');
    const R = mulberry(zone * 977 + (kind === 'far' ? 11 : kind === 'mid' ? 23 : 37));

    if (kind === 'far' || kind === 'mid') {
      const far = kind === 'far', col = z[kind];
      const n = far ? 17 : 9, items = [];
      for (let i = 0; i < n; i++) {
        items.push({ x: (i + R() * 0.7) * (1024 / n), w: far ? 12 + R() * 12 : 26 + R() * 18, top: far ? 30 + R() * 70 : 10 + R() * 40, lean: (R() - 0.5) * 14 });
      }
      // haces de luz
      for (let i = 0; i < 4; i++) {
        const x = R() * 1024, w = 50 + R() * 60;
        wrap(x, w + 120, xx => {
          const lg = g.createLinearGradient(0, 0, 0, 420);
          lg.addColorStop(0, 'rgba(180,230,240,0.10)'); lg.addColorStop(1, 'rgba(180,230,240,0)');
          g.fillStyle = lg; g.beginPath(); g.moveTo(xx, 0); g.lineTo(xx + w, 0); g.lineTo(xx + w + 110, 420); g.lineTo(xx + 40, 420); g.closePath(); g.fill();
        });
      }
      for (const it of items) {
        wrap(it.x, 80, xx => {
          g.beginPath(); g.moveTo(xx - it.w / 2, 512); g.lineTo(xx - it.w / 3 + it.lean, it.top + 40);
          g.lineTo(xx + it.w / 3 + it.lean, it.top + 40); g.lineTo(xx + it.w / 2, 512); g.closePath();
          g.fillStyle = col; g.fill();
          if (!far) {
            // raíces
            poly(g, [xx - it.w / 2 - 14, 512, xx - it.w / 2 + 4, 470, xx - it.w / 4, 512], col);
            poly(g, [xx + it.w / 2 + 14, 512, xx + it.w / 2 - 4, 470, xx + it.w / 4, 512], col);
          }
        });
      }
      // copa de hojas
      const blobs = far ? 46 : 30;
      for (let i = 0; i < blobs; i++) {
        const x = R() * 1024, y = 10 + R() * (far ? 80 : 60), r = (far ? 34 : 46) + R() * 40;
        wrap(x, r, xx => ell(g, xx, y, r, r * 0.7, col));
      }
      if (!far) {
        // lianas y orbes de luz
        for (let i = 0; i < 12; i++) {
          const x = R() * 1024, len = 60 + R() * 140;
          wrap(x, 20, xx => { g.beginPath(); g.moveTo(xx, 40); g.quadraticCurveTo(xx + 12, 40 + len / 2, xx - 4, 40 + len); g.lineWidth = 2; g.strokeStyle = z.near; g.stroke(); });
        }
        for (let i = 0; i < 9; i++) {
          const x = R() * 1024, y = 120 + R() * 230, cc = z.glow[Math.floor(R() * 3)];
          wrap(x, 40, xx => { glow(g, xx, y, 34, cc, 0.55); glow(g, xx, y, 6, '#ffffff', 0.9); });
        }
      }
      // bruma al pie
      const mg = g.createLinearGradient(0, 330, 0, 512);
      mg.addColorStop(0, 'rgba(0,0,0,0)'); mg.addColorStop(1, z.mist);
      g.fillStyle = mg; g.fillRect(0, 330, 1024, 182);
    } else {
      // primer plano: setas luminosas, helechos y rocas pegadas al suelo
      const items = [];
      for (let i = 0; i < 24; i++) items.push({ x: R() * 1024, k: R(), s: 0.7 + R() * 1.1, c: z.glow[Math.floor(R() * 3)] });
      for (const it of items) {
        wrap(it.x, 70, xx => {
          const y = 508;
          if (it.k < 0.35) {
            const s = it.s * 4;
            glow(g, xx, y - 10 * s / 4, 26 * it.s, it.c, 0.5);
            g.fillStyle = '#cfd6c4'; g.fillRect(xx - s * 0.5, y - 12 * it.s, s, 12 * it.s);
            ell(g, xx, y - 12 * it.s, 8 * it.s, 4.5 * it.s, it.c);
            ell(g, xx - 2 * it.s, y - 13.5 * it.s, 3 * it.s, 1.4 * it.s, 'rgba(255,255,255,.55)');
          } else if (it.k < 0.75) {
            for (let a = -3; a <= 3; a++) {
              g.beginPath(); g.moveTo(xx, y);
              g.quadraticCurveTo(xx + a * 9 * it.s, y - 26 * it.s, xx + a * 16 * it.s, y - (14 + (3 - Math.abs(a)) * 5) * it.s);
              g.lineWidth = 2.4; g.strokeStyle = z.far; g.lineCap = 'round'; g.stroke();
            }
          } else {
            ell(g, xx, y - 3 * it.s, 18 * it.s, 9 * it.s, z.mid);
            ell(g, xx - 4 * it.s, y - 6 * it.s, 10 * it.s, 4 * it.s, z.far);
          }
        });
      }
    }
    return c;
  }

  /* ---------- héroe ---------- */
  function drawHero(c, o) {
    const t = o.t, bob = o.walking ? Math.sin(t * 10) * 1.8 : Math.sin(t * 2.2) * 0.9;
    c.save(); c.translate(o.x, o.y); c.scale(o.u, o.u);
    ell(c, 0, 1, 24, 6, 'rgba(0,0,0,0.4)');
    if (o.dead) { c.rotate(-1.35); c.translate(-6, 0); }
    const lunge = o.swing > 0 ? Math.sin((1 - o.swing) * Math.PI) * 16 : 0;
    c.translate(lunge, 0);
    const ph = o.walking ? Math.sin(t * 10) : 0;
    line(c, -4, -24 + bob, -6 + ph * 8, -1, 6, '#1f2630');
    line(c, 4, -24 + bob, 6 - ph * 8, -1, 6, '#2c3542');
    const fl = Math.sin(t * (o.walking ? 10 : 2.4)) * (o.walking ? 4 : 1.5);
    c.beginPath(); c.moveTo(-8, -62 + bob); c.quadraticCurveTo(-27 + fl, -40, -26 + fl, -6);
    c.lineTo(-12, -12); c.lineTo(-4, -2); c.lineTo(2, -26); c.closePath();
    const cg = c.createLinearGradient(-26, -60, 0, -4); cg.addColorStop(0, '#3f6b8f'); cg.addColorStop(1, '#243f57');
    c.fillStyle = cg; c.fill();
    ell(c, 0, -40 + bob, 11, 17, '#5b6d7d');
    line(c, -10, -33 + bob, 10, -31 + bob, 3, '#3a2f22');
    ell(c, 0, -46 + bob, 9, 6, '#6f8294');
    poly(c, [-9, -73 + bob, -18, -61 + bob, -8, -58 + bob], '#2c4a63');
    ell(c, 1, -66 + bob, 12.5, 13, '#2c4a63');
    ell(c, 4.5, -65 + bob, 7.6, 8.6, '#e9c29a');
    ell(c, 7, -66 + bob, 1.4, 1.9, '#1c1410');
    // espada
    const ang = o.swing > 0 ? (-1.75 + (1 - o.swing) * 2.7) : (-0.95 + Math.sin(t * 2.2) * 0.05);
    const hx = 11, hy = -44 + bob;
    line(c, 6, -52 + bob, hx, hy, 5, '#44596b');
    const ex = hx + Math.cos(ang) * 40, ey = hy + Math.sin(ang) * 40;
    line(c, hx, hy, ex, ey, 9, 'rgba(111,200,255,0.28)');
    line(c, hx, hy, ex, ey, 3.4, '#e4f6ff');
    line(c, hx - Math.sin(ang) * 6, hy + Math.cos(ang) * 6, hx + Math.sin(ang) * 6, hy - Math.cos(ang) * 6, 3, '#c7a24a');
    if (o.flash > 0) ell(c, 0, -38, 20, 42, 'rgba(255,70,70,0.38)');
    c.restore();
  }

  /* ---------- enemigos ---------- */
  function drawEnemy(c, e, u, t) {
    const z = zoneInfo(e.zone || 1);
    c.save(); c.translate(e.x, e.y); c.scale(-u, u);
    c.globalAlpha = e.dead ? Math.max(0, e.fade / 0.35) : 1;
    const lunge = e.lunge > 0 ? Math.sin((1 - e.lunge / 0.25) * Math.PI) * 14 : 0;
    c.translate(lunge, e.dead ? (1 - c.globalAlpha) * 10 : 0);
    const s = e.seed, w = Math.sin(t * 6 + s);
    ell(c, 0, 1, e.type === 'boss' ? 54 : e.type === 'ogre' ? 36 : e.type === 'beast' ? 34 : 18, 5, 'rgba(0,0,0,0.4)');

    if (e.type === 'goblin') {
      const b = w * 1.5;
      line(c, -4, -14, -5 + w * 3, 0, 4, '#3b5b2a'); line(c, 4, -14, 5 - w * 3, 0, 4, '#3b5b2a');
      ell(c, 0, -24 + b, 11, 13, '#6fae4a');
      poly(c, [-9, -30 + b, 9, -30 + b, 6, -14 + b, -6, -14 + b], '#7a5a37');
      poly(c, [-5, -45 + b, -18, -52 + b, -6, -38 + b], '#7fc055');
      poly(c, [11, -45 + b, 21, -53 + b, 12, -38 + b], '#7fc055');
      ell(c, 3, -42 + b, 10, 9.5, '#7fc055');
      ell(c, 6.5, -43 + b, 2.3, 2.7, '#fff3b0'); ell(c, 7.2, -43 + b, 1.1, 1.5, '#c40000');
      line(c, 3, -37 + b, 10, -37 + b, 1.5, '#2a1a0a');
      line(c, 6, -30 + b, 13, -27 + b, 4, '#6fae4a');
      line(c, 12, -27 + b, 25, -36 + b, 3.2, '#d5dde0');
    } else if (e.type === 'imp') {
      const hv = Math.sin(t * 3 + s) * 4 - 10, fl = Math.sin(t * 14 + s) * 8;
      poly(c, [-4, -34 + hv, -26, -52 + hv + fl, -22, -28 + hv], '#5a2f82');
      poly(c, [4, -34 + hv, 24, -50 + hv - fl, 20, -26 + hv], '#6a3a96');
      line(c, -5, -18 + hv, -16, -6 + hv + Math.sin(t * 5 + s) * 4, 3, '#8a4bbf');
      ell(c, 0, -28 + hv, 10, 12, '#8a4bbf');
      ell(c, 3, -44 + hv, 9, 8.5, '#9c5cd1');
      poly(c, [-2, -50 + hv, -6, -62 + hv, 2, -52 + hv], '#e9dfc7'); poly(c, [8, -50 + hv, 13, -61 + hv, 11, -50 + hv], '#e9dfc7');
      ell(c, 7, -44 + hv, 2.4, 2.4, '#ffe45c'); ell(c, 7.4, -44 + hv, 1, 1.4, '#400');
      line(c, 7, -22 + hv, 15, -20 + hv, 3, '#8a4bbf');
      glow(c, 7, -44 + hv, 14, '#ffe45c', 0.35);
    } else if (e.type === 'beast') {
      const g = w * 4;
      line(c, -18, -14, -20 + g, 0, 6, '#4b2c17'); line(c, -8, -14, -6 - g, 0, 6, '#5c3820');
      line(c, 14, -14, 16 - g, 0, 6, '#4b2c17'); line(c, 24, -14, 26 + g, 0, 6, '#5c3820');
      ell(c, -2, -28, 31, 19, '#7a4a2a'); ell(c, -16, -30, 16, 17, '#6b3f22');
      for (let i = -3; i <= 2; i++) poly(c, [i * 9, -44, i * 9 + 5, -56 - (i % 2) * 3, i * 9 + 10, -44], '#3d2412');
      ell(c, 30, -30, 15, 13, '#8a5530'); ell(c, 41, -26, 8, 6.5, '#a8744a');
      ell(c, 44, -26, 1.4, 1.8, '#2a1608');
      c.beginPath(); c.moveTo(27, -40); c.quadraticCurveTo(34, -62, 50, -54); c.lineWidth = 4.5; c.strokeStyle = '#efe6d2'; c.lineCap = 'round'; c.stroke();
      line(c, 40, -20, 46, -12, 3, '#efe6d2');
      ell(c, 33, -34, 2.5, 2.8, '#fff0b0'); ell(c, 33.6, -34, 1.2, 1.6, '#c00');
    } else if (e.type === 'ogre') {
      const g = w * 3;
      line(c, -10, -34, -12 + g, 0, 13, '#4a6247'); line(c, 10, -34, 12 - g, 0, 13, '#55704f');
      ell(c, 0, -62, 30, 34, '#5f7a5a'); ell(c, 5, -56, 19, 22, '#7e9a72');
      poly(c, [-26, -76, 4, -82, 0, -50, -26, -52], '#4b3a28');
      line(c, -22, -76, -34, -50, 12, '#5f7a5a');
      ell(c, 6, -104, 15, 13, '#6c8a62');
      ell(c, 11, -106, 3, 3.2, '#ffe45c'); ell(c, 11.6, -106, 1.3, 1.8, '#300');
      line(c, 9, -98, 22, -102, 3, '#2a1a0a');
      poly(c, [14, -98, 18, -90, 11, -96], '#efe6d2'); poly(c, [3, -98, 5, -90, 0, -96], '#efe6d2');
      line(c, 22, -78, 36, -56, 12, '#5f7a5a');
      const sw = e.lunge > 0 ? -0.3 : 0;
      line(c, 36, -56, 50 + sw * 30, -112 + sw * 10, 11, '#6b4a2b');
      for (let i = 0; i < 4; i++) poly(c, [46 + i * 1, -96 - i * 7, 56, -98 - i * 7, 47, -90 - i * 7], '#9aa5aa');
    } else {
      // jefe: guardián de la zona
      const g = Math.sin(t * 2 + s) * 3;
      for (const k of [-1, 1]) poly(c, [k * 8, 0, k * 40 + k * 6, -4, k * 30, -34, k * 14, -30], z.bark);
      c.beginPath(); c.moveTo(-36, -4); c.bezierCurveTo(-30, -70, -40, -110, -24, -152); c.lineTo(24, -152);
      c.bezierCurveTo(40, -110, 30, -70, 36, -4); c.closePath();
      const bg = c.createLinearGradient(-36, 0, 36, 0); bg.addColorStop(0, z.bark); bg.addColorStop(0.5, '#6a4a30'); bg.addColorStop(1, z.bark);
      c.fillStyle = bg; c.fill();
      for (let i = 0; i < 6; i++) line(c, -22 + i * 9, -20 - (i % 3) * 18, -20 + i * 9 + 3, -48 - (i % 3) * 22, 2, 'rgba(0,0,0,0.3)');
      const gc = z.glow[0];
      glow(c, -9, -112, 20, gc, 0.55); glow(c, 13, -112, 20, gc, 0.55);
      poly(c, [-17, -116, 1, -110, -6, -104, -16, -108], '#0b0f0f'); poly(c, [5, -110, 22, -117, 19, -108, 8, -103], '#0b0f0f');
      ell(c, -8, -111, 5.5, 3.6, gc, 0.25); ell(c, 14, -112, 5.5, 3.6, gc, -0.25);
      poly(c, [-14, -86, 18, -86, 12, -78, 8, -84, 2, -76, -4, -84, -10, -78], '#090c0c');
      for (const k of [-1, 1]) {
        const bx = k * 22, by = -152;
        line(c, bx, by, bx + k * 30, by - 24 + g, 8, z.bark); line(c, bx + k * 30, by - 24 + g, bx + k * 52, by - 20 + g, 5, z.bark);
        ell(c, bx + k * 34, by - 30 + g, 14, 9, z.leaf); ell(c, bx + k * 54, by - 24 + g, 10, 7, z.leaf);
      }
      ell(c, 0, -156, 22, 12, z.leaf);
      line(c, 28, -112, 62, -84 + g, 12, z.bark); line(c, 62, -84 + g, 74, -62 + g, 8, z.bark);
      for (let i = -1; i <= 1; i++) line(c, 74, -62 + g, 82 + i * 3, -48 + g + i * 6, 3.5, '#2b1d10');
      line(c, -30, -100, -58, -70 - g, 11, z.bark);
    }
    if (e.flash > 0) {
      const hh = e.h;
      ell(c, 0, -hh * 0.45, hh * 0.32 + 6, hh * 0.5, 'rgba(255,255,255,0.45)');
    }
    c.restore();
  }

  window.Art = { ZONES, zoneInfo, zoneName, bossName, makeLayer, drawHero, drawEnemy, glow, mulberry };
})();
