/* Arte procedural: cada criatura se dibuja por código a partir de su id (siempre sale igual). */
(function (root) {
  'use strict';
  const Cards = root.Cards;

  function hash(str) { let h = 2166136261; for (let i = 0; i < str.length; i++) { h ^= str.charCodeAt(i); h = Math.imul(h, 16777619); } return h >>> 0; }
  function rngFor(id) {
    let a = hash('art|' + id);
    return function () { a |= 0; a = a + 0x6D2B79F5 | 0; let t = Math.imul(a ^ a >>> 15, 1 | a); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
  }
  function shade(hex, f) { // f > 0 aclara, f < 0 oscurece
    const n = parseInt(hex.slice(1), 16);
    let r = n >> 16, g = (n >> 8) & 255, b = n & 255;
    const t = f < 0 ? 0 : 255, k = Math.abs(f);
    r = Math.round(r + (t - r) * k); g = Math.round(g + (t - g) * k); b = Math.round(b + (t - b) * k);
    return 'rgb(' + r + ',' + g + ',' + b + ')';
  }

  const PAL = {
    fuego:  { body: '#e8562a', belly: '#ffd27a', accent: '#ffcf3d', glow: '#ff7a2a' },
    agua:   { body: '#2f8fe0', belly: '#d8f4ff', accent: '#7fe8ff', glow: '#4db8ff' },
    planta: { body: '#4fae45', belly: '#e8f7b8', accent: '#ff7aa8', glow: '#9be86a' },
    rayo:   { body: '#f2c21a', belly: '#fff3b0', accent: '#4a3200', glow: '#ffe96a' },
    sombra: { body: '#6a3fb0', belly: '#c9a8f0', accent: '#ff4f9a', glow: '#b07aff' }
  };

  function ell(g, x, y, rx, ry, rot) { g.beginPath(); g.ellipse(x, y, Math.max(0.1, rx), Math.max(0.1, ry), rot || 0, 0, Math.PI * 2); }
  function poly(g, pts) { g.beginPath(); g.moveTo(pts[0], pts[1]); for (let i = 2; i < pts.length; i += 2) g.lineTo(pts[i], pts[i + 1]); g.closePath(); }
  function flame(g, x, y, w, h, c1, c2) { // llama: gota hacia arriba
    const gr = g.createLinearGradient(x, y, x, y - h); gr.addColorStop(0, c1); gr.addColorStop(1, c2);
    g.fillStyle = gr; g.beginPath(); g.moveTo(x - w / 2, y);
    g.bezierCurveTo(x - w * 0.7, y - h * 0.45, x - w * 0.1, y - h * 0.55, x, y - h);
    g.bezierCurveTo(x + w * 0.15, y - h * 0.55, x + w * 0.7, y - h * 0.45, x + w / 2, y);
    g.closePath(); g.fill();
  }
  function leaf(g, x, y, len, wid, rot, c1, c2) {
    g.save(); g.translate(x, y); g.rotate(rot);
    const gr = g.createLinearGradient(0, 0, 0, -len); gr.addColorStop(0, c1); gr.addColorStop(1, c2);
    g.fillStyle = gr; g.beginPath(); g.moveTo(0, 0);
    g.quadraticCurveTo(wid, -len * 0.45, 0, -len); g.quadraticCurveTo(-wid, -len * 0.45, 0, 0); g.fill();
    g.strokeStyle = 'rgba(255,255,255,.35)'; g.lineWidth = Math.max(1, wid * 0.08);
    g.beginPath(); g.moveTo(0, -len * 0.05); g.lineTo(0, -len * 0.9); g.stroke();
    g.restore();
  }
  function bolt(g, x, y, s, col, rot) {
    g.save(); g.translate(x, y); g.rotate(rot || 0); g.fillStyle = col;
    poly(g, [0.2 * s, -s, -0.45 * s, 0.1 * s, -0.05 * s, 0.1 * s, -0.25 * s, s, 0.5 * s, -0.25 * s, 0.1 * s, -0.25 * s]);
    g.fill(); g.restore();
  }

  function background(g, w, h, type, rnd, legend) {
    const T = Cards.TINFO[type], P = PAL[type];
    const gr = g.createRadialGradient(w / 2, h * 0.62, h * 0.05, w / 2, h * 0.55, h * 0.95);
    gr.addColorStop(0, T.light); gr.addColorStop(0.55, shade(T.c1, 0.25)); gr.addColorStop(1, shade(T.c2, -0.1));
    g.fillStyle = gr; g.fillRect(0, 0, w, h);
    if (legend) { // rayos de luz
      g.save(); g.translate(w / 2, h * 0.58);
      for (let i = 0; i < 14; i++) {
        g.rotate(Math.PI * 2 / 14); g.fillStyle = 'rgba(255,255,255,0.13)';
        g.beginPath(); g.moveTo(0, 0); g.lineTo(-w * 0.05, -h * 1.1); g.lineTo(w * 0.05, -h * 1.1); g.closePath(); g.fill();
      }
      g.restore();
    }
    // Partículas del tipo
    const n = 16;
    for (let i = 0; i < n; i++) {
      const x = rnd() * w, y = rnd() * h, r = (0.012 + rnd() * 0.03) * h;
      g.globalAlpha = 0.25 + rnd() * 0.35;
      if (type === 'fuego') { g.fillStyle = '#ffd36a'; ell(g, x, y, r, r, 0); g.fill(); }
      else if (type === 'agua') { g.strokeStyle = '#fff'; g.lineWidth = 1.5; ell(g, x, y, r * 1.2, r * 1.2, 0); g.stroke(); }
      else if (type === 'planta') { leaf(g, x, y, r * 3, r * 1.2, rnd() * 6, '#b6ef7a', '#4fae45'); }
      else if (type === 'rayo') { bolt(g, x, y, r * 2.2, '#fff6b8', rnd() * 0.8 - 0.4); }
      else { g.fillStyle = '#e9d4ff'; ell(g, x, y, r * 0.6, r * 0.6, 0); g.fill(); }
    }
    g.globalAlpha = 1;
    // Suelo
    const fl = g.createLinearGradient(0, h * 0.8, 0, h);
    fl.addColorStop(0, 'rgba(0,0,0,0)'); fl.addColorStop(1, 'rgba(0,0,0,0.35)');
    g.fillStyle = fl; g.fillRect(0, h * 0.8, w, h * 0.2);
  }

  function drawCreature(canvas, card) {
    const g = canvas.getContext('2d'), w = canvas.width, h = canvas.height;
    const rnd = rngFor(card.id), type = card.type, P = PAL[type], T = Cards.TINFO[type];
    const legend = card.rarity === 'legendaria', big = card.stage === 1 || legend;
    g.clearRect(0, 0, w, h);
    background(g, w, h, type, rnd, legend);

    // Variación individual por id
    const bodyKind = Math.floor(rnd() * 3);                 // 0 redondo, 1 alto, 2 ancho
    const hue = (rnd() - 0.5) * 0.18;
    const S = h * (0.30 + (card.stage ? 0.05 : 0) + (legend ? 0.09 : 0));
    const cx = w / 2, cy = h * 0.60;
    const bw = S * (bodyKind === 2 ? 1.15 : bodyKind === 1 ? 0.8 : 0.95);
    const bh = S * (bodyKind === 1 ? 1.15 : bodyKind === 2 ? 0.8 : 0.95);
    const body = hue > 0 ? shade(P.body, hue) : shade(P.body, hue);

    // Sombra en el suelo
    g.fillStyle = 'rgba(0,0,0,.28)'; ell(g, cx, h * 0.9, bw * 1.0, S * 0.14, 0); g.fill();

    // Aura
    if (legend) {
      const au = g.createRadialGradient(cx, cy, S * 0.4, cx, cy, S * 1.9);
      au.addColorStop(0, P.glow + 'cc'); au.addColorStop(1, P.glow + '00');
      g.fillStyle = au; g.fillRect(0, 0, w, h);
    }

    // ----- Cola / extras traseros según el tipo -----
    g.lineJoin = 'round'; g.lineCap = 'round';
    if (type === 'fuego') {
      const tx = cx + bw * 0.95, ty = cy + bh * 0.35;
      g.strokeStyle = shade(body, -0.15); g.lineWidth = S * 0.22;
      g.beginPath(); g.moveTo(cx + bw * 0.5, cy + bh * 0.4); g.quadraticCurveTo(tx, ty + S * 0.1, tx + S * 0.2, ty - S * 0.4); g.stroke();
      flame(g, tx + S * 0.2, ty - S * 0.3, S * 0.55, S * 0.9 + (big ? S * 0.3 : 0), '#ff5a1f', '#ffe45c');
    } else if (type === 'agua') {
      g.fillStyle = shade(P.accent, -0.15);
      g.beginPath(); g.moveTo(cx + bw * 0.6, cy + bh * 0.4);
      g.quadraticCurveTo(cx + bw * 1.5, cy + bh * 0.1, cx + bw * 1.35, cy - bh * 0.35);
      g.quadraticCurveTo(cx + bw * 1.1, cy + bh * 0.05, cx + bw * 0.9, cy + bh * 0.8); g.closePath(); g.fill();
    } else if (type === 'planta') {
      const bx = cx, by = cy - bh * 0.7;
      g.fillStyle = shade(body, -0.35); ell(g, bx, by + S * 0.1, bw * 0.55, bh * 0.45, 0); g.fill();
      for (let i = -1; i <= 1; i++) leaf(g, bx + i * S * 0.35, by, S * (0.9 + (big ? 0.35 : 0)), S * 0.32, i * 0.55, '#7bd35a', '#2f8a3b');
      if (big) { g.fillStyle = P.accent; ell(g, bx, by - S * 0.95, S * 0.18, S * 0.18, 0); g.fill(); g.fillStyle = '#ffe45c'; ell(g, bx, by - S * 0.95, S * 0.07, S * 0.07, 0); g.fill(); }
    } else if (type === 'rayo') {
      bolt(g, cx + bw * 1.1, cy - bh * 0.1, S * (0.95 + (big ? 0.3 : 0)), '#ffd400', 0.15);
      g.strokeStyle = '#8a5a00'; g.lineWidth = 2; g.stroke();
    } else { // sombra: cola de volutas
      for (let i = 0; i < 3; i++) {
        g.globalAlpha = 0.65 - i * 0.15; g.fillStyle = shade(body, -0.2 - i * 0.1);
        ell(g, cx + bw * (0.85 + i * 0.35), cy + bh * (0.5 - i * 0.3), S * (0.34 - i * 0.07), S * (0.2 - i * 0.03), -0.5);
        g.fill();
      }
      g.globalAlpha = 1;
    }

    // ----- Patas -----
    g.fillStyle = shade(body, -0.25);
    ell(g, cx - bw * 0.5, cy + bh * 0.95, S * 0.28, S * 0.17, 0); g.fill();
    ell(g, cx + bw * 0.5, cy + bh * 0.95, S * 0.28, S * 0.17, 0); g.fill();

    // ----- Cuerpo -----
    const bg = g.createRadialGradient(cx - bw * 0.3, cy - bh * 0.4, S * 0.1, cx, cy, S * 1.3);
    bg.addColorStop(0, shade(body, 0.35)); bg.addColorStop(0.6, body); bg.addColorStop(1, shade(body, -0.35));
    g.fillStyle = bg; ell(g, cx, cy, bw, bh, 0); g.fill();
    g.strokeStyle = shade(body, -0.55); g.lineWidth = Math.max(2, S * 0.04); g.stroke();
    // Vientre
    g.fillStyle = P.belly; g.globalAlpha = 0.9; ell(g, cx, cy + bh * 0.25, bw * 0.6, bh * 0.62, 0); g.fill(); g.globalAlpha = 1;
    // Brillo
    g.fillStyle = 'rgba(255,255,255,.28)'; ell(g, cx - bw * 0.4, cy - bh * 0.55, bw * 0.25, bh * 0.14, -0.6); g.fill();
    // Brazos
    g.fillStyle = shade(body, -0.1);
    ell(g, cx - bw * 0.98, cy + bh * 0.1, S * 0.17, S * 0.3, 0.5); g.fill();
    ell(g, cx + bw * 0.98, cy + bh * 0.1, S * 0.17, S * 0.3, -0.5); g.fill();

    // ----- Cabeza: orejas / cresta según tipo -----
    const hy = cy - bh * 0.78; // línea de la cabeza (sobre el cuerpo)
    if (type === 'fuego') {
      flame(g, cx, cy - bh * 0.92, S * 0.6, S * (0.8 + (big ? 0.4 : 0)), '#ff6a1f', '#ffe45c');
      flame(g, cx - bw * 0.55, cy - bh * 0.8, S * 0.3, S * 0.5, '#ff6a1f', '#ffd24d');
      flame(g, cx + bw * 0.55, cy - bh * 0.8, S * 0.3, S * 0.5, '#ff6a1f', '#ffd24d');
    } else if (type === 'agua') {
      g.fillStyle = P.accent;
      poly(g, [cx - S * 0.12, cy - bh * 0.95, cx, cy - bh * (1.5 + (big ? 0.3 : 0)), cx + S * 0.12, cy - bh * 0.95]); g.fill();
      ell(g, cx - bw * 0.88, cy - bh * 0.35, S * 0.14, S * 0.3, -0.6); g.fill();
      ell(g, cx + bw * 0.88, cy - bh * 0.35, S * 0.14, S * 0.3, 0.6); g.fill();
    } else if (type === 'rayo') {
      const ear = S * (0.8 + (big ? 0.3 : 0));
      g.fillStyle = body; g.strokeStyle = shade(body, -0.5); g.lineWidth = 2;
      poly(g, [cx - bw * 0.7, cy - bh * 0.7, cx - bw * 0.55, cy - bh * 0.7 - ear, cx - bw * 0.15, cy - bh * 0.95]); g.fill(); g.stroke();
      poly(g, [cx + bw * 0.7, cy - bh * 0.7, cx + bw * 0.55, cy - bh * 0.7 - ear, cx + bw * 0.15, cy - bh * 0.95]); g.fill(); g.stroke();
      g.fillStyle = '#3a2600';
      poly(g, [cx - bw * 0.58, cy - bh * 0.7 - ear, cx - bw * 0.5, cy - bh * 0.7 - ear * 0.72, cx - bw * 0.64, cy - bh * 0.7 - ear * 0.75]); g.fill();
      poly(g, [cx + bw * 0.58, cy - bh * 0.7 - ear, cx + bw * 0.5, cy - bh * 0.7 - ear * 0.72, cx + bw * 0.64, cy - bh * 0.7 - ear * 0.75]); g.fill();
    } else if (type === 'sombra') {
      g.fillStyle = shade(body, -0.45);
      const hn = S * (0.65 + (big ? 0.35 : 0));
      poly(g, [cx - bw * 0.6, cy - bh * 0.75, cx - bw * 0.95, cy - bh * 0.75 - hn, cx - bw * 0.2, cy - bh * 0.95]); g.fill();
      poly(g, [cx + bw * 0.6, cy - bh * 0.75, cx + bw * 0.95, cy - bh * 0.75 - hn, cx + bw * 0.2, cy - bh * 0.95]); g.fill();
    }
    // planta: orejitas de hoja
    if (type === 'planta') {
      leaf(g, cx - bw * 0.7, cy - bh * 0.62, S * 0.55, S * 0.2, -0.9, '#8be266', '#3a9a3f');
      leaf(g, cx + bw * 0.7, cy - bh * 0.62, S * 0.55, S * 0.2, 0.9, '#8be266', '#3a9a3f');
    }

    // ----- Cara -----
    const ey = cy - bh * 0.28, ex = bw * 0.42, er = S * (big ? 0.2 : 0.24);
    for (let side = -1; side <= 1; side += 2) {
      const x = cx + side * ex;
      if (type === 'sombra') {
        g.fillStyle = '#12061f'; ell(g, x, ey, er * 1.05, er * 1.2, side * 0.3); g.fill();
        g.fillStyle = P.accent; ell(g, x, ey, er * 0.62, er * 0.8, side * 0.3); g.fill();
        g.fillStyle = '#fff'; ell(g, x - er * 0.15, ey - er * 0.25, er * 0.18, er * 0.18, 0); g.fill();
      } else {
        g.fillStyle = '#fff'; ell(g, x, ey, er, er * 1.15, 0); g.fill();
        g.strokeStyle = '#222'; g.lineWidth = 2; g.stroke();
        g.fillStyle = type === 'rayo' ? '#3a2600' : '#1a1a2e'; ell(g, x + side * -er * 0.1, ey + er * 0.1, er * 0.55, er * 0.7, 0); g.fill();
        g.fillStyle = '#fff'; ell(g, x - er * 0.25, ey - er * 0.25, er * 0.2, er * 0.2, 0); g.fill();
      }
      if (big) { // cejas fieras
        g.strokeStyle = shade(body, -0.65); g.lineWidth = Math.max(2, S * 0.07);
        g.beginPath(); g.moveTo(x - side * er * 1.2, ey - er * 1.55); g.lineTo(x + side * er * 0.9, ey - er * 0.95); g.stroke();
      }
    }
    // Mejillas
    g.globalAlpha = 0.65; g.fillStyle = type === 'rayo' ? '#ff4a2a' : P.accent;
    ell(g, cx - bw * 0.72, ey + er * 1.5, er * 0.6, er * 0.45, 0); g.fill();
    ell(g, cx + bw * 0.72, ey + er * 1.5, er * 0.6, er * 0.45, 0); g.fill(); g.globalAlpha = 1;
    // Boca
    g.strokeStyle = '#2a0f0a'; g.lineWidth = Math.max(2, S * 0.04);
    g.beginPath(); g.moveTo(cx - S * 0.18, ey + er * 1.9); g.quadraticCurveTo(cx, ey + er * (big ? 2.5 : 2.9), cx + S * 0.18, ey + er * 1.9); g.stroke();
    if (big) { g.fillStyle = '#fff'; poly(g, [cx - S * 0.12, ey + er * 2.0, cx - S * 0.06, ey + er * 2.5, cx, ey + er * 2.1]); g.fill(); poly(g, [cx + S * 0.12, ey + er * 2.0, cx + S * 0.06, ey + er * 2.5, cx, ey + er * 2.1]); g.fill(); }

    // Estrellitas en legendarias
    if (legend) {
      g.fillStyle = '#fff';
      for (let i = 0; i < 10; i++) { const x = rnd() * w, y = rnd() * h * 0.7, r = 2 + rnd() * 3; poly(g, [x, y - r * 2, x + r * 0.5, y - r * 0.5, x + r * 2, y, x + r * 0.5, y + r * 0.5, x, y + r * 2, x - r * 0.5, y + r * 0.5, x - r * 2, y, x - r * 0.5, y - r * 0.5]); g.fill(); }
    }
  }

  // Entrenadores: icono grande sobre fondo de pergamino
  function drawTrainer(canvas, card) {
    const g = canvas.getContext('2d'), w = canvas.width, h = canvas.height;
    const gr = g.createLinearGradient(0, 0, w, h);
    gr.addColorStop(0, '#f7ecd0'); gr.addColorStop(1, '#d9bf86');
    g.fillStyle = gr; g.fillRect(0, 0, w, h);
    g.strokeStyle = 'rgba(120,80,20,.25)'; g.lineWidth = 2;
    for (let i = 0; i < 8; i++) { g.beginPath(); g.arc(w / 2, h / 2, h * (0.15 + i * 0.08), 0, Math.PI * 2); g.stroke(); }
    const cx = w / 2, cy = h / 2, s = h * 0.32;
    g.lineJoin = 'round'; g.lineCap = 'round';
    if (card.fx === 'potion') {
      g.fillStyle = '#e63e5c'; g.beginPath(); g.moveTo(cx - s * 0.35, cy - s * 0.1); g.lineTo(cx - s * 0.8, cy + s * 0.7); g.quadraticCurveTo(cx, cy + s * 1.1, cx + s * 0.8, cy + s * 0.7); g.lineTo(cx + s * 0.35, cy - s * 0.1); g.closePath(); g.fill();
      g.fillStyle = 'rgba(255,255,255,.4)'; ell(g, cx - s * 0.3, cy + s * 0.5, s * 0.12, s * 0.28, 0.3); g.fill();
      g.fillStyle = '#c9d6dd'; g.fillRect(cx - s * 0.38, cy - s * 0.85, s * 0.76, s * 0.8);
      g.fillStyle = '#8a5a2b'; g.fillRect(cx - s * 0.46, cy - s * 1.1, s * 0.92, s * 0.28);
      g.fillStyle = '#fff'; g.fillRect(cx - s * 0.08, cy + s * 0.2, s * 0.16, s * 0.5); g.fillRect(cx - s * 0.25, cy + s * 0.37, s * 0.5, s * 0.16);
    } else if (card.fx === 'draw2') {
      for (let i = -1; i <= 1; i += 2) {
        g.save(); g.translate(cx + i * s * 0.35, cy); g.rotate(i * 0.2);
        g.fillStyle = '#fff'; g.strokeStyle = '#3a2a6a'; g.lineWidth = 4; g.fillRect(-s * 0.55, -s * 0.8, s * 1.1, s * 1.6); g.strokeRect(-s * 0.55, -s * 0.8, s * 1.1, s * 1.6);
        g.fillStyle = i < 0 ? '#e63e5c' : '#3a7be6'; poly(g, [0, -s * 0.4, s * 0.3, 0, 0, s * 0.4, -s * 0.3, 0]); g.fill(); g.restore();
      }
    } else if (card.fx === 'switch') {
      g.strokeStyle = '#2f8a3b'; g.lineWidth = s * 0.2;
      g.beginPath(); g.arc(cx, cy, s * 0.7, Math.PI * 1.1, Math.PI * 1.95); g.stroke();
      g.strokeStyle = '#3a7be6'; g.beginPath(); g.arc(cx, cy, s * 0.7, Math.PI * 0.1, Math.PI * 0.95); g.stroke();
      g.fillStyle = '#2f8a3b'; poly(g, [cx + s * 0.95, cy - s * 0.2, cx + s * 0.45, cy - s * 0.35, cx + s * 0.75, cy + s * 0.15]); g.fill();
      g.fillStyle = '#3a7be6'; poly(g, [cx - s * 0.95, cy + s * 0.2, cx - s * 0.45, cy + s * 0.35, cx - s * 0.75, cy - s * 0.15]); g.fill();
    } else if (card.fx === 'boost') {
      g.save(); g.translate(cx, cy); g.rotate(-0.7);
      g.fillStyle = '#8a5a2b'; g.fillRect(-s * 0.09, -s * 1.0, s * 0.18, s * 2.0);
      g.fillStyle = '#e6b84c'; g.fillRect(-s * 0.14, -s * 1.1, s * 0.28, s * 0.3); g.fillRect(-s * 0.14, s * 0.8, s * 0.28, s * 0.3);
      g.fillStyle = '#e63e5c'; ell(g, 0, -s * 1.15, s * 0.18, s * 0.18, 0); g.fill(); g.restore();
      for (let i = 0; i < 4; i++) bolt(g, cx + s * (0.7 + i * 0.1), cy - s * (0.6 - i * 0.4), s * 0.25, '#f2c21a', 0.3);
    } else { // search: cuaderno
      g.fillStyle = '#2f6fb0'; g.fillRect(cx - s * 0.7, cy - s * 0.9, s * 1.4, s * 1.8);
      g.fillStyle = '#fff'; g.fillRect(cx - s * 0.6, cy - s * 0.8, s * 1.25, s * 1.6);
      g.strokeStyle = '#9ab'; g.lineWidth = 2;
      for (let i = 0; i < 6; i++) { g.beginPath(); g.moveTo(cx - s * 0.45, cy - s * 0.5 + i * s * 0.25); g.lineTo(cx + s * 0.5, cy - s * 0.5 + i * s * 0.25); g.stroke(); }
      g.fillStyle = '#e63e5c'; ell(g, cx + s * 0.35, cy + s * 0.55, s * 0.2, s * 0.2, 0); g.fill();
    }
  }

  root.Art = {
    draw: function (canvas, card) {
      if (card.kind === 'c') drawCreature(canvas, card); else drawTrainer(canvas, card);
    }
  };
})(typeof window !== 'undefined' ? window : globalThis);
