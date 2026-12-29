package com.motor3d.engine;

import java.util.ArrayList;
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

    public Node add(Node n) { nodes.add(n); return n; }

    public abstract void init();

    /** dt en segundos. */
    public abstract void update(float dt, Input input);
}
