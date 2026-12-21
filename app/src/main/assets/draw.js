/* Dibujo del circo: pista, esferas, sombras, comida y el presentador Maese Rubí. Todo con Canvas 2D. */
(function (root) {
  'use strict';
  var Evo = root.Evo, TAU = Math.PI * 2, W = 1000, H = 1000, VS = 1.9; // VS: las esferas se dibujan más grandes que su cuerpo físico, para verlas bien en el teléfono

  /* ---------- esferas (sprites en caché por tono) ---------- */
  var bodyCache = {};
  function bodySprite(hue) {
    var key = Math.round(hue);
    if (bodyCache[key]) return bodyCache[key];
    var s = 128, cv = document.createElement('canvas'), x = cv.getContext('2d');
    cv.width = cv.height = s;
    var h = 352 + key, g = x.createRadialGradient(s * 0.38, s * 0.32, s * 0.04, s * 0.5, s * 0.52, s * 0.52);
    g.addColorStop(0, 'hsl(' + h + ',90%,82%)');
    g.addColorStop(0.28, 'hsl(' + h + ',86%,56%)');
    g.addColorStop(0.75, 'hsl(' + h + ',80%,36%)');
    g.addColorStop(1, 'hsl(' + h + ',78%,20%)');
    x.fillStyle = g; x.beginPath(); x.arc(s / 2, s / 2, s / 2 - 2, 0, TAU); x.fill();
    var r = x.createRadialGradient(s * 0.5, s * 0.5, s * 0.36, s * 0.5, s * 0.5, s * 0.5);
    r.addColorStop(0, 'rgba(255,120,150,0)'); r.addColorStop(1, 'rgba(255,120,150,0.32)');
    x.fillStyle = r; x.beginPath(); x.arc(s / 2, s / 2, s / 2 - 2, 0, TAU); x.fill();
    x.fillStyle = 'rgba(255,255,255,0.78)'; x.beginPath(); x.ellipse(s * 0.34, s * 0.27, s * 0.12, s * 0.07, -0.6, 0, TAU); x.fill();
    bodyCache[key] = cv; return cv;
  }
  var foodSpr = null, badSpr = null, lightSpr = null;
  function makeSprites() {
    function mk(n, fn) { var c = document.createElement('canvas'); c.width = c.height = n; fn(c.getContext('2d'), n); return c; }
    foodSpr = mk(48, function (x, n) {
      var g = x.createRadialGradient(n / 2, n / 2, 2, n / 2, n / 2, n / 2);
      g.addColorStop(0, 'rgba(255,214,90,0.85)'); g.addColorStop(1, 'rgba(255,170,40,0)');
      x.fillStyle = g; x.fillRect(0, 0, n, n);
      star(x, n / 2, n / 2, 5, 9.5, 4, -Math.PI / 2, '#ffd34d', '#b97a12');
    });
    badSpr = mk(48, function (x, n) {
      var g = x.createRadialGradient(n / 2, n / 2, 2, n / 2, n / 2, n / 2);
      g.addColorStop(0, 'rgba(120,255,110,0.55)'); g.addColorStop(1, 'rgba(60,200,60,0)');
      x.fillStyle = g; x.fillRect(0, 0, n, n);
      x.fillStyle = '#4fd653'; x.strokeStyle = '#1c6b2a'; x.lineWidth = 1.5;
      x.beginPath(); x.arc(n / 2, n / 2, 7, 0, TAU); x.fill(); x.stroke();
      x.beginPath(); x.moveTo(n / 2 - 7, n / 2); x.lineTo(n / 2 - 14, n / 2 - 5); x.lineTo(n / 2 - 14, n / 2 + 5); x.closePath(); x.fill(); x.stroke();
      x.beginPath(); x.moveTo(n / 2 + 7, n / 2); x.lineTo(n / 2 + 14, n / 2 - 5); x.lineTo(n / 2 + 14, n / 2 + 5); x.closePath(); x.fill(); x.stroke();
      x.fillStyle = 'rgba(255,255,255,0.7)'; x.beginPath(); x.arc(n / 2 - 2.5, n / 2 - 2.5, 2, 0, TAU); x.fill();
    });
    lightSpr = mk(256, function (x, n) {
      var g = x.createRadialGradient(n / 2, n / 2, 0, n / 2, n / 2, n / 2);
      g.addColorStop(0, 'rgba(255,255,255,0.5)'); g.addColorStop(0.5, 'rgba(255,255,255,0.14)'); g.addColorStop(1, 'rgba(255,255,255,0)');
      x.fillStyle = g; x.fillRect(0, 0, n, n);
    });
  }
  function star(x, cx, cy, pts, ro, ri, rot, fill, stroke) {
    x.beginPath();
    for (var i = 0; i < pts * 2; i++) {
      var r = i % 2 ? ri : ro, a = rot + i * Math.PI / pts;
      i ? x.lineTo(cx + Math.cos(a) * r, cy + Math.sin(a) * r) : x.moveTo(cx + Math.cos(a) * r, cy + Math.sin(a) * r);
    }
    x.closePath(); x.fillStyle = fill; x.fill();
    if (stroke) { x.strokeStyle = stroke; x.lineWidth = 1; x.stroke(); }
  }

  /* ---------- fondo de la carpa (se pinta una vez por tamaño) ---------- */
  var bgCache = { size: 0, cv: null };
  function background(size) {
    if (bgCache.size === size) return bgCache.cv;
    var cv = document.createElement('canvas'), x = cv.getContext('2d');
    cv.width = cv.height = size; var k = size / W;
    var g = x.createRadialGradient(size / 2, size * 0.48, size * 0.05, size / 2, size / 2, size * 0.75);
    g.addColorStop(0, '#3b1766'); g.addColorStop(0.6, '#231046'); g.addColorStop(1, '#0e0620');
    x.fillStyle = g; x.fillRect(0, 0, size, size);
    // franjas de carpa que se abren desde el centro
    x.save(); x.translate(size / 2, size / 2);
    for (var i = 0; i < 24; i++) {
      x.rotate(TAU / 24);
      x.fillStyle = i % 2 ? 'rgba(255,255,255,0.022)' : 'rgba(255,61,154,0.035)';
      x.beginPath(); x.moveTo(0, 0); x.lineTo(size * 0.9, -size * 0.06); x.lineTo(size * 0.9, size * 0.06); x.closePath(); x.fill();
    }
    x.restore();
    // pista central con aros dorados
    x.strokeStyle = 'rgba(255,200,61,0.16)'; x.lineWidth = 2 * k;
    [0.22, 0.36, 0.47].forEach(function (rr) { x.beginPath(); x.arc(size / 2, size / 2, size * rr, 0, TAU); x.stroke(); });
    x.fillStyle = 'rgba(255,255,255,0.03)';
    for (var gx = 0; gx < 10; gx++) for (var gy = 0; gy < 10; gy++) if ((gx + gy) % 2) x.fillRect(gx * size / 10, gy * size / 10, size / 10, size / 10);
    bgCache = { size: size, cv: cv }; return cv;
  }

  var dark = null;
  function drawStage(cv, w, t, o) {
    o = o || {};
    var ctx = cv.getContext('2d'), size = cv.width, k = size / W, i, c, f;
    if (!foodSpr) makeSprites();
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.drawImage(background(size), 0, 0);
    ctx.setTransform(k, 0, 0, k, 0, 0);

    // focos que barren la pista
    ctx.globalCompositeOperation = 'lighter';
    for (i = 0; i < 3; i++) {
      var lx = W / 2 + Math.cos(t * 0.00031 * (i + 1) + i * 2.1) * 360, ly = H / 2 + Math.sin(t * 0.00027 * (i + 2) + i) * 330;
      ctx.globalAlpha = 0.16 + 0.04 * i;
      ctx.drawImage(lightSpr, lx - 210, ly - 210, 420, 420);
    }
    ctx.globalAlpha = 1; ctx.globalCompositeOperation = 'source-over';

    // paredes de cristal (Laberinto)
    for (i = 0; i < w.rects.length; i++) {
      var r = w.rects[i], gg = ctx.createLinearGradient(r.x, r.y, r.x + r.w, r.y + r.h);
      gg.addColorStop(0, 'rgba(120,235,255,0.55)'); gg.addColorStop(0.5, 'rgba(190,150,255,0.45)'); gg.addColorStop(1, 'rgba(120,235,255,0.55)');
      ctx.fillStyle = gg; ctx.fillRect(r.x, r.y, r.w, r.h);
      ctx.strokeStyle = 'rgba(255,255,255,0.7)'; ctx.lineWidth = 2; ctx.strokeRect(r.x, r.y, r.w, r.h);
      ctx.fillStyle = 'rgba(255,255,255,0.35)';
      var gl = (t * 0.06 + i * 70) % (Math.max(r.w, r.h) + 60) - 30;
      if (r.w > r.h) ctx.fillRect(r.x + gl, r.y + 3, 14, r.h - 6); else ctx.fillRect(r.x + 3, r.y + gl, r.w - 6, 14);
    }

    // baliza: meta o lámpara
    var b = w.beacon;
    if (b && b.kind === 'meta') {
      var pulse = 1 + 0.08 * Math.sin(t * 0.006);
      ctx.strokeStyle = 'rgba(255,211,77,0.9)'; ctx.lineWidth = 6;
      ctx.beginPath(); ctx.arc(b.x, b.y, b.r * pulse, 0, TAU); ctx.stroke();
      ctx.strokeStyle = 'rgba(255,255,255,0.8)'; ctx.setLineDash([14, 12]); ctx.lineWidth = 4;
      ctx.beginPath(); ctx.arc(b.x, b.y, b.r * 0.62 * pulse, 0, TAU); ctx.stroke(); ctx.setLineDash([]);
      star(ctx, b.x, b.y, 5, 22, 9, t * 0.002, '#ffd34d', '#8a5a08');
    }

    // comida
    for (i = 0; i < w.foods.length; i++) {
      f = w.foods[i]; var bob = 1 + 0.12 * Math.sin(t * 0.005 + f.x);
      ctx.drawImage(foodSpr, f.x - 19 * bob, f.y - 19 * bob, 38 * bob, 38 * bob);
    }
    for (i = 0; i < w.bads.length; i++) { f = w.bads[i]; ctx.drawImage(badSpr, f.x - 20, f.y - 20, 40, 40); }

    // sombras
    for (i = 0; i < w.sombras.length; i++) drawSombra(ctx, w.sombras[i], t);

    // esferas
    var top = 0, sel = o.selected;
    for (i = 0; i < w.cs.length; i++) if (w.cs[i].gen > top) top = w.cs[i].gen;
    for (i = 0; i < w.cs.length; i++) drawCreature(ctx, w.cs[i], t, top, sel);
    if (sel) for (i = 0; i < w.cs.length; i++) if (w.cs[i].id === sel) {
      c = w.cs[i];
      ctx.strokeStyle = '#fff'; ctx.lineWidth = 2.5; ctx.setLineDash([6, 6]);
      ctx.beginPath(); ctx.arc(c.x, c.y, c.g.r * VS + 12, 0, TAU); ctx.stroke(); ctx.setLineDash([]);
      ctx.font = 'bold 22px sans-serif'; ctx.textAlign = 'center'; ctx.fillStyle = '#fff';
      ctx.fillText(c.name + ' · gen. ' + c.gen, Math.min(Math.max(c.x, 110), W - 110), c.y - c.g.r * VS - 26);
    }

    // apagón
    if (b && b.kind === 'lampara') {
      var vis = Math.min(size, 1000);
      if (!dark) dark = document.createElement('canvas');
      if (dark.width !== size) { dark.width = size; dark.height = size; }
      var d = dark.getContext('2d'); d.setTransform(k, 0, 0, k, 0, 0);
      d.globalCompositeOperation = 'source-over'; d.clearRect(0, 0, W, H);
      d.fillStyle = 'rgba(6,2,16,0.84)'; d.fillRect(0, 0, W, H);
      d.globalCompositeOperation = 'destination-out';
      var hole = d.createRadialGradient(b.x, b.y, 20, b.x, b.y, b.r * 1.15);
      hole.addColorStop(0, 'rgba(0,0,0,1)'); hole.addColorStop(0.6, 'rgba(0,0,0,0.85)'); hole.addColorStop(1, 'rgba(0,0,0,0)');
      d.fillStyle = hole; d.fillRect(b.x - 400, b.y - 400, 800, 800);
      for (i = 0; i < w.cs.length; i++) {
        c = w.cs[i]; var hl = d.createRadialGradient(c.x, c.y, 2, c.x, c.y, 46);
        hl.addColorStop(0, 'rgba(0,0,0,0.75)'); hl.addColorStop(1, 'rgba(0,0,0,0)');
        d.fillStyle = hl; d.fillRect(c.x - 48, c.y - 48, 96, 96);
      }
      ctx.setTransform(1, 0, 0, 1, 0, 0); ctx.drawImage(dark, 0, 0);
      ctx.setTransform(k, 0, 0, k, 0, 0);
      var lg = ctx.createRadialGradient(b.x, b.y, 0, b.x, b.y, 40);
      lg.addColorStop(0, 'rgba(255,244,190,1)'); lg.addColorStop(1, 'rgba(255,200,80,0)');
      ctx.fillStyle = lg; ctx.fillRect(b.x - 44, b.y - 44, 88, 88);
    }

    // bombillas del borde (marquesina)
    var n = 36;
    for (i = 0; i < n * 4; i++) {
      var side = Math.floor(i / n), p = (i % n + 0.5) / n * W, bx, by;
      bx = side === 0 ? p : side === 1 ? W - 8 : side === 2 ? W - p : 8;
      by = side === 0 ? 8 : side === 1 ? p : side === 2 ? H - 8 : H - p;
      var on = ((i + Math.floor(t / 160)) % 3) === 0;
      ctx.fillStyle = on ? '#ffe08a' : 'rgba(255,61,154,0.55)';
      ctx.beginPath(); ctx.arc(bx, by, on ? 5.2 : 3.6, 0, TAU); ctx.fill();
    }
    // viñeta
    var vg = ctx.createRadialGradient(W / 2, H / 2, W * 0.42, W / 2, H / 2, W * 0.75);
    vg.addColorStop(0, 'rgba(0,0,0,0)'); vg.addColorStop(1, 'rgba(8,2,20,0.6)');
    ctx.fillStyle = vg; ctx.fillRect(0, 0, W, H);

    if (o.glitch > 0) glitch(cv, ctx, o.glitch);
    ctx.setTransform(1, 0, 0, 1, 0, 0);
  }

  function drawSombra(ctx, s, t) {
    ctx.save(); ctx.translate(s.x, s.y);
    var gg = ctx.createRadialGradient(0, 0, 4, 0, 0, s.r * 1.5);
    gg.addColorStop(0, 'rgba(10,0,24,0.95)'); gg.addColorStop(0.7, 'rgba(40,10,70,0.8)'); gg.addColorStop(1, 'rgba(90,40,140,0)');
    ctx.fillStyle = gg; ctx.beginPath();
    for (var i = 0; i <= 16; i++) {
      var a = i / 16 * TAU, rr = s.r * (1.1 + 0.16 * Math.sin(t * 0.006 + i * 1.9));
      i ? ctx.lineTo(Math.cos(a) * rr, Math.sin(a) * rr) : ctx.moveTo(Math.cos(a) * rr, Math.sin(a) * rr);
    }
    ctx.closePath(); ctx.fill();
    ctx.fillStyle = '#e9dcff';
    for (var e = -1; e <= 1; e += 2) {
      ctx.beginPath(); ctx.ellipse(Math.cos(s.a) * 9 + Math.cos(s.a + 1.57) * 8 * e, Math.sin(s.a) * 9 + Math.sin(s.a + 1.57) * 8 * e, 4, 6, s.a, 0, TAU); ctx.fill();
    }
    ctx.restore();
  }

  var EYE_OFF = { 1: [0], 2: [-0.55, 0.55], 3: [-0.95, 0, 0.95], 4: [-0.5, 0.5, -1.9, 1.9] };
  function drawCreature(ctx, c, t, topGen, sel) {
    var g = c.g, r = g.r, grow = Math.min(1, 0.25 + c.age * 2.2), lowE = c.e < 18;
    ctx.save(); ctx.translate(c.x, c.y); ctx.scale(VS, VS);
    if (lowE) ctx.globalAlpha = 0.65 + 0.35 * Math.sin(t * 0.012);
    // sombra en el suelo
    ctx.fillStyle = 'rgba(0,0,0,0.28)'; ctx.beginPath(); ctx.ellipse(2, r * 0.8, r * 0.95 * grow, r * 0.38 * grow, 0, 0, TAU); ctx.fill();
    ctx.scale(grow, grow);
    // púas
    if (g.spk > 0) {
      ctx.fillStyle = 'hsl(' + (352 + g.hue) + ',70%,24%)';
      for (var i = 0; i < g.spk; i++) {
        var a = c.h + 2.4 + i * (TAU - 1.6) / Math.max(1, g.spk) + 0.2;
        ctx.beginPath();
        ctx.moveTo(Math.cos(a - 0.17) * (r - 1), Math.sin(a - 0.17) * (r - 1));
        ctx.lineTo(Math.cos(a) * (r + 6 + r * 0.18), Math.sin(a) * (r + 6 + r * 0.18));
        ctx.lineTo(Math.cos(a + 0.17) * (r - 1), Math.sin(a + 0.17) * (r - 1));
        ctx.closePath(); ctx.fill();
      }
    }
    // órbitas
    for (var k = 0; k < g.orb; k++) {
      var oa = t * 0.0022 + k * TAU / g.orb;
      ctx.drawImage(bodySprite(g.hue), Math.cos(oa) * (r + 9) - 3.2, Math.sin(oa) * (r + 9) - 3.2, 6.4, 6.4);
    }
    ctx.drawImage(bodySprite(g.hue), -r, -r, r * 2, r * 2);
    // ojos
    var offs = EYE_OFF[g.eyes] || EYE_OFF[2], er = Math.max(2.4, r * 0.27);
    for (var j = 0; j < offs.length; j++) {
      var ea = c.h + offs[j], ex = Math.cos(ea) * r * 0.52, ey = Math.sin(ea) * r * 0.52;
      ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.arc(ex, ey, er, 0, TAU); ctx.fill();
      ctx.fillStyle = '#220a1c'; ctx.beginPath(); ctx.arc(ex + Math.cos(c.h) * er * 0.38, ey + Math.sin(c.h) * er * 0.38, er * 0.55, 0, TAU); ctx.fill();
    }
    if (c.gen === topGen) { ctx.strokeStyle = 'rgba(255,215,90,0.9)'; ctx.lineWidth = 1.6; ctx.beginPath(); ctx.arc(0, 0, r + 4.5, 0, TAU); ctx.stroke(); }
    ctx.restore();
  }

  function glitch(cv, ctx, amt) {
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    var s = cv.width, n = 5, i;
    for (i = 0; i < n; i++) {
      var y = Math.random() * s * 0.9, h = s * (0.015 + Math.random() * 0.05), dx = (Math.random() - 0.5) * s * 0.12 * amt;
      ctx.drawImage(cv, 0, y, s, h, dx, y, s, h);
    }
    ctx.fillStyle = 'rgba(61,232,255,' + (0.07 * amt) + ')'; ctx.fillRect(0, 0, s, s);
  }

  /* ---------- Maese Rubí ---------- */
  function drawHost(cv, t, mood, look, talk) {
    var ctx = cv.getContext('2d'), S = cv.width, cx = S / 2, R = S * 0.27;
    ctx.setTransform(1, 0, 0, 1, 0, 0); ctx.clearRect(0, 0, S, S);
    var bob = Math.sin(t * 0.0021) * S * 0.022, cy = S * 0.52 + bob;
    // resplandor
    var gl = ctx.createRadialGradient(cx, cy, R * 0.6, cx, cy, S * 0.52);
    gl.addColorStop(0, 'rgba(255,61,110,0.35)'); gl.addColorStop(1, 'rgba(255,61,110,0)');
    ctx.fillStyle = gl; ctx.fillRect(0, 0, S, S);
    // aro dorado (parte de atrás)
    ctx.strokeStyle = '#ffc83d'; ctx.lineWidth = S * 0.032;
    ctx.beginPath(); ctx.ellipse(cx, cy - R * 0.05, R * 1.42, R * 0.38, -0.22, Math.PI, TAU); ctx.stroke();
    // cuerpo
    ctx.drawImage(bodySprite(-3), cx - R, cy - R, R * 2, R * 2);
    // aro dorado (parte de adelante)
    ctx.beginPath(); ctx.ellipse(cx, cy - R * 0.05, R * 1.42, R * 0.38, -0.22, 0, Math.PI); ctx.stroke();
    // estrella flotante
    star(ctx, cx, cy - R - S * 0.1 + Math.sin(t * 0.003) * 3, 5, S * 0.07, S * 0.03, t * 0.0015, '#ffd34d', '#8a5a08');
    // moño
    var by = cy + R * 1.02;
    ctx.fillStyle = '#ff3d9a'; ctx.strokeStyle = '#7a0f45'; ctx.lineWidth = 2;
    ctx.beginPath(); ctx.moveTo(cx, by); ctx.lineTo(cx - R * 0.55, by - R * 0.3); ctx.lineTo(cx - R * 0.55, by + R * 0.3); ctx.closePath(); ctx.fill(); ctx.stroke();
    ctx.beginPath(); ctx.moveTo(cx, by); ctx.lineTo(cx + R * 0.55, by - R * 0.3); ctx.lineTo(cx + R * 0.55, by + R * 0.3); ctx.closePath(); ctx.fill(); ctx.stroke();
    ctx.fillStyle = '#ffc83d'; ctx.beginPath(); ctx.arc(cx, by, R * 0.13, 0, TAU); ctx.fill(); ctx.stroke();
    // mejillas
    ctx.fillStyle = 'rgba(255,150,190,0.45)';
    ctx.beginPath(); ctx.ellipse(cx - R * 0.62, cy + R * 0.22, R * 0.15, R * 0.09, 0, 0, TAU); ctx.fill();
    ctx.beginPath(); ctx.ellipse(cx + R * 0.62, cy + R * 0.22, R * 0.15, R * 0.09, 0, 0, TAU); ctx.fill();
    // ojos
    var blink = (t % 4200) < 130, ew = R * (mood === 'excited' ? 0.27 : 0.23), eh = R * (mood === 'excited' ? 0.34 : 0.29);
    for (var s = -1; s <= 1; s += 2) {
      var ex = cx + s * R * 0.38, ey = cy - R * 0.14;
      if (mood === 'proud' || blink) {
        ctx.strokeStyle = '#2a0710'; ctx.lineWidth = R * 0.07; ctx.lineCap = 'round';
        ctx.beginPath(); ctx.arc(ex, ey + R * 0.02, ew * 0.8, mood === 'proud' ? Math.PI * 1.1 : Math.PI * 0.05, mood === 'proud' ? Math.PI * 1.9 : Math.PI * 0.95); ctx.stroke();
      } else {
        ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.ellipse(ex, ey, ew, eh, 0, 0, TAU); ctx.fill();
        ctx.fillStyle = '#240812'; ctx.beginPath(); ctx.arc(ex + look.x * ew * 0.45, ey + look.y * eh * 0.4, ew * 0.58, 0, TAU); ctx.fill();
        ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.arc(ex + look.x * ew * 0.45 - ew * 0.18, ey + look.y * eh * 0.4 - eh * 0.2, ew * 0.18, 0, TAU); ctx.fill();
      }
      if (mood === 'worried') {
        ctx.strokeStyle = '#2a0710'; ctx.lineWidth = R * 0.07; ctx.lineCap = 'round';
        ctx.beginPath(); ctx.moveTo(ex - s * ew * 1.1, ey - eh * 1.5); ctx.lineTo(ex + s * ew * 0.9, ey - eh * 1.15 - R * 0.1); ctx.stroke();
      }
    }
    // boca
    var my = cy + R * 0.34, open = talk ? 0.4 + 0.6 * Math.abs(Math.sin(t * 0.016)) : 0;
    ctx.strokeStyle = '#2a0710'; ctx.lineWidth = R * 0.07; ctx.lineCap = 'round';
    if (mood === 'worried' && !talk) {
      ctx.beginPath(); ctx.moveTo(cx - R * 0.2, my + R * 0.06); ctx.quadraticCurveTo(cx, my - R * 0.1, cx + R * 0.2, my + R * 0.06); ctx.stroke();
    } else if (talk || mood === 'excited') {
      var mh = R * (0.12 + 0.26 * (talk ? open : 0.8));
      ctx.fillStyle = '#3a0716'; ctx.beginPath(); ctx.ellipse(cx, my - R * 0.04, R * 0.3, mh, 0, 0, Math.PI); ctx.closePath(); ctx.fill();
      ctx.fillStyle = '#ff6f8f'; ctx.beginPath(); ctx.ellipse(cx, my - R * 0.04 + mh * 0.72, R * 0.17, mh * 0.3, 0, Math.PI, TAU); ctx.fill();
    } else {
      ctx.beginPath(); ctx.arc(cx, my - R * 0.14, R * 0.3, Math.PI * 0.2, Math.PI * 0.8); ctx.stroke();
    }
  }

  root.Draw = { drawStage: drawStage, drawHost: drawHost, bodySprite: bodySprite, star: star };
})(typeof window !== 'undefined' ? window : globalThis);
