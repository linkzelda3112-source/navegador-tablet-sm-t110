package com.cubimundo;

import java.util.Random;

/** Simulación: jugador, bots, monedas, puntos de control. Sin nada de Android. */
final class Game {
    static final float HALF = 0.35f, HEIGHT = 1.8f, SPEED = 6f, JUMP = 9f, GRAVITY = 22f;
    static final float COIN_TIME = 90f;

    static final int EV_JUMP = 1, EV_COIN = 2, EV_CHECK = 4, EV_HURT = 8, EV_WIN = 16, EV_BLOCK = 32;

    static final class Body {
        float x, y, z, vx, vy, vz, yaw, walk;
        boolean ground;
        Box under;
        int score;
        float stuck;
        World.Coin target;
        String name = "";
        Look look;
    }

    final World world;
    final Body me = new Body();
    final Body[] bots;
    float time;
    float checkX, checkY, checkZ;
    int deaths, events, earned;
    boolean over, won;
    boolean voxelsDirty = true;

    Game(int type, Look look) {
        world = new World(type);
        me.look = look;
        me.name = "Tú";
        me.x = checkX = world.spawnX;
        me.y = checkY = world.spawnY;
        me.z = checkZ = world.spawnZ;
        me.yaw = (float) Math.PI;               // de espaldas a la cámara
        bots = new Body[type == World.COINS ? 3 : 0];
        String[] names = {"Pixelina", "Don Cubo", "Turbo99"};
        for (int i = 0; i < bots.length; i++) {
            Body b = bots[i] = new Body();
            b.name = names[i];
            b.look = Look.bot(i);
            b.x = -6 + i * 6;
            b.y = 0.1f;
            b.z = -4;
        }
    }

    /**
     * @param mx,mz dirección deseada en coordenadas del mundo (longitud máxima 1)
     */
    void step(float dt, float mx, float mz, boolean jump) {
        time += dt;
        for (Box b : world.boxes) b.update(time);
        if (over) {
            mx = mz = 0;
            jump = false;
        }
        move(me, dt, mx, mz, jump, SPEED);
        if (me.under != null && !over) {
            if (me.under.kind == Box.CHECK) {
                float cx = (me.under.x0 + me.under.x1) / 2, cz = (me.under.z0 + me.under.z1) / 2;
                if (Math.abs(cz - checkZ) > 2) {
                    checkX = cx;
                    checkY = me.under.y1 + 0.1f;
                    checkZ = cz;
                    events |= EV_CHECK;
                }
            } else if (me.under.kind == Box.GOAL) {
                over = won = true;
                earned += 100;
                events |= EV_WIN;
            } else if (me.under.kind == Box.LAVA) {
                me.y = world.killY - 1;
            }
        }
        if (me.y < world.killY) {
            me.x = checkX;
            me.y = checkY;
            me.z = checkZ;
            me.vx = me.vy = me.vz = 0;
            deaths++;
            events |= EV_HURT;
        }
        for (int i = 0; i < bots.length; i++) botStep(bots[i], i, dt);
        for (World.Coin c : world.coins) {
            if (c.taken || over) continue;
            if (touches(me, c)) {
                c.taken = true;
                me.score++;
                earned += 5;
                events |= EV_COIN;
                continue;
            }
            for (Body b : bots) {
                if (touches(b, c)) {
                    c.taken = true;
                    b.score++;
                    break;
                }
            }
        }
        if (world.type == World.COINS && !over) {
            boolean left = false;
            for (World.Coin c : world.coins) left |= !c.taken;
            if (time >= COIN_TIME || !left) {
                over = true;
                won = true;
                for (Body b : bots) won &= me.score >= b.score;
                if (won) earned += 50;
                events |= EV_WIN;
            }
        }
    }

    private static boolean touches(Body b, World.Coin c) {
        return Math.abs(b.x - c.x) < 0.8f && Math.abs(b.z - c.z) < 0.8f
                && c.y > b.y - 0.3f && c.y < b.y + HEIGHT + 0.3f;
    }

    private void botStep(Body b, int i, float dt) {
        if (b.target == null || b.target.taken || b.stuck > 2.5f) {
            World.Coin best = null;
            float bd = 1e9f;
            Random r = new Random((long) (time * 10) + i * 977);
            for (World.Coin c : world.coins) {
                if (c.taken || c.y > 2) continue;
                float d = (c.x - b.x) * (c.x - b.x) + (c.z - b.z) * (c.z - b.z) + r.nextFloat() * 120;
                if (d < bd) {
                    bd = d;
                    best = c;
                }
            }
            b.target = best;
            b.stuck = 0;
        }
        float dx = 0, dz = 0;
        if (b.target != null && !over) {
            dx = b.target.x - b.x;
            dz = b.target.z - b.z;
            float l = (float) Math.sqrt(dx * dx + dz * dz);
            if (l > 0.1f) {
                dx /= l;
                dz /= l;
            }
        }
        float px = b.x, pz = b.z;
        boolean blocked = b.stuck > 0.25f;
        if (blocked && b.stuck > 1.2f) {         // rodear el obstáculo
            float t = dx;
            dx = -dz;
            dz = t;
        }
        move(b, dt, dx, dz, blocked, SPEED * 0.62f);
        float moved = Math.abs(b.x - px) + Math.abs(b.z - pz);
        b.stuck = moved < SPEED * 0.3f * dt ? b.stuck + dt : Math.max(0, b.stuck - dt * 0.5f);
        if (b.y < world.killY) {
            b.x = b.z = 0;
            b.y = 1;
        }
    }

