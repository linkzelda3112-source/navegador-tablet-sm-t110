/* Motor de reglas de Cartas Arcanas (sin interfaz, probado con partidas simuladas).
   Reglas: mazo de 20, mano inicial de 5, 1 criatura activa + hasta 3 en banca.
   Cada turno: robar 1, unir 1 energía, 1 entrenador, evolucionar, retirar 1 vez y atacar (termina el turno).
   Gana quien consiga 3 puntos de KO (las legendarias valen 2), o si el rival se queda sin criaturas o sin cartas. */
(function (root) {
  'use strict';
  const Cards = root.Cards || require('./cards.js');
  const MAX_BENCH = 3, WIN_KOS = 3, DECK_SIZE = 20, HAND0 = 5;
  const C = function (id) { return Cards.byId[id]; };

  function mulberry32(a) {
    return function () {
      a |= 0; a = a + 0x6D2B79F5 | 0;
      let t = Math.imul(a ^ a >>> 15, 1 | a);
      t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
      return ((t ^ t >>> 14) >>> 0) / 4294967296;
    };
  }
  function shuffle(arr, rng) {
    const a = arr.slice();
    for (let i = a.length - 1; i > 0; i--) {
      const j = Math.floor(rng() * (i + 1));
      const t = a[i]; a[i] = a[j]; a[j] = t;
    }
    return a;
  }

  // ---------- Energías ----------
  function canPay(en, cost) {
    const have = {};
    en.forEach(function (t) { have[t] = (have[t] || 0) + 1; });
    let spare = en.length, generic = 0;
    for (let i = 0; i < cost.length; i++) {
      if (cost[i] === 'x') { generic++; continue; }
      if (!have[cost[i]]) return false;
      have[cost[i]]--; spare--;
    }
    return spare >= generic;
  }

  // ---------- Mazo ----------
  function deckCheck(ids) {
    if (ids.length !== DECK_SIZE) return { ok: false, msg: 'El mazo debe tener exactamente ' + DECK_SIZE + ' cartas (tiene ' + ids.length + ').' };
    let basics = 0, energy = 0;
    const count = {};
    ids.forEach(function (id) {
      const c = C(id); if (!c) return;
      count[id] = (count[id] || 0) + 1;
      if (Cards.isBasic(c)) basics++;
      if (c.kind === 'e') energy++;
    });
    if (basics < 3) return { ok: false, msg: 'Necesitas al menos 3 criaturas básicas.' };
    if (energy < 4) return { ok: false, msg: 'Necesitas al menos 4 energías.' };
    for (const id in count) {
      if (C(id).kind !== 'e' && count[id] > 4) return { ok: false, msg: 'Máximo 4 copias de ' + C(id).name + '.' };
    }
    return { ok: true };
  }

  // ---------- Estado ----------
  function mkPlayer(deck, rng) {
    return { deck: shuffle(deck, rng), hand: [], active: null, bench: [], discard: [], kos: 0, ready: false };
  }
  function mkCreature(id, turnNo) { return { id: id, dmg: 0, en: [], since: turnNo }; }

  function drawOpening(p, rng) {
    const all = p.deck.concat(p.hand);
    for (let tries = 0; tries < 12; tries++) {
      const d = shuffle(all, rng);
      const h = d.splice(0, HAND0);
      p.deck = d; p.hand = h;
      if (h.some(function (id) { return Cards.isBasic(C(id)); })) return;
    }
    // Último recurso: forzar una básica a la mano.
    const k = p.deck.findIndex(function (id) { return Cards.isBasic(C(id)); });
    if (k >= 0) p.hand.push(p.deck.splice(k, 1)[0]);
  }

  function newGame(deck0, deck1, rng) {
    rng = rng || Math.random;
    const s = {
      rng: rng, phase: 'setup', turnNo: 0, cur: 0, first: 0, winner: null, reason: '',
      players: [mkPlayer(deck0, rng), mkPlayer(deck1, rng)],
      flags: { energy: false, retreat: false, trainer: false, boost: 0 },
      pending: [], endAfter: false, log: [], events: []
    };
    drawOpening(s.players[0], rng);
    drawOpening(s.players[1], rng);
    return s;
  }

  function say(s, msg) { s.log.push(msg); if (s.log.length > 60) s.log.shift(); }
  function hpOf(c) { return C(c.id).hp - c.dmg; }
  function slot(s, p, t) { const me = s.players[p]; return t === -1 ? me.active : me.bench[t]; }
  function fail(msg) { return { ok: false, msg: msg }; }
  const OK = { ok: true };

  // ---------- Preparación ----------
  function setupPlace(s, p, hi, where) {
    const me = s.players[p], id = me.hand[hi];
    if (s.phase !== 'setup' || me.ready) return fail('Ya no se puede.');
    if (!id || !Cards.isBasic(C(id))) return fail('Solo criaturas básicas.');
    if (where === 'active') {
      if (me.active) return fail('Ya tienes criatura activa.');
      me.active = mkCreature(id, 0);
    } else {
      if (!me.active) return fail('Primero elige tu criatura activa.');
      if (me.bench.length >= MAX_BENCH) return fail('La banca está llena.');
      me.bench.push(mkCreature(id, 0));
    }
    me.hand.splice(hi, 1);
    return OK;
  }
  function setupDone(s, p) {
    const me = s.players[p];
    if (!me.active) return fail('Elige una criatura activa.');
    me.ready = true;
    if (s.players[0].ready && s.players[1].ready) {
      s.first = s.rng() < 0.5 ? 0 : 1;
      s.cur = s.first; s.phase = 'play'; s.turnNo = 1;
      startTurn(s);
    }
    return OK;
  }

  // ---------- Turnos ----------
  function startTurn(s) {
    const me = s.players[s.cur];
    s.flags = { energy: false, retreat: false, trainer: false, boost: 0 };
    if (me.deck.length === 0) {
      s.winner = 1 - s.cur; s.phase = 'over'; s.reason = 'deck';
      say(s, 'Sin cartas para robar.');
      return;
    }
    me.hand.push(me.deck.shift());
  }
  function endTurn(s) {
    if (s.phase !== 'play' || s.winner !== null) return;
    s.endAfter = false;
    s.cur = 1 - s.cur; s.turnNo++;
    startTurn(s);
  }

  function myTurn(s, p) {
    if (s.phase !== 'play') return fail('La partida no está en curso.');
    if (s.cur !== p || s.pending.length) return fail('No es tu turno.');
    return OK;
  }

  function attachEnergy(s, p, hi, t) {
    const chk = myTurn(s, p); if (!chk.ok) return chk;
    const me = s.players[p], id = me.hand[hi];
    if (!id || C(id).kind !== 'e') return fail('No es una energía.');
    if (s.flags.energy) return fail('Ya uniste una energía este turno.');
    const target = slot(s, p, t); if (!target) return fail('Elige una criatura.');
    target.en.push(C(id).type);
    me.hand.splice(hi, 1); s.flags.energy = true;
    say(s, 'Une ' + C(id).name + ' a ' + C(target.id).name + '.');
    return OK;
  }
  function playBasic(s, p, hi) {
    const chk = myTurn(s, p); if (!chk.ok) return chk;
    const me = s.players[p], id = me.hand[hi];
    if (!id || !Cards.isBasic(C(id))) return fail('No es una criatura básica.');
    if (me.bench.length >= MAX_BENCH) return fail('La banca está llena.');
    me.bench.push(mkCreature(id, s.turnNo));
    me.hand.splice(hi, 1);
    say(s, 'Pone a ' + C(id).name + ' en la banca.');
    return OK;
  }
  function canEvolve(s, p, hi, t) {
    const me = s.players[p], id = me.hand[hi];
    const card = id && C(id);
    if (!card || card.kind !== 'c' || card.stage !== 1) return false;
    const target = slot(s, p, t);
    return !!target && target.id === card.from && target.since < s.turnNo;
  }
  function evolve(s, p, hi, t) {
    const chk = myTurn(s, p); if (!chk.ok) return chk;
    if (!canEvolve(s, p, hi, t)) return fail('No puede evolucionar ahí (debe llevar un turno en juego).');
    const me = s.players[p], id = me.hand[hi], target = slot(s, p, t);
    const old = C(target.id).name;
    target.id = id; target.since = s.turnNo;
    me.hand.splice(hi, 1);
    say(s, old + ' evoluciona a ' + C(id).name + '.');
    return OK;
  }
  function trainerNeeds(card) {
    return card.fx === 'potion' ? 'any' : card.fx === 'switch' ? 'bench' : null;
  }
  function playTrainer(s, p, hi, t) {
    const chk = myTurn(s, p); if (!chk.ok) return chk;
    const me = s.players[p], id = me.hand[hi], card = id && C(id);
    if (!card || card.kind !== 't') return fail('No es un entrenador.');
    if (s.flags.trainer) return fail('Solo un entrenador por turno.');
    if (card.fx === 'potion') {
      const target = slot(s, p, t);
      if (!target) return fail('Elige una criatura.');
      if (target.dmg <= 0) return fail('Esa criatura no tiene daño.');
      target.dmg = Math.max(0, target.dmg - 30);
    } else if (card.fx === 'draw2') {
      if (!me.deck.length) return fail('No quedan cartas en el mazo.');
      for (let i = 0; i < 2 && me.deck.length; i++) me.hand.push(me.deck.shift());
    } else if (card.fx === 'switch') {
      if (t == null || t < 0 || !me.bench[t]) return fail('Elige una criatura de la banca.');
      const tmp = me.active; me.active = me.bench[t]; me.bench[t] = tmp;
    } else if (card.fx === 'boost') {
      s.flags.boost += 20;
    } else if (card.fx === 'search') {
      const idx = [];
      me.deck.forEach(function (d, i) { if (Cards.isBasic(C(d))) idx.push(i); });
      if (!idx.length) return fail('No quedan criaturas básicas en el mazo.');
      const pick = idx[Math.floor(s.rng() * idx.length)];
      me.hand.push(me.deck.splice(pick, 1)[0]);
      me.deck = shuffle(me.deck, s.rng);
    }
    // La carta jugada sale de la mano (el índice puede haber cambiado si se robó).
    const pos = me.hand.indexOf(id);
    me.hand.splice(pos, 1);
    me.discard.push(id);
    s.flags.trainer = true;
    say(s, 'Juega ' + card.name + '.');
    return OK;
  }
  function retreat(s, p, bi) {
    const chk = myTurn(s, p); if (!chk.ok) return chk;
    const me = s.players[p];
    if (s.flags.retreat) return fail('Ya te retiraste este turno.');
    if (!me.bench[bi]) return fail('Elige una criatura de la banca.');
    const cost = C(me.active.id).retreat;
    if (me.active.en.length < cost) return fail('Faltan energías para retirarse (cuesta ' + cost + ').');
    me.active.en.splice(0, cost);
    const tmp = me.active; me.active = me.bench[bi]; me.bench[bi] = tmp;
    s.flags.retreat = true;
    say(s, 'Retira a ' + C(me.bench[bi].id).name + ' y adelanta a ' + C(me.active.id).name + '.');
    return OK;
  }

  // ---------- Combate ----------
  function parseFx(fx) {
    if (!fx) return null;
    const a = fx.split(':'); return { k: a[0], n: parseInt(a[1], 10) };
  }
  function calcDmg(s, p, ai) {
    const me = s.players[p], op = s.players[1 - p];
    const a = C(me.active.id).attacks[ai];
    let d = a.dmg;
    if (d > 0 && s.cur === p) d += s.flags.boost;
    const type = C(me.active.id).type;
    const weak = !!op.active && Cards.WEAK[C(op.active.id).type] === type;
    if (d > 0 && weak) d *= 2;
    return { dmg: d, weak: weak && d > 0 };
  }
  function canAttack(s, p, ai) {
    if (s.phase !== 'play' || s.cur !== p || s.pending.length) return fail('No es tu turno.');
    if (s.turnNo === 1) return fail('El primer turno de la partida no se puede atacar.');
    const me = s.players[p];
    if (!me.active || !s.players[1 - p].active) return fail('No hay a quién atacar.');
    const a = C(me.active.id).attacks[ai];
    if (!a) return fail('Ataque inexistente.');
    if (!canPay(me.active.en, a.cost)) return fail('Faltan energías.');
    return OK;
  }

  function sweep(s, attacker) {
    // Retira criaturas sin PS, reparte puntos de KO y decide quién gana.
    const order = [attacker, 1 - attacker];
    order.forEach(function (owner) {
      const me = s.players[owner], other = s.players[1 - owner];
      if (me.active && hpOf(me.active) <= 0) {
        const card = C(me.active.id);
        other.kos += card.prize; me.discard.push(me.active.id);
        s.events.push({ t: 'ko', p: owner, slot: -1, name: card.name });
        say(s, card.name + ' queda fuera de combate.');
        me.active = null;
      }
      for (let i = me.bench.length - 1; i >= 0; i--) {
        if (hpOf(me.bench[i]) <= 0) {
          const card = C(me.bench[i].id);
          other.kos += card.prize; me.discard.push(me.bench[i].id);
          s.events.push({ t: 'ko', p: owner, slot: i, name: card.name });
          say(s, card.name + ' (banca) queda fuera de combate.');
          me.bench.splice(i, 1);
        }
      }
    });
    for (let k = 0; k < order.length; k++) {
      const w = order[k], l = 1 - w;
      if (s.players[w].kos >= WIN_KOS) { s.winner = w; s.reason = 'kos'; break; }
      if (!s.players[l].active && !s.players[l].bench.length) { s.winner = w; s.reason = 'nocreatures'; break; }
    }
    if (s.winner !== null) { s.phase = 'over'; s.pending = []; return; }
    s.pending = [];
    order.forEach(function (o) { if (!s.players[o].active && s.players[o].bench.length) s.pending.push(o); });
  }

  function attack(s, p, ai) {
    const chk = canAttack(s, p, ai); if (!chk.ok) return chk;
    const me = s.players[p], op = s.players[1 - p];
    const card = C(me.active.id), a = card.attacks[ai];
    const r = calcDmg(s, p, ai);
    s.events = [];
    say(s, card.name + ' usa ' + a.name + '.');
    if (r.dmg > 0) {
      op.active.dmg += r.dmg;
      s.events.push({ t: 'hit', p: 1 - p, slot: -1, n: r.dmg, weak: r.weak });
      if (r.weak) say(s, '¡Es muy eficaz! ' + r.dmg + ' de daño.');
      else say(s, r.dmg + ' de daño.');
    }
    const fx = parseFx(a.fx);
    if (fx) {
      if (fx.k === 'heal') { me.active.dmg = Math.max(0, me.active.dmg - fx.n); s.events.push({ t: 'heal', p: p, slot: -1, n: fx.n }); }
      else if (fx.k === 'recoil') { me.active.dmg += fx.n; s.events.push({ t: 'hit', p: p, slot: -1, n: fx.n, weak: false }); }
      else if (fx.k === 'spread') {
        op.bench.forEach(function (b, i) { b.dmg += fx.n; s.events.push({ t: 'hit', p: 1 - p, slot: i, n: fx.n, weak: false }); });
      } else if (fx.k === 'draw') {
        for (let i = 0; i < fx.n && me.deck.length; i++) me.hand.push(me.deck.shift());
      }
    }
    s.endAfter = true;
    sweep(s, p);
    if (s.phase === 'play' && s.pending.length === 0) endTurn(s);
    return OK;
  }

  function promote(s, p, bi) {
    if (s.pending[0] !== p) return fail('No toca elegir.');
    const me = s.players[p];
    if (!me.bench[bi]) return fail('Elige una criatura de la banca.');
    me.active = me.bench.splice(bi, 1)[0];
    s.pending.shift();
    say(s, C(me.active.id).name + ' pasa al frente.');
    if (!s.pending.length && s.endAfter && s.phase === 'play') endTurn(s);
    return OK;
  }

  // ---------- IA ----------
  function weakTo(card) { return Cards.WEAK[card.type]; }
  function attackScore(s, p, ai) {
    const me = s.players[p], op = s.players[1 - p];
    const a = C(me.active.id).attacks[ai];
    const r = calcDmg(s, p, ai);
    const fx = parseFx(a.fx);
    let sc = r.dmg;
    if (op.active && r.dmg >= hpOf(op.active)) sc += 200 + (C(op.active.id).prize - 1) * 60;
    if (fx) {
      if (fx.k === 'recoil') {
        sc -= fx.n * 0.6;
        if (hpOf(me.active) <= fx.n && !(op.active && r.dmg >= hpOf(op.active))) sc -= 500;
      }
      if (fx.k === 'spread') sc += fx.n * op.bench.length * 0.8;
      if (fx.k === 'heal') sc += Math.min(fx.n, me.active.dmg) * 0.6;
      if (fx.k === 'draw') sc += 6;
    }
    return sc;
  }
  function bestAttack(s, p) {
    const me = s.players[p]; if (!me.active) return null;
    let best = null;
    C(me.active.id).attacks.forEach(function (a, i) {
      if (!canAttack(s, p, i).ok) return;
      const sc = attackScore(s, p, i);
      if (!best || sc > best.sc) best = { i: i, sc: sc };
    });
    return best;
  }
  function energyValue(c, type) {
    // ¿Cuánto mejora esta criatura si recibe una energía de este tipo?
    const card = C(c.id), after = c.en.concat([type]);
    let v = 0;
    card.attacks.forEach(function (a) {
      if (!canPay(c.en, a.cost) && canPay(after, a.cost)) v = Math.max(v, 50 + a.dmg);
    });
    if (type === card.type) v += 10; else v += 2;
    // Evita sobrecargar una criatura que ya puede usar su mejor ataque.
    const maxCost = Math.max.apply(null, card.attacks.map(function (a) { return a.cost.length; }));
    if (c.en.length >= maxCost) v -= 30;
    return v;
  }

  function aiSetup(s, p) {
    const me = s.players[p];
    const basics = [];
    me.hand.forEach(function (id, i) { if (Cards.isBasic(C(id))) basics.push({ id: id, i: i, hp: C(id).hp }); });
    basics.sort(function (a, b) { return b.hp - a.hp; });
    // La criatura activa: la más resistente pero no una legendaria si hay otra (da 2 puntos).
    let act = basics.find(function (b) { return C(b.id).prize === 1; }) || basics[0];
    setupPlace(s, p, act.i, 'active');
    for (let k = 0; k < MAX_BENCH; k++) {
      const j = me.hand.findIndex(function (id) { return Cards.isBasic(C(id)); });
      if (j < 0) break;
      setupPlace(s, p, j, 'bench');
    }
    setupDone(s, p);
  }

  /* Hace UNA acción de la IA y devuelve { done, msg }. done = true cuando ya terminó su turno
     (o no le toca). La interfaz la llama en bucle con una pausa para que se vea cada jugada. */
  function aiStep(s, p) {
    if (s.phase !== 'play') return { done: true };
    if (s.pending.length) {
      if (s.pending[0] !== p) return { done: true };
      const me = s.players[p];
      let bi = 0, bv = -1;
      me.bench.forEach(function (b, i) {
        const v = hpOf(b) + b.en.length * 15;
        if (v > bv) { bv = v; bi = i; }
      });
      promote(s, p, bi);
      return { done: false, msg: 'El rival elige a su nueva criatura activa.' };
    }
    if (s.cur !== p) return { done: true };
    const me = s.players[p], op = s.players[1 - p];
    const f = s.flags;

    // 1) Criaturas básicas a la banca
    if (me.bench.length < MAX_BENCH) {
      const hi = me.hand.findIndex(function (id) { return Cards.isBasic(C(id)); });
      if (hi >= 0) { const nm = C(me.hand[hi]).name; if (playBasic(s, p, hi).ok) return { done: false, msg: 'El rival pone a ' + nm + ' en la banca.' }; }
    }
    // 2) Evoluciones
    for (let hi = 0; hi < me.hand.length; hi++) {
      for (let t = -1; t < me.bench.length; t++) {
        if (canEvolve(s, p, hi, t)) {
          const nm = C(me.hand[hi]).name;
          if (evolve(s, p, hi, t).ok) return { done: false, msg: 'El rival evoluciona a ' + nm + '.' };
        }
      }
    }
    // 3) Energía
    if (!f.energy) {
      let bestV = -1e9, pick = null;
      me.hand.forEach(function (id, hi) {
        if (C(id).kind !== 'e') return;
        for (let t = -1; t < me.bench.length; t++) {
          const c = slot(s, p, t); if (!c) continue;
          const v = energyValue(c, C(id).type) + (t === -1 ? 3 : 0);
          if (v > bestV) { bestV = v; pick = { hi: hi, t: t }; }
        }
      });
      if (pick && attachEnergy(s, p, pick.hi, pick.t).ok) return { done: false, msg: 'El rival une una energía.' };
    }
    // 4) Entrenadores
    if (!f.trainer) {
      for (let hi = 0; hi < me.hand.length; hi++) {
        const card = C(me.hand[hi]);
        if (card.kind !== 't') continue;
        let t = null, go = false;
        if (card.fx === 'potion') {
          let worst = -2, wd = 0;
          for (let k = -1; k < me.bench.length; k++) {
            const c = slot(s, p, k);
            if (c && c.dmg >= 30 && c.dmg > wd) { wd = c.dmg; worst = k; }
          }
          if (worst !== -2) { go = true; t = worst; }
        } else if (card.fx === 'draw2') go = me.hand.length <= 5 && me.deck.length > 4;
        else if (card.fx === 'search') go = me.bench.length < MAX_BENCH && me.hand.length <= 6 && me.deck.length > 4;
        else if (card.fx === 'boost') {
          const b = bestAttack(s, p);
          if (b && op.active) {
            const base = calcDmg(s, p, b.i).dmg, hp = hpOf(op.active);
            go = base < hp && base + 20 * (calcDmg(s, p, b.i).weak ? 2 : 1) >= hp;
          }
        } else if (card.fx === 'switch') {
          if (me.bench.length && !bestAttack(s, p) && s.turnNo > 1) {
            let bi = -1;
            me.bench.forEach(function (b, i) {
              if (C(b.id).attacks.some(function (a) { return canPay(b.en, a.cost); })) bi = i;
            });
            if (bi >= 0) { go = true; t = bi; }
          }
        }
        if (go && playTrainer(s, p, hi, t).ok) return { done: false, msg: 'El rival juega ' + card.name + '.' };
      }
    }
    // 5) Retirada si la activa no puede atacar y alguien de la banca sí
    if (!f.retreat && me.bench.length && s.turnNo > 1 && !bestAttack(s, p)) {
      const cost = C(me.active.id).retreat;
      if (me.active.en.length >= cost) {
        let bi = -1;
        me.bench.forEach(function (b, i) {
          if (C(b.id).attacks.some(function (a) { return canPay(b.en, a.cost); })) bi = i;
        });
        if (bi >= 0 && retreat(s, p, bi).ok) return { done: false, msg: 'El rival se retira.' };
      }
    }
    // 6) Atacar
    const b = bestAttack(s, p);
    if (b) {
      const nm = C(me.active.id).attacks[b.i].name;
      attack(s, p, b.i);
      return { done: s.phase !== 'play' || s.cur !== p, msg: 'El rival usa ' + nm + '.', attacked: true };
    }
    // 7) Nada más que hacer
    endTurn(s);
    return { done: true, msg: 'El rival termina su turno.' };
  }

  // ---------- Mazo automático ----------
  function autoDeck(owned) {
    // owned: { id: copias } de criaturas y entrenadores. Las energías son ilimitadas.
    const score = {};
    Cards.TYPES.forEach(function (t) { score[t] = 0; });
    Cards.CARDS.forEach(function (c) {
      if (c.kind === 'c' && owned[c.id]) score[c.type] += owned[c.id] * (c.hp + (c.stage ? 30 : 0));
    });
    const ranked = Cards.TYPES.slice().sort(function (a, b) { return score[b] - score[a]; });
    const main = ranked[0], sec = score[ranked[1]] > 0 ? ranked[1] : null;
    const types = sec ? [main, sec] : [main];
    const deck = [];
    const take = function (id, n) { for (let i = 0; i < n && deck.length < DECK_SIZE; i++) deck.push(id); };
    let creatures = 0;
    types.forEach(function (t) {
      Cards.CARDS.filter(function (c) { return c.kind === 'c' && c.type === t && owned[c.id]; }).forEach(function (c) {
        if (creatures >= 8) return;
        if (c.stage === 1 && !(owned[c.from])) return;
        const n = Math.min(owned[c.id], c.stage === 1 ? 2 : (c.prize > 1 ? 1 : 2), 8 - creatures);
        take(c.id, n); creatures += n;
      });
    });
    ['T01', 'T02', 'T04', 'T05', 'T03'].forEach(function (id) {
      if (owned[id] && deck.length < 11) take(id, Math.min(owned[id], id === 'T01' ? 2 : 1));
    });
    const left = DECK_SIZE - deck.length;
    const nMain = sec ? Math.ceil(left * 0.6) : left;
    const eMain = 'E0' + (Cards.TYPES.indexOf(main) + 1);
    for (let i = 0; i < left; i++) {
      if (i < nMain) deck.push(eMain);
      else deck.push('E0' + (Cards.TYPES.indexOf(sec) + 1));
    }
    return deck;
  }

  const API = {
    MAX_BENCH: MAX_BENCH, WIN_KOS: WIN_KOS, DECK_SIZE: DECK_SIZE,
    mulberry32: mulberry32, shuffle: shuffle, canPay: canPay, deckCheck: deckCheck, autoDeck: autoDeck,
    newGame: newGame, setupPlace: setupPlace, setupDone: setupDone, aiSetup: aiSetup,
    attachEnergy: attachEnergy, playBasic: playBasic, evolve: evolve, canEvolve: canEvolve,
    playTrainer: playTrainer, trainerNeeds: trainerNeeds, retreat: retreat,
    canAttack: canAttack, attack: attack, calcDmg: calcDmg, promote: promote, endTurn: endTurn,
    aiStep: aiStep, hpOf: hpOf, say: say
  };
  root.Engine = API;
  if (typeof module !== 'undefined' && module.exports) module.exports = API;
})(typeof window !== 'undefined' ? window : globalThis);
