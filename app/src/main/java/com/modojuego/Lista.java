package com.modojuego;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Archivo .txt con los juegos, uno por línea:
 *   Nombre del juego | enlace de MediaFire | enlace de carátula (opcional)
 * También vale solo el enlace. Las líneas sin enlace (títulos, notas) se ignoran.
 */
final class Lista {
    static final class Linea {
        String nombre = "", enlace = "", caratula = "";
    }

    private static final Pattern URL = Pattern.compile("https?://[^\\s|]+");

    static List<Linea> leer(String texto) {
        List<Linea> r = new ArrayList<>();
        for (String s : texto.replace("\uFEFF", "").split("\\r?\\n")) {
            s = s.trim();
            if (s.startsWith("#")) continue;
            Linea l = new Linea();
            Matcher m = URL.matcher(s);
            int primero = -1;
            while (m.find()) {
                if (l.enlace.isEmpty() && Mediafire.esEnlace(m.group())) {
                    l.enlace = m.group();
                } else if (l.caratula.isEmpty()) {
                    l.caratula = m.group();
                }
                if (primero < 0) primero = m.start();
            }
            if (l.enlace.isEmpty()) continue;
            l.nombre = s.substring(0, primero).replaceAll("[|=:\\-\\s]+$", "").trim();
            r.add(l);
        }
        return r;
    }
}
