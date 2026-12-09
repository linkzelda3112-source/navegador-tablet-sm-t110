# Sendero del Errante

Roguelite RPG **por turnos** vertical en pixel art para Android. Tú eliges el camino y cada combate se
resuelve turno a turno. Sin internet, sin cuentas, sin librerías externas.

## Cómo se juega

- **Rutas**: antes de cada tramo el camino se divide en 2 o 3 opciones. Combate, Élite (reliquia),
  Fogata (curar, recuperar MP o afilar el arma), Evento (decisión con riesgo), Tesoro y, en la etapa 20, el Jefe de zona.
- **Combate por turnos**: en tu turno eliges una acción y después actúan los enemigos. Toca un enemigo para
  elegirlo como objetivo (un segundo toque ataca).
  - **Atacar**: golpe básico, +2 MP.
  - **Defender**: reduce el daño del turno enemigo, +4 MP. Si un enemigo brilla en rojo prepara un golpe fuerte:
    al defender lo reduces mucho y contraatacas.
  - **Habilidades** (cuestan MP): Corte Ígneo (daño a todos y quemadura), Curación y Tormenta (rayos que aturden).
  - Los objetos también gastan turno. La velocidad da probabilidad de turno extra. La racha sube con cada acción
    y aumenta el daño hasta que recibes un golpe fuerte.
- **Jefe**: el Coloso de Roca, una roca agrietada con lava, te espera en una sala con arcos.
- **Subir de nivel**: el juego se pausa y eliges 1 de 3 mejoras (comunes, raras y épicas).
- **Entre partidas**: las monedas se gastan en Talentos (vida, fuerza, agilidad, suerte) y en la Tienda.
  Monedas, talentos y récord se guardan en el teléfono.
- 4 zonas con jefe propio: Bosque Sombrío, Ruinas Olvidadas, Pantano Maldito y Cumbre Helada. Después el ciclo
  se repite con enemigos más duros.

## Estructura

- `app/src/main/assets/` el juego completo en HTML5: `index.html`, `style.css`, `art.js` (todo el arte es pixel art
  dibujado por código: sprites, fondos con tramado, íconos) y `game.js` (reglas, combate, rutas, guardado).
- `app/src/main/java/com/senderoerrante/MainActivity.java` WebView a pantalla completa, en vertical.
- Para probarlo en el navegador, abre `app/src/main/assets/index.html`.

## APK

Cada push a `main` compila el APK con GitHub Actions y lo publica en **Releases**
(`sendero-del-errante.apk`). Android 7+ · vertical.
