package com.cubimundo;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

/** Lo que se guarda en la tablet. */
final class Profile {
    private final SharedPreferences p;

    Profile(Context c) { p = c.getSharedPreferences("cubimundo", Context.MODE_PRIVATE); }

    int coins() { return p.getInt("coins", 0); }

    void addCoins(int n) { p.edit().putInt("coins", coins() + n).apply(); }

    Look look() {
        Look l = new Look(p.getInt("skin", 0), p.getInt("shirt", 0), p.getInt("pants", 0), p.getInt("hat", 0));
        l.face = p.getInt("face", 0);
        return l;
    }

    void save(Look l) {
        p.edit().putInt("skin", l.skin).putInt("shirt", l.shirt)
                .putInt("pants", l.pants).putInt("hat", l.hat)
                .putInt("face", l.face).apply();
    }

    boolean owns(int hat) { return hat == 0 || p.getBoolean("hat" + hat, false); }

    boolean buy(int hat) {
        if (coins() < Look.HAT_PRICE[hat]) return false;
        p.edit().putInt("coins", coins() - Look.HAT_PRICE[hat]).putBoolean("hat" + hat, true).apply();
        return true;
    }

    /** Mejor tiempo del parkour en segundos, 0 si no hay. */
    float best() { return p.getFloat("best", 0); }

    void best(float s) {
        if (best() == 0 || s < best()) p.edit().putFloat("best", s).apply();
    }

    void loadBlocks(byte[] into) {
        String s = p.getString("blocks", null);
        if (s == null) return;
        byte[] d = Base64.decode(s, Base64.NO_WRAP);
        if (d.length == into.length) System.arraycopy(d, 0, into, 0, d.length);
    }

    void saveBlocks(byte[] b) {
        p.edit().putString("blocks", Base64.encodeToString(b, Base64.NO_WRAP)).apply();
    }
}
