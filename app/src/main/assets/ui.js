/* Circo Bermellón: pantallas, bucle de simulación, árbol de generaciones, gráficas y guardado. */
(function () {
  'use strict';
  var Evo = window.Evo, Narr = window.Narr, Draw = window.Draw;
  var $ = function (id) { return document.getElementById(id); };
  var TAU = Math.PI * 2;
  var KEY = 'circo.bermellon.v1', KEYM = 'circo.bermellon.meta';

  var world, speed = 1, tab = 'vStage', log = [], savedAt = 0;
  var selected = 0, glitch = 0, busy = false, lastActive = Date.now();

  /* ---------- guardado ---------- */
  function load() {
    try {
      var t = localStorage.getItem(KEY);
      if (!t) return false;
      world = Evo.fromJSON(t);
      var m = JSON.parse(localStorage.getItem(KEYM) || '{}');
      log = m.log || []; savedAt = m.savedAt || 0; if (m.speed !== undefined) speed = m.speed;
      return true;
    } catch (e) { return false; }
  }
  function save() {
    try {
      localStorage.setItem(KEY, Evo.toJSON(world));
      localStorage.setItem(KEYM, JSON.stringify({ log: log.slice(-160), savedAt: Date.now(), speed: speed }));
    } catch (e) { /* sin espacio o sin almacenamiento: el circo sigue igual */ }
  }
  window.__save = save;
  window.__pause = function () { save(); };
  window.__resume = function () { awayCatchUp(lastActive); };
  window.__away = function (since) { awayCatchUp(since); };

  /* ---------- diario ---------- */
  var logDirty = true;
  function pushLog(txt) { log.push({ t: world.tick, x: txt }); if (log.length > 200) log.shift(); logDirty = true; }
  function minOf(t) { return Math.floor(t / 1800); }

  /* ---------- narración y burbuja ---------- */
  var queue = [], cur = null, idleSince = 0, mood = 'idle', talkUntil = 0;
  function say(n) {
    if (!n || !n.text) return;
    if (speed >= 16 && n.pri < 3) return;            // a gran velocidad solo se narra lo importante
    n.at = performance.now();
    queue.push(n);
    while (queue.length > 3) {
      var k = -1, lo = 9;
      for (var i = 0; i < queue.length; i++) if (queue[i].pri < lo) { lo = queue[i].pri; k = i; }
      if (lo >= 3) break;
      queue.splice(k, 1);
    }
  }
  function processEvents(quiet) {
    var w = world, ev;
    while (w.events.length) {
      ev = w.events.shift();
      var n = Narr.narrate(ev, w, { quiet: quiet });
      if (ev.k === 'adv_start' && !quiet) glitch = 1;
      if (n) {
        if (n.log && !(quiet && ev.k === 'adv_start')) pushLog(n.log);
        if (!quiet) say(n);
      }
    }
  }
  function speech(now, dt) {
    var el = $('say');
    if (!cur) {
      var nowMs = performance.now();
      queue = queue.filter(function (q) { return nowMs - q.at < (q.pri >= 3 ? 40000 : 15000); });
      if (queue.length) {
        queue.sort(function (a, b) { return b.pri - a.pri || b.at - a.at; });
        cur = { n: queue.shift(), i: 0, hold: 0 }; mood = cur.n.mood; idleSince = now;
      } else {
        mood = 'idle';
        if (now - idleSince > 38000 && !busy && speed > 0 && tab === 'vStage') {
          var s = Evo.summary(world);
          say(Narr.narrate({ k: 'chat', n: s.n, gen: world.maxGen }, world)); idleSince = now;
        }
        return;
      }
    }
    var txt = cur.n.text, rate = 46 * (speed >= 16 ? 3 : 1);
    if (cur.i < txt.length) {
      cur.i = Math.min(txt.length, cur.i + dt * rate);
      var shown = txt.slice(0, Math.floor(cur.i));
      if (el.textContent !== shown) { el.textContent = shown; var b = $('bubble'); b.scrollTop = b.scrollHeight; }
      talkUntil = now + 120;
    } else {
      cur.hold += dt;
      if (cur.hold > Math.max(3.2, txt.length * 0.042) / (speed >= 16 ? 3 : 1)) { cur = null; idleSince = now; }
    }
  }

  /* ---------- pista ---------- */
  var stageCv, hostCv;
  function fit() {
    var d = Math.min(2, window.devicePixelRatio || 1), w = stageCv.clientWidth;
    if (!w) return;
    stageCv.width = stageCv.height = Math.round(w * d);
    stageCv.style.height = w + 'px';
  }
  function updateHud() {
    var s = world, n = s.cs.length, a = s.adv;
    $('stGen').textContent = 'Generación ' + s.maxGen;
    $('stPop').textContent = n + (n === 1 ? ' esfera' : ' esferas');
    if (a) {
      var left = Math.max(0, Math.round((a.tEnd - s.tick) / 30));
      $('advName').textContent = Evo.ADV[a.id].name;
      $('advTime').textContent = 'quedan ' + Math.floor(left / 60) + ':' + ('0' + (left % 60)).slice(-2);
    } else { $('advName').textContent = 'Función libre'; $('advTime').textContent = ''; }
  }

  var look = { x: 0, y: 0 };
  function render(now) {
    if (tab !== 'vStage') return;
    Draw.drawStage(stageCv, world, now, { selected: selected, glitch: glitch });
    if (glitch > 0) glitch = Math.max(0, glitch - 0.06);
    look.x = Math.sin(now * 0.0007); look.y = Math.cos(now * 0.0009) * 0.6;
    Draw.drawHost(hostCv, now, mood, look, now < talkUntil);
  }

  /* ---------- bucle ---------- */
  var last = 0, acc = 0, hudT = 0, saveT = 0, panelT = 0, treeT = 0;
  function frame(ts) {
    requestAnimationFrame(frame);
    var dt = Math.min(0.1, (ts - (last || ts)) / 1000); last = ts;
    if (busy || !world) return;
    lastActive = Date.now();
    if (speed > 0) {
      acc += dt * 30 * speed;
      var due = Math.floor(acc); acc -= due;
      var t0 = performance.now();
      for (var i = 0; i < due && i < 120; i++) { Evo.tick(world); if ((i & 15) === 15 && performance.now() - t0 > 12) break; }
      processEvents(false);
    }
    speech(ts, dt);
    render(ts);
    if (ts - hudT > 400) { hudT = ts; updateHud(); }
    if (ts - saveT > 10000) { saveT = ts; save(); }
    if (ts - panelT > 1500) {
      panelT = ts;
      if (tab === 'vCharts') drawCharts();
      if (tab === 'vLog' && logDirty) renderLog();
    }
    if (ts - treeT > 5000 && tab === 'vTree' && Date.now() - touchedAt > 3500) { treeT = ts; drawTree(true); }
  }

  /* ---------- aventuras mientras no mirabas ---------- */
  function awayCatchUp(since) {
    if (busy || !world) return;
    var elapsed = (Date.now() - since) / 1000;
    if (elapsed < 25) return;
    var total = Math.min(Math.round(elapsed * 90), 108000), n = 0, g0 = world.maxGen, a0 = world.tot.adv;
    busy = true; $('away').hidden = false; $('awayBar').style.width = '0%';
    world.events.length = 0;
    function chunk() {
      var t0 = performance.now();
      while (n < total && performance.now() - t0 < 14) {
        Evo.tick(world); n++;
        if ((n & 255) === 0) processEvents(true);
      }
      processEvents(true);
      $('awayBar').style.width = Math.round(n / total * 100) + '%';
      if (n < total) { requestAnimationFrame(chunk); return; }
      busy = false; $('away').hidden = true; lastActive = Date.now();
      Narr.resetCooldowns();
      say({ text: Narr.away(world.maxGen - g0, world.tot.adv - a0), mood: 'proud', pri: 3 });
      save();
    }
    requestAnimationFrame(chunk);
  }
  document.addEventListener('visibilitychange', function () { if (document.hidden) save(); else awayCatchUp(lastActive); });

  /* ---------- árbol de generaciones ---------- */
  var treeNodes = [], treeSel = 0, treeCv, treeWrap, touchedAt = 0;
  var ROWH = 56, SP = 24, PADX = 34, PADY = 26;
  var HUESTART = 352;
  function buildTree() {
    var w = world, nodes = {}, list = [], maxG = 1, i, c;
    for (i = 0; i < w.cs.length; i++) if (w.cs[i].gen > maxG) maxG = w.cs[i].gen;
    var G0 = Math.max(1, maxG - 13);
    function add(id, p, g, tr, alive, e) {
      if (nodes[id]) return;
      var n = { id: id, p: p, g: g, row: Math.max(G0, g) - G0, tr: tr, alive: alive, e: e, ch: [], x: 0 };
      nodes[id] = n; list.push(n);
    }
    for (i = 0; i < w.cs.length; i++) {
      c = w.cs[i];
      add(c.id, c.p, c.gen, [c.g.r, c.g.hue, c.g.spk, c.g.eyes, c.g.orb, c.g.spd, c.g.vis], true, c.e / Evo.eMax(c.g));
    }
    for (i = 0; i < w.cs.length; i++) {
      var id = w.cs[i].p, guard = 0;
      while (id && w.rec[id] && guard++ < 40) {
        var r = w.rec[id];
        if (r.g < G0) break;
        if (nodes[id]) break;
        add(id, r.p, r.g, r.tr, false, 0);
        id = r.p;
      }
    }
    list.forEach(function (n) { if (n.p && nodes[n.p]) nodes[n.p].ch.push(n); });
    var roots = list.filter(function (n) { return !(n.p && nodes[n.p]); });
    roots.sort(function (a, b) { return a.id - b.id; });
    var leaf = 0;
    function lay(n) {
      n.ch.sort(function (a, b) { return a.id - b.id; });
      if (!n.ch.length) n.x = PADX + (leaf++) * SP;
      else { n.ch.forEach(lay); n.x = (n.ch[0].x + n.ch[n.ch.length - 1].x) / 2; }
    }
    roots.forEach(lay);
    return { nodes: nodes, list: list, G0: G0, maxG: maxG, leaves: leaf };
  }
  var treeData = null, hofIds = {};
  function drawTree(keepScroll) {
    if (!world) return;
    var d = Math.min(2, window.devicePixelRatio || 1), T = buildTree(), rows = T.maxG - T.G0 + 1;
    var cssW = Math.max(treeWrap.clientWidth, T.leaves * SP + PADX * 2 - SP + 10), cssH = rows * ROWH + PADY * 2;
    var sx = treeWrap.scrollLeft, sy = treeWrap.scrollTop, atBottom = (treeWrap.scrollHeight - treeWrap.clientHeight - sy) < 40;
    treeCv.width = Math.round(cssW * d); treeCv.height = Math.round(cssH * d);
    treeCv.style.width = cssW + 'px'; treeCv.style.height = cssH + 'px';
    var x = treeCv.getContext('2d'); x.setTransform(d, 0, 0, d, 0, 0);
    x.clearRect(0, 0, cssW, cssH);
    treeData = T; hofIds = {}; world.hof.forEach(function (h) { hofIds[h.id] = 1; });
    var i, n, rowY = function (nd) { return PADY + nd.row * ROWH; };
    // etiquetas de generación
    x.font = '10.5px sans-serif'; x.fillStyle = 'rgba(185,166,214,0.8)'; x.textAlign = 'left';
    for (i = 0; i < rows; i++) {
      x.fillText('gen. ' + (T.G0 + i), 6, PADY + i * ROWH + 3);
      x.fillStyle = 'rgba(255,255,255,0.035)'; x.fillRect(0, PADY + i * ROWH + ROWH / 2 - 0.5, cssW, 1); x.fillStyle = 'rgba(185,166,214,0.8)';
    }
    // linaje resaltado de la esfera elegida
    var hi = {}, id = treeSel;
    while (id && T.nodes[id]) { hi[id] = 1; id = T.nodes[id].p; }
    var queueDesc = treeSel && T.nodes[treeSel] ? [T.nodes[treeSel]] : [];
    while (queueDesc.length) { var q = queueDesc.pop(); hi[q.id] = 1; q.ch.forEach(function (ch) { queueDesc.push(ch); }); }
    // ramas
    for (i = 0; i < T.list.length; i++) {
      n = T.list[i];
      if (!(n.p && T.nodes[n.p])) continue;
      var pn = T.nodes[n.p], y1 = rowY(pn), y2 = rowY(n), on = hi[n.id] && hi[pn.id];
      x.strokeStyle = on ? '#ffc83d' : 'rgba(255,255,255,0.2)'; x.lineWidth = on ? 2.4 : 1.2;
      x.beginPath(); x.moveTo(pn.x, y1); x.bezierCurveTo(pn.x, y1 + ROWH * 0.55, n.x, y2 - ROWH * 0.55, n.x, y2); x.stroke();
    }
    // esferas
    for (i = 0; i < T.list.length; i++) {
      n = T.list[i];
      var rad = Math.max(6, Math.min(11, n.tr[0] * 0.75)), y = rowY(n);
      x.globalAlpha = n.alive ? 1 : 0.5;
      x.drawImage(Draw.bodySprite(n.tr[1]), n.x - rad, y - rad, rad * 2, rad * 2);
      x.globalAlpha = 1;
      if (n.alive) { x.strokeStyle = 'rgba(255,255,255,0.65)'; x.lineWidth = 1.3; x.beginPath(); x.arc(n.x, y, rad + 2.5, 0, TAU); x.stroke(); }
      if (hofIds[n.id]) Draw.star(x, n.x + rad + 3, y - rad - 1, 5, 6, 2.6, -Math.PI / 2, '#ffd34d', '#8a5a08');
      if (n.id === treeSel) { x.strokeStyle = '#fff'; x.lineWidth = 2; x.beginPath(); x.arc(n.x, y, rad + 6, 0, TAU); x.stroke(); }
    }
    if (keepScroll) { treeWrap.scrollLeft = sx; treeWrap.scrollTop = atBottom ? treeWrap.scrollHeight : sy; }
    else { treeWrap.scrollTop = treeWrap.scrollHeight; treeWrap.scrollLeft = Math.max(0, (cssW - treeWrap.clientWidth) / 2); }
    if (treeSel) showCard(treeSel);
  }
  var GENES = [
    ['Tamaño', 0, 7, 20, function (v) { return v.toFixed(0); }],
    ['Velocidad', 5, 45, 150, function (v) { return v.toFixed(0); }],
    ['Visión', 6, 90, 340, function (v) { return v.toFixed(0); }],
    ['Ojos', 3, 1, 4, function (v) { return String(v); }],
    ['Púas', 2, 0, 8, function (v) { return String(v); }],
    ['Órbitas', 4, 0, 3, function (v) { return String(v); }]
  ];
  function showCard(id) {
    var n = treeData && treeData.nodes[id], card = $('card');
    if (!n) { card.hidden = true; return; }
    var rec = world.rec[id], parent = n.p && world.rec[n.p] ? Evo.nameOf(n.p) : '', html;
    html = '<h3>' + Evo.nameOf(id) + (hofIds[id] ? ' ★' : '') + '</h3><div class="sub">Generación ' + n.g + ' · ' +
      (n.alive ? 'en pista, ' + Math.round(n.e * 100) + ' % de energía' : (rec && rec.d ? 'se retiró en el minuto ' + minOf(rec.d) : 'ya no está')) +
      (parent ? ' · hija de ' + parent : '') + (n.ch.length ? ' · ' + n.ch.length + (n.ch.length === 1 ? ' hija visible' : ' hijas visibles') : '') + '</div>';
    GENES.forEach(function (g) {
      var v = n.tr[g[1]], p = Math.max(0, Math.min(1, (v - g[2]) / (g[3] - g[2])));
      html += '<div class="gene"><span>' + g[0] + '</span><i><b style="width:' + Math.round(p * 100) + '%"></b></i><span>' + g[4](v) + '</span></div>';
    });
    card.innerHTML = html; card.hidden = false;
  }
  function treeTap(ev) {
    if (!treeData) return;
    var r = treeCv.getBoundingClientRect(), t = ev.changedTouches ? ev.changedTouches[0] : ev;
    var px = t.clientX - r.left, py = t.clientY - r.top, best = 22, hit = 0;
    treeData.list.forEach(function (n) {
      var d = Math.hypot(n.x - px, PADY + n.row * ROWH - py);
      if (d < best) { best = d; hit = n.id; }
    });
    treeSel = hit === treeSel ? 0 : hit;
    if (!treeSel) $('card').hidden = true;
    drawTree(true);
  }

  /* ---------- gráficas ---------- */
  var SER = [
    ['Tamaño', 'r', 7, 20, '#338ced'], ['Velocidad', 'spd', 45, 150, '#e76624'], ['Visión', 'vis', 90, 340, '#00a888'],
    ['Ojos', 'eyes', 1, 4, '#d28e05'], ['Púas', 'spk', 0, 8, '#e24d8b'], ['Órbitas', 'orb', 0, 3, '#9887ef']
  ];
  var hidden = {}, cursor = { pop: -1, gen: -1, tr: -1 };
  function chartBox(cv) {
    var d = Math.min(2, window.devicePixelRatio || 1), w = cv.clientWidth, h = cv.clientHeight;
    if (!w) return null;
    cv.width = Math.round(w * d); cv.height = Math.round(h * d);
    var x = cv.getContext('2d'); x.setTransform(d, 0, 0, d, 0, 0); x.clearRect(0, 0, w, h);
    return { x: x, w: w, h: h };
  }
  function lineChart(cv, ser, key, lines, yMax, fmtY, fmtVal) {
    var b = chartBox(cv); if (!b) return;
    var x = b.x, W = b.w, H = b.h, L = 34, R = 14, T = 12, B = 22, n = ser.length;
    x.font = '10.5px sans-serif';
    if (n < 2) { x.fillStyle = '#b9a6d6'; x.textAlign = 'center'; x.fillText('Aún no hay datos: la función acaba de empezar.', W / 2, H / 2); return; }
    var px = function (i) { return L + (W - L - R) * i / (n - 1); }, py = function (v) { return T + (H - T - B) * (1 - v / yMax); };
    x.strokeStyle = 'rgba(255,255,255,0.08)'; x.lineWidth = 1; x.fillStyle = '#b9a6d6'; x.textAlign = 'right';
    for (var g = 0; g <= 3; g++) {
      var v = yMax * g / 3, yy = Math.round(py(v)) + 0.5;
      x.beginPath(); x.moveTo(L, yy); x.lineTo(W - R, yy); x.stroke(); x.fillText(fmtY(v), L - 6, yy + 3.5);
    }
    x.textAlign = 'left'; x.fillText('min ' + minOf(ser[0].t), L, H - 6); x.textAlign = 'right'; x.fillText('min ' + minOf(ser[n - 1].t), W - R, H - 6);
    lines.forEach(function (ln) {
      x.strokeStyle = ln.color; x.lineWidth = 2; x.lineJoin = 'round'; x.beginPath();
      for (var i = 0; i < n; i++) { var yv = py(Math.min(yMax, Math.max(0, ln.f(ser[i])))); i ? x.lineTo(px(i), yv) : x.moveTo(px(i), yv); }
      x.stroke();
      var ey = py(Math.min(yMax, Math.max(0, ln.f(ser[n - 1]))));
      x.fillStyle = '#1a0f2e'; x.beginPath(); x.arc(px(n - 1), ey, 5, 0, TAU); x.fill();
      x.fillStyle = ln.color; x.beginPath(); x.arc(px(n - 1), ey, 3.4, 0, TAU); x.fill();
    });
    var ci = cursor[key];
    if (ci >= 0 && ci < n) {
      x.strokeStyle = 'rgba(255,255,255,0.45)'; x.lineWidth = 1; x.beginPath(); x.moveTo(px(ci), T); x.lineTo(px(ci), H - B); x.stroke();
      var txt = 'min ' + minOf(ser[ci].t) + ' · ' + lines.map(function (ln) { return (lines.length > 1 ? ln.name + ' ' : '') + fmtVal(ln.f(ser[ci])); }).join(' · ');
      x.font = '11px sans-serif'; var tw = x.measureText(txt).width + 14, bx = Math.min(W - tw - 4, Math.max(4, px(ci) - tw / 2));
      x.fillStyle = 'rgba(255,241,220,0.96)'; x.fillRect(bx, T - 4, tw, 20);
      x.fillStyle = '#2b1030'; x.textAlign = 'left'; x.fillText(txt, bx + 7, T + 10);
    }
  }
  function drawCharts() {
    var s = world.series;
    lineChart($('chPop'), s, 'pop', [{ name: 'Esferas', color: '#338ced', f: function (r) { return r.n; } }], 80, function (v) { return Math.round(v); }, function (v) { return Math.round(v) + ' esferas'; });
    var gm = Math.max(10, Math.ceil((s.length ? s[s.length - 1].mg : 10) / 10) * 10);
    lineChart($('chGen'), s, 'gen', [{ name: 'Generación', color: '#d28e05', f: function (r) { return r.mg; } }], gm, function (v) { return Math.round(v); }, function (v) { return 'generación ' + Math.round(v); });
    var lines = SER.filter(function (d) { return !hidden[d[1]]; }).map(function (d) {
      return { name: d[0], color: d[4], f: function (r) { return (r[d[1]] - d[2]) / (d[3] - d[2]) * 100; } };
    });
    lineChart($('chTr'), s, 'tr', lines, 100, function (v) { return Math.round(v) + '%'; }, function (v) { return Math.round(v) + '%'; });
  }
  function buildLegend() {
    var lg = $('legend'); lg.innerHTML = '';
    SER.forEach(function (d) {
      var b = document.createElement('button');
      b.innerHTML = '<i style="background:' + d[4] + '"></i>' + d[0]; b.className = hidden[d[1]] ? 'off' : '';
      b.onclick = function () { hidden[d[1]] = !hidden[d[1]]; b.className = hidden[d[1]] ? 'off' : ''; drawCharts(); };
      lg.appendChild(b);
    });
  }
  function bindCursor(id, key) {
    var cv = $(id);
    function mv(e) {
      var t = e.touches ? e.touches[0] : e, r = cv.getBoundingClientRect(), n = world.series.length;
      if (n < 2) return;
      var f = (t.clientX - r.left - 34) / (r.width - 48);
      cursor[key] = Math.max(0, Math.min(n - 1, Math.round(f * (n - 1)))); drawCharts();
    }
    cv.addEventListener('touchstart', mv, { passive: true }); cv.addEventListener('touchmove', mv, { passive: true });
    cv.addEventListener('click', mv);
  }

  /* ---------- diario ---------- */
  function renderLog() {
    logDirty = false;
    var hof = $('hof'); hof.innerHTML = '';
    if (!world.hof.length) { hof.innerHTML = '<div class="empty">Todavía no hay medallistas. Se entregan al terminar cada aventura.</div>'; }
    world.hof.forEach(function (h) {
      var d = document.createElement('div'); d.className = 'fame';
      var cv = document.createElement('canvas'); cv.width = cv.height = 92; var x = cv.getContext('2d');
      x.drawImage(Draw.bodySprite(h.g.hue), 12, 16, 68, 68); Draw.star(x, 70, 14, 5, 11, 4.6, -Math.PI / 2, '#ffd34d', '#8a5a08');
      d.appendChild(cv);
      d.insertAdjacentHTML('beforeend', '<b>' + h.name + '</b><small>' + h.title + '<br>generación ' + h.gen + '</small>');
      hof.appendChild(d);
    });
    var ol = $('logList'); ol.innerHTML = '';
    if (!log.length) ol.innerHTML = '<li><time></time><span>Todavía no ha pasado nada. La primera aventura llega enseguida.</span></li>';
    for (var i = log.length - 1; i >= 0 && i > log.length - 90; i--) {
      var li = document.createElement('li');
      li.innerHTML = '<time>min ' + minOf(log[i].t) + '</time><span></span>';
      li.lastChild.textContent = log[i].x; ol.appendChild(li);
    }
  }

  /* ---------- pestañas y opciones ---------- */
  function showTab(id) {
    tab = id;
    document.querySelectorAll('.view').forEach(function (v) { v.classList.toggle('on', v.id === id); });
    document.querySelectorAll('#tabs button').forEach(function (b) { b.classList.toggle('on', b.dataset.v === id); });
    if (id === 'vTree') { treeCv.width = 1; requestAnimationFrame(function () { drawTree(false); }); }
    if (id === 'vCharts') requestAnimationFrame(drawCharts);
    if (id === 'vLog') renderLog();
    if (id === 'vStage') requestAnimationFrame(fit);
  }
  function setSpeed(s) {
    speed = s;
    document.querySelectorAll('#speed button').forEach(function (b) { b.classList.toggle('on', +b.dataset.s === s); });
  }
  function stageTap(e) {
    var r = stageCv.getBoundingClientRect(), t = e.changedTouches ? e.changedTouches[0] : e;
    var wx = (t.clientX - r.left) / r.width * 1000, wy = (t.clientY - r.top) / r.height * 1000, best = 46, hit = 0;
    world.cs.forEach(function (c) { var d = Math.hypot(c.x - wx, c.y - wy); if (d < best) { best = d; hit = c.id; } });
    selected = hit === selected ? 0 : hit;
  }
  function newGame() {
    world = Evo.newWorld((Date.now() & 0xffffff) | 1); log = []; selected = 0; treeSel = 0; logDirty = true;
    Narr.resetCooldowns(); queue = []; cur = null; save();
    say({ text: Narr.greeting, mood: 'excited', pri: 3 });
  }

  /* ---------- arranque ---------- */
  function init() {
    stageCv = $('stage'); hostCv = $('hostCv'); treeCv = $('tree'); treeWrap = $('treeWrap');
    var had = load();
    if (!had) { world = Evo.newWorld((Date.now() & 0xffffff) | 1); say({ text: Narr.greeting, mood: 'excited', pri: 3 }); }
    fit(); window.addEventListener('resize', function () { fit(); if (tab === 'vCharts') drawCharts(); if (tab === 'vTree') drawTree(true); });
    document.querySelectorAll('#tabs button').forEach(function (b) { b.onclick = function () { showTab(b.dataset.v); }; });
    document.querySelectorAll('#speed button').forEach(function (b) { b.onclick = function () { setSpeed(+b.dataset.s); }; });
    setSpeed(speed);
    stageCv.addEventListener('click', stageTap);
    treeCv.addEventListener('click', treeTap);
    treeWrap.addEventListener('touchstart', function () { touchedAt = Date.now(); }, { passive: true });
    treeWrap.addEventListener('touchmove', function () { touchedAt = Date.now(); }, { passive: true });
    buildLegend(); bindCursor('chPop', 'pop'); bindCursor('chGen', 'gen'); bindCursor('chTr', 'tr');
    $('gear').onclick = function () { $('sheet').hidden = false; $('reset').textContent = 'Reiniciar el circo'; };
    $('closeSheet').onclick = function () { $('sheet').hidden = true; };
    $('reset').onclick = function () {
      var b = $('reset');
      if (b.dataset.sure === '1') { b.dataset.sure = '0'; $('sheet').hidden = true; newGame(); }
      else { b.dataset.sure = '1'; b.textContent = 'Toca otra vez para confirmar'; setTimeout(function () { b.dataset.sure = '0'; b.textContent = 'Reiniciar el circo'; }, 4000); }
    };
    updateHud();
    if (had && savedAt) awayCatchUp(savedAt);
    else if (had) say({ text: '¡De vuelta en mi pista! La función no se detuvo, solo cambió de público.', mood: 'excited', pri: 3 });
    requestAnimationFrame(frame);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init); else init();
})();
