package com.safarifoto;

import java.util.Random;

/** El paisaje (terreno, agua, arboles, rocas) y los modelos de las criaturas. */
final class World {
    static final float R = 70f;            // radio de la ruta del carrito
    static final float WATER = -1.1f;
    static final String[] NAMES = {"Pomi", "Tuko", "Blup", "Pino"};

    static float rawHeight(float x, float z) {
        return 2.2f * (float) (Math.sin(x * .045 + 1) * Math.cos(z * .04))
                + 1.2f * (float) (Math.sin(x * .13) * Math.sin(z * .11));
    }

    /** Altura del suelo; cerca de la ruta es mas plano para que el recorrido sea suave. */
    static float height(float x, float z) {
        float r = (float) Math.sqrt(x * x + z * z);
        float f = Math.min(1, Math.abs(r - R) / 12f);
        return rawHeight(x, z) * (.3f + .7f * f);
    }

    static Mesh buildWorld() {
        Mesh m = new Mesh();
        Random rnd = new Random(7);
        // terreno
        m.up();
        m.jit = .05f;
        int cells = 60;
        float cell = 4f, o = -cells * cell / 2;
        for (int i = 0; i < cells; i++) {
            for (int j = 0; j < cells; j++) {
                float x0 = o + i * cell, z0 = o + j * cell, x1 = x0 + cell, z1 = z0 + cell;
                float[] a = Mesh.p(x0, height(x0, z0), z0), b = Mesh.p(x1, height(x1, z0), z0);
                float[] c = Mesh.p(x1, height(x1, z1), z1), d = Mesh.p(x0, height(x0, z1), z1);
                float[] col1 = ground((a[1] + b[1] + c[1]) / 3, x0, z0);
                float[] col2 = ground((a[1] + c[1] + d[1]) / 3, x0, z0);
                m.tri(a, d, c, col1[0], col1[1], col1[2]);
                m.tri(a, c, b, col2[0], col2[1], col2[2]);
            }
        }
        // agua
        m.up();
        m.jit = 0;
        m.quad(Mesh.p(-260, WATER, -260), Mesh.p(-260, WATER, 260), Mesh.p(260, WATER, 260), Mesh.p(260, WATER, -260),
                .20f, .48f, .78f);
        m.jit = .07f;
        // arboles
        for (int k = 0; k < 260; k++) {
            float x = (rnd.nextFloat() * 2 - 1) * 115, z = (rnd.nextFloat() * 2 - 1) * 115;
            float r = (float) Math.sqrt(x * x + z * z);
            float h = height(x, z);
            if (Math.abs(r - R) < 4 || h < -.1f) continue;
            float s = .8f + rnd.nextFloat() * .8f;
            float t = rnd.nextFloat();
            m.cylinder(x, h, z, .22f * s, 1.5f * s, 6, .45f, .30f, .16f);
            if (t < .6f) {
                m.cone(x, h + 1.0f * s, z, 1.5f * s, 2.6f * s, 8, .16f, .50f + rnd.nextFloat() * .1f, .22f);
                m.cone(x, h + 2.4f * s, z, 1.1f * s, 2.2f * s, 8, .20f, .58f, .25f);
            } else {
                m.ellipsoid(x, h + 2.4f * s, z, 1.5f * s, 1.3f * s, 1.5f * s, 8, 5, .30f + rnd.nextFloat() * .15f, .66f, .25f);
            }
        }
        // rocas
        for (int k = 0; k < 70; k++) {
            float x = (rnd.nextFloat() * 2 - 1) * 110, z = (rnd.nextFloat() * 2 - 1) * 110;
            float r = (float) Math.sqrt(x * x + z * z);
            float h = height(x, z);
            if (Math.abs(r - R) < 3 || h < -.4f) continue;
            float s = .5f + rnd.nextFloat() * 1.3f;
            float g = .45f + rnd.nextFloat() * .15f;
            m.ellipsoid(x, h + .2f * s, z, 1.1f * s, .7f * s, .9f * s, 6, 3, g, g, g * .95f);
        }
        // flores
        for (int k = 0; k < 160; k++) {
            float x = (rnd.nextFloat() * 2 - 1) * 100, z = (rnd.nextFloat() * 2 - 1) * 100;
            float h = height(x, z);
            if (h < .2f) continue;
            float[][] cols = {{.95f, .35f, .45f}, {.98f, .85f, .25f}, {.95f, .95f, .95f}, {.65f, .4f, .95f}};
            float[] c = cols[rnd.nextInt(4)];
            m.cylinder(x, h, z, .03f, .35f, 4, .2f, .55f, .2f);
            m.ellipsoid(x, h + .42f, z, .16f, .1f, .16f, 6, 3, c[0], c[1], c[2]);
        }
        return m;
    }

    private static float[] ground(float h, float x, float z) {
        float n = (float) (Math.sin(x * .31) * Math.cos(z * .27)) * .08f;
        if (h < WATER + .25f) return new float[]{.55f, .50f, .35f};
        if (h < .15f) return new float[]{.84f, .77f, .54f};
        if (h < 2.2f) return new float[]{.34f + n, .64f + n, .25f};
        if (h < 3.2f) return new float[]{.26f + n, .52f + n, .21f};
        return new float[]{.52f, .50f, .46f};
    }

