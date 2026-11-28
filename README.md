# GBA Hub — emulador de Game Boy Advance para Android

Emulador de GBA escrito desde cero en Java (sin librerías externas) con un **hub**: una biblioteca de juegos con
portadas, "Continuar", estados guardados y ajustes. Android 7+.

## El hub

- **Agregar ROMs**: elige archivos `.gba` / `.agb` (o `.zip` con una ROM dentro), varios a la vez, o una carpeta entera.
  Se copian a la carpeta privada de la app, así que **no pide ningún permiso**.
- **Continuar**: el último juego aparece arriba con su última captura de pantalla; "Reanudar" vuelve justo donde lo dejaste
  (la app guarda un estado automático al salir o al cambiar de app).
- Mantén pulsado un juego para: importar/exportar su guardado `.sav` (compatible con otros emuladores y con cartuchos
  volcados), borrar guardado o quitarlo de la biblioteca.
- **Ajustes**: volumen, imagen suavizada/nítida, vibración, FPS, tamaño y opacidad de los controles, orientación.

## Dentro del juego

- Controles táctiles multitáctil (cruceta, A, B, L, R, Start, Select) para vertical y horizontal.
- Botón de menú (☰): continuar, guardar/cargar estado (3 ranuras), reiniciar, avance rápido (4×), salir.
- Teclado y mandos físicos: flechas/cruceta, `X`=A, `Z`=B, `A`/`S`=L/R, `Enter`=Start, `Retroceso`=Select,
  gatillos L2/R2 o `Tab` = avance rápido. Los controles táctiles se ocultan al usar un mando.
- El guardado de batería (SRAM, Flash 64/128 KB, EEPROM 512 B/8 KB) se detecta solo y se escribe en un `.sav`.

## El emulador (`app/src/main/java/com/gbahub/core`)

| Archivo | Qué hace |
|---|---|
| `Cpu.java` | ARM7TDMI completo: juego de instrucciones ARM y Thumb, modos con registros de banco, IRQ |
| `Bus.java` | Mapa de memoria, registros de E/S, 4 canales DMA, 4 temporizadores, interrupciones |
| `Ppu.java` | Video por líneas: modos 0–5, fondos de texto y afines, sprites (también afines), ventanas, mezcla alfa/brillo |
| `Apu.java` | Sonido: 4 canales PSG + 2 canales de sonido directo (FIFO A/B con DMA), 32 768 Hz estéreo |
| `SaveChip.java` | SRAM / Flash / EEPROM |
| `Bios.java` | **BIOS emulado por software**: no necesitas ningún archivo de BIOS de Nintendo |
| `Gba.java` | Une todo y expone una API pequeña: `loadRom`, `setKeys`, `runFrame`, `frame`, `pullAudio`, estados |

Incluye una ROM propia de autotest (en el hub vacío: «Probar con la ROM de autotest»). Si la pantalla se pone **verde**,
pasan las pruebas de aritmética ARM/Thumb, multiplicación, LDM/STM, medias palabras, interrupciones de VBlank y la
división del BIOS.

### Limitaciones conocidas

Es un emulador de precisión "de juego", no de ciclo exacto: algunos juegos con trucos de temporización muy finos pueden
fallar o verse mal. Faltan el puerto serie (cable link), el sensor solar/giroscopio/RTC de ciertos cartuchos y las
llamadas de BIOS menos usadas (p. ej. el controlador de sonido del BIOS).

## Legal

La app **no incluye ningún juego ni BIOS de Nintendo**. Usa solo copias de cartuchos que poseas legalmente.

## Compilar

El APK se genera solo con GitHub Actions al subir a la rama `gba-hub` y queda en *Releases* (`GBAHub.apk`).
