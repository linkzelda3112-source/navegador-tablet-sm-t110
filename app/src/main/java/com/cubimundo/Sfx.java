package com.cubimundo;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

/** Sonidos cortos generados por código. */
final class Sfx {
    private static final int RATE = 22050;
    private final AudioTrack jump, coin, check, hurt, win, block;

    Sfx() {
        jump = make(0.12f, 300, 620);
        coin = make(0.07f, 988, 988, 1319, 1319);
        check = make(0.12f, 523, 523, 659, 659);
        hurt = make(0.30f, 330, 110);
        win = make(0.16f, 523, 523, 659, 659, 784, 784, 1047, 1047);
        block = make(0.06f, 220, 180);
    }

    /** Cada par de frecuencias es un barrido de la duración dada. */
    private static AudioTrack make(float secs, int... f) {
        try {
            int len = (int) (secs * RATE);
            short[] d = new short[len * f.length / 2];
            double phase = 0;
            for (int k = 0; k < f.length / 2; k++)
                for (int i = 0; i < len; i++) {
                    float t = i / (float) len;
                    phase += 2 * Math.PI * (f[k * 2] + (f[k * 2 + 1] - f[k * 2]) * t) / RATE;
                    d[k * len + i] = (short) ((Math.sin(phase) > 0 ? 3500 : -3500) * (1 - t * 0.8f));
                }
            AudioTrack a = new AudioTrack(AudioManager.STREAM_MUSIC, RATE, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, d.length * 2, AudioTrack.MODE_STATIC);
            a.write(d, 0, d.length);
            return a;
        } catch (RuntimeException e) {
            return null;            // sin sonido antes que cerrar el juego
        }
    }

    private static void play(AudioTrack a) {
        if (a == null || a.getState() != AudioTrack.STATE_INITIALIZED) return;
        a.stop();
        a.reloadStaticData();
        a.play();
    }

    void events(int e) {
        if ((e & Game.EV_WIN) != 0) play(win);
        else if ((e & Game.EV_HURT) != 0) play(hurt);
        else if ((e & Game.EV_CHECK) != 0) play(check);
        else if ((e & Game.EV_COIN) != 0) play(coin);
        if ((e & Game.EV_JUMP) != 0) play(jump);
        if ((e & Game.EV_BLOCK) != 0) play(block);
    }

    void release() {
        for (AudioTrack a : new AudioTrack[]{jump, coin, check, hurt, win, block})
            if (a != null) a.release();
    }
}
