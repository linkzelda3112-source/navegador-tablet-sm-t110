package com.j2meplay.rt;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import javax.microedition.media.Control;
import javax.microedition.media.MediaException;
import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;
import javax.microedition.media.TimeBase;
import javax.microedition.media.control.ToneControl;
import javax.microedition.media.control.VolumeControl;

/** Reproductor MIDP sobre android.media.MediaPlayer. */
public final class AudioPlayer implements Player {
    private static final Set<AudioPlayer> live = new HashSet<AudioPlayer>();
    private static final AtomicInteger counter = new AtomicInteger();
    public static volatile boolean soundEnabled = true;

    private final byte[] data;
    private final String type;
    private File file;
    private MediaPlayer mp;
    private int state = UNREALIZED;
    private int loops = 1;
    private int remaining;
    private boolean resumeAfterPause;
    private int level = 100;
    private boolean muted;
    private final ArrayList<PlayerListener> listeners = new ArrayList<PlayerListener>();

    private final VolumeControl volume = new VolumeControl() {
        public void setMute(boolean m) { muted = m; applyVolume(); }
        public boolean isMuted() { return muted; }
        public int setLevel(int l) { level = Math.max(0, Math.min(100, l)); applyVolume(); return level; }
        public int getLevel() { return level; }
    };
    private final ToneControl tone = new ToneControl() {
        public void setSequence(byte[] sequence) { /* secuencias de tonos no soportadas */ }
    };

    public AudioPlayer(byte[] data, String type) {
        this.data = data;
        this.type = type == null ? "audio/midi" : type;
        synchronized (live) { live.add(this); }
    }

