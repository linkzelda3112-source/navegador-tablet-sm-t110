package com.j2meplay.rt;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Datos de un juego instalado en la biblioteca. */
public final class GameInfo {
    public String id;
    public String name = "Juego";
    public String vendor = "";
    public String version = "";
    public String mainClass = "";
    public String iconPath = "";
    public String jarFileName = "";
    public File dir;

    public File jarFile() { return new File(dir, "game.jar"); }
    public File dexFile() { return new File(dir, "classes-dex.jar"); }
    public File iconFile() { return new File(dir, "icon.png"); }
    public File infoFile() { return new File(dir, "info.properties"); }
    public File logFile() { return new File(dir, "log.txt"); }
    public File dataDir() { return new File(dir, "data"); }
    public File settingsFile() { return new File(dir, "settings.properties"); }
    public File propsFile() { return new File(dir, "manifest.properties"); }

    public boolean isConverted() { return dexFile().exists() && dexFile().length() > 0; }

    public static GameInfo load(File dir) {
        File f = new File(dir, "info.properties");
        if (!f.exists()) return null;
        Properties p = new Properties();
        try {
            FileInputStream in = new FileInputStream(f);
            try { p.load(in); } finally { in.close(); }
        } catch (IOException e) { return null; }
        GameInfo g = new GameInfo();
        g.dir = dir;
        g.id = dir.getName();
        g.name = p.getProperty("name", "Juego");
        g.vendor = p.getProperty("vendor", "");
        g.version = p.getProperty("version", "");
        g.mainClass = p.getProperty("mainClass", "");
        g.iconPath = p.getProperty("icon", "");
        g.jarFileName = p.getProperty("jarFileName", "");
        return g;
    }

    public void save() throws IOException {
        Properties p = new Properties();
        p.setProperty("name", name);
        p.setProperty("vendor", vendor);
        p.setProperty("version", version);
        p.setProperty("mainClass", mainClass);
        p.setProperty("icon", iconPath);
        p.setProperty("jarFileName", jarFileName);
        FileOutputStream out = new FileOutputStream(infoFile());
        try { p.store(out, "J2ME Play"); } finally { out.close(); }
    }

    /** Atributos del manifiesto guardados al importar (para MIDlet.getAppProperty). */
    public Map<String, String> loadManifestProps() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        Properties p = new Properties();
        try {
            FileInputStream in = new FileInputStream(propsFile());
            try { p.load(in); } finally { in.close(); }
        } catch (IOException ignored) {}
        for (String k : p.stringPropertyNames()) m.put(k, p.getProperty(k));
        return m;
    }

    // ------------------------------------------------------------ manifiesto

    /** Lee META-INF/MANIFEST.MF del jar (con lineas de continuacion). */
    public static Map<String, String> readManifest(File jar) throws IOException {
        Map<String, String> out = new LinkedHashMap<String, String>();
        ZipFile z = new ZipFile(jar);
        try {
            ZipEntry e = z.getEntry("META-INF/MANIFEST.MF");
            if (e == null) return out;
            InputStream in = z.getInputStream(e);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line, key = null;
            StringBuilder val = null;
            while ((line = r.readLine()) != null) {
                if (line.startsWith(" ") && key != null) { val.append(line.substring(1)); continue; }
                if (key != null) out.put(key, val.toString().trim());
                key = null;
                int i = line.indexOf(':');
                if (i > 0) { key = line.substring(0, i).trim(); val = new StringBuilder(line.substring(i + 1)); }
            }
            if (key != null) out.put(key, val.toString().trim());
        } finally { z.close(); }
        return out;
    }

    /** Rellena nombre, clase principal e icono desde el manifiesto. */
    public void fillFromManifest(Map<String, String> mf) {
        String n = mf.get("MIDlet-Name");
        if (n != null && n.length() > 0) name = n;
        vendor = mf.containsKey("MIDlet-Vendor") ? mf.get("MIDlet-Vendor") : "";
        version = mf.containsKey("MIDlet-Version") ? mf.get("MIDlet-Version") : "";
        String m1 = mf.get("MIDlet-1");
        if (m1 != null) {
            String[] parts = m1.split(",");
            if (parts.length >= 1 && parts[0].trim().length() > 0 && (n == null || n.length() == 0)) name = parts[0].trim();
            if (parts.length >= 2) iconPath = parts[1].trim();
            if (parts.length >= 3) mainClass = parts[2].trim();
        }
        if (iconPath.length() == 0 && mf.containsKey("MIDlet-Icon")) iconPath = mf.get("MIDlet-Icon");
    }

    public static void writeProps(File f, Map<String, String> m) throws IOException {
        Properties p = new Properties();
        for (Map.Entry<String, String> e : m.entrySet()) p.setProperty(e.getKey(), e.getValue());
        FileOutputStream out = new FileOutputStream(f);
        try { p.store(out, null); } finally { out.close(); }
    }
}
