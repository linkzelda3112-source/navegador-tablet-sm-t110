package com.motor3d.demo;

import com.motor3d.engine.*;
import java.util.*;

/** El guerrero demonio vence a todos los enemigos y abre el cofre. */
class CoinScene extends Scene {
    private static final float HALF = 9, SLASH = 0.45f;
    private static final int ENEMIES = 8;

    private Node player, chest;
    private final List<Node> enemies = new ArrayList<>(), coins = new ArrayList<>();
    private final float[] coinVx = new float[12], coinVy = new float[12], coinVz = new float[12];
    private final Random random = new Random();
    private float time, walk, stride, attack, lid;
    private boolean opened;

    @Override public void init() {
        Mesh cube = Mesh.cube(), sphere = Mesh.sphere(14, 10);
        add(new Node(cube).at(0, -0.5f, 0).size(HALF * 2, 1, HALF * 2).color(0x5DAA55));
        for (int i = -8; i <= 8; i += 4) {
            add(new Node(model("models/arbol.obj")).at(i, 0, -HALF + 0.8f).size(3).onFloor());
            add(new Node(model("models/caja.obj")).at(i + 2, 0, -HALF + 2.5f).size(1.2f).onFloor());
        }
        player = add(new Node(model("models/demonio.obj")).size(2.6f));
        for (int i = 0; i < ENEMIES; i++) enemies.add(add(new Node(cube).color(0xE0453B)));
        chest = add(new Node(model("models/cofre.obj")).size(1.8f));
        for (int i = 0; i < coinVx.length; i++)
            coins.add(add(new Node(sphere).size(0.35f, 0.35f, 0.1f).color(0xFFD23F)));
        restart();
    }

    private void restart() {
        player.at(0, 0, 2).onFloor();
        player.ry = 180;
        attack = lid = 0;
        opened = false;
        chest.visible = false;
        chest.pose("tapa", 0, 0, 0);
        for (Node c : coins) c.visible = false;
        for (Node e : enemies) {
            e.visible = true;
            do {
                e.at(random.nextFloat() * 16 - 8, 0.5f, random.nextFloat() * 14 - 6);
            } while (distance(e) < 5);
        }
    }

    @Override public void update(float dt, Input in) {
        time += dt;
        boolean button = in.takeAction();
        float amount = Math.min(1, (float) Math.hypot(in.stickX, in.stickY));
        player.x = clamp(player.x + in.stickX * 5 * dt);
        player.z = clamp(player.z + in.stickY * 5 * dt);
        if (amount > 0.1f) player.ry = (float) Math.toDegrees(Math.atan2(in.stickX, in.stickY));
        if (button && attack <= 0 && !opened) attack = SLASH;
        attack = Math.max(0, attack - dt);
        animate(dt, amount);

        int left = 0;
        for (Node e : enemies) {
            if (!e.visible) continue;
            if (attack > 0 && attack < SLASH * 0.6f && distance(e) < 2.3f && inFront(e)) {
                e.visible = false;
                continue;
            }
            left++;
            float d = Math.max(distance(e), 0.001f);
            e.x += (player.x - e.x) / d * 1.3f * dt;
            e.z += (player.z - e.z) / d * 1.3f * dt;
            e.ry = time * 90;
            if (distance(e) < 0.7f) { restart(); return; }
        }

        if (left == 0 && !chest.visible) { // aparece el cofre lejos del jugador
            chest.visible = true;
            chest.at(0, 0, player.z > 0 ? -3 : 3).onFloor();
        }
        if (chest.visible) updateChest(dt, button);

        follow(player, 7, 9);
        hud = opened ? "¡Ganaste! Toca a la derecha para jugar otra vez"
            : chest.visible ? "¡Apareció el cofre! Ve a abrirlo"
            : "Enemigos: " + left;
    }

    /** Piernas, brazos, alas y cola. */
    private void animate(float dt, float amount) {
        walk += dt * 9 * amount;
        stride += (amount - stride) * Math.min(1, dt * 10);
        float step = (float) Math.sin(walk) * 38 * stride;
        float breathe = (float) Math.sin(time * 2.5f) * 3;
        player.pose("pierna_der", step, 0, 0);
        player.pose("pierna_izq", -step, 0, 0);
        player.pose("brazo_izq", step * 0.7f, 0, 4 + breathe);
        float arm = -step * 0.7f;
        if (attack > 0) { // levanta la espada y la baja de golpe
            float t = 1 - attack / SLASH;
            arm = t < 0.35f ? -140 * (t / 0.35f) : -140 + 150 * Math.min(1, (t - 0.35f) / 0.35f);
        }
        player.pose("brazo_der", arm, 0, -4 - breathe);
        float flap = (float) Math.sin(time * (3 + 6 * stride)) * 18;
        player.pose("ala_der", 0, -flap, 0);
        player.pose("ala_izq", 0, flap, 0);
        player.pose("cola", 0, (float) Math.sin(time * 3) * 22, 0);
        player.onFloor();
        player.y += Math.abs((float) Math.sin(walk)) * 0.08f * stride;
    }

    private void updateChest(float dt, boolean button) {
        if (!opened && distance(chest) < 1.5f) {
            opened = true;
            for (int i = 0; i < coins.size(); i++) {
                Node c = coins.get(i);
                c.at(chest.x, 1, chest.z);
                c.visible = true;
                double a = i * Math.PI * 2 / coins.size();
                coinVx[i] = (float) Math.cos(a) * 2;
                coinVz[i] = (float) Math.sin(a) * 2;
                coinVy[i] = 6 + random.nextFloat() * 3;
            }
        } else if (opened && button && lid >= 110) {
            restart();
            return;
        }
        if (!opened) return;
        lid = Math.min(110, lid + 180 * dt);
        chest.pose("tapa", -lid, 0, 0);
        for (int i = 0; i < coins.size(); i++) {
            Node c = coins.get(i);
            c.ry += 360 * dt;
            if (c.y <= 0.2f && coinVy[i] < 0) continue; // ya cayó
            coinVy[i] -= 14 * dt;
            c.x += coinVx[i] * dt;
            c.y += coinVy[i] * dt;
            c.z += coinVz[i] * dt;
        }
    }

    private float distance(Node n) { return (float) Math.hypot(n.x - player.x, n.z - player.z); }

    private boolean inFront(Node n) {
        double a = Math.toRadians(player.ry);
        return (n.x - player.x) * Math.sin(a) + (n.z - player.z) * Math.cos(a) > -0.3;
    }

    private static float clamp(float v) {
        return Math.max(-HALF + 0.5f, Math.min(HALF - 0.5f, v));
    }
}
