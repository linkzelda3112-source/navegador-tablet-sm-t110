# Cartas Arcanas

Juego de cartas coleccionables (tipo JCC) para Android, con criaturas originales y **cartas reales con código QR**:
imprimes las cartas, las escaneas con la cámara del teléfono y entran a tu colección para armar tu mazo y jugar contra el rival.

## Cartas reales
- Imprime `cartas-imprimibles/cartas-arcanas-imprimibles.pdf` (4 hojas A4, 30 cartas, al 100 %) y recorta por las marcas.
- En la app: **Escanear carta real** → apunta al QR. Cada carta se puede tener hasta 4 veces.
- Las energías básicas son ilimitadas y no se imprimen.
- Sin cámara: se puede escribir el código impreso bajo el QR (formato `CA1-C01-XXXX`).

## Reglas
Mazo de 20 cartas · gana quien consiga 3 puntos de KO (las legendarias valen 2) o deje al rival sin criaturas/cartas.
Por turno: robar 1, unir 1 energía, evolucionar, 1 entrenador, retirarse una vez y atacar (termina el turno).
Cinco tipos con debilidad ×2: Fuego → Agua → Rayo → Sombra → Planta → Fuego (cada uno sufre doble daño del que lo precede).

## Estructura
- `app/src/main/assets/` — el juego en HTML5 (`engine.js` reglas e IA, `cards.js` catálogo, `art.js` arte por código, `ui.js` pantallas).
- `app/src/main/java/` — envoltorio Android: WebView + lector de QR (ZXing).
- `tools/` — `test-engine.js` (partidas simuladas), `make_qr.py` + `render_print.js` (regeneran las hojas imprimibles).
- `.github/workflows/build.yml` — compila el APK y lo publica en Releases al subir a la rama `cartas-arcanas`.

Regenerar las hojas: `python3 tools/make_qr.py && node tools/render_print.js`.
