package com.motor3d.demo;

import com.motor3d.engine.*;
import java.util.*;

/** Juego de prueba: junta las monedas y esquiva los bloques rojos. */
class CoinScene extends Scene {
    private static final float HALF = 9;
    private Node player;
    private final List<Node> coins = new ArrayList<>(), enemies = new ArrayList<>();
    private final Random random = new Random();
    private float speedY, time;
    private int score, record;

    @Override public void init() {
        Mesh cube = Mesh.cube(), sphere = Mesh.sphere(14, 10);
        add(new Node(cube).at(0, -0.5f, 0).size(HALF * 2, 1, HALF * 2).color(0x5DAA55));
        for (int i = -8; i <= 8; i += 4) {
            add(new Node(cube).at(i, 0.6f, -HALF - 0.5f).size(1.2f, 1.2f, 1).color(0x8A7A66));
            add(new Node(sphere).at(i, 1.8f, -HALF - 0.5f).size(1.6f, 1.6f, 1.6f).color(0x2F7D3A));
        }
        player = add(new Node(cube).color(0x3B6FE0));
        for (int i = 0; i < 6; i++) coins.add(add(new Node(sphere).size(0.7f, 0.7f, 0.2f).color(0xFFD23F)));
        for (int i = 0; i < 4; i++) enemies.add(add(new Node(cube).color(0xE0453B)));
        restart();
    }

    private void restart() {
        score = 0;
        player.at(0, 0.5f, 0);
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

        boolean jump = in.takeAction();
        if (jump && player.y <= 0.5f) speedY = 8;
        speedY -= 20 * dt;
        player.y += speedY * dt;
        if (player.y < 0.5f) { player.y = 0.5f; speedY = 0; }

        for (Node c : coins) {
            c.ry += 180 * dt;
            if (player.touches(c)) {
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
            if (player.touches(e)) { restart(); break; }
        }

        camX = player.x * 0.6f;
        camZ = player.z + 10;
        camY = 8;
        lookX = player.x * 0.6f;
        lookZ = player.z;
        hud = "Monedas: " + score + "   Récord: " + record;
    }

    private static float clamp(float v) {
        return Math.max(-HALF + 0.5f, Math.min(HALF - 0.5f, v));
    }
}
