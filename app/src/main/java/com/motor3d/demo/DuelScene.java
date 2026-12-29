package com.motor3d.demo;

import com.motor3d.engine.*;
import java.util.*;

/** Duelo nocturno: estelas de fuego contra energía azul. */
class DuelScene extends Scene {
    private static final float HALF = 9;
    private static final float[] COMBO = {0.28f, 0.28f, 0.5f};
    private static final int MINIONS = 4;

    private class Foe {
        Node body;
        float hp, max, wait, hurt, windup, rush, dx, dz, r, g, b;
        boolean boss;
    }

    private final List<Foe> foes = new ArrayList<>();
    private final Random random = new Random();
    private final Node[] orbs = new Node[10];
    private final float[] orbX = new float[10], orbZ = new float[10];
    private Node player, chest;
    private Effects fx;

    private float time, walk, stride, attack, dash, cooldown, special, invulnerable;
    private float hp, energy, hitStop, shake, zoom, lid, message, dashX, dashZ;
    private int step;          // golpe del combo
    private int phase;         // 0 esbirros, 1 jefe, 2 cofre, 3 victoria, 4 derrota
    private boolean struck, queued;

    @Override public void init() {
        // noche azul con luz cálida
        skyR = 0.04f; skyG = 0.05f; skyB = 0.12f;
        sunR = 0.75f; sunG = 0.6f; sunB = 0.5f;
        ambientR = 0.32f; ambientG = 0.34f; ambientB = 0.55f;
        fogNear = 14; fogFar = 34;
        Mesh cube = Mesh.cube(), ball = Mesh.sphere(12, 8);
        add(new Node(cube).at(0, -0.5f, 0).size(HALF * 2 + 6, 1, HALF * 2 + 6).color(0x4A5260));
        for (int i = -8; i <= 8; i += 4) {
            add(new Node(model("models/arbol.obj")).at(i, 0, -HALF).size(4).onFloor());
            Node lamp = add(new Node(ball).at(i + 2, 1.3f, -HALF + 1).size(0.5f).color(0xFF8A2A));
            lamp.additive = true;
            add(new Node(cube).at(i + 2, 0.55f, -HALF + 1).size(0.25f, 1.1f, 0.25f).color(0x55555F));
        }
        player = add(new Node(model("models/demonio.obj")).size(2.6f));
        for (int i = 0; i <= MINIONS; i++) {
            Foe f = new Foe();
            f.boss = i == MINIONS;
            f.body = add(new Node(model("models/demonio.obj")).size(f.boss ? 3.6f : 1.8f));
            foes.add(f);
        }
        chest = add(new Node(model("models/cofre.obj")).size(1.8f));
        for (int i = 0; i < orbs.length; i++) {
            orbs[i] = add(new Node(ball).size(0.6f).color(0x2FA8FF));
            orbs[i].additive = true;
        }
        fx = new Effects(this);
        buttons = new String[]{"ATACAR", "DASH", "FUEGO"};
        restart();
    }

    private void restart() {
        player.at(0, 0, 4).onFloor();
        player.ry = 180;
        player.rx = 0;
        hp = 100;
        energy = 30;
        phase = 0;
        attack = dash = cooldown = special = invulnerable = hitStop = shake = zoom = lid = 0;
        step = 0;
        queued = false;
        chest.visible = false;
        chest.pose("tapa", 0, 0, 0);
        for (Node o : orbs) o.visible = false;
        for (int i = 0; i < foes.size(); i++) {
            Foe f = foes.get(i);
            f.hp = f.max = f.boss ? 300 : 40;
            f.r = f.boss ? 0.35f : 0.55f; f.g = f.boss ? 0.8f : 0.45f; f.b = f.boss ? 2.2f : 0.9f;
            f.hurt = f.windup = f.rush = 0;
            f.wait = 1 + i * 0.6f;
            f.body.visible = !f.boss;
            f.body.at((i - 1.5f) * 4, 0, f.boss ? -5 : -3 - (i % 2) * 2).onFloor();
        }
        say("¡Derrota a los demonios!");
    }

    private void say(String text) { banner = text; message = 2; }

