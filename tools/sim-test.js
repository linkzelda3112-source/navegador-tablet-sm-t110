// Prueba del motor de evolución sin pantalla: node tools/sim-test.js [ticks] [semilla]
var Evo = require('../app/src/main/assets/evo.js');
var TICKS = +process.argv[2] || 90000, SEED = +process.argv[3] || 777;
var w = Evo.newWorld(SEED), t0 = Date.now(), fails = [];
function bad(v) { return typeof v !== 'number' || !isFinite(v); }
var last = { eaten: 0, tick: 0 }, rows = [], evCount = {};
for (var i = 1; i <= TICKS; i++) {
  Evo.tick(w);
  while (w.events.length) { var e = w.events.shift(); evCount[e.k] = (evCount[e.k] || 0) + 1; }
  if (i % 5000 === 0) {
    var s = Evo.summary(w), secs = (w.tick - last.tick) / 30;
    rows.push([i, w.adv ? w.adv.id : '-', s.n, w.maxGen, s.r.toFixed(1), s.spd.toFixed(0), s.vis.toFixed(0), s.eyes.toFixed(2), s.spk.toFixed(2), s.orb.toFixed(2),
      ((w.eaten - last.eaten) / secs / Math.max(1, s.n)).toFixed(3), Object.keys(w.rec).length, w.foods.length]);
    last = { eaten: w.eaten, tick: w.tick };
    w.cs.forEach(function (c) { if (bad(c.x) || bad(c.y) || bad(c.e) || bad(c.h)) fails.push('NaN en ' + c.id); c.g.w.forEach(function (v) { if (bad(v)) fails.push('peso NaN'); }); });
  }
}
console.log('tick | aventura | pob | genMax | r | vel | vis | ojos | púas | órb | comida/criatura/s | registros | comidas');
rows.forEach(function (r) { console.log(r.join(' | ')); });
console.log('tiempo real:', ((Date.now() - t0) / 1000).toFixed(1), 's · eventos:', JSON.stringify(evCount));
// guardado y carga
var txt = Evo.toJSON(w), w2 = Evo.fromJSON(txt);
console.log('JSON:', (txt.length / 1024).toFixed(0), 'KB · criaturas', w.cs.length, '→', w2.cs.length, '· registros', Object.keys(w.rec).length, '→', Object.keys(w2.rec).length);
for (var k = 0; k < 3000; k++) Evo.tick(w2);
console.log('tras recargar y 3000 ticks más: pob', w2.cs.length, 'genMax', w2.maxGen);
console.log('hof:', w.hof.length, w.hof.slice(0, 3).map(function (h) { return h.name + ' (' + h.title + ', gen ' + h.gen + ')'; }).join('; '));
console.log(fails.length ? 'FALLOS: ' + fails.slice(0, 5).join(', ') : 'sin NaN ni fallos');
