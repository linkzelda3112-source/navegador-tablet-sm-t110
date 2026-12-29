package com.motor3d.engine;

/** Un objeto de la escena: malla + transformación + color. */
public class Node {
    public Mesh[] parts;
    public float x, y, z;
    public float rx, ry, rz;          // grados
    public float sx = 1, sy = 1, sz = 1;
    public float r = 1, g = 1, b = 1;
    public boolean visible = true;

    public Node(Mesh... parts) { this.parts = parts; }

    /** Tamaño parejo en los tres ejes. */
    public Node size(float s) { return size(s, s, s); }

    /** Apoya el objeto sobre el piso (y = 0). */
    public Node onFloor() { y = sy * parts[0].h / 2; return this; }

    public Node at(float x, float y, float z) { this.x = x; this.y = y; this.z = z; return this; }
    public Node size(float x, float y, float z) { sx = x; sy = y; sz = z; return this; }
    public Node color(int rgb) {
        r = ((rgb >> 16) & 255) / 255f; g = ((rgb >> 8) & 255) / 255f; b = (rgb & 255) / 255f;
        return this;
    }

    /** Colisión entre cajas alineadas a los ejes (usa el tamaño; ignora la rotación). */
    public boolean touches(Node o) {
        return Math.abs(x - o.x) * 2 < sx * parts[0].w + o.sx * o.parts[0].w
            && Math.abs(y - o.y) * 2 < sy * parts[0].h + o.sy * o.parts[0].h
            && Math.abs(z - o.z) * 2 < sz * parts[0].d + o.sz * o.parts[0].d;
    }
}
