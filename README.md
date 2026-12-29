# Hub de proyectos

Índice de todo lo que vive en este repo. Cada proyecto está en su propia rama.

## Base para juegos

| Proyecto | Rama | Qué es |
|---|---|---|
| Motor 3D | [`motor-3d`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/motor-3d) | OpenGL ES 2.0 sin librerías, con juego de prueba |

## Juegos

| Proyecto | Rama | Qué es |
|---|---|---|
| Sendero del Errante | [`main`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/main) | RPG roguelite por turnos |
| Anime Striker | [`anime-striker`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/anime-striker) | Fútbol estilo anime |
| Cartas Arcanas | [`cartas-arcanas`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/cartas-arcanas) | Cartas con QR |
| Circo Bermellón | [`circo-bermellon`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/circo-bermellon) | Vida artificial |
| Cubimundo | [`cubimundo`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/cubimundo) | 3D de bloques |
| Letras Mágicas | [`letras-magicas`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/letras-magicas) | Lectura y escritura |
| Mate Hub | [`mate-hub`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/mate-hub) | Minijuegos de matemáticas |
| Pulso Estelar | [`pulso-estelar`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/pulso-estelar) | Naves al ritmo de la música |
| Safari Foto | [`safari-foto`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/safari-foto) | Fotografía de criaturas en 3D |
| Sobrevive un año | [`sobrevive-un-ano`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/sobrevive-un-ano) | Horror analógico |
| Valle Radial | [`valle-radial`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/valle-radial) | Disparos con gravedad radial |
| Zombies Origins | [`zombies-origins`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/zombies-origins) | Zombis por rondas |

## Emuladores y lanzadores

| Proyecto | Rama | Qué es |
|---|---|---|
| GBA Hub | [`gba-hub`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/gba-hub) | Game Boy Advance |
| J2ME Play | [`j2me-play`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/j2me-play) | Juegos Java |
| KOF Hub | [`kof2002`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/kof2002) | KOF 2002 |
| Retro Hub | [`retro-hub`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/retro-hub) | Lanzador de juegos clásicos |
| Modo Juego | [`modo-juego`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/modo-juego) | Lanzador solo de juegos |
| Outbreak Hub | [`outbreak-hub`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/outbreak-hub) | Lanzador para Outbreak en emulador |

## Apps

| Proyecto | Rama | Qué es |
|---|---|---|
| Lumina | [`lumina`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/lumina) | Reproductor de música local |
| Lumina (respaldo) | [`lumina-wip`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/lumina-wip) | Versión intermedia 1.2.0 |
| Librero | [`lector-libros`](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/lector-libros) | Lector de PDF como libro |

## Cómo empezar un juego 3D nuevo

```
git switch -c mi-juego origin/motor-3d
```

1. Crear una `Scene` (`init` y `update`) junto a `CoinScene.java`.
2. Devolverla desde la `Activity`.
3. En `.github/workflows/build.yml`, cambiar la rama, el nombre del APK y la etiqueta del release.
4. Cambiar `applicationId` en `app/build.gradle` para que no reemplace a la demo.

La guía del motor está en el [README de motor-3d](https://github.com/linkzelda3112-source/navegador-tablet-sm-t110/tree/motor-3d#readme).