    /** Modelos de criaturas originales; miran hacia +Z y tienen los pies en y = 0. */
    static Mesh species(int id) {
        Mesh m = new Mesh();
        m.jit = .04f;
        switch (id) {
            case 0: {   // Pomi: bolita verde con hojas
                m.ellipsoid(0, .55f, 0, .55f, .5f, .5f, 10, 6, .45f, .85f, .40f);
                m.ellipsoid(0, .42f, .22f, .35f, .3f, .3f, 8, 5, .80f, .95f, .60f);
                m.ellipsoid(-.2f, .78f, .42f, .12f, .12f, .08f, 6, 4, 1, 1, 1);
                m.ellipsoid(.2f, .78f, .42f, .12f, .12f, .08f, 6, 4, 1, 1, 1);
                m.ellipsoid(-.2f, .78f, .48f, .06f, .07f, .04f, 5, 3, .05f, .05f, .08f);
                m.ellipsoid(.2f, .78f, .48f, .06f, .07f, .04f, 5, 3, .05f, .05f, .08f);
                m.cone(-.3f, .9f, 0, .16f, .55f, 5, .18f, .62f, .22f);
                m.cone(.3f, .9f, 0, .16f, .55f, 5, .18f, .62f, .22f);
                m.ellipsoid(-.25f, .08f, .15f, .16f, .09f, .22f, 6, 3, .45f, .32f, .18f);
                m.ellipsoid(.25f, .08f, .15f, .16f, .09f, .22f, 6, 3, .45f, .32f, .18f);
                break;
            }
            case 1: {   // Tuko: zorrito naranja
                m.ellipsoid(0, .72f, 0, .4f, .42f, .68f, 10, 6, .95f, .55f, .20f);
                m.ellipsoid(0, 1.0f, .62f, .33f, .3f, .33f, 9, 6, .96f, .58f, .22f);
                m.ellipsoid(0, .93f, .93f, .15f, .12f, .17f, 7, 4, .98f, .90f, .75f);
                m.ellipsoid(0, .95f, 1.08f, .05f, .04f, .04f, 5, 3, .05f, .05f, .08f);
                m.cone(-.2f, 1.22f, .58f, .12f, .42f, 5, .55f, .25f, .10f);
                m.cone(.2f, 1.22f, .58f, .12f, .42f, 5, .55f, .25f, .10f);
                m.ellipsoid(-.13f, 1.06f, .88f, .05f, .05f, .03f, 5, 3, .05f, .05f, .08f);
                m.ellipsoid(.13f, 1.06f, .88f, .05f, .05f, .03f, 5, 3, .05f, .05f, .08f);
                m.ellipsoid(0, .8f, -.85f, .18f, .2f, .5f, 8, 5, .96f, .56f, .20f);
                m.ellipsoid(0, .84f, -1.32f, .16f, .17f, .22f, 7, 4, 1, 1, 1);
                for (int sx = -1; sx <= 1; sx += 2)
                    for (int sz = -1; sz <= 1; sz += 2)
                        m.cylinder(sx * .24f, 0, sz * .4f, .09f, .45f, 5, .40f, .24f, .12f);
                break;
            }
            case 2: {   // Blup: gelatina azul con antena
                m.ellipsoid(0, .55f, 0, .7f, .6f, .7f, 10, 6, .35f, .55f, .95f);
                m.ellipsoid(-.2f, .85f, -.1f, .3f, .2f, .3f, 7, 4, .60f, .78f, 1f);
                m.ellipsoid(-.23f, .72f, .56f, .15f, .16f, .09f, 6, 4, 1, 1, 1);
                m.ellipsoid(.23f, .72f, .56f, .15f, .16f, .09f, 6, 4, 1, 1, 1);
                m.ellipsoid(-.23f, .72f, .63f, .07f, .09f, .04f, 5, 3, .05f, .05f, .10f);
                m.ellipsoid(.23f, .72f, .63f, .07f, .09f, .04f, 5, 3, .05f, .05f, .10f);
                m.ellipsoid(0, .45f, .66f, .12f, .05f, .05f, 6, 3, .85f, .25f, .45f);
                m.cylinder(0, 1.05f, 0, .04f, .55f, 5, .90f, .40f, .60f);
                m.ellipsoid(0, 1.66f, 0, .13f, .13f, .13f, 7, 4, 1f, .85f, .20f);
                m.ellipsoid(-.35f, .06f, .1f, .2f, .08f, .25f, 6, 3, .45f, .30f, .75f);
                m.ellipsoid(.35f, .06f, .1f, .2f, .08f, .25f, 6, 3, .45f, .30f, .75f);
                break;
            }
            default: {  // Pino: pajarito amarillo
                m.ellipsoid(0, .9f, 0, .36f, .46f, .36f, 10, 6, 1f, .85f, .25f);
                m.ellipsoid(0, .78f, .18f, .24f, .3f, .2f, 8, 5, 1f, .95f, .65f);
                m.ellipsoid(0, 1.0f, .36f, .09f, .07f, .16f, 6, 4, .98f, .50f, .15f);
                m.ellipsoid(-.16f, 1.12f, .28f, .05f, .06f, .04f, 5, 3, .05f, .05f, .08f);
                m.ellipsoid(.16f, 1.12f, .28f, .05f, .06f, .04f, 5, 3, .05f, .05f, .08f);
                m.ellipsoid(-.4f, .92f, 0, .09f, .3f, .3f, 6, 4, .98f, .65f, .20f);
                m.ellipsoid(.4f, .92f, 0, .09f, .3f, .3f, 6, 4, .98f, .65f, .20f);
                m.ellipsoid(0, 1.42f, -.05f, .08f, .16f, .08f, 5, 3, .98f, .50f, .15f);
                m.cylinder(-.12f, 0, 0, .04f, .5f, 4, .98f, .50f, .15f);
                m.cylinder(.12f, 0, 0, .04f, .5f, 4, .98f, .50f, .15f);
                break;
            }
        }
        return m;
    }
}
