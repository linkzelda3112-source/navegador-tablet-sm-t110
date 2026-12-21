/* Circo Bermellón — motor de evolución (sin DOM, funciona en el teléfono y en node).
   Esferas rojas con genes y un cerebro neuronal pequeño. Se reproducen por gemación con mutaciones;
   quien come mejor y esquiva mejor deja más descendientes. Las "aventuras" cambian las reglas del mundo
   y por eso cambian lo que la selección natural premia. */
(function (root) {
  'use strict';
  var TAU = Math.PI * 2, PI = Math.PI;
  var W = 1000, H = 1000, DT = 1 / 30;
  var NI = 10, NH = 8, NO = 2;
  var O_B1 = NH * NI, O_W2 = O_B1 + NH, O_B2 = O_W2 + NO * NH, NW = O_B2 + NO; // 106 pesos

  var P = {
    foodE: 30, badE: 22, maxPop: 70, minPop: 9, startPop: 26, foodCap: 90,
    baseFood: 6.5, lifeMin: 70, lifeVar: 40, reproFrac: 0.78, reproCost: 0.45, childFrac: 0.34, reproCd: 7,
    goalE: 42
  };
  var LIM = {
    r: [7, 20], hue: [-16, 16], spd: [45, 150], vis: [90, 340],
    eyes: [1, 4], spk: [0, 8], orb: [0, 3]
  };
  var FLOATS = ['r', 'hue', 'spd', 'vis'], INTS = ['eyes', 'spk', 'orb'];

  /* ---------- utilidades ---------- */
  function rnd(w) {
    w.rs = (w.rs + 0x6D2B79F5) | 0;
    var t = Math.imul(w.rs ^ (w.rs >>> 15), 1 | w.rs);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  }
  function gauss(w) { var u = 1 - rnd(w), v = rnd(w); return Math.sqrt(-2 * Math.log(u)) * Math.cos(TAU * v); }
  function clamp(v, a, b) { return v < a ? a : v > b ? b : v; }
  function wrapA(a) { while (a > PI) a -= TAU; while (a < -PI) a += TAU; return a; }
  function rr(w, a, b) { return a + (b - a) * rnd(w); }

  var SY1 = ['Pom', 'Bol', 'Tiri', 'Fiz', 'Mur', 'Zun', 'Rab', 'Kiki', 'Don', 'Lu', 'Nef', 'Chi', 'Ba', 'Tor', 'Pip', 'Gru', 'Mim', 'Sal', 'Quin', 'Vel'];
  var SY2 = ['bo', 'ta', 'ni', 'lo', 'pi', 'mu', 'ra', 'zo', 'fa', 'ke', 'di', 'su', 'be', 'to', 'li', 'na'];
  function nameOf(id) {
    var a = (id * 2654435761 >>> 0), b = (id * 40503 + 17) >>> 0;
    return SY1[a % SY1.length] + SY2[b % SY2.length];
  }

  /* ---------- genes y cerebro ---------- */
  function instinctBrain(w) {
    var v = new Array(NW), i;
    for (i = 0; i < NW; i++) v[i] = gauss(w) * 0.32;
    function set(h, inp, val) { v[h * NI + inp] = val; }
    // oculta 0: gira hacia la comida; 1: avanza si hay comida cerca; 2: se aleja del peligro
    // 3: rodea paredes; 4: frena ante una pared de frente; 5: sigue la baliza
    set(0, 0, 2.2); set(1, 1, 2.0); set(2, 2, 2.4); set(3, 7, 1.8); set(3, 5, -1.8);
    set(4, 6, -2.0); set(5, 8, 2.2);
    v[O_W2 + 0 * NH + 0] = 1.5; v[O_W2 + 0 * NH + 2] = -1.3; v[O_W2 + 0 * NH + 3] = 1.5; v[O_W2 + 0 * NH + 5] = 0.9;
    v[O_W2 + 1 * NH + 1] = 0.6; v[O_W2 + 1 * NH + 4] = -0.9; v[O_W2 + 1 * NH + 5] = 0.3;
    v[O_B2 + 1] = 0.7;
    return v;
  }
  function newGenes(w) {
    return {
      r: rr(w, 9, 14), hue: gauss(w) * 5, spd: rr(w, 70, 105), vis: rr(w, 170, 230),
      eyes: 1 + Math.floor(rnd(w) * 3), spk: rnd(w) < 0.3 ? 1 : 0, orb: rnd(w) < 0.3 ? 1 : 0,
      w: instinctBrain(w)
    };
  }
  function clampGenes(g) {
    var i, k;
    for (i = 0; i < FLOATS.length; i++) { k = FLOATS[i]; g[k] = clamp(g[k], LIM[k][0], LIM[k][1]); }
    for (i = 0; i < INTS.length; i++) { k = INTS[i]; g[k] = clamp(Math.round(g[k]), LIM[k][0], LIM[k][1]); }
    return g;
  }
  function mutate(w, g) {
    var c = { w: g.w.slice() }, i, k, big = rnd(w) < 0.02 ? 3 : 1;
    for (i = 0; i < FLOATS.length; i++) {
      k = FLOATS[i];
      c[k] = g[k] + (rnd(w) < 0.4 ? gauss(w) * 0.07 * big * (LIM[k][1] - LIM[k][0]) : 0);
    }
    for (i = 0; i < INTS.length; i++) {
      k = INTS[i]; c[k] = g[k];
      if (rnd(w) < 0.09 * big) c[k] += rnd(w) < 0.5 ? -1 : 1;
    }
    for (i = 0; i < NW; i++) {
      if (rnd(w) < 0.1) c.w[i] += gauss(w) * 0.3 * big;
      if (rnd(w) < 0.004) c.w[i] = gauss(w) * 0.8;
    }
    return clampGenes(c);
  }
  function eMax(g) { return 70 + 5 * g.r; }
  function basalCost(g) { return 0.9 + 0.045 * g.r + 0.22 * g.eyes + 0.16 * g.spk + 0.45 * g.orb + g.vis * 0.0016; }

  /* ---------- aventuras ---------- */
  var ADV = {
    libre: { id: 'libre', name: 'Función libre', dur: 0, foodMul: 1, visMul: 1, sombras: 0, bad: 0, walls: false, beacon: null, wind: false, rain: false },
    carrera: { id: 'carrera', name: 'La Gran Carrera de Globos', dur: 75, foodMul: 0.65, visMul: 1, sombras: 0, bad: 0, walls: false, beacon: 'meta', wind: false, rain: false },
    laberinto: { id: 'laberinto', name: 'El Laberinto de Espejos', dur: 80, foodMul: 0.95, visMul: 1, sombras: 0, bad: 0, walls: true, beacon: null, wind: false, rain: false },
    confeti: { id: 'confeti', name: 'La Tormenta de Confeti', dur: 70, foodMul: 0.8, visMul: 0.65, sombras: 0, bad: 0, walls: false, beacon: null, wind: true, rain: true },
    sombras: { id: 'sombras', name: 'La Función de las Sombras', dur: 75, foodMul: 1.1, visMul: 1, sombras: 4, bad: 0, walls: false, beacon: null, wind: false, rain: false },
    banquete: { id: 'banquete', name: 'El Banquete Imposible', dur: 70, foodMul: 2.4, visMul: 1, sombras: 0, bad: 0.45, walls: false, beacon: null, wind: false, rain: false },
    apagon: { id: 'apagon', name: 'El Gran Apagón', dur: 75, foodMul: 0.9, visMul: 0.35, sombras: 0, bad: 0, walls: false, beacon: 'lampara', wind: false, rain: false }
  };
  var ADV_LIST = ['carrera', 'laberinto', 'confeti', 'sombras', 'banquete', 'apagon'];

  /* ---------- mundo ---------- */
  function blankStat() { return { food: 0, bad: 0, goal: 0, dmg: 0, dodge: 0, bump: 0, kids: 0, dist: 0 }; }

  function addRec(w, c) {
    var g = c.g;
    w.rec[c.id] = { id: c.id, p: c.p, g: c.gen, b: w.tick, d: 0,
      tr: [round2(g.r), round2(g.hue), g.spk, g.eyes, g.orb, round2(g.spd), round2(g.vis)] };
  }
  function round2(v) { return Math.round(v * 100) / 100; }

  function spawnCreature(w, g, parent, x, y, e) {
    var c = {
      id: w.nextId++, p: parent ? parent.id : 0, gen: parent ? parent.gen + 1 : 1,
      x: x, y: y, h: rnd(w) * TAU, e: e, age: 0, life: P.lifeMin + rnd(w) * P.lifeVar,
      cd: P.reproCd * (0.5 + rnd(w)), g: g, st: blankStat(), born: w.tick, alive: true, nm: 0
    };
    c.name = nameOf(c.id);
    w.cs.push(c);
    addRec(w, c);
    if (c.gen > w.maxGen) w.maxGen = c.gen;
    return c;
  }

  function newWorld(seed) {
    var w = {
      v: 1, rs: (seed || 12345) | 0, tick: 0, nextId: 1, maxGen: 1,
      cs: [], foods: [], bads: [], sombras: [], rects: [], rec: {}, hof: [], series: [], events: [],
      adv: null, nextAdv: 20 * 30, lastAdv: '', beacon: null, wind: { a: 0, s: 0 },
      fAcc: 0, rainT: 0, rescueCd: 0, ext: { eyes: 3, spk: 1, orb: 1, r: 14, spd: 105, vis: 230 },
      flags: { crisis: false, boom: false }, tot: { born: 0, died: 0, adv: 0 }, gens: 0
    };
    var i;
    for (i = 0; i < P.startPop; i++) spawnCreature(w, newGenes(w), null, rr(w, 80, W - 80), rr(w, 80, H - 80), 70);
    for (i = 0; i < 40; i++) spawnFood(w, false);
    return w;
  }

  function insideRects(w, x, y, pad) {
    for (var i = 0; i < w.rects.length; i++) {
      var r = w.rects[i];
      if (x > r.x - pad && x < r.x + r.w + pad && y > r.y - pad && y < r.y + r.h + pad) return true;
    }
    return false;
  }
  function blocked(w, x, y) { return x < 0 || y < 0 || x > W || y > H || (w.rects.length && insideRects(w, x, y, 0)); }

  function spawnFood(w, bad, cx, cy, rad) {
    var tries = 0, x, y;
    do {
      if (cx !== undefined) { x = cx + gauss(w) * rad; y = cy + gauss(w) * rad; }
      else { x = rr(w, 30, W - 30); y = rr(w, 30, H - 30); }
      tries++;
    } while ((x < 20 || y < 20 || x > W - 20 || y > H - 20 || insideRects(w, x, y, 10)) && tries < 12);
    if (tries >= 12 && (x < 20 || y < 20 || x > W - 20 || y > H - 20)) return;
    (bad ? w.bads : w.foods).push({ x: x, y: y, t: w.tick });
  }

  /* ---------- aventuras: preparar y terminar ---------- */
  function buildWalls(w) {
    var rows = [270, 500, 730], i, gap, gw = 190, th = 26;
    w.rects = [];
    for (i = 0; i < rows.length; i++) {
      gap = rr(w, 160, W - 160 - gw);
      if (gap > 40) w.rects.push({ x: 0, y: rows[i] - th / 2, w: gap, h: th });
      if (gap + gw < W - 40) w.rects.push({ x: gap + gw, y: rows[i] - th / 2, w: W - gap - gw, h: th });
    }
    // dos pilares sueltos para que no sea solo un pasillo
    w.rects.push({ x: rr(w, 200, 700), y: 360, w: th, h: 90 });
    w.rects.push({ x: rr(w, 200, 700), y: 590, w: th, h: 90 });
    w.foods = w.foods.filter(function (f) { return !insideRects(w, f.x, f.y, 12); });
    w.cs.forEach(function (c) { if (insideRects(w, c.x, c.y, c.g.r)) { c.y += 40; } });
  }
  function moveBeacon(w) {
    var b = w.beacon;
    if (!b) return;
    if (b.kind === 'meta') {
      var nx, ny, tries = 0;
      do { nx = rr(w, 100, W - 100); ny = rr(w, 100, H - 100); tries++; }
      while (Math.hypot(nx - b.x, ny - b.y) < 450 && tries < 10);
      b.x = nx; b.y = ny; b.t = w.tick;
    }
  }
  function startAdventure(w, id) {
    var a = ADV[id], i;
    w.adv = { id: id, t0: w.tick, tEnd: w.tick + a.dur * 30, mid: false, goalBy: 0 };
    w.lastAdv = id; w.tot.adv++;
    w.cs.forEach(function (c) { c.st = blankStat(); });
    if (a.walls) buildWalls(w);
    if (a.sombras) {
      w.sombras = [];
      for (i = 0; i < a.sombras; i++) w.sombras.push({ x: rr(w, 100, W - 100), y: rr(w, 100, H - 100), vx: 0, vy: 0, r: 26, a: rnd(w) * TAU });
    }
    if (a.beacon === 'meta') w.beacon = { kind: 'meta', x: W / 2, y: H / 2, r: 62, t: w.tick }, moveBeacon(w);
    if (a.beacon === 'lampara') w.beacon = { kind: 'lampara', x: W / 2, y: H / 2, r: 250, wx: W / 2, wy: H / 2, t: w.tick };
    if (a.wind) w.wind = { a: rnd(w) * TAU, s: 30 };
    w.events.push({ k: 'adv_start', id: id, name: a.name });
  }
  var METRIC = {
    carrera: function (s) { return s.goal * 100 + s.food; },
    laberinto: function (s) { return s.food - s.bump * 0.15; },
    confeti: function (s) { return s.food; },
    sombras: function (s) { return s.dodge * 0.05 + s.food - s.dmg * 0.1; },
    banquete: function (s) { return s.food - s.bad * 3; },
    apagon: function (s) { return s.food; }
  };
  var TITLE = {
    carrera: 'Campeón del Gran Galope', laberinto: 'Estrella del Laberinto', confeti: 'Rey del Confeti',
    sombras: 'Esquivador de Sombras', banquete: 'Paladar de Oro', apagon: 'Faro del Apagón'
  };
  function endAdventure(w) {
    var id = w.adv.id, best = null, bs = 0.0001, i, c, s, f = METRIC[id];
    for (i = 0; i < w.cs.length; i++) {
      c = w.cs[i]; s = f(c.st);
      if (s > bs) { bs = s; best = c; }
    }
    var medal = null;
    if (best) {
      medal = { id: best.id, name: best.name, gen: best.gen, title: TITLE[id], st: JSON.parse(JSON.stringify(best.st)), p: best.p };
      addHof(w, best, TITLE[id], ADV[id].name);
    }
    w.events.push({ k: 'adv_end', id: id, name: ADV[id].name, medal: medal });
    w.adv = null; w.rects = []; w.sombras = []; w.bads = []; w.beacon = null; w.wind = { a: 0, s: 0 };
    w.nextAdv = w.tick + Math.round(rr(w, 22, 38) * 30);
  }
  function addHof(w, c, title, advName) {
    w.hof.unshift({
      id: c.id, name: c.name, gen: c.gen, title: title, adv: advName, tick: w.tick,
      g: { r: c.g.r, hue: c.g.hue, spd: c.g.spd, vis: c.g.vis, eyes: c.g.eyes, spk: c.g.spk, orb: c.g.orb, w: c.g.w.map(function (v) { return Math.round(v * 1000) / 1000; }) }
    });
    if (w.hof.length > 14) w.hof.length = 14;
  }

  /* ---------- paso de simulación ---------- */
  var INP = new Float64Array(NI), HID = new Float64Array(NH);
  function think(wt) {
    var j, i, s;
    for (j = 0; j < NH; j++) {
      s = wt[O_B1 + j];
      for (i = 0; i < NI; i++) s += wt[j * NI + i] * INP[i];
      HID[j] = Math.tanh(s);
    }
    var o0 = wt[O_B2], o1 = wt[O_B2 + 1];
    for (j = 0; j < NH; j++) { o0 += wt[O_W2 + j] * HID[j]; o1 += wt[O_W2 + NH + j] * HID[j]; }
    think.turn = Math.tanh(o0); think.thr = Math.tanh(o1);
  }
  function clearDist(w, x, y, ang) {
    var ca = Math.cos(ang), sa = Math.sin(ang);
    for (var k = 1; k <= 4; k++) if (blocked(w, x + ca * 22 * k, y + sa * 22 * k)) return (k - 1) / 4;
    return 1;
  }
  function pushOutRects(w, c) {
    var i, r, px, py, dx, dy, d, rad = c.g.r, hit = false;
    for (i = 0; i < w.rects.length; i++) {
      r = w.rects[i];
      px = clamp(c.x, r.x, r.x + r.w); py = clamp(c.y, r.y, r.y + r.h);
      dx = c.x - px; dy = c.y - py; d = Math.sqrt(dx * dx + dy * dy);
      if (d < rad) {
        hit = true;
        if (d > 0.001) { c.x += dx / d * (rad - d); c.y += dy / d * (rad - d); }
        else {
          var l = c.x - r.x, rt = r.x + r.w - c.x, t = c.y - r.y, b = r.y + r.h - c.y, m = Math.min(l, rt, t, b);
          if (m === l) c.x = r.x - rad; else if (m === rt) c.x = r.x + r.w + rad; else if (m === t) c.y = r.y - rad; else c.y = r.y + r.h + rad;
        }
      }
    }
    return hit;
  }
  function removeAt(arr, i) { arr[i] = arr[arr.length - 1]; arr.pop(); }

  function stepCreature(w, c, a, newborn) {
    var g = c.g, vis = g.vis * a.visMul, fov = Math.min(TAU, g.eyes * PI / 2), half = fov / 2, full = fov >= TAU - 0.01;
    var bs = w.beacon;
    if (bs && bs.kind === 'lampara' && Math.hypot(bs.x - c.x, bs.y - c.y) < bs.r) vis = g.vis;
    var vis2 = vis * vis, i, dx, dy, d2, best, bi, ang, f;

    // comida buena más cercana dentro del campo de visión
    best = vis2; bi = -1; var fa = 0;
    for (i = 0; i < w.foods.length; i++) {
      f = w.foods[i]; dx = f.x - c.x; dy = f.y - c.y; d2 = dx * dx + dy * dy;
      if (d2 < best) {
        ang = wrapA(Math.atan2(dy, dx) - c.h);
        if (full || (ang < half && ang > -half)) { best = d2; bi = i; fa = ang; }
      }
    }
    var foodIdx = bi;
    INP[0] = bi >= 0 ? fa / PI : 0; INP[1] = bi >= 0 ? 1 - Math.sqrt(best) / vis : 0;

    // peligro más cercano: caramelos malos y sombras
    best = vis2; bi = -1; var da = 0, badIdx = -1;
    for (i = 0; i < w.bads.length; i++) {
      f = w.bads[i]; dx = f.x - c.x; dy = f.y - c.y; d2 = dx * dx + dy * dy;
      if (d2 < best) {
        ang = wrapA(Math.atan2(dy, dx) - c.h);
        if (full || (ang < half && ang > -half)) { best = d2; bi = i; da = ang; badIdx = i; }
      }
    }
    for (i = 0; i < w.sombras.length; i++) {
      f = w.sombras[i]; dx = f.x - c.x; dy = f.y - c.y; d2 = dx * dx + dy * dy;
      if (d2 < best) {
        ang = wrapA(Math.atan2(dy, dx) - c.h);
        if (full || (ang < half && ang > -half)) { best = d2; bi = 1000 + i; da = ang; }
      }
    }
    INP[2] = bi >= 0 ? da / PI : 0; INP[3] = bi >= 0 ? 1 - Math.sqrt(best) / vis : 0;

    // bigotes: libre a los lados y al frente
    if (w.rects.length || c.x < 120 || c.y < 120 || c.x > W - 120 || c.y > H - 120) {
      INP[5] = clearDist(w, c.x, c.y, c.h - 0.6); INP[6] = clearDist(w, c.x, c.y, c.h); INP[7] = clearDist(w, c.x, c.y, c.h + 0.6);
    } else { INP[5] = 1; INP[6] = 1; INP[7] = 1; }
    INP[4] = c.e / eMax(g);

    // baliza (meta o lámpara): se percibe desde lejos, como una luz
    if (bs) {
      dx = bs.x - c.x; dy = bs.y - c.y;
      INP[8] = wrapA(Math.atan2(dy, dx) - c.h) / PI; INP[9] = clamp(1 - Math.sqrt(dx * dx + dy * dy) / 800, 0, 1);
    } else { INP[8] = 0; INP[9] = 0; }

    think(g.w);
    var turn = think.turn + (rnd(w) - 0.5) * 0.3, thr = (think.thr + 1) / 2;
    c.h = wrapA(c.h + turn * (4.6 - g.r * 0.09) * DT);
    var spd = thr * g.spd * (1 - 0.02 * g.spk) * (c.e < 8 ? 0.6 : 1);
    var ox = c.x, oy = c.y;
    c.x += Math.cos(c.h) * spd * DT; c.y += Math.sin(c.h) * spd * DT;
    if (a.wind) { c.x += Math.cos(w.wind.a) * w.wind.s * DT * (12 / g.r); c.y += Math.sin(w.wind.a) * w.wind.s * DT * (12 / g.r); }
    var bump = false, rad = g.r;
    if (c.x < rad) { c.x = rad; bump = true; } else if (c.x > W - rad) { c.x = W - rad; bump = true; }
    if (c.y < rad) { c.y = rad; bump = true; } else if (c.y > H - rad) { c.y = H - rad; bump = true; }
    if (w.rects.length && pushOutRects(w, c)) bump = true;
    if (bump) { c.st.bump++; c.e -= 0.04; }
    c.st.dist += Math.hypot(c.x - ox, c.y - oy);
    c.nm = spd;

    // gasto de energía
    c.e -= (basalCost(g) + 0.0004 * spd * spd * (g.r / 12)) * DT;

    // comer
    var reach = g.r + 5 + g.orb * 4;
    if (foodIdx >= 0 && foodIdx < w.foods.length) {
      f = w.foods[foodIdx]; dx = f.x - c.x; dy = f.y - c.y;
      if (dx * dx + dy * dy < reach * reach) { removeAt(w.foods, foodIdx); c.e = Math.min(eMax(g), c.e + P.foodE); c.st.food++; w.eaten++; }
    }
    if (badIdx >= 0 && badIdx < w.bads.length) {
      f = w.bads[badIdx]; dx = f.x - c.x; dy = f.y - c.y;
      if (dx * dx + dy * dy < reach * reach) { removeAt(w.bads, badIdx); c.e -= P.badE; c.st.bad++; }
    }
    // sombras: daño al contacto; púas lo reducen
    for (i = 0; i < w.sombras.length; i++) {
      f = w.sombras[i]; dx = f.x - c.x; dy = f.y - c.y; d2 = Math.sqrt(dx * dx + dy * dy);
      if (d2 < f.r + rad) { var red = Math.max(0.15, 1 - 0.1 * g.spk); c.e -= 22 * red * DT; c.st.dmg += 22 * red * DT; }
      else if (d2 < f.r + rad + 45) c.st.dodge++;
    }
    // meta de la carrera
    if (bs && bs.kind === 'meta') {
      dx = bs.x - c.x; dy = bs.y - c.y;
      if (dx * dx + dy * dy < (bs.r + rad) * (bs.r + rad)) {
        c.e = Math.min(eMax(g), c.e + P.goalE); c.st.goal++;
        if (w.adv) w.adv.goalBy = c.id;
        w.events.push({ k: 'goal', id: c.id, name: c.name, gen: c.gen });
        moveBeacon(w);
      }
    }
    // reproducción por gemación
    c.age += DT; c.cd -= DT;
    if (!newborn && c.e >= P.reproFrac * eMax(g) && c.age > 10 && c.cd <= 0 && w.cs.length + w.born.length < P.maxPop) {
      var cg = mutate(w, g), ang2 = rnd(w) * TAU;
      c.e -= P.reproCost * eMax(g); c.cd = P.reproCd; c.st.kids++;
      var kid = {
        id: w.nextId++, p: c.id, gen: c.gen + 1, x: clamp(c.x + Math.cos(ang2) * rad * 2.6, 10, W - 10), y: clamp(c.y + Math.sin(ang2) * rad * 2.6, 10, H - 10),
        h: rnd(w) * TAU, e: P.childFrac * eMax(cg), age: 0, life: P.lifeMin + rnd(w) * P.lifeVar, cd: P.reproCd, g: cg, st: blankStat(), born: w.tick, alive: true, nm: 0
      };
      kid.name = nameOf(kid.id);
      w.born.push(kid); addRec(w, kid); w.tot.born++;
      if (kid.gen > w.maxGen) { w.maxGen = kid.gen; if (kid.gen % 10 === 0) w.events.push({ k: 'gen', gen: kid.gen }); }
      noteTraits(w, kid);
    }
    // muerte
    if (c.e <= 0 || c.age > c.life) { c.alive = false; }
  }

  function noteTraits(w, kid) {
    var g = kid.g, ex = w.ext;
    if (g.eyes > ex.eyes) { ex.eyes = g.eyes; w.events.push({ k: 'trait', t: 'eyes', v: g.eyes, id: kid.id, name: kid.name }); }
    if (g.spk > ex.spk) { ex.spk = g.spk; w.events.push({ k: 'trait', t: 'spk', v: g.spk, id: kid.id, name: kid.name }); }
    if (g.orb > ex.orb) { ex.orb = g.orb; w.events.push({ k: 'trait', t: 'orb', v: g.orb, id: kid.id, name: kid.name }); }
    if (g.r > ex.r * 1.1) { ex.r = g.r; w.events.push({ k: 'trait', t: 'r', v: g.r, id: kid.id, name: kid.name }); }
    if (g.spd > ex.spd * 1.1) { ex.spd = g.spd; w.events.push({ k: 'trait', t: 'spd', v: g.spd, id: kid.id, name: kid.name }); }
    if (g.vis > ex.vis * 1.12) { ex.vis = g.vis; w.events.push({ k: 'trait', t: 'vis', v: g.vis, id: kid.id, name: kid.name }); }
  }

  function updateSombras(w, a) {
    var i, j, s, c, best, d, dx, dy, sp = 62;
    for (i = 0; i < w.sombras.length; i++) {
      s = w.sombras[i]; best = 300; c = null;
      for (j = 0; j < w.cs.length; j++) {
        dx = w.cs[j].x - s.x; dy = w.cs[j].y - s.y; d = Math.sqrt(dx * dx + dy * dy);
        if (d < best) { best = d; c = w.cs[j]; }
      }
      if (c) { s.a += wrapA(Math.atan2(c.y - s.y, c.x - s.x) - s.a) * 2.2 * DT; }
      else { s.a += (rnd(w) - 0.5) * 2 * DT; }
      s.x += Math.cos(s.a) * sp * DT; s.y += Math.sin(s.a) * sp * DT;
      if (s.x < s.r || s.x > W - s.r) { s.a = Math.PI - s.a; s.x = clamp(s.x, s.r, W - s.r); }
      if (s.y < s.r || s.y > H - s.r) { s.a = -s.a; s.y = clamp(s.y, s.r, H - s.r); }
    }
  }

  function spawnFoods(w, a) {
    var rate = P.baseFood * a.foodMul * (w.foods.length < 12 ? 1.4 : 1);
    w.fAcc += rate * DT;
    while (w.fAcc >= 1) {
      w.fAcc -= 1;
      if (w.foods.length + w.bads.length >= P.foodCap) continue;
      if (a.bad && rnd(w) < a.bad) { spawnFood(w, true); continue; }
      if (a.beacon === 'lampara' && w.beacon && rnd(w) < 0.65) spawnFood(w, false, w.beacon.x, w.beacon.y, w.beacon.r * 0.5);
      else spawnFood(w, false);
    }
    if (a.rain) {
      w.rainT -= DT;
      if (w.rainT <= 0) {
        w.rainT = rr(w, 3, 5.5);
        var cx = rr(w, 100, W - 100), cy = rr(w, 100, H - 100), n = 9;
        for (var i = 0; i < n; i++) if (w.foods.length < P.foodCap + 20) spawnFood(w, false, cx, cy, 55);
      }
    }
  }

  function rescue(w) {
    var pool = w.cs.slice().sort(function (a, b) { return b.e - a.e; }), i, src, g, c;
    for (i = 0; i < 4; i++) {
      src = pool.length ? pool[i % Math.min(pool.length, 3)].g : null;
      var h = !src && w.hof.length ? w.hof[Math.floor(rnd(w) * w.hof.length)] : null;
      g = src ? mutate(w, src) : h ? mutate(w, JSON.parse(JSON.stringify(h.g))) : newGenes(w);
      c = spawnCreature(w, g, pool.length ? pool[0] : null, rr(w, 120, W - 120), rr(w, 120, H - 120), 0.5 * eMax(g));
      if (!pool.length) c.gen = Math.max(1, w.maxGen - 3);
    }
    w.events.push({ k: 'rescue', empty: pool.length === 0 });
  }

  function prune(w) {
    var keep = {}, i, id, r, n = 0;
    function mark(id0, depth) {
      var id = id0, d = 0;
      while (id && w.rec[id] && !keep[id] && d < depth) { keep[id] = 1; id = w.rec[id].p; d++; }
    }
    for (i = 0; i < w.cs.length; i++) mark(w.cs[i].id, 100000);
    for (i = 0; i < w.hof.length; i++) mark(w.hof[i].id, 14);
    for (id in w.rec) { if (!keep[id]) delete w.rec[id]; else n++; }
    if (n > 5000) {
      var cut = w.maxGen - 700;
      for (id in w.rec) { r = w.rec[id]; if (r.g < cut && !isAlive(w, r.id)) delete w.rec[id]; }
    }
  }
  function isAlive(w, id) { for (var i = 0; i < w.cs.length; i++) if (w.cs[i].id === id) return true; return false; }

  function summary(w) {
    var n = w.cs.length, s = { n: n, r: 0, spd: 0, vis: 0, eyes: 0, spk: 0, orb: 0, hue: 0, e: 0, gen: 0 }, i, g;
    for (i = 0; i < n; i++) {
      g = w.cs[i].g; s.r += g.r; s.spd += g.spd; s.vis += g.vis; s.eyes += g.eyes; s.spk += g.spk; s.orb += g.orb; s.hue += g.hue; s.e += w.cs[i].e / eMax(g); s.gen += w.cs[i].gen;
    }
    if (n) for (var k in s) if (k !== 'n') s[k] /= n;
    return s;
  }
  function sample(w) {
    var s = summary(w);
    w.series.push({ t: w.tick, n: s.n, mg: w.maxGen, r: round2(s.r), spd: round2(s.spd), vis: round2(s.vis), eyes: round2(s.eyes), spk: round2(s.spk), orb: round2(s.orb), eat: w.eaten });
    if (w.series.length > 480) {
      var out = [];
      for (var i = 0; i + 1 < w.series.length; i += 2) out.push(w.series[i + 1]);
      w.series = out;
    }
  }

  function tick(w) {
    w.tick++;
    var a = ADV[w.adv ? w.adv.id : 'libre'], i, c, k;
    w.born = [];
    if (!w.adv && w.tick >= w.nextAdv) {
      var opts = ADV_LIST.filter(function (x) { return x !== w.lastAdv; });
      startAdventure(w, opts[Math.floor(rnd(w) * opts.length)]);
      a = ADV[w.adv.id];
    } else if (w.adv) {
      if (!w.adv.mid && w.tick > (w.adv.t0 + w.adv.tEnd) / 2) { w.adv.mid = true; w.events.push({ k: 'adv_mid', id: w.adv.id }); }
      if (w.tick >= w.adv.tEnd) { endAdventure(w); a = ADV.libre; }
    }
    if (a.wind) { w.wind.a += gauss(w) * 0.6 * DT; w.wind.s = clamp(w.wind.s + gauss(w) * 8 * DT, 10, 55); }
    if (w.beacon && w.beacon.kind === 'lampara') {
      var b = w.beacon, dx = b.wx - b.x, dy = b.wy - b.y;
      if (dx * dx + dy * dy < 400) { b.wx = rr(w, 220, W - 220); b.wy = rr(w, 220, H - 220); }
      var dd = Math.sqrt(dx * dx + dy * dy) || 1; b.x += dx / dd * 38 * DT; b.y += dy / dd * 38 * DT;
    }
    if (w.sombras.length) updateSombras(w, a);
    spawnFoods(w, a);
    for (i = 0; i < w.cs.length; i++) stepCreature(w, w.cs[i], a, false);
    // bajas y nacimientos
    var alive = [];
    for (i = 0; i < w.cs.length; i++) {
      c = w.cs[i];
      if (c.alive) alive.push(c);
      else { var rc = w.rec[c.id]; if (rc) rc.d = w.tick; w.tot.died++; if (w.foods.length < P.foodCap && c.e <= 0) { /* el cuerpo no deja comida */ } }
    }
    for (i = 0; i < w.born.length; i++) alive.push(w.born[i]);
    w.cs = alive;
    // equilibrio del circo: si casi se extinguen, Maese Rubí improvisa un bis
    w.rescueCd -= DT;
    if (w.cs.length < P.minPop && w.rescueCd <= 0) {
      if (w.cs.length < 5 && !w.flags.crisis) { w.flags.crisis = true; w.events.push({ k: 'crisis', n: w.cs.length }); }
      rescue(w); w.rescueCd = 8;
    }
    if (w.cs.length >= 20) w.flags.crisis = false;
    if (w.cs.length >= 62 && !w.flags.boom) { w.flags.boom = true; w.events.push({ k: 'boom', n: w.cs.length }); }
    if (w.cs.length < 40) w.flags.boom = false;
    if (w.tick % 90 === 0) sample(w);
    if (w.tick % 600 === 0) prune(w);
    if (w.events.length > 300) w.events.splice(0, w.events.length - 300);
  }

  /* ---------- guardado ---------- */
  function r3(v) { return Math.round(v * 1000) / 1000; }
  function packG(g) { return { r: r3(g.r), hue: r3(g.hue), spd: r3(g.spd), vis: r3(g.vis), eyes: g.eyes, spk: g.spk, orb: g.orb, w: g.w.map(r3) }; }
  function toJSON(w) {
    var recs = [], id, r;
    for (id in w.rec) { r = w.rec[id]; recs.push([r.id, r.p, r.g, r.b, r.d].concat(r.tr)); }
    recs.sort(function (a, b) { return b[2] - a[2]; });
    if (recs.length > 4200) recs.length = 4200;
    return JSON.stringify({
      v: 1, rs: w.rs, tick: w.tick, nextId: w.nextId, maxGen: w.maxGen, nextAdv: w.nextAdv, lastAdv: w.lastAdv,
      cs: w.cs.map(function (c) { return { id: c.id, p: c.p, gen: c.gen, x: r3(c.x), y: r3(c.y), h: r3(c.h), e: r3(c.e), age: r3(c.age), life: r3(c.life), cd: r3(c.cd), born: c.born, g: packG(c.g), st: c.st }; }),
      foods: w.foods.map(function (f) { return [Math.round(f.x), Math.round(f.y)]; }),
      hof: w.hof, series: w.series, recs: recs, ext: w.ext, tot: w.tot, eaten: w.eaten
    });
  }
  function fromJSON(txt) {
    var o = JSON.parse(txt), w = newWorld(o.rs);
    w.cs = []; w.foods = []; w.rec = {};
    w.rs = o.rs; w.tick = o.tick; w.nextId = o.nextId; w.maxGen = o.maxGen; w.nextAdv = o.nextAdv; w.lastAdv = o.lastAdv || '';
    o.cs.forEach(function (c) {
      c.alive = true; c.name = nameOf(c.id); c.nm = 0; if (!c.st) c.st = blankStat();
      w.cs.push(c);
    });
    o.foods.forEach(function (f) { w.foods.push({ x: f[0], y: f[1], t: w.tick }); });
    o.recs.forEach(function (r) { w.rec[r[0]] = { id: r[0], p: r[1], g: r[2], b: r[3], d: r[4], tr: r.slice(5) }; });
    w.hof = o.hof || []; w.series = o.series || []; w.ext = o.ext || w.ext; w.tot = o.tot || w.tot; w.eaten = o.eaten || 0;
    w.adv = null; w.events = [];
    return w;
  }
  function seedEaten(w) { if (!w.eaten) w.eaten = 0; return w; }

  var api = {
    W: W, H: H, DT: DT, P: P, LIM: LIM, ADV: ADV, ADV_LIST: ADV_LIST, NW: NW, TITLE: TITLE,
    newWorld: function (s) { return seedEaten(newWorld(s)); }, tick: tick, summary: summary, nameOf: nameOf, eMax: eMax,
    toJSON: toJSON, fromJSON: function (t) { return seedEaten(fromJSON(t)); }, startAdventure: startAdventure, prune: prune,
    rnd: rnd, instinctBrain: instinctBrain
  };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.Evo = api;
})(typeof window !== 'undefined' ? window : globalThis);