    @Override public void update(float dt, Input in) {
        time += dt;
        boolean hit = in.take(0), evade = in.take(1), fire = in.take(2);
        if (message > 0 && (message -= dt) <= 0 && phase < 3) banner = "";
        shake = Math.max(0, shake - dt * 2.5f);
        zoom = Math.max(0, zoom - dt);
        flash = fade(flash, dt);

        if (hitStop > 0) { // la pantalla se congela un instante al conectar un golpe
            hitStop -= dt;
            if (hit) queued = true;
            if (evade) startDash(in);
            camera();
            return;
        }
        float slow = special > 0.35f ? 0.25f : 1;   // cámara lenta al cargar el fuego
        fx.update(dt * (special > 0.35f ? 0.6f : 1));

        if (phase < 3) movePlayer(dt, in, hit || queued, evade, fire);
        else if (hit && (phase == 4 || lid >= 110)) restart();

        if (phase < 2) {
            int alive = 0;
            for (Foe f : foes) if (f.body.visible) { updateFoe(f, dt * slow); alive++; }
            updateOrbs(dt * slow);
            if (alive == 0 && phase == 0) startBoss();
            else if (alive == 0 && phase == 1) {
                phase = 2;
                for (Node o : orbs) o.visible = false;
                chest.visible = true;
                chest.at(0, 0, player.z > 0 ? -3 : 3).onFloor();
                say("¡Victoria! Abre el cofre");
            }
        }
        if (phase == 2 && distance(chest) < 1.6f) {
            phase = 3;
            banner = "¡Ganaste! Toca ATACAR para repetir";
            play("energia");
        }
        if (phase == 3) {
            lid = Math.min(110, lid + 150 * dt);
            chest.pose("tapa", -lid, 0, 0);
            fx.spawn(chest.x + fx.around() * 0.5f, 0.8f, chest.z, fx.around(), 3, fx.around(), 0.25f, 0.8f, 0xFFD23F);
        }
        if (random.nextFloat() < dt * 12) // brasas en el aire
            fx.spawn(player.x + fx.around() * 8, 0.1f, player.z + fx.around() * 6,
                fx.around() * 0.3f, 1.2f, fx.around() * 0.3f, 0.09f, 2, 0xFF6A1A);

        bars[0] = hp / 100;
        bars[1] = energy / 100;
        Foe boss = foes.get(MINIONS);
        bars[2] = phase == 1 ? boss.hp / boss.max : -1;
        hud = energy >= 100 ? "¡FUEGO listo!" : "";
        camera();
    }

    private static int fade(int color, float dt) {
        int a = Math.max(0, (color >>> 24) - (int) (500 * dt) - 1);
        return (a << 24) | (color & 0xFFFFFF);
    }

    // ---- jugador ----

    private void startDash(Input in) {
        if (cooldown > 0 || special > 0 || phase >= 3) return;
        queued = false;
        float len = (float) Math.hypot(in.stickX, in.stickY);
        double a = Math.toRadians(player.ry);
        dashX = len > 0.2f ? in.stickX / len : (float) Math.sin(a);
        dashZ = len > 0.2f ? in.stickY / len : (float) Math.cos(a);
        dash = 0.18f;
        cooldown = 0.55f;
        invulnerable = Math.max(invulnerable, 0.35f);
        attack = 0;
        play("tajo");
    }

