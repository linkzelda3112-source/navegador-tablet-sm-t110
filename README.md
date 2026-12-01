# GBA Hub — emulador de Game Boy Advance para Android

Emulador de GBA escrito desde cero en Java (sin librerías externas) con un **hub**: una biblioteca de juegos con
portadas, "Continuar", estados guardados y ajustes. Android 7+.

## El hub

- **Agregar ROMs**: elige archivos `.gba` / `.agb` (o `.zip` con una ROM dentro), varios a la vez, o una carpeta entera.
  Se copian a la carpeta privada de la app. El único permiso es Internet, y solo se usa para bajar carátulas.
- **Continuar**: el último juego aparece arriba con su última captura de pantalla; "Reanudar" vuelve justo donde lo dejaste
  (la app guarda un estado automático al salir o al cambiar de app).
- **Carátulas**: el botón «Buscar carátulas en internet» pone la de cada juego automáticamente (catálogo libretro-thumbnails).
  Mantén pulsado un juego para elegirla a mano (búsqueda con vista previa), usar una imagen de tu galería o quitarla.
- Mantén pulsado un juego también para: importar/exportar su guardado `.sav` (compatible con otros emuladores y con cartuchos
  volcados), borrar guardado o quitarlo de la biblioteca.
- **Ajustes**: volumen, calidad de imagen, tamaño en pantalla, colores de la consola, vibración, FPS, tamaño y opacidad
  de los controles, orientación.

## Mando y controles

- Al conectar un mando (USB o Bluetooth) los controles táctiles desaparecen solos (se puede desactivar en Ajustes) y vuelven al desconectarlo.
- Ajustes → «Asignar botones del mando»: cambia la tecla de cada botón de la GBA y del avance rápido; si repites una tecla, se intercambian.
- Dentro del juego, menú de pausa → «Pantalla y calidad»: filtro, tamaño (proporción, escala entera o estirar) y colores, con efecto inmediato.

## Logros

Super Mario Advance 2 (versión USA, código AA2E) tiene logros de bronce, plata, oro y platino. Se detectan leyendo la RAM del juego,
con un aviso discreto arriba de la pantalla. Se ven en el menú de pausa → «Logros» o manteniendo pulsado el juego en el hub.
Cada logro guarda si se logró sin avance rápido ni estados guardados («modo difícil»). Las direcciones se comprobaron ejecutando la ROM USA en el ordenador (fin de nivel, número de nivel, salidas, personaje).
Los que aún no se detectan aparecen como «Próximamente». Las direcciones salen de [Data Crystal](https://datacrystal.tcrf.net/wiki/Super_Mario_World:_Super_Mario_Advance_2/RAM_map).

## Calidad de imagen y sonido

- Rescalador (Ajustes): píxeles nítidos, suave, **nítido ×3** (recomendado, sin temblor de píxeles), bordes suavizados
  (Scale3x) y pantalla LCD con rejilla. «Escala entera» da píxeles perfectos; «Colores de la consola» apaga la saturación
  como la pantalla original.
- Sonido a 48 kHz con sobremuestreo ×8 y interpolación del sonido directo, que baja el aliasing unos 22 dB y suena más limpio.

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
| `Apu.java` | Sonido: 4 canales PSG + 2 canales de sonido directo (FIFO A/B con DMA), 48 kHz estéreo con sobremuestreo |
| `Scaler.java` | Rescaladores de imagen (×3 nítido, Scale3x, LCD) y corrección de color |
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
