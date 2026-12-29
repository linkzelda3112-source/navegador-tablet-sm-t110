# Motor 3D

Motor pequeño para juegos Android: Java + OpenGL ES 2.0, sin librerías. Android 4.2 en adelante.

## Crear un juego

1. Una clase que herede de `Scene`: `init()` arma el mundo, `update(dt, input)` lo mueve.
2. Una `Activity` que herede de `GameActivity` y devuelva esa escena.

Ejemplo completo: `app/src/main/java/com/motor3d/demo/CoinScene.java`.

## Qué incluye

- Mallas: cubo, esfera y modelos `.obj` (`Mesh.obj(getAssets().open("x.obj"))`, cargar antes en la Activity).
- Objetos con posición, rotación, tamaño y color; colisiones por cajas.
- Cámara libre, luz direccional y niebla.
- Joystick táctil, botón de acción y texto en pantalla.

## Aún no incluye

Texturas, sombras, sonido, animaciones de modelos ni física avanzada.
