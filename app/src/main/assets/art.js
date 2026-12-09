'use strict';
/* Pixel art de Sendero del Errante.
   Todo se dibuja por código, pixel a pixel, en un búfer de baja resolución (coordenadas "lo")
   que game.js amplía sin suavizar. Los sprites miran a la derecha; los enemigos se voltean. */
(function () {
  const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5];
  const bay = (x, y) => (BAYER[((y & 3) << 2) | (x & 3)] + 0.5) / 16;
  const rgb = h => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
  const hx = a => '#' + a.map(v => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0')).join('');
  const mixc = (a, b, t) => { const A = rgb(a), B = rgb(b); return hx(A.map((v, i) => v + (B[i] - v) * t)); };
  function rngf(a) {
    return function () {
      a |= 0; a = (a + 0x6D2B79F5) | 0;
      let t = Math.imul(a ^ (a >>> 15), 1 | a);
      t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  /* ---------- primitivas de píxel ---------- */
  function R(c, x, y, w, h, col) { c.fillStyle = col; c.fillRect(Math.round(x), Math.round(y), w, h); }
  function E(c, cx, cy, rx, ry, col) {
    c.fillStyle = col; cx = Math.round(cx); cy = Math.round(cy);
    const Y = Math.max(0, Math.round(ry));
    for (let y = -Y; y <= Y; y++) {
      const w = Math.round(rx * Math.sqrt(Math.max(0, 1 - (y * y) / (ry * ry + 0.25))));
      c.fillRect(cx - w, cy + y, w * 2 + 1, 1);
    }
  }
  function L(c, x0, y0, x1, y1, col, th) {
    th = th || 1; x0 = Math.round(x0); y0 = Math.round(y0); x1 = Math.round(x1); y1 = Math.round(y1);
    c.fillStyle = col;
    const dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
    let err = dx + dy, g = 0;
    for (;;) {
      c.fillRect(x0 - (th >> 1), y0 - (th >> 1), th, th);
      if ((x0 === x1 && y0 === y1) || ++g > 400) break;
      const e2 = 2 * err;
      if (e2 >= dy) { err += dy; x0 += sx; }
      if (e2 <= dx) { err += dx; y0 += sy; }
    }
  }
  function P(c, pts, col) {
    c.fillStyle = col;
    let mn = 1e9, mx = -1e9; const n = pts.length / 2;
    for (let i = 1; i < pts.length; i += 2) { mn = Math.min(mn, pts[i]); mx = Math.max(mx, pts[i]); }
    mn = Math.round(mn); mx = Math.round(mx);
    for (let y = mn; y <= mx; y++) {
      const yy = y + 0.5, xs = [];
      for (let i = 0; i < n; i++) {
        const j = (i + 1) % n, x0 = pts[i * 2], y0 = pts[i * 2 + 1], x1 = pts[j * 2], y1 = pts[j * 2 + 1];
        if ((y0 <= yy && y1 > yy) || (y1 <= yy && y0 > yy)) xs.push(x0 + (yy - y0) / (y1 - y0) * (x1 - x0));
      }
      xs.sort((a, b) => a - b);
      for (let k = 0; k + 1 < xs.length; k += 2) { const a = Math.round(xs[k]), b = Math.round(xs[k + 1]); c.fillRect(a, y, Math.max(1, b - a), 1); }
    }
  }
  function ringPx(c, cx, cy, r, col, size) {
    c.fillStyle = col; const n = Math.max(12, Math.round(r * 6));
    for (let i = 0; i < n; i++) { const a = i / n * 6.2832; c.fillRect(Math.round(cx + Math.cos(a) * r), Math.round(cy + Math.sin(a) * r), size || 1, size || 1); }
  }
  function ditherRect(c, x, y, w, h, col, dens, grad) {
    c.fillStyle = col;
    for (let j = 0; j < h; j++) {
      const d = grad ? dens * (grad > 0 ? j / h : 1 - j / h) : dens;
      for (let i = 0; i < w; i++) if (bay(x + i, y + j) < d) c.fillRect(x + i, y + j, 1, 1);
    }
  }
  function ditherDisc(c, cx, cy, rad, col, dens) {
    c.fillStyle = col;
    for (let y = -Math.ceil(rad); y <= rad; y++) for (let x = -Math.ceil(rad); x <= rad; x++) {
      const d = Math.hypot(x, y); if (d > rad) continue;
      if (bay(cx + x, cy + y) < dens * (1 - d / rad)) c.fillRect(cx + x, cy + y, 1, 1);
    }
  }

  /* ---------- zonas ---------- */
  const ZONES = [
    { name: 'Bosque Sombrío', boss: 'Coloso de Roca', style: 'forest', bossKind: 'boulder',
      sky: ['#08141c', '#17383f'], moon: '#d9f3ff', far: '#0f2d36', far2: '#1a4650', mid: '#0a2027', mid2: '#14363f', near: '#061015',
      gnd: ['#3d5650', '#2a3d3d', '#192a2c'], glow: ['#7be0ff', '#b583ff', '#7bffb0'], mist: '#2c6a6a', bark: '#6a4a2e', bark2: '#432b18', leaf: '#2f7a43', leaf2: '#5cb866' },
    { name: 'Ruinas Olvidadas', boss: 'Centinela de Ceniza', style: 'ruins', bossKind: 'golem',
      sky: ['#150f1f', '#3a2848'], moon: '#ffb067', far: '#251a34', far2: '#38294d', mid: '#1a1226', mid2: '#2c1f3c', near: '#0f0a17',
      gnd: ['#51485a', '#383140', '#241f2b'], glow: ['#ffb067', '#ff7a7a', '#ffd36b'], mist: '#5a3a6a', bark: '#6f6a7d', bark2: '#464252', leaf: '#8a5b3a', leaf2: '#c0863f' },
    { name: 'Pantano Maldito', boss: 'Reina del Lodazal', style: 'swamp', bossKind: 'treant',
      sky: ['#0b190b', '#2b4720'], moon: '#e6ff9a', far: '#18290f', far2: '#27421a', mid: '#101f0a', mid2: '#1d3411', near: '#091407',
      gnd: ['#4b6137', '#33442a', '#1f2b18'], glow: ['#c6ff6b', '#6bffc2', '#fff56b'], mist: '#4a7a2a', bark: '#4f5a33', bark2: '#2f381d', leaf: '#5f8a2a', leaf2: '#9bcc42' },
    { name: 'Cumbre Helada', boss: 'Rey de Escarcha', style: 'pine', bossKind: 'golem',
      sky: ['#0b1530', '#2b4a74'], moon: '#ffffff', far: '#1c3452', far2: '#2f5780', mid: '#142a44', mid2: '#244766', near: '#0b1a2e',
      gnd: ['#7e97b2', '#566d88', '#384b63'], glow: ['#9ee8ff', '#ffffff', '#a9b8ff'], mist: '#8fb4d8', bark: '#5b7087', bark2: '#3a4b5e', leaf: '#9fd0e8', leaf2: '#eefaff' },
  ];
  const zoneIdx = z => (z - 1) % ZONES.length;
  const zoneInfo = z => ZONES[zoneIdx(z)];
  function zoneName(z) { const b = zoneInfo(z).name, c = Math.floor((z - 1) / ZONES.length); return c > 0 ? b + ' · Ciclo ' + (c + 1) : b; }
  const bossName = z => zoneInfo(z).boss;

  /* ---------- fondos por capas ---------- */
  const LAYW = 384;
  let DIM = { w: 200, h: 160, gy: 120 }, CACHE = {};
  function setSize(w, h, gy) { if (DIM.w !== w || DIM.h !== h || DIM.gy !== gy) { DIM = { w, h, gy }; CACHE = {}; } }
  function cv(w, h) { const c = document.createElement('canvas'); c.width = w; c.height = h; const g = c.getContext('2d'); g.imageSmoothingEnabled = false; return [c, g]; }
  function wr(x, rad, fn) { for (const dx of [-LAYW, 0, LAYW]) if (x + dx + rad > 0 && x + dx - rad < LAYW) fn(x + dx); }

  function orb(g, x, y, col) {
    ditherDisc(g, x, y, 6, col, 0.5);
    R(g, x - 1, y, 3, 1, col); R(g, x, y - 1, 1, 3, col); R(g, x, y, 1, 1, '#ffffff');
  }
  function vine(g, x, y, len, col, r) {
    let px = x;
    for (let i = 0; i < len; i++) { if (i % 5 === 0) px += Math.round((r() - 0.5) * 2); R(g, px, y + i, 1, 1, col); }
    R(g, px - 1, y + len, 3, 1, col);
  }

  function trunk(g, x, base, w, top, col, hi, lean) {
    P(g, [x - w / 2, base, x - w / 3 + lean, top, x + w / 3 + lean, top, x + w / 2, base], col);
    L(g, x - w / 3 + lean + 1, top + 2, x - w / 2 + 2, base - 1, hi, 1);
  }
  function blob(g, x, y, rx, ry, col, hi) { E(g, x, y, rx, ry, hi); E(g, x + 1, y + 2, rx - 1, ry - 1, col); }

  function ceiling(g, col, hi, base, amp, ph) {
    for (let x = 0; x < LAYW; x++) {
      const h = Math.round(base + amp * Math.sin(x * 0.07 + ph) + amp * 0.6 * Math.sin(x * 0.19 + ph * 2) + amp * 0.4 * Math.sin(x * 0.43));
      R(g, x, 0, 1, h, col); R(g, x, h - 1, 1, 1, hi);
    }
  }
  function farLayer(z, k, r, gy) {
    const [c, g] = cv(LAYW, gy);
    for (let i = 0; i < 3; i++) {                       // haces de luz
      const x = r() * LAYW, w = 9 + r() * 9;
      wr(x, w + 80, xx => { for (let y = 4; y < gy * 0.86; y++) ditherRect(g, Math.round(xx + y * 0.35), y, Math.round(w), 1, mixc(z.sky[1], z.moon, 0.2), 0.13); });
    }
    if (z.style === 'ruins') {
      for (let i = 0; i < 9; i++) {
        const x = i * (LAYW / 9) + r() * 14, w = 7 + r() * 4, top = gy * (0.28 + r() * 0.32), broken = r() < 0.5;
        wr(x, 20, xx => {
          R(g, xx - w / 2, top, w, gy - top, z.far);
          R(g, xx - w / 2 + 1, top, 1, gy - top, z.far2);
          if (!broken) { R(g, xx - w / 2 - 2, top - 3, w + 4, 3, z.far); R(g, xx - w / 2 - 2, top - 3, w + 4, 1, z.far2); }
          else P(g, [xx - w / 2, top, xx - 1, top - 4, xx + 1, top - 1, xx + w / 2, top - 6, xx + w / 2, top], z.far);
        });
        if (r() < 0.45) wr(x, 40, xx => { for (let a = 0; a <= 12; a++) { const t = a / 12 * Math.PI; R(g, xx + 6 + Math.round(a * 2.4) - 0, Math.round(top - 3 - Math.sin(t) * 8), 2, 2, z.far); } });
      }
    } else if (z.style === 'pine') {
      for (let i = 0; i < 18; i++) {
        const x = i * (LAYW / 18) + r() * 8, h = 36 + r() * 34, w = 12 + r() * 6;
        wr(x, w, xx => {
          for (let t = 0; t < 4; t++) {
            const ty = gy - h + t * (h / 4.4), tw = w * (0.45 + t * 0.2);
            P(g, [xx, ty - 2, xx - tw, ty + h / 3.4, xx + tw, ty + h / 3.4], z.far);
            L(g, xx - 1, ty, xx - tw + 2, ty + h / 3.4 - 1, z.far2, 1);
          }
          R(g, xx - 1, gy - 6, 3, 6, z.far);
        });
      }
    } else {
      const n = z.style === 'swamp' ? 16 : 14;
      for (let i = 0; i < n; i++) {
        const x = i * (LAYW / n) + r() * 10, w = 4 + r() * 5, top = 18 + r() * 40, lean = z.style === 'swamp' ? Math.round((r() - 0.5) * 8) : 0;
        wr(x, 40, xx => {
          trunk(g, xx, gy, w, top, z.far, z.far2, lean);
          for (let b = 0; b < 3; b++) blob(g, xx + (r() - 0.5) * 20 + lean, top + b * 3 + r() * 6, 9 + r() * 7, 5 + r() * 4, z.far, z.far2);
        });
      }
    }
    if (z.style === 'forest' || z.style === 'swamp') ceiling(g, z.far, z.far2, 14, 5, k);
    ditherRect(g, 0, gy - 30, LAYW, 30, z.mist, 0.55, 1);   // bruma al pie
    return c;
  }

  function midLayer(z, k, r, gy) {
    const [c, g] = cv(LAYW, gy);
    if (z.style === 'ruins') {
      for (let i = 0; i < 6; i++) {
        const x = i * (LAYW / 6) + r() * 22, w = 13 + r() * 5, top = gy * (0.2 + r() * 0.3), broken = r() < 0.5;
        wr(x, 30, xx => {
          R(g, xx - w / 2, top, w, gy - top, z.mid); R(g, xx - w / 2, top, 2, gy - top, z.mid2);
          for (let y = top + 6; y < gy; y += 9) R(g, xx - w / 2 + 3, y, w - 4, 1, z.near);
          if (!broken) { R(g, xx - w / 2 - 3, top - 4, w + 6, 4, z.mid); R(g, xx - w / 2 - 3, top - 4, w + 6, 1, z.mid2); }
          else P(g, [xx - w / 2, top, xx - 2, top - 6, xx + 2, top - 2, xx + w / 2, top - 8, xx + w / 2, top], z.mid);
          R(g, xx - w / 2 - 4, gy - 5, w + 8, 5, z.mid); R(g, xx - w / 2 - 4, gy - 5, w + 8, 1, z.mid2);
        });
        if (r() < 0.6) wr(x, 12, xx => { const hy = top + 4 + r() * 6; L(g, xx + w / 2, hy, xx + w / 2, hy + 18 + r() * 14, z.near, 1); });
      }
    } else if (z.style === 'pine') {
      for (let i = 0; i < 9; i++) {
        const x = i * (LAYW / 9) + r() * 16, h = 70 + r() * 40, w = 20 + r() * 8;
        wr(x, w + 8, xx => {
          for (let t = 0; t < 5; t++) {
            const ty = gy - h + t * (h / 5.4), tw = w * (0.4 + t * 0.19);
            P(g, [xx, ty - 3, xx - tw, ty + h / 4, xx + tw, ty + h / 4], z.mid);
            L(g, xx - 1, ty - 1, xx - tw + 2, ty + h / 4 - 1, z.mid2, 1);
            P(g, [xx, ty - 3, xx - tw * 0.42, ty + h / 11, xx + tw * 0.42, ty + h / 11], z.leaf2);
            R(g, xx - 2, ty + h / 11, 5, 1, z.leaf);
          }
          R(g, xx - 2, gy - 8, 5, 8, z.bark2);
        });
      }
    } else {
      const sw = z.style === 'swamp';
      for (let i = 0; i < 7; i++) {
        const x = i * (LAYW / 7) + r() * 18, w = 11 + r() * 6, top = 6 + r() * 28, lean = sw ? Math.round((r() - 0.5) * 8) : 0;
        wr(x, 50, xx => {
          trunk(g, xx, gy, w, top, z.mid, z.mid2, lean);
          for (let b = 1; b < 4; b++) L(g, xx - w / 2 + b * 3 + lean * 0.4, top + 10, xx - w / 2 + b * 3 + (b % 2 ? 1 : -1), gy - 4, z.near, 1);
          P(g, [xx - w / 2 - 5, gy, xx - w / 2 + 1, gy - 12, xx - w / 2 + 3, gy], z.mid);
          P(g, [xx + w / 2 + 5, gy, xx + w / 2 - 1, gy - 12, xx + w / 2 - 3, gy], z.mid);
          for (let b = 0; b < 4; b++) blob(g, xx + (r() - 0.5) * 34 + lean, top + (r() - 0.2) * 12, 14 + r() * 9, 8 + r() * 5, z.mid, z.mid2);
          const nv = sw ? 4 : 2;
          for (let v = 0; v < nv; v++) vine(g, xx + (r() - 0.5) * 36, top + 8, 14 + r() * 26, sw ? z.leaf : z.near, r);
        });
      }
    }
    if (z.style === 'forest' || z.style === 'swamp') ceiling(g, z.mid, z.mid2, 10, 6, k + 2);
    for (let i = 0; i < 8; i++) { const x = Math.round(r() * LAYW), y = Math.round(gy * (0.3 + r() * 0.5)); wr(x, 8, xx => orb(g, xx, y, z.glow[i % 3])); }
    ditherRect(g, 0, gy - 22, LAYW, 22, z.mist, 0.45, 1);
    return c;
  }

  function nearLayer(z, k, r, gy) {
    const [c, g] = cv(LAYW, gy + 2);
    const n = 30;
    for (let i = 0; i < n; i++) {
      const x = Math.round(i * (LAYW / n) + r() * 8), kind = r(), s = 0.8 + r() * 0.8;
      wr(x, 14, xx => {
        const y = gy;
        if (z.style === 'pine') {
          if (kind < 0.4) { E(g, xx, y, 8 * s, 3, z.leaf2); E(g, xx - 1, y - 1, 6 * s, 2, '#ffffff'); }
          else if (kind < 0.7) { P(g, [xx, y - 10 * s, xx - 3, y, xx + 3, y], z.glow[0]); P(g, [xx, y - 10 * s, xx - 1, y, xx + 1, y], '#ffffff'); }
          else { E(g, xx, y - 1, 5, 3, z.mid2); E(g, xx, y - 2, 4, 2, z.leaf2); }
        } else if (z.style === 'ruins') {
          if (kind < 0.5) { R(g, xx - 5, y - 4, 10, 4, z.far2); R(g, xx - 5, y - 4, 10, 1, z.gnd[0]); R(g, xx + 2, y - 7, 5, 3, z.mid2); }
          else if (kind < 0.8) { E(g, xx, y - 1, 6, 3, z.far2); E(g, xx - 1, y - 2, 4, 1, z.gnd[0]); }
          else { R(g, xx - 2, y - 4, 5, 4, '#d8cfc0'); R(g, xx - 1, y - 3, 1, 1, '#1a1020'); R(g, xx + 1, y - 3, 1, 1, '#1a1020'); R(g, xx - 1, y - 1, 3, 1, '#a89f90'); }
        } else if (z.style === 'swamp') {
          if (kind < 0.5) { for (let b = -2; b <= 2; b++) L(g, xx, y, xx + b * 2, y - 9 - (2 - Math.abs(b)) * 2, z.leaf, 1); R(g, xx + 2, y - 14, 2, 5, '#7a4a26'); }
          else if (kind < 0.8) { E(g, xx, y, 7, 2, z.leaf2); E(g, xx, y - 1, 6, 1, z.leaf); }
          else { orb(g, xx, y - 9, z.glow[0]); R(g, xx, y - 6, 1, 6, z.leaf); }
        } else {
          if (kind < 0.35) {                              // seta luminosa
            const col = z.glow[i % 3], h = Math.round(5 * s);
            ditherDisc(g, xx, y - h, 8, col, 0.5);
            R(g, xx - 1, y - h, 2, h, '#d8dcc8'); E(g, xx, y - h, Math.round(4 * s), 2, col); R(g, xx - 1, y - h - 1, 2, 1, '#ffffff');
          } else if (kind < 0.75) { for (let b = -3; b <= 3; b++) L(g, xx, y, xx + b * 2, y - 7 - (3 - Math.abs(b)) * 2, z.leaf, 1); L(g, xx, y, xx + 1, y - 12, z.leaf2, 1); }
          else { E(g, xx, y - 1, 7, 3, z.mid2); E(g, xx - 1, y - 2, 5, 2, z.far2); }
        }
      });
    }
    return c;
  }

  function groundTile(z, r, h) {
    const W = 96, [c, g] = cv(W, h);
    R(g, 0, 0, W, h, z.gnd[2]);
    let y = 0, row = 0;
    while (y < h) {
      const rh = 8 + (row % 2) * 2; let x = -((row * 11) % 24);
      let guard = 0;
      while (x < W && guard++ < 20) {
        const sw = 14 + Math.floor(r() * 10);
        const ex = Math.min(x + sw, W + 30);
        for (const off of [0, -W, W]) {
          const sx = x + off, w = ex - x;
          if (sx + w <= 0 || sx >= W) continue;
          R(g, sx + 1, y + 1, w - 2, rh - 2, z.gnd[1]);
          R(g, sx + 1, y + 1, w - 2, 1, z.gnd[0]);
          R(g, sx + 1, y + 1, 1, rh - 3, z.gnd[0]);
          if (r() < 0.5) R(g, sx + 3 + Math.floor(r() * (w - 8)), y + 3 + Math.floor(r() * (rh - 5)), 1, 1, z.gnd[2]);
        }
        x = ex;
      }
      y += rh; row++;
    }
    return c;
  }

  function buildLayers(k) {
    const z = ZONES[k], { w: LW, h: LH, gy } = DIM, r = rngf(k * 977 + 5), out = {};
    { // cielo con tramado
      const [c, g] = cv(LW, gy + 1), id = g.createImageData(LW, gy + 1), d = new Uint32Array(id.data.buffer);
      const N = 6, ramp = [];
      for (let i = 0; i < N; i++) { const q = rgb(mixc(z.sky[0], z.sky[1], i / (N - 1))); ramp.push((0xFF000000 | (q[2] << 16) | (q[1] << 8) | q[0]) >>> 0); }
      for (let y = 0; y <= gy; y++) {
        const t = Math.min(1, y / gy) * (N - 1), i = Math.min(N - 2, Math.floor(t)), f = t - i;
        for (let x = 0; x < LW; x++) d[y * LW + x] = f > bay(x, y) ? ramp[i + 1] : ramp[i];
      }
      g.putImageData(id, 0, 0);
      for (let i = 0; i < 30; i++) R(g, Math.floor(r() * LW), Math.floor(r() * gy * 0.55), 1, 1, r() < 0.3 ? '#ffffff' : mixc(z.sky[1], z.moon, 0.55));
      const mx = Math.round(LW * 0.74), my = Math.round(gy * 0.21), mr = Math.max(7, Math.round(gy * 0.07));
      ditherDisc(g, mx, my, mr * 2.4, mixc(z.sky[0], z.moon, 0.3), 0.3);
      ditherDisc(g, mx, my, mr * 1.7, mixc(z.sky[0], z.moon, 0.5), 0.45);
      E(g, mx, my, mr, mr, z.moon);
      const cr = mixc(z.moon, z.sky[1], 0.25);
      E(g, mx - 2, my - 1, 2, 2, cr); E(g, mx + 3, my + 2, 1, 1, cr); R(g, mx + 1, my - 4, 2, 1, cr);
      out.sky = c;
    }
    out.far = farLayer(z, k, r, gy);
    out.mid = midLayer(z, k, r, gy);
    out.near = nearLayer(z, k, r, gy);
    out.gnd = groundTile(z, r, LH - gy + 2);
    return out;
  }
  function layersFor(zone) { const k = zoneIdx(zone); if (!CACHE[k]) CACHE[k] = buildLayers(k); return CACHE[k]; }

  function tileX(dst, img, off, y) {
    const w = img.width; let x = -(((off % w) + w) % w);
    for (; x < DIM.w; x += w) dst.drawImage(img, x, y);
  }
  /* ---------- sala del jefe: arcos de piedra y piso de tablero ---------- */
  function buildArena() {
    const { w: LW, h: LH, gy } = DIM, out = {};
    {
      const [c, g] = cv(LW, gy + 1), id = g.createImageData(LW, gy + 1), d = new Uint32Array(id.data.buffer);
      const N = 7, ramp = [];
      for (let i = 0; i < N; i++) ramp.push(u32(mixc('#1b0c1a', '#93544a', i / (N - 1))));
      for (let y = 0; y <= gy; y++) {
        const t = Math.min(1, y / gy) * (N - 1), i = Math.min(N - 2, Math.floor(t)), f = t - i;
        for (let x = 0; x < LW; x++) d[y * LW + x] = f > bay(x, y) ? ramp[i + 1] : ramp[i];
      }
      g.putImageData(id, 0, 0);
      const WALL = '#4b2331', WALL2 = '#63303d', BRK = '#35172a', TRIM = '#c9aa70', TRIM2 = '#8a6c3e', DARK = '#1a0b17', wy = Math.round(gy * 0.3);
      R(g, 0, wy, LW, gy - wy, WALL);
      for (let y = wy, row = 0; y < gy; y += 7, row++) { R(g, 0, y, LW, 1, BRK); for (let x = (row & 1) * 6; x < LW; x += 12) R(g, x, y, 1, 7, BRK); }
      ditherRect(g, 0, wy, LW, gy - wy, WALL2, 0.25);
      for (const f of [0.28, 0.5, 0.72]) {                 // arcos del fondo
        const cx = Math.round(LW * f), aw = 14, top = wy + 14;
        E(g, cx, top + aw, aw + 3, aw + 3, TRIM); R(g, cx - aw - 3, top + aw, aw * 2 + 7, gy - top - aw, TRIM);
        E(g, cx, top + aw, aw, aw, DARK); R(g, cx - aw, top + aw, aw * 2 + 1, gy - top - aw, DARK);
        ditherRect(g, cx - aw, gy - 22, aw * 2 + 1, 22, '#b0604f', 0.55, 1);
      }
      for (const px of [0, LW - 20]) {                      // pilares laterales con ventana
        R(g, px, 0, 20, gy, '#7a3e40'); ditherRect(g, px, 0, 20, gy, '#8e4b49', 0.3);
        for (let y = 6; y < gy; y += 8) R(g, px, y, 20, 1, '#5a2a33');
        R(g, px + (px === 0 ? 18 : 0), 0, 2, gy, TRIM); R(g, px - 2, wy - 6, 24, 6, TRIM); R(g, px - 2, wy - 6, 24, 1, '#e6cf98'); R(g, px - 2, gy - 7, 24, 7, TRIM2);
        E(g, px + 10, 32, 5, 5, DARK); R(g, px + 5, 32, 11, 22, DARK); R(g, px + 4, 54, 13, 2, TRIM);
      }
      for (let i = 0; i <= 70; i++) {                       // bóveda
        const ang = Math.PI * i / 70, xx = LW / 2 - Math.cos(ang) * (LW / 2 - 14), yy = wy - 4 - Math.sin(ang) * wy * 0.78;
        R(g, xx - 1, yy, 3, 3, TRIM); R(g, xx, yy + 3, 2, 2, '#5a2a33');
      }
      out.sky = c;
    }
    {
      const h = LH - gy + 2, [c, g] = cv(LW, h); let y = 0, j = 0;
      while (y < h) {
        const rh = 4 + j, tw = 9 + j * 4;
        for (let i = -22; i <= 22; i++) {
          const x = Math.round(LW / 2 + i * tw - tw / 2); if (x + tw < 0 || x > LW) continue;
          const lt = ((i + j) & 1) === 1;
          R(g, x, y, tw, rh, lt ? '#a89a82' : '#6b5a4b'); R(g, x, y, tw, 1, lt ? '#c9bda4' : '#85725f'); R(g, x, y, 1, rh, '#3a2e28');
        }
        R(g, 0, y + rh - 1, LW, 1, '#3a2e28'); y += rh; j++;
      }
      ditherRect(g, 0, 0, LW, 12, '#8e5148', 0.5, -1);
      out.gnd = c;
    }
    return out;
  }
  function drawArena(dst) {
    const L = CACHE.arena || (CACHE.arena = buildArena()), gy = DIM.gy;
    dst.drawImage(L.sky, 0, 0); dst.drawImage(L.gnd, 0, gy);
    ditherRect(dst, 0, gy - 8, DIM.w, 10, '#c0786a', 0.35, 1);
  }
  const hasArena = z => zoneIdx(z) === 0;

  function drawBackground(dst, zone, scroll, t, arena) {
    if (arena) { dst.imageSmoothingEnabled = false; drawArena(dst); return; }
    const L = layersFor(zone), z = zoneInfo(zone), gy = DIM.gy;
    dst.imageSmoothingEnabled = false;
    dst.drawImage(L.sky, 0, 0);
    tileX(dst, L.far, Math.floor(scroll * 0.12), 0);
    tileX(dst, L.mid, Math.floor(scroll * 0.35), 0);
    tileX(dst, L.gnd, Math.floor(scroll), gy);
    R(dst, 0, gy, DIM.w, 1, z.gnd[0]);
    tileX(dst, L.near, Math.floor(scroll), 0);
    ditherRect(dst, 0, gy - 10, DIM.w, 12, z.mist, 0.3, 1);
  }

  /* ---------- sprites ---------- */
  const TW = 190, TH = 150, OX = 95, OY = 136;
  const [T, tc] = cv(TW, TH), [S, sc] = cv(TW, TH);
  function withSprite(dst, x, y, o, fn) {
    tc.clearRect(0, 0, TW, TH); fn(tc, OX + (o.lx || 0), OY);
    if (o.flash) { tc.globalCompositeOperation = 'source-atop'; tc.fillStyle = o.flash; tc.fillRect(0, 0, TW, TH); tc.globalCompositeOperation = 'source-over'; }
    sc.globalCompositeOperation = 'source-over'; sc.clearRect(0, 0, TW, TH); sc.drawImage(T, 0, 0);
    sc.globalCompositeOperation = 'source-in'; sc.fillStyle = o.outline || '#090c12'; sc.fillRect(0, 0, TW, TH);
    dst.save(); dst.imageSmoothingEnabled = false;
    if (o.alpha != null) dst.globalAlpha = o.alpha;
    dst.translate(Math.round(x), Math.round(y));
    if (o.flip) dst.scale(-1, 1);
    if (o.rot) dst.rotate(o.rot);
    for (const q of [[1, 0], [-1, 0], [0, 1], [0, -1]]) dst.drawImage(S, -OX + q[0], -OY + q[1]);
    dst.drawImage(T, -OX, -OY);
    dst.restore();
  }
  function shadow(dst, x, y, w) { dst.fillStyle = 'rgba(0,0,0,0.38)'; dst.fillRect(Math.round(x - w), Math.round(y), w * 2, 1); dst.fillRect(Math.round(x - w + 2), Math.round(y - 1), w * 2 - 4, 1); dst.fillRect(Math.round(x - w + 2), Math.round(y + 1), w * 2 - 4, 1); }

  /* --- héroe --- */
  const H = { hood: '#2f5f8f', hood2: '#1f4064', hood3: '#4f8cc0', skin: '#f2cba3', skin2: '#d3a07a', hair: '#7a4626', cloak: '#2b5480', cloak2: '#1a3556', cloakHi: '#4580b4',
    arm: '#8a9bab', arm2: '#5a6a7a', armHi: '#c3d1dc', belt: '#6b4423', gold: '#e6b84c', pants: '#303a48', pants2: '#1f2732', boot: '#5a3a22', boot2: '#35210f', blade: '#f2fbff', glow: '#5cb8ff' };
  function hero(c, X, Y, o) {
    const t = o.t, walking = o.walking, ph = walking ? Math.sin(t * 10) : 0;
    const bob = walking ? Math.round(Math.abs(Math.sin(t * 10))) : Math.round(Math.sin(t * 2.2) * 0.5 + 0.5);
    const lA = Math.round(ph * 3), fl = Math.round(Math.sin(t * (walking ? 10 : 2.4)) * (walking ? 2 : 1));
    // piernas
    L(c, X - 2, Y - 12 - bob, X - 3 + lA, Y - 2, H.pants2, 3); R(c, X - 6 + lA, Y - 2, 6, 2, H.boot2);
    L(c, X + 2, Y - 12 - bob, X + 3 - lA, Y - 2, H.pants, 3); R(c, X - lA, Y - 2, 6, 2, H.boot); R(c, X - lA, Y - 2, 6, 1, '#7a5233');
    // capa
    P(c, [X - 3, Y - 27 - bob, X - 6, Y - 30 - bob, X - 15 + fl, Y - 6, X - 10 + fl, Y - 1, X - 4, Y - 5, X + 1, Y - 14 - bob], H.cloak);
    P(c, [X - 5, Y - 24 - bob, X - 14 + fl, Y - 7, X - 10 + fl, Y - 2, X - 4, Y - 6], H.cloak2);
    L(c, X - 15 + fl, Y - 6, X - 10 + fl, Y - 1, H.cloakHi, 1); L(c, X - 6, Y - 29 - bob, X - 12 + fl, Y - 12, H.cloakHi, 1);
    // torso
    E(c, X, Y - 19 - bob, 6, 8, H.arm2); E(c, X + 1, Y - 20 - bob, 5, 7, H.arm); E(c, X + 2, Y - 22 - bob, 2, 3, H.armHi);
    R(c, X - 6, Y - 13 - bob, 12, 2, H.belt); R(c, X - 1, Y - 13 - bob, 3, 2, H.gold);
    E(c, X - 3, Y - 26 - bob, 4, 2, H.cloakHi);
    // cabeza
    P(c, [X - 3, Y - 37 - bob, X - 11, Y - 31 - bob, X - 6, Y - 27 - bob, X - 2, Y - 28 - bob], H.hood2);
    E(c, X, Y - 31 - bob, 7, 7, H.hood2); E(c, X + 1, Y - 32 - bob, 6, 6, H.hood); E(c, X - 1, Y - 35 - bob, 3, 2, H.hood3);
    E(c, X + 3, Y - 30 - bob, 4, 4, H.skin2); E(c, X + 4, Y - 30 - bob, 3, 3, H.skin);
    L(c, X + 1, Y - 33 - bob, X + 7, Y - 32 - bob, H.hair, 2);
    R(c, X + 5, Y - 30 - bob, 1, 2, '#1a120c'); R(c, X + 5, Y - 31 - bob, 1, 1, '#4fc3ff');
    // brazo y espada
    const sx = X + 3, sy = Y - 24 - bob, lunge = o.swing > 0 ? Math.round(Math.sin((1 - o.swing) * Math.PI) * 5) : 0;
    const hxp = sx + 5 + lunge, hyp = sy + 5;
    const a = o.swing > 0 ? (-1.85 + (1 - o.swing) * 2.7) : (-0.95 + Math.sin(t * 2.2) * 0.05);
    const ex = hxp + Math.cos(a) * 21, ey = hyp + Math.sin(a) * 21;
    L(c, sx, sy, hxp, hyp, H.arm2, 3); R(c, hxp - 1, hyp - 1, 3, 3, H.belt);
    L(c, hxp, hyp, ex, ey, 'rgba(92,184,255,0.30)', 5);
    L(c, hxp, hyp, ex, ey, H.glow, 3); L(c, hxp, hyp, ex, ey, H.blade, 1);
    L(c, hxp - Math.sin(a) * 4, hyp + Math.cos(a) * 4, hxp + Math.sin(a) * 4, hyp - Math.cos(a) * 4, H.gold, 2);
    L(c, hxp, hyp, hxp - Math.cos(a) * 4, hyp - Math.sin(a) * 4, H.belt, 2);
  }
  function drawHero(dst, o) {
    shadow(dst, o.x, o.y, 11);
    const rot = o.dead ? -Math.PI / 2 : 0;
    withSprite(dst, o.x + (o.dead ? 8 : 0), o.y, { rot, flash: o.flash > 0 ? 'rgba(255,60,50,0.55)' : null }, (c, X, Y) => hero(c, X, Y, o));
  }

  /* --- enemigos --- */
  const G1 = { skin: '#72b24c', skin2: '#4b8236', hi: '#9ad468', ear: '#e08fa0', tun: '#94602f', tun2: '#62401f', eye: '#ffe45c', dag: '#dbe4e8' };
  function goblin(c, X, Y, e, t) {
    const w = Math.sin(t * 6 + e.seed), b = Math.round(Math.abs(w)), l = Math.round(w * 2);
    L(c, X - 3, Y - 9 - b, X - 4 + l, Y - 1, G1.skin2, 3); R(c, X - 7 + l, Y - 1, 5, 1, '#3a2412');
    L(c, X + 3, Y - 9 - b, X + 4 - l, Y - 1, G1.skin, 3); R(c, X + 1 - l, Y - 1, 5, 1, '#4a2f18');
    L(c, X - 4, Y - 18 - b, X - 8, Y - 12 - b, G1.skin2, 2);
    E(c, X, Y - 15 - b, 6, 6, G1.tun2); E(c, X + 1, Y - 16 - b, 5, 5, G1.tun); R(c, X - 5, Y - 11 - b, 10, 2, '#3a2412'); R(c, X - 1, Y - 11 - b, 2, 2, '#e6b84c');
    P(c, [X - 4, Y - 26 - b, X - 14, Y - 32 - b, X - 5, Y - 22 - b], G1.skin); P(c, [X - 5, Y - 25 - b, X - 10, Y - 29 - b, X - 5, Y - 23 - b], G1.ear);
    P(c, [X + 6, Y - 26 - b, X + 16, Y - 33 - b, X + 7, Y - 22 - b], G1.skin); P(c, [X + 7, Y - 25 - b, X + 12, Y - 29 - b, X + 7, Y - 23 - b], G1.ear);
    E(c, X + 1, Y - 25 - b, 7, 6, G1.skin2); E(c, X + 2, Y - 26 - b, 6, 5, G1.skin); E(c, X + 1, Y - 28 - b, 3, 2, G1.hi);
    R(c, X + 4, Y - 26 - b, 3, 2, G1.eye); R(c, X + 6, Y - 26 - b, 1, 2, '#b00000'); L(c, X + 3, Y - 28 - b, X + 7, Y - 27 - b, '#1a2a10', 1);
    R(c, X + 8, Y - 24 - b, 2, 2, G1.skin2); L(c, X + 3, Y - 21 - b, X + 8, Y - 21 - b, '#2a1608', 1); R(c, X + 4, Y - 22 - b, 1, 1, '#fff'); R(c, X + 7, Y - 22 - b, 1, 1, '#fff');
    L(c, X + 4, Y - 18 - b, X + 10, Y - 16 - b, G1.skin, 2);
    L(c, X + 10, Y - 16 - b, X + 20, Y - 23 - b, G1.dag, 2); L(c, X + 10, Y - 16 - b, X + 20, Y - 23 - b, '#ffffff', 1); R(c, X + 9, Y - 18 - b, 2, 4, '#6b4423');
  }
  function imp(c, X, Y, e, t) {
    const hv = Math.round(Math.sin(t * 3 + e.seed) * 3) - 8, f = Math.sin(t * 14 + e.seed), fy = Math.round(f * 6);
    P(c, [X - 2, Y - 22 + hv, X - 17, Y - 34 + hv + fy, X - 15, Y - 26 + hv + fy, X - 11, Y - 24 + hv + fy, X - 11, Y - 17 + hv, X - 6, Y - 15 + hv], '#4b2672');
    L(c, X - 3, Y - 21 + hv, X - 16, Y - 33 + hv + fy, '#7b45ad', 1); L(c, X - 3, Y - 20 + hv, X - 11, Y - 17 + hv, '#7b45ad', 1);
    P(c, [X + 3, Y - 22 + hv, X + 18, Y - 33 + hv - fy, X + 16, Y - 25 + hv - fy, X + 12, Y - 23 + hv - fy, X + 12, Y - 16 + hv, X + 7, Y - 14 + hv], '#6a3a96');
    L(c, X + 4, Y - 21 + hv, X + 17, Y - 32 + hv - fy, '#9a63cc', 1);
    L(c, X - 3, Y - 12 + hv, X - 8, Y - 5 + hv + Math.round(Math.sin(t * 5 + e.seed) * 3), '#8a4bbf', 2); P(c, [X - 9, Y - 5 + hv, X - 12, Y - 3 + hv, X - 6, Y - 2 + hv], '#b97ae6');
    E(c, X, Y - 17 + hv, 5, 7, '#7a3fae'); E(c, X + 1, Y - 18 + hv, 4, 6, '#9c5cd1'); E(c, X + 2, Y - 14 + hv, 2, 3, '#c79af0');
    L(c, X - 2, Y - 10 + hv, X - 3, Y - 6 + hv, '#7a3fae', 2); L(c, X + 3, Y - 10 + hv, X + 4, Y - 6 + hv, '#7a3fae', 2);
    E(c, X + 1, Y - 27 + hv, 6, 5, '#8a4bbf'); E(c, X + 2, Y - 28 + hv, 5, 4, '#a76ad8');
    P(c, [X - 3, Y - 31 + hv, X - 6, Y - 38 + hv, X - 1, Y - 32 + hv], '#efe3c9'); P(c, [X + 5, Y - 31 + hv, X + 9, Y - 38 + hv, X + 7, Y - 31 + hv], '#efe3c9');
    R(c, X + 3, Y - 28 + hv, 3, 2, '#ffe45c'); R(c, X + 5, Y - 28 + hv, 1, 2, '#401000'); R(c, X + 3, Y - 24 + hv, 4, 1, '#2a0a30'); R(c, X + 4, Y - 25 + hv, 1, 1, '#fff');
  }
  function beast(c, X, Y, e, t) {
    const w = Math.sin(t * 6 + e.seed), g = Math.round(w * 3), b = Math.round(Math.abs(w) * 0.8);
    L(c, X - 10, Y - 10, X - 11 + g, Y - 1, '#3d2412', 3); L(c, X - 3, Y - 10, X - 3 - g, Y - 1, '#4b2c17', 3);
    L(c, X + 8, Y - 10, X + 9 - g, Y - 1, '#3d2412', 3); L(c, X + 15, Y - 10, X + 16 + g, Y - 1, '#4b2c17', 3);
    R(c, X - 13 + g, Y - 1, 4, 1, '#d8c8a8'); R(c, X + 14 + g, Y - 1, 4, 1, '#d8c8a8');
    P(c, [X - 18, Y - 20 - b, X - 22, Y - 26 - b, X - 19, Y - 14 - b], '#563219');
    E(c, X - 2, Y - 17 - b, 16, 9, '#563219'); E(c, X - 1, Y - 18 - b, 15, 8, '#7a4a2a'); E(c, X - 3, Y - 22 - b, 9, 3, '#a8703f');
    for (let i = -3; i <= 2; i++) P(c, [X + i * 5 - 2, Y - 25 - b, X + i * 5 + 1, Y - 31 - b - (i & 1) * 2, X + i * 5 + 4, Y - 25 - b], '#2e1a0d');
    E(c, X + 15, Y - 16 - b, 8, 7, '#7a4a2a'); E(c, X + 16, Y - 17 - b, 7, 6, '#8d5a33'); E(c, X + 22, Y - 13 - b, 4, 3, '#c9926f'); R(c, X + 24, Y - 14 - b, 1, 1, '#2a1608');
    P(c, [X + 13, Y - 22 - b, X + 12, Y - 28 - b, X + 17, Y - 22 - b], '#563219');
    L(c, X + 20, Y - 11 - b, X + 26, Y - 18 - b, '#f1e8d2', 2); L(c, X + 21, Y - 10 - b, X + 26, Y - 16 - b, '#fff8e6', 1);
    R(c, X + 17, Y - 19 - b, 2, 2, '#ff4a3a'); R(c, X + 17, Y - 19 - b, 1, 1, '#ffd0a0');
  }
  function ogre(c, X, Y, e, t) {
    const w = Math.sin(t * 3 + e.seed), g = Math.round(w * 2), b = Math.round(Math.abs(w));
    const SK = '#68935f', SK2 = '#47694a', SKH = '#93bd84';
    L(c, X - 6, Y - 16, X - 7 + g, Y - 2, SK2, 7); R(c, X - 11 + g, Y - 3, 9, 3, '#3a2a1a');
    L(c, X + 6, Y - 16, X + 7 - g, Y - 2, SK, 7); R(c, X + 2 - g, Y - 3, 9, 3, '#4a3320');
    E(c, X, Y - 31 - b, 14, 16, SK2); E(c, X + 2, Y - 33 - b, 12, 14, SK); E(c, X + 5, Y - 28 - b, 7, 8, SKH);
    P(c, [X - 12, Y - 21 - b, X + 12, Y - 21 - b, X + 9, Y - 10 - b, X - 8, Y - 10 - b], '#6b4a2b'); L(c, X - 12, Y - 21 - b, X + 12, Y - 21 - b, '#3a2412', 2);
    for (let i = -2; i <= 2; i++) L(c, X + i * 4, Y - 20 - b, X + i * 4 - 1, Y - 11 - b, '#4a3018', 1);
    E(c, X - 12, Y - 44 - b, 6, 4, '#7d5a36'); E(c, X + 12, Y - 44 - b, 6, 4, '#8d6a42');
    L(c, X - 13, Y - 42 - b, X - 17, Y - 26 - b, SK2, 6);
    E(c, X + 4, Y - 53 - b, 8, 7, SK2); E(c, X + 5, Y - 54 - b, 7, 6, SK); E(c, X + 3, Y - 57 - b, 3, 2, SKH);
    R(c, X + 7, Y - 55 - b, 3, 2, '#ffe45c'); R(c, X + 9, Y - 55 - b, 1, 2, '#300'); L(c, X + 6, Y - 58 - b, X + 11, Y - 56 - b, '#1a2a10', 2);
    R(c, X + 4, Y - 49 - b, 8, 2, '#2a1608'); P(c, [X + 5, Y - 49 - b, X + 7, Y - 52 - b, X + 8, Y - 49 - b], '#efe6d2'); P(c, [X + 10, Y - 49 - b, X + 12, Y - 52 - b, X + 13, Y - 49 - b], '#efe6d2');
    const sw = e.lunge > 0 ? -5 : 0;
    L(c, X + 14, Y - 42 - b, X + 20, Y - 30 - b, SK, 6);
    L(c, X + 20, Y - 30 - b, X + 26 + sw, Y - 54 - b, '#6b4a2b', 5); L(c, X + 19, Y - 30 - b, X + 25 + sw, Y - 54 - b, '#8a6038', 1);
    for (let i = 0; i < 4; i++) P(c, [X + 24 + sw, Y - 50 - i * 4 - b, X + 31 + sw, Y - 52 - i * 4 - b, X + 25 + sw, Y - 46 - i * 4 - b], '#a7b1b6');
  }

  function treant(c, X, Y, e, t, z) {
    const g = Math.round(Math.sin(t * 2 + e.seed) * 2), sw = z.style === 'swamp';
    const gc = z.glow[0];
    for (const k of [-1, 1]) P(c, [X + k * 6, Y, X + k * 28, Y - 2, X + k * 22, Y - 16, X + k * 10, Y - 14], z.bark);
    P(c, [X - 26, Y - 2, X - 20, Y - 40, X - 24, Y - 62, X - 16, Y - 86, X + 16, Y - 86, X + 24, Y - 62, X + 20, Y - 40, X + 26, Y - 2], z.bark2);
    P(c, [X - 22, Y - 2, X - 17, Y - 40, X - 20, Y - 62, X - 13, Y - 84, X + 13, Y - 84, X + 20, Y - 62, X + 17, Y - 40, X + 22, Y - 2], z.bark);
    P(c, [X - 22, Y - 2, X - 17, Y - 40, X - 20, Y - 62, X - 13, Y - 84, X - 8, Y - 84, X - 12, Y - 60, X - 11, Y - 40, X - 15, Y - 2], mixc(z.bark, '#ffffff', 0.18));
    for (let i = 0; i < 6; i++) L(c, X - 14 + i * 6, Y - 6 - (i % 3) * 8, X - 13 + i * 6, Y - 28 - (i % 3) * 12, z.bark2, 1);
    if (sw) for (let i = 0; i < 5; i++) vine(c, X - 18 + i * 9, Y - 84, 16 + (i % 3) * 8, z.leaf, () => 0.5);
    E(c, X - 9, Y - 58, 6, 4, '#0b0f0f'); E(c, X + 9, Y - 58, 6, 4, '#0b0f0f');
    ditherDisc(c, X - 9, Y - 58, 9, gc, 0.5); ditherDisc(c, X + 9, Y - 58, 9, gc, 0.5);
    E(c, X - 9, Y - 58, 4, 2, gc); E(c, X + 9, Y - 58, 4, 2, gc); R(c, X - 9, Y - 58, 2, 1, '#fff'); R(c, X + 9, Y - 58, 2, 1, '#fff');
    L(c, X - 15, Y - 64, X - 4, Y - 61, '#0b0f0f', 2); L(c, X + 4, Y - 61, X + 15, Y - 64, '#0b0f0f', 2);
    P(c, [X - 10, Y - 42, X + 10, Y - 42, X + 7, Y - 36, X + 4, Y - 41, X, Y - 34, X - 4, Y - 41, X - 7, Y - 36], '#090c0c');
    for (const k of [-1, 1]) {
      L(c, X + k * 18, Y - 82, X + k * 34, Y - 92 + g, z.bark2, 5); L(c, X + k * 34, Y - 92 + g, X + k * 48, Y - 88 + g, z.bark2, 3);
      blob(c, X + k * 36, Y - 96 + g, 10, 6, z.leaf, z.leaf2); blob(c, X + k * 50, Y - 90 + g, 7, 5, z.leaf, z.leaf2);
    }
    blob(c, X, Y - 92, 16, 8, z.leaf, z.leaf2); blob(c, X - 8, Y - 97, 8, 5, z.leaf, z.leaf2); blob(c, X + 9, Y - 96, 8, 5, z.leaf, z.leaf2);
    L(c, X + 22, Y - 66, X + 44, Y - 46 + g, z.bark2, 7); L(c, X + 22, Y - 67, X + 44, Y - 47 + g, z.bark, 4);
    for (let i = -1; i <= 1; i++) L(c, X + 44, Y - 46 + g, X + 52, Y - 36 + g + i * 4, z.bark2, 2);
    L(c, X - 22, Y - 62, X - 40, Y - 44 - g, z.bark2, 6);
    if (sw) for (let i = 0; i < 4; i++) orb(c, X - 30 + i * 20, Y - 100 - (i % 2) * 6, z.glow[i % 3]);
  }
  function golem(c, X, Y, e, t, z) {
    const g = Math.round(Math.sin(t * 2 + e.seed) * 2), ice = z.style === 'pine';
    const A = ice ? '#8fcdee' : '#6d6a7a', B = ice ? '#5b9cc8' : '#4a4758', C = ice ? '#cdeeff' : '#9a97aa', D = ice ? '#3a6c94' : '#2f2c3a', gc = z.glow[0];
    R(c, X - 18, Y - 20, 14, 20, B); R(c, X + 4, Y - 20, 14, 20, A); R(c, X - 20, Y - 4, 18, 4, D); R(c, X + 2, Y - 4, 18, 4, B);
    R(c, X + 4, Y - 20, 2, 18, C);
    P(c, [X - 26, Y - 62, X - 20, Y - 22, X + 20, Y - 22, X + 26, Y - 62, X + 18, Y - 70, X - 18, Y - 70], D);
    P(c, [X - 23, Y - 62, X - 17, Y - 24, X + 17, Y - 24, X + 23, Y - 62, X + 16, Y - 68, X - 16, Y - 68], A);
    P(c, [X - 23, Y - 62, X - 17, Y - 24, X - 10, Y - 24, X - 14, Y - 62, X - 12, Y - 68, X - 16, Y - 68], C);
    P(c, [X - 8, Y - 62, X, Y - 40, X + 4, Y - 52, X + 9, Y - 36, X + 12, Y - 62], B);
    for (let i = 0; i < 4; i++) { L(c, X - 12 + i * 8, Y - 56, X - 10 + i * 8, Y - 44, gc, 1); }
    ditherRect(c, X - 12, Y - 60, 26, 20, gc, 0.18);
    E(c, X - 28, Y - 62, 9, 7, D); E(c, X - 28, Y - 63, 8, 6, A); E(c, X - 30, Y - 66, 4, 2, C);
    E(c, X + 28, Y - 62, 9, 7, D); E(c, X + 28, Y - 63, 8, 6, A); E(c, X + 26, Y - 66, 4, 2, C);
    R(c, X - 34, Y - 56, 8, 22 + g, B); R(c, X - 36, Y - 34 + g, 12, 10, A); R(c, X - 36, Y - 34 + g, 12, 2, C);
    R(c, X + 26, Y - 56, 8, 22 - g, B); R(c, X + 24, Y - 34 - g, 12, 10, A); R(c, X + 24, Y - 34 - g, 12, 2, C);
    R(c, X - 13, Y - 86, 26, 17, D); R(c, X - 12, Y - 85, 24, 15, A); R(c, X - 12, Y - 85, 24, 2, C); R(c, X - 12, Y - 85, 2, 15, C);
    R(c, X - 9, Y - 80, 19, 4, '#0b0b10'); ditherRect(c, X - 12, Y - 83, 25, 9, gc, 0.28);
    R(c, X - 8, Y - 79, 5, 2, gc); R(c, X + 3, Y - 79, 5, 2, gc); R(c, X - 7, Y - 79, 2, 1, '#fff'); R(c, X + 4, Y - 79, 2, 1, '#fff');
    if (ice) for (let i = -2; i <= 2; i++) P(c, [X + i * 5 - 2, Y - 86, X + i * 5, Y - 96 - (2 - Math.abs(i)) * 2, X + i * 5 + 2, Y - 86], i % 2 ? C : '#ffffff');
    else for (let i = -1; i <= 1; i++) R(c, X + i * 7 - 2, Y - 90, 4, 4, B);
  }
  /* --- Coloso de Roca: esfera de piedra agrietada con lava ---
     La textura (placas de Voronoi + grietas) se calcula una vez; cada cuadro la gira y la sombrea con tramado. */
  const BR = 46, BD = BR * 2 + 1;
  const BRAMP = ['#241d1a', '#3f352f', '#5f5347', '#857863', '#ad9f84', '#d6c9a8'];
  const u32 = h => { const q = rgb(h); return (0xFF000000 | (q[2] << 16) | (q[1] << 8) | q[0]) >>> 0; };
  const hash2 = (a, b) => { let h = Math.imul(a, 73856093) ^ Math.imul(b, 19349663); h = Math.imul(h ^ (h >>> 13), 1274126177); return ((h ^ (h >>> 16)) >>> 0) / 4294967296; };
  let BT = null; const BF = {};
  function boulderTex() {
    if (BT) return BT;
    const r = rngf(777), pts = [];
    for (let tries = 0; pts.length < 18 && tries < 800; tries++) {
      const a = r() * 6.2832, d = Math.sqrt(r()) * BR * 1.08, x = Math.cos(a) * d, y = Math.sin(a) * d;
      if (pts.every(q => Math.hypot(q.x - x, q.y - y) > 15)) pts.push({ x, y, tone: r() });
    }
    const tone = new Float32Array(BD * BD), edge = new Float32Array(BD * BD).fill(99), lava = new Uint8Array(BD * BD), shade = new Float32Array(BD * BD);
    for (let v = 0; v < BD; v++) for (let u = 0; u < BD; u++) {
      const x = u - BR, y = v - BR, i = v * BD + u;
      let d1 = 1e9, d2 = 1e9, i1 = 0, i2 = 0;
      for (let k = 0; k < pts.length; k++) {
        const d = Math.hypot(pts[k].x - x, pts[k].y - y);
        if (d < d1) { d2 = d1; i2 = i1; d1 = d; i1 = k; } else if (d < d2) { d2 = d; i2 = k; }
      }
      edge[i] = d2 - d1;
      tone[i] = pts[i1].tone * 0.72 + hash2(u >> 1, v >> 1) * 0.28;
      lava[i] = hash2(Math.min(i1, i2), Math.max(i1, i2) + 99) < (y > 0 ? 0.42 : 0.12) ? 1 : 0;
      const nx = x / BR, ny = y / BR, rr = nx * nx + ny * ny;
      if (rr <= 1) { const nz = Math.sqrt(1 - rr); shade[i] = Math.max(0, -0.55 * nx - 0.6 * ny + 0.58 * nz) * 0.95 + 0.1 * nz; }
    }
    return (BT = { tone, edge, lava, shade });
  }
  function boulderFrame(ai, lv) {
    const key = ai * 2 + lv; if (BF[key]) return BF[key];
    const T0 = boulderTex(), [c, g] = cv(BD, BD), id = g.createImageData(BD, BD), d = new Uint32Array(id.data.buffer);
    const th = ai / 24 * 6.2832, cs = Math.cos(th), sn = Math.sin(th), RP = BRAMP.map(u32);
    const dark = u32('#1a1210'), lav = [u32('#ff8a2e'), u32('#ffd04a')], glowc = u32('#7a3418');
    for (let y = 0; y < BD; y++) for (let x = 0; x < BD; x++) {
      const nx = x - BR, ny = y - BR; if (nx * nx + ny * ny > BR * BR + BR) continue;
      const su = Math.max(0, Math.min(BD - 1, Math.round(cs * nx + sn * ny) + BR)), sv = Math.max(0, Math.min(BD - 1, Math.round(-sn * nx + cs * ny) + BR));
      const si = sv * BD + su, sh = T0.shade[y * BD + x], e = T0.edge[si];
      let col;
      if (e < 1.5) col = T0.lava[si] ? lav[((x + y) & 1) ^ lv] : dark;
      else if (e < 3 && T0.lava[si]) col = glowc;
      else {
        let v = sh * 0.9 + (T0.tone[si] - 0.5) * 0.32;
        if (e < 3.2) v += sh > 0.4 ? 0.1 : -0.08;
        v = Math.max(0, Math.min(0.999, v)) * (RP.length - 1);
        const i0 = Math.floor(v); col = RP[(v - i0) > bay(x, y) ? i0 + 1 : i0];
      }
      d[y * BD + x] = col;
    }
    g.putImageData(id, 0, 0); return (BF[key] = c);
  }
  function boulder(c, X, Y, e, t) {
    const hop = Math.round(Math.abs(Math.sin(t * 2.2 + e.seed)) * 3);
    const ai = Math.floor(((t * 0.3) % 6.2832) / 6.2832 * 24) % 24, lv = Math.floor(t * 3) & 1;
    c.drawImage(boulderFrame(ai, lv), X - BR, Y - hop - BD);
    for (let i = 0; i < 6; i++) {                       // escombros que orbitan
      const ang = t * 0.7 + i * 1.05 + e.seed, rx = BR + 9 + (i % 3) * 4;
      const px = X + Math.cos(ang) * rx, py = Y - BR - hop + Math.sin(ang) * BR * 0.75 - 3 * Math.sin(t * 2 + i), sz = 1 + (i % 2);
      E(c, px, py, sz + 1, sz, '#5f5347'); R(c, px - 1, py - 1, 1, 1, '#ad9f84');
    }
  }
  function boulderDust(dst, x, y, t) {
    for (const sd of [-1, 1]) for (let k = 0; k < 3; k++) {
      const rr = 9 + k * 4 + Math.round(Math.sin(t * 3 + k + sd) * 2);
      ditherDisc(dst, Math.round(x + sd * (BR - 4 + k * 8)), Math.round(y - 2 - k * 3), rr, '#c9a79a', 0.55 - k * 0.1);
    }
  }

  function drawBoss(c, X, Y, e, t) { const z = zoneInfo(e.zone || 1); if (z.bossKind === 'golem') golem(c, X, Y, e, t, z); else if (z.bossKind === 'boulder') boulder(c, X, Y, e, t); else treant(c, X, Y, e, t, z); }

  const SHADOW = { goblin: 9, imp: 7, beast: 17, ogre: 19, boss: 30 };
  function drawEnemy(dst, e, x, y, t) {
    const fade = e.dead ? Math.max(0, e.fade / 0.35) : 1;
    const lunge = e.lunge > 0 ? Math.round(Math.sin((1 - e.lunge / 0.25) * Math.PI) * 8) : 0;
    const yy = y + (e.dead ? Math.round((1 - fade) * 5) : 0);
    const rock = e.type === 'boss' && zoneInfo(e.zone || 1).bossKind === 'boulder';
    shadow(dst, x, y, rock ? 44 : (SHADOW[e.type] || 10));
    const fn = { goblin, imp, beast, ogre, boss: drawBoss }[e.type];
    withSprite(dst, x, yy, { flip: true, alpha: fade, lx: lunge, flash: e.flash > 0 ? 'rgba(255,255,255,0.7)' : (e.tele > 0 && (Math.floor(t * 10) & 1) ? 'rgba(255,50,40,0.5)' : null) }, (c, X, Y) => fn(c, X, Y, e, t));
    if (rock && !e.dead) boulderDust(dst, x, y, t);
  }

  /* ---------- íconos y texturas de interfaz ---------- */
  const GRIDS = {
    combat: { p: { w: '#eaf3f9', s: '#9db4c4', g: '#e6b84c', b: '#8a5a2e' }, r: ['w..........w', 'sw........ws', '.sw......ws.', '..sw....ws..', '...sw..ws...', '....swws....', '....wssw....', '..ggs..sgg..', '...bg..gb...', '..bb....bb..', '.bb......bb.', 'bb........bb'] },
    elite: { p: { w: '#eadfce', k: '#1a1020', p: '#c76bff' }, r: ['...wwwwww...', '..wwwwwwww..', '.wwwwwwwwww.', '.wwkpwwpkww.', '.wwkpwwpkww.', '.wwwwkkwwww.', '..wwwkkwww..', '...wwwwww...', '...wkwkwk...', '...wkwkwk...', '....wwww....', '............'] },
    fogata: { p: { r: '#d8381f', o: '#ff8a2e', y: '#ffe27a', b: '#8a5a2e', d: '#4a2c14' }, r: ['.....rr.....', '....rrrr....', '...rrrrrr...', '..rrroorrr..', '..rroooorr..', '.rrooyyoorr.', '.rooyyyyoor.', '.rooyyyyoor.', '..rooyyoor..', 'bbrrrooorrbb', '.dbbbbbbbbd.', 'dd........dd'] },
    evento: { p: { y: '#6fb4ff', w: '#e8f4ff' }, r: ['...yyyyyy...', '..yyyyyyyy..', '.yyy....yyy.', '.yy......yy.', '.........yy.', '........yyy.', '.......yyy..', '......yyy...', '......yy....', '............', '......ww....', '......ww....'] },
    tesoro: { p: { g: '#e6b84c', b: '#9a6a36', d: '#5a3a1a', k: '#2a1a0c', y: '#ffe27a' }, r: ['............', '..dddddddd..', '.dbbbbbbbbd.', '.dbbbbbbbbd.', '.gggggggggg.', '.gbbbyybbbg.', '.gbbbkkbbbg.', '.dbbbbbbbbd.', '.dbbbbbbbbd.', '.dddddddddd.', '............', '............'] },
    boss: { p: { s: '#9aa0ac', d: '#4a4f5a', k: '#14161c' }, r: ['...dddddd...', '..dssssssd..', '.dskkkkkksd.', '.dskdkkdksd.', '.dskdkkdksd.', '.dskdkkdksd.', '.dskdkkdksd.', '.dskdkkdksd.', '.dskdkkdksd.', '.dssssssssd.', '.dddddddddd.', '............'] },
  };
  const ICONS = {};
  function mkIcon(name) {
    const [c, g] = cv(16, 16);
    const tmp = document.createElement('canvas'); tmp.width = 16; tmp.height = 16; const t = tmp.getContext('2d');
    if (GRIDS[name]) { const gr = GRIDS[name]; gr.r.forEach((row, y) => { for (let x = 0; x < row.length; x++) { const ch = row[x]; if (ch !== '.' && gr.p[ch]) R(t, x + 2, y + 2, 1, 1, gr.p[ch]); } }); }
    else if (name === 'fire') {
      L(t, 4, 12, 12, 4, '#cfe3f0', 2); L(t, 5, 11, 12, 4, '#ffffff', 1); L(t, 3, 9, 7, 13, '#e6b84c', 2); L(t, 3, 13, 4, 12, '#7a4a26', 2);
      E(t, 11, 5, 3, 4, '#ff7a1f'); E(t, 11, 6, 2, 3, '#ffd04a'); P(t, [9, 5, 10, 0, 12, 4], '#ff7a1f'); R(t, 11, 6, 1, 1, '#fff6c0');
    } else if (name === 'heal') {
      R(t, 6, 2, 4, 12, '#3fcf6a'); R(t, 2, 6, 12, 4, '#3fcf6a'); R(t, 7, 3, 2, 10, '#9dffb8'); R(t, 3, 7, 10, 2, '#9dffb8'); R(t, 6, 2, 1, 4, '#d8ffe4');
    } else if (name === 'storm') {
      E(t, 5, 7, 3, 3, '#9db4c4'); E(t, 9, 5, 4, 4, '#b8cad8'); E(t, 12, 8, 3, 3, '#9db4c4'); R(t, 3, 8, 12, 2, '#9db4c4'); R(t, 5, 4, 5, 1, '#e8f1f7');
      P(t, [9, 8, 5, 13, 8, 13, 6, 16, 12, 10, 9, 10], '#ffe45c'); P(t, [9, 8, 7, 11, 9, 11], '#ffffff');
    } else if (name === 'shield') {
      P(t, [3, 3, 13, 3, 13, 9, 8, 15, 3, 9], '#6fb6ff'); P(t, [4, 4, 12, 4, 12, 9, 8, 13, 4, 9], '#2f6fb8'); R(t, 7, 4, 2, 8, '#cfe8ff'); R(t, 4, 7, 8, 2, '#cfe8ff'); R(t, 4, 4, 3, 1, '#ffffff');
    } else if (name === 'bolt') {
      P(t, [10, 0, 3, 9, 8, 9, 6, 16, 13, 6, 8, 6], '#ffc933'); P(t, [10, 1, 5, 8, 8, 8], '#fff1a8');
    }
    g.fillStyle = '#090c12';
    for (const q of [[1, 0], [-1, 0], [0, 1], [0, -1]]) { sc.clearRect(0, 0, 16, 16); }
    const [s2, g2] = cv(16, 16); g2.drawImage(tmp, 0, 0); g2.globalCompositeOperation = 'source-in'; g2.fillStyle = '#090c12'; g2.fillRect(0, 0, 16, 16);
    for (const q of [[1, 0], [-1, 0], [0, 1], [0, -1]]) g.drawImage(s2, q[0], q[1]);
    g.drawImage(tmp, 0, 0);
    return c.toDataURL();
  }
  function icon(name) { if (!ICONS[name]) ICONS[name] = mkIcon(name); return ICONS[name]; }

  function mapTile() {
    const [c, g] = cv(32, 32), r = rngf(404);
    R(g, 0, 0, 32, 32, '#0e1a1c');
    for (let i = 0; i < 70; i++) R(g, Math.floor(r() * 32), Math.floor(r() * 32), 1, 1, r() < 0.5 ? '#142427' : '#0a1416');
    for (let i = 0; i < 10; i++) { const x = Math.floor(r() * 30), y = Math.floor(r() * 30); R(g, x, y, 2, 1, '#1d3a34'); R(g, x, y - 1, 1, 1, '#25493f'); }
    for (let i = 0; i < 4; i++) { const x = Math.floor(r() * 30), y = Math.floor(r() * 30); R(g, x, y, 1, 1, '#2f6a58'); }
    return c.toDataURL();
  }

  window.Art = { hasArena, ZONES, zoneInfo, zoneName, bossName, setSize, drawBackground, drawHero, drawEnemy, icon, mapTile, R, E, L, P, ringPx, ditherDisc, mixc, rngf };
})();
