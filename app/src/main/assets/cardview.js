/* Construye el elemento HTML de una carta. Se usa en la app y en la hoja imprimible. */
(function (root) {
  'use strict';
  const Cards = root.Cards, Art = root.Art;

  function esc(s) { return String(s).replace(/[&<>"]/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]; }); }
  function pips(cost) {
    return cost.map(function (t) { return '<span class="pip p-' + t + '">' + Cards.icon(t === 'x' ? 'x' : t, 12, '#fff') + '</span>'; }).join('');
  }
  function number(card) {
    const i = Cards.PRINTABLE.indexOf(card);
    return i >= 0 ? ('#' + ('0' + (i + 1)).slice(-2) + '/' + Cards.PRINTABLE.length) : '';
  }

  // Caché: el arte de cada carta se dibuja una sola vez y luego se copia.
  const cache = {};
  function artFor(card) {
    if (!cache[card.id]) {
      const c = document.createElement('canvas'); c.width = 440; c.height = 300;
      if (Art) Art.draw(c, card);
      cache[card.id] = c;
    }
    return cache[card.id];
  }
  function drawArt(canvas, card) {
    const g = canvas.getContext('2d');
    g.clearRect(0, 0, canvas.width, canvas.height);
    g.drawImage(artFor(card), 0, 0, canvas.width, canvas.height);
  }

  // opts: { u: px por mm, qr: {n, d} (matriz de módulos "0101...") }
  function make(card, opts) {
    opts = opts || {};
    const el = document.createElement('div');
    el.style.setProperty('--u', (opts.u || 3) + 'px');
    const rar = card.rarity || 'comun';
    const sym = rar === 'legendaria' ? '★' : rar === 'rara' ? '◆' : '●';
    let html;
    if (card.kind === 'c') {
      const T = Cards.TINFO[card.type];
      el.className = 'card k-c t-' + card.type + ' r-' + rar;
      const stage = card.stage === 0 ? 'Básica' : 'Fase 1 · de ' + esc(Cards.byId[card.from].name);
      const atks = card.attacks.map(function (a) {
        return '<div class="atk"><div class="atk-cost">' + pips(a.cost) + '</div>' +
          '<div class="atk-body"><div class="atk-name">' + esc(a.name) + '</div>' +
          (a.text ? '<div class="atk-text">' + esc(a.text) + '</div>' : '') + '</div>' +
          '<div class="atk-dmg">' + (a.dmg || '') + '</div></div>';
      }).join('');
      let ret = '';
      for (let i = 0; i < card.retreat; i++) ret += '<span class="pip p-x sm">' + Cards.icon('x', 10, '#fff') + '</span>';
      html = '<div class="c-in">' +
        '<div class="c-head"><div class="c-title"><div class="c-stage">' + stage + '</div><div class="c-name">' + esc(card.name) + '</div></div>' +
        '<div class="c-hp"><small>PS</small> ' + card.hp + ' ' + Cards.icon(card.type, 16, T.c2) + '</div></div>' +
        '<div class="c-art"><canvas width="440" height="300"></canvas></div>' +
        '<div class="c-meta"><span>Debilidad ' + Cards.icon(Cards.WEAK[card.type], 11) + ' ×2</span><span>Retirada ' + (ret || '—') + '</span></div>' +
        '<div class="c-atks">' + atks + '</div>' +
        '<div class="c-low"><div class="c-flavor">' + esc(card.flavor || '') + '</div>' +
        (opts.qr ? '<div class="c-qr"><canvas></canvas><b>Escanéame</b></div>' : '') + '</div>' +
        '<div class="c-foot"><span>' + sym + ' ' + Cards.RARITY[rar] + (card.prize > 1 ? ' · vale 2 KO' : '') + '</span><span>' + number(card) + '</span></div>' +
        '</div>';
    } else if (card.kind === 't') {
      el.className = 'card k-t r-' + rar;
      html = '<div class="c-in">' +
        '<div class="c-head"><div class="c-title"><div class="c-stage">Entrenador</div><div class="c-name">' + esc(card.name) + '</div></div></div>' +
        '<div class="c-art"><canvas width="440" height="300"></canvas></div>' +
        '<div class="c-meta"><span>Un entrenador por turno</span></div>' +
        '<div class="c-atks"><div class="t-text">' + esc(card.text) + '</div></div>' +
        '<div class="c-low"><div class="c-flavor">' + esc(card.flavor || '') + '</div>' +
        (opts.qr ? '<div class="c-qr"><canvas></canvas><b>Escanéame</b></div>' : '') + '</div>' +
        '<div class="c-foot"><span>' + sym + ' ' + Cards.RARITY[rar] + '</span><span>' + number(card) + '</span></div>' +
        '</div>';
    } else { // energía
      el.className = 'card k-e t-' + card.type;
      const T = Cards.TINFO[card.type];
      html = '<div class="c-in"><div class="c-head"><div class="c-title"><div class="c-stage">Energía básica</div><div class="c-name">' + esc(card.name) + '</div></div></div>' +
        '<div class="c-art e-art" style="background:radial-gradient(circle,' + T.light + ',' + T.c1 + ')">' + Cards.icon(card.type, 120, T.c2) + '</div></div>';
    }
    el.innerHTML = html;
    const cv = el.querySelector('.c-art canvas');
    if (cv) drawArt(cv, card);
    if (opts.qr) el.classList.add('hasqr');
    const qc = el.querySelector('.c-qr canvas');
    if (qc && opts.qr) { // QR vectorial (nítido al imprimir)
      const n = opts.qr.n, q = 2, tot = n + q * 2;
      let d = '';
      for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) if (opts.qr.d[y * n + x] === '1') d += 'M' + (x + q) + ' ' + (y + q) + 'h1v1h-1z';
      const holder = document.createElement('div');
      holder.innerHTML = '<svg viewBox="0 0 ' + tot + ' ' + tot + '" shape-rendering="crispEdges" style="width:calc(var(--u)*15);height:calc(var(--u)*15);display:block;margin:0 auto">' +
        '<rect width="' + tot + '" height="' + tot + '" fill="#fff"/><path d="' + d + '" fill="#000"/></svg>';
      qc.parentNode.replaceChild(holder.firstChild, qc);
    }
    return el;
  }

  root.CardView = { make: make, drawArt: drawArt };
})(typeof window !== 'undefined' ? window : globalThis);
