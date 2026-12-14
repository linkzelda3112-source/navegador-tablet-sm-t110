package com.cubimundo;

/** Qué se dibuja en cada cuadro. El que pinta recibe cubos con posición, giro y tamaño. */
final class Scene {
    static final int CUBE = 0, HEAD = 1;

    interface Painter {
        /** Dibuja una figura de tamaño 1 con la matriz dada. */
        void draw(int shape, float[] model, int rgb);
    }

    private static final float[] M = new float[16];     // solo lo usa el hilo de dibujo

    private static void cube(Painter p, float x, float y, float z, float sx, float sy, float sz,
                             float yaw, int rgb) {
        M4.part(M, x, y, z, yaw, 0, 0, 0, 0, 0, 0, 0, sx, sy, sz);
        p.draw(CUBE, M, rgb);
    }

    private Scene() {}

    static void staticWorld(World w, Geo g) {
        g.clear();
        for (Box b : w.boxes)
            if (b.axis < 0) g.box(b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, b.color);
        if (w.type != World.BUILD) return;
        int h = World.BW / 2;                   // cuadrícula del piso
        for (int x = -h; x < h; x++)
            for (int z = -h; z < h; z++)
                if (((x + z) & 1) == 0) g.face(2, x, 0, z, x + 1, 0.01f, z + 1, 0x4EA53F);
    }

    static void voxels(World w, Geo g) {
        g.clear();
        if (w.voxels == null) return;
        int h = World.BW / 2;
        int[][] dir = {{1,0,0}, {-1,0,0}, {0,1,0}, {0,-1,0}, {0,0,1}, {0,0,-1}};
        for (int y = 0; y < World.BH; y++)
            for (int z = 0; z < World.BW; z++)
                for (int x = 0; x < World.BW; x++) {
                    int c = w.voxels[World.index(x, y, z)];
                    if (c == 0) continue;
                    for (int f = 0; f < 6; f++)
                        if (!w.solidCell(x + dir[f][0], y + dir[f][1], z + dir[f][2]))
                            g.face(f, x - h, y, z - h, x - h + 1, y + 1, z - h + 1, World.PALETTE[c - 1]);
                }
    }

    static void dynamic(Game game, Painter p) {
        World w = game.world;
        for (Box b : w.boxes)
            if (b.axis >= 0)
                cube(p, (b.x0 + b.x1) / 2, (b.y0 + b.y1) / 2, (b.z0 + b.z1) / 2,
                        b.x1 - b.x0, b.y1 - b.y0, b.z1 - b.z0, 0, b.color);
        for (World.Coin c : w.coins) {
            if (c.taken) continue;
            float spin = game.time * 3 + c.x + c.z;
            cube(p, c.x, c.y, c.z, 0.6f, 0.6f, 0.14f, spin, 0xFFD21F);
            cube(p, c.x, c.y, c.z, 0.26f, 0.34f, 0.18f, spin, 0xFFF2A0);
        }
        avatar(game.me, p);
        for (Game.Body b : game.bots) avatar(b, p);
        if (w.type == World.BUILD) {
            int y = game.placeHeight();
            if (y >= 0) {
                int[] c = game.frontCell();
                float x = c[0] - World.BW / 2 + 0.5f, z = c[1] - World.BW / 2 + 0.5f;
                for (int i = -1; i <= 1; i += 2)
                    for (int j = -1; j <= 1; j += 2)
                        cube(p, x + i * 0.46f, y + 0.5f, z + j * 0.46f, 0.08f, 1, 0.08f, 0, 0xFFFFFF);
            }
        }
    }

    // Proporciones: piernas 0..0.72, torso 0.72..1.44, cabeza 1.43..1.87
    private static final float HEAD_Y = 1.65f, HEAD_R = 0.245f;

    static void avatar(Game.Body b, Painter p) {
        Look l = b.look;
        float walk = (float) Math.sin(b.walk) * 0.85f;
        boolean air = !b.ground;
        int skin = Look.SKIN[l.skin], shirt = Look.SHIRT[l.shirt], pants = Look.PANTS[l.pants];

        // piernas, giran en la cadera
        for (int side = -1; side <= 1; side += 2) {
            float a = air ? side * 0.25f : side * walk;
            limb(p, b, side * 0.18f, 0.72f, a, -0.30f, 0.355f, 0.60f, 0.36f, pants);
            limb(p, b, side * 0.18f, 0.72f, a, -0.66f, 0.355f, 0.12f, 0.365f, 0x26262B);
        }
        part(p, b, 0, 1.08f, 0, 0.72f, 0.72f, 0.36f, shirt);
        part(p, b, 0, 0.75f, 0, 0.73f, 0.07f, 0.37f, 0x26262B);            // cinturón
        // brazos, giran en el hombro; al saltar van arriba
        for (int side = -1; side <= 1; side += 2) {
            float a = air ? -3.0f : -side * walk;
            limb(p, b, side * 0.545f, 1.32f, a, -0.03f, 0.355f, 0.30f, 0.36f, shirt);
            limb(p, b, side * 0.545f, 1.32f, a, -0.39f, 0.34f, 0.42f, 0.345f, skin);
        }
        M4.part(M, b.x, b.y, b.z, b.yaw, 0, HEAD_Y, 0, 0, 0, 0, 0,
                HEAD_R * 2, 0.44f, HEAD_R * 2);
        p.draw(HEAD, M, skin);
        face(p, b, l.face);
        hat(p, b, l.hat);
    }

