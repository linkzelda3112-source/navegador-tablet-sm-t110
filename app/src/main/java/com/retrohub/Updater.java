package com.retrohub;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Busca versiones nuevas en los Releases de GitHub (etiquetas "retrohub-N", donde N es el numero de
 * compilacion = versionCode de la app), las descarga y abre el instalador de Android.
 */
final class Updater {
    static final String REPO = "linkzelda3112-source/navegador-tablet-sm-t110";
    static final String PAGE = "https://github.com/" + REPO + "/releases";
    private static final String PREFIX = "retrohub-";
    private static final String ASSET = "RetroHub.apk";

    static final class Info {
        int build;
        String name = "", notes = "", url = "";
        long size;
    }

    interface Callback { void result(Info newer, String error); }
    interface Progress { void percent(int p); }
    interface Done { void done(File apk, String error); }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static int installedBuild(Context c) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return p.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    static String installedName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** Pregunta a GitHub en segundo plano; newer es null si ya tienes la ultima (o si hubo error). */
    static void check(final Context c, final Callback cb) {
        final int mine = installedBuild(c);
        new Thread(new Runnable() {
            @Override
            public void run() {
                Info best = null;
                String err = null;
                try {
                    byte[] data = get("https://api.github.com/repos/" + REPO + "/releases?per_page=40", 0);
                    JSONArray arr = new JSONArray(new String(data, "UTF-8"));
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject r = arr.getJSONObject(i);
                        String tag = r.optString("tag_name", "");
                        if (!tag.startsWith(PREFIX) || r.optBoolean("draft") || r.optBoolean("prerelease")) continue;
                        int build;
                        try {
                            build = Integer.parseInt(tag.substring(PREFIX.length()));
                        } catch (NumberFormatException e) {
                            continue;
                        }
                        if (build <= mine || (best != null && build <= best.build)) continue;
                        JSONArray assets = r.optJSONArray("assets");
                        if (assets == null) continue;
                        for (int k = 0; k < assets.length(); k++) {
                            JSONObject a = assets.getJSONObject(k);
                            if (ASSET.equals(a.optString("name"))) {
                                Info n = new Info();
                                n.build = build;
                                n.name = r.optString("name", tag);
                                n.notes = r.optString("body", "");
                                n.url = a.optString("browser_download_url", "");
                                n.size = a.optLong("size", 0);
                                if (n.url.length() > 0) best = n;
                            }
                        }
                    }
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName() + (t.getMessage() != null ? ": " + t.getMessage() : "");
                }
                final Info result = best;
                final String error = err;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.result(result, error);
                    }
                });
            }
        }, "buscar-actualizacion").start();
    }

    /** Baja el APK a la carpeta de la app y avisa; el progreso llega en el hilo principal. */
    static void download(final Context c, final Info info, final Progress progress, final Done done) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                File out = null;
                String err = null;
                try {
                    File dir = c.getExternalFilesDir(null);
                    if (dir == null) throw new IOException("No hay memoria externa disponible");
                    out = new File(dir, "RetroHub-" + info.build + ".apk");
                    save(info.url, out, info.size, progress, 0);
                    if (info.size > 0 && out.length() != info.size)
                        throw new IOException("La descarga quedó incompleta");
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName() + (t.getMessage() != null ? ": " + t.getMessage() : "");
                    out = null;
                }
                final File f = out;
                final String error = err;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        done.done(f, error);
                    }
                });
            }
        }, "bajar-actualizacion").start();
    }

    /** Abre el instalador de Android con el APK descargado. */
    static void install(Context c, File apk) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(Uri.fromFile(apk), "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }

    // ---------- red ----------

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        if (c instanceof HttpsURLConnection) {
            SSLSocketFactory f = tls12();
            if (f != null) ((HttpsURLConnection) c).setSSLSocketFactory(f);
        }
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "RetroHub");
        c.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream, */*");
        return c;
    }

    private static byte[] get(String url, int hops) throws IOException {
        HttpURLConnection c = open(url);
        try {
            int code = c.getResponseCode();
            if (code >= 301 && code <= 307 && code != 304 && hops < 5) {
                String to = c.getHeaderField("Location");
                if (to == null) throw new IOException("Redirección sin destino");
                return get(new URL(new URL(url), to).toString(), hops + 1);
            }
            if (code != 200) throw new IOException("GitHub respondió " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
                total += n;
                if (total > 4 * 1024 * 1024) throw new IOException("Respuesta demasiado grande");
            }
            return bo.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    private static void save(String url, File out, long expected, final Progress progress, int hops)
            throws IOException {
        HttpURLConnection c = open(url);
        try {
            int code = c.getResponseCode();
            if (code >= 301 && code <= 307 && code != 304 && hops < 6) {
                String to = c.getHeaderField("Location");
                if (to == null) throw new IOException("Redirección sin destino");
                save(new URL(new URL(url), to).toString(), out, expected, progress, hops + 1);
                return;
            }
            if (code != 200) throw new IOException("La descarga respondió " + code);
            long total = c.getContentLength() > 0 ? c.getContentLength() : expected;
            InputStream in = c.getInputStream();
            File tmp = new File(out.getPath() + ".part");
            FileOutputStream os = new FileOutputStream(tmp);
            try {
                byte[] buf = new byte[32 * 1024];
                int n;
                long done = 0, lastPost = 0;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                    done += n;
                    long now = System.currentTimeMillis();
                    if (total > 0 && now - lastPost > 200) {
                        lastPost = now;
                        final int p = (int) Math.min(100, done * 100 / total);
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                progress.percent(p);
                            }
                        });
                    }
                }
            } finally {
                os.close();
                in.close();
            }
            if (out.exists()) out.delete();
            if (!tmp.renameTo(out)) throw new IOException("No se pudo guardar el archivo");
        } finally {
            c.disconnect();
        }
    }

    // ---------- TLS 1.2 en Android 4.x (viene apagado por defecto y GitHub lo exige) ----------

    private static SSLSocketFactory tls12;
    private static boolean tlsTried;

    private static synchronized SSLSocketFactory tls12() {
        if (!tlsTried) {
            tlsTried = true;
            try {
                SSLContext ctx = SSLContext.getInstance("TLSv1.2");
                ctx.init(null, null, null);
                tls12 = new Tls12Factory(ctx.getSocketFactory());
            } catch (Exception e) {
                tls12 = null;
            }
        }
        return tls12;
    }

    private static final class Tls12Factory extends SSLSocketFactory {
        private final SSLSocketFactory base;

        Tls12Factory(SSLSocketFactory base) {
            this.base = base;
        }

        private Socket on(Socket s) {
            if (s instanceof SSLSocket) {
                ((SSLSocket) s).setEnabledProtocols(new String[]{"TLSv1.2", "TLSv1.1", "TLSv1"});
            }
            return s;
        }

        @Override public String[] getDefaultCipherSuites() { return base.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return base.getSupportedCipherSuites(); }

        @Override
        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            return on(base.createSocket(s, host, port, autoClose));
        }

        @Override
        public Socket createSocket(String host, int port) throws IOException {
            return on(base.createSocket(host, port));
        }

        @Override
        public Socket createSocket(String host, int port, InetAddress la, int lp) throws IOException {
            return on(base.createSocket(host, port, la, lp));
        }

        @Override
        public Socket createSocket(InetAddress host, int port) throws IOException {
            return on(base.createSocket(host, port));
        }

        @Override
        public Socket createSocket(InetAddress a, int port, InetAddress la, int lp) throws IOException {
            return on(base.createSocket(a, port, la, lp));
        }
    }
}
