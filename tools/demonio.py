# Genera app/src/main/assets/models/demonio.obj (guerrero demonio, low-poly). Frente = +Z, arriba = +Y.
import math, os

COLORS = {
    'piel': (.78,.22,.16), 'pelo': (.13,.09,.09), 'cuerno': (.52,.09,.09), 'metal': (.30,.29,.31),
    'metal_claro': (.55,.54,.57), 'tela': (.16,.13,.13), 'cuero': (.33,.18,.10), 'madera': (.40,.21,.11),
    'ala': (.62,.25,.21), 'hueso_ala': (.36,.10,.10), 'ojo': (1,.72,.10), 'negro': (.05,.03,.03),
    'colmillo': (.95,.92,.85), 'brillo': (1,.55,.08), 'calavera': (.47,.43,.40), 'oro': (1,.80,.20),
}
V, N, F, PIVOTS = [], [], {}, {}
GROUP = 'cuerpo'

def part(name, pivot=None):
    global GROUP
    GROUP = name
    if pivot: PIVOTS[name] = pivot

def add(a, b): return tuple(x+y for x, y in zip(a, b))
def sub(a, b): return tuple(x-y for x, y in zip(a, b))
def mul(a, k): return tuple(x*k for x in a)
def cross(a, b): return (a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0])
def unit(a):
    l = math.sqrt(sum(x*x for x in a)) or 1
    return mul(a, 1/l)

def tri(mat, p, n=None):
    if n is None:
        n = [unit(cross(sub(p[1], p[0]), sub(p[2], p[0])))]*3
    i = len(V)
    V.extend(p); N.extend(n)
    F.setdefault(GROUP, {}).setdefault(mat, []).append((i+1, i+2, i+3))

def ball(mat, c, r, seg=12, rings=8):
    def pt(i, j):
        a, b = 2*math.pi*i/seg, math.pi*j/rings
        d = (math.sin(b)*math.sin(a), math.cos(b), math.sin(b)*math.cos(a))
        return tuple(c[k]+d[k]*r[k] for k in range(3)), unit(tuple(d[k]/r[k] for k in range(3)))
    for j in range(rings):
        for i in range(seg):
            a, b, cc, d = pt(i, j), pt(i, j+1), pt(i+1, j+1), pt(i+1, j)
            for t in ((a, b, cc), (a, cc, d)):
                tri(mat, [x[0] for x in t], [x[1] for x in t])

def tube(mat, pts, radii, seg=8):
    """Tubo que pasa por varios puntos con radio variable (brazos, cuernos, cola)."""
    rings = []
    for k, p in enumerate(pts):
        d = unit(sub(pts[min(k+1, len(pts)-1)], pts[max(k-1, 0)]))
        u = unit(cross(d, (0,0,1) if abs(d[2]) < .9 else (1,0,0)))
        v = cross(d, u)
        ring = []
        for i in range(seg):
            a = 2*math.pi*i/seg
            n = add(mul(u, math.cos(a)), mul(v, math.sin(a)))
            ring.append((add(p, mul(n, radii[k])), n))
        rings.append(ring)
    for k in range(len(pts)-1):
        for i in range(seg):
            j = (i+1) % seg
            a, b, c, d = rings[k][i], rings[k][j], rings[k+1][j], rings[k+1][i]
            for t in ((a, b, c), (a, c, d)):
                tri(mat, [x[0] for x in t], [x[1] for x in t])
    for k, s in ((0, -1), (len(pts)-1, 1)):
        if radii[k] > 0:
            for i in range(seg):
                p = [pts[k], rings[k][i][0], rings[k][(i+1) % seg][0]]
                tri(mat, p if s > 0 else [p[0], p[2], p[1]])

