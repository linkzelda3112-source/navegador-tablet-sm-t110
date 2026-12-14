package com.cubimundo;

/** Qué se dibuja en cada cuadro. El que pinta recibe cubos con posición, giro y tamaño. */
final class Scene {
    interface Painter {
        /** Cubo de centro (x,y,z) y tamaño (sx,sy,sz), rotado alrededor del eje Y. */
        void cube(float x, float y, float z, float sx, float sy, float sz, float yaw, int rgb);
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
                p.cube((b.x0 + b.x1) / 2, (b.y0 + b.y1) / 2, (b.z0 + b.z1) / 2,
                        b.x1 - b.x0, b.y1 - b.y0, b.z1 - b.z0, 0, b.color);
        for (World.Coin c : w.coins) {
            if (c.taken) continue;
            float spin = game.time * 3 + c.x + c.z;
            p.cube(c.x, c.y, c.z, 0.6f, 0.6f, 0.14f, spin, 0xFFD21F);
            p.cube(c.x, c.y, c.z, 0.26f, 0.34f, 0.18f, spin, 0xFFF2A0);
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
                        p.cube(x + i * 0.46f, y + 0.5f, z + j * 0.46f, 0.08f, 1, 0.08f, 0, 0xFFFFFF);
            }
        }
    }

    static void avatar(Game.Body b, Painter p) {
        Look l = b.look;
        float swing = (float) Math.sin(b.walk) * 0.28f;
        boolean air = !b.ground;
        int skin = Look.SKIN[l.skin], shirt = Look.SHIRT[l.shirt], pants = Look.PANTS[l.pants];
        part(p, b, -0.19f, 0.35f, swing, 0.32f, 0.70f, 0.34f, pants);
        part(p, b, 0.19f, 0.35f, -swing, 0.32f, 0.70f, 0.34f, pants);
        part(p, b, 0, 1.02f, 0, 0.74f, 0.66f, 0.40f, shirt);
        float armY = air ? 1.35f : 1.02f;
        part(p, b, -0.52f, armY, -swing, 0.26f, 0.66f, 0.30f, skin);
        part(p, b, 0.52f, armY, swing, 0.26f, 0.66f, 0.30f, skin);
        part(p, b, 0, 1.64f, 0, 0.56f, 0.54f, 0.52f, skin);
        part(p, b, -0.12f, 1.70f, 0.27f, 0.08f, 0.11f, 0.02f, 0x111111);
        part(p, b, 0.12f, 1.70f, 0.27f, 0.08f, 0.11f, 0.02f, 0x111111);
        part(p, b, 0, 1.52f, 0.27f, 0.22f, 0.05f, 0.02f, 0x7A1F1F);
        switch (l.hat) {
            case 1:
                part(p, b, 0, 1.95f, 0, 0.62f, 0.16f, 0.58f, 0xD62828);
                part(p, b, 0, 1.90f, 0.38f, 0.44f, 0.06f, 0.24f, 0xD62828);
                break;
            case 2:
                part(p, b, 0, 1.94f, 0, 0.78f, 0.07f, 0.74f, 0x1B1B1B);
                part(p, b, 0, 2.20f, 0, 0.48f, 0.46f, 0.46f, 0x1B1B1B);
                part(p, b, 0, 2.03f, 0, 0.50f, 0.10f, 0.48f, 0xC0392B);
                break;
            case 3:
                part(p, b, 0, 1.95f, 0, 0.66f, 0.08f, 0.16f, 0x222222);
                part(p, b, -0.34f, 1.68f, 0, 0.14f, 0.30f, 0.30f, 0x00D4FF);
                part(p, b, 0.34f, 1.68f, 0, 0.14f, 0.30f, 0.30f, 0x00D4FF);
                break;
            case 4:
                part(p, b, -0.22f, 2.04f, 0, 0.12f, 0.28f, 0.12f, 0xB71C1C);
                part(p, b, 0.22f, 2.04f, 0, 0.12f, 0.28f, 0.12f, 0xB71C1C);
                break;
            case 5:
                part(p, b, 0, 1.97f, 0, 0.58f, 0.14f, 0.54f, 0xFFC400);
                for (int i = -1; i <= 1; i++) {
                    part(p, b, i * 0.22f, 2.12f, 0.23f, 0.12f, 0.18f, 0.08f, 0xFFD740);
                    part(p, b, i * 0.22f, 2.12f, -0.23f, 0.12f, 0.18f, 0.08f, 0xFFD740);
                }
                break;
            default:
                part(p, b, 0, 1.93f, -0.02f, 0.60f, 0.10f, 0.58f, 0x4E342E);
        }
    }

    private static void part(Painter p, Game.Body b, float ox, float oy, float oz,
                             float sx, float sy, float sz, int rgb) {
        float s = (float) Math.sin(b.yaw), c = (float) Math.cos(b.yaw);
        p.cube(b.x + ox * c + oz * s, b.y + oy, b.z - ox * s + oz * c, sx, sy, sz, b.yaw, rgb);
    }
}
