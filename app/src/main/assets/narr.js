/* Maese Rubí: el presentador original del circo. Convierte los eventos del motor en frases. */
(function (root) {
  'use strict';
  var Evo = root.Evo || (typeof require !== 'undefined' ? require('./evo.js') : null);

  var START = {
    carrera: [
      '¡Damas y caballeros esféricos! Hoy, la Gran Carrera de Globos. Una meta dorada aparecerá en la pista y quien la toque come como un rey. Cuando alguien llegue, se muda a otro lado. Es el reglamento, y lo acabo de inventar.',
      '¡Se abre el telón de la Gran Carrera! Hay poca comida en la pista y mucha gloria en la meta. Corran, rueden, hagan lo que hagan las esferas.'
    ],
    laberinto: [
      'Pasen al Laberinto de Espejos. Las paredes son de cristal y no tienen ninguna intención de ayudar. Chocar no está prohibido, pero sí es poco elegante.',
      'He instalado paredes. Nadie me lo pidió. Veamos quién aprende a darles la vuelta.'
    ],
    confeti: [
      '¡Tormenta de Confeti! Llueve comida en racimos y sopla un viento caprichoso. Las esferas pesadas, agárrense bien; las ligeras, despídanse de sus planes.',
      'Que baje el confeti y que sople el viento. Hoy se come lo que caiga y se ve poco, porque el confeti estorba.'
    ],
    sombras: [
      'Función de las Sombras. Cuatro sombras recorren la pista buscando a quién abrazar, y su abrazo duele. Les recomiendo púas, velocidad o buena educación.',
      'Atención, respetable público: las sombras han sido liberadas. No son malas, solo muy insistentes.'
    ],
    banquete: [
      '¡El Banquete Imposible! Hay comida para todos, pero los caramelos verdes están rellenos de arrepentimiento. Elijan con sabiduría y con los ojos bien abiertos.',
      'Mesa servida. Lo dorado es delicioso y lo verde es una trampa. Ojo con lo que se llevan a la boca, o a donde sea que tengan la boca.'
    ],
    apagon: [
      '¡El Gran Apagón! He apagado las luces para ahorrar. Solo queda la lámpara, que pasea por la pista. Quien la siga, verá; quien no, adivinará.',
      'Se hizo la oscuridad por decreto. Síganme la luz, que yo la manejo desde aquí.'
    ]
  };
  var MID = {
    carrera: ['Vamos por la mitad y ya hay corredoras que no se detienen ni a pensar.', 'La meta cambia de sitio y nadie protesta. Qué disciplina.'],
    laberinto: ['Mitad de función: unas ya entienden las paredes y otras las siguen saludando de frente.'],
    confeti: ['El viento sigue con sus caprichos. A esto yo lo llamo poesía en movimiento.'],
    sombras: ['Las sombras no se cansan. Es su único defecto y también su mayor virtud.'],
    banquete: ['Ya se nota quién distingue lo dorado de lo verde. Los demás son muy valientes.'],
    apagon: ['La lámpara sigue su paseo y buena parte del público sigue sin enterarse.']
  };
  var STAT = {
    carrera: function (s) { return s.goal === 1 ? 'tocó la meta una vez' : 'tocó la meta ' + s.goal + ' veces'; },
    laberinto: function (s) { return 'comió ' + s.food + (s.food === 1 ? ' vez' : ' veces') + ' sin perderse entre los espejos'; },
    confeti: function (s) { return 'recogió ' + s.food + ' bocados bajo la tormenta'; },
    sombras: function (s) { return 'esquivó sombras con elegancia y comió ' + s.food + (s.food === 1 ? ' vez' : ' veces'); },
    banquete: function (s) { return 'se tragó ' + s.food + ' bocados dorados y solo ' + s.bad + (s.bad === 1 ? ' caramelo verde' : ' caramelos verdes'); },
    apagon: function (s) { return 'encontró ' + s.food + ' bocados casi a ciegas'; }
  };
  var TRAIT = {
    eyes: function (n, v) { return v >= 4 ? '¡' + n + ' nace con cuatro ojos y ve en todas direcciones! Nadie puede darle una sorpresa. Excepto yo.' : '¡' + n + ' nace con ' + v + ' ojos! Más ojos, más campo de visión y más gasto. Así es la vida.'; },
    spk: function (n, v) { return '¡' + n + ' estrena ' + v + (v === 1 ? ' púa' : ' púas') + '! Elegante y un poco peligrosa.'; },
    orb: function (n, v) { return '¡' + n + ' lleva ' + v + (v === 1 ? ' esferita orbitando' : ' esferitas orbitando') + '! Alcanza más comida sin moverse tanto, y lo presume.'; },
    r: function (n) { return n + ' es enorme. Resiste el viento, come más y pasa por las puertas con cuidado.'; },
    spd: function (n) { return n + ' es una exhalación. Si parpadean, ya cruzó la pista.'; },
    vis: function (n) { return n + ' ve muy lejos, casi con telescopio. Mi admiración y mi envidia.'; }
  };
  var CHAT = [
    function (c) { return 'Hay ' + c.n + ' esferas en pista. La línea más joven va por la generación ' + c.gen + '.'; },
    function () { return 'Entre función y función aprovecho para ensayar mi reverencia. Me sale cada vez mejor.'; },
    function () { return 'Dato curioso: ninguna esfera me ha pedido permiso para evolucionar. Pero no me quejo.'; },
    function (c) { return 'Reviso mis fichas: ' + c.n + ' artistas en escena y todos con sueños de gloria.'; },
    function () { return 'Si alguien nota que cambian de forma de una generación a otra, es parte del espectáculo. Yo no hice nada. Creo.'; },
    function () { return 'La función continúa. Ustedes miren con tranquilidad; yo me encargo de las sorpresas.'; }
  ];

  function pick(arr, w) { return arr[Math.floor(Evo.rnd(w) * arr.length)]; }
  function parentName(w, id) { var r = w.rec && w.rec[id]; return r && r.p && w.rec[r.p] ? Evo.nameOf(r.p) : (r && r.p ? Evo.nameOf(r.p) : ''); }

  var lastGoal = -99999, lastTrait = -99999, lastChat = 0;

  /* Devuelve {text, mood, pri, log} o null. pri: 1 relleno · 2 normal · 3 importante. */
  function narrate(ev, w, opt) {
    var quiet = opt && opt.quiet, t = w.tick, txt, p;
    switch (ev.k) {
      case 'adv_start': return { text: pick(START[ev.id], w), mood: 'excited', pri: 3, log: 'Comienza: ' + ev.name + '.' };
      case 'adv_mid': return quiet ? null : { text: pick(MID[ev.id], w), mood: 'idle', pri: 1 };
      case 'adv_end':
        if (ev.medal) {
          var m = ev.medal; p = m.p ? Evo.nameOf(m.p) : '';
          txt = m.title + ': ¡' + m.name + '! Generación ' + m.gen + (p ? ', descendiente de ' + p : '') + '. ' + cap(m.name) + ' ' + STAT[ev.id](m.st) + '. Entrego la medalla con ceremonia y sin presupuesto.';
          return { text: txt, mood: 'proud', pri: 3, log: ev.name + ' terminó. ' + m.title + ': ' + m.name + ' (gen. ' + m.gen + ').' };
        }
        return { text: 'Terminó ' + ev.name + ' y nadie logró destacar. Declaro un empate en la nada. Aplausos de todos modos.', mood: 'idle', pri: 2, log: ev.name + ' terminó sin campeón.' };
      case 'goal':
        if (quiet || t - lastGoal < 240) return null;
        lastGoal = t; return { text: '¡' + ev.name + ' toca la meta! La llevaré a otra parte, por si acaso.', mood: 'excited', pri: 1 };
      case 'gen':
        return { text: pick(['¡Generación ' + ev.gen + '! Si comparan la primera esfera con las de ahora, jurarían que no son familia.', 'Generación ' + ev.gen + '. El árbol genealógico ya necesita más papel.'], w), mood: 'proud', pri: 2, log: 'Se alcanzó la generación ' + ev.gen + '.' };
      case 'trait':
        if (quiet || t - lastTrait < 600) return null;
        lastTrait = t;
        txt = TRAIT[ev.t](ev.name, Math.round(ev.v));
        return { text: txt, mood: 'excited', pri: 2, log: 'Novedad: ' + txt };
      case 'crisis': return { text: '¡Silencio en la carpa! Quedan ' + ev.n + ' esferas. Calma, calma, que improviso un bis.', mood: 'worried', pri: 3, log: 'La pista casi se vacía (' + ev.n + ' esferas).' };
      case 'rescue':
        if (quiet) return null;
        return { text: ev.empty ? 'La pista quedó vacía, así que empiezo de nuevo con aprendices de la fama.' : 'Bis improvisado: traigo esferitas nuevas descendientes de las mejores de la familia.', mood: 'worried', pri: 2, log: 'Maese Rubí improvisó un bis.' };
      case 'boom': return { text: '¡Pista llena! ' + ev.n + ' esferas y ni un asiento libre.', mood: 'excited', pri: 2, log: 'La pista se llenó (' + ev.n + ' esferas).' };
      case 'chat':
        return { text: CHAT[Math.floor(Evo.rnd(w) * CHAT.length)](ev), mood: 'idle', pri: 1 };
    }
    return null;
  }
  function cap(s) { return s.charAt(0).toUpperCase() + s.slice(1); }
  function resetCooldowns() { lastGoal = lastTrait = -99999; }

  var api = {
    narrate: narrate, resetCooldowns: resetCooldowns,
    greeting: '¡Bienvenido a mi pista, distinguido público! Soy Maese Rubí, director de esta función. Ustedes miran; yo decido el espectáculo.',
    away: function (gens, advs) {
      return 'Mientras no mirabas pasaron ' + gens + (gens === 1 ? ' generación' : ' generaciones') + ' y ' + advs + (advs === 1 ? ' aventura' : ' aventuras') + '. Todo bajo mi dirección, por supuesto.';
    }
  };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.Narr = api;
})(typeof window !== 'undefined' ? window : globalThis);
