package com.cubimundo;

/** Apariencia de un avatar. */
final class Look {
    static final int[] SKIN = {0xFFD7B0, 0xF1B98A, 0xC68642, 0x8D5524, 0xFFE14D, 0x7ED957};
    static final int[] SHIRT = {0x2980FF, 0xE74C3C, 0x2ECC71, 0x9B59B6, 0xF39C12, 0x222222, 0xFF69B4, 0xECF0F1};
    static final int[] PANTS = {0x2C3E50, 0x1F4FA0, 0x555555, 0x6D4C2F, 0x0E6655, 0x7D1935};
    static final String[] HATS = {"Sin sombrero", "Gorra", "Sombrero de copa", "Audífonos", "Cuernos", "Corona"};
    static final int[] HAT_PRICE = {0, 40, 80, 150, 250, 500};

    int skin, shirt, pants, hat, face;
    static final int FACES = 4;

    Look(int skin, int shirt, int pants, int hat) {
        this.skin = skin;
        this.shirt = shirt;
        this.pants = pants;
        this.hat = hat;
    }

    static Look bot(int i) {
        Look l = new Look(i == 1 ? 2 : i, 1 + i * 2, 2 + i, i == 0 ? 1 : i == 1 ? 2 : 4);
        l.face = i + 1;
        return l;
    }
}