def ears(poly):
    idx = list(range(len(poly)))
    area = sum(poly[i][0]*poly[(i+1) % len(poly)][1] - poly[(i+1) % len(poly)][0]*poly[i][1] for i in idx)
    if area < 0: idx.reverse()
    def side(a, b, p): return (b[0]-a[0])*(p[1]-a[1]) - (b[1]-a[1])*(p[0]-a[0])
    out = []
    while len(idx) > 3:
        for k in range(len(idx)):
            i, j, l = idx[k-1], idx[k], idx[(k+1) % len(idx)]
            a, b, c = poly[i], poly[j], poly[l]
            if side(a, b, c) <= 0: continue
            if any(min(side(a, b, poly[m]), side(b, c, poly[m]), side(c, a, poly[m])) >= 0 for m in idx if m not in (i, j, l)):
                continue
            out.append((i, j, l)); idx.pop(k); break
        else:
            raise ValueError('polígono inválido')
    out.append(tuple(idx))
    return out

def plate(mat, poly, origin, u, v, thick):
    """Placa plana con grosor: polígono en el plano (u, v)."""
    n = unit(cross(u, v))
    def P(p, s): return add(add(add(origin, mul(u, p[0])), mul(v, p[1])), mul(n, s*thick/2))
    for a, b, c in ears(poly):
        tri(mat, [P(poly[a], 1), P(poly[b], 1), P(poly[c], 1)])
        tri(mat, [P(poly[a], -1), P(poly[c], -1), P(poly[b], -1)])
    for i in range(len(poly)):
        a, b = poly[i], poly[(i+1) % len(poly)]
        tri(mat, [P(a, 1), P(a, -1), P(b, -1)]); tri(mat, [P(a, 1), P(b, -1), P(b, 1)])

X, Y = (1,0,0), (0,1,0)

# Piernas y botas
for s in (-1, 1):
    part('pierna_der' if s < 0 else 'pierna_izq', (.17*s,1.02,0))
    tube('tela', [(.17*s,1.02,0), (.20*s,.62,.02)], [.14,.11])
    tube('metal', [(.20*s,.64,.02), (.23*s,.14,0)], [.12,.10])
    ball('metal_claro', (.20*s,.62,.10), (.10,.11,.07))
    ball('metal', (.24*s,.09,.08), (.13,.09,.21))
# Torso, cinturón y faldón
part('cuerpo')
tube('metal', [(0,1.02,0), (0,1.18,0), (0,1.45,0), (0,1.62,0)], [.24,.24,.33,.20], 12)
plate('metal_claro', [(-.22,.10),(.22,.10),(.17,-.05),(0,-.16),(-.17,-.05)], (0,1.42,.31), X, Y, .06)
tube('cuero', [(0,1.00,0), (0,1.10,0)], [.29,.28], 12)
ball('brillo', (0,1.05,.30), (.07,.09,.04), 8, 6)
for z in (.25, -.25):
    plate('tela', [(-.20,0),(.20,0),(.17,-.40),(.08,-.30),(0,-.46),(-.09,-.32),(-.18,-.42)], (0,1.02,z), X, Y, .04)
tube('tela', [(0,1.58,0), (0,1.72,0)], [.25,.16], 12)
# Hombreras con picos
for s in (-1, 1):
    ball('metal', (.38*s,1.55,0), (.20,.16,.21))
    for dz in (-.08, .09):
        tube('metal_claro', [(.45*s,1.64,dz), (.55*s,1.80,dz)], [.05,0], 6)
# Brazos: derecho (x negativa) con espada, izquierdo con escudo
for s in (-1, 1):
    part('brazo_der' if s < 0 else 'brazo_izq', (.40*s,1.48,0))
    tube('piel', [(.40*s,1.48,0), (.52*s,1.22,.02)], [.09,.08])
    tube('metal', [(.52*s,1.23,.02), (.58*s,.98,.16)], [.11,.09])
    ball('piel', (.59*s,.93,.18), (.09,.09,.09), 8, 6)
