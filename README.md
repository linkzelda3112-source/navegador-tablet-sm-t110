# Motor 3D

Motor pequeño para juegos Android: Java + OpenGL ES 2.0, sin librerías. Android 4.2 en adelante.

## Crear un juego

1. Una clase que herede de `Scene`: `init()` arma el mundo, `update(dt, input)` lo mueve.
2. Una `Activity` que herede de `GameActivity` y devuelva esa escena.

Ejemplo completo: `app/src/main/java/com/motor3d/demo/DuelScene.java`.

## Agregar tus modelos

Copia el `.obj`, su `.mtl` y sus imágenes a `app/src/main/assets/models/` y escribe en `init()`:

```java
add(new Node(model("models/casa.obj")).at(2, 0, -3).size(4).onFloor());
```

`size(4)` hace que su lado mayor mida 4 unidades, sin importar la escala original.

## Protagonista

`models/demonio.obj` (guerrero demonio con espada y escudo) se genera con `python3 tools/demonio.py`.

## Animar piezas

En el `.obj` cada grupo `o nombre` es una pieza y la línea `#pivot nombre x y z` marca su articulación.
En `update()`: `player.pose("pierna_izq", 30, 0, 0);`

## Qué incluye

- Modelos `.obj` con colores, materiales e imágenes; cubo y esfera.
- Sombras reales (`shadows = false` para apagarlas en equipos lentos), luz y niebla.
- Posición, rotación, tamaño, color, colisiones por cajas y cámara que sigue.
- Joystick, hasta 3 botones, barras, texto y destellos en pantalla.
- Efectos de luz (`additive`) y sonidos de `assets/sounds`.

## Aún no incluye

Música, animaciones importadas con huesos, formatos `.glb`/`.fbx` ni física avanzada.
