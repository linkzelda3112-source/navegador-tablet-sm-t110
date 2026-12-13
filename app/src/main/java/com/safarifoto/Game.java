package com.safarifoto;

import android.opengl.Matrix;

import java.util.Random;

/** Estado y reglas del safari: ruta del carrito, criaturas y puntaje de las fotos. */
final class Game {
    static final int FILM = 24;
    static final float SPEED = 5f;
    static final float LENGTH = (float) (2 * Math.PI * World.R);

    static final int WALK = 0, IDLE = 1, HOP = 2, DANCE = 3, SLEEP = 4;
    private static final float[] POSE_BONUS = {.2f, .3f, .9f, 1f, .5f};

    static final class Creature {
        int species, pose;
        float x, z, heading, scale, poseT, poseDur, spin, bounce;
    }

    static final class Shot {
        int points, stars;
        String names = "";
    }

    interface Listener { void finished(int total, int photos); }

    final Creature[] cs = new Creature[22];
    private final Random rnd = new Random();
    Listener listener;

    // controles (los escribe la interfaz, los lee el hilo de dibujo)
    volatile float yawOff, pitchOff;
    volatile boolean zoom, snap;

    // estado que lee la interfaz
    volatile float progress;
    volatile int film = FILM, total, photos, lastPoints, lastStars;
    volatile String lastNames = "";
    volatile long lastTime, flashTime;
    volatile boolean done;

    float s, fov = 60f;
    private boolean notified;
    private float time;

    Game() {
        for (int i = 0; i < cs.length; i++) {
            Creature c = new Creature();
            c.species = i % 4;
            c.scale = .9f + rnd.nextFloat() * .5f;
            for (int tries = 0; tries < 50; tries++) {
                double ang = 2 * Math.PI * (i + rnd.nextFloat()) / cs.length;
                float r = World.R + (rnd.nextBoolean() ? 1 : -1) * (7 + rnd.nextFloat() * 18);
                c.x = (float) (r * Math.cos(ang));
                c.z = (float) (r * Math.sin(ang));
                if (World.height(c.x, c.z) > -.3f) break;
            }
            c.heading = rnd.nextFloat() * 6.28f;
            newPose(c);
            cs[i] = c;
        }
    }

    private void newPose(Creature c) {
        float t = rnd.nextFloat();
        c.pose = t < .40f ? WALK : t < .65f ? IDLE : t < .85f ? HOP : t < .95f ? DANCE : SLEEP;
        c.poseT = 0;
        c.poseDur = 3 + rnd.nextFloat() * 3.5f;
    }

    void update(float dt) {
        time += dt;
        if (!done) s += SPEED * dt;
        progress = Math.min(1, s / LENGTH);
        fov += ((zoom ? 26f : 60f) - fov) * Math.min(1, dt * 6);
        for (Creature c : cs) updateCreature(c, dt);
        if (!done) {
            boolean filmOut = film <= 0 && System.nanoTime() - lastTime > 1800000000L;
            if (s >= LENGTH || filmOut) done = true;
        }
        if (done && !notified) {
            notified = true;
            if (listener != null) listener.finished(total, photos);
        }
    }

    private void updateCreature(Creature c, float dt) {
        c.poseT += dt;
        if (c.poseT > c.poseDur) newPose(c);
        c.bounce = 0;
        c.spin = 0;
        switch (c.pose) {
            case WALK: {
                float r = (float) Math.sqrt(c.x * c.x + c.z * c.z);
                if (Math.abs(r - World.R) > 28) {          // volver hacia la zona de la ruta
                    float tx = c.x / r * World.R - c.x, tz = c.z / r * World.R - c.z;
                    float want = (float) Math.atan2(tx, tz);
                    float d = want - c.heading;
                    while (d > Math.PI) d -= 6.2832f;
                    while (d < -Math.PI) d += 6.2832f;
                    c.heading += Math.max(-1.5f * dt, Math.min(1.5f * dt, d));
                } else {
                    c.heading += (rnd.nextFloat() - .5f) * dt * 1.6f;
                }
                float nx = c.x + (float) Math.sin(c.heading) * .9f * dt;
                float nz = c.z + (float) Math.cos(c.heading) * .9f * dt;
                if (World.height(nx, nz) > World.WATER + .3f) {
                    c.x = nx;
                    c.z = nz;
                } else {
                    c.heading += 1.2f;
                }
                c.bounce = Math.abs((float) Math.sin(time * 5 + c.x)) * .08f;
                break;
            }
            case HOP:
                c.bounce = Math.abs((float) Math.sin(c.poseT * 6)) * .9f;
                break;
            case DANCE:
                c.spin = c.poseT * 240f;
                c.bounce = Math.abs((float) Math.sin(c.poseT * 4)) * .25f;
                break;
            default:
                break;
        }
    }