    public static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(8192);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        return bos.toByteArray();
    }

    private static String extension(byte[] d, String type) {
        if (d != null && d.length > 4) {
            if (d[0] == 'M' && d[1] == 'T' && d[2] == 'h' && d[3] == 'd') return ".mid";
            if (d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F') return ".wav";
            if (d[0] == '#' && d[1] == '!' && d[2] == 'A' && d[3] == 'M') return ".amr";
            if (d[0] == 'O' && d[1] == 'g' && d[2] == 'g' && d[3] == 'S') return ".ogg";
            if (d[0] == 'I' && d[1] == 'D' && d[2] == '3') return ".mp3";
            if ((d[0] & 0xFF) == 0xFF && (d[1] & 0xE0) == 0xE0) return ".mp3";
        }
        String t = type.toLowerCase();
        if (t.contains("mid")) return ".mid";
        if (t.contains("wav")) return ".wav";
        if (t.contains("mpeg") || t.contains("mp3")) return ".mp3";
        if (t.contains("amr")) return ".amr";
        if (t.contains("aac")) return ".aac";
        if (t.contains("ogg")) return ".ogg";
        return ".bin";
    }

    private void applyVolume() {
        MediaPlayer m = mp;
        if (m == null) return;
        float v = (muted || !soundEnabled) ? 0f : level / 100f;
        try { m.setVolume(v, v); } catch (Throwable ignored) {}
    }

    private void fire(String event) {
        ArrayList<PlayerListener> copy;
        synchronized (listeners) { copy = new ArrayList<PlayerListener>(listeners); }
        for (PlayerListener l : copy) {
            try { l.playerUpdate(this, event, null); } catch (Throwable t) { GameLog.error("playerUpdate", t); }
        }
    }

    public synchronized void realize() throws MediaException {
        if (state == CLOSED) throw new IllegalStateException();
        if (state >= REALIZED) return;
        if (data == null) { state = REALIZED; return; }
        try {
            File dir = new File(RuntimeEnv.dataDir, "audio");
            dir.mkdirs();
            file = new File(dir, "snd" + counter.incrementAndGet() + extension(data, type));
            FileOutputStream out = new FileOutputStream(file);
            try { out.write(data); } finally { out.close(); }
            state = REALIZED;
        } catch (IOException e) {
            throw new MediaException("No se pudo preparar el audio: " + e);
        }
    }

    public synchronized void prefetch() throws MediaException {
        if (state == CLOSED) throw new IllegalStateException();
        if (state >= PREFETCHED) return;
        realize();
        if (data == null) { state = PREFETCHED; return; }
        try {
            MediaPlayer m = new MediaPlayer();
            m.setAudioStreamType(AudioManager.STREAM_MUSIC);
            m.setDataSource(file.getAbsolutePath());
            m.prepare();
            m.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer p) { onComplete(); }
            });
            mp = m;
            applyVolume();
            state = PREFETCHED;
        } catch (Throwable t) {
            GameLog.error("MediaPlayer no pudo abrir el audio (" + type + ")", t);
            throw new MediaException("Formato de audio no soportado: " + t);
        }
    }

    private synchronized void onComplete() {
        if (state != STARTED || mp == null) return;
        if (loops == -1 || remaining > 1) {
            if (loops != -1) remaining--;
            try { mp.seekTo(0); mp.start(); } catch (Throwable ignored) {}
            return;
        }
        state = PREFETCHED;
        fire(PlayerListener.END_OF_MEDIA);
    }

    public synchronized void start() throws MediaException {
        if (state == CLOSED) throw new IllegalStateException();
        if (state == STARTED) return;
        prefetch();
        if (mp != null) {
            remaining = loops;
            applyVolume();
            try { mp.start(); } catch (Throwable t) { throw new MediaException("No se pudo reproducir: " + t); }
        }
        state = STARTED;
        fire(PlayerListener.STARTED);
    }

    public synchronized void stop() throws MediaException {
        if (state == CLOSED) throw new IllegalStateException();
        if (state != STARTED) return;
        try { if (mp != null && mp.isPlaying()) mp.pause(); } catch (Throwable ignored) {}
        state = PREFETCHED;
        fire(PlayerListener.STOPPED);
    }

    public synchronized void deallocate() {
        if (state == CLOSED) return;
        try { if (state == STARTED) stop(); } catch (MediaException ignored) {}
        releasePlayer();
        if (state > REALIZED) state = REALIZED;
    }

    private void releasePlayer() {
        if (mp != null) {
            try { mp.release(); } catch (Throwable ignored) {}
            mp = null;
        }
    }

    public synchronized void close() {
        if (state == CLOSED) return;
        releasePlayer();
        if (file != null) { file.delete(); file = null; }
        state = CLOSED;
        synchronized (live) { live.remove(this); }
        fire(PlayerListener.CLOSED);
    }

    public synchronized long setMediaTime(long now) throws MediaException {
        if (mp != null) try { mp.seekTo((int) (now / 1000)); } catch (Throwable ignored) {}
        return now;
    }

    public synchronized long getMediaTime() {
        try { if (mp != null) return mp.getCurrentPosition() * 1000L; } catch (Throwable ignored) {}
        return TIME_UNKNOWN;
    }

    public synchronized int getState() { return state; }

    public synchronized long getDuration() {
        try { if (mp != null) return mp.getDuration() * 1000L; } catch (Throwable ignored) {}
        return TIME_UNKNOWN;
    }

    public String getContentType() { return type; }

    public synchronized void setLoopCount(int count) {
        if (count == 0) throw new IllegalArgumentException();
        loops = count;
        remaining = count;
    }

    public void addPlayerListener(PlayerListener l) { if (l != null) synchronized (listeners) { listeners.add(l); } }
    public void removePlayerListener(PlayerListener l) { synchronized (listeners) { listeners.remove(l); } }
    public void setTimeBase(TimeBase master) throws MediaException {}
    public TimeBase getTimeBase() { return javax.microedition.media.Manager.getSystemTimeBase(); }

    public Control[] getControls() { return new Control[]{volume, tone}; }

    public Control getControl(String controlType) {
        if (controlType == null) return null;
        if (controlType.endsWith("VolumeControl")) return volume;
        if (controlType.endsWith("ToneControl")) return tone;
        return null;
    }

    // ------------------------------------------------------------ ciclo de vida global

    public static void pauseAll() {
        ArrayList<AudioPlayer> copy;
        synchronized (live) { copy = new ArrayList<AudioPlayer>(live); }
        for (AudioPlayer p : copy) {
            synchronized (p) {
                try {
                    if (p.state == STARTED && p.mp != null && p.mp.isPlaying()) { p.mp.pause(); p.resumeAfterPause = true; }
                } catch (Throwable ignored) {}
            }
        }
    }

    public static void resumeAll() {
        ArrayList<AudioPlayer> copy;
        synchronized (live) { copy = new ArrayList<AudioPlayer>(live); }
        for (AudioPlayer p : copy) {
            synchronized (p) {
                try { if (p.resumeAfterPause && p.mp != null) p.mp.start(); } catch (Throwable ignored) {}
                p.resumeAfterPause = false;
            }
        }
    }

    public static void applySoundSetting(boolean enabled) {
        soundEnabled = enabled;
        ArrayList<AudioPlayer> copy;
        synchronized (live) { copy = new ArrayList<AudioPlayer>(live); }
        for (AudioPlayer p : copy) p.applyVolume();
    }

    public static void releaseAll() {
        ArrayList<AudioPlayer> copy;
        synchronized (live) { copy = new ArrayList<AudioPlayer>(live); }
        for (AudioPlayer p : copy) p.close();
    }

    // ------------------------------------------------------------ tonos

    public static void playTone(final int note, final int durationMs, final int volumePct) {
        if (!soundEnabled || durationMs <= 0) return;
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    int rate = 22050;
                    int n = Math.min(durationMs, 5000) * rate / 1000;
                    short[] pcm = new short[n];
                    double freq = 440.0 * Math.pow(2.0, (note - 69) / 12.0);
                    double amp = 32767.0 * Math.max(0, Math.min(100, volumePct)) / 100.0 * 0.6;
                    for (int i = 0; i < n; i++) pcm[i] = (short) (Math.sin(2 * Math.PI * freq * i / rate) * amp);
                    AudioTrack track = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
                            AudioFormat.ENCODING_PCM_16BIT, n * 2, AudioTrack.MODE_STATIC);
                    track.write(pcm, 0, n);
                    track.play();
                    Thread.sleep(durationMs + 50);
                    track.release();
                } catch (Throwable ignored) {}
            }
        }, "tone");
        t.setDaemon(true);
        t.start();
    }
}
