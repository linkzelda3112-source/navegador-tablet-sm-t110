/* Catálogo de Cartas Arcanas: 25 criaturas, 5 entrenadores y 5 energías básicas.
   Todo original. Cada carta física lleva un QR con el código que genera codeFor(). */
(function (root) {
  'use strict';

  const TYPES = ['fuego', 'agua', 'planta', 'rayo', 'sombra'];
  const TINFO = {
    fuego:  { name: 'Fuego',  c1: '#ff9a45', c2: '#c8321a', light: '#ffe2b8', dark: '#5a1208' },
    agua:   { name: 'Agua',   c1: '#4db8ff', c2: '#1f63c9', light: '#c9ecff', dark: '#0a2a5c' },
    planta: { name: 'Planta', c1: '#76d65a', c2: '#2c8a3a', light: '#d6f5b8', dark: '#0f3d1a' },
    rayo:   { name: 'Rayo',   c1: '#ffe14d', c2: '#d99a00', light: '#fff6b8', dark: '#5a4300' },
    sombra: { name: 'Sombra', c1: '#a06bd6', c2: '#4a2a82', light: '#e2cbf7', dark: '#1d0f3a' }
  };
  // Cada tipo sufre doble daño del tipo indicado.
  const WEAK = { fuego: 'agua', agua: 'rayo', planta: 'fuego', rayo: 'sombra', sombra: 'planta' };

  const ICONS = {
    fuego: 'M12 2c.8 3.6-3.4 5-3.4 9.2A5.4 5.4 0 0 0 14 16.6c2.6-.9 4.2-3.3 3.6-6.2-.4-1.6-1.4-2.6-2.2-3.8-.3 1.4-1 2.3-2 2.6.5-2.6-.2-5-1.4-7.2z',
    agua: 'M12 2C9.2 6.6 6 9.6 6 14a6 6 0 0 0 12 0c0-4.4-3.2-7.4-6-12z',
    planta: 'M4 20C3.4 10 9 4 20 4c.4 10-5 16-12.600 16-1.400 0-2.600-.2-3.400 0zM5 19.500 14 10.500',
    rayo: 'M13.500 2 5 13.500h5.500L9.500 22 19 10h-5.800z',
    sombra: 'M20 14.500A8.500 8.500 0 0 1 9.500 3.200 9.200 9.200 0 1 0 20 14.500z',
    x: 'M12 2.500l2.800 6.200 6.700.7-5 4.600 1.400 6.700L12 17.300l-5.900 3.400 1.400-6.700-5-4.600 6.700-.7z'
  };
  function icon(type, size, color) {
    const col = color || (TINFO[type] ? TINFO[type].c2 : '#8a8a8a');
    const stroke = type === 'planta' ? ' stroke="#fff" stroke-width="1.2" stroke-linecap="round"' : '';
    return '<svg viewBox="0 0 24 24" width="' + (size || 14) + '" height="' + (size || 14) +
      '" aria-hidden="true"><path d="' + ICONS[type] + '" fill="' + col + '"' + stroke + '/></svg>';
  }

  const CARDS = [];
  const byId = {};
  function add(c) { CARDS.push(c); byId[c.id] = c; }

  // cost: 'T' = energía del propio tipo, 'x' = cualquier energía
  function atk(type, name, cost, dmg, fx, text) {
    return {
      name: name,
      cost: cost.split('').map(function (ch) { return ch === 'T' ? type : 'x'; }),
      dmg: dmg, fx: fx || null, text: text || ''
    };
  }
  function cr(id, name, type, stage, from, hp, retreat, rarity, attacks, flavor) {
    add({
      id: id, kind: 'c', name: name, type: type, stage: stage, from: from, hp: hp,
      retreat: retreat, rarity: rarity, prize: rarity === 'legendaria' ? 2 : 1,
      attacks: attacks, flavor: flavor
    });
  }

  // ----- FUEGO -----
  cr('C01', 'Brasito', 'fuego', 0, null, 50, 1, 'comun', [
    atk('fuego', 'Chispazo', 'T', 10),
    atk('fuego', 'Llamarada', 'Tx', 30)], 'Duerme sobre carbones calientes para no pasar frío.');
  cr('C02', 'Flamaro', 'fuego', 1, 'C01', 90, 2, 'rara', [
    atk('fuego', 'Garra Ígnea', 'Tx', 30),
    atk('fuego', 'Infierno', 'TTx', 70, 'recoil:20', 'Se hace 20 de daño a sí mismo.')], 'Su melena arde más fuerte cuando se enfada.');
  cr('C03', 'Cenizo', 'fuego', 0, null, 60, 2, 'comun', [
    atk('fuego', 'Brasa', 'T', 20),
    atk('fuego', 'Lluvia de Ascuas', 'Tx', 20, 'spread:10', '10 de daño a cada criatura de la banca rival.')], 'Camina dejando un rastro de ceniza tibia.');
  cr('C04', 'Magmaduro', 'fuego', 1, 'C03', 100, 3, 'rara', [
    atk('fuego', 'Puño de Magma', 'TT', 50),
    atk('fuego', 'Erupción', 'TTx', 70, 'spread:10', '10 de daño a cada criatura de la banca rival.')], 'Su coraza de roca fundida nunca se enfría.');
  cr('C05', 'Solarex', 'fuego', 0, null, 110, 2, 'legendaria', [
    atk('fuego', 'Rayo Solar', 'TT', 50),
    atk('fuego', 'Supernova', 'TTxx', 120, 'recoil:30', 'Se hace 30 de daño a sí mismo.')], 'Dicen que nació de una chispa del primer amanecer.');

  // ----- AGUA -----
  cr('C06', 'Gotín', 'agua', 0, null, 50, 1, 'comun', [
    atk('agua', 'Salpicón', 'T', 10),
    atk('agua', 'Chorro', 'Tx', 30)], 'Rebota por los charcos después de cada lluvia.');
  cr('C07', 'Marejón', 'agua', 1, 'C06', 90, 2, 'rara', [
    atk('agua', 'Oleada', 'Tx', 30, 'draw:1', 'Robas 1 carta.'),
    atk('agua', 'Marea Alta', 'TTx', 70)], 'Controla las mareas con el vaivén de su cola.');
  cr('C08', 'Perlo', 'agua', 0, null, 60, 2, 'comun', [
    atk('agua', 'Burbuja', 'T', 20),
    atk('agua', 'Caparazón Perla', 'Tx', 20, 'heal:20', 'Se cura 20 de daño.')], 'Guarda una perla brillante bajo su caparazón.');
  cr('C09', 'Abismor', 'agua', 1, 'C08', 100, 3, 'rara', [
    atk('agua', 'Presión', 'TT', 50),
    atk('agua', 'Tsunami', 'TTx', 70, 'spread:10', '10 de daño a cada criatura de la banca rival.')], 'Vive donde la luz del sol no llega.');
  cr('C10', 'Tidalon', 'agua', 0, null, 110, 2, 'legendaria', [
    atk('agua', 'Ola Titánica', 'TT', 50),
    atk('agua', 'Diluvio', 'TTxx', 100, 'spread:20', '20 de daño a cada criatura de la banca rival.')], 'El océano entero obedece a su canto.');

  // ----- PLANTA -----
  cr('C11', 'Brotín', 'planta', 0, null, 50, 1, 'comun', [
    atk('planta', 'Látigo', 'T', 10),
    atk('planta', 'Semilla Dulce', 'Tx', 20, 'heal:20', 'Se cura 20 de daño.')], 'Le crece una hojita nueva cada mañana.');
  cr('C12', 'Frondoso', 'planta', 1, 'C11', 90, 2, 'rara', [
    atk('planta', 'Hoja Afilada', 'Tx', 40),
    atk('planta', 'Tormenta de Hojas', 'TTx', 70)], 'Su follaje corta como mil cuchillas.');
  cr('C13', 'Espinil', 'planta', 0, null, 60, 2, 'comun', [
    atk('planta', 'Púa', 'T', 20),
    atk('planta', 'Zarzal', 'Tx', 30)], 'Nadie se le acerca, pero es muy tímido.');
  cr('C14', 'Bosquerón', 'planta', 1, 'C13', 100, 3, 'rara', [
    atk('planta', 'Raíz Salvaje', 'TT', 50, 'heal:20', 'Se cura 20 de daño.'),
    atk('planta', 'Bosque Eterno', 'TTx', 80)], 'Un bosque entero crece sobre su lomo.');
  cr('C15', 'Gaiaroth', 'planta', 0, null, 110, 2, 'legendaria', [
    atk('planta', 'Brote Ancestral', 'TT', 50, 'heal:20', 'Se cura 20 de daño.'),
    atk('planta', 'Cataclismo Verde', 'TTxx', 120)], 'Guardián de la primera semilla del mundo.');

  // ----- RAYO -----
  cr('C16', 'Chispín', 'rayo', 0, null, 50, 1, 'comun', [
    atk('rayo', 'Chisporroteo', 'T', 10),
    atk('rayo', 'Descarga', 'Tx', 30)], 'Se le eriza el pelo cuando va a llover.');
  cr('C17', 'Relampagor', 'rayo', 1, 'C16', 80, 1, 'rara', [
    atk('rayo', 'Latigazo', 'T', 30),
    atk('rayo', 'Trueno', 'TTx', 70)], 'Corre tan rápido que llega antes que su sonido.');
  cr('C18', 'Voltio', 'rayo', 0, null, 50, 1, 'comun', [
    atk('rayo', 'Zumbido', 'T', 20),
    atk('rayo', 'Cadena Eléctrica', 'Tx', 20, 'spread:10', '10 de daño a cada criatura de la banca rival.')], 'Carga las baterías de los pueblos vecinos.');
  cr('C19', 'Dinamón', 'rayo', 1, 'C18', 90, 2, 'rara', [
    atk('rayo', 'Pulso', 'Tx', 40),
    atk('rayo', 'Tormenta Eléctrica', 'TTx', 70, 'spread:10', '10 de daño a cada criatura de la banca rival.')], 'Un solo rugido apaga todas las luces.');
  cr('C20', 'Zeuron', 'rayo', 0, null, 100, 1, 'legendaria', [
    atk('rayo', 'Rayo', 'TT', 60),
    atk('rayo', 'Juicio del Trueno', 'TTxx', 110)], 'Su sombra es una tormenta que camina.');

  // ----- SOMBRA -----
  cr('C21', 'Umbrín', 'sombra', 0, null, 50, 1, 'comun', [
    atk('sombra', 'Arañazo', 'T', 10),
    atk('sombra', 'Susurro', 'Tx', 30)], 'Se esconde en la sombra de tu zapato.');
  cr('C22', 'Nocturno', 'sombra', 1, 'C21', 90, 2, 'rara', [
    atk('sombra', 'Garras Sombrías', 'Tx', 40),
    atk('sombra', 'Eclipse', 'TTx', 80, 'recoil:20', 'Se hace 20 de daño a sí mismo.')], 'Solo sale cuando no hay luna.');
  cr('C23', 'Velo', 'sombra', 0, null, 60, 2, 'comun', [
    atk('sombra', 'Toque Gélido', 'T', 20),
    atk('sombra', 'Pesadilla', 'Tx', 20, 'spread:10', '10 de daño a cada criatura de la banca rival.')], 'Flota entre los sueños de quien duerme.');
  cr('C24', 'Sepulcrón', 'sombra', 1, 'C23', 100, 3, 'rara', [
    atk('sombra', 'Maldición', 'TT', 50),
    atk('sombra', 'Abismo', 'TTx', 80, 'recoil:20', 'Se hace 20 de daño a sí mismo.')], 'Guarda tesoros que nadie ha visto en siglos.');
  cr('C25', 'Noxar', 'sombra', 0, null, 110, 2, 'legendaria', [
    atk('sombra', 'Sombra Voraz', 'TT', 50, 'heal:20', 'Se cura 20 de daño.'),
    atk('sombra', 'Fin de los Tiempos', 'TTxx', 130, 'recoil:40', 'Se hace 40 de daño a sí mismo.')], 'Devora la luz de las estrellas, una por una.');

  // ----- ENTRENADORES (un entrenador por turno) -----
  function tr(id, name, fx, text, flavor) {
    add({ id: id, kind: 't', name: name, fx: fx, text: text, rarity: 'rara', flavor: flavor });
  }
  tr('T01', 'Poción', 'potion', 'Cura 30 de daño a una de tus criaturas.', 'Sabe a menta y a abuela.');
  tr('T02', 'Robo Doble', 'draw2', 'Roba 2 cartas.', 'Dos ideas son mejor que una.');
  tr('T03', 'Cambio', 'switch', 'Cambia tu criatura activa por una de tu banca.', 'Un buen entrenador sabe cuándo retirarse.');
  tr('T04', 'Bastón de Fuerza', 'boost', 'Este turno, tu ataque hace +20 de daño.', 'Pesa poco, pero pega muy fuerte.');
  tr('T05', 'Cuaderno de Campo', 'search', 'Busca en tu mazo una criatura básica y ponla en tu mano.', 'Cada página guarda un nuevo amigo.');

  // ----- ENERGÍAS BÁSICAS (ilimitadas, no se imprimen) -----
  TYPES.forEach(function (t, i) {
    add({ id: 'E0' + (i + 1), kind: 'e', name: 'Energía de ' + TINFO[t].name, type: t, rarity: 'comun' });
  });

  // ----- Códigos QR -----
  function fnv(str) {
    let h = 0x811c9dc5;
    for (let i = 0; i < str.length; i++) { h ^= str.charCodeAt(i); h = Math.imul(h, 0x01000193) >>> 0; }
    return h >>> 0;
  }
  function codeFor(id) {
    const h = (fnv('CA1|' + id + '|arcanas') & 0xffff).toString(16).toUpperCase();
    return 'CA1-' + id + '-' + ('0000' + h).slice(-4);
  }
  function parseCode(s) {
    s = String(s || '').trim().toUpperCase();
    const m = /^CA1-([CT]\d{2})-([0-9A-F]{4})$/.exec(s);
    if (!m || !byId[m[1]]) return null;
    return codeFor(m[1]) === s ? m[1] : null;
  }
  const PRINTABLE = CARDS.filter(function (c) { return c.kind !== 'e'; });

  const API = {
    TYPES: TYPES, TINFO: TINFO, WEAK: WEAK, CARDS: CARDS, byId: byId, PRINTABLE: PRINTABLE,
    icon: icon, codeFor: codeFor, parseCode: parseCode,
    isBasic: function (c) { return c && c.kind === 'c' && c.stage === 0; },
    RARITY: { comun: 'Común', rara: 'Rara', legendaria: 'Legendaria' }
  };
  root.Cards = API;
  if (typeof module !== 'undefined' && module.exports) module.exports = API;
})(typeof window !== 'undefined' ? window : globalThis);
