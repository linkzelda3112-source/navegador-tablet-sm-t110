package com.cubimundo;

/** Lo que el dedo pide; lo escribe la pantalla y lo lee el hilo de dibujo. */
final class Input {
    volatile float stickX, stickY;      // -1..1, stickY positivo = adelante
    volatile float camYaw = (float) Math.PI, camPitch = 0.42f;
    volatile boolean jumpHeld, jumpTap;
    volatile int place, remove;         // contadores de toques
    volatile int color;
}
