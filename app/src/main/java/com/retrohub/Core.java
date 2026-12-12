package com.retrohub;

import android.graphics.Bitmap;

/** Puente nativo hacia el anfitrion libretro (libretrohost.so) y el nucleo de cada consola. */
final class Core {
    static { System.loadLibrary("retrohost"); }

    static native boolean load(String core, String rom, String system, String saves);
    static native int run(int pad, short[] audio);
    static native int size();
    static native void draw(Bitmap target);
    static native double fps();
    static native double sampleRate();
    static native float aspect();
    static native void unload();
    static native void reset();
    static native String log();
    static native void option(String key, String value);
    static native void buffer(int occupancy, boolean underrun);
    static native boolean saveState(String path);
    static native boolean loadState(String path);
    static native boolean saveRam(String path);
    static native boolean loadRam(String path);

    // Botones: los mismos indices del joypad de libretro (valen para SNES y GBA)
    static final int B = 1, Y = 1 << 1, SELECT = 1 << 2, START = 1 << 3, UP = 1 << 4, DOWN = 1 << 5,
            LEFT = 1 << 6, RIGHT = 1 << 7, A = 1 << 8, X = 1 << 9, L = 1 << 10, R = 1 << 11;
    static final int DPAD = UP | DOWN | LEFT | RIGHT;
}