# Cabeza, orejas, cara
part('cuerpo')
ball('piel', (0,2.02,0), (.37,.35,.33), 16, 12)
for s in (-1, 1):
    plate('piel', [(0,.09),(.27*s,.10),(.02*s,-.09)], (.32*s,2.02,-.02), X, Y, .06)
    ball('colmillo', (.13*s,2.02,.30), (.095,.075,.05), 10, 6)
    ball('ojo', (.13*s,2.02,.342), (.058,.062,.025), 10, 6)
    ball('negro', (.13*s,2.02,.367), (.025,.035,.008), 8, 4)
    tube('pelo', [(.04*s,2.085,.355), (.24*s,2.15,.30)], [.022,.028], 6)
    tube('colmillo', [(.07*s,1.82,.315), (.07*s,1.87,.32)], [0,.022], 5)
    tube('cuerno', [(.19*s,2.27,.08), (.31*s,2.43,.09), (.32*s,2.59,.05), (.24*s,2.72,0)], [.095,.07,.04,0])
ball('piel', (0,1.93,.33), (.045,.04,.05), 8, 6)
tube('negro', [(-.09,1.855,.305), (0,1.835,.325), (.10,1.865,.30)], [.012,.014,.012], 5)
# Pelo
ball('pelo', (0,2.20,-.07), (.40,.24,.35), 14, 10)
ball('pelo', (0,2.05,-.14), (.38,.30,.26), 12, 8)
for x, y, z, dx, dy in [(-.22,2.30,.22,-.12,-.06),(-.08,2.34,.27,-.10,-.10),(.07,2.35,.27,.05,-.13),
                        (.21,2.30,.22,.12,-.07),(0,2.40,0,.04,.17),(-.18,2.37,-.05,-.12,.11),(.18,2.37,-.08,.13,.09)]:
    tube('pelo', [(x,y,z), (x+dx,y+dy,z+.02)], [.09,0], 6)
# Alas
for s in (-1, 1):
    origin, u = (.15*s,1.52,-.30), (s,0,-.22)
    part('ala_der' if s < 0 else 'ala_izq', origin)
    wing = [(0,0),(.30,.42),(.62,.62),(1.18,.45),(1.02,.22),(1.10,-.22),(.80,-.04),(.72,-.45),(.48,-.14),(.30,-.40),(.16,-.12)]
    plate('ala', wing, origin, u, Y, .025)
    def P(p): return add(add(origin, mul(u, p[0])), mul(Y, p[1]))
    tube('hueso_ala', [P((0,0)), P((.30,.42)), P((.62,.62)), P((1.18,.45))], [.06,.05,.045,.015], 6)
    for tip in [(1.10,-.22), (.72,-.45), (.30,-.40)]:
        tube('hueso_ala', [P((.62,.62)), P(tip)], [.03,.008], 5)
    tube('colmillo', [P((.62,.62)), P((.64,.78))], [.035,0], 5)
# Cola
part('cola', (0,1.00,-.22))
tail = [(0,1.00,-.22), (.10,.68,-.48), (.32,.46,-.55), (.60,.45,-.42), (.80,.66,-.28)]
tube('cuerno', tail, [.075,.062,.05,.04,.03])
plate('cuerno', [(-.13,-.02),(.03,.20),(.10,-.09),(.01,-.03)], (.80,.66,-.28), X, Y, .04)

# Espada con runas, en la mano derecha
part('brazo_der')
g = (-.59,.93,.19)
d = unit((-.55,-.50,.67))
side = unit(cross(d, (0,0,1)))
def along(t): return add(g, mul(d, t))
tube('cuero', [along(-.18), along(.10)], [.04,.04], 6)
ball('metal_claro', along(-.21), (.06,.06,.06), 8, 6)
tube('metal', [add(along(.11), mul(side,.19)), add(along(.11), mul(side,-.19))], [.045,.045], 6)
ball('brillo', along(.11), (.065,.065,.065), 8, 6)
plate('metal_claro', [(.12,-.105),(.92,-.085),(1.12,0),(.92,.085),(.12,.105)], g, d, side, .035)
flat = unit(cross(d, side))
for i in range(4):
    for face in (-1, 1):
        o = add(along(.27+i*.19), mul(flat, .024*face))
        plate('brillo', [(-.07,-.045),(-.02,-.045),(.07,.045),(.02,.045)] if i % 2 else
                        [(-.07,.045),(-.02,.045),(.07,-.045),(.02,-.045)], o, d, side, .012)

