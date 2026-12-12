# Retro Hub

Launcher de videojuegos clásicos para la tablet Samsung Galaxy Tab 3 Lite (SM-T110, Android 4.2 / 4.4):
una fila de carátulas para elegir el juego y, al tocarla, se juega ahí mismo con emulador propio dentro.
Por ahora: **Super Nintendo (SNES)** y **Game Boy Advance (GBA)**.

**No incluye juegos.** Usa tus propios archivos.

## Juegos
- SNES: `.smc`, `.sfc`, `.swc`, `.fig` — GBA: `.gba`, `.agb` — o un `.zip` que traiga uno de ellos.
- La app busca en toda la memoria y la SD. También puedes tocar **Agregar** y elegir un archivo.

## Launcher
- Toca la carátula del centro para jugar; mantén para ver detalles (favorito, poner tu imagen, buscar carátula, quitar).
- Arriba a la derecha cambia el filtro: TODOS, SNES, GBA, FAVORITOS.
- Las carátulas se buscan en internet por el nombre del archivo (si no hay, se genera una con el título);
  se pueden apagar en Ajustes. Con un mando: A jugar, Y detalles, X agregar, L1/R1 filtro.

## Jugar
- Controles táctiles (se ocultan solos al conectar un mando; toca la pantalla para volver a verlos).
- Menú (≡ o botón Atrás): guardar/cargar partida en 3 ranuras, reiniciar, pantalla (ajustar / estirar / píxel exacto),
  suavizado, volumen y tamaño de botones. La partida guardada del cartucho (SRAM) se conserva sola.

## Cómo está hecho
- `app/src/main/java/com/retrohub/` launcher, carrusel y pantalla de juego (Java, sin librerías).
- `native/` anfitrión libretro propio en C (carga el núcleo, da video/audio/botones, partidas guardadas).
- Los núcleos son proyectos libretro de código abierto, compilados en CI con el NDK r23c para ARMv7 / Android 4.x:
  [snes9x2005](https://github.com/libretro/snes9x2005) (SNES, licencia no comercial) y
  [vba-next](https://github.com/libretro/vba-next) (GBA, GPLv2).

La rama `retro-hub` compila el APK con GitHub Actions (`RetroHub.apk` en Releases).
