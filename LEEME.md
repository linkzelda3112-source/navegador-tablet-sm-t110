# J2ME Play

Emulador de juegos Java (J2ME / MIDP 2.0, archivos `.jar`) para Android, hecho para que los controles se sientan comodos en el telefono.

## Como obtener el APK
1. Sube esta carpeta a un repositorio de GitHub (rama `main` o `j2me-play`).
2. El workflow `.github/workflows/build.yml` compila y publica un release con `J2MEPlay.apk`.
3. Instala el APK en el telefono.

## Como jugar
1. Abre la app y toca **Agregar juego (.jar)**. (Tambien puedes abrir un `.jar` desde tu gestor de archivos y elegir J2ME Play.)
2. La primera vez prepara el juego (conversion a formato Android, una sola vez).
3. Toca el juego para jugar. Mantenlo pulsado para ajustes, registro o eliminarlo.

## Controles
- **D-pad** con 8 direcciones (diagonales = dos flechas a la vez, o teclas 1/3/7/9 en Ajustes).
- **OK** grande (disparo / seleccion) y 4 botones extra configurables (por defecto 1, 3, 7, 9).
- **Soft keys** izquierda/derecha, **123** para el teclado numerico, y el boton de menu.
- Multitoque: puedes moverte y disparar a la vez. Vibracion al tocar, tamano y opacidad ajustables, modo zurdo.
- Boton **Atras** o el boton de menu: menu del juego (escala, filtro, sonido, FPS, registro, salir).
- Teclado fisico y mando Bluetooth funcionan tambien.

## Adaptacion al telefono
- Orientacion automatica segun el juego (vertical u horizontal), pantalla completa inmersiva, pantalla siempre encendida.
- El juego se escala al espacio disponible; los controles se reacomodan en vertical y horizontal.
- Cada juego guarda sus propios ajustes (resolucion, escala, controles, sonido...).
- Cada juego corre en su propio proceso para que empiece limpio.

## Si un juego falla
Menu > **Ver registro de errores** (o mantener pulsado el juego en la biblioteca > Ver registro). Si dice que falta una API, copia el registro.

## Estructura
- `app/src/main/java/javax/microedition/...`: implementacion de MIDP 2.0 (lcdui, game, rms, media, io, midlet).
- `app/src/main/java/com/nokia/mid/ui`: extensiones Nokia (FullCanvas, DirectGraphics).
- `app/src/main/java/com/j2meplay/rt`: motor (cargador de clases, convertidor dx, audio, ajustes).
- `app/src/main/java/com/j2meplay/ui`: biblioteca, pantalla de juego, teclado tactil, ajustes.