    private void move(Body b, float dt, float mx, float mz, boolean jump, float speed) {
        if (b.under != null) {          // las plataformas móviles te llevan
            b.x += b.under.dx;
            b.z += b.under.dz;
        }
        b.vx = mx * speed;
        b.vz = mz * speed;
        float len = (float) Math.sqrt(mx * mx + mz * mz);
        if (len > 0.1f) {
            b.yaw = (float) Math.atan2(mx, mz);
            if (b.ground) b.walk += dt * 11 * len;
        } else {
            b.walk = 0;
        }
        if (jump && b.ground) {
            b.vy = JUMP;
            b.ground = false;
            if (b == me) events |= EV_JUMP;
        }
        b.vy = Math.max(b.vy - GRAVITY * dt, -25);

        axis(b, 0, b.vx * dt);
        axis(b, 2, b.vz * dt);
        b.ground = false;
        b.under = null;
        axis(b, 1, b.vy * dt);
    }

    /** Mueve en un eje y resuelve choques con cajas y bloques. */
    private void axis(Body b, int axis, float d) {
        if (d == 0) return;
        if (axis == 0) b.x += d;
        else if (axis == 1) b.y += d;
        else b.z += d;
        for (Box s : world.boxes) collide(b, axis, d, s.x0, s.y0, s.z0, s.x1, s.y1, s.z1, s);
        if (world.voxels != null) {
            int h = World.BW / 2;
            for (int x = floor(b.x - HALF) + h; x <= floor(b.x + HALF) + h; x++)
                for (int y = floor(b.y); y <= floor(b.y + HEIGHT); y++)
                    for (int z = floor(b.z - HALF) + h; z <= floor(b.z + HALF) + h; z++)
                        if (world.solidCell(x, y, z))
                            collide(b, axis, d, x - h, y, z - h, x - h + 1, y + 1, z - h + 1, null);
        }
    }

    private static int floor(float f) { return (int) Math.floor(f); }

    private void collide(Body b, int axis, float d, float x0, float y0, float z0,
                         float x1, float y1, float z1, Box s) {
        if (b.x + HALF <= x0 || b.x - HALF >= x1 || b.y + HEIGHT <= y0 || b.y >= y1
                || b.z + HALF <= z0 || b.z - HALF >= z1) return;
        if (axis == 1) {
            if (d < 0) {
                b.y = y1;
                b.ground = true;
                b.under = s;
            } else {
                b.y = y0 - HEIGHT;
            }
            b.vy = 0;
        } else if (y1 - b.y <= 0.3f && b.ground) {
            b.y = y1;                       // escalón bajo
        } else if (axis == 0) {
            b.x = d > 0 ? x0 - HALF : x1 + HALF;
        } else {
            b.z = d > 0 ? z0 - HALF : z1 + HALF;
        }
    }

    // ---- Construir ----

    /** Celda frente al jugador: {x, z} en índices de la rejilla. */
    int[] frontCell() {
        int h = World.BW / 2;
        return new int[]{floor(me.x + (float) Math.sin(me.yaw) * 1.2f) + h,
                floor(me.z + (float) Math.cos(me.yaw) * 1.2f) + h};
    }

    /** Altura donde caería el siguiente bloque: encima del más alto al alcance, o -1. */
    int placeHeight() {
        int[] c = frontCell();
        int base = floor(me.y + 0.05f);
        for (int y = Math.max(0, base); y < World.BH && y <= base + 2; y++)
            if (!world.solidCell(c[0], y, c[1])) return World.inGrid(c[0], y, c[1]) ? y : -1;
        return -1;
    }

    void place(int color) {
        int[] c = frontCell();
        int y = placeHeight();
        if (y < 0) return;
        int h = World.BW / 2;
        boolean insideMe = me.x + HALF > c[0] - h && me.x - HALF < c[0] - h + 1
                && me.z + HALF > c[1] - h && me.z - HALF < c[1] - h + 1
                && me.y + HEIGHT > y && me.y < y + 1;
        if (insideMe) return;
        world.voxels[World.index(c[0], y, c[1])] = (byte) (color + 1);
        voxelsDirty = true;
        events |= EV_BLOCK;
    }

    void remove() {
        int[] c = frontCell();
        int base = floor(me.y + 0.05f);
        for (int y = Math.min(World.BH - 1, base + 2); y >= Math.max(0, base - 1); y--) {
            if (world.solidCell(c[0], y, c[1])) {
                world.voxels[World.index(c[0], y, c[1])] = 0;
                voxelsDirty = true;
                events |= EV_BLOCK;
                return;
            }
        }
    }
}
