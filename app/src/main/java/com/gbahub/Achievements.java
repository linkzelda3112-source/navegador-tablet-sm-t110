package com.gbahub;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.gbahub.core.Gba;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Logros de Super Mario Advance 2 (Super Mario World). Se detectan leyendo la RAM del juego mientras corre.
 * Solo funcionan con la versión USA (código AA2E): las direcciones de memoria son las de esa versión.
 * Cada logro tiene una condición ("live") o queda como «próximamente» hasta ubicar su dirección de memoria.
 */
final class Achievements {
    static final int BRONZE = 0, SILVER = 1, GOLD = 2, PLATINUM = 3;
    static final String CODE = "AA2E";

    static final class Def {
        final String id, title, desc;
        final int tier;
        final boolean live;

        Def(String id, int tier, String title, String desc, boolean live) {
            this.id = id;
            this.tier = tier;
            this.title = title;
            this.desc = desc;
            this.live = live;
        }
    }

    static final Def[] ALL = {
            new Def("b1", BRONZE, "Primer salto en Dinosaur Land", "Completa Yoshi's Island 1.", false),
            new Def("b2", BRONZE, "Amigo verde", "Sube por primera vez a Yoshi y cómete un enemigo con su lengua.", false),
            new Def("b3", BRONZE, "Capa al viento", "Consigue una Pluma y realiza tu primer vuelo planeado.", false),
            new Def("b4", BRONZE, "Cazador de monedas", "Junta las 5 Monedas Dragón en un mismo nivel.", true),
            new Def("b5", BRONZE, "Hermano menor al rescate", "Selecciona a Luigi en el mapa y completa cualquier fase con él.", false),
            new Def("b6", BRONZE, "Casa encantada", "Termina tu primera Casa Fantasma (Ghost House).", false),
            new Def("b7", BRONZE, "Llave y cerradura", "Encuentra una cerradura y su llave para abrir una salida secreta.", false),
            new Def("s1", SILVER, "Domador de Reznor", "Derrota al jefe de la primera fortaleza.", false),
            new Def("s2", SILVER, "Tiro de giro", "Aplasta un bloque giratorio o un enemigo espinoso con el salto giro.", false),
            new Def("s3", SILVER, "Yoshi de colores", "Alimenta a un Yoshi con caparazones de colores para activar sus habilidades.", false),
            new Def("s4", SILVER, "Star Road abierto", "Accede por primera vez a la Star Road.", true),
            new Def("s5", SILVER, "Récord en Mario Bros.", "Consigue una racha o puntuación alta en el minijuego Mario Bros.", false),
            new Def("g1", GOLD, "Rey de Dinosaur Land", "Derrota a Bowser en el castillo final y rescata a la Princesa Peach.", true),
            new Def("g2", GOLD, "Explorador de Star World", "Completa todas las fases de Star World y desbloquea la Special Zone.", false),
            new Def("g3", GOLD, "Maestro de los secretos", "Encuentra las 96 salidas del juego.", false),
            new Def("g4", GOLD, "Coleccionista obsesivo", "Reúne todas las Monedas Dragón de todo el juego.", false),
            new Def("g5", GOLD, "Sin save states", "Derrota a un jefe o pasa un castillo difícil sin cargar estados guardados.", false),
            new Def("p1", PLATINUM, "Leyenda de Super Mario Advance 2", "Desbloquea todos los demás logros del juego.", true),
    };

    static String tierName(int t) {
        return t == BRONZE ? "Bronce" : t == SILVER ? "Plata" : t == GOLD ? "Oro" : "Platino";
    }

    static int tierColor(int t) {
        return t == BRONZE ? 0xFFD08A4E : t == SILVER ? 0xFFC9D1E0 : t == GOLD ? 0xFFFFC94A : 0xFF8FE3FF;
    }

    static boolean supports(String gameCode) {
        return CODE.equals(gameCode);
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("achievements", Context.MODE_PRIVATE);
    }

    /** Fecha de desbloqueo (ms) o 0 si sigue bloqueado. */
    static long unlockedAt(Context c, String gameId, String id) {
        return sp(c).getLong(gameId + ":" + id, 0);
    }

    static int unlockedCount(Context c, String gameId) {
        int n = 0;
        for (Def d : ALL) if (unlockedAt(c, gameId, d.id) > 0) n++;
        return n;
    }

    // ------------------------------------------------------------------ detección durante el juego

