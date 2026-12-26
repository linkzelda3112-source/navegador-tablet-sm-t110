package com.modojuego;

import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Carátulas de PSP del repositorio libre libretro-thumbnails, emparejadas por nombre. */
final class Caratulas {
    private static final String BASE =
            "https://thumbnails.libretro.com/Sony%20-%20PlayStation%20Portable/Named_Boxarts/";
    private static final Pattern ENLACE = Pattern.compile("href=\"([^\"?]+\\.png)\"");
    private static List<String> indice;

    private static InputStream abrir(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", Mediafire.AGENTE);
        c.setConnectTimeout(20000);
        c.setReadTimeout(20000);
        if (c.getResponseCode() != 200) throw new IOException("Respuesta " + c.getResponseCode());
        return c.getInputStream();
    }

    private static void copiar(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[16384];
        int n, total = 0;
        while ((n = in.read(b)) > 0 && (total += n) < 8_000_000) out.write(b, 0, n);
    }

    private static synchronized List<String> indice() throws IOException {
        if (indice == null) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = abrir(BASE)) {
                copiar(in, out);
            }
            List<String> l = new ArrayList<>();
            Matcher m = ENLACE.matcher(out.toString("UTF-8"));
            while (m.find()) l.add(m.group(1));
            indice = l;
        }
        return indice;
    }

    private static Set<String> palabras(String nombre) {
        String s = Normalizer.normalize(nombre, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase().replaceAll("\\([^)]*\\)|\\[[^\\]]*\\]", " ").replace("'", "")
                .replaceAll("[^a-z0-9]+", " ").trim();
        Set<String> r = new HashSet<>(Arrays.asList(s.split(" ")));
        r.removeAll(Arrays.asList("", "the", "of", "a", "and", "psp", "usa", "eur", "esp"));
        return r;
    }

    private static String mejor(String nombre) throws IOException {
        Set<String> busco = palabras(nombre);
        String elegido = null;
        double puntos = 0.6;
        for (String href : indice()) {
            String n = URLDecoder.decode(href.replace("+", "%2B"), "UTF-8");
            Set<String> otras = palabras(n.substring(0, n.length() - 4));
            Set<String> comunes = new HashSet<>(busco);
            comunes.retainAll(otras);
            if (comunes.isEmpty()) continue;
            double p = 2.0 * comunes.size() / (busco.size() + otras.size());
            // Desempate: región y que no sea demo.
            if (n.contains("(USA")) p += 0.003;
            else if (n.contains("(Europe")) p += 0.002;
            if (n.contains("Demo") || n.contains("Beta")) p -= 0.01;
            if (p > puntos) {
                puntos = p;
                elegido = href;
            }
        }
        return elegido;
    }

    /** Descarga la carátula y devuelve su ruta; "" si no hay ninguna parecida. */
    static String buscar(String nombre, File carpeta) throws IOException {
        String href = mejor(nombre);
        if (href == null) return "";
        return bajar(BASE + href, nombre, carpeta);
    }

    static String bajar(String url, String nombre, File carpeta) throws IOException {
        carpeta.mkdirs();
        File destino = new File(carpeta, "web-" + Integer.toHexString((nombre + url).hashCode()) + ".img");
        File parcial = new File(destino.getPath() + ".tmp");
        try (InputStream in = abrir(Uri.encode(url, ":/%?=&#-_.!~*'()+,;@$"));
             FileOutputStream out = new FileOutputStream(parcial)) {
            copiar(in, out);
        }
        if (!parcial.renameTo(destino)) throw new IOException("No se pudo guardar la carátula");
        return destino.getAbsolutePath();
    }
}
