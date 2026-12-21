# Circo Bermellón

Vida artificial para Android, en modo espectador. Esferas rojas viven en un circo digital, se reproducen
con mutaciones y evolucionan solas por selección natural. Maese Rubí, el presentador (personaje original),
inventa aventuras que cambian las reglas del mundo y narra lo que pasa. Tú solo miras. Sin internet,
sin cuentas, sin librerías externas.

## Qué evoluciona

- **Genes del cuerpo**: tamaño, tono de rojo, velocidad, alcance de visión, ojos (1 a 4), púas y esferitas en órbita.
- **Cerebro**: cada esfera tiene una red neuronal pequeña (10 entradas, 8 neuronas ocultas, 2 salidas) que decide
  hacia dónde gira y cuánto avanza. Sus pesos también mutan y se heredan.
- **Selección natural**: comer da energía; con energía de sobra la esfera se divide en una hija con mutaciones.
  Quien no come, muere. Más ojos o más visión cuestan energía, así que no todo gana.

## Aventuras de Maese Rubí

Una nueva cada 20 a 40 segundos de función, siempre distinta de la anterior: Gran Carrera de Globos,
Laberinto de Espejos, Tormenta de Confeti, Función de las Sombras, Banquete Imposible y Gran Apagón.
Al terminar entrega una medalla a la esfera que mejor se desempeñó y entra al Salón de la fama.

## Pantallas

- **Función**: la pista, velocidad ×1 a ×64 y el presentador. Toca una esfera para ver su nombre y generación.
- **Linaje**: árbol de las últimas 14 generaciones. Toca una esfera para ver sus genes, sus padres y descendientes.
- **Gráficas**: población, generación más joven y rasgos medios con el paso del tiempo.
- **Diario**: medallistas y la lista de lo que ha pasado.

El mundo se guarda solo. Si cierras la app, al volver la función avanza el tiempo que estuviste fuera.

## Estructura

- `app/src/main/assets/evo.js` motor de evolución sin pantalla (también corre en node).
- `app/src/main/assets/narr.js` voz de Maese Rubí.
- `app/src/main/assets/draw.js` dibujo de la pista, las esferas y el presentador (Canvas 2D).
- `app/src/main/assets/ui.js` pantallas, bucle, árbol, gráficas y guardado. `index.html` y `style.css`.
- `app/src/main/java/com/circobermellon/MainActivity.java` WebView a pantalla completa, en vertical.
- `tools/sim-test.js` simulación de prueba: `node tools/sim-test.js 90000 777`.

## APK

Cada push a la rama `circo-bermellon` compila el APK con GitHub Actions y lo publica en **Releases**
(`circo-bermellon.apk`). Android 7+ · vertical.
