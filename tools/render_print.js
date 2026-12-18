// Genera cartas-imprimibles/cartas-arcanas-imprimibles.pdf y una vista previa PNG por hoja.
// Uso: python3 tools/make_qr.py && node tools/render_print.js   (requiere playwright)
const { chromium } = require('playwright');
const path = require('path'), fs = require('fs');
(async () => {
  const out = path.join(__dirname, '..', 'cartas-imprimibles');
  fs.mkdirSync(out, { recursive: true });
  const b = await chromium.launch();
  const pg = await b.newPage({ viewport: { width: 794, height: 1123 }, deviceScaleFactor: 2 });
  const errs = []; pg.on('pageerror', e => errs.push(e.message));
  await pg.goto('file://' + path.join(__dirname, 'print.html'));
  await pg.waitForFunction(() => document.title === 'listo');
  await pg.waitForTimeout(300);
  await pg.pdf({ path: path.join(out, 'cartas-arcanas-imprimibles.pdf'), format: 'A4', printBackground: true, margin: { top: 0, bottom: 0, left: 0, right: 0 }, preferCSSPageSize: true });
  const pages = await pg.locator('.page').count();
  for (let i = 0; i < pages; i++) await pg.locator('.page').nth(i).screenshot({ path: path.join(out, 'hoja-' + (i + 1) + '.png') });
  console.log('hojas:', pages, errs.length ? 'ERRORES ' + errs.join('; ') : 'sin errores');
  await b.close();
})();
