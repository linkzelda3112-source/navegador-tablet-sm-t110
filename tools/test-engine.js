// Simula partidas IA vs IA con el motor real. Uso: node tools/test-engine.js
const Cards = require('../app/src/main/assets/cards.js');
const E = require('../app/src/main/assets/engine.js');

// Código QR: ida y vuelta y rechazo de códigos falsos
let bad = 0;
Cards.PRINTABLE.forEach(c => { if (Cards.parseCode(Cards.codeFor(c.id)) !== c.id) bad++; });
if (Cards.parseCode('CA1-C01-0000') !== null && Cards.codeFor('C01') !== 'CA1-C01-0000') bad++;
if (Cards.parseCode('hola') !== null || Cards.parseCode('CA1-C99-AAAA') !== null) bad++;
console.log('QR codes:', Cards.PRINTABLE.length, 'cartas, errores:', bad);

function fullOwned() { const o = {}; Cards.PRINTABLE.forEach(c => o[c.id] = c.kind === 'c' ? 2 : 2); return o; }
function starter(type) {
  const i = Cards.TYPES.indexOf(type) * 5;
  const id = n => 'C' + String(i + n).padStart(2, '0');
  const d = [id(1), id(1), id(2), id(3), id(3), id(4), 'T01', 'T01', 'T02', 'T03'];
  while (d.length < 20) d.push('E0' + (Cards.TYPES.indexOf(type) + 1));
  return d;
}
const decks = Cards.TYPES.map(starter);
decks.forEach((d, i) => { const r = E.deckCheck(d); if (!r.ok) { console.log('mazo inicial inválido', i, r.msg); bad++; } });
const ownedDeck = E.autoDeck(fullOwned());
console.log('autoDeck:', ownedDeck.join(' '), E.deckCheck(ownedDeck));

function play(seed, d0, d1) {
  const rng = E.mulberry32(seed);
  const s = E.newGame(d0, d1, rng);
  E.aiSetup(s, 0); E.aiSetup(s, 1);
  let guard = 0;
  while (s.phase === 'play' && guard++ < 4000) {
    const p = s.pending.length ? s.pending[0] : s.cur;
    const before = JSON.stringify([s.cur, s.turnNo, s.players.map(x => [x.hand.length, x.deck.length, x.kos, x.active && x.active.dmg, x.active && x.active.en.length])]);
    E.aiStep(s, p);
  }
  return { s, ok: s.phase === 'over', turns: s.turnNo };
}

let games = 0, stuck = 0, turns = 0, reasons = {}, wins = [0, 0], byType = {}, firstWin = 0;
for (let seed = 1; seed <= 600; seed++) {
  const a = seed % 5, b = Math.floor(seed / 5) % 5;
  const r = play(seed, decks[a], decks[b]);
  games++;
  if (!r.ok) { stuck++; continue; }
  turns += r.turns; reasons[r.s.reason] = (reasons[r.s.reason] || 0) + 1; wins[r.s.winner]++;
  if (r.s.winner === r.s.first) firstWin++;
  const wt = Cards.TYPES[a === b ? a : (r.s.winner === 0 ? a : b)];
  byType[wt] = (byType[wt] || 0) + 1;
}
console.log({ games, stuck, avgTurns: +(turns / (games - stuck)).toFixed(1), reasons, wins, firstPlayerWins: firstWin });
console.log('victorias por tipo:', byType);

// Mazo automático (colección completa) contra mazos iniciales
let w = 0, n = 0;
for (let seed = 1000; seed < 1200; seed++) {
  const r = play(seed, ownedDeck, decks[seed % 5]);
  if (r.ok) { n++; if (r.s.winner === 0) w++; }
}
console.log('autoDeck vs iniciales:', w + '/' + n);
if (stuck || bad) { console.log('FALLO'); process.exit(1); }
console.log('OK');