    private void movePlayer(float dt, Input in, boolean hit, boolean evade, boolean fire) {
        cooldown -= dt;
        invulnerable -= dt;
        if (evade) startDash(in);
        float amount = Math.min(1, (float) Math.hypot(in.stickX, in.stickY));

        if (fire && energy >= 100 && special <= 0) {
            special = 0.9f;
            energy = 0;
            invulnerable = 1.4f;
            attack = dash = 0;
            zoom = 1.1f;
            flash = 0x88FF6A00;
            say("¡LLAMA DEL INFIERNO!");
            play("energia");
        }

        if (special > 0) {
            float before = special;
            special -= dt;
            for (int i = 0; i < 4; i++) {
                double a = time * 14 + i * Math.PI / 2;
                fx.spawn(player.x + (float) Math.cos(a) * special * 2, 0.3f, player.z + (float) Math.sin(a) * special * 2,
                    0, 3, 0, 0.45f, 0.4f, i % 2 == 0 ? 0xFF4A08 : 0xFFB020);
            }
            if (before > 0.35f && special <= 0.35f) explode();
        } else if (dash > 0) {
            dash -= dt;
            player.x += dashX * 22 * dt;
            player.z += dashZ * 22 * dt;
            for (int i = 0; i < 3; i++)
                fx.spawn(player.x + fx.around() * 0.3f, 0.4f + random.nextFloat() * 1.6f, player.z + fx.around() * 0.3f,
                    0, 0.8f, 0, 0.5f, 0.3f, 0xFF5A0A);
        } else {
            if (hit) {
                if (attack <= 0) { swing(attack < -0.35f ? 0 : step); queued = false; }
                else queued = true;
            }
            float speed = attack > 0 ? 1.2f : 6;
            player.x += in.stickX * speed * dt;
            player.z += in.stickY * speed * dt;
            if (attack <= 0 && amount > 0.1f) player.ry = (float) Math.toDegrees(Math.atan2(in.stickX, in.stickY));
        }
        player.x = clamp(player.x);
        player.z = clamp(player.z);

        float before = attack;
        attack -= dt;
        if (before > 0) {
            float t = 1 - Math.max(0, attack) / COMBO[step];
            trail(t);
            if (!struck && t >= 0.45f) strike();
            if (attack <= 0) step = (step + 1) % 3;
        }
        animate(dt, amount);
    }

    /** Inicia un golpe del combo mirando al enemigo más cercano. */
    private void swing(int which) {
        step = which;
        attack = COMBO[step];
        struck = false;
        Node target = null;
        float best = 4.5f;
        for (Foe f : foes)
            if (f.body.visible && distance(f.body) < best) { best = distance(f.body); target = f.body; }
        if (target != null) {
            player.ry = (float) Math.toDegrees(Math.atan2(target.x - player.x, target.z - player.z));
            float lunge = Math.max(0, Math.min(best - 1.4f, 1.4f)); // acercarse de un salto
            if (best < 0.01f) best = 1; // encima del enemigo: evita dividir entre cero
            player.x += (target.x - player.x) / best * lunge;
            player.z += (target.z - player.z) / best * lunge;
        }
        play("tajo");
    }