# Escudo con cabeza de carnero, en el brazo izquierdo
part('brazo_izq')
o = (.62,1.02,.36)
u, v = unit((1,0,-.30)), Y
n = unit(cross(u, v))
def S(x, y, z=0): return add(add(add(o, mul(u, x)), mul(v, y)), mul(n, z))
shape = [(-.32,.38),(0,.45),(.32,.38),(.31,-.06),(.20,-.28),(0,-.46),(-.20,-.28),(-.31,-.06)]
plate('metal', shape, o, u, v, .07)
plate('madera', [(x*.82,y*.82) for x, y in shape], S(0,0,.035), u, v, .04)
for x, y in shape:
    ball('metal_claro', S(x*.91, y*.91, .05), (.035,.035,.035), 6, 4)
ball('calavera', S(0,.05,.10), (.11,.13,.07), 10, 8)
ball('calavera', S(0,-.10,.10), (.065,.10,.06), 8, 6)
for s in (-1, 1):
    ball('brillo', S(.05*s,.07,.17), (.028,.022,.018), 6, 4)
    tube('cuerno' if False else 'calavera', [S(.07*s,.13,.10), S(.17*s,.20,.11), S(.24*s,.09,.11), S(.20*s,-.04,.12), S(.13*s,0,.13)],
         [.05,.045,.035,.022,.008], 6)
for x in (-.19, .20):
    plate('brillo', [(-.01,.12),(.015,.02),(-.015,-.03),(.005,-.13),(.03,-.02),(.012,.03)], S(x,-.02,.062), u, v, .012)

def save(name):
    """Escribe el modelo con sus piezas y empieza uno nuevo."""
    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../app/src/main/assets/models/' + name)
    used = sorted({m for g in F.values() for m in g})
    with open(out + '.obj', 'w') as f:
        f.write('mtllib %s.mtl\n' % name)
        f.writelines('#pivot %s %.4f %.4f %.4f\n' % ((g,) + p) for g, p in PIVOTS.items())
        f.writelines('v %.4f %.4f %.4f\n' % p for p in V)
        f.writelines('vn %.3f %.3f %.3f\n' % p for p in N)
        for g, mats in F.items():
            f.write('o %s\n' % g)
            for m, faces in mats.items():
                f.write('usemtl %s\n' % m)
                f.writelines('f %d//%d %d//%d %d//%d\n' % (a, a, b, b, c, c) for a, b, c in faces)
    with open(out + '.mtl', 'w') as f:
        for m in used:
            c = COLORS[m]
            f.write('newmtl %s\nKd %.3f %.3f %.3f\n' % ((m,) + c))
            if m in ('brillo', 'ojo', 'oro'): f.write('Ke %.3f %.3f %.3f\n' % c)
    print(name, sum(len(l) for g in F.values() for l in g.values()), 'triángulos')
    V.clear(); N.clear(); F.clear(); PIVOTS.clear()

save('demonio')

# ---- Cofre: la tapa gira sobre la bisagra trasera ----
def box(mat, c, size):
    x, y, z = c; w, h, d = size
    plate(mat, [(-w/2,-h/2),(w/2,-h/2),(w/2,h/2),(-w/2,h/2)], (x,y,z), X, Y, d)

part('base')
box('madera', (0,.30,0), (1.20,.60,.80))
for x in (-.45, .45): box('metal', (x,.30,0), (.12,.64,.84))
box('metal_claro', (0,.58,0), (1.24,.07,.84))
box('oro', (0,.64,0), (.95,.05,.55))
part('tapa', (0,.62,-.40))
lid = [(-.40,.62),(.40,.62),(.38,.80),(.24,.93),(0,.98),(-.24,.93),(-.38,.80)]
plate('madera', lid, (0,0,0), (0,0,1), Y, 1.20)
for x in (-.45, .45): plate('metal', [(a*1.04, .62+(b-.62)*1.06) for a, b in lid], (x,0,0), (0,0,1), Y, .12)
box('metal_claro', (0,.62,.42), (.22,.24,.05))
ball('brillo', (0,.60,.46), (.04,.05,.02), 8, 6)
save('cofre')
