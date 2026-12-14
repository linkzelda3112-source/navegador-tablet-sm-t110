package com.cubimundo;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Los tres mundos. */
final class World {
    static final int OBBY = 0, COINS = 1, BUILD = 2;
    static final int BW = 24, BH = 10;
    static final int[] PALETTE = {0xE74C3C, 0xF39C12, 0xF1C40F, 0x2ECC71, 0x3498DB,
            0x9B59B6, 0xECF0F1, 0x34495E, 0x8D5A34};

    static final class Coin {
        float x, y, z;
        boolean taken;
        Coin(float x, float y, float z) { this.x = x; this.y = y; this.z = z; }
    }

    final int type;
    final List<Box> boxes = new ArrayList<Box>();
    final List<Coin> coins = new ArrayList<Coin>();
    final byte[] voxels;        // solo modo construir: 0 = vacío, n = color n-1
    float spawnX, spawnY, spawnZ, spawnYaw;
    float killY = -8;
    int sky = 0x87CEEB;

    World(int type) {
        this.type = type;
        voxels = type == BUILD ? new byte[BW * BW * BH] : null;
        if (type == OBBY) obby();
        else if (type == COINS) town();
        else flat();
    }

    private Box add(float cx, float top, float cz, float w, float h, float d, int color, int kind) {
        Box b = new Box(cx - w / 2, top - h, cz - d / 2, cx + w / 2, top, cz + d / 2, color, kind);
        boxes.add(b);
        return b;
    }

    private Box plat(float x, float top, float z, float w, float d, int color) {
        return add(x, top, z, w, 0.6f, d, color, Box.SOLID);
    }

    private void check(float x, float top, float z) {
        add(x, top, z, 4, 0.6f, 4, 0xFFFFFF, Box.CHECK);
    }

    private void coin(float x, float top, float z) {
        coins.add(new Coin(x, top + 0.9f, z));
    }

    // ---- Parkour: avanza hacia -z, de isla en isla sobre lava ----
    private void obby() {
        sky = 0x2B1B4E;
        killY = -6;
        spawnY = 0.1f;
        add(0, -7, -70, 60, 1, 170, 0xE8501E, Box.LAVA);
        check(0, 0, 0);
        float z = -2;
        // Tramo 1: saltos sencillos
        int[] rainbow = {0xE74C3C, 0xF39C12, 0xF1C40F, 0x2ECC71, 0x3498DB, 0x9B59B6};
        float[] xs = {0, 1.5f, 0, -1.5f, 0, 1};
        float top = 0;
        for (int i = 0; i < 6; i++) {
            z -= 4.2f;
            top += 0.5f;
            plat(xs[i], top, z, 2.4f, 2.4f, rainbow[i]);
            coin(xs[i], top, z);
        }
        z -= 5;
        check(0, top, z);
        // Tramo 2: vigas delgadas y escalones
        z -= 6.5f;
        plat(0, top, z, 0.9f, 6, 0x1ABC9C);
        coin(0, top, z);
        z -= 6;
        plat(0, top, z, 5, 0.9f, 0xE67E22);
        for (int i = 0; i < 4; i++) {
            z -= 3;
            top += 1;
            plat(i % 2 == 0 ? 1.6f : -1.6f, top, z, 2, 2, rainbow[5 - i]);
        }
        coin(-1.6f, top, z);
        z -= 5;
        check(0, top, z);
        // Tramo 3: plataformas móviles
        for (int i = 0; i < 4; i++) {
            z -= 5;
            plat(0, top, z, 2.8f, 2.8f, 0x00BCD4).moving(0, 3, 1.1f, i * 1.6f);
            coin(0, top, z);
        }
        z -= 5.5f;
        check(0, top, z);
        // Tramo 4: bloques chicos en zigzag hasta la meta
        for (int i = 0; i < 6; i++) {
            z -= 3.6f;
            top += 0.6f;
            float x = i % 2 == 0 ? -1.8f : 1.8f;
            plat(x, top, z, 1.6f, 1.6f, rainbow[i]);
            coin(x, top, z);
        }
        z -= 6;
        add(0, top, z, 8, 0.6f, 8, 0xFFD700, Box.GOAL);
        add(-3.5f, top + 5, z - 3.5f, 0.6f, 5, 0.6f, 0xFFFFFF, Box.SOLID);
        add(3.5f, top + 5, z - 3.5f, 0.6f, 5, 0.6f, 0xFFFFFF, Box.SOLID);
        add(0, top + 6, z - 3.5f, 7.6f, 1, 0.6f, 0xE74C3C, Box.SOLID);
    }