    void eye(float[] e) {
        double th = s / World.R;
        float x = (float) (World.R * Math.cos(th)), z = (float) (World.R * Math.sin(th));
        e[0] = x;
        e[1] = World.height(x, z) + 2.4f;
        e[2] = z;
    }

    void forward(float[] f) {
        double th = s / World.R;
        double yaw = th + Math.PI / 2 + Math.toRadians(yawOff);
        double pitch = Math.toRadians(pitchOff);
        f[0] = (float) (Math.cos(yaw) * Math.cos(pitch));
        f[1] = (float) Math.sin(pitch);
        f[2] = (float) (Math.sin(yaw) * Math.cos(pitch));
    }

    boolean takeSnap() {
        if (!snap) return false;
        snap = false;
        return film > 0 && !done;
    }

    private static boolean project(float[] vp, float x, float y, float z, float[] out) {
        float[] in = {x, y, z, 1}, r = new float[4];
        Matrix.multiplyMV(r, 0, vp, 0, in, 0);
        if (r[3] <= .01f) return false;
        out[0] = r[0] / r[3];
        out[1] = r[1] / r[3];
        out[2] = r[3];
        return true;
    }

    /** Puntua lo que sale en la foto: tamano, centrado y la pose de cada criatura. */
    Shot shoot(float[] vp, float[] eye) {
        Shot sh = new Shot();
        boolean[] seen = new boolean[4];
        float[] c0 = new float[3], t0 = new float[3], b0 = new float[3];
        for (Creature c : cs) {
            float gy = World.height(c.x, c.z);
            float mid = gy + .7f * c.scale, top = gy + 1.5f * c.scale;
            if (!project(vp, c.x, mid, c.z, c0) || !project(vp, c.x, top, c.z, t0) || !project(vp, c.x, gy, c.z, b0))
                continue;
            if (Math.abs(c0[0]) > .92f || Math.abs(c0[1]) > .92f || c0[2] > 48f) continue;
            boolean hidden = false;                       // el terreno la tapa
            for (int k = 1; k <= 5 && !hidden; k++) {
                float t = k / 6f;
                float px = eye[0] + (c.x - eye[0]) * t, pz = eye[2] + (c.z - eye[2]) * t;
                float py = eye[1] + (mid - eye[1]) * t;
                if (World.height(px, pz) > py + .3f) hidden = true;
            }
            if (hidden) continue;
            float frac = Math.abs(t0[1] - b0[1]) / 2f;
            float size = Math.min(1f, frac / .4f);
            float center = 1f - Math.min(1f, (float) Math.hypot(c0[0], c0[1] * .9f) / .9f);
            float pts = 100f * (4 * size + 3 * center + 3 * POSE_BONUS[c.pose]);
            sh.points += Math.max(30, Math.round(pts / 10f) * 10);
            seen[c.species] = true;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) if (seen[i]) sb.append(sb.length() > 0 ? ", " : "").append(World.NAMES[i]);
        sh.names = sb.toString();
        int p = sh.points;
        sh.stars = p == 0 ? 0 : 1 + (p >= 200 ? 1 : 0) + (p >= 400 ? 1 : 0) + (p >= 700 ? 1 : 0) + (p >= 1000 ? 1 : 0);
        return sh;
    }

    void onShot(Shot sh) {
        film--;
        photos++;
        total += sh.points;
        lastPoints = sh.points;
        lastStars = sh.stars;
        lastNames = sh.names;
        lastTime = System.nanoTime();
        flashTime = lastTime;
    }
}
