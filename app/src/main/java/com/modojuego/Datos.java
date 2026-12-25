package com.modojuego;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Biblioteca de juegos y ajustes, guardados en SharedPreferences. */
final class Datos {
    static final String APP = "app", PSP = "psp", ROM = "rom", EMU = "emu";

    static final class Juego {
        String tipo = APP, nombre = "", paquete = "", uri = "", caratula = "";
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("modo", Context.MODE_PRIVATE);
    }

    static boolean activo(Context c) {
        return prefs(c).getBoolean("activo", false);
    }

    static List<Juego> cargar(Context c) {
        List<Juego> lista = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("juegos", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Juego j = new Juego();
                j.tipo = o.optString("tipo", APP);
                j.nombre = o.optString("nombre");
                j.paquete = o.optString("paquete");
                j.uri = o.optString("uri");
                j.caratula = o.optString("caratula");
                lista.add(j);
            }
        } catch (JSONException e) {
            lista.clear();
        }
        return lista;
    }

    static void guardar(Context c, List<Juego> lista) {
        JSONArray a = new JSONArray();
        try {
            for (Juego j : lista) {
                a.put(new JSONObject().put("tipo", j.tipo).put("nombre", j.nombre)
                        .put("paquete", j.paquete).put("uri", j.uri).put("caratula", j.caratula));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs(c).edit().putString("juegos", a.toString()).apply();
    }
}
