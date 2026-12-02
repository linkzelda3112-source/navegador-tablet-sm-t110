package javax.microedition.media;

import com.j2meplay.rt.AudioPlayer;
import java.io.IOException;
import java.io.InputStream;

public final class Manager {
    public static final String TONE_DEVICE_LOCATOR = "device://tone";
    public static final String MIDI_DEVICE_LOCATOR = "device://midi";

    private Manager() {}

    public static Player createPlayer(String locator) throws IOException, MediaException {
        if (locator == null) throw new IllegalArgumentException();
        if (locator.startsWith("device://")) return new AudioPlayer(null, "audio/x-tone-seq");
        throw new MediaException("Localizador no soportado: " + locator);
    }

    public static Player createPlayer(InputStream stream, String type) throws IOException, MediaException {
        if (stream == null) throw new IllegalArgumentException();
        return new AudioPlayer(AudioPlayer.readAll(stream), type);
    }

    public static String[] getSupportedContentTypes(String protocol) {
        return new String[]{"audio/midi", "audio/x-midi", "audio/mid", "audio/wav", "audio/x-wav", "audio/mpeg",
                "audio/amr", "audio/aac", "audio/ogg"};
    }

    public static String[] getSupportedProtocols(String contentType) { return new String[]{"http", "https"}; }

    public static void playTone(int note, int duration, int volume) throws MediaException {
        if (note < 0 || note > 127) throw new IllegalArgumentException();
        AudioPlayer.playTone(note, duration, volume);
    }

    public static TimeBase getSystemTimeBase() {
        return new TimeBase() { public long getTime() { return System.nanoTime() / 1000L; } };
    }
}