    private final Context ctx;
    private final String gameId;
    private final boolean enabled;
    private final Set<String> done = new HashSet<>();
    /** True si en esta sesión se usó avance rápido o se cargó un estado (no cuenta como «modo difícil»). */
    volatile boolean assisted;

    Achievements(Context c, Library.Game g, String code) {
        ctx = c;
        gameId = g.id;
        enabled = supports(code);
        for (Def d : ALL) if (unlockedAt(c, gameId, d.id) > 0) done.add(d.id);
    }

    boolean enabled() {
        return enabled;
    }

    /** Lee la RAM y devuelve los logros que se acaban de lograr. Llamar cada pocos cuadros desde el hilo del emulador. */
    List<Def> check(Gba g) {
        List<Def> out = new ArrayList<>();
        if (!enabled) return out;
        // direcciones de la versión USA (Data Crystal: «Super Mario World: Super Mario Advance 2/RAM map»)
        if (!done.contains("b4") && g.peek8(0x030054C9) >= 5) unlock("b4", out);
        if (!done.contains("s4") && g.peek8(0x030042FE) == 6) unlock("s4", out);
        if (!done.contains("g1") && g.peek8(0x030055C9) == 1) unlock("g1", out);
        if (!done.contains("p1")) {
            boolean all = true;
            for (Def d : ALL) if (d.tier != PLATINUM && !done.contains(d.id)) all = false;
            if (all) unlock("p1", out);
        }
        return out;
    }

    private void unlock(String id, List<Def> out) {
        done.add(id);
        sp(ctx).edit().putLong(gameId + ":" + id, System.currentTimeMillis())
                .putBoolean(gameId + ":" + id + ":hc", !assisted).apply();
        for (Def d : ALL) if (d.id.equals(id)) out.add(d);
    }

    // ------------------------------------------------------------------ pantalla de logros

    static void show(Context c, Library.Game g) {
        LinearLayout body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        boolean ok = supports(g.code);
        int n = unlockedCount(c, g.id);
        TextView head = Ui.text(c, ok ? n + " de " + ALL.length + " logros" : "Los logros funcionan con Super Mario Advance 2 (versión USA, código "
                + CODE + "). Este juego es «" + g.name + "» (" + (g.code == null || g.code.isEmpty() ? "?" : g.code) + ").", 13, Ui.MUTED, false);
        head.setPadding(Ui.dp(4), 0, Ui.dp(4), Ui.dp(10));
        body.addView(head);
        int lastTier = -1;
        for (Def d : ALL) {
            if (d.tier != lastTier) {
                lastTier = d.tier;
                TextView t = Ui.text(c, tierName(d.tier).toUpperCase(), 11, tierColor(d.tier), true);
                t.setLetterSpacing(0.12f);
                t.setPadding(Ui.dp(4), Ui.dp(12), 0, Ui.dp(4));
                body.addView(t);
            }
            body.addView(row(c, g, d, ok));
        }
        Dialog dlg = Ui.sheet(c, "Logros · " + g.name, body);
        dlg.show();
    }

    private static android.view.View row(Context c, Library.Game g, Def d, boolean supported) {
        long at = unlockedAt(c, g.id, d.id);
        boolean got = at > 0;
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        row.setBackground(Ui.panel(got ? 0xFF2B2552 : Ui.SURFACE2, 16));
        TextView medal = Ui.text(c, got ? "★" : "☆", 22, got ? tierColor(d.tier) : 0xFF5E5882, true);
        medal.setGravity(Gravity.CENTER);
        row.addView(medal, new LinearLayout.LayoutParams(Ui.dp(34), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.text(c, d.title, 14, got ? Ui.TEXT : 0xFFB9B3D9, true));
        TextView desc = Ui.text(c, d.desc, 12, Ui.MUTED, false);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dl.topMargin = Ui.dp(3);
        col.addView(desc, dl);
        String status = got ? "Desbloqueado el " + DateFormat.format("d MMM yyyy", at)
                + (sp(c).getBoolean(g.id + ":" + d.id + ":hc", false) ? "  ·  modo difícil" : "")
                : !d.live ? "Próximamente: aún no se detecta" : null;
        if (status != null) {
            TextView st = Ui.text(c, status, 11, got ? tierColor(d.tier) : 0xFF7F78A8, false);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.topMargin = Ui.dp(4);
            col.addView(st, sl);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(8);
        row.setLayoutParams(lp);
        if (!supported) row.setAlpha(0.55f);
        return row;
    }
}