    /** Arco de llamas que sigue a la espada. */
    private void trail(float t) {
        if (t < 0.25f || t > 0.75f) return;
        float k = (t - 0.25f) / 0.5f;
        float sweep = step == 1 ? 80 - 160 * k : -80 + 160 * k;
        float reach = step == 2 ? 2.4f : 1.8f;
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(player.ry + sweep + i * (step == 1 ? 7 : -7));
            float y = step == 2 ? 2.8f - 2.4f * k : 1.2f;
            float d = reach - i * 0.12f;
            fx.spawn(player.x + (float) Math.sin(a) * d, y, player.z + (float) Math.cos(a) * d,
                0, 0.6f, 0, step == 2 ? 0.6f : 0.4f, 0.22f, i == 0 ? 0xFFD060 : 0xFF5A0A);
        }
    }

    private void strike() {
        struck = true;
        float reach = step == 2 ? 3 : 2.3f, damage = step == 2 ? 26 : 12;
        double a = Math.toRadians(player.ry);
        for (Foe f : foes) {
            if (!f.body.visible) continue;
            float dx = f.body.x - player.x, dz = f.body.z - player.z, d = distance(f.body);
            if (d > reach + (f.boss ? 0.7f : 0) || dx * Math.sin(a) + dz * Math.cos(a) < -0.3) continue;
            damage(f, damage, step == 2 ? 1.6f : 0.5f);
            energy = Math.min(100, energy + 9);
            hitStop = step == 2 ? 0.12f : 0.06f;
            shake = step == 2 ? 0.45f : 0.2f;
        }
    }

    private void explode() {
        flash = 0xCCFFC860;
        shake = 1;
        play("fuego");
        fx.burst(player.x, 1, player.z, 80, 11, 0.9f, 0xFF4A08);
        fx.burst(player.x, 1.4f, player.z, 30, 6, 0.8f, 0xFFC040);
        for (Foe f : foes)
            if (f.body.visible && distance(f.body) < 5.5f) damage(f, 110, 2.5f);
    }

    private void damage(Foe f, float amount, float push) {
        f.hp -= amount;
        f.hurt = 0.12f;
        float d = Math.max(distance(f.body), 0.001f);
        if (f.boss) push *= 0.4f;
        else f.windup = 0;
        f.body.x = clamp(f.body.x + (f.body.x - player.x) / d * push);
        f.body.z = clamp(f.body.z + (f.body.z - player.z) / d * push);
        play("golpe");
        fx.burst(f.body.x, 1.2f, f.body.z, 10, 5, 0.3f, 0xFFA020);
        if (f.hp <= 0) {
            f.body.visible = false;
            fx.burst(f.body.x, 1, f.body.z, f.boss ? 60 : 20, 7, 0.6f, 0x3F8CFF);
            if (f.boss) { flash = 0xBBFFFFFF; shake = 1; hitStop = 0.35f; play("fuego"); }
        }
    }

    private void hurtPlayer(float amount) {
        if (invulnerable > 0 || phase >= 3) return;
        hp -= amount;
        invulnerable = 0.8f;
        shake = 0.5f;
        flash = 0x88FF1020;
        play("golpe");
        fx.burst(player.x, 1.2f, player.z, 14, 5, 0.3f, 0x3F8CFF);
        if (hp <= 0) {
            hp = 0;
            phase = 4;
            banner = "Has caído. Toca ATACAR para reintentar";
            player.rx = -80;
            player.y = 0.4f;
        }
    }

    // ---- enemigos ----

    private void startBoss() {
        phase = 1;
        Foe f = foes.get(MINIONS);
        f.body.visible = true;
        f.body.at(0, 0, player.z > 0 ? -5 : 5).onFloor();
        f.wait = 1.6f;
        fx.burst(f.body.x, 1.5f, f.body.z, 60, 8, 0.7f, 0x2FA8FF);
        flash = 0x992060FF;
        shake = 0.8f;
        zoom = 1.2f;
        say("EL DEMONIO AZUL");
        play("fuego");
    }

    private void updateFoe(Foe f, float dt) {
        Node n = f.body;
        float d = Math.max(distance(n), 0.001f);
        float dx = (player.x - n.x) / d, dz = (player.z - n.z) / d;
        f.hurt -= dt;
        f.wait -= dt;
        float move = 0, raise = 0;

        if (f.rush > 0) { // embestida
            f.rush -= dt;
            n.x = clamp(n.x + f.dx * 17 * dt);
            n.z = clamp(n.z + f.dz * 17 * dt);
            fx.spawn(n.x, 1.3f, n.z, 0, 0.5f, 0, 0.9f, 0.3f, 0x2F8CFF);
            if (distance(n) < 1.5f) hurtPlayer(18);
        } else if (f.windup > 0) { // aviso antes de atacar
            f.windup -= dt;
            raise = -130;
            fx.spawn(n.x + fx.around(), 0.2f, n.z + fx.around(), 0, 3, 0, f.boss ? 0.35f : 0.2f, 0.3f, 0x49C8FF);
            if (f.windup <= 0) {
                if (f.boss) bossAttack(f, dx, dz);
                else if (d < 2) hurtPlayer(8);
                f.wait = f.boss ? (f.hp < f.max / 2 ? 0.8f : 1.4f) : 1.6f;
            }
        } else {
            n.ry = (float) Math.toDegrees(Math.atan2(dx, dz));
            float reach = f.boss ? 2.2f : 1.3f;
            if (d > reach && f.hurt <= 0) {
                move = 1;
                float speed = f.boss ? 2.2f : 1.9f;
                n.x += dx * speed * dt;
                n.z += dz * speed * dt;
            }
            if (f.wait <= 0 && (f.boss || d < 1.7f)) f.windup = f.boss ? 0.65f : 0.5f;
        }

        float swing = (float) Math.sin(time * 9 + n.sx * 7) * 35 * move;
        n.pose("pierna_der", swing, 0, 0);
        n.pose("pierna_izq", -swing, 0, 0);
        n.pose("brazo_der", raise != 0 ? raise : -swing, 0, 0);
        n.pose("brazo_izq", raise != 0 ? raise * 0.5f : swing, 0, 0);
        float flap = (float) Math.sin(time * 5) * 20;
        n.pose("ala_der", 0, -flap, 0);
        n.pose("ala_izq", 0, flap, 0);
        if (f.hurt > 0) n.r = n.g = n.b = 3;
        else { n.r = f.r; n.g = f.g; n.b = f.b; }
    }

    private void bossAttack(Foe f, float dx, float dz) {
        play("energia");
        if (random.nextBoolean()) {
            f.rush = 0.4f;
            f.dx = dx;
            f.dz = dz;
        } else { // abanico de orbes
            int shots = f.hp < f.max / 2 ? 5 : 3, used = 0;
            double aim = Math.atan2(dx, dz) - (shots - 1) * 0.17;
            for (int i = 0; i < orbs.length && used < shots; i++) {
                if (orbs[i].visible) continue;
                orbs[i].at(f.body.x, 1.2f, f.body.z).visible = true;
                orbX[i] = (float) Math.sin(aim + used * 0.34) * 8;
                orbZ[i] = (float) Math.cos(aim + used * 0.34) * 8;
                used++;
            }
        }
    }

    private void updateOrbs(float dt) {
        for (int i = 0; i < orbs.length; i++) {
            Node o = orbs[i];
            if (!o.visible) continue;
            o.x += orbX[i] * dt;
            o.z += orbZ[i] * dt;
            fx.spawn(o.x, o.y, o.z, 0, 0, 0, 0.45f, 0.2f, 0x1F6CFF);
            if (distance(o) < 0.8f) { hurtPlayer(12); o.visible = false; }
            else if (Math.abs(o.x) > HALF + 2 || Math.abs(o.z) > HALF + 2) o.visible = false;
        }
    }

    // ---- animación y cámara ----

    private void animate(float dt, float amount) {
        if (phase == 4) return;
        walk += dt * 11 * amount;
        stride += (amount - stride) * Math.min(1, dt * 10);
        float leg = (float) Math.sin(walk) * 42 * stride;
        float breathe = (float) Math.sin(time * 2.5f) * 3;
        float arm = -leg * 0.7f, side = -4 - breathe, shield = leg * 0.7f, lean = 9 * stride, twist = 0;
        if (attack > 0) {
            float t = 1 - attack / COMBO[step];
            float cut = Math.min(1, Math.max(0, (t - 0.25f) / 0.45f));
            if (step == 2) { arm = -150 + 170 * cut; lean = -10 + 35 * cut; }
            else {
                float dir = step == 0 ? 1 : -1;
                arm = -80;
                twist = dir * (-55 + 110 * cut);
                side = -20;
            }
            shield = 20;
        }
        if (dash > 0) { lean = 40; arm = 50; shield = 40; }
        if (special > 0) { arm = -160; shield = -100; lean = -8; }
        player.pose("pierna_der", leg, 0, 0);
        player.pose("pierna_izq", -leg, 0, 0);
        player.pose("brazo_der", arm, twist, side);
        player.pose("brazo_izq", shield, 0, 4 + breathe);
        float flap = special > 0 ? 35 : (float) Math.sin(time * (3 + 6 * stride)) * 18;
        player.pose("ala_der", 0, -flap, 0);
        player.pose("ala_izq", 0, flap, 0);
        player.pose("cola", 0, (float) Math.sin(time * 3) * 22, 0);
        player.rx = lean;
        player.onFloor();
        player.y += Math.abs((float) Math.sin(walk)) * 0.08f * stride;
    }

    /** Cámara baja que encuadra la pelea, se acerca en los momentos fuertes y tiembla. */
    private void camera() {
        float tx = player.x, tz = player.z;
        Foe boss = foes.get(MINIONS);
        float far = 0;
        if (phase == 1 && boss.body.visible) {
            tx = (tx + boss.body.x) / 2;
            tz = (tz + boss.body.z) / 2;
            far = distance(boss.body) * 0.4f;
        }
        float close = Math.min(1, zoom) * 3;
        float sx = fx.around() * shake * 0.35f, sy = fx.around() * shake * 0.35f;
        lookX = tx + sx;
        lookY = 1 + sy;
        lookZ = tz;
        camX = tx + sx + (special > 0 ? (float) Math.sin(special * 3) * 2.5f : 0);
        camY = 4.6f + far * 0.5f - close * 0.6f + sy;
        camZ = tz + 8 + far - close;
    }

    private float distance(Node n) { return (float) Math.hypot(n.x - player.x, n.z - player.z); }

    private static float clamp(float v) {
        return Math.max(-HALF + 0.5f, Math.min(HALF - 0.5f, v));
    }
}
