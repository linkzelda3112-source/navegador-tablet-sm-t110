package com.motor3d.demo;

import com.motor3d.engine.*;
import java.util.*;

/** Juego de prueba: el guerrero demonio junta monedas y destruye bloques con su espada. */
class CoinScene extends Scene {
    private static final float HALF = 9;
    private Node player;
    private final List<Node> coins = new ArrayList<>(), enemies = new ArrayList<>();
    private final Random random = new Random();
    private float attack, time;     // attack: segundos que le quedan al giro
    private int score, record;

    @Override public void init() {
        Mesh cube = Mesh.cube(), sphere = Mesh.sphere(14, 10);
        add(new Node(cube).at(0, -0.5f, 0).size(HALF * 2, 1, HALF * 2).color(0x5DAA55));
        // Modelos de assets/models: árboles (.obj + .mtl) y cajas con textura
        for (int i = -8; i <= 8; i += 4) {
            add(new Node(model("models/arbol.obj")).at(i, 0, -HALF + 0.8f).size(3).onFloor());
            add(new Node(model("models/caja.obj")).at(i + 2, 0, -HALF + 2.5f).size(1.2f).onFloor());
        }
        player = add(new Node(model("models/demonio.obj")).size(2.6f).onFloor());
        for (int i = 0; i < 6; i++) coins.add(add(new Node(sphere).size(0.7f, 0.7f, 0.2f).color(0xFFD23F)));
        for (int i = 0; i < 4; i++) enemies.add(add(new Node(cube).color(0xE0453B)));
        restart();
    }

    private void restart() {
        score = 0;
        player.at(0, 0, 0).onFloor();
        attack = 0;
        for (Node c : coins) place(c, 0.6f);
        for (Node e : enemies) place(e, 0.5f);
    }

    /** Lugar al azar, lejos del jugador. */
    private void place(Node n, float height) {
        do {
            n.at(random.nextFloat() * 16 - 8, height, random.nextFloat() * 16 - 8);
        } while (Math.hypot(n.x - player.x, n.z - player.z) < 4);
    }

    @Override public void update(float dt, Input in) {
        time += dt;
        player.x = clamp(player.x + in.stickX * 6 * dt);
        player.z = clamp(player.z + in.stickY * 6 * dt);
        if (Math.abs(in.stickX) + Math.abs(in.stickY) > 0.1f)
            player.ry = (float) Math.toDegrees(Math.atan2(in.stickX, in.stickY));

        if (in.takeAction() && attack <= 0) attack = 0.4f;
        if (attack > 0) {
            attack -= dt;
            player.ry += 900 * dt; // una vuelta completa dando espadazos
        }

        for (Node c : coins) {
            c.ry += 180 * dt;
            if (near(c, 0.9f)) {
                record = Math.max(record, ++score);
                place(c, 0.6f);
            }
        }
        for (Node e : enemies) {
            float dx = player.x - e.x, dz = player.z - e.z;
            float d = (float) Math.max(Math.hypot(dx, dz), 0.001);
            float speed = 1.2f + Math.min(score * 0.08f, 2.5f);
            e.x += dx / d * speed * dt;
            e.z += dz / d * speed * dt;
            e.ry = time * 90;
            if (attack > 0 && near(e, 1.8f)) {
                record = Math.max(record, ++score);
                place(e, 0.5f);
            } else if (near(e, 0.8f)) { restart(); break; }
        }

        follow(player, 8, 10);
        hud = "Puntos: " + score + "   Récord: " + record;
    }

    private boolean near(Node n, float distance) {
        return Math.hypot(n.x - player.x, n.z - player.z) < distance;
    }

    private static float clamp(float v) {
        return Math.max(-HALF + 0.5f, Math.min(HALF - 0.5f, v));
    }
}
