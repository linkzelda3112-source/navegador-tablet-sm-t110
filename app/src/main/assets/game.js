'use strict';
/* Sendero del Errante — roguelite RPG vertical de rutas con combate automático + toques.
   Arte en art.js. Todo se guarda en localStorage (monedas, talentos, récord). */
(function () {
  /* ====================== utilidades ====================== */
  const $ = (s, r) => (r || document).querySelector(s);
  const rnd = (a, b) => a + Math.random() * (b - a);
  const ri = (a, b) => Math.floor(rnd(a, b + 1));
  const pick = a => a[Math.floor(Math.random() * a.length)];
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const fmt = n => Math.round(n).toLocaleString('es-MX');
  const shuffle = a => { for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); const t = a[i]; a[i] = a[j]; a[j] = t; } return a; };
  const STAGES = 20;

  /* ====================== guardado ====================== */
  const SAVE_KEY = 'sendero.errante.v1';
  const save = { coins: 0, talents: { hp: 0, dmg: 0, spd: 0, luck: 0 }, best: { zone: 1, stage: 1 }, sound: true, potions: 0, elixirs: 0, runs: 0 };
  let dirty = false;
  function loadSave() {
    try {
      const s = JSON.parse(localStorage.getItem(SAVE_KEY));
      if (s && typeof s === 'object') {
        Object.assign(save, s);
        save.talents = Object.assign({ hp: 0, dmg: 0, spd: 0, luck: 0 }, s.talents || {});
        save.best = Object.assign({ zone: 1, stage: 1 }, s.best || {});
      }
    } catch (e) { /* sin almacenamiento: se juega igual */ }
  }
  function persist() { dirty = false; try { localStorage.setItem(SAVE_KEY, JSON.stringify(save)); } catch (e) { } }

  /* ====================== sonido ====================== */
  let AC = null; const lastSfx = {};
  function ac() {
    if (!save.sound) return null;
    try {
      if (!AC) AC = new (window.AudioContext || window.webkitAudioContext)();
      if (AC.state === 'suspended') AC.resume();
    } catch (e) { return null; }
    return AC;
  }
  function tone(f, d, type, v, slide) {
    const a = ac(); if (!a) return;
    try {
      const t = a.currentTime, o = a.createOscillator(), g = a.createGain();
      o.type = type || 'square'; o.frequency.setValueAtTime(f, t);
      if (slide) o.frequency.exponentialRampToValueAtTime(Math.max(30, f + slide), t + d);
      g.gain.setValueAtTime(v || 0.05, t); g.gain.exponentialRampToValueAtTime(0.0001, t + d);
      o.connect(g); g.connect(a.destination); o.start(t); o.stop(t + d + 0.02);
    } catch (e) { }
  }
  const SFX = {
    hit: () => tone(210, 0.07, 'square', 0.045, -90),
    tap: () => tone(330, 0.05, 'triangle', 0.05, -120),
    crit: () => { tone(560, 0.09, 'square', 0.05, -200); tone(840, 0.06, 'triangle', 0.04); },
    hurt: () => tone(120, 0.14, 'sawtooth', 0.06, -60),
    parry: () => { tone(900, 0.1, 'triangle', 0.07, 400); tone(1300, 0.14, 'sine', 0.05); },
    warn: () => tone(500, 0.12, 'sawtooth', 0.04, 160),
    fire: () => tone(160, 0.35, 'sawtooth', 0.07, -100),
    heal: () => { tone(440, 0.12, 'sine', 0.06, 200); setTimeout(() => tone(660, 0.18, 'sine', 0.05, 200), 90); },
    storm: () => { tone(900, 0.12, 'sawtooth', 0.05, -700); setTimeout(() => tone(700, 0.12, 'sawtooth', 0.05, -500), 110); },
    kill: () => tone(260, 0.12, 'triangle', 0.05, -160),
    coin: () => tone(1200, 0.07, 'sine', 0.04, 400),
    level: () => { [520, 660, 880].forEach((f, i) => setTimeout(() => tone(f, 0.16, 'triangle', 0.06), i * 90)); },
    click: () => tone(420, 0.04, 'triangle', 0.04),
    die: () => tone(220, 0.7, 'sawtooth', 0.07, -170),
  };
  function sfx(n) {
    if (!save.sound) return;
    const now = performance.now();
    if (lastSfx[n] && now - lastSfx[n] < 45) return;
    lastSfx[n] = now; (SFX[n] || (() => { }))();
  }
  function vibrate(ms) { try { if (navigator.vibrate) navigator.vibrate(ms); } catch (e) { } }

  /* ====================== datos del juego ====================== */
  const ETYPES = {
    goblin: { hp: 38, atk: 7, int: 1.5, xp: 9, coin: 6, h: 58, w: 40, heavy: 0 },
    imp:    { hp: 30, atk: 9, int: 1.25, xp: 10, coin: 7, h: 52, w: 42, heavy: 0 },
    beast:  { hp: 95, atk: 11, int: 1.9, xp: 20, coin: 14, h: 62, w: 76, heavy: 3 },
    ogre:   { hp: 280, atk: 15, int: 1.8, xp: 70, coin: 55, h: 118, w: 84, heavy: 2 },
    boss:   { hp: 1200, atk: 20, int: 1.6, xp: 240, coin: 240, h: 175, w: 120, heavy: 3 },
  };

  const NODE = {
    combat: { col: '#c9483f', label: 'COMBATE', sub: 'Enemigos corruptos' },
    elite:  { col: '#a24ac4', label: 'ÉLITE', sub: 'Recompensa rara' },
    fogata: { col: '#f08a2e', label: 'FOGATA', sub: 'Descanso / Mejora' },
    evento: { col: '#4a8fd6', label: 'EVENTO', sub: 'Decisión incierta' },
    tesoro: { col: '#e6b84c', label: 'TESORO', sub: 'Oro y reliquias' },
    boss:   { col: '#d12f2f', label: 'JEFE', sub: '' },
  };
  const ICON = {
    combat: '<path d="M4 4l16 16M20 4L4 20M3 8l5-5M21 8l-5-5M8 21l-5-5M16 21l5-5"/>',
    elite: '<path d="M12 3a8 8 0 0 0-5 14v3h10v-3a8 8 0 0 0-5-14z" class="fillsoft"/><circle cx="9" cy="12" r="1.8" fill="currentColor"/><circle cx="15" cy="12" r="1.8" fill="currentColor"/><path d="M10 20v-2.5M14 20v-2.5"/>',
    fogata: '<path d="M12 2c1 4 6 6 6 11a6 6 0 0 1-12 0c0-2.5 1.2-4 2.5-5.2.2 2 1 3 2 3.2C11 8 11 5 12 2z" class="fillsoft"/>',
    evento: '<path d="M9 9a3 3 0 1 1 4.5 2.6C12.5 12.3 12 13 12 14.5"/><circle cx="12" cy="18.6" r="1.1" fill="currentColor"/>',
    tesoro: '<path d="M4 10a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v9H4z" class="fillsoft"/><path d="M4 12.5h16"/><rect x="10.5" y="13" width="3" height="3.4" fill="currentColor"/>',
    boss: '<path d="M5 21V10a7 7 0 0 1 14 0v11M5 21h14M9 21v-9M12 21v-9M15 21v-9" class="fillsoft"/>',
  };

  const SKILLS = [
    { id: 'fire', cd: 7 },
    { id: 'heal', cd: 12 },
    { id: 'storm', cd: 10 },
  ];

  const RAR = { c: 'COMÚN', r: 'RARA', e: 'ÉPICA' };
  const CARDS = [
    { id: 'spd', n: 'Filo Veloz', d: '+20% de velocidad de ataque', t: 'c', fn: h => { h.spdMul *= 1.2; } },
    { id: 'dmg', n: 'Fuerza Bruta', d: '+18% de daño', t: 'c', fn: h => { h.dmgMul *= 1.18; } },
    { id: 'hp', n: 'Corazón de Roble', d: '+25% de vida máxima y curas 25%', t: 'c', fn: h => { h.hpMul *= 1.25; }, heal: 0.25 },
    { id: 'crit', n: 'Ojo de Halcón', d: '+12% de probabilidad de crítico', t: 'c', fn: h => { h.crit += 0.12; } },
    { id: 'cdr', n: 'Maestría', d: 'Las habilidades se recargan 15% más rápido', t: 'c', fn: h => { h.cdr = Math.min(0.6, h.cdr + 0.15); } },
    { id: 'armor', n: 'Piel de Piedra', d: 'Recibes 12% menos de daño', t: 'c', fn: h => { h.armor = Math.min(0.6, h.armor + 0.12); } },
    { id: 'tap', n: 'Dedos Rápidos', d: 'Tus toques hacen +60% de daño', t: 'c', fn: h => { h.tapMul *= 1.6; } },
    { id: 'regen', n: 'Savia Vital', d: 'Regeneras 0.8% de vida por segundo', t: 'r', fn: h => { h.regen += 0.008; } },
    { id: 'steal', n: 'Sed de Sangre', d: 'Recuperas 5% del daño como vida', t: 'r', fn: h => { h.steal += 0.05; } },
    { id: 'combo', n: 'Ritmo Frenético', d: '+1% de daño extra por punto de combo', t: 'r', fn: h => { h.comboBonus += 0.01; } },
    { id: 'gold', n: 'Fortuna', d: '+30% de monedas', t: 'r', fn: h => { h.goldMul *= 1.3; } },
    { id: 'poison', n: 'Toque Venenoso', d: 'Tus toques envenenan al enemigo', t: 'e', once: true, fn: h => { h.poison = true; } },
    { id: 'thorns', n: 'Espinas', d: 'Reflejas 35% del daño que recibes', t: 'e', fn: h => { h.thorns += 0.35; } },
    { id: 'parry', n: 'Guardia Perfecta', d: 'Parada más amplia (+0.3 s) y curas 6% al parar', t: 'e', fn: h => { h.parryWin += 0.3; h.parryHeal += 0.06; } },
  ];
  const RELICS = [
    { id: 'r_fang', n: 'Colmillo de Jabalí', d: '+30% de daño', fn: h => { h.dmgMul *= 1.3; } },
    { id: 'r_amulet', n: 'Amuleto del Errante', d: '+35% de vida máxima', fn: h => { h.hpMul *= 1.35; } },
    { id: 'r_horn', n: 'Cuerno Rúnico', d: 'Habilidades -25% de recarga', fn: h => { h.cdr = Math.min(0.6, h.cdr + 0.25); } },
    { id: 'r_eye', n: 'Ojo de Basilisco', d: '+15% de crítico y críticos x2.5', fn: h => { h.crit += 0.15; h.critMul = 2.5; } },
    { id: 'r_storm', n: 'Gema de Tormenta', d: 'Tormenta lanza 3 rayos más', fn: h => { h.stormBonus += 3; } },
    { id: 'r_ember', n: 'Brasas Eternas', d: 'Corte Ígneo quema el doble', fn: h => { h.fireBurn *= 2; } },
    { id: 'r_moss', n: 'Escudo Musgoso', d: 'Recibes 20% menos de daño', fn: h => { h.armor = Math.min(0.6, h.armor + 0.2); } },
    { id: 'r_hourglass', n: 'Reloj de Arena', d: '+25% de velocidad de ataque', fn: h => { h.spdMul *= 1.25; } },
  ];

  const goldAmt = m => Math.round(ri(70, 120) * m * (1 + (G.stage - 1) * 0.12) * (1 + (G.zone - 1) * 0.6) * G.hero.goldMul);
  const EVENTS = [
    { t: 'Cofre oxidado', b: 'Un cofre cubierto de óxido yace entre las raíces. Algo se mueve cerca.', o: [
      { l: 'Abrirlo', s: '50% oro · 50% emboscada', f: () => {
        if (Math.random() < 0.5) { const c = goldAmt(1.6); addCoins(c); return { text: 'Dentro hay <span class="big">+' + fmt(c) + ' monedas</span>' }; }
        return { text: '¡Era una trampa! Te rodean enemigos.', ambush: true };
      } },
      { l: 'Ignorarlo', s: 'Seguir el camino', f: () => ({ text: 'Sigues tu camino sin mirar atrás.' }) } ] },
    { t: 'Altar de sangre', b: 'Un altar húmedo late con luz roja. Exige un precio.', o: [
      { l: 'Ofrecer sangre', s: '-20% de vida · +20% de daño', f: () => { hurtHero(0.2); applyEffect({ id: 'altar', fn: h => { h.dmgMul *= 1.2; } }, true); return { text: 'Tu espada arde con una furia nueva.<span class="big">+20% de daño</span>' }; } },
      { l: 'Rechazar', s: 'No pasa nada', f: () => ({ text: 'El altar se apaga lentamente.' }) } ] },
    { t: 'Fuente brillante', b: 'Una fuente de agua luminosa brota de una roca cubierta de musgo.', o: [
      { l: 'Beber', s: '60% curar 40% · 40% perder 15%', f: () => {
        if (Math.random() < 0.6) { healHero(G.hero.maxHp * 0.4); return { text: 'El agua te llena de energía.<span class="big">+40% de vida</span>' }; }
        hurtHero(0.15); return { text: 'El agua estaba envenenada.<span class="big">-15% de vida</span>' };
      } },
      { l: 'Pasar de largo', s: 'Seguir el camino', f: () => ({ text: 'Prefieres no arriesgarte.' }) } ] },
    { t: 'Mercader errante', b: 'Un viajero encapuchado ofrece pociones a buen precio.', o: [
      { l: 'Comprar poción', s: '120 monedas', f: () => {
        if (save.coins >= 120) { save.coins -= 120; save.potions++; dirty = true; return { text: 'Guardas la poción en tu inventario.' }; }
        return { text: 'No te alcanzan las monedas.' };
      } },
      { l: 'Seguir', s: 'No comprar nada', f: () => ({ text: 'El mercader se encoge de hombros.' }) } ] },
    { t: 'Santuario olvidado', b: 'Un santuario cubierto de hiedra guarda ecos de un poder antiguo.', o: [
      { l: 'Rezar', s: 'Ganas experiencia', f: () => { gainXp(G.hero.need * 0.7); return { text: 'Sientes cómo tu espíritu se fortalece.' }; } },
      { l: 'Profanarlo', s: 'Reliquia · -25% de vida', f: () => { hurtHero(0.25); const r = giveRelic(); return { text: r ? 'Te llevas <span class="big">' + r.n + '</span>' + r.d : 'No queda nada que llevarse.' }; } } ] },
  ];

  /* ====================== estado ====================== */
  const cv = $('#cv'), ctx = cv.getContext('2d');
  let SW = 360, SH = 300, DPR = 1, U = 1, GY = 230, HEROX = 80, HEROY = 250;
  const G = {
    mode: 'title', t: 0, zone: 1, stage: 1, routes: [], scroll: 0, walkT: 0, pendingNode: null, chosen: -1,
    freeze: true, modalOpen: false, panelOpen: false, hidden: false,
    enemies: [], hero: null, combo: 0, comboT: 0, shake: 0, hitstop: 0,
    particles: [], floats: [], fx: [], timers: [], fireflies: [],
    kills: 0, runCoins: 0, pendingLevels: 0, relics: [], picks: {}, cd: [0, 0, 0], cdMax: [7, 12, 10],
    fightType: 'combat', victory: false, dying: false, flashHp: 0, coinShow: 0, returnModal: null,
  };

  function resize() {
    const r = cv.getBoundingClientRect();
    DPR = Math.min(window.devicePixelRatio || 1, 2.5);
    SW = Math.max(100, r.width); SH = Math.max(100, r.height);
    cv.width = Math.round(SW * DPR); cv.height = Math.round(SH * DPR);
    U = SH / 320; GY = SH * 0.78; HEROX = SW * 0.2; HEROY = GY + 15 * U;
  }

  /* ====================== héroe ====================== */
  const xpNeed = l => Math.round(26 + l * 20 + l * l * 2.4);
  function newHero() {
    const tl = save.talents;
    const h = {
      lvl: 1, xp: 0, need: xpNeed(1), baseHp: 220, baseAtk: 16,
      hpMul: 1 + 0.08 * tl.hp, dmgMul: 1 + 0.06 * tl.dmg, spdMul: 1 + 0.04 * tl.spd,
      crit: 0.05 + 0.02 * tl.luck, critMul: 2, armor: 0, steal: 0, cdr: 0, tapMul: 1, poison: false,
      comboBonus: 0.02, regen: 0, thorns: 0, goldMul: 1 + 0.05 * tl.luck, parryWin: 0.7, parryHeal: 0,
      stormBonus: 0, fireBurn: 1, sharpen: 0,
      hp: 1, atkT: 0.5, swing: 0, flash: 0, dead: false, maxHp: 1, atk: 1, atkInt: 1,
    };
    recalc(h); h.hp = h.maxHp; return h;
  }
  function recalc(h) {
    h.maxHp = Math.round((h.baseHp + 12 * (h.lvl - 1)) * h.hpMul);
    h.atk = (h.baseAtk + 1.8 * (h.lvl - 1)) * h.dmgMul * (1 + h.sharpen);
    h.atkInt = 0.85 / h.spdMul;
  }
  function applyEffect(e, noPick) {
    const h = G.hero, old = h.maxHp;
    e.fn(h); recalc(h);
    if (h.maxHp > old) h.hp += h.maxHp - old;
    if (e.heal) h.hp = Math.min(h.maxHp, h.hp + h.maxHp * e.heal);
    if (!noPick) G.picks[e.id] = (G.picks[e.id] || 0) + 1;
  }
  function healHero(n) {
    const h = G.hero, before = h.hp; h.hp = Math.min(h.maxHp, h.hp + n);
    const d = h.hp - before;
    if (d > 0.5) { float(HEROX, HEROY - 100 * U, '+' + fmt(d), '#6ef28f', 1.1); burst(HEROX, HEROY - 50 * U, '#6ef28f', 8, 90, 0.7, 3 * U); }
  }
  function hurtHero(pct) { const h = G.hero; h.hp = Math.max(1, h.hp - h.maxHp * pct); G.flashHp = 0.25; }
  function giveRelic() {
    const free = RELICS.filter(r => G.relics.indexOf(r.id) < 0);
    if (!free.length) return null;
    const r = pick(free); G.relics.push(r.id); applyEffect(r, true); return r;
  }
  function addCoins(n) { save.coins += n; G.runCoins += n; dirty = true; }
  const comboMul = () => 1 + Math.min(G.combo, 60) * G.hero.comboBonus;

  function gainXp(n) {
    const h = G.hero; h.xp += n;
    while (h.xp >= h.need) {
      h.xp -= h.need; h.lvl++; h.need = xpNeed(h.lvl);
      const old = h.maxHp; recalc(h); h.hp = Math.min(h.maxHp, h.hp + (h.maxHp - old) + h.maxHp * 0.2);
      G.pendingLevels++; sfx('level');
      float(HEROX, HEROY - 125 * U, '¡NIVEL ' + h.lvl + '!', '#ffd45e', 1.4);
    }
    if (G.pendingLevels > 0 && !G.modalOpen && G.mode !== 'dead') later(0.35, () => { if (!G.modalOpen && G.pendingLevels > 0) openCards(); });
  }

  /* ====================== efectos visuales ====================== */
  function later(sec, fn) { G.timers.push({ t: sec, fn }); }
  function float(x, y, text, col, size) { G.floats.push({ x: x + rnd(-8, 8), y, text, col, size: size || 1, life: 0.9, max: 0.9 }); if (G.floats.length > 40) G.floats.shift(); }
  function burst(x, y, col, n, spd, life, size) {
    for (let i = 0; i < n; i++) {
      const a = rnd(0, 6.283), s = rnd(0.3, 1) * spd;
      G.particles.push({ x, y, vx: Math.cos(a) * s, vy: Math.sin(a) * s - 30, life, max: life, col, size: rnd(0.6, 1) * size });
    }
    if (G.particles.length > 260) G.particles.splice(0, G.particles.length - 260);
  }
  function fx(o) { G.fx.push(Object.assign({ t: 0, max: 0.3 }, o)); }
  function shake(v) { G.shake = Math.max(G.shake, v); }

  /* ====================== rutas ====================== */
  function genRoutes() {
    G.routes = [];
    for (let s = 1; s <= STAGES; s++) {
      if (s === STAGES) { G.routes[s] = ['boss']; continue; }
      const n = s === 1 ? 2 : ri(2, 3), opts = ['combat'];
      while (opts.length < n) {
        const pool = [['fogata', 1.2], ['evento', 1.3], ['tesoro', 0.8]];
        if (s >= 4) pool.push(['elite', 1.1]);
        const avail = pool.filter(p => opts.indexOf(p[0]) < 0);
        if (!avail.length) { opts.push('combat'); continue; }
        let tot = 0; avail.forEach(p => tot += p[1]);
        let r = Math.random() * tot, chosen = avail[0][0];
        for (const p of avail) { r -= p[1]; if (r <= 0) { chosen = p[0]; break; } }
        opts.push(chosen);
      }
      G.routes[s] = shuffle(opts);
    }
    const r19 = G.routes[STAGES - 1];
    if (r19.indexOf('fogata') < 0) r19[r19.length - 1 > 0 ? r19.length - 1 : 0] = 'fogata';
    if (r19.indexOf('combat') < 0 && r19.length > 1) r19[0] = 'combat';
  }

  function xs(n) { return n === 1 ? [50] : n === 2 ? [32, 68] : [17, 50, 83]; }
  const Y_BOSS = 8, Y_PREV = 28, Y_CH = 53, Y_HERE = 90;

  function nodeEl(type, o) {
    const w = document.createElement('div');
    w.className = 'nwrap' + (o.small ? ' small' : '') + (o.here ? ' here' : '');
    w.style.left = o.x + '%'; w.style.top = o.y + '%'; w.style.setProperty('--tc', o.here ? '#e6b84c' : NODE[type].col);
    const b = document.createElement('button'); b.className = 'node' + (o.choice ? ' pick' : '');
    b.setAttribute('aria-label', NODE[type].label);
    if (!o.here) b.innerHTML = '<svg viewBox="0 0 24 24">' + ICON[type] + '</svg>';
    if (o.choice) { b.addEventListener('click', () => chooseNode(o.i)); w.dataset.i = o.i; }
    w.appendChild(b);
    if (o.choice) {
      const l = document.createElement('div'); l.className = 'nlabel';
      const sub = type === 'boss' ? Art.bossName(G.zone) : NODE[type].sub;
      l.innerHTML = NODE[type].label + '<small>' + sub + '</small>'; w.appendChild(l);
    }
    return w;
  }

  function renderMap() {
    const nodes = $('#nodes'), lines = $('#lines');
    nodes.innerHTML = ''; lines.innerHTML = '';
    const s = G.stage, ch = G.routes[s] || [], cx = xs(ch.length);
    let svg = '';
    const hx = 50;
    ch.forEach((t, i) => { svg += '<path class="main" d="M' + hx + ' ' + Y_HERE + ' Q ' + ((hx + cx[i]) / 2) + ' ' + ((Y_HERE + Y_CH) / 2 + 4) + ' ' + cx[i] + ' ' + Y_CH + '"/>'; });
    const prev = s < STAGES ? G.routes[s + 1] : null;
    if (prev) {
      const px = xs(prev.length);
      ch.forEach((t, i) => prev.forEach((p, j) => { svg += '<path d="M' + cx[i] + ' ' + Y_CH + ' L ' + px[j] + ' ' + Y_PREV + '"/>'; }));
      if (s + 1 < STAGES) prev.forEach((p, j) => { svg += '<path d="M' + px[j] + ' ' + Y_PREV + ' L 50 ' + Y_BOSS + '"/>'; });
    }
    lines.innerHTML = svg;
    if (s + 1 < STAGES && prev) nodes.appendChild(nodeEl('boss', { x: 50, y: Y_BOSS, small: true }));
    if (prev) { const px = xs(prev.length); prev.forEach((p, j) => nodes.appendChild(nodeEl(p, { x: px[j], y: Y_PREV, small: true }))); }
    ch.forEach((t, i) => nodes.appendChild(nodeEl(t, { x: cx[i], y: Y_CH, choice: true, i })));
    nodes.appendChild(nodeEl('combat', { x: 50, y: Y_HERE, here: true }));
    syncMapState();
  }
  function syncMapState() {
    const m = $('#map');
    m.classList.toggle('busy', G.mode === 'fight' || G.mode === 'dead' || G.mode === 'title');
    m.classList.toggle('walk', G.mode === 'walk');
    document.querySelectorAll('#nodes .nwrap[data-i]').forEach(w => {
      const i = +w.dataset.i;
      w.classList.toggle('chosen', G.mode === 'walk' && i === G.chosen);
      w.classList.toggle('faded', G.mode === 'walk' && i !== G.chosen);
    });
  }
  function banner() {
    $('#zonebanner').textContent = 'ZONA ' + G.zone + ': ' + Art.zoneName(G.zone).toUpperCase() + ' - ETAPA ' + G.stage + '/' + STAGES;
  }

  /* ====================== flujo de la partida ====================== */
  function startRun() {
    G.hero = newHero(); G.zone = 1; G.stage = 1; G.enemies = []; G.fx = []; G.floats = []; G.particles = []; G.timers = [];
    G.combo = 0; G.comboT = 0; G.kills = 0; G.runCoins = 0; G.pendingLevels = 0; G.relics = []; G.picks = {};
    G.cd = [0, 0, 0]; G.victory = false; G.dying = false; G.chosen = -1; G.returnModal = null;
    genRoutes(); G.mode = 'choose'; banner(); renderMap(); recomputeFreeze();
  }
  function chooseNode(i) {
    if (G.mode !== 'choose' || G.freeze) return;
    G.chosen = i; G.pendingNode = G.routes[G.stage][i]; G.mode = 'walk'; G.walkT = 1.0;
    sfx('click'); syncMapState();
  }
  function resolveNode(type) {
    if (type === 'combat' || type === 'elite' || type === 'boss') { startFight(type); return; }
    if (type === 'fogata') showFogata();
    else if (type === 'evento') showEvento();
    else showTesoro();
  }
  function advanceStage() {
    G.mode = 'choose'; G.chosen = -1;
    if (G.stage >= STAGES) {
      G.zone++; G.stage = 1; genRoutes();
      healHero(G.hero.maxHp * 0.5);
    } else G.stage++;
    if (G.zone > save.best.zone || (G.zone === save.best.zone && G.stage > save.best.stage)) { save.best = { zone: G.zone, stage: G.stage }; dirty = true; }
    banner(); renderMap(); recomputeFreeze(); persist();
  }

  function compose(type) {
    const s = G.stage;
    if (type === 'boss') return ['boss'];
    if (type === 'elite') return ['ogre', pick(['goblin', 'imp'])].concat(s > 10 ? [pick(['goblin', 'imp'])] : []);
    const n = clamp(1 + Math.floor(s / 6) + ri(0, 1), 1, 4), pool = s < 4 ? ['goblin', 'imp'] : ['goblin', 'imp', 'beast'], out = [];
    for (let i = 0; i < n; i++) out.push(pick(pool));
    return out;
  }
  function mkEnemy(type) {
    const b = ETYPES[type];
    const n = (G.zone - 1) * STAGES + (G.stage - 1);                  // avance total en etapas
    const hs = 1.8 * Math.pow(1.16, n) * (1 + n * 0.05), as = 0.8 * Math.pow(1.105, n) * (1 + n * 0.03);
    return {
      type, zone: G.zone, maxHp: b.hp * hs, hp: b.hp * hs, atk: b.atk * as, int: b.int, cd: rnd(0.8, 1.8) + 0.8,
      xp: b.xp * 1.6 * (1 + n * 0.12),
      coin: Math.round(b.coin * (1 + n * 0.1) * G.hero.goldMul),
      h: b.h, w: b.w, heavy: b.heavy, n: 0, tele: 0, teleMax: 0, stun: 0, flash: 0, x: SW * 1.2, y: GY, tx: SW * 0.7,
      burn: null, poison: null, dead: false, fade: 0, lunge: 0, seed: Math.random() * 10, dotAcc: 0, dotT: 0, summoned: false,
    };
  }
  function startFight(type, forced) {
    G.mode = 'fight'; G.fightType = type; G.victory = false;
    G.enemies = (forced || compose(type)).map((t, i) => { const e = mkEnemy(t); e.x = SW * 1.1 + i * 70 * U; return e; });
    G.hero.atkT = 0.7; banner(); syncMapState();
  }
  function endFight() {
    const h = G.hero; healHero(h.maxHp * 0.08);
    persist();
    if (G.fightType === 'boss') {
      const c = Math.round(300 * (1 + (G.zone - 1) * 0.6) * h.goldMul); addCoins(c);
      const r = giveRelic();
      showModal({
        title: '¡Zona despejada!', cls: 'victory',
        body: '<p>Derrotaste a ' + Art.bossName(G.zone) + '.</p><span class="big">+' + fmt(c) + ' monedas</span>' +
          (r ? '<p style="margin-top:10px">Reliquia: <b>' + r.n + '</b><br>' + r.d + '</p>' : '') + '<p style="margin-top:8px">Recuperas la mitad de tu vida.</p>',
        buttons: [{ label: 'Seguir al siguiente camino', cls: 'go', fn: advanceStage }],
      });
      sfx('level'); return;
    }
    if (G.fightType === 'elite') {
      const r = giveRelic();
      showModal({
        title: 'Élite derrotado', body: r ? '<p>Entre los restos encuentras una reliquia:</p><span class="big">' + r.n + '</span><p>' + r.d + '</p>' : '<p>No queda nada de valor.</p>',
        buttons: [{ label: 'Continuar', cls: 'go', fn: advanceStage }],
      });
      return;
    }
    advanceStage();
  }

  /* ====================== ventanas ====================== */
  const modal = $('#modal'), mTitle = $('#mtitle'), mBody = $('#mbody'), mBtns = $('#mbtns');
  function recomputeFreeze() { G.freeze = G.modalOpen || G.panelOpen || G.hidden; }
  function showModal(o) {
    G.modalOpen = true; recomputeFreeze();
    mTitle.textContent = o.title; mBody.innerHTML = o.body || ''; mBtns.innerHTML = '';
    modal.className = o.cls || '';
    (o.buttons || []).forEach(b => {
      const el = document.createElement('button');
      el.className = 'mbtn' + (b.cls ? ' ' + b.cls : '');
      el.innerHTML = (b.rar ? '<span class="rar">' + b.rar + '</span>' : '') + '<b>' + b.label + '</b>' + (b.sub ? '<small>' + b.sub + '</small>' : '');
      el.addEventListener('click', () => {
        if (el.dataset.used) return; el.dataset.used = '1';
        sfx('click'); closeModal(); if (b.fn) b.fn();
        if (!G.modalOpen && G.pendingLevels > 0 && G.mode !== 'dead') openCards();
      });
      mBtns.appendChild(el);
    });
    modal.hidden = false;
  }
  function closeModal() { modal.hidden = true; G.modalOpen = false; recomputeFreeze(); }
  function showResult(res, then) {
    showModal({ title: 'Resultado', body: '<p>' + res.text + '</p>', buttons: [{ label: 'Continuar', cls: 'go', fn: () => { if (res.ambush) { startFight('combat', ['goblin', 'goblin', 'imp']); } else if (then) then(); } }] });
  }

  function openCards() {
    if (G.pendingLevels <= 0) return;
    const h = G.hero, pool = CARDS.filter(c => !(c.once && G.picks[c.id]));
    const wt = { c: 6, r: 3, e: 1 }, chosen = [];
    while (chosen.length < 3 && pool.length > chosen.length) {
      let tot = 0; pool.forEach(c => { if (chosen.indexOf(c) < 0) tot += wt[c.t]; });
      let r = Math.random() * tot, sel = null;
      for (const c of pool) { if (chosen.indexOf(c) >= 0) continue; r -= wt[c.t]; if (r <= 0) { sel = c; break; } }
      if (!sel) sel = pool.find(c => chosen.indexOf(c) < 0);
      chosen.push(sel);
    }
    G.pendingLevels--;
    showModal({
      title: '¡Nivel ' + h.lvl + '!', body: '<p>Elige una mejora para esta partida</p>',
      buttons: chosen.map(c => ({ label: c.n, sub: c.d, rar: RAR[c.t], cls: c.t, fn: () => { applyEffect(c); sfx('coin'); float(HEROX, HEROY - 110 * U, c.n, '#9ee8ff', 1.1); } })),
    });
  }

  function showFogata() {
    showModal({
      title: 'Fogata', body: '<p>Las brasas crepitan. Es un buen lugar para recuperar el aliento.</p>',
      buttons: [
        { label: 'Descansar', sub: 'Recuperas 40% de tu vida', fn: () => { healHero(G.hero.maxHp * 0.4); advanceStage(); } },
        { label: 'Afilar el arma', sub: '+10% de daño en esta partida', fn: () => { applyEffect({ id: 'forja', fn: h => { h.sharpen += 0.1; } }, true); float(HEROX, HEROY - 110 * U, '+10% daño', '#ffb067', 1.1); advanceStage(); } },
      ],
    });
  }
  function showTesoro() {
    const c = goldAmt(1.4); addCoins(c);
    const r = Math.random() < 0.5 ? giveRelic() : null;
    sfx('coin');
    showModal({
      title: '¡Tesoro!', body: '<span class="big">+' + fmt(c) + ' monedas</span>' + (r ? '<p style="margin-top:10px">Reliquia: <b>' + r.n + '</b><br>' + r.d + '</p>' : ''),
      buttons: [{ label: 'Continuar', cls: 'go', fn: advanceStage }],
    });
  }
  function showEvento() {
    const ev = pick(EVENTS);
    showModal({
      title: ev.t, body: '<p>' + ev.b + '</p>',
      buttons: ev.o.map(op => ({ label: op.l, sub: op.s, fn: () => { const res = op.f(); showResult(res, advanceStage); } })),
    });
  }

  function showTitle() {
    G.mode = 'title';
    const b = save.best;
    showModal({
      title: 'Sendero del Errante', cls: 'modal-title',
      body: '<p>Elige tu camino. El héroe pelea solo: tú lo ayudas con toques.</p>' +
        '<p>Toca a los enemigos para golpear. Si uno brilla en rojo, tócalo para parar su golpe fuerte.</p>' +
        '<p style="color:#8ea1ae;font-size:13px">Récord: Zona ' + b.zone + ', etapa ' + b.stage + '</p>',
      buttons: [{ label: 'Comenzar', cls: 'go', fn: startRun }],
    });
    G.returnModal = showTitle;
  }
  function showDeath() {
    persist();
    const h = G.hero;
    const again = () => { startRun(); };
    const render = () => showModal({
      title: 'Has caído', cls: 'death',
      body: '<p>Zona ' + G.zone + ': ' + Art.zoneName(G.zone) + '<br>Etapa ' + G.stage + ' de ' + STAGES + '</p>' +
        '<p>Nivel ' + h.lvl + ' · ' + G.kills + ' enemigos derrotados</p><span class="big">+' + fmt(G.runCoins) + ' monedas</span>' +
        '<p style="margin-top:8px;color:#8ea1ae;font-size:13px">Gasta tus monedas en Talentos para empezar más fuerte.</p>',
      buttons: [
        { label: 'Intentar de nuevo', cls: 'go', fn: again },
        { label: 'Talentos', sub: 'Mejoras permanentes', fn: () => openPanel('talents') },
      ],
    });
    G.returnModal = render; render();
  }

  /* ====================== paneles inferiores ====================== */
  const sheet = $('#sheet'), sheetBody = $('#sheetbody'), sheetTitle = $('#sheettitle');
  let panelTab = 'hero';
  const TALENTS = [
    { id: 'hp', n: 'Vitalidad', d: '+8% de vida máxima por nivel' },
    { id: 'dmg', n: 'Fuerza', d: '+6% de daño por nivel' },
    { id: 'spd', n: 'Agilidad', d: '+4% de velocidad de ataque por nivel' },
    { id: 'luck', n: 'Suerte', d: '+2% crítico y +5% monedas por nivel' },
  ];
  const talentCost = l => Math.round(90 * Math.pow(1.5, l));
  const SHOP = [
    { id: 'potion', n: 'Poción curativa', d: 'Cura 40% de tu vida. Se usa desde Inventario.', cost: 120 },
    { id: 'elixir', n: 'Elixir de enfoque', d: 'Recarga al instante tus 3 habilidades.', cost: 220 },
  ];
  function openPanel(tab) {
    if (G.modalOpen) closeModal();
    panelTab = tab; G.panelOpen = true; recomputeFreeze(); renderPanel(); sheet.hidden = false; sfx('click');
  }
  function closePanel() {
    sheet.hidden = true; G.panelOpen = false; recomputeFreeze(); persist();
    if ((G.mode === 'dead' || G.mode === 'title') && G.returnModal) G.returnModal();
  }
  function statRows() {
    const h = G.hero, s = 1 / h.atkInt;
    return [
      ['Nivel', h.lvl + ' (' + fmt(h.xp) + ' / ' + fmt(h.need) + ' EXP)'],
      ['Vida máxima', fmt(h.maxHp)], ['Daño por golpe', fmt(h.atk)], ['Velocidad de ataque', s.toFixed(2) + ' golpes/s'],
      ['Probabilidad de crítico', Math.round(h.crit * 100) + '%'], ['Daño crítico', 'x' + h.critMul.toFixed(1)],
      ['Armadura', Math.round(h.armor * 100) + '%'], ['Robo de vida', Math.round(h.steal * 100) + '%'],
      ['Bono por combo', '+' + Math.round(h.comboBonus * 100) + '% por punto'], ['Monedas', '+' + Math.round((h.goldMul - 1) * 100) + '%'],
    ];
  }
  function renderPanel() {
    const h = G.hero; let html = '';
    if (panelTab === 'hero') {
      sheetTitle.textContent = 'Héroe';
      html += statRows().map(r => '<div class="row"><span class="k">' + r[0] + '</span><span class="v">' + r[1] + '</span></div>').join('');
      html += '<div class="row"><span class="k">Sonido</span><button class="btn" data-act="sound">' + (save.sound ? 'Activado' : 'Silenciado') + '</button></div>';
      if (G.mode === 'choose' || G.mode === 'fight' || G.mode === 'walk') html += '<div class="row"><span class="k">Esta partida</span><button class="btn" data-act="giveup">Abandonar</button></div>';
    } else if (panelTab === 'inv') {
      sheetTitle.textContent = 'Inventario';
      html += '<div class="sub">Consumibles</div>';
      html += '<div class="row"><div class="info"><b>Poción curativa</b><small>Tienes ' + save.potions + ' · cura 40%</small></div><button class="btn" data-act="potion"' + (save.potions > 0 && G.hero && G.hero.hp < G.hero.maxHp && G.mode !== 'dead' && G.mode !== 'title' ? '' : ' disabled') + '>Usar</button></div>';
      html += '<div class="row"><div class="info"><b>Elixir de enfoque</b><small>Tienes ' + save.elixirs + ' · recarga habilidades</small></div><button class="btn" data-act="elixir"' + (save.elixirs > 0 && (G.mode === 'fight' || G.mode === 'choose') ? '' : ' disabled') + '>Usar</button></div>';
      html += '<div class="sub">Reliquias</div>';
      html += G.relics.length ? G.relics.map(id => { const r = RELICS.find(x => x.id === id); return '<div class="row"><div class="info"><b>' + r.n + '</b><small>' + r.d + '</small></div></div>'; }).join('') : '<div class="empty">Aún no tienes reliquias. Las sueltan los élites y los tesoros.</div>';
      html += '<div class="sub">Mejoras de esta partida</div>';
      const ids = Object.keys(G.picks).filter(k => CARDS.some(c => c.id === k));
      html += ids.length ? ids.map(id => { const c = CARDS.find(x => x.id === id); return '<div class="row"><div class="info"><b>' + c.n + (G.picks[id] > 1 ? ' x' + G.picks[id] : '') + '</b><small>' + c.d + '</small></div><span class="tag">' + RAR[c.t] + '</span></div>'; }).join('') : '<div class="empty">Sube de nivel para elegir mejoras.</div>';
    } else if (panelTab === 'talents') {
      sheetTitle.textContent = 'Talentos';
      html += '<div class="row"><span class="k">Monedas</span><span class="v" style="color:#ffd45e">' + fmt(save.coins) + '</span></div>';
      html += TALENTS.map(t => {
        const l = save.talents[t.id], cost = talentCost(l);
        return '<div class="row"><div class="info"><b>' + t.n + ' · nivel ' + l + '</b><small>' + t.d + '</small></div><button class="btn gold" data-act="talent" data-id="' + t.id + '"' + (save.coins >= cost && l < 25 ? '' : ' disabled') + '>' + fmt(cost) + '</button></div>';
      }).join('');
      html += '<div class="empty">Los talentos se aplican al empezar una partida nueva.</div>';
    } else {
      sheetTitle.textContent = 'Tienda';
      html += '<div class="row"><span class="k">Monedas</span><span class="v" style="color:#ffd45e">' + fmt(save.coins) + '</span></div>';
      html += SHOP.map(it => '<div class="row"><div class="info"><b>' + it.n + '</b><small>' + it.d + '</small></div><button class="btn gold" data-act="buy" data-id="' + it.id + '"' + (save.coins >= it.cost ? '' : ' disabled') + '>' + it.cost + '</button></div>').join('');
    }
    sheetBody.innerHTML = html;
  }
  sheetBody.addEventListener('click', ev => {
    const b = ev.target.closest('[data-act]'); if (!b || b.disabled) return;
    const act = b.dataset.act, id = b.dataset.id;
    if (act === 'sound') { save.sound = !save.sound; dirty = true; sfx('click'); }
    else if (act === 'talent') { const l = save.talents[id], c = talentCost(l); if (save.coins >= c) { save.coins -= c; save.talents[id]++; dirty = true; sfx('coin'); } }
    else if (act === 'buy') { const it = SHOP.find(x => x.id === id); if (save.coins >= it.cost) { save.coins -= it.cost; if (id === 'potion') save.potions++; else save.elixirs++; dirty = true; sfx('coin'); } }
    else if (act === 'potion') { if (save.potions > 0) { save.potions--; healHero(G.hero.maxHp * 0.4); dirty = true; sfx('heal'); } }
    else if (act === 'elixir') { if (save.elixirs > 0) { save.elixirs--; G.cd = [0, 0, 0]; dirty = true; sfx('heal'); } }
    else if (act === 'giveup') { sheet.hidden = true; G.panelOpen = false; recomputeFreeze(); G.hero.hp = 0; die(); return; }
    renderPanel();
  });
  $('#sheetclose').addEventListener('click', () => { sfx('click'); closePanel(); });
  sheet.addEventListener('pointerdown', e => { if (e.target === sheet) closePanel(); });
  document.querySelectorAll('#tabs button').forEach(b => b.addEventListener('click', () => {
    if (G.mode === 'title' || G.mode === 'dead' || G.modalOpen) return;
    openPanel(b.dataset.tab);
  }));

  /* ====================== combate ====================== */
  const frontEnemy = () => G.enemies.find(e => !e.dead && e.x < SW * 1.0);
  const aliveEnemies = () => G.enemies.filter(e => !e.dead);

  function dmgEnemy(e, amount, o) {
    if (e.dead) return;
    o = o || {}; const h = G.hero;
    e.hp -= amount; e.flash = 0.12;
    float(e.x, e.y - e.h * U * 0.95, fmt(amount), o.crit ? '#ffd34d' : '#ffffff', o.crit ? 1.45 : 1);
    if (h.steal > 0) { h.hp = Math.min(h.maxHp, h.hp + amount * h.steal); }
    if (e.hp <= 0) killEnemy(e);
  }
  function dot(e, amt, col, dt) {
    if (e.dead) return;
    e.hp -= amt; e.dotAcc += amt; e.dotT -= dt;
    if (e.dotT <= 0) { float(e.x, e.y - e.h * U * 0.8, fmt(e.dotAcc), col, 0.8); e.dotAcc = 0; e.dotT = 0.6; }
    if (e.hp <= 0) killEnemy(e);
  }
  function killEnemy(e) {
    e.dead = true; e.fade = 0.35; e.tele = 0;
    G.kills++; addCoins(e.coin); gainXp(e.xp); sfx('kill');
    burst(e.x, e.y - e.h * U * 0.5, '#ffd45e', 10, 150, 0.6, 3.5 * U);
    float(e.x + 10 * U, e.y - e.h * U * 1.1, '+' + e.coin, '#ffd45e', 0.85);
    if (e.type === 'boss' || e.type === 'ogre') { shake(10); G.hitstop = 0.12; }
  }
  function heroStrike(e, mult, isTap) {
    const h = G.hero; let d = h.atk * mult * comboMul() * rnd(0.92, 1.08), crit = Math.random() < h.crit;
    if (crit) d *= h.critMul;
    dmgEnemy(e, d, { crit });
    h.swing = isTap ? 0.2 : 0.25;
    fx({ type: 'slash', x: e.x, y: e.y - e.h * U * 0.55, a: rnd(-0.4, 0.4), max: 0.2, col: crit ? '#ffd34d' : '#dff4ff' });
    burst(e.x, e.y - e.h * U * 0.55, crit ? '#ffd34d' : '#ffffff', crit ? 8 : 4, 110, 0.35, 2.4 * U);
    sfx(crit ? 'crit' : (isTap ? 'tap' : 'hit'));
  }
  function addCombo(n) { G.combo += n; G.comboT = 1.7; }
  function tapHit(e, px, py) {
    const h = G.hero; addCombo(1);
    dmgEnemy(e, h.atk * 0.55 * h.tapMul * comboMul(), {});
    h.swing = 0.18; burst(px, py, '#9ee8ff', 5, 120, 0.3, 2.2 * U); sfx('tap');
    fx({ type: 'ring', x: px, y: py, max: 0.2, col: '#9ee8ff', r: 22 * U });
    for (let i = 0; i < 3; i++) G.cd[i] = Math.max(0, G.cd[i] - 0.25);
    if (h.poison) e.poison = { t: 4, dps: h.atk * 0.22 };
    vibrate(8);
  }
  function tryParry(e) {
    if (e.dead || e.tele <= 0) return false;
    const h = G.hero; e.tele = 0; e.stun = 1.3; e.cd = e.int;
    dmgEnemy(e, h.atk * 3 * comboMul(), { crit: true });
    addCombo(3); if (h.parryHeal) healHero(h.maxHp * h.parryHeal);
    float(HEROX + 30 * U, HEROY - 110 * U, '¡PARADA!', '#ffd45e', 1.4);
    fx({ type: 'ring', x: e.x, y: e.y - e.h * U * 0.5, max: 0.35, col: '#ffd45e', r: 60 * U });
    burst(e.x, e.y - e.h * U * 0.5, '#ffd45e', 14, 200, 0.5, 3 * U);
    h.swing = 0.25; shake(6); G.hitstop = 0.1; sfx('parry'); vibrate(25);
    return true;
  }
  function enemyHit(e, amount, heavy) {
    const h = G.hero; if (h.dead) return;
    const d = amount * (1 - h.armor) * rnd(0.9, 1.1);
    h.hp -= d; G.flashHp = 0.2; h.flash = 0.15; e.lunge = 0.25;
    float(HEROX, HEROY - 95 * U, '-' + fmt(d), '#ff6a5e', heavy ? 1.4 : 1);
    burst(HEROX, HEROY - 55 * U, '#ff4a3d', heavy ? 10 : 5, 130, 0.4, 2.6 * U);
    shake(heavy ? 9 : 3); sfx('hurt'); vibrate(heavy ? 30 : 12);
    if (h.thorns > 0 && !e.dead) dmgEnemy(e, d * h.thorns, {});
    if (h.hp <= 0) die();
  }
  function die() {
    if (G.dying) return; G.dying = true; const h = G.hero;
    h.hp = 0; h.dead = true; G.mode = 'dead'; G.combo = 0; save.runs++; sfx('die');
    if (G.zone > save.best.zone || (G.zone === save.best.zone && G.stage > save.best.stage)) save.best = { zone: G.zone, stage: G.stage };
    dirty = true; syncMapState();
    later(1.1, showDeath);
  }

  /* ----- habilidades ----- */
  function skillMax(i) { return SKILLS[i].cd * (1 - G.hero.cdr); }
  function useSkill(i) {
    if (G.freeze || G.mode === 'dead' || G.mode === 'title') return;
    if (G.cd[i] > 0) { return; }
    const h = G.hero, en = aliveEnemies().filter(e => e.x < SW * 1.0), id = SKILLS[i].id;
    if (id !== 'heal' && (G.mode !== 'fight' || !en.length)) return;
    if (id === 'heal' && h.hp >= h.maxHp) return;
    G.cd[i] = G.cdMax[i] = skillMax(i); addCombo(2);
    if (id === 'fire') {
      sfx('fire'); shake(7); fx({ type: 'fire', x: HEROX, max: 0.7 });
      en.forEach(e => {
        let d = h.atk * 2.4 * comboMul() * rnd(0.95, 1.1), crit = Math.random() < h.crit; if (crit) d *= h.critMul;
        dmgEnemy(e, d, { crit });
        e.burn = { t: 3 * h.fireBurn, dps: h.atk * 0.28 };
        burst(e.x, e.y - e.h * U * 0.5, '#ff8a3d', 10, 160, 0.5, 3.4 * U);
      });
      h.swing = 0.25;
    } else if (id === 'heal') {
      sfx('heal'); healHero(h.maxHp * 0.3);
      fx({ type: 'ring', x: HEROX, y: HEROY - 45 * U, max: 0.5, col: '#6ef28f', r: 70 * U });
    } else {
      sfx('storm'); const strikes = 6 + h.stormBonus;
      for (let k = 0; k < strikes; k++) later(k * 0.11, () => {
        const al = aliveEnemies().filter(e => e.x < SW * 1.0); if (!al.length) return;
        const e = pick(al); let d = h.atk * 1.5 * comboMul() * rnd(0.9, 1.1), crit = Math.random() < h.crit; if (crit) d *= h.critMul;
        const pts = []; let px = e.x, py = 0; pts.push([px, py]);
        const ty = e.y - e.h * U * 0.5;
        for (let s = 1; s < 6; s++) { py = ty * s / 6; pts.push([e.x + rnd(-14, 14) * U, py]); } pts.push([e.x, ty]);
        fx({ type: 'bolt', pts, max: 0.28 });
        dmgEnemy(e, d, { crit }); e.stun = Math.max(e.stun, 0.5); shake(3);
        burst(e.x, ty, '#9ed0ff', 7, 150, 0.4, 3 * U);
      });
    }
    vibrate(15);
  }
  function quickAttack() {
    if (G.freeze || G.mode !== 'fight') return;
    const t = aliveEnemies().find(e => e.tele > 0);
    if (t) { tryParry(t); return; }
    const e = frontEnemy(); if (!e) return;
    addCombo(1); heroStrike(e, 0.8, true);
    for (let i = 0; i < 3; i++) G.cd[i] = Math.max(0, G.cd[i] - 0.2);
    vibrate(6);
  }
  function sceneTap(x, y) {
    if (G.mode !== 'fight') return;
    let best = null, bd = 1e9;
    for (const e of G.enemies) {
      if (e.dead || e.x > SW) continue;
      const cx = e.x, cy = e.y - e.h * U * 0.5, d = Math.hypot(x - cx, (y - cy) * 0.8), r = Math.max(40 * U, e.h * U * 0.62);
      if (d < r && d < bd) { best = e; bd = d; }
    }
    if (!best) return;
    if (best.tele > 0) tryParry(best); else tapHit(best, x, y);
  }

  /* ====================== actualización ====================== */
  function update(dtRaw) {
    G.t += dtRaw;
    const idle = G.mode === 'title';
    if (G.freeze && !idle) return;
    let dt = dtRaw; if (G.hitstop > 0) { G.hitstop -= dtRaw; dt = dtRaw * 0.12; }
    const h = G.hero;
    // desplazamiento del fondo
    const walking = G.mode === 'choose' || G.mode === 'walk' || idle;
    G.scroll += (G.mode === 'walk' ? 230 : walking ? 38 : 0) * dt * U;
    // temporizadores
    for (let i = G.timers.length - 1; i >= 0; i--) { const tm = G.timers[i]; tm.t -= dt; if (tm.t <= 0) { G.timers.splice(i, 1); tm.fn(); } }
    if (idle) { ambient(dt); return; }
    // habilidades y combo
    for (let i = 0; i < 3; i++) if (G.cd[i] > 0) G.cd[i] = Math.max(0, G.cd[i] - dt);
    if (G.comboT > 0) { G.comboT -= dt; if (G.comboT <= 0) G.combo = 0; }
    if (h.swing > 0) h.swing = Math.max(0, h.swing - dt);
    if (h.flash > 0) h.flash -= dt;
    if (G.flashHp > 0) G.flashHp -= dt;
    if (G.shake > 0) G.shake = Math.max(0, G.shake - dt * 30);

    if (G.mode === 'walk') {
      G.walkT -= dt;
      if (G.walkT <= 0) { const t = G.pendingNode; G.pendingNode = null; resolveNode(t); }
    } else if (G.mode === 'fight') fightUpdate(dt);

    ambient(dt);
    G.coinShow += (save.coins - G.coinShow) * Math.min(1, dt * 8);
    if (Math.abs(save.coins - G.coinShow) < 1) G.coinShow = save.coins;
  }

  function ambient(dt) {
    for (const p of G.particles) { p.life -= dt; p.x += p.vx * dt; p.y += p.vy * dt; p.vy += 280 * dt; }
    G.particles = G.particles.filter(p => p.life > 0);
    for (const f of G.floats) { f.life -= dt; f.y -= 42 * dt * U; }
    G.floats = G.floats.filter(f => f.life > 0);
    for (const f of G.fx) f.t += dt;
    G.fx = G.fx.filter(f => f.t < f.max);
    if (G.fireflies.length < 18) for (let i = G.fireflies.length; i < 18; i++) G.fireflies.push({ x: Math.random(), y: rnd(0.15, 0.85), ph: Math.random() * 6, v: rnd(0.01, 0.03) });
    for (const f of G.fireflies) { f.ph += dt; f.x -= f.v * dt * (G.mode === 'walk' ? 6 : 1); f.y += Math.sin(f.ph * 1.3) * 0.02 * dt; if (f.x < -0.05) { f.x = 1.05; f.y = rnd(0.15, 0.85); } }
  }

  function layoutEnemies(dt) {
    const al = aliveEnemies(); let total = 0;
    al.forEach(e => { total += (e.w + 8) * U; });
    const start = Math.max(HEROX + 95 * U, SW * 0.46), avail = SW * 0.97 - start, sc = Math.min(1, avail / Math.max(1, total));
    let cur = start;
    al.forEach((e, i) => {
      const w = (e.w + 8) * U * sc; e.tx = cur + w / 2; cur += w;
      e.x += (e.tx - e.x) * Math.min(1, dt * 4.5);
      e.y = GY + (9 + (i % 2) * 9) * U;
    });
  }

  function fightUpdate(dt) {
    const h = G.hero;
    layoutEnemies(dt);
    if (h.regen > 0 && !h.dead) h.hp = Math.min(h.maxHp, h.hp + h.maxHp * h.regen * dt);
    // ataque automático del héroe
    h.atkT -= dt;
    const tgt = frontEnemy();
    if (tgt && h.atkT <= 0 && !h.dead) { heroStrike(tgt, 1, false); h.atkT = h.atkInt; }
    // enemigos
    for (const e of G.enemies) {
      if (e.dead) { e.fade -= dt; continue; }
      if (e.flash > 0) e.flash -= dt;
      if (e.lunge > 0) e.lunge -= dt;
      if (e.burn) { e.burn.t -= dt; dot(e, e.burn.dps * dt, '#ff8a3d', dt); if (e.burn.t <= 0) e.burn = null; }
      if (e.poison && !e.dead) { e.poison.t -= dt; dot(e, e.poison.dps * dt, '#9be35a', dt); if (e.poison.t <= 0) e.poison = null; }
      if (e.dead) continue;
      if (e.type === 'boss' && !e.summoned && e.hp < e.maxHp * 0.5) {
        e.summoned = true; float(e.x, e.y - e.h * U, '¡REFUERZOS!', '#ff7a7a', 1.2); shake(6);
        ['goblin', 'goblin'].forEach((t, i) => { const n = mkEnemy(t); n.x = SW * 1.1 + i * 60 * U; G.enemies.push(n); });
      }
      if (e.x > SW * 0.99) continue;
      if (e.stun > 0) { e.stun -= dt; continue; }
      if (e.tele > 0) { e.tele -= dt; if (e.tele <= 0) { enemyHit(e, e.atk * 2.1, true); e.cd = e.int; } continue; }
      if (h.dead) continue;
      e.cd -= dt;
      if (e.cd <= 0) {
        e.n++;
        if (e.heavy && e.n % e.heavy === 0) { e.tele = e.teleMax = h.parryWin; sfx('warn'); }
        else { enemyHit(e, e.atk, false); e.cd = e.int * rnd(0.9, 1.15); }
      }
    }
    G.enemies = G.enemies.filter(e => !(e.dead && e.fade <= 0));
    if (!G.victory && !G.dying && aliveEnemies().length === 0) {
      G.victory = true; float(SW * 0.5, GY - 70 * U, '¡VICTORIA!', '#ffd45e', 1.6);
      later(0.9, () => { if (!G.dying) endFight(); });
    }
  }

  /* ====================== dibujo ====================== */
  const layers = {};
  function layer(kind) { const k = G.zone + kind; if (!layers[k]) layers[k] = Art.makeLayer(G.zone, kind); return layers[k]; }
  function blit(img, speed) {
    const dh = GY, dw = 2 * dh, off = -((G.scroll * speed) % dw);
    for (let x = off; x < SW; x += dw) ctx.drawImage(img, x, 0, dw + 1, dh);
  }
  function drawBackground() {
    const z = Art.zoneInfo(G.zone);
    const sg = ctx.createLinearGradient(0, 0, 0, GY); sg.addColorStop(0, z.sky[0]); sg.addColorStop(1, z.sky[1]);
    ctx.fillStyle = sg; ctx.fillRect(0, 0, SW, SH);
    blit(layer('far'), 0.12); blit(layer('mid'), 0.35);
    // suelo
    const gg = ctx.createLinearGradient(0, GY, 0, SH); gg.addColorStop(0, z.ground[0]); gg.addColorStop(1, z.ground[1]);
    ctx.fillStyle = gg; ctx.fillRect(0, GY - 1, SW, SH - GY + 1);
    const tile = 74 * U, off = (G.scroll) % tile;
    for (let row = 0; row < 3; row++) {
      const yy = GY + (7 + row * 14) * U;
      for (let i = -1; i * tile < SW + tile; i++) {
        const hs = Math.abs(Math.sin((i + 3 + Math.floor(G.scroll / tile)) * 12.9898 + row * 78.233)), w = tile * (0.62 + 0.3 * hs);
        const x = i * tile - off + (row % 2 ? tile / 2 : 0);
        ctx.beginPath(); ctx.ellipse(x + tile / 2, yy, w / 2, (5 + row * 1.5) * U, 0, 0, 6.283);
        ctx.fillStyle = 'rgba(255,255,255,0.05)'; ctx.fill(); ctx.strokeStyle = 'rgba(0,0,0,0.28)'; ctx.lineWidth = 1.2; ctx.stroke();
      }
    }
    blit(layer('near'), 1.0);
    // bruma
    const mg = ctx.createLinearGradient(0, GY - 40 * U, 0, GY + 14 * U); mg.addColorStop(0, 'rgba(0,0,0,0)'); mg.addColorStop(1, z.mist);
    ctx.fillStyle = mg; ctx.fillRect(0, GY - 40 * U, SW, 54 * U);
  }
  function drawFireflies() {
    const z = Art.zoneInfo(G.zone);
    for (let i = 0; i < G.fireflies.length; i++) {
      const f = G.fireflies[i], a = 0.35 + 0.35 * Math.sin(f.ph * 2.2);
      Art.glow(ctx, f.x * SW, f.y * GY, 7 * U, z.glow[i % 3], a);
    }
  }
  function drawFx() {
    for (const f of G.fx) {
      const p = f.t / f.max, a = 1 - p;
      if (f.type === 'slash') {
        ctx.save(); ctx.globalAlpha = a; ctx.strokeStyle = f.col; ctx.lineCap = 'round';
        ctx.lineWidth = 5 * U * a + 1; ctx.beginPath(); ctx.arc(f.x - 12 * U, f.y, 30 * U, f.a - 1.1, f.a + 1.1); ctx.stroke();
        ctx.lineWidth = 2 * U; ctx.beginPath(); ctx.arc(f.x - 6 * U, f.y, 22 * U, f.a - 0.9, f.a + 0.9); ctx.stroke(); ctx.restore();
      } else if (f.type === 'ring') {
        ctx.save(); ctx.globalAlpha = a; ctx.strokeStyle = f.col; ctx.lineWidth = 4 * U * a + 1;
        ctx.beginPath(); ctx.arc(f.x, f.y, f.r * (0.3 + 0.7 * p), 0, 6.283); ctx.stroke(); ctx.restore();
      } else if (f.type === 'bolt') {
        ctx.save(); ctx.globalAlpha = Math.min(1, a * 1.6); ctx.lineJoin = 'round'; ctx.lineCap = 'round';
        ctx.beginPath(); f.pts.forEach((q, i) => i ? ctx.lineTo(q[0], q[1]) : ctx.moveTo(q[0], q[1]));
        ctx.strokeStyle = 'rgba(110,180,255,0.55)'; ctx.lineWidth = 9 * U; ctx.stroke();
        ctx.strokeStyle = '#f2fbff'; ctx.lineWidth = 2.6 * U; ctx.stroke(); ctx.restore();
      } else if (f.type === 'fire') {
        const x0 = f.x + 30 * U, span = SW - x0;
        for (let i = 0; i < 14; i++) {
          const px = x0 + p * span * 1.05 - i * 16 * U; if (px < x0 - 10 || px > SW + 20) continue;
          const py = GY + (6 + Math.sin(i * 2.3 + f.t * 20) * 8) * U, r = (20 - i * 0.9) * U * (0.6 + 0.4 * a);
          if (r <= 0) continue;
          Art.glow(ctx, px, py - r * 0.6, r * 1.5, '#ff7a1f', 0.8 * a);
          Art.glow(ctx, px, py - r * 0.6, r * 0.8, '#ffe08a', 0.9 * a);
        }
      }
    }
  }
  function drawBars() {
    for (const e of G.enemies) {
      if (e.dead || e.x > SW + 10) continue;
      const bw = Math.max(34, e.w * 0.85) * U, bh = 5 * U, x = e.x - bw / 2, y = e.y - e.h * U - 12 * U;
      ctx.fillStyle = 'rgba(0,0,0,0.65)'; ctx.fillRect(x - 1, y - 1, bw + 2, bh + 2);
      ctx.fillStyle = e.type === 'boss' ? '#c74cff' : e.type === 'ogre' ? '#e26a2c' : '#e03c35'; ctx.fillRect(x, y, bw * Math.max(0, e.hp / e.maxHp), bh);
      if (e.tele > 0) {
        const p = e.tele / e.teleMax, cx = e.x, cy = e.y - e.h * U * 0.5, R = (e.h * 0.55 + 22) * U;
        Art.glow(ctx, cx, cy, R * 1.2, '#ff3b30', 0.55);
        ctx.save(); ctx.strokeStyle = '#ffdd55'; ctx.lineWidth = 3 * U; ctx.beginPath(); ctx.arc(cx, cy, R * (0.35 + 0.65 * p), 0, 6.283); ctx.stroke();
        ctx.fillStyle = '#ff3b30'; ctx.font = '900 ' + (20 * U) + 'px system-ui, sans-serif'; ctx.textAlign = 'center'; ctx.fillText('!', cx, y - 8 * U); ctx.restore();
      }
    }
  }
  function drawFloats() {
    ctx.textAlign = 'center'; ctx.lineJoin = 'round';
    for (const f of G.floats) {
      const a = Math.min(1, f.life / (f.max * 0.5));
      ctx.globalAlpha = a; ctx.font = '900 ' + (15 * f.size * U) + 'px system-ui, sans-serif';
      ctx.lineWidth = 4 * U; ctx.strokeStyle = 'rgba(0,0,0,0.85)'; ctx.strokeText(f.text, f.x, f.y);
      ctx.fillStyle = f.col; ctx.fillText(f.text, f.x, f.y);
    }
    ctx.globalAlpha = 1;
  }
  function render() {
    ctx.setTransform(DPR, 0, 0, DPR, 0, 0);
    ctx.save();
    if (G.shake > 0) ctx.translate(rnd(-G.shake, G.shake) * 0.5, rnd(-G.shake, G.shake) * 0.5);
    drawBackground();
    const h = G.hero, walking = G.mode === 'choose' || G.mode === 'walk' || G.mode === 'title';
    const items = [{ y: HEROY, f: () => Art.drawHero(ctx, { x: HEROX, y: HEROY, u: U, t: G.t, walking, swing: h.swing / 0.25, dead: h.dead, flash: h.flash }) }];
    G.enemies.forEach(e => items.push({ y: e.y, f: () => Art.drawEnemy(ctx, e, U, G.t) }));
    items.sort((a, b) => a.y - b.y).forEach(it => it.f());
    drawFx(); drawBars();
    for (const p of G.particles) { ctx.globalAlpha = Math.max(0, p.life / p.max); ctx.fillStyle = p.col; ctx.beginPath(); ctx.arc(p.x, p.y, p.size, 0, 6.283); ctx.fill(); }
    ctx.globalAlpha = 1;
    drawFireflies(); drawFloats();
    ctx.restore();
    // viñeta
    const vg = ctx.createRadialGradient(SW / 2, SH * 0.55, SH * 0.35, SW / 2, SH * 0.55, SW * 0.85);
    vg.addColorStop(0, 'rgba(0,0,0,0)'); vg.addColorStop(1, 'rgba(0,0,0,0.5)');
    ctx.fillStyle = vg; ctx.fillRect(0, 0, SW, SH);
    if (G.flashHp > 0) { ctx.fillStyle = 'rgba(255,40,30,' + (G.flashHp * 0.9) + ')'; ctx.fillRect(0, 0, SW, SH); }
  }

  /* ====================== HUD ====================== */
  const el = { hpfill: $('#hpfill'), hptext: $('#hptext'), hpbar: $('#hpbar'), xpfill: $('#xpfill'), coinn: $('#coinn'), combo: $('#combo'), combon: $('#combon'), atksub: $('#atksub'), sk: [$('#sk0'), $('#sk1'), $('#sk2')] };
  const cache = {};
  function setText(k, node, v) { if (cache[k] !== v) { cache[k] = v; node.textContent = v; } }
  function hud() {
    const h = G.hero; if (!h) return;
    setText('hp', el.hptext, 'HP: ' + fmt(Math.max(0, h.hp)) + ' / ' + fmt(h.maxHp));
    el.hpfill.style.width = clamp(h.hp / h.maxHp * 100, 0, 100) + '%';
    el.hpbar.classList.toggle('hurt', G.flashHp > 0);
    el.xpfill.style.width = clamp(h.xp / h.need * 100, 0, 100) + '%';
    setText('coin', el.coinn, fmt(G.coinShow));
    setText('combo', el.combon, 'x' + G.combo); el.combo.classList.toggle('hot', G.combo >= 10);
    const tele = G.mode === 'fight' && G.enemies.some(e => !e.dead && e.tele > 0);
    setText('atk', el.atksub, tele ? '¡PARA EL GOLPE!' : '¡Toca para golpear!');
    for (let i = 0; i < 3; i++) {
      const b = el.sk[i], cd = G.cd[i], mx = G.cdMax[i] || 1, ready = cd <= 0;
      b.style.setProperty('--p', ready ? 1 : (1 - cd / mx).toFixed(3));
      b.classList.toggle('ready', ready && G.mode === 'fight'); b.classList.toggle('cooling', !ready);
      setText('sk' + i, b.querySelector('em'), ready ? '' : String(Math.ceil(cd)));
    }
  }

  /* ====================== bucle e inputs ====================== */
  let last = performance.now();
  function frame(now) {
    const dt = Math.min(0.05, (now - last) / 1000); last = now;
    update(dt); render(); hud();
    if (dirty && Math.floor(now / 3000) !== Math.floor((now - 17) / 3000)) persist();
    requestAnimationFrame(frame);
  }

  cv.addEventListener('pointerdown', e => {
    ac(); if (G.freeze) return;
    const r = cv.getBoundingClientRect(); sceneTap(e.clientX - r.left, e.clientY - r.top); e.preventDefault();
  });
  $('#atk').addEventListener('pointerdown', e => { ac(); quickAttack(); e.preventDefault(); });
  el.sk.forEach((b, i) => b.addEventListener('pointerdown', e => { ac(); useSkill(i); e.preventDefault(); }));
  document.addEventListener('contextmenu', e => e.preventDefault());
  document.addEventListener('visibilitychange', () => { G.hidden = document.hidden; recomputeFreeze(); if (document.hidden) persist(); });
  window.addEventListener('pagehide', persist);
  window.__pause = () => { G.hidden = true; recomputeFreeze(); persist(); };
  window.__resume = () => { G.hidden = false; recomputeFreeze(); last = performance.now(); };
  window.addEventListener('resize', resize);
  if (window.ResizeObserver) new ResizeObserver(resize).observe(cv);

  /* ====================== inicio ====================== */
  loadSave(); G.coinShow = save.coins;
  resize(); G.hero = newHero(); G.hero.hp = G.hero.maxHp;
  G.routes = []; genRoutes(); banner(); renderMap();
  showTitle();
  requestAnimationFrame(t => { last = t; frame(t); });

  // acceso para pruebas automáticas
  window.__game = { G, save, startRun, update, render, chooseNode, resolveNode, useSkill, quickAttack, sceneTap, openCards, closeModal, advanceStage, startFight, mkEnemy, newHero, applyEffect, CARDS, RELICS, recomputeFreeze, setSize: (w, h) => { SW = w; SH = h; U = SH / 320; GY = SH * 0.78; HEROX = SW * 0.2; HEROY = GY + 15 * U; } };
})();
