package com.modojuego;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lee enlaces compartidos de MediaFire (archivo o carpeta). Se llama fuera del hilo principal. */
final class Mediafire {
    static final String AGENTE = "Mozilla/5.0 (Linux; Android 11) ModoJuego";

    static final class Archivo {
        String nombre, pagina;
        long peso;
    }

    private static final Pattern CARPETA = Pattern.compile("mediafire\\.com/(?:folder/|\\?sharekey=)([a-z0-9]+)");
    private static final Pattern DIRECTO = Pattern.compile("https://download[0-9]*\\.mediafire\\.com/[^\"'\\s<>]+");
    private static final Pattern OCULTO = Pattern.compile("data-scrambled-url=\"([A-Za-z0-9+/=]+)\"");

    static boolean esEnlace(String s) {
        return s.matches("https?://(www\\.)?mediafire\\.com/\\S+");
    }

    /** Texto de un archivo compartido (la lista .txt). */
    static String leerTexto(String pagina) throws IOException {
        return texto(abrir(directo(pagina)));
    }

    static boolean esJuego(String nombre) {
        return nombre.toLowerCase().matches(".*\\.(iso|cso|pbp|chd|zip)");
    }

    private static HttpURLConnection abrir(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url.replaceFirst("^http:", "https:")).openConnection();
        c.setRequestProperty("User-Agent", AGENTE);
        c.setConnectTimeout(20000);
        c.setReadTimeout(20000);
        if (c.getResponseCode() >= 400) throw new IOException("MediaFire respondió " + c.getResponseCode());
        return c;
    }

    private static String texto(HttpURLConnection c) throws IOException {
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0 && out.size() < 4_000_000) out.write(b, 0, n);
            return out.toString("UTF-8");
        }
    }

    /** Devuelve los juegos que hay en un enlace de archivo o de carpeta. */
    static List<Archivo> listar(String enlace) throws Exception {
        List<Archivo> lista = new ArrayList<>();
        Matcher m = CARPETA.matcher(enlace);
        if (m.find()) {
            for (int parte = 1; parte <= 20; parte++) {
                JSONObject r = new JSONObject(texto(abrir(
                        "https://www.mediafire.com/api/1.5/folder/get_content.php?content_type=files"
                                + "&response_format=json&chunk=" + parte + "&folder_key=" + m.group(1))))
                        .getJSONObject("response").getJSONObject("folder_content");
                JSONArray a = r.getJSONArray("files");
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    Archivo f = new Archivo();
                    f.nombre = o.getString("filename");
                    f.peso = o.optLong("size");
                    f.pagina = o.getJSONObject("links").getString("normal_download");
                    if (esJuego(f.nombre)) lista.add(f);
                }
                if (!"yes".equals(r.optString("more_chunks"))) break;
            }
        } else {
            lista.add(uno(enlace));
        }
        return lista;
    }

    private static final Pattern ARCHIVO = Pattern.compile(
            "mediafire\\.com/(?:file|file_premium|download)/([a-zA-Z0-9]+)(?:/([^/?#]+))?");

    /** Un solo archivo: el nombre sale del enlace; el tamaño se pregunta si se puede. */
    private static Archivo uno(String enlace) throws Exception {
        Matcher m = ARCHIVO.matcher(enlace);
        if (!m.find()) throw new IOException("No es un enlace de archivo ni de carpeta.");
        Archivo f = new Archivo();
        f.pagina = enlace;
        f.nombre = m.group(2) == null ? "" : nombreDe(m.group(2));
        try {
            JSONObject info = new JSONObject(texto(abrir(
                    "https://www.mediafire.com/api/1.5/file/get_info.php?response_format=json&quick_key="
                            + m.group(1)))).getJSONObject("response").getJSONObject("file_info");
            f.nombre = info.optString("filename", f.nombre);
            f.peso = info.optLong("size");
        } catch (Exception e) {
            // Sin tamaño se puede agregar igual; si el archivo no existe, se verá al descargar.
        }
        if (!esJuego(f.nombre)) {
            throw new IOException("El archivo no es .iso, .cso, .pbp, .chd ni .zip");
        }
        return f;
    }

    /** Saca el enlace de descarga (caduca, por eso se pide justo antes de bajar). */
    static String directo(String pagina) throws IOException {
        HttpURLConnection c = abrir(pagina);
        String tipo = c.getContentType();
        if (tipo != null && !tipo.startsWith("text/html")) {
            String url = c.getURL().toString();
            c.disconnect();
            return url;
        }
        String html = texto(c);
        Matcher m = DIRECTO.matcher(html);
        if (m.find()) return m.group().replace("&amp;", "&");
        m = OCULTO.matcher(html);
        if (m.find()) {
            return new String(Base64.decode(m.group(1), Base64.DEFAULT), StandardCharsets.UTF_8);
        }
        throw new IOException("No encontré la descarga. Revisa que el enlace sea público y sin contraseña.");
    }

    static String nombreDe(String url) throws IOException {
        String ultimo = url.split("\\?")[0];
        ultimo = ultimo.substring(ultimo.lastIndexOf('/') + 1);
        return URLDecoder.decode(ultimo, "UTF-8").replaceAll("[\\\\/:*?\"<>|]", "_");
    }
}
