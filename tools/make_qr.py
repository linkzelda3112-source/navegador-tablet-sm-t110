"""Genera tools/qrdata.js con la matriz de módulos del QR de cada carta (usa OpenCV) y
comprueba que cada QR se decodifica de vuelta al código correcto. Uso: python3 tools/make_qr.py"""
import json, sys
import cv2
import numpy as np

codes = json.load(open('tools/codes.json'))
enc = cv2.QRCodeEncoder.create()
det = cv2.QRCodeDetector()
out, bad = {}, 0
for item in codes:
    img = enc.encode(item['code'])              # imagen 0/255, con borde
    if img is None:
        print('no se pudo codificar', item); sys.exit(1)
    if img.ndim == 3: img = img[:, :, 0]
    dark = img < 128
    ys, xs = np.where(dark)
    y0, y1, x0, x1 = ys.min(), ys.max(), xs.min(), xs.max()
    box = dark[y0:y1 + 1, x0:x1 + 1]
    # tamaño del módulo: el patrón de posición mide 7 módulos de ancho (primera fila oscura)
    row = box[0]; run = 0
    while run < len(row) and row[run]: run += 1
    mod = run / 7.0
    n = int(round(box.shape[1] / mod))
    mat = np.zeros((n, n), dtype=np.uint8)
    for r in range(n):
        for c in range(n):
            mat[r, c] = 1 if box[min(int((r + .5) * mod), box.shape[0] - 1), min(int((c + .5) * mod), box.shape[1] - 1)] else 0
    # Verificación: re-dibujar a gran tamaño con borde y decodificar
    k = 12; q = 4
    big = np.full(((n + 2 * q) * k, (n + 2 * q) * k), 255, np.uint8)
    for r in range(n):
        for c in range(n):
            if mat[r, c]: big[(r + q) * k:(r + q + 1) * k, (c + q) * k:(c + q + 1) * k] = 0
    txt, pts, _ = det.detectAndDecode(big)
    ok = (txt == item['code'])
    if not ok: bad += 1; print('FALLO', item['id'], repr(txt))
    out[item['id']] = {'n': n, 'd': ''.join(str(v) for v in mat.flatten())}
print('QR generados:', len(out), '· tamaño:', sorted({v['n'] for v in out.values()}), '· fallos al decodificar:', bad)
open('tools/qrdata.js', 'w').write('window.QRDATA=' + json.dumps(out) + ';')
sys.exit(1 if bad else 0)
