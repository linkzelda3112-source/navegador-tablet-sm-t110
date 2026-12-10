package com.kofhub;

import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lee el indice de carpetas de libretro-thumbnails y busca por palabras. */
final class Thumbnails {
    private static final Pattern LINK = Pattern.compile("href=\"([^\"/?]+)\\.png\"", Pattern.CASE_INSENSITIVE);

    static List<String> names(String html) {
        List<String> out = new ArrayList<>();
        for (Matcher m = LINK.matcher(html); m.find(); ) {
            try {
                // En una ruta "+" es literal, no un espacio
                out.add(URLDecoder.decode(m.group(1).replace("+", "%2B").replace("&amp;", "&"), "UTF-8"));
            } catch (Exception ignored) { }
        }
        return out;
    }

    private static String plain(String s) {
        return s.toLowerCase(Locale.ROOT).replace("'", "").replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** Nombres que contienen todas las palabras; primero los mas cortos (el original). */
    static List<String> match(List<String> names, String query, int limit) {
        String[] words = plain(query).split(" ");
        List<String> out = new ArrayList<>();
        if (words[0].isEmpty() || limit <= 0) return out;
        for (String name : names) {
            String p = " " + plain(name) + " ";
            boolean all = true;
            for (String w : words) all &= p.contains(w);
            if (all) out.add(name);
        }
        out.sort((a, b) -> a.length() - b.length());
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }
}