    // ---- Pueblo de las monedas ----
    private void town() {
        spawnY = 0.1f;
        spawnZ = 6;
        add(0, 0, 0, 48, 1, 48, 0x58B847, Box.SOLID);
        add(0, 0.02f, 0, 4, 0.05f, 48, 0x9A9A9A, Box.SOLID);
        add(0, 0.03f, 0, 48, 0.05f, 4, 0x9A9A9A, Box.SOLID);
        for (int s = -1; s <= 1; s += 2) {
            add(s * 24.5f, 2, 0, 1, 2, 50, 0xB08050, Box.SOLID);
            add(0, 2, s * 24.5f, 48, 2, 1, 0xB08050, Box.SOLID);
        }
        house(-12, -12, 0xE74C3C, 0x7B241C);
        house(12, -12, 0x3498DB, 0x1B4F72);
        house(-12, 12, 0xF1C40F, 0x9C640C);
        // Escalera a la torre
        for (int i = 0; i < 6; i++)
            add(9 + i * 1.6f, (i + 1) * 1.0f, 12, 1.6f, (i + 1) * 1.0f, 3, 0xBDC3C7, Box.SOLID);
        add(19.5f, 6, 8.5f, 4, 0.6f, 4, 0x9B59B6, Box.SOLID);
        for (int i = 0; i < 8; i++) {
            float x = (i % 4) * 13 - 19.5f, z = i < 4 ? -21 : 21;
            add(x, 2, z, 0.8f, 2, 0.8f, 0x8D5A34, Box.SOLID);
            add(x, 4, z, 2.6f, 2, 2.6f, 0x2E8B3A, Box.SOLID);
        }
        Random r = new Random(7);
        while (coins.size() < 26) {
            float x = r.nextInt(42) - 21, z = r.nextInt(42) - 21;
            if (free(x, z)) coin(x, 0, z);
        }
        coin(19.5f, 6, 8.5f);
        coin(-12, 4.6f, -12);
        coin(12, 4.6f, -12);
        coin(-12, 4.6f, 12);
        // Cajones para subir a los techos
        for (int s = 0; s < 3; s++) {
            float hx = s == 1 ? 12 : -12, hz = s == 2 ? 12 : -12;
            add(hx + 4.2f, 1.5f, hz, 1.6f, 1.5f, 1.6f, 0xA0703C, Box.SOLID);
            add(hx + 4.2f, 3f, hz - 1.6f, 1.6f, 3f, 1.6f, 0xA0703C, Box.SOLID);
        }
    }

    private boolean free(float x, float z) {
        for (int i = 1; i < boxes.size(); i++) {
            Box b = boxes.get(i);
            if (b.y1 > 0.2f && x > b.x0 - 1 && x < b.x1 + 1 && z > b.z0 - 1 && z < b.z1 + 1) return false;
        }
        return true;
    }

    private void house(float x, float z, int wall, int roof) {
        add(x, 4, z, 6, 4, 6, wall, Box.SOLID);
        add(x, 4.6f, z, 6.8f, 0.6f, 6.8f, roof, Box.SOLID);
        add(x, 2.4f, z + 3.05f, 1.6f, 2.4f, 0.1f, 0x5D4037, Box.SOLID);
        add(x - 2, 2.8f, z + 3.05f, 1, 1, 0.1f, 0xD6F4FF, Box.SOLID);
        add(x + 2, 2.8f, z + 3.05f, 1, 1, 0.1f, 0xD6F4FF, Box.SOLID);
    }

    // ---- Construir ----
    private void flat() {
        spawnY = 0.1f;
        spawnX = 0.5f;
        spawnZ = 8.5f;
        add(0, 0, 0, BW, 1, BW, 0x58B847, Box.SOLID);
    }

    static int index(int x, int y, int z) { return (y * BW + z) * BW + x; }

    static boolean inGrid(int x, int y, int z) {
        return x >= 0 && x < BW && z >= 0 && z < BW && y >= 0 && y < BH;
    }

    /** Coordenadas de celda (la celda 0 empieza en -BW/2). */
    boolean solidCell(int x, int y, int z) {
        return voxels != null && inGrid(x, y, z) && voxels[index(x, y, z)] != 0;
    }
}
