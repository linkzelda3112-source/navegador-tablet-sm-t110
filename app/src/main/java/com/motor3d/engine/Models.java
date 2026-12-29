package com.motor3d.engine;

import android.content.res.AssetManager;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import java.io.*;
import java.util.*;

/** Carga modelos .obj con su .mtl y sus imágenes. El modelo queda centrado y mide 1 en su lado mayor. */
class Models {
    private static class Material {
        float r = 1, g = 1, b = 1;
        Texture texture;
        boolean glow;
    }

    static Mesh[] load(AssetManager assets, String path) throws IOException {
        String dir = path.substring(0, path.lastIndexOf('/') + 1);
        List<float[]> v = new ArrayList<>(), vt = new ArrayList<>(), vn = new ArrayList<>();
        Map<String, Material> materials = new HashMap<>();
        Map<String, List<Float>> parts = new LinkedHashMap<>();
        Map<String, float[]> pivots = new HashMap<>();
        String current = "", part = "";
        for (String line : lines(assets, path)) {
            String[] t = line.split("\\s+");
            if (t[0].equals("v")) v.add(floats(t));
            else if (t[0].equals("#pivot")) pivots.put(t[1], new float[]{
                Float.parseFloat(t[2]), Float.parseFloat(t[3]), Float.parseFloat(t[4])});
            else if (t[0].equals("o")) part = rest(line);
            else if (t[0].equals("vt")) vt.add(floats(t));
            else if (t[0].equals("vn")) vn.add(floats(t));
            else if (t[0].equals("mtllib")) readMtl(assets, dir, rest(line), materials);
            else if (t[0].equals("usemtl")) current = rest(line);
            else if (t[0].equals("f")) {
                String key = part + "\n" + current;
                List<Float> out = parts.get(key);
                if (out == null) parts.put(key, out = new ArrayList<>());
                for (int i = 2; i < t.length - 1; i++) {
                    String[][] s = {t[1].split("/"), t[i].split("/"), t[i + 1].split("/")};
                    float[][] p = new float[3][];
                    for (int k = 0; k < 3; k++) p[k] = v.get(index(s[k][0], v.size()));
                    float[] flat = normal(p[0], p[1], p[2]);
                    for (int k = 0; k < 3; k++) {
                        float[] uv = s[k].length > 1 && !s[k][1].isEmpty() ? vt.get(index(s[k][1], vt.size())) : new float[]{0, 0};
                        float[] n = s[k].length > 2 ? vn.get(index(s[k][2], vn.size())) : flat;
                        Mesh.vertex(out, p[k], n, uv[0], 1 - uv[1]);
                    }
                }
            }
        }
        if (parts.isEmpty()) throw new IOException("El modelo no tiene caras: " + path);

        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        List<float[]> data = new ArrayList<>();
        for (List<Float> l : parts.values()) {
            float[] a = Mesh.array(l);
            for (int i = 0; i < a.length; i += 8)
                for (int k = 0; k < 3; k++) {
                    min[k] = Math.min(min[k], a[i + k]);
                    max[k] = Math.max(max[k], a[i + k]);
                }
            data.add(a);
        }
        float size = Math.max(max[0] - min[0], Math.max(max[1] - min[1], max[2] - min[2]));
        if (size == 0) size = 1;

        Mesh[] meshes = new Mesh[data.size()];
        int m = 0;
        for (String key : parts.keySet()) {
            String[] names = key.split("\n", -1);
            float[] a = data.get(m);
            for (int i = 0; i < a.length; i += 8)
                for (int k = 0; k < 3; k++) a[i + k] = (a[i + k] - (min[k] + max[k]) / 2) / size;
            Mesh mesh = new Mesh(a);
            mesh.w = (max[0] - min[0]) / size;
            mesh.h = (max[1] - min[1]) / size;
            mesh.d = (max[2] - min[2]) / size;
            mesh.doubleSided = true;
            mesh.part = names[0];
            float[] pivot = pivots.get(names[0]);
            if (pivot != null) {
                mesh.px = (pivot[0] - (min[0] + max[0]) / 2) / size;
                mesh.py = (pivot[1] - (min[1] + max[1]) / 2) / size;
                mesh.pz = (pivot[2] - (min[2] + max[2]) / 2) / size;
            }
            Material mat = materials.get(names[1]);
            if (mat != null) { mesh.r = mat.r; mesh.g = mat.g; mesh.b = mat.b; mesh.texture = mat.texture; mesh.glow = mat.glow; }
            meshes[m++] = mesh;
        }
        return meshes;
    }

    private static void readMtl(AssetManager assets, String dir, String file, Map<String, Material> out) throws IOException {
        Material m = null;
        for (String line : lines(assets, dir + file)) {
            String[] t = line.split("\\s+");
            if (t[0].equals("newmtl")) out.put(rest(line), m = new Material());
            else if (m == null) continue;
            else if (t[0].equals("Kd")) { float[] c = floats(t); m.r = c[0]; m.g = c[1]; m.b = c[2]; }
            else if (t[0].equals("Ke")) { float[] c = floats(t); m.glow = c[0] + c[1] + c[2] > 0; }
            else if (t[0].equals("map_Kd")) {
                // muchos programas guardan la ruta completa de la PC: solo sirve el nombre
                String name = t[t.length - 1].replace('\\', '/');
                name = name.substring(name.lastIndexOf('/') + 1);
                try (InputStream in = assets.open(dir + name)) {
                    android.graphics.Bitmap b = BitmapFactory.decodeStream(in);
                    if (b != null) { m.texture = new Texture(b); m.r = m.g = m.b = 1; }
                }
            }
        }
    }

    private static List<String> lines(AssetManager assets, String path) throws IOException {
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(assets.open(path), "UTF-8"))) {
            String l;
            while ((l = r.readLine()) != null) out.add(l.trim());
        }
        return out;
    }

    private static String rest(String line) { return line.substring(line.indexOf(' ') + 1).trim(); }

    private static int index(String s, int size) {
        int i = Integer.parseInt(s);
        return i < 0 ? size + i : i - 1;
    }

    private static float[] floats(String[] t) {
        float[] f = new float[Math.min(t.length - 1, 3)];
        for (int i = 0; i < f.length; i++) f[i] = Float.parseFloat(t[i + 1]);
        return f;
    }

    private static float[] normal(float[] a, float[] b, float[] c) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        float vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        float x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        if (l == 0) l = 1;
        return new float[]{x / l, y / l, z / l};
    }
}
