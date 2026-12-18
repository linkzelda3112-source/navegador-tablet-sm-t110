/* Interfaz de Cartas Arcanas: menú, escáner QR, colección, mazo y batalla. */
(function () {
  'use strict';
  const Cards = window.Cards, E = window.Engine, CV = window.CardView;
  const KEY = 'cartasArcanas.v1';
  const MAX_COPIES = 4;

  // ---------- Guardado ----------
  let save = { owned: {}, deck: [], wins: 0, losses: 0, started: false };
  function load() {
    try { const j = JSON.parse(localStorage.getItem(KEY)); if (j && typeof j === 'object') save = Object.assign(save, j); } catch (e) { /* sin almacenamiento */ }
  }
  function persist() { try { localStorage.setItem(KEY, JSON.stringify(save)); } catch (e) { /* ignorar */ } }
  load();

  // ---------- Utilidades ----------
  function h(tag, props, kids) {
    const e = document.createElement(tag);
    if (props) for (const k in props) {
      const v = props[k];
      if (v == null || v === false) continue;
      if (k === 'class') e.className = v;
      else if (k === 'html') e.innerHTML = v;
      else if (k === 'style') e.style.cssText = v;
      else if (k.slice(0, 2) === 'on') e.addEventListener(k.slice(2), v);
      else e.setAttribute(k, v);
    }
    (kids || []).forEach(function (c) { if (c == null || c === false) return; e.appendChild(typeof c === 'string' ? document.createTextNode(c) : c); });
    return e;
  }
  const app = document.getElementById('app');
  let screenName = 'home', modalOpen = false;
  function vib(ms) { try { if (navigator.vibrate) navigator.vibrate(ms); } catch (e) { /* ignorar */ } }
  function fitU(maxU) { return Math.max(1.2, Math.min(maxU, (innerWidth - 56) / 63, (innerHeight - 190) / 88)); }

  let toastTimer = null;
  function toast(msg) {
    const old = document.getElementById('toast'); if (old) old.remove();
    const t = h('div', { id: 'toast' }, [msg]); app.appendChild(t);
    clearTimeout(toastTimer); toastTimer = setTimeout(function () { t.remove(); }, 2200);
  }
  function closeModal() { const m = document.getElementById('modal'); if (m) m.remove(); modalOpen = false; }
  function openModal(nodes, onBg) {
    closeModal();
    const sheet = h('div', { class: 'sheet' }, nodes);
    const m = h('div', { id: 'modal', onclick: function (e) { if (e.target === m && onBg !== false) closeModal(); } }, [sheet]);
    app.appendChild(m); modalOpen = true; return sheet;
  }
  function go(name, arg) {
    closeModal(); screenName = name;
    app.innerHTML = '';
    ({ home: screenHome, scan: screenScan, collection: screenCollection, deck: screenDeck, rules: screenRules, battle: screenBattle })[name](arg);
  }
  function ownedCount(id) { return save.owned[id] || 0; }
  function totalOwnedUnique() { return Cards.PRINTABLE.filter(function (c) { return ownedCount(c.id) > 0; }).length; }
  function typeChip(t) { return h('span', { html: Cards.icon(t, 14, Cards.TINFO[t].c1) }); }

  // ---------- Inicio ----------
  const STARTERS = [
    { type: 'fuego', name: 'Mazo Brasa', desc: 'Daño directo y llamas.' },
    { type: 'agua', name: 'Mazo Marea', desc: 'Robo de cartas y curación.' },
    { type: 'planta', name: 'Mazo Bosque', desc: 'Resistente, se cura solo.' },
    { type: 'rayo', name: 'Mazo Tormenta', desc: 'Rápido y barato.' },
    { type: 'sombra', name: 'Mazo Eclipse', desc: 'Golpes enormes con riesgo.' }
  ];
  function starterCards(type) {
    const i = Cards.TYPES.indexOf(type) * 5, id = function (n) { return 'C' + ('0' + (i + n)).slice(-2); };
    return [id(1), id(1), id(2), id(3), id(3), id(4), 'T01', 'T01', 'T02', 'T03'];
  }
  function giveStarter(type) {
    const cards = starterCards(type);
    cards.forEach(function (c) { save.owned[c] = (save.owned[c] || 0) + 1; });
    const e = 'E0' + (Cards.TYPES.indexOf(type) + 1);
    save.deck = cards.slice(); while (save.deck.length < E.DECK_SIZE) save.deck.push(e);
    save.started = true; persist();
  }
  function starterModal() {
    const list = h('div', { class: 'btns' }, STARTERS.map(function (st) {
      const T = Cards.TINFO[st.type];
      return h('button', { class: 'btn', style: 'display:flex;align-items:center;gap:12px;text-align:left;background:linear-gradient(' + T.c1 + ',' + T.c2 + ');box-shadow:0 3px 0 ' + T.dark, onclick: function () { giveStarter(st.type); closeModal(); go('home'); toast('¡Mazo inicial listo!'); } }, [
        h('span', { html: Cards.icon(st.type, 34, '#fff') }),
        h('span', { style: 'flex:1' }, [h('b', {}, [st.name]), h('div', { style: 'font-size:12px;font-weight:500;opacity:.95' }, [st.desc])])]);
    }));
    openModal([h('h3', {}, ['Elige tu mazo inicial']), h('p', {}, ['Después podrás ampliar tu colección escaneando cartas reales con su código QR.']), list], false);
  }

  function screenHome() {
    const fan = h('div', { class: 'fan' });
    const demo = ['C05', 'C10', 'C15', 'C20', 'C25'];
    demo.forEach(function (id, i) {
      const el = CV.make(Cards.byId[id], { u: 1.75 });
      const a = (i - 2) * 14;
      el.style.transform = 'translateX(-50%) translateX(' + ((i - 2) * 42) + 'px) rotate(' + a + 'deg)';
      el.style.zIndex = String(10 - Math.abs(i - 2));
      fan.appendChild(el);
    });
    const chk = E.deckCheck(save.deck);
    const menu = h('div', { class: 'menu' }, [
      h('button', { class: 'btn gold', onclick: function () { if (!save.started) return starterModal(); if (!chk.ok) { toast(chk.msg); return go('deck'); } startBattle(); } }, ['⚔  Jugar contra el rival']),
      h('button', { class: 'btn', onclick: function () { go('scan'); } }, ['📷  Escanear carta real']),
      h('button', { class: 'btn', onclick: function () { go('collection'); } }, ['📖  Colección  ' + totalOwnedUnique() + '/' + Cards.PRINTABLE.length]),
      h('button', { class: 'btn', onclick: function () { go('deck'); } }, ['🃏  Mi mazo']),
      h('button', { class: 'btn ghost', onclick: function () { go('rules'); } }, ['❓  Cómo se juega'])
    ]);
    const scr = h('div', { class: 'screen home' }, [
      h('div', { class: 'logo', html: 'CARTAS<br>ARCANAS<small>JUEGO DE CARTAS</small>' }), fan, menu,
      h('div', { class: 'stats' }, ['Victorias ' + save.wins + '  ·  Derrotas ' + save.losses])
    ]);
    app.appendChild(scr);
    if (!save.started) starterModal();
  }

  // ---------- Escáner ----------
  function screenScan() {
    const input = h('input', { type: 'text', placeholder: 'CA1-C01-XXXX', maxlength: '16', autocomplete: 'off' });
    const hasNative = !!(window.Android && window.Android.scan);
    const scr = h('div', { class: 'screen scan' }, [
      h('div', { style: 'position:absolute;left:14px;top:max(10px,env(safe-area-inset-top))' }, [h('button', { class: 'back', onclick: function () { go('home'); } }, ['← Menú'])]),
      h('div', { class: 'big' }, ['📷']),
      h('h2', { style: 'margin:0' }, ['Escanear carta']),
      h('p', {}, ['Apunta la cámara al código QR de una carta impresa. La carta se añade a tu colección (hasta ' + MAX_COPIES + ' copias de cada una).']),
      h('button', { class: 'btn gold', style: 'width:100%;max-width:320px', onclick: openCamera }, [hasNative ? 'Abrir cámara' : 'Abrir cámara (solo en la app)']),
      h('p', { style: 'font-size:13px;opacity:.8;margin-top:8px' }, ['¿Sin cámara? Escribe el código impreso bajo el QR:']),
      input,
      h('button', { class: 'btn ghost', style: 'width:100%;max-width:320px', onclick: function () { processCode(input.value); input.value = ''; } }, ['Añadir con código'])
    ]);
    app.appendChild(scr);
  }
  function openCamera() {
    if (window.Android && window.Android.scan) window.Android.scan();
    else toast('La cámara solo funciona dentro de la app de Android.');
  }
  // La app nativa llama a esta función con el texto del QR (o con '' si se canceló).
  window.onScan = function (text) {
    if (!text) { return; }
    if (screenName !== 'scan') go('scan');
    processCode(text);
  };
  function processCode(text) {
    const id = Cards.parseCode(text);
    if (!id) { vib(80); toast('Ese QR no es de una carta de Cartas Arcanas.'); setTimeout(function () { if (screenName === 'scan' && window.Android) { /* deja al jugador reintentar */ } }, 0); return; }
    const card = Cards.byId[id], have = ownedCount(id);
    if (have >= MAX_COPIES) {
      vib(40);
      return openModal([h('h3', {}, [card.name]), h('p', {}, ['Ya tienes ' + MAX_COPIES + ' copias de esta carta (el máximo).']),
        h('div', { class: 'btns' }, [h('button', { class: 'btn gold', onclick: again }, ['Escanear otra']), h('button', { class: 'btn ghost', onclick: closeModal }, ['Cerrar'])])]);
    }
    save.owned[id] = have + 1; persist(); vib([30, 40, 30]);
    const wrap = h('div', { class: 'flip' }, [CV.make(card, { u: fitU(3.6) })]);
    openModal([h('div', { class: 'newtag' }, [have === 0 ? '¡CARTA NUEVA!' : 'COPIA ' + (have + 1)]), wrap,
      h('p', {}, ['Tienes ' + (have + 1) + (have + 1 === 1 ? ' copia' : ' copias') + ' de ' + card.name + '. Colección: ' + totalOwnedUnique() + '/' + Cards.PRINTABLE.length + '.']),
      h('div', { class: 'btns rowb' }, [h('button', { class: 'btn gold', onclick: again }, ['Escanear otra']), h('button', { class: 'btn ghost', onclick: closeModal }, ['Listo'])])]);
  }
  function again() { closeModal(); setTimeout(openCamera, 120); }

  // ---------- Colección ----------
  let colFilter = 'all';
  function screenCollection() {
    const filters = [['all', 'Todas'], ['fuego', 'Fuego'], ['agua', 'Agua'], ['planta', 'Planta'], ['rayo', 'Rayo'], ['sombra', 'Sombra'], ['t', 'Entrenador']];
    const chips = h('div', { class: 'chips' }, filters.map(function (f) {
      const el = h('button', { class: 'chip' + (colFilter === f[0] ? ' on' : ''), onclick: function () { colFilter = f[0]; go('collection'); } },
        [Cards.TINFO[f[0]] ? typeChip(f[0]) : null, f[1]]);
      return el;
    }));
    const have = totalOwnedUnique(), tot = Cards.PRINTABLE.length;
    const grid = h('div', { class: 'grid' });
    Cards.PRINTABLE.filter(function (c) { return colFilter === 'all' || (colFilter === 't' ? c.kind === 't' : c.type === colFilter); }).forEach(function (c) {
      const n = ownedCount(c.id);
      let el;
      if (n > 0) {
        el = CV.make(c, { u: 1.5 });
        el.addEventListener('click', function () { showCard(c); });
      } else {
        el = h('div', { class: 'card locked', style: '--u:1.5px' }, [h('div', { class: 'lk' }, ['?'])]);
      }
      grid.appendChild(h('div', { class: 'cell' }, [el, n > 1 ? h('div', { class: 'cnt' }, ['×' + n]) : null]));
    });
    app.appendChild(h('div', { class: 'screen' }, [
      h('div', { class: 'top' }, [h('button', { class: 'back', onclick: function () { go('home'); } }, ['← Menú']), h('h2', {}, ['Colección'])]),
      h('div', { style: 'font-size:14px' }, [have + ' de ' + tot + ' cartas']), h('div', { class: 'bar' }, [h('i', { style: 'width:' + (100 * have / tot) + '%' })]),
      chips, h('div', { class: 'scroll' }, [grid])
    ]));
  }
  function showCard(c) {
    openModal([CV.make(c, { u: fitU(4.4) }), h('button', { class: 'btn ghost', style: 'width:100%', onclick: closeModal }, ['Cerrar'])]);
  }

  // ---------- Mazo ----------
  function deckMap() { const m = {}; save.deck.forEach(function (id) { m[id] = (m[id] || 0) + 1; }); return m; }
  function setDeck(map) {
    const out = [];
    Cards.CARDS.forEach(function (c) { for (let i = 0; i < (map[c.id] || 0); i++) out.push(c.id); });
    save.deck = out; persist();
  }
  function screenDeck() {
    const keep = document.querySelector('.scroll'); const top = keep ? keep.scrollTop : 0;
    app.innerHTML = '';
    const map = deckMap(), n = save.deck.length, chk = E.deckCheck(save.deck);
    function change(id, d) {
      const c = Cards.byId[id], cur = map[id] || 0, next = cur + d;
      if (next < 0) return;
      if (d > 0) {
        if (n >= E.DECK_SIZE) return toast('El mazo ya tiene ' + E.DECK_SIZE + ' cartas. Quita alguna primero.');
        if (c.kind !== 'e' && (next > ownedCount(id) || next > MAX_COPIES)) return toast('No tienes más copias de ' + c.name + '. ¡Escanea otra carta!');
      }
      map[id] = next; setDeck(map); screenDeck();
    }
    function row(c, sub, thumb) {
      const cur = map[c.id] || 0;
      const can = c.kind === 'e' || ownedCount(c.id) > 0;
      return h('div', { class: 'row' }, [thumb, h('div', { class: 'info' }, [h('div', { class: 'nm' }, [c.name]), h('div', { class: 'sub' }, [sub])]),
        h('div', { class: 'step' }, [h('button', { disabled: cur === 0 ? 'disabled' : null, onclick: function () { change(c.id, -1); } }, ['−']), h('b', {}, [String(cur)]),
          h('button', { disabled: can ? null : 'disabled', onclick: function () { change(c.id, 1); } }, ['+'])])]);
    }
    const list = h('div', { class: 'scroll' });
    list.appendChild(h('div', { class: 'sec' }, ['Energías (ilimitadas)']));
    Cards.CARDS.filter(function (c) { return c.kind === 'e'; }).forEach(function (c) {
      list.appendChild(row(c, 'Energía básica', h('div', { html: Cards.icon(c.type, 38, Cards.TINFO[c.type].c2), style: 'width:46px;text-align:center' })));
    });
    list.appendChild(h('div', { class: 'sec' }, ['Criaturas y entrenadores (tu colección)']));
    let any = false;
    Cards.PRINTABLE.forEach(function (c) {
      if (ownedCount(c.id) === 0) return; any = true;
      const sub = (c.kind === 'c' ? (c.stage ? 'Fase 1 · ' : 'Básica · ') + c.hp + ' PS · ' : 'Entrenador · ') + 'tienes ' + ownedCount(c.id);
      list.appendChild(row(c, sub, CV.make(c, { u: 0.78 })));
    });
    if (!any) list.appendChild(h('p', { style: 'color:#a99ad8' }, ['Aún no tienes cartas. Escanea alguna.']));
    app.appendChild(h('div', { class: 'screen' }, [
      h('div', { class: 'top' }, [h('button', { class: 'back', onclick: function () { go('home'); } }, ['← Menú']), h('h2', {}, ['Mi mazo'])]),
      h('div', { class: 'deckhead' }, [
        h('span', { class: 'count ' + (chk.ok ? 'ok' : 'bad') }, [n + '/' + E.DECK_SIZE]),
        h('button', { class: 'btn small', onclick: function () { save.deck = E.autoDeck(save.owned); persist(); screenDeck(); toast('Mazo armado automáticamente'); } }, ['✨ Automático']),
        h('button', { class: 'btn small ghost', onclick: function () { save.deck = []; persist(); screenDeck(); } }, ['Vaciar'])]),
      h('div', { class: 'msg' }, [chk.ok ? '✔ Mazo válido, ¡listo para jugar!' : chk.msg]),
      list
    ]));
    const nl = document.querySelector('.scroll'); if (nl) nl.scrollTop = top;
  }

  // ---------- Reglas ----------
  function screenRules() {
    const html = '<h3>Objetivo</h3><p>Consigue <b>3 puntos de KO</b> dejando a las criaturas rivales sin PS. Las legendarias valen 2 puntos. También ganas si el rival se queda sin criaturas o sin cartas.</p>' +
      '<h3>Tu turno</h3><ul><li>Robas 1 carta.</li><li>Une <b>1 energía</b> a una criatura (activa o de la banca).</li><li>Pon criaturas básicas en la banca (máx. 3).</li><li><b>Evoluciona</b> una criatura que lleve al menos un turno en juego.</li><li>Juega <b>1 entrenador</b>.</li><li><b>Retírate</b> una vez pagando energías (los círculos grises de la carta).</li><li><b>Ataca</b>: termina tu turno. En el primer turno de la partida nadie ataca.</li></ul>' +
      '<h3>Tipos</h3><p>Fuego, Agua, Planta, Rayo y Sombra. Cada carta indica su <b>debilidad</b>: recibe doble daño de ese tipo. Fuego sufre ante Agua, Agua ante Rayo, Rayo ante Sombra, Sombra ante Planta y Planta ante Fuego.</p>' +
      '<h3>Cartas reales</h3><p>Imprime las hojas con las 30 cartas (están en el repositorio, carpeta cartas-imprimibles). Cada una tiene un QR: en <b>Escanear carta</b> apúntalo con la cámara y la carta entra a tu colección. Las energías básicas son ilimitadas y no se imprimen.</p>' +
      '<h3>Tu mazo</h3><p>Exactamente 20 cartas, al menos 3 criaturas básicas y 4 energías, y como máximo 4 copias de cada carta.</p>';
    app.appendChild(h('div', { class: 'screen' }, [
      h('div', { class: 'top' }, [h('button', { class: 'back', onclick: function () { go('home'); } }, ['← Menú']), h('h2', {}, ['Cómo se juega'])]),
      h('div', { class: 'scroll rules', html: html })]));
  }

  // ======================= BATALLA =======================
  let G = null;
  function startBattle() {
    const t = Cards.TYPES[Math.floor(Math.random() * 5)], own = {};
    Cards.CARDS.forEach(function (c) { if (c.kind !== 'e' && c.type === t) own[c.id] = 2; });
    ['T01', 'T02', 'T03', 'T04', 'T05'].forEach(function (id) { own[id] = 2; });
    const rival = E.autoDeck(own);
    const s = E.newGame(save.deck, rival, Math.random);
    E.aiSetup(s, 1);
    G = { s: s, mode: null, ai: false, ended: false, msg: 'Elige tu criatura activa para empezar.', rivalType: t };
    go('battle');
  }

  function weakMark(card) { return h('div', { class: 'weakmk', html: '⚠' + Cards.icon(Cards.WEAK[card.type], 10, '#fff') }); }
  function pcEl(c, o) {
    const card = Cards.byId[c.id], hp = E.hpOf(c), max = card.hp, pct = Math.max(0, 100 * hp / max);
    const el = h('div', { class: 'pc ' + (o.big ? 'big' : 'sm') + ' t-' + card.type + (o.hl ? ' hl' : ''), 'data-p': String(o.p), 'data-slot': String(o.t) });
    const cv = document.createElement('canvas'); cv.width = 220; cv.height = 150; CV.drawArt(cv, card);
    el.appendChild(cv);
    if (o.big) el.appendChild(weakMark(card));
    el.appendChild(h('div', { class: 'nm' }, [card.name]));
    el.appendChild(h('div', { class: 'hpb' }, [h('i', { class: pct < 25 ? 'low' : pct < 55 ? 'mid' : '', style: 'width:' + pct + '%' })]));
    el.appendChild(h('div', { class: 'hpt' }, [h('span', {}, [hp + '/' + max])]));
    const en = h('div', { class: 'en' });
    c.en.forEach(function (t) { en.appendChild(h('span', { class: 'pip p-' + t, html: Cards.icon(t, 10, '#fff') })); });
    el.appendChild(en);
    if (o.onTap) el.addEventListener('click', o.onTap);
    return el;
  }
  function emptySlot(small) { return h('div', { class: 'pc empty ' + (small ? 'sm' : '') }, [small ? '' : 'Vacío']); }

  function stars(n) {
    let s = ''; for (let i = 0; i < E.WIN_KOS; i++) s += i < n ? '★' : '<span class="off">★</span>';
    return h('span', { class: 'stars', html: s });
  }

  function validTargets(kind, hi) {
    const s = G.s, me = s.players[0], res = [];
    for (let t = -1; t < me.bench.length; t++) {
      const c = t === -1 ? me.active : me.bench[t]; if (!c) continue;
      if (kind === 'attach') res.push(t);
      else if (kind === 'evolve' && E.canEvolve(s, 0, hi, t)) res.push(t);
      else if (kind === 'potion' && c.dmg > 0) res.push(t);
    }
    return res;
  }

  function screenBattle() {
    const s = G.s, me = s.players[0], op = s.players[1];
    const setup = s.phase === 'setup';
    const myTurn = s.phase === 'play' && s.cur === 0 && !s.pending.length;
    const mustPromote = s.phase === 'play' && s.pending[0] === 0;
    const hl = {}; // casillas resaltadas
    if (G.mode && G.mode.k === 'target') validTargets(G.mode.what, G.mode.hi).forEach(function (t) { hl[t] = true; });
    if ((G.mode && G.mode.k === 'bench') || mustPromote) me.bench.forEach(function (b, i) { hl[i] = true; });

    const scr = h('div', { class: 'screen battle' });
    // Barra superior
    scr.appendChild(h('div', { class: 'bt-top' }, [
      h('button', { class: 'x', onclick: confirmExit }, ['✕']),
      h('div', { class: 'side' }, [h('div', {}, ['Rival ', stars(op.kos)]), h('div', { class: 'deckinfo' }, ['Mazo ' + op.deck.length + ' · Mano ' + op.hand.length])]),
      h('div', { class: 'side' }, [h('div', {}, ['Tú ', stars(me.kos)]), h('div', { class: 'deckinfo' }, ['Mazo ' + me.deck.length + ' · Turno ' + (s.turnNo || '-')])])
    ]));
    // Rival
    const oBench = h('div', { class: 'bt-row bench' });
    const oAct = h('div', { class: 'bt-row' });
    if (setup) {
      oAct.appendChild(h('div', { style: 'color:#a99ad8;font-size:14px;padding:30px 0' }, ['El rival ya preparó su equipo…']));
    } else {
      for (let i = 0; i < E.MAX_BENCH; i++) oBench.appendChild(op.bench[i] ? pcEl(op.bench[i], { p: 1, t: i, onTap: function () { showPlayed(op.bench[i]); } }) : emptySlot(true));
      oAct.appendChild(op.active ? pcEl(op.active, { p: 1, t: -1, big: true, onTap: function () { showPlayed(op.active); } }) : emptySlot(false));
    }
    scr.appendChild(oBench);
    const mid = h('div', { class: 'bt-mid' }, [oAct, h('div', { class: 'bt-log' }, [G.msg || ''])]);
    // Yo
    const mAct = h('div', { class: 'bt-row' });
    mAct.appendChild(me.active ? pcEl(me.active, { p: 0, t: -1, big: true, hl: !!hl[-1], onTap: function () { tapMine(-1); } }) : emptySlot(false));
    mid.appendChild(mAct);
    scr.appendChild(mid);
    const mBench = h('div', { class: 'bt-row bench' });
    for (let i = 0; i < E.MAX_BENCH; i++) mBench.appendChild(me.bench[i] ? pcEl(me.bench[i], { p: 0, t: i, hl: !!hl[i], onTap: function () { tapMine(i); } }) : emptySlot(true));
    scr.appendChild(mBench);

    // Acciones
    const acts = h('div', { class: 'bt-actions' });
    if (setup) {
      acts.appendChild(h('button', { class: 'btn gold' + (me.active ? '' : ' off'), onclick: finishSetup }, ['¡Listo! Empezar']));
    } else if (G.mode) {
      acts.appendChild(h('button', { class: 'btn red', onclick: function () { G.mode = null; G.msg = ''; refresh(); } }, ['Cancelar']));
    } else if (mustPromote) {
      /* sin botones: hay que elegir */
    } else if (myTurn) {
      acts.appendChild(h('button', { class: 'btn red', onclick: attackMenu }, ['⚔ Atacar']));
      acts.appendChild(h('button', { class: 'btn', onclick: retreatMode }, ['↩ Retirada']));
      acts.appendChild(h('button', { class: 'btn ghost', onclick: function () { E.endTurn(s); G.msg = 'Terminas tu turno.'; afterHuman(); } }, ['Terminar turno']));
    } else {
      acts.appendChild(h('div', { style: 'width:100%;text-align:center;color:#a99ad8;font-size:14px;padding:12px 0' }, [s.phase === 'over' ? 'Fin de la partida' : 'Turno del rival…']));
    }
    scr.appendChild(acts);

    // Mano
    const hu = Math.max(1.15, Math.min(1.55, innerHeight * 0.0017));
    const hand = h('div', { class: 'bt-hand' + (myTurn || setup ? '' : ' dim'), style: 'min-height:' + (hu * 88 + 8) + 'px' });
    me.hand.forEach(function (id, hi) {
      const el = CV.make(Cards.byId[id], { u: hu });
      el.addEventListener('click', function () { tapHand(hi); });
      hand.appendChild(el);
    });
    scr.appendChild(hand);

    modalOpen = false; app.innerHTML = ''; app.appendChild(scr);
    if (G.mode && G.mode.k === 'target') G.msg = G.mode.text;
    // Mensajes automáticos
    if (mustPromote && G.mode == null) G.msg = 'Tu criatura cayó: elige quién pasa al frente.';
    const log = scr.querySelector('.bt-log'); if (log) log.textContent = G.msg || '';
  }
  function refresh() { if (screenName === 'battle') screenBattle(); animate(); }

  function animate() {
    const s = G.s, ev = s.events || []; s.events = [];
    ev.forEach(function (e) {
      const el = document.querySelector('.pc[data-p="' + e.p + '"][data-slot="' + e.slot + '"]');
      if (!el) return;
      if (e.t === 'hit' || e.t === 'heal') {
        el.classList.add('shake');
        el.appendChild(h('div', { class: 'dmg' + (e.t === 'heal' ? ' heal' : '') }, [(e.t === 'heal' ? '+' : '-') + e.n + (e.weak ? ' ¡Débil!' : '')]));
        if (e.t === 'hit' && e.p === 0) vib(60);
      }
    });
  }

  function confirmExit() {
    openModal([h('h3', {}, ['¿Salir de la partida?']), h('p', {}, ['Se perderá el progreso de esta partida.']),
      h('div', { class: 'btns rowb' }, [h('button', { class: 'btn red', onclick: function () { G.ended = true; go('home'); } }, ['Salir']), h('button', { class: 'btn ghost', onclick: closeModal }, ['Seguir'])])]);
  }
  function showPlayed(c) {
    const card = Cards.byId[c.id];
    openModal([CV.make(card, { u: fitU(3.6) }), h('p', {}, ['PS: ' + E.hpOf(c) + '/' + card.hp + '  ·  Energías: ' + (c.en.length || 0)]),
      h('button', { class: 'btn ghost', style: 'width:100%', onclick: closeModal }, ['Cerrar'])]);
  }

  // ---- Preparación ----
  function finishSetup() {
    const s = G.s;
    const r = E.setupDone(s, 0); if (!r.ok) return toast(r.msg);
    G.msg = s.cur === 0 ? '¡Empiezas tú!' : 'Empieza el rival.';
    afterHuman();
  }

  // ---- Mano ----
  function tapHand(hi) {
    const s = G.s, me = s.players[0], id = me.hand[hi], card = Cards.byId[id];
    if (!card) return;
    const btns = [];
    const close = h('button', { class: 'btn ghost', onclick: closeModal }, ['Cerrar']);
    if (s.phase === 'setup') {
      if (Cards.isBasic(card)) {
        if (!me.active) btns.push(h('button', { class: 'btn gold', onclick: function () { closeModal(); doSetup(hi, 'active'); } }, ['Poner como criatura activa']));
        else btns.push(h('button', { class: 'btn gold', onclick: function () { closeModal(); doSetup(hi, 'bench'); } }, ['Poner en la banca']));
      } else btns.push(h('p', {}, ['Solo las criaturas básicas se colocan al empezar.']));
    } else if (s.phase === 'play' && s.cur === 0 && !s.pending.length) {
      if (card.kind === 'e') {
        btns.push(h('button', { class: 'btn gold' + (s.flags.energy ? ' off' : ''), onclick: function () { closeModal(); targetMode('attach', hi, 'Elige a qué criatura unir la energía.'); } }, [s.flags.energy ? 'Ya uniste una energía este turno' : 'Unir a una criatura']));
      } else if (Cards.isBasic(card)) {
        btns.push(h('button', { class: 'btn gold' + (me.bench.length >= E.MAX_BENCH ? ' off' : ''), onclick: function () { closeModal(); run(E.playBasic(s, 0, hi)); } }, [me.bench.length >= E.MAX_BENCH ? 'La banca está llena' : 'Poner en la banca']));
      } else if (card.kind === 'c') {
        const ok = validTargets('evolve', hi).length > 0;
        btns.push(h('button', { class: 'btn gold' + (ok ? '' : ' off'), onclick: function () { closeModal(); targetMode('evolve', hi, 'Elige qué criatura evoluciona.'); } }, [ok ? 'Evolucionar' : 'Nada que evolucionar (necesita ' + Cards.byId[card.from].name + ' con 1 turno en juego)']));
      } else if (card.kind === 't') {
        const used = s.flags.trainer;
        let label = 'Jugar', fn = function () { closeModal(); run(E.playTrainer(s, 0, hi, null)); }, off = used;
        if (used) label = 'Ya jugaste un entrenador este turno';
        else if (card.fx === 'potion') {
          const ok = validTargets('potion', hi).length > 0; off = !ok; label = ok ? 'Curar a una criatura' : 'Ninguna criatura tiene daño';
          fn = function () { closeModal(); targetMode('potion', hi, 'Elige a quién curar 30 PS.'); };
        } else if (card.fx === 'switch') {
          off = me.bench.length === 0; label = off ? 'No tienes criaturas en la banca' : 'Cambiar de criatura activa';
          fn = function () { closeModal(); G.mode = { k: 'bench', after: function (t) { run(E.playTrainer(s, 0, hi, t)); } }; G.msg = 'Elige qué criatura de la banca pasa al frente.'; refresh(); };
        }
        btns.push(h('button', { class: 'btn gold' + (off ? ' off' : ''), onclick: fn }, [label]));
      }
    }
    openModal([CV.make(card, { u: fitU(3.5) }), h('div', { class: 'btns' }, btns.concat([close]))]);
  }
  function doSetup(hi, where) {
    const r = E.setupPlace(G.s, 0, hi, where);
    if (!r.ok) return toast(r.msg);
    G.msg = where === 'active' ? 'Añade criaturas a la banca (opcional) y pulsa ¡Listo!' : 'Banca: ' + G.s.players[0].bench.length + '/' + E.MAX_BENCH;
    refresh();
  }
  function targetMode(what, hi, text) {
    const t = validTargets(what, hi);
    if (!t.length) return toast('No hay objetivos posibles.');
    G.mode = { k: 'target', what: what, hi: hi, text: text }; G.msg = text; refresh();
  }
  function run(r) {
    if (!r.ok) { toast(r.msg); return; }
    G.mode = null; G.msg = G.s.log[G.s.log.length - 1] || ''; afterHuman();
  }

  // ---- Tablero ----
  function tapMine(t) {
    const s = G.s, me = s.players[0];
    const c = t === -1 ? me.active : me.bench[t];
    if (s.phase === 'play' && s.pending[0] === 0) { // elegir nueva activa
      if (t === -1 || !c) return;
      const r = E.promote(s, 0, t); if (!r.ok) return toast(r.msg);
      G.msg = G.s.log[G.s.log.length - 1] || ''; return afterHuman();
    }
    if (G.mode && G.mode.k === 'target') {
      const m = G.mode;
      if (!validTargets(m.what, m.hi).includes(t)) return toast('Ese objetivo no sirve.');
      if (m.what === 'attach') return run(E.attachEnergy(s, 0, m.hi, t));
      if (m.what === 'evolve') return run(E.evolve(s, 0, m.hi, t));
      if (m.what === 'potion') return run(E.playTrainer(s, 0, m.hi, t));
    }
    if (G.mode && G.mode.k === 'bench') {
      if (t === -1 || !c) return;
      const m = G.mode; G.mode = null;
      if (m.after) return m.after(t);
      return run(E.retreat(s, 0, t));
    }
    if (c) showPlayed(c);
  }
  function retreatMode() {
    const s = G.s, me = s.players[0];
    if (s.flags.retreat) return toast('Ya te retiraste este turno.');
    if (!me.bench.length) return toast('No tienes criaturas en la banca.');
    const cost = Cards.byId[me.active.id].retreat;
    if (me.active.en.length < cost) return toast('Retirarse cuesta ' + cost + ' energía(s) y tu criatura solo tiene ' + me.active.en.length + '.');
    G.mode = { k: 'bench' }; G.msg = 'Elige quién pasa al frente (se pierden ' + cost + ' energía/s).'; refresh();
  }
  function attackMenu() {
    const s = G.s, me = s.players[0], act = me.active;
    if (!act) return;
    const card = Cards.byId[act.id];
    const btns = card.attacks.map(function (a, i) {
      const chk = E.canAttack(s, 0, i), d = E.calcDmg(s, 0, i);
      const pips = h('div', { class: 'pips' }, a.cost.map(function (t) { return h('span', { class: 'pip p-' + t, html: Cards.icon(t === 'x' ? 'x' : t, 12, '#fff') }); }));
      return h('button', { class: 'btn atkbtn' + (chk.ok ? '' : ' off'), onclick: function () { closeModal(); const r = E.attack(s, 0, i); if (!r.ok) return toast(r.msg); G.mode = null; G.msg = s.log.slice(-3).join(' '); afterHuman(true); } }, [
        pips, h('span', { class: 'an' }, [a.name, a.text ? h('small', {}, [a.text]) : null, chk.ok ? null : h('span', { class: 'why' }, [chk.msg])]),
        h('span', { class: 'ad' }, [d.dmg ? String(d.dmg) + (d.weak ? '!' : '') : '–'])]);
    });
    openModal([h('div', { class: 'panel' }, [h('h3', {}, [card.name + ' · ' + E.hpOf(act) + '/' + card.hp + ' PS']), h('div', { class: 'btns' }, btns), h('button', { class: 'btn ghost', onclick: closeModal }, ['Cerrar'])])]);
  }

  // ---- Flujo de turnos ----
  function afterHuman(attacked) {
    G.mode = null;
    refresh();
    if (checkEnd()) return;
    const s = G.s;
    if (s.phase === 'play') {
      const p = s.pending.length ? s.pending[0] : s.cur;
      if (p === 1) runAI();
    }
  }
  function runAI() {
    if (G.ai) return; G.ai = true;
    (function step() {
      if (screenName !== 'battle' || G.ended) { G.ai = false; return; }
      const s = G.s;
      if (s.phase !== 'play') { G.ai = false; refresh(); checkEnd(); return; }
      const p = s.pending.length ? s.pending[0] : s.cur;
      if (p !== 1) { G.ai = false; refresh(); return; }
      const r = E.aiStep(s, 1);
      if (r.msg) G.msg = r.msg;
      if (r.attacked && s.log.length) G.msg = s.log.slice(-3).join(' ');
      refresh();
      if (checkEnd()) { G.ai = false; return; }
      setTimeout(step, r.attacked ? 1500 : 800);
    })();
  }
  function checkEnd() {
    const s = G.s;
    if (s.phase !== 'over' || G.ended) return s.phase === 'over';
    G.ended = true;
    const won = s.winner === 0;
    if (won) save.wins++; else save.losses++; persist();
    const why = s.reason === 'kos' ? (won ? 'Conseguiste los puntos de KO necesarios.' : 'El rival consiguió los puntos de KO.')
      : s.reason === 'deck' ? (won ? 'Al rival se le acabaron las cartas.' : 'Te quedaste sin cartas para robar.')
        : (won ? 'El rival se quedó sin criaturas.' : 'Te quedaste sin criaturas.');
    vib(won ? [60, 60, 60] : 200);
    setTimeout(function () {
      openModal([h('h3', { style: 'font-size:34px;color:' + (won ? '#f6cf62' : '#ff8a8a') }, [won ? '¡VICTORIA!' : 'Derrota']), h('p', {}, [why]),
        h('div', { class: 'btns' }, [h('button', { class: 'btn gold', onclick: function () { startBattle(); } }, ['Revancha']), h('button', { class: 'btn ghost', onclick: function () { go('home'); } }, ['Menú'])])], false);
    }, 1100);
    return true;
  }

  // ---------- Botón atrás de Android ----------
  window.handleBack = function () {
    if (modalOpen) { closeModal(); return true; }
    if (screenName === 'battle') { confirmExit(); return true; }
    if (screenName !== 'home') { go('home'); return true; }
    return false;
  };

  window.__cartas = { go: go, save: function () { return save; }, G: function () { return G; }, processCode: processCode };
  go('home');
})();
