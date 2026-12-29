package com.motor3d.engine;

import android.content.res.AssetManager;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

/** Hereda de esta clase para crear un juego: init() arma el mundo y update() lo mueve. */
public abstract class Scene {
    public final List<Node> nodes = new ArrayList<>();
    public float camX = 0, camY = 6, camZ = 10;          // posición de la cámara
    public float lookX, lookY, lookZ;                    // punto al que mira
    public float lightX = 0.4f, lightY = 1f, lightZ = 0.6f;
    public float skyR = 0.55f, skyG = 0.75f, skyB = 0.95f;
    public float fogNear = 18, fogFar = 45;
    public volatile String hud = "";
    public volatile String banner = "";                  // texto grande al centro
    public float sunR = 0.6f, sunG = 0.6f, sunB = 0.6f;
    public float ambientR = 0.4f, ambientG = 0.4f, ambientB = 0.4f;
    public volatile String[] buttons = {};               // botones a la derecha
    public final float[] bars = {-1, -1, -1};            // vida, energía, jefe (0..1; -1 oculta)
    public volatile int flash;                           // color ARGB que cubre la pantalla
    Sound sound;

    /** Reproduce assets/sounds/nombre.wav */
    public void play(String name) { if (sound != null) sound.play(name); }

    public boolean shadows = true;
    public float shadowArea = 14;                        // medio lado de la zona con sombras
    AssetManager assets;
    private final Map<String, Mesh[]> models = new HashMap<>();

    /** Modelo .obj de la carpeta assets, p. ej. model("models/arbol.obj"). */
    public Mesh[] model(String path) {
        Mesh[] m = models.get(path);
        if (m == null) {
            try { models.put(path, m = Models.load(assets, path)); }
            catch (IOException e) { throw new RuntimeException("No se pudo cargar " + path, e); }
        }
        return m;
    }

    /** Cámara que sigue a un objeto desde atrás y arriba. */
    public void follow(Node n, float height, float distance) {
        camX = lookX = n.x;
        camY = height;
        camZ = n.z + distance;
        lookZ = n.z;
    }

    public Node add(Node n) { nodes.add(n); return n; }

    public abstract void init();

    /** dt en segundos. */
    public abstract void update(float dt, Input input);
}
