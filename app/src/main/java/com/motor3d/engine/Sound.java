package com.motor3d.engine;

import android.content.res.AssetManager;
import android.media.AudioManager;
import android.media.SoundPool;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Efectos cortos de la carpeta assets/sounds. */
@SuppressWarnings("deprecation")
class Sound {
    final SoundPool pool = new SoundPool(8, AudioManager.STREAM_MUSIC, 0);
    private final Map<String, Integer> ids = new HashMap<>();

    Sound(AssetManager assets) {
        try {
            String[] files = assets.list("sounds");
            if (files != null)
                for (String f : files)
                    ids.put(f.replace(".wav", ""), pool.load(assets.openFd("sounds/" + f), 1));
        } catch (IOException e) {
            throw new RuntimeException("No se pudieron cargar los sonidos", e);
        }
    }

    void play(String name) {
        Integer id = ids.get(name);
        if (id != null) pool.play(id, 1, 1, 1, 0, 1);
    }
}
