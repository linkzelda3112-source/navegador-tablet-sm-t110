package com.kofhub;

import android.graphics.Bitmap;

/** Puente nativo hacia el nucleo FinalBurn Neo (libfbneo.so). */
final class Core {
    static { System.loadLibrary("kofhost"); }

    static native boolean load(String core, String rom, String system, String saves, String neoMode);
    static native int run(int p1, int p2, short[] audio);
    static native int size();
    static native void draw(Bitmap target);
    static native double fps();
    static native double sampleRate();
    static native float aspect();
    static native void unload();
    static native boolean saveState(String path);
    static native boolean loadState(String path);
    static native void setNetplay(boolean on);
    static native byte[] getState();
    static native boolean setState(byte[] state);

    // Bits segun la asignacion de FBNeo para Neo Geo
    static final int A = 1, COIN = 1 << 2, START = 1 << 3, UP = 1 << 4, DOWN = 1 << 5,
            LEFT = 1 << 6, RIGHT = 1 << 7, B = 1 << 8, C = 1 << 1, D = 1 << 9;
}