    /** Pegatina sobre la cara curva: x,y relativos al centro de la cabeza. */
    private static void mark(Painter p, Game.Body b, float x, float y, float w, float h, int rgb) {
        float z = (float) Math.sqrt(HEAD_R * HEAD_R - x * x) - 0.012f;
        part(p, b, x, HEAD_Y + y, z, w, h, 0.03f, rgb);
    }

    private static void face(Painter p, Game.Body b, int face) {
        final int ink = 0x1A1A1A;
        if (face == 3) {                                        // lentes oscuros
            mark(p, b, -0.085f, 0.04f, 0.13f, 0.08f, ink);
            mark(p, b, 0.085f, 0.04f, 0.13f, 0.08f, ink);
            mark(p, b, 0, 0.065f, 0.06f, 0.022f, ink);
        } else if (face == 1) {                                 // guiño
            mark(p, b, -0.075f, 0.045f, 0.045f, 0.085f, ink);
            mark(p, b, 0.075f, 0.04f, 0.075f, 0.022f, ink);
        } else {
            mark(p, b, -0.075f, 0.045f, 0.045f, 0.085f, ink);
            mark(p, b, 0.075f, 0.045f, 0.045f, 0.085f, ink);
        }
        if (face == 2) {                                        // boca abierta
            mark(p, b, 0, -0.085f, 0.13f, 0.065f, ink);
            mark(p, b, 0, -0.103f, 0.07f, 0.028f, 0xE0525C);
        } else {                                                // sonrisa
            mark(p, b, 0, -0.100f, 0.09f, 0.024f, ink);
            mark(p, b, -0.060f, -0.085f, 0.040f, 0.024f, ink);
            mark(p, b, 0.060f, -0.085f, 0.040f, 0.024f, ink);
            mark(p, b, -0.090f, -0.066f, 0.028f, 0.028f, ink);
            mark(p, b, 0.090f, -0.066f, 0.028f, 0.028f, ink);
        }
    }

    private static void hat(Painter p, Game.Body b, int hat) {
        switch (hat) {
            case 1:
                part(p, b, 0, 1.89f, 0, 0.54f, 0.13f, 0.52f, 0xD62828);
                part(p, b, 0, 1.85f, 0.33f, 0.40f, 0.05f, 0.22f, 0xD62828);
                break;
            case 2:
                part(p, b, 0, 1.89f, 0, 0.70f, 0.06f, 0.66f, 0x1B1B1B);
                part(p, b, 0, 2.13f, 0, 0.42f, 0.42f, 0.40f, 0x1B1B1B);
                part(p, b, 0, 1.97f, 0, 0.44f, 0.09f, 0.42f, 0xC0392B);
                break;
            case 3:
                part(p, b, 0, 1.89f, 0, 0.58f, 0.07f, 0.14f, 0x222222);
                part(p, b, -0.285f, 1.66f, 0, 0.11f, 0.26f, 0.26f, 0x00D4FF);
                part(p, b, 0.285f, 1.66f, 0, 0.11f, 0.26f, 0.26f, 0x00D4FF);
                break;
            case 4:
                part(p, b, -0.17f, 1.97f, 0, 0.10f, 0.25f, 0.10f, 0xB71C1C);
                part(p, b, 0.17f, 1.97f, 0, 0.10f, 0.25f, 0.10f, 0xB71C1C);
                break;
            case 5:
                part(p, b, 0, 1.91f, 0, 0.46f, 0.12f, 0.44f, 0xFFC400);
                for (int i = -1; i <= 1; i++) {
                    part(p, b, i * 0.18f, 2.04f, 0.18f, 0.10f, 0.16f, 0.07f, 0xFFD740);
                    part(p, b, i * 0.18f, 2.04f, -0.18f, 0.10f, 0.16f, 0.07f, 0xFFD740);
                }
                break;
            default:                                            // pelo
                part(p, b, 0, 1.88f, -0.02f, 0.50f, 0.10f, 0.50f, 0x4E342E);
                part(p, b, 0, 1.74f, -0.22f, 0.44f, 0.24f, 0.09f, 0x4E342E);
        }
    }

    private static void part(Painter p, Game.Body b, float x, float y, float z,
                             float sx, float sy, float sz, int rgb) {
        M4.part(M, b.x, b.y, b.z, b.yaw, x, y, z, 0, 0, 0, 0, sx, sy, sz);
        p.draw(CUBE, M, rgb);
    }

    private static void limb(Painter p, Game.Body b, float x, float pivotY, float swing, float down,
                             float sx, float sy, float sz, int rgb) {
        M4.part(M, b.x, b.y, b.z, b.yaw, x, pivotY, 0, swing, 0, down, 0, sx, sy, sz);
        p.draw(CUBE, M, rgb);
    }
}
