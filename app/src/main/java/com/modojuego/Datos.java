package com.modojuego;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Biblioteca de juegos de PSP y ajustes. */
final class Datos {
    static final class Juego {
        String nombre = "";
        /** Ruta del juego en el teléfono; vacía si no está descargado. */
        String ruta = "";
        /** Página de MediaFire de donde se puede volver a bajar; vacía si es un archivo local. */
        String enlace = "";
        String caratula = "";
        long peso;
        /** Identificador en DownloadManager; 0 si no se está descargando. */
        long descarga;

        boolean listo() {
            return !ruta.isEmpty() && new File(ruta).isFile();
        }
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
            String s = prefs(c).getString("psp", null);
            boolean viejo = s == null;
            JSONArray a = new JSONArray(viejo ? prefs(c).getString("juegos", "[]") : s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Juego j = new Juego();
                j.nombre = o.optString("nombre");
                j.caratula = o.optString("caratula");
                if (viejo) {
                    // De la versión 2 solo se conservan los juegos de PSP que ya eran archivos.
                    if (!o.optString("tipo").equals("emu") || !o.optString("paquete").equals("psp")) continue;
                    j.ruta = o.optString("uri");
                    j.peso = new File(j.ruta).length();
                    j.caratula = "";
                } else {
                    j.ruta = o.optString("ruta");
                    j.enlace = o.optString("enlace");
                    j.peso = o.optLong("peso");
                    j.descarga = o.optLong("descarga");
                }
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
                a.put(new JSONObject().put("nombre", j.nombre).put("ruta", j.ruta)
                        .put("enlace", j.enlace).put("caratula", j.caratula)
                        .put("peso", j.peso).put("descarga", j.descarga));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs(c).edit().putString("psp", a.toString()).apply();
    }
}
