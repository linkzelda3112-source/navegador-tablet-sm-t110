package com.libropdf;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

import java.util.Random;

/** El susurro de una hoja al pasar, generado a mano (ruido filtrado con envolvente): sin archivos de audio. */
public class PageSound {

    private static final int RATE = 22050;
    private AudioTrack track;

    public PageSound() {
        try {
            int n = (int) (RATE * 0.36f);
            short[] buf = new short[n];
            Random rnd = new Random(42);
            float lp = 0f, slow = 0f;
            for (int i = 0; i < n; i++) {
                float t = i / (float) n;
                float x = rnd.nextFloat() * 2f - 1f;
                lp += 0.40f * (x - lp);
                slow += 0.035f * (lp - slow);
                float band = lp - slow;
                float rustle = 0.55f + 0.45f * (float) Math.pow(Math.sin(2 * Math.PI * 6.5 * t), 2);
                float attack = Math.min(1f, t / 0.04f);
                float env = (float) Math.exp(-3.6f * t) * attack * rustle;
                buf[i] = (short) Math.max(-32767, Math.min(32767, (int) (band * env * 26000f)));
            }
            track = new AudioTrack(AudioManager.STREAM_MUSIC, RATE, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, n * 2, AudioTrack.MODE_STATIC);
            track.write(buf, 0, n);
        } catch (Throwable t) {
            track = null;
        }
    }

    public void play() {
        if (track == null) return;
        try {
            track.stop();
            track.reloadStaticData();
            track.play();
        } catch (Throwable ignored) {
        }
    }

    public void release() {
        if (track != null) {
            try {
                track.release();
            } catch (Throwable ignored) {
            }
            track = null;
        }
    }
}
